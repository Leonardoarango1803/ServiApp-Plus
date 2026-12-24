package pe.gestion.plataforma;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.soporte.PruebaIntegracion;

/**
 * Consultas limitadas a las sedes del usuario (tareas 3.2 y 3.3) y almacenes en sedes cerradas o con stock (3.4). Un
 * supervisor de CENTRO y MIRAFLORES no ve lo de SURCO.
 */
class SedeEnConsultasTest extends PruebaIntegracion {

    private EmpresaPrueba e;
    private String centro;
    private String miraflores;
    private String surco;
    private String supervisor;

    private String sede(String codigo) {
        Respuesta r = post_("/api/v1/sedes", e.token(), Map.of("codigo", codigo, "nombre", "Sede " + codigo));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
        return r.texto("id");
    }

    private String crear(String url, Map<String, Object> cuerpo) {
        Respuesta r = post_(url, e.token(), cuerpo);
        assertThat(r.estado()).as(url + " " + r.cuerpo()).isEqualTo(201);
        return r.texto("id");
    }

    private static List<String> ids(JsonNode lista) {
        List<String> r = new ArrayList<>();
        lista.forEach(n -> r.add(n.path("id").asText()));
        return r;
    }

    private void preparar() {
        e = nuevaEmpresa();
        assertThat(post_("/api/v1/plataforma/empresas/" + e.id() + "/plan", tokenOperador(), Map.of("plan", "PRO"))
                .estado()).isLessThan(300);
        for (JsonNode s : get_("/api/v1/sedes?todas=true", e.token()).cuerpo()) {
            if (s.path("principal").asBoolean()) centro = s.path("id").asText();
        }
        miraflores = sede("MIRAFLORES");
        surco = sede("SURCO");

        Set<String> permisos = new java.util.HashSet<>();
        get_("/api/v1/auth/sesiones/actual", e.token()).cuerpo().path("permisos").forEach(p -> permisos.add(p.asText()));
        permisos.remove("CONFIGURACION:TODAS_LAS_SEDES");
        String rol = post_("/api/v1/roles", e.token(), Map.of("nombre", "Supervisor", "permisos", permisos)).texto("id");
        String correo = "supervisor" + e.ruc() + "@empresa.test";
        String id = invitarYAceptar(e.token(), Map.of("correo", correo, "nombre", "Supervisor",
                "claveTemporal", CLAVE, "roles", Set.of(rol))).texto("id");
        assertThat(put_("/api/v1/usuarios/" + id + "/sedes", e.token(), Map.of("sedeIds", List.of(centro, miraflores),
                "sedePorDefectoId", centro)).estado()).isEqualTo(200);
        supervisor = tokenEmpresa(correo, CLAVE, e.id());
    }

    @Test
    void consultasConSedeAjenaDan403() {
        preparar();
        String hoy = Fechas.hoy().toString();
        String mes = java.time.YearMonth.from(Fechas.hoy()).toString();
        String cliente = crear("/api/v1/clientes", Map.of("tipoDocumento", "DNI", "numeroDocumento", "41234567",
                "nombre", "Cliente"));
        List<String> consultas = List.of(
                "/api/v1/ventas/resumen?sedeId=",
                "/api/v1/ventas/reportes-diarios?desde=" + hoy + "&hasta=" + hoy + "&sedeId=",
                "/api/v1/ventas/consumos-personal?sedeId=",
                "/api/v1/cuentas-por-cobrar/antiguedad?sedeId=",
                "/api/v1/cuentas-por-cobrar/documentos?clienteId=" + cliente + "&sedeId=",
                "/api/v1/cajas?sedeId=",
                "/api/v1/cajas/sesiones?sedeId=",
                "/api/v1/compras?sedeId=",
                "/api/v1/compras/recepciones?sedeId=",
                "/api/v1/personal/empleados?sedeId=",
                "/api/v1/planillas/periodos?sedeId=",
                "/api/v1/pedidos-web?sedeId=",
                "/api/v1/gastos-fijos?sedeId=",
                "/api/v1/gastos-fijos/vencimientos?sedeId=",
                "/api/v1/gastos-fijos/resumen?desde=" + mes + "&hasta=" + mes + "&sedeId=",
                "/api/v1/alquileres?sedeId=",
                "/api/v1/alquileres/vencimientos?sedeId=",
                "/api/v1/cuentas-dinero?sedeId=",
                "/api/v1/cuentas-dinero/posicion?sedeId=",
                "/api/v1/simuladores/rentabilidad?desde=" + hoy + "&hasta=" + hoy + "&sedeId=",
                "/api/v1/inventario/bajo-minimo?sedeId=");
        List<String> fallas = new ArrayList<>();
        for (String url : consultas) {
            Respuesta ajena = get_(url + surco, supervisor);
            if (ajena.estado() != 403 || !"SEDE_NO_PERMITIDA".equals(ajena.codigo())) {
                fallas.add(url + " ajena: " + ajena.estado() + " " + ajena.cuerpo());
            }
            Respuesta propia = get_(url + miraflores, supervisor);
            if (propia.estado() != 200) {
                fallas.add(url + " propia: " + propia.estado() + " " + propia.cuerpo());
            }
        }
        assertThat(fallas).isEmpty();
    }

