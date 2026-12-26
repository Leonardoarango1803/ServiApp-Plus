package pe.gestion.plataforma;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * Cambio backoffice-plataforma, tarea 7.1: ventas registra, implementa y cobra una empresa; el ADMIN sube el precio;
 * la empresa pasa por la gracia, recibe el aviso y renueva; otra vence; soporte entra en modo lectura y es revocado.
 */
class BackofficeExtremoAExtremoTest extends PruebaBackoffice {

    private static final String EMPRESAS = "/api/v1/plataforma/empresas/";

    private JsonNode paso(JsonNode checklist, String paso) {
        for (JsonNode p : checklist.path("pasos")) {
            if (p.path("paso").asText().equals(paso)) return p;
        }
        throw new AssertionError("Sin paso " + paso);
    }

    @Test
    void cicloCompletoDeUnaEmpresaEnElBackoffice() {
        OperadorPrueba ventas = operador("VENTAS");
        OperadorPrueba soporte = operador("SOPORTE");
        LocalDate hoy = LocalDate.now();

        // Plan propio con notificaciones, para ver el aviso sin tocar los planes de las demás pruebas
        String plan = "E2E" + UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase();
        Set<String> modulos = Set.of("CONFIGURACION", "INVENTARIO", "ALMACENES", "VENTAS", "CAJA", "NOTIFICACIONES");
        assertThat(post_("/api/v1/plataforma/planes", tokenOperador(), Map.of("codigo", plan, "nombre", "Tienda",
                "precio", 39.90, "esPrueba", false, "modulos", modulos, "limites", Map.of("USUARIOS", 3)))
                .estado()).isEqualTo(201);

        // 1. Ventas registra la empresa en prueba y la empresa queda activa
        String ruc = nuevoRuc();
        String correo = "admin" + ruc + "@empresa.test";
        Respuesta registro = post_("/api/v1/plataforma/empresas", ventas.token(), Map.of(
                "empresa", solicitudRegistro(ruc, "BODEGA", correo), "plan", "PRUEBA", "prioritaria", true));
        assertThat(registro.estado()).isEqualTo(202);
        UUID id = registro.id();
        aprovisionador.procesarPendientes();
        String token = tokenEmpresa(correo, CLAVE, id);
        assertThat(estado(id)).isEqualTo("ACTIVA");

        // 2. La implementación: datos de la empresa, capacitación y un paso omitido
        for (int i = 0; i < 10; i++) crearProducto(token, "E2E-" + i);
        assertThat(invitarYAceptar(token, Map.of("correo", "cajero" + ruc + "@empresa.test",
                "nombre", "Cajero", "claveTemporal", CLAVE, "roles", rolMinimo(token))).estado()).isEqualTo(201);
        assertThat(post_("/api/v1/cajas", token, Map.of("codigo", "CAJA-1", "nombre", "Caja 1")).estado())
                .isEqualTo(201);
        put_(EMPRESAS + id + "/implementacion/responsable", ventas.token(), Map.of("operadorId", ventas.id()));
        post_(EMPRESAS + id + "/implementacion/CAPACITACION", ventas.token(),
                Map.of("estado", "COMPLETO", "nota", "Capacitación presencial con la dueña"));
        JsonNode checklist = post_(EMPRESAS + id + "/implementacion/PRIMERA_VENTA", ventas.token(),
                Map.of("estado", "OMITIDO", "nota", "Venderá desde el lunes")).cuerpo();
        assertThat(paso(checklist, "PRODUCTOS").path("estado").asText()).isEqualTo("COMPLETO");
        assertThat(paso(checklist, "USUARIOS").path("estado").asText()).isEqualTo("COMPLETO");
        assertThat(paso(checklist, "CAJA").path("estado").asText()).isEqualTo("COMPLETO");
        assertThat(checklist.path("estado").asText()).isEqualTo("COMPLETA");

        // 3. Ventas cobra el primer mes del plan: empieza hoy porque venía de la prueba
        Respuesta primerMes = pagar(id, ventas.token(), plan, 39.90, null, null);
        assertThat(primerMes.estado()).as(primerMes.cuerpo().toString()).isEqualTo(201);
        assertThat(primerMes.texto("desde")).isEqualTo(hoy.toString());
        JsonNode ficha = ficha(id).cuerpo();
        assertThat(ficha.path("suscripcion").path("plan").asText()).isEqualTo(plan);
        assertThat(ficha.path("implementacion").path("estado").asText()).isEqualTo("COMPLETA");

        // 4. El ADMIN sube el precio: la empresa conserva el suyo en el período vigente
        assertThat(put_("/api/v1/plataforma/planes/" + plan, tokenOperador(), Map.of("nombre", "Tienda",
                "precio", 44.90, "modulos", modulos, "limites", Map.of("USUARIOS", 3))).estado()).isEqualTo(200);
        assertThat(ficha(id).cuerpo().path("suscripcion").path("precio").decimalValue()).isEqualByComparingTo("39.90");

        // 5. El período termina hace 2 días: la empresa está en gracia, sigue vendiendo y ve el aviso
        terminarSuscripcion(id, 2);
        vencimientos();
        assertThat(estado(id)).isEqualTo("ACTIVA");
        LocalDate fin = finSuscripcion(id);
        JsonNode propia = get_("/api/v1/suscripcion", token).cuerpo();
        assertThat(propia.path("enGracia").asBoolean()).isTrue();
        assertThat(propia.path("graciaHasta").asText()).isEqualTo(fin.plusDays(7).toString());
        crearProducto(token, "E2E-GRACIA");
        List<String> titulos = get_("/api/v1/avisos?fuente=SUSCRIPCION", token).cuerpo().path("avisos")
                .findValuesAsText("titulo");
        assertThat(titulos).containsExactly("Renovación del plan Tienda");
        JsonNode aviso = get_("/api/v1/avisos?fuente=SUSCRIPCION", token).cuerpo().path("avisos").get(0);
        assertThat(aviso.path("monto").decimalValue()).isEqualByComparingTo("44.90");
        assertThat(aviso.path("vencido").asBoolean()).isTrue();

        // 6. Paga el precio nuevo: el período sigue sin saltos, el aviso desaparece y sigue operando
        Respuesta viejo = pagar(id, ventas.token(), plan, 39.90, null, null);
        assertThat(viejo.estado()).isEqualTo(400);
        Respuesta renovacion = pagar(id, ventas.token(), plan, 44.90, null, null);
        assertThat(renovacion.texto("desde")).isEqualTo(fin.plusDays(1).toString());
        vencimientos();
        assertThat(get_("/api/v1/suscripcion", token).cuerpo().path("enGracia").asBoolean()).isFalse();
        assertThat(get_("/api/v1/avisos?fuente=SUSCRIPCION", token).cuerpo().path("avisos")).isEmpty();
        crearProducto(token, "E2E-RENOVADO");
        JsonNode cobrado = get_("/api/v1/plataforma/pagos?desde=" + hoy + "&hasta=" + hoy + "&plan=" + plan,
                ventas.token()).cuerpo();
        assertThat(cobrado.path("total").decimalValue()).isEqualByComparingTo("84.80");

        // 7. Otra empresa con el mismo plan no paga y vence tras la gracia
        EmpresaPrueba otra = nuevaEmpresa();
        pagar(otra.id(), ventas.token(), plan, 44.90, null, null);
        terminarSuscripcion(otra.id(), 8);
        assertThat(vencimientos()).isGreaterThanOrEqualTo(1);
        assertThat(estado(otra.id())).isEqualTo("VENCIDA");
        assertThat(post_("/api/v1/productos", otra.token(), Map.of("codigo", "X", "nombre", "x", "unidad", "UND",
                "costo", 1, "precio", 2)).codigo()).isEqualTo("SUSCRIPCION_VENCIDA");
        JsonNode listado = get_("/api/v1/plataforma/empresas?estado=VENCIDA&plan=" + plan, ventas.token()).cuerpo();
        assertThat(listado.path("contenido").findValuesAsText("id")).containsExactly(otra.id().toString());

        // 8. Soporte entra en modo lectura, consulta, no puede escribir y la empresa lo revoca
        Respuesta acceso = post_(EMPRESAS + id + "/soporte", soporte.token(),
                Map.of("motivo", "Revisar stock de la sede", "minutos", 30));
        assertThat(acceso.estado()).as(acceso.cuerpo().toString()).isEqualTo(201);
        String tokenSoporte = acceso.texto("token");
        String accesoId = acceso.cuerpo().path("acceso").path("id").asText();
        assertThat(get_("/api/v1/productos", tokenSoporte).estado()).isEqualTo(200);
        assertThat(post_("/api/v1/productos", tokenSoporte, Map.of("codigo", "SOP", "nombre", "x", "unidad", "UND",
                "costo", 1, "precio", 2)).codigo()).isEqualTo("ACCESO_SOPORTE_LECTURA");
        assertThat(post_("/api/v1/soporte/accesos/" + accesoId + "/revocacion", token, null).texto("estado"))
                .isEqualTo("REVOCADO");
        assertThat(get_("/api/v1/productos", tokenSoporte).estado()).isEqualTo(401);
        JsonNode visto = get_("/api/v1/soporte/accesos/" + accesoId, token).cuerpo();
        assertThat(visto.path("registro").findValuesAsText("metodo")).containsExactly("GET", "POST");
        assertThat(visto.path("registro").findValuesAsText("estadoHttp")).containsExactly("200", "403");

        // El historial cuenta la historia completa
        JsonNode historial = get_(EMPRESAS + id + "/historial?tamano=100", soporte.token()).cuerpo();
        assertThat(historial.path("contenido").findValuesAsText("tipo"))
                .contains("REGISTRO", "ACTIVACION", "IMPLEMENTACION", "PAGO", "PLAN", "SOPORTE");
    }
}
