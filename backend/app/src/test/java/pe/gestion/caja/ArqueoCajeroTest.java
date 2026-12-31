package pe.gestion.caja;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.plataforma.empresas.MigradorEmpresas;
import pe.gestion.soporte.EsquemaAnterior;

import static org.assertj.core.api.Assertions.assertThat;

/** proteger-arqueo-y-fondo: el cajero cuenta sin saber el resultado y cada conteo deja rastro. */
class ArqueoCajeroTest extends PruebaCaja {

    private static final String S = "/api/v1/cajas/sesiones/";

    @Autowired
    MigradorEmpresas migrador;

    private String cajero;
    private String uni;
    private String sesion;

    /** Sesión del cajero con fondo 100.00, 30.00 vendidos en efectivo y 20.00 por Yape: esperado 130.00. */
    @BeforeEach
    void prepararSesion() {
        modoVentas("DETALLADO");
        cajero = cajero("Cajero");
        uni = producto("UNI", 1, 1000);
        sesion = abrirOk(cajero, caja("CAJA-1"), 100);
        assertThat(vender(cajero, uni, 50, List.of(pago("EFECTIVO", 30), pago("YAPE", 20)), null).estado()).isEqualTo(201);
    }

    private JsonNode contarOk(String token, Object contado) {
        Respuesta r = contar(token, sesion, contado);
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
        return r.cuerpo();
    }

    /** Respuesta sin el esperado, por ninguno de sus caminos. */
    private static void sinEsperado(JsonNode s) {
        assertThat(s.path("estado").asText()).isEqualTo("ABIERTA");
        assertThat(s.has("esperado")).isFalse();
        assertThat(s.path("resumen").path("porMedioPago").has("EFECTIVO")).isFalse();
    }

    private void rechazada(Respuesta r, String codigo) {
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(422);
        assertThat(r.codigo()).isEqualTo(codigo);
        assertThat(r.cuerpo().has("esperado") || r.cuerpo().has("disponible") || r.cuerpo().has("faltante")).isFalse();
        // El identificador de la sesión y el de la solicitud pueden traer cualquier cifra
        assertThat(r.cuerpo().path("detail").asText()).isNotBlank().doesNotContainPattern("\\d");
        assertThat(sesion(e.token(), sesion).path("estado").asText()).isEqualTo("ABIERTA");
    }

    private void esMonto(JsonNode n, String monto) {
        assertThat(n.isMissingNode()).isFalse();
        assertThat(d(n)).isEqualByComparingTo(monto);
    }

    // ---------- Efectivo esperado reservado ----------

    @Test
    void elCajeroNoVeElEsperadoDeSuSesionAbierta() {
        for (JsonNode s : List.of(sesion(cajero, sesion), get_(S + "actual", cajero).cuerpo(),
                get_("/api/v1/cajas/sesiones", cajero).cuerpo().get(0))) {
            sinEsperado(s);
            esMonto(s.path("fondoInicial"), "100");
            esMonto(s.path("resumen").path("porMedioPago").path("YAPE"), "20");
        }
        assertThat(sesion(cajero, sesion).path("movimientos")).hasSize(2);
        sinEsperado(abrir(cajero("Otro"), caja("CAJA-2"), 50).cuerpo());

        JsonNode s = sesion(e.token(), sesion);
        esMonto(s.path("esperado"), "130");
        esMonto(s.path("resumen").path("porMedioPago").path("EFECTIVO"), "30");
    }

    @Test
    void elErrorDeEfectivoNoDiceCuantoHay() {
        rechazada(movimiento(cajero, sesion, "EGRESO", "GASTO_MENOR", 200, "Gasto", null), "EFECTIVO_INSUFICIENTE");
        rechazada(separar(cajero, sesion, 200, null), "EFECTIVO_INSUFICIENTE");

        Respuesta r = movimiento(e.token(), sesion, "EGRESO", "GASTO_MENOR", 200, "Gasto", null);
        assertThat(r.codigo()).isEqualTo("EFECTIVO_INSUFICIENTE");
        esMonto(r.cuerpo().path("disponible"), "130");
    }

    /** Una operación que siempre falla no puede servir para averiguar cuánto hay: el error no depende del monto. */
    @Test
    void unErrorNoDependeDelEfectivoQueHay() {
        String cerrado = apartado("Viejo", null, null);
        assertThat(post_("/api/v1/fondo-guardado/apartados/" + cerrado + "/cierre", e.token(), Map.of()).estado())
                .isEqualTo(200);
        String largo = "x".repeat(301);
        for (int monto : List.of(100, 200)) {
            assertThat(separar(cajero, sesion, monto, UUID.randomUUID().toString()).estado()).isEqualTo(400);
            assertThat(separar(cajero, sesion, monto, cerrado).codigo()).isEqualTo("APARTADO_CERRADO");
            assertThat(post_(S + sesion + "/separaciones", cajero, Map.of("monto", monto, "motivo", largo)).estado())
                    .isEqualTo(400);
            assertThat(movimiento(cajero, sesion, "EGRESO", "GASTO_MENOR", monto, largo, null).estado()).isEqualTo(400);
        }
        esMonto(sesion(e.token(), sesion).path("esperado"), "130");
        rechazada(separar(cajero, sesion, 200, null), "EFECTIVO_INSUFICIENTE");
        esMonto(fondo().path("saldoTotal"), "0");
    }