    @Test
    void listadosSinSedeMuestranSoloLasSedesDelUsuario() {
        preparar();
        Map<String, String> cajas = new HashMap<>();
        Map<String, String> cuentas = new HashMap<>();
        String puesto = crear("/api/v1/personal/puestos", Map.of("nombre", "Vendedor", "tipoRemuneracion", "SEMANAL",
                "montoBase", 300, "vigenteDesde", "2026-01-01"));
        Map<String, String> empleados = new HashMap<>();
        int dni = 45000001;
        for (String s : List.of(centro, miraflores, surco)) {
            cajas.put(s, crear("/api/v1/cajas", Map.of("sedeId", s, "codigo", "C-" + dni, "nombre", "Caja")));
            cuentas.put(s, crear("/api/v1/cuentas-dinero", Map.of("sedeId", s, "nombre", "Banco " + dni,
                    "tipo", "BANCO", "entidad", "BCP")));
            empleados.put(s, crear("/api/v1/personal/empleados", Map.of("sedeId", s, "tipoDocumento", "DNI",
                    "numeroDocumento", String.valueOf(dni++), "nombres", "Ana", "apellidos", "Prueba",
                    "puestoId", puesto, "fechaIngreso", "2026-01-01")));
        }
        String deLaEmpresa = crear("/api/v1/cuentas-dinero", Map.of("nombre", "Banco de la empresa", "tipo", "BANCO",
                "entidad", "BCP"));
        String mes = java.time.YearMonth.from(Fechas.hoy()).toString();
        String gastoSurco = crear("/api/v1/gastos-fijos", Map.of("sedeId", surco, "nombre", "Luz Surco",
                "categoria", "SERVICIOS", "frecuencia", "MENSUAL", "dia", 15, "mesInicio", mes, "forma", "RECIBO"));
        String gastoEmpresa = crear("/api/v1/gastos-fijos", Map.of("nombre", "Contador", "categoria", "SERVICIOS",
                "frecuencia", "MENSUAL", "dia", 15, "mesInicio", mes, "forma", "FIJO", "monto", 300));
        Respuesta contrato = post_("/api/v1/alquileres", e.token(), Map.of("sedeId", surco, "direccion", "PAGADO",
                "contraparte", "Inmobiliaria", "espacio", "Local Surco", "inicio", Fechas.hoy().toString(),
                "diaPago", 1, "renta", 900));
        assertThat(contrato.estado()).as(contrato.cuerpo().toString()).isEqualTo(201);

        assertThat(ids(get_("/api/v1/cajas", supervisor).cuerpo()))
                .contains(cajas.get(centro), cajas.get(miraflores)).doesNotContain(cajas.get(surco));
        assertThat(ids(get_("/api/v1/cajas", e.token()).cuerpo())).contains(cajas.get(surco));
        assertThat(ids(get_("/api/v1/personal/empleados", supervisor).cuerpo()))
                .contains(empleados.get(centro), empleados.get(miraflores)).doesNotContain(empleados.get(surco));
        // Cuenta bancaria de la empresa: visible junto a las de sus sedes.
        assertThat(ids(get_("/api/v1/cuentas-dinero", supervisor).cuerpo()))
                .contains(cuentas.get(centro), cuentas.get(miraflores), deLaEmpresa)
                .doesNotContain(cuentas.get(surco));
        assertThat(ids(get_("/api/v1/cuentas-dinero?sedeId=" + miraflores, supervisor).cuerpo()))
                .containsExactlyInAnyOrder(cuentas.get(miraflores), deLaEmpresa);
        assertThat(ids(get_("/api/v1/gastos-fijos", supervisor).cuerpo()))
                .contains(gastoEmpresa).doesNotContain(gastoSurco);
        assertThat(get_("/api/v1/alquileres", supervisor).cuerpo().path("contratos")).isEmpty();
        assertThat(get_("/api/v1/alquileres", e.token()).cuerpo().path("contratos")).hasSize(1);
    }

