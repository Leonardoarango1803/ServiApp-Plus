package pe.gestion.caja;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

import static org.assertj.core.api.Assertions.assertThat;

/** proteger-arqueo-y-fondo: el dinero guardado sale del negocio solo con quien dirige la sede. */
class PermisosFondoTest extends PruebaCaja {

    private static final String F = "/api/v1/fondo-guardado/";

    private String cajero;
    private String encargada;
    private String casa;
    private String sesion;

    /** Fondo con 1200.00 en el saldo general y 300.00 en "Casa"; sesión abierta del cajero con 100.00. */
    @BeforeEach
    void prepararFondo() {
        modoVentas("DETALLADO");
        cajero = cajero("Cajero");
        encargada = usuario("Encargada", Set.of("CAJA:VER", "CAJA:OPERAR", "CAJA:SUPERVISAR"));
        casa = apartado("Casa", 500, null);
        entrada(1200, null);
        entrada(300, casa);
        sesion = abrirOk(cajero, caja("CAJA-1"), 100);
    }

    private void entrada(int monto, String apartado) {
        Map<String, Object> m = new HashMap<>(Map.of("categoria", "APORTE_DUENO", "monto", monto, "motivo", "Aporte"));
        if (apartado != null) m.put("apartadoId", apartado);
        ok(post_(F + "entradas", e.token(), m));
    }

    private static JsonNode ok(Respuesta r) {
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
        return r.cuerpo();
    }

    private Respuesta salida(String token, String categoria, Object monto) {
        return post_(F + "salidas", token, Map.of("categoria", categoria, "monto", monto, "responsable", "Melany",
                "motivo", "Prueba", "banco", "BCP", "numeroOperacion", "1"));
    }

    private Respuesta pasar(String token, String sesion, Object monto, String apartado) {
        Map<String, Object> m = new HashMap<>(Map.of("sesionId", sesion, "monto", monto, "responsable", "Melany",
                "motivo", "Sencillo"));
        if (apartado != null) m.put("apartadoId", apartado);
        return post_(F + "pases-a-caja", token, m);
    }

    /** ACCESO_DENEGADO si depende de la naturaleza; PERMISO_DENEGADO si es el permiso de la ruta. */
    private void denegada(Respuesta r) {
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(403);
        assertThat(r.codigo()).isIn("ACCESO_DENEGADO", "PERMISO_DENEGADO");
        intacto();
    }

    private void intacto() {
        quedan("1200", "300", "100");
    }

    private void quedan(String general, String enCasa, String esperado) {
        JsonNode f = fondo();
        assertThat(d(f.path("saldoGeneral"))).isEqualByComparingTo(general);
        assertThat(d(apartadoDe(f, casa).path("saldo"))).isEqualByComparingTo(enCasa);
        assertThat(d(sesion(e.token(), sesion).path("esperado"))).isEqualByComparingTo(esperado);
    }

    @Test
    void elCajeroSacaSoloParaGastosYMercaderia() {
        sinFinanzas();
        for (String c : List.of("RETIRO_DUENO", "DEPOSITO_BANCO", "PAGO_PRESTAMO", "INTERES_PRESTAMO", "PAGO_PERSONAL")) {
            denegada(salida(cajero, c, 10));
        }
        assertThat(ok(salida(cajero, "GASTO_MENOR", 50)).path("naturaleza").asText()).isEqualTo("GASTO");
        ok(salida(cajero, "COMPRA_MERCADERIA", 50));
        ok(salida(encargada, "RETIRO_DUENO", 50));
        ok(salida(encargada, "DEPOSITO_BANCO", 50));
        quedan("1000", "300", "100");
    }

    @Test
    void depositoAUnaCuentaSinSupervisar() {
        String cuenta = ok(post_("/api/v1/cuentas-dinero", e.token(), Map.of("nombre", "Banco", "tipo", "BANCO",
                "entidad", "BCP"))).path("id").asText();
        Map<String, Object> deposito = Map.of("categoria", "DEPOSITO_BANCO", "monto", 100, "responsable", "Melany",
                "motivo", "Depósito", "numeroOperacion", "1", "cuentaId", cuenta);
        denegada(post_(F + "salidas", cajero, deposito));
        assertThat(filas(baseDe(e.id()), "SELECT 1 FROM cuenta_dinero WHERE saldo <> 0")).isEmpty();
        ok(post_(F + "salidas", encargada, deposito));
        assertThat(filas(baseDe(e.id()), "SELECT 1 FROM cuenta_dinero WHERE saldo = 100")).hasSize(1);
    }

    @Test
    void laNaturalezaDecideEnUnaCategoriaPropia() {
        ok(post_("/api/v1/listas/CATEGORIA_EGRESO_CAJA", e.token(), Map.of("codigo", "PARA_LA_CASA", "nombre",
                "Para la casa", "atributos", Map.of("naturaleza", "RETIRO_DUENO"))));
        denegada(salida(cajero, "PARA_LA_CASA", 10));
        denegada(movimiento(cajero, sesion, "EGRESO", "PARA_LA_CASA", 10, "Casa", null));
        ok(salida(encargada, "PARA_LA_CASA", 10));
    }

    @Test
    void retiroDelDuenoDesdeLaCaja() {
        denegada(movimiento(cajero, sesion, "EGRESO", "RETIRO_DUENO", 20, "Retiro", null));
        modoVentas("REPORTE_DIARIO");
        denegada(movimiento(cajero, sesion, "EGRESO", "RETIRO_DUENO", 20, "Retiro", null));
        modoVentas("DETALLADO");
        ok(movimiento(encargada, sesion, "EGRESO", "RETIRO_DUENO", 20, "Retiro", null));
        ok(movimiento(cajero, sesion, "EGRESO", "GASTO_MENOR", 20, "Gasto", null));
        quedan("1200", "300", "60");
    }