    @Test
    void elConteoDeQuienSupervisaNoLeSirveAlCajero() {
        contarOk(e.token(), 130);
        assertThat(sesion(cajero, sesion).path("conteos")).isEmpty();
        assertThat(sesion(e.token(), sesion).path("conteos")).hasSize(1);
        rechazada(cerrar(cajero, sesion, Map.of("contado", 130)), "CONTEO_REQUERIDO");
        contarOk(cajero, 130);
        assertThat(sesion(cajero, sesion).path("conteos")).hasSize(1);
        assertThat(cerrar(cajero, sesion, Map.of("contado", 130)).cuerpo().path("conteos")).hasSize(2);
    }

    @Test
    void conSoloElTotalDelDiaNadaCambia() {
        modoVentas("REPORTE_DIARIO");
        esMonto(sesion(cajero, sesion).path("esperado"), "130");
        esMonto(sesion(cajero, sesion).path("resumen").path("porMedioPago").path("EFECTIVO"), "30");
        Respuesta r = contar(cajero, sesion, 120);
        assertThat(r.estado()).isEqualTo(422);
        assertThat(r.codigo()).isEqualTo("CONTEO_NO_APLICA");
        assertThat(cerrar(cajero, sesion, Map.of("contado", 200)).estado()).isEqualTo(200);
    }

    // ---------- Conteo ----------

    @Test
    void cadaConteoQuedaGuardado() {
        JsonNode primero = contarOk(cajero, 120);
        esMonto(primero.path("esperado"), "130");
        esMonto(primero.path("diferencia"), "-10");
        contarOk(cajero, 130);
        assertThat(vender(cajero, uni, 20, List.of(pago("EFECTIVO", 20)), null).estado()).isEqualTo(201);

        JsonNode abierta = sesion(cajero, sesion);
        sinEsperado(abierta);
        assertThat(abierta.path("conteos")).hasSize(2);
        esMonto(abierta.path("conteos").get(1).path("esperado"), "130");

        contarOk(cajero, 150);
        assertThat(cerrar(cajero, sesion, Map.of("contado", 150)).estado()).isEqualTo(200);
        esMonto(sesion(cajero, sesion).path("esperado"), "150");
        JsonNode conteos = sesion(e.token(), sesion).path("conteos");
        assertThat(conteos).hasSize(3);
        int orden = 1;
        for (String contado : List.of("120", "130", "150")) {
            JsonNode c = conteos.get(orden - 1);
            esMonto(c.path("contado"), contado);
            assertThat(c.path("orden").asInt()).isEqualTo(orden++);
            assertThat(c.path("usuarioId").asText()).isNotBlank();
            assertThat(c.path("fechaHora").asText()).isNotBlank();
        }
        assertThat(contar(cajero, sesion, 150).codigo()).isEqualTo("SESION_CERRADA");
    }

    @Test
    void conteoPorDenominacion() {
        List<Map<String, Object>> desglose = List.of(Map.of("denominacion", 100, "cantidad", 1),
                Map.of("denominacion", 20, "cantidad", 1), Map.of("denominacion", 5, "cantidad", 2));
        Respuesta r = post_(S + sesion + "/conteos", cajero, Map.of("desglose", desglose));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
        esMonto(r.cuerpo().path("contado"), "130");
        assertThat(r.cuerpo().path("desglose").path("5").asInt()).isEqualTo(2);
        for (Map<String, Object> mal : List.<Map<String, Object>>of(Map.of(), Map.of("contado", -1),
                Map.of("contado", 100, "desglose", desglose),
                Map.of("desglose", List.of(Map.of("denominacion", 5, "cantidad", -1))))) {
            Respuesta m = post_(S + sesion + "/conteos", cajero, mal);
            assertThat(m.estado()).as(mal.toString()).isEqualTo(400);
            assertThat(m.cuerpo().toString()).doesNotContain("esperado");
        }
        assertThat(sesion(cajero, sesion).path("conteos")).hasSize(1);
        assertThat(cerrar(cajero, sesion, Map.of("desglose", desglose)).estado()).isEqualTo(200);
    }