    @Test
    void bajoMinimoPorSedeYAlmacenesEnSedesCerradas() {
        preparar();
        String almCentro = get_("/api/v1/almacenes", e.token()).cuerpo().get(0).path("id").asText();
        String almMira = crear("/api/v1/almacenes", Map.of("codigo", "ALM-MIR", "nombre", "Tienda Miraflores",
                "tipo", "TIENDA", "sedeId", miraflores));
        String producto = crear("/api/v1/productos", Map.of("codigo", "ARROZ", "nombre", "Arroz", "unidad", "UND",
                "costo", 1, "precio", 2, "stockMinimo", 20));
        for (Object[] x : new Object[][] {{almCentro, 30}, {almMira, 5}}) {
            assertThat(post_("/api/v1/inventario/ingresos", e.token(), Map.of("almacenId", x[0], "motivo",
                    "INVENTARIO_INICIAL", "lineas", List.of(Map.of("productoId", producto, "cantidad", x[1],
                            "costoUnitario", 1)))).estado()).isEqualTo(201);
        }
        JsonNode enMiraflores = get_("/api/v1/inventario/bajo-minimo?sedeId=" + miraflores, supervisor).cuerpo();
        assertThat(enMiraflores).hasSize(1);
        assertThat(dec(enMiraflores.get(0).path("faltante").asText())).isEqualByComparingTo("15");
        assertThat(get_("/api/v1/inventario/bajo-minimo?sedeId=" + centro, supervisor).cuerpo()).isEmpty();
        // Sin sede: CENTRO y MIRAFLORES suman 35, sobre el mínimo.
        assertThat(get_("/api/v1/inventario/bajo-minimo", supervisor).cuerpo()).isEmpty();

        // Mudar un almacén con stock se rechaza; uno vacío se muda.
        Respuesta mudar = put_("/api/v1/almacenes/" + almMira, e.token(), Map.of("codigo", "ALM-MIR", "nombre", "Tienda Miraflores",
                "tipo", "SECUNDARIO", "sedeId", surco));
        assertThat(mudar.estado()).isEqualTo(409);
        assertThat(mudar.cuerpo().path("detail").asText()).contains("traslade");
        String vacio = crear("/api/v1/almacenes", Map.of("codigo", "ALM-V", "nombre", "Vacío", "tipo", "SECUNDARIO",
                "sedeId", miraflores));
        Respuesta mudado = put_("/api/v1/almacenes/" + vacio, e.token(), Map.of("codigo", "ALM-V", "nombre", "Vacío",
                "tipo", "SECUNDARIO", "sedeId", surco));
        assertThat(mudado.estado()).as(mudado.cuerpo().toString()).isEqualTo(200);
        assertThat(mudado.texto("sedeId")).isEqualTo(surco);

        // Con SURCO cerrada: no se crea, no se reactiva ni se muda un almacén allí.
        assertThat(patch_("/api/v1/sedes/" + surco + "/estado", e.token(), Map.of("activo", false)).estado())
                .isEqualTo(200);
        Respuesta nuevo = post_("/api/v1/almacenes", e.token(), Map.of("codigo", "ALM-S", "nombre", "Surco",
                "tipo", "SECUNDARIO", "sedeId", surco));
        assertThat(nuevo.estado()).isEqualTo(409);
        assertThat(nuevo.codigo()).isEqualTo("SEDE_INACTIVA");
        Respuesta reactivar = patch_("/api/v1/almacenes/" + vacio + "/estado", e.token(), Map.of("activo", true));
        assertThat(reactivar.estado()).isEqualTo(409);
        assertThat(reactivar.codigo()).isEqualTo("SEDE_INACTIVA");
        String otro = crear("/api/v1/almacenes", Map.of("codigo", "ALM-O", "nombre", "Otro", "tipo", "SECUNDARIO",
                "sedeId", centro));
        Respuesta aCerrada = put_("/api/v1/almacenes/" + otro, e.token(), Map.of("codigo", "ALM-O", "nombre", "Otro",
                "tipo", "SECUNDARIO", "sedeId", surco));
        assertThat(aCerrada.estado()).isEqualTo(409);
        assertThat(aCerrada.codigo()).isEqualTo("SEDE_INACTIVA");
    }
}
