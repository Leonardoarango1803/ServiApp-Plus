package pe.gestion.ventas;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.caja.PruebaCaja;

/** Cambio ventas-por-hora: ventas por hora de Lima y ventas sin hora en el resumen de ventas. */
class VentasPorHoraTest extends PruebaCaja {

    private static final String DIA = "2027-03-10";
    private static final String SIGUIENTE = "2027-03-11";

    private String galleta;

    @BeforeEach
    void preparar() {
        galleta = producto("GALLETA", 5, 1000);
    }

    /** Vende por el monto, múltiplo de 5, y mueve la venta a la fecha y hora de Lima. */
    private String vendidaEn(String fecha, String hora, int monto) {
        Respuesta r = vender(e.token(), galleta, monto / 5, List.of(pago("YAPE", monto)), null);
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
        mover("venta", r.texto("id"), fecha, hora);
        return r.texto("id");
    }

    private void mover(String tabla, String id, String fecha, String hora) {
        sql(baseDe(e.id()), "UPDATE " + tabla + " SET fecha_hora = '" + fecha + "T" + hora + ":00-05:00' WHERE id = '"
                + id + "'");
    }

    private JsonNode resumen(String token, String desde, String hasta, String extra) {
        Respuesta r = get_("/api/v1/ventas/resumen?desde=" + desde + "&hasta=" + hasta + extra, token);
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(200);
        return r.cuerpo();
    }

    private JsonNode resumen() {
        return resumen(e.token(), DIA, DIA, "");
    }

    private static void hora(JsonNode resumen, int posicion, int hora, String total, int ventas, String devoluciones) {
        JsonNode h = resumen.path("porHora").get(posicion);
        assertThat(h).as(resumen.toString()).isNotNull();
        assertThat(h.path("hora").asInt()).isEqualTo(hora);
        assertThat(d(h.path("total"))).isEqualByComparingTo(total);
        assertThat(h.path("ventas").asInt()).isEqualTo(ventas);
        assertThat(d(h.path("devoluciones"))).isEqualByComparingTo(devoluciones);
    }

    @Test
    void unDiaConVentasEnDosHoras() {
        vendidaEn(DIA, "18:00", 25);
        vendidaEn(DIA, "09:10", 40);
        vendidaEn(DIA, "09:59", 60);

        JsonNode r = resumen();
        assertThat(r.path("porHora")).hasSize(2);
        hora(r, 0, 9, "100", 2, "0");
        hora(r, 1, 18, "25", 1, "0");
        assertThat(d(r.path("sinHora"))).isEqualByComparingTo("0");
    }

    @Test
    void laHoraEsLaDeLima() {
        vendidaEn(DIA, "23:30", 30);

        JsonNode r = resumen();
        assertThat(r.path("porHora")).hasSize(1);
        hora(r, 0, 23, "30", 1, "0");
        assertThat(resumen(e.token(), SIGUIENTE, SIGUIENTE, "").path("porHora")).isEmpty();
    }

    @Test
    void laDevolucionRestaEnSuPropiaHora() {
        abrirOk(e.token(), caja("CAJA-1"), 100);
        Respuesta v = vender(e.token(), galleta, 16, List.of(pago("EFECTIVO", 80)), null);
        assertThat(v.estado()).as(v.cuerpo().toString()).isEqualTo(201);
        Respuesta dev = post_("/api/v1/ventas/" + v.texto("id") + "/devoluciones", e.token(),
                Map.of("motivo", "Producto dañado", "lineas", List.of(Map.of(
                        "lineaId", v.cuerpo().path("lineas").get(0).path("id").asText(), "cantidad", 6))));
        assertThat(dev.estado()).as(dev.cuerpo().toString()).isEqualTo(201);
        mover("venta", v.texto("id"), DIA, "10:00");
        mover("venta_devolucion", dev.texto("id"), DIA, "16:00");

        JsonNode r = resumen();
        assertThat(r.path("porHora")).hasSize(2);
        hora(r, 0, 10, "80", 1, "0");
        hora(r, 1, 16, "-30", 0, "30");
        assertThat(d(r.path("total"))).isEqualByComparingTo("50");
        assertThat(d(r.path("sinHora"))).isEqualByComparingTo("0");
    }