    @Test
    void losApartadosLosMueveQuienConfigura() {
        planPro();
        Map<String, Object> t = Map.of("haciaApartadoId", casa, "monto", 100, "motivo", "Meta");
        denegada(post_(F + "traspasos", cajero, t));
        denegada(post_(F + "traspasos", encargada, t));
        String configura = usuario("Configura", Set.of("CAJA:VER", "CAJA:CONFIGURAR"));
        ok(post_(F + "traspasos", configura, t));
        quedan("1100", "400", "100");
        // Guardar en un apartado desde la caja y sacar de él para un gasto sigue siendo del cajero
        ok(separar(cajero, sesion, 10, casa));
        ok(post_(F + "salidas", cajero, Map.of("categoria", "GASTO_MENOR", "monto", 5, "responsable", "Leo", "motivo",
                "Gasto", "apartadoId", casa)));
        quedan("1100", "405", "90");
    }

    @Test
    void pasoDelFondoALaCaja() {
        JsonNode r = ok(pasar(encargada, sesion, 200, null));
        quedan("1000", "300", "300");
        JsonNode salida = r.path("salida");
        JsonNode ingreso = r.path("ingreso");
        assertThat(salida.path("sesionId").asText()).isEqualTo(sesion);
        assertThat(ingreso.path("referenciaId").asText()).isEqualTo(salida.path("id").asText());
        for (JsonNode m : List.of(salida, ingreso)) assertThat(m.path("naturaleza").asText()).isEqualTo("TRASLADO");
        assertThat(salida.path("categoria").asText()).isEqualTo("GUARDADO");
        assertThat(ingreso.path("categoria").asText()).isEqualTo("REPOSICION_FONDO");

        ok(pasar(encargada, sesion, 100, casa));
        quedan("1000", "200", "400");
        JsonNode resumen = sesion(e.token(), sesion).path("resumen");
        assertThat(resumen.path("porMedioPago")).isEmpty();
        assertThat(d(resumen.path("gastoNegocio"))).isEqualByComparingTo("0");
        assertThat(d(resumen.path("ingresosPorNaturaleza").path("TRASLADO"))).isEqualByComparingTo("300");
        assertThat(filas(baseDe(e.id()), "SELECT 1 FROM auditoria WHERE accion = 'CAJA.FONDO_A_CAJA' "
                + "AND sede_id IS NOT NULL")).hasSize(2);
        // Se deshace separando el mismo monto
        ok(separar(encargada, sesion, 200, null));
        quedan("1200", "200", "200");
    }

    @Test
    void elPasoValeConLaCategoriaApagada() {
        sql(baseDe(e.id()), "UPDATE lista_valor_item SET activo = FALSE WHERE codigo IN ('REPOSICION_FONDO', 'GUARDADO')");
        ok(pasar(encargada, sesion, 200, null));
        quedan("1000", "300", "300");
    }

    @Test
    void unPasoRechazadoNoMueveNada() {
        planPro();
        denegada(pasar(cajero, sesion, 200, null));
        denegada(pasar(usuario("Vigila", Set.of("CAJA:VER", "CAJA:SUPERVISAR")), sesion, 200, null));
        for (Respuesta r : List.of(pasar(encargada, sesion, 1500, null), pasar(encargada, sesion, 301, casa))) {
            assertThat(r.codigo()).isEqualTo("SALDO_INSUFICIENTE");
        }
        for (Map<String, Object> mal : List.<Map<String, Object>>of(
                Map.of("monto", 10, "responsable", "M", "motivo", "x"),
                Map.of("sesionId", sesion, "monto", 0, "responsable", "M", "motivo", "x"),
                Map.of("sesionId", sesion, "monto", 0.001, "responsable", "M", "motivo", "x"),
                Map.of("sesionId", sesion, "monto", 10, "responsable", "M".repeat(121), "motivo", "x"),
                Map.of("sesionId", sesion, "monto", 10, "responsable", "M", "motivo", "x".repeat(301)),
                Map.of("sesionId", sesion, "monto", 10, "motivo", "x"),
                Map.of("sesionId", sesion, "monto", 10, "responsable", "M"))) {
            assertThat(post_(F + "pases-a-caja", encargada, mal).estado()).as(mal.toString()).isEqualTo(400);
        }
        assertThat(pasar(encargada, UUID.randomUUID().toString(), 10, null).estado()).isEqualTo(404);
        intacto();

        assertThat(cerrar(encargada, sesion, Map.of("contado", 100)).estado()).isEqualTo(200);
        assertThat(pasar(encargada, sesion, 200, null).codigo()).isEqualTo("SESION_CERRADA");
        assertThat(d(fondo().path("saldoGeneral"))).isEqualByComparingTo("1200");
    }

    @Test
    void dosPasosALaVezNoSacanMasDeLoQueHay() throws Exception {
        List<Respuesta> r = aLaVez(fila("caja_sesion", sesion), List.of(), () -> pasar(encargada, sesion, 700, null),
                () -> pasar(encargada, sesion, 700, null));
        assertThat(r.get(0).estado()).isEqualTo(201);
        assertThat(r.get(1).codigo()).isEqualTo("SALDO_INSUFICIENTE");
        quedan("500", "300", "800");
    }
}