    @Test
    void soloCuentaElTitularOQuienSupervisa() {
        planPro();
        String otro = cajero("Otro");
        assertThat(contar(otro, sesion, 130).estado()).isEqualTo(403);
        configurarCaja(Map.of("modoCaja", "COMPARTIDA"));
        assertThat(contar(otro, sesion, 130).estado()).isEqualTo(403);
        assertThat(contar(usuario("Mira", Set.of("CAJA:VER")), sesion, 130).estado()).isEqualTo(403);
        assertThat(contar(cajero, UUID.randomUUID().toString(), 130).estado()).isEqualTo(404);
        assertThat(sesion(e.token(), sesion).path("conteos")).isEmpty();
        contarOk(e.token(), 130);
        List<Map<String, Object>> a = filas(baseDe(e.id()), "SELECT sede_id FROM auditoria "
                + "WHERE accion = 'CAJA.CONTEO_REGISTRADO'");
        assertThat(a).hasSize(1);
        assertThat(a.get(0).get("sede_id")).isNotNull();
    }

    // ---------- Cierre ----------

    @Test
    void sinContarNoCierra() {
        rechazada(cerrar(cajero, sesion, Map.of("contado", 110)), "CONTEO_REQUERIDO");
        rechazada(cerrar(cajero, sesion, Map.of("contado", 130)), "CONTEO_REQUERIDO");
        rechazada(cerrar(cajero, sesion, Map.of("contado", 200, "ventaSinRegistro", 100)), "CONTEO_REQUERIDO");
        contarOk(cajero, 127);
        rechazada(cerrar(cajero, sesion, Map.of("contado", 130)), "CONTEO_REQUERIDO");

        Respuesta falta = cerrar(cajero, sesion, Map.of("contado", 127));
        assertThat(falta.codigo()).isEqualTo("JUSTIFICACION_REQUERIDA");
        configurarCaja(Map.of("toleranciaCaja", 5));
        Respuesta r = cerrar(cajero, sesion, Map.of("contado", 127));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(200);
        assertThat(r.decimal("diferencia")).isEqualByComparingTo("-3");
        esMonto(r.cuerpo().path("esperado"), "130");
        esMonto(r.cuerpo().path("resumen").path("porMedioPago").path("EFECTIVO"), "30");
    }

    @Test
    void soloValeElUltimoConteo() {
        contarOk(cajero, 130);
        contarOk(cajero, 129);
        rechazada(cerrar(cajero, sesion, Map.of("contado", 130)), "CONTEO_REQUERIDO");
        contarOk(cajero, 130);
        assertThat(cerrar(cajero, sesion, Map.of("contado", 130)).estado()).isEqualTo(200);
    }

    @Test
    void unaVentaDespuesDelConteoObligaAContarOtraVez() {
        configurarCaja(Map.of("modoCaja", "COMPARTIDA"));
        contarOk(cajero, 130);
        assertThat(vender(cajero("Otro"), uni, 20, List.of(pago("EFECTIVO", 20)), null).estado()).isEqualTo(201);
        rechazada(cerrar(cajero, sesion, Map.of("contado", 130)), "CONTEO_REQUERIDO");
        contarOk(cajero, 150);
        assertThat(cerrar(cajero, sesion, Map.of("contado", 150)).estado()).isEqualTo(200);
    }

    @Test
    void quienSupervisaCierraSinConteo() {
        Respuesta r = cerrar(e.token(), sesion, Map.of("contado", 130));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(200);
        assertThat(r.decimal("diferencia")).isEqualByComparingTo(BigDecimal.ZERO);
    }

    @Test
    void elCierreEsperaAlConteoEnCurso() throws Exception {
        List<Respuesta> r = aLaVez(fila("caja_sesion", sesion), List.of(), () -> contar(cajero, sesion, 130),
                () -> contar(cajero, sesion, 125), () -> cerrar(cajero, sesion, Map.of("contado", 130)));
        assertThat(r.get(0).cuerpo().path("orden").asInt()).isEqualTo(1);
        assertThat(r.get(1).cuerpo().path("orden").asInt()).isEqualTo(2);
        assertThat(r.get(2).codigo()).isEqualTo("CONTEO_REQUERIDO");
    }

    @Test
    void unaEmpresaYaCreadaRecibeLaTabla() {
        String base = baseDe(e.id());
        sql(base, "DROP TABLE caja_conteo; ALTER TABLE producto DROP COLUMN sin_precio;"
                + " ALTER TABLE modelo DROP COLUMN sin_precio;"
                + " DELETE FROM flyway_schema_history WHERE version IN ('1.74', '1.75')");
        assertThat(migrador.migrar(e.id(), base)).isEqualTo(EsquemaAnterior.ULTIMA);
        contarOk(cajero, 130);
        assertThat(cerrar(cajero, sesion, Map.of("contado", 130)).estado()).isEqualTo(200);
    }
}