    @Test
    void unaVentaAnuladaNoCuenta() {
        vendidaEn(DIA, "11:20", 10);
        Respuesta v = vender(e.token(), galleta, 10, List.of(pago("YAPE", 50)), null);
        Respuesta a = post_("/api/v1/ventas/" + v.texto("id") + "/anulacion", e.token(), Map.of("motivo", "Error"));
        assertThat(a.estado()).as(a.cuerpo().toString()).isEqualTo(200);
        mover("venta", v.texto("id"), DIA, "11:00");

        JsonNode r = resumen();
        assertThat(r.path("porHora")).hasSize(1);
        hora(r, 0, 11, "10", 1, "0");
    }

    @Test
    void variosDiasSumanPorHora() {
        vendidaEn(DIA, "12:00", 20);
        vendidaEn(SIGUIENTE, "12:00", 35);

        JsonNode r = resumen(e.token(), DIA, SIGUIENTE, "");
        assertThat(r.path("porHora")).hasSize(1);
        hora(r, 0, 12, "55", 2, "0");
    }

    @Test
    void cadaUsuarioVeLasHorasDeSusSedes() {
        assertThat(post_("/api/v1/plataforma/empresas/" + e.id() + "/plan", tokenOperador(), Map.of("plan", "PRO"))
                .estado()).isLessThan(300);
        String norte = post_("/api/v1/sedes", e.token(), Map.of("codigo", "NORTE", "nombre", "Norte")).texto("id");
        vendidaEn(DIA, "15:00", 40);
        String enNorte = vendidaEn(DIA, "15:30", 15);
        sql(baseDe(e.id()), "UPDATE venta SET sede_id = '" + norte + "' WHERE id = '" + enNorte + "'");

        String rol = post_("/api/v1/roles", e.token(), Map.of("nombre", "Encargado",
                "permisos", Set.of("VENTAS:VER", "VENTAS:REPORTE"))).texto("id");
        String correo = "encargado" + e.ruc() + "@empresa.test";
        String id = invitarYAceptar(e.token(), Map.of("correo", correo, "nombre", "Encargado",
                "claveTemporal", CLAVE, "roles", Set.of(rol))).texto("id");
        assertThat(put_("/api/v1/usuarios/" + id + "/sedes", e.token(), Map.of("sedeIds", List.of(norte),
                "sedePorDefectoId", norte)).estado()).isEqualTo(200);

        JsonNode r = resumen(tokenEmpresa(correo, CLAVE, e.id()), DIA, DIA, "");
        assertThat(r.path("porHora")).hasSize(1);
        hora(r, 0, 15, "15", 1, "0");
        hora(resumen(), 0, 15, "55", 2, "0");
    }

    @Test
    void elCanalTambienFiltraLasHoras() {
        vendidaEn(DIA, "13:00", 45);
        String porWhatsapp = vendidaEn(DIA, "14:00", 20);
        sql(baseDe(e.id()), "UPDATE venta SET canal = 'WHATSAPP' WHERE id = '" + porWhatsapp + "'");

        JsonNode r = resumen(e.token(), DIA, DIA, "&canal=WHATSAPP");
        assertThat(r.path("porHora")).hasSize(1);
        hora(r, 0, 14, "20", 1, "0");
        assertThat(d(r.path("sinHora"))).isEqualByComparingTo("0");
    }

