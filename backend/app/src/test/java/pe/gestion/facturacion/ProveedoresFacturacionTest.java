package pe.gestion.facturacion;

import static org.assertj.core.api.Assertions.assertThat;
import static pe.gestion.facturacion.CuentasFacturacionTest.CLAVE_PSE;
import static pe.gestion.facturacion.CuentasFacturacionTest.CUENTAS;
import static pe.gestion.facturacion.CuentasFacturacionTest.conexion;
import static pe.gestion.facturacion.CuentasFacturacionTest.exigir;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.facturacion.proveedores.ProveedorFacturacion;
import pe.gestion.facturacion.proveedores.ProveedorFacturacion.Emisor;
import pe.gestion.facturacion.proveedores.RegistroProveedores;
import pe.gestion.plataforma.facturacion.CatalogoProveedoresFacturacionServicio;
import pe.gestion.soporte.PruebaIntegracion;

/**
 * Cambio facturacion-electronica-sunat, tarea 3.1: catálogo de proveedores de facturación en la base de control,
 * activado y desactivado por un ADMIN; un proveedor desactivado no acepta cuentas nuevas, pero lo ya enviado con él se
 * sigue consultando.
 */
class ProveedoresFacturacionTest extends PruebaIntegracion {

    private static final String CATALOGO = "/api/v1/plataforma/proveedores-facturacion";

    @Autowired CatalogoProveedoresFacturacionServicio catalogo;
    @Autowired RegistroProveedores registro;

    @AfterEach
    void restaurar() {
        catalogo.cambiarEstado("SIMULADO", true);
    }

    @Test
    void catalogoConElProveedorSimulado() {
        String operador = tokenOperador();
        JsonNode lista = exigir(get_(CATALOGO, operador), 200);
        JsonNode simulado = null;
        for (JsonNode p : lista) {
            if (p.path("codigo").asText().equals("SIMULADO")) simulado = p;
        }
        assertThat(simulado).isNotNull();
        assertThat(simulado.path("nombre").asText()).isNotBlank();
        assertThat(simulado.path("credenciales").toString()).isEqualTo("[\"usuario\",\"clave\"]");
        assertThat(simulado.path("modos").toString()).isEqualTo("[\"PRUEBA\"]");
        assertThat(simulado.path("resumenPorPlataforma").asBoolean()).isTrue();
        assertThat(simulado.path("activo").asBoolean()).isTrue();
        assertThat(registro.disponible("SIMULADO")).isPresent();
        assertThat(registro.disponible("NO_EXISTE")).isEmpty();
        assertThat(registro.paraConsultar("NO_EXISTE")).isEmpty();

        // Solo los operadores ven el catálogo y solo un ADMIN lo cambia.
        EmpresaPrueba e = nuevaEmpresa();
        assertThat(get_(CATALOGO, e.token()).estado()).isEqualTo(403);
        assertThat(patch_(CATALOGO + "/SIMULADO/estado", e.token(), Map.of("activo", false)).estado()).isEqualTo(403);
        assertThat(patch_(CATALOGO + "/NO_EXISTE/estado", operador, Map.of("activo", false)).estado()).isEqualTo(404);
        assertThat(patch_(CATALOGO + "/SIMULADO/estado", operador, Map.of()).estado()).isEqualTo(400);
    }

    @Test
    void desactivarUnProveedorConComprobantesEnCurso() {
        EmpresaPrueba e = nuevaEmpresa();
        String id = exigir(post_(CUENTAS, e.token(), conexion("PRUEBA", CLAVE_PSE)), 201).path("id").asText();
        exigir(post_(CUENTAS + "/" + id + "/verificacion", e.token(), null), 200);

        // Un envío en curso con el proveedor: un resumen con su ticket, todavía sin respuesta.
        ProveedorFacturacion antes = registro.disponible("SIMULADO").orElseThrow().implementacion();
        Map<String, String> credenciales = Map.of("usuario", "empresa", "clave", CLAVE_PSE);
        String ticket = antes.enviarResumen(credenciales, "PRUEBA", "RC-20260310-1", LocalDate.now(),
                new Emisor("20123456789", "Demo SAC", null, "0000"), List.of()).ticket();

        // El ADMIN lo desactiva.
        JsonNode desactivado = exigir(patch_(CATALOGO + "/SIMULADO/estado", tokenOperador(),
                Map.of("activo", false)), 200);
        assertThat(desactivado.path("activo").asBoolean()).isFalse();

        // Empresa sin proveedor activo: no lo ofrece ni acepta cuentas nuevas con él, ni activa las conectadas.
        assertThat(exigir(get_("/api/v1/facturacion/proveedores", e.token()), 200)).isEmpty();
        Respuesta nueva = post_(CUENTAS, e.token(), conexion("PRUEBA", CLAVE_PSE));
        assertThat(nueva.estado()).isEqualTo(422);
        assertThat(nueva.codigo()).isEqualTo("PROVEEDOR_NO_DISPONIBLE");
        Respuesta activar = put_(CUENTAS + "/" + id + "/estado", e.token(), Map.of("activa", true));
        assertThat(activar.estado()).isEqualTo(422);
        assertThat(activar.codigo()).isEqualTo("PROVEEDOR_NO_DISPONIBLE");
        assertThat(registro.disponible("SIMULADO")).isEmpty();

        // Lo ya enviado se sigue consultando hasta su estado final.
        ProveedorFacturacion consulta = registro.paraConsultar("SIMULADO").orElseThrow();
        assertThat(consulta.consultarTicket(credenciales, "PRUEBA", ticket).estado())
                .isEqualTo(ProveedorFacturacion.EN_PROCESO);
        assertThat(consulta.consultarTicket(credenciales, "PRUEBA", ticket).estado())
                .isEqualTo(ProveedorFacturacion.ACEPTADO);
        assertThat(registro.catalogo("SIMULADO").orElseThrow().activo()).isFalse();

        // Reactivado, vuelve a aceptar cuentas.
        exigir(patch_(CATALOGO + "/SIMULADO/estado", tokenOperador(), Map.of("activo", true)), 200);
        assertThat(post_(CUENTAS, e.token(), conexion("PRUEBA", CLAVE_PSE)).estado()).isEqualTo(201);
    }
}