    @Test
    void lasDevolucionesDeOtraSedeYDeOtroCanalNoRestan() {
        assertThat(post_("/api/v1/plataforma/empresas/" + e.id() + "/plan", tokenOperador(), Map.of("plan", "PRO"))
                .estado()).isLessThan(300);
        String norte = post_("/api/v1/sedes", e.token(), Map.of("codigo", "NORTE", "nombre", "Norte")).texto("id");
        abrirOk(e.token(), caja("CAJA-1"), 100);
        vendidaEn(DIA, "15:00", 40);
        Respuesta v = vender(e.token(), galleta, 10, List.of(pago("EFECTIVO", 50)), null);
        Respuesta dev = post_("/api/v1/ventas/" + v.texto("id") + "/devoluciones", e.token(),
                Map.of("motivo", "Producto dañado", "lineas", List.of(Map.of(
                        "lineaId", v.cuerpo().path("lineas").get(0).path("id").asText(), "cantidad", 4))));
        assertThat(dev.estado()).as(dev.cuerpo().toString()).isEqualTo(201);
        mover("venta", v.texto("id"), DIA, "15:10");
        mover("venta_devolucion", dev.texto("id"), DIA, "15:20");
        String base = baseDe(e.id());
        String principal = filas(base, "SELECT sede_id FROM venta WHERE id <> '" + v.texto("id") + "'")
                .get(0).get("sede_id").toString();
        sql(base, "UPDATE venta SET canal = 'WHATSAPP', sede_id = '" + norte + "' WHERE id = '" + v.texto("id") + "'");
        sql(base, "UPDATE venta_devolucion SET sede_id = '" + norte + "' WHERE id = '" + dev.texto("id") + "'");

        hora(resumen(), 0, 15, "70", 2, "20");
        hora(resumen(e.token(), DIA, DIA, "&sedeId=" + principal), 0, 15, "40", 1, "0");
        hora(resumen(e.token(), DIA, DIA, "&sedeId=" + norte), 0, 15, "30", 1, "20");
        hora(resumen(e.token(), DIA, DIA, "&canal=MOSTRADOR"), 0, 15, "40", 1, "0");
        hora(resumen(e.token(), DIA, DIA, "&canal=WHATSAPP"), 0, 15, "30", 1, "20");
    }

    @Test
    void elTotalDelDiaNoTieneHora() {
        modoVentas("REPORTE_DIARIO");
        reporteDiario(420);

        JsonNode r = resumen();
        assertThat(r.path("porHora").isArray()).isTrue();
        assertThat(r.path("porHora")).isEmpty();
        assertThat(d(r.path("sinHora"))).isEqualByComparingTo("420");
    }

    @Test
    void lasVentasSinRegistroNoTienenHora() {
        vendidaEn(DIA, "17:00", 1650);
        sql(baseDe(e.id()), "INSERT INTO venta_sin_registro (id, sede_id, fecha, medio_pago, monto, sesion_id) "
                + "SELECT gen_random_uuid(), sede_id, '" + DIA + "', 'EFECTIVO', 290, gen_random_uuid() FROM venta");

        JsonNode r = resumen();
        hora(r, 0, 17, "1650", 1, "0");
        assertThat(d(r.path("total"))).isEqualByComparingTo("1940");
        assertThat(d(r.path("sinHora"))).isEqualByComparingTo("290");
    }

    @Test
    void conReporteDiarioYVentasQuedaLaDiferenciaSinHora() {
        modoVentas("AMBOS");
        vendidaEn(DIA, "08:15", 300);
        reporteDiario(380);

        JsonNode r = resumen();
        assertThat(r.path("porHora")).hasSize(1);
        hora(r, 0, 8, "300", 1, "0");
        assertThat(d(r.path("sinHora"))).isEqualByComparingTo("80");
    }

    /** Se registra hoy y se mueve al día de la prueba: un reporte no puede tener fecha futura. */
    private void reporteDiario(int total) {
        Respuesta r = post_("/api/v1/ventas/reportes-diarios", e.token(), Map.of("total", total,
                "pagos", List.of(pago("EFECTIVO", total))));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(201);
        sql(baseDe(e.id()), "UPDATE reporte_diario SET fecha = '" + DIA + "' WHERE id = '" + r.texto("id") + "'");
    }
}
