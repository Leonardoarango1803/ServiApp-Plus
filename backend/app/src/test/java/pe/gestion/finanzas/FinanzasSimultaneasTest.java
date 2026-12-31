package pe.gestion.finanzas;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.tiempo.Fechas;

/** Cambio cuadrar-finanzas-simultaneas (issue #45): operaciones de finanzas que coinciden. */
class FinanzasSimultaneasTest extends PruebaFinanzas {

    private static final String COBROS = "/api/v1/cuentas-por-cobrar/cobros";

    private String deudor(String dni, String nombre, String producto) {
        String c = exigir(post_("/api/v1/clientes", e.token(), Map.of("tipoDocumento", "DNI", "numeroDocumento", dni,
                "nombre", nombre)), 201).path("id").asText();
        exigir(post_("/api/v1/ventas", e.token(), Map.of("clienteId", c, "lineas", List.of(Map.of("productoId",
                producto, "cantidad", 100)), "pagos", List.of(pago("A_CUENTA", 100)))), 201);
        return c;
    }

    private Supplier<Respuesta> cobrar(String cliente, int monto) {
        return () -> post_(COBROS, e.token(), Map.of("clienteId", cliente, "medioPago", "YAPE", "monto", monto));
    }

    @Test
    void dosCobrosEnLaMismaCuenta() throws Exception {
        String uni = producto("UNI", 1, 1000);
        String rosa = deudor("45678912", "Rosa Huamán", uni);
        String luis = deudor("45678913", "Luis Quispe", uni);
        String bcp = banco("BCP", 1000, Fechas.hoy().toString());
        asociar("YAPE", null, bcp);
        List<Respuesta> r = aLaVez(fila("cuenta_dinero", bcp), List.of(), cobrar(rosa, 40), cobrar(luis, 30));
        exigir(r.get(0), 201);
        exigir(r.get(1), 201);
        assertThat(saldo(bcp)).isEqualByComparingTo("1070");
    }

    @Test
    void unCobroYUnaVentaEnLaMismaCuenta() throws Exception {
        String uni = producto("UNI", 1, 1000);
        String rosa = deudor("45678912", "Rosa Huamán", uni);
        String bcp = banco("BCP", 1000, Fechas.hoy().toString());
        asociar("YAPE", null, bcp);
        List<Respuesta> r = aLaVez(fila("cuenta_dinero", bcp), List.of(), cobrar(rosa, 40),
                () -> vender(e.token(), uni, 25, List.of(pago("YAPE", 25)), null));
        exigir(r.get(0), 201);
        exigir(r.get(1), 201);
        assertThat(saldo(bcp)).isEqualByComparingTo("1065");
    }

    @Test
    void unaVentaConDosMediosDeLaMismaCuenta() {
        medio("PLIN", "Plin");
        String uni = producto("UNI", 1, 1000);
        String bcp = banco("BCP", 1000, Fechas.hoy().toString());
        asociar("YAPE", null, bcp);
        asociar("PLIN", null, bcp);
        exigir(vender(e.token(), uni, 50, List.of(pago("YAPE", 30), pago("PLIN", 20)), null), 201);
        assertThat(saldo(bcp)).isEqualByComparingTo("1050");
    }

    @Test
    void ventaConTarjetaMientrasSeConfirmaElAbono() throws Exception {
        String uni = producto("UNI", 1, 1000);
        String bcp = banco("BCP", 0, Fechas.hoy().toString());
        String pos = pos("Niubiz", 4, 1, bcp);
        asociar("TARJETA", null, pos);
        exigir(vender(e.token(), uni, 100, List.of(pago("TARJETA", 100)), null), 201);
        String l = liquidaciones(pos).get(0).path("id").asText();
        List<Respuesta> r = aLaVez(fila("cuenta_dinero", pos), List.of(),
                () -> vender(e.token(), uni, 50, List.of(pago("TARJETA", 50)), null),
                () -> post_(CUENTAS + "/liquidaciones/" + l + "/confirmacion", e.token(),
                        Map.of("montoRecibido", 96, "fecha", Fechas.hoy().toString())));
        exigir(r.get(0), 201);
        JsonNode confirmada = exigir(r.get(1), 200);
        assertThat(d(confirmada.path("bruto"))).isEqualByComparingTo("150");
        assertThat(d(confirmada.path("comision"))).isEqualByComparingTo("54");
        assertThat(d(cuenta(pos).path("porLiquidar"))).isEqualByComparingTo("0");
        assertThat(saldo(bcp)).isEqualByComparingTo("96");
    }

    @Test
    void confirmarDosVecesLaLiquidacion() throws Exception {
        String uni = producto("UNI", 1, 1000);
        String bcp = banco("BCP", 0, Fechas.hoy().toString());
        String pos = pos("Niubiz", 4, 1, bcp);
        asociar("TARJETA", null, pos);
        exigir(vender(e.token(), uni, 100, List.of(pago("TARJETA", 100)), null), 201);
        String l = liquidaciones(pos).get(0).path("id").asText();
        Supplier<Respuesta> confirmar = () -> post_(CUENTAS + "/liquidaciones/" + l + "/confirmacion", e.token(),
                Map.of("montoRecibido", 96, "fecha", Fechas.hoy().toString()));
        List<Respuesta> r = aLaVez(fila("cuenta_dinero", pos), List.of(), confirmar, confirmar);
        exigir(r.get(0), 200);
        assertThat(saldo(bcp)).isEqualByComparingTo("96");
        assertThat(r.get(1).estado()).isEqualTo(409);
    }

    @Test
    void anularDosVecesUnMovimientoManual() throws Exception {
        String bcp = banco("BCP", 1000, Fechas.hoy().toString());
        String m = exigir(post_(CUENTAS + "/" + bcp + "/movimientos", e.token(), Map.of("tipo", "EGRESO", "categoria",
                "SERVICIOS", "monto", 100, "motivo", "Recibo")), 201).path("id").asText();
        Supplier<Respuesta> anular = () -> post_(CUENTAS + "/movimientos/" + m + "/anulacion", e.token(),
                Map.of("motivo", "Error"));
        List<Respuesta> r = aLaVez(fila("cuenta_dinero", bcp), List.of(), anular, anular);
        exigir(r.get(0), 200);
        assertThat(saldo(bcp)).isEqualByComparingTo("1000");
        assertThat(r.get(1).estado()).isEqualTo(409);
    }

    private String prestamoMensual() {
        return prestamoOk("direccion", "RECIBIDO", "contraparte", "Lucy Quispe", "fechaDesembolso",
                Fechas.hoy().toString(), "capital", 5000, "modalidad", "INTERES_MENSUAL", "interesTipo", "MONTO",
                "interes", 100, "destino", "EXTERNO").path("id").asText();
    }

    @Test
    void anularDosVecesUnPagoDePrestamo() throws Exception {
        String bcp = banco("BCP", 3000, Fechas.hoy().toString());
        String p = prestamoMensual();
        pagarOk(p, "capital", 2000, "origen", "CUENTA", "cuentaId", bcp);
        String pago = filas(baseDe(e.id()), "SELECT id FROM prestamo_pago").get(0).get("id").toString();
        Supplier<Respuesta> anular = () -> post_(PRESTAMOS + "/pagos/" + pago + "/anulacion", e.token(),
                Map.of("motivo", "Error"));
        List<Respuesta> r = aLaVez(fila("prestamo", p), List.of(), anular, anular);
        exigir(r.get(0), 200);
        assertThat(d(prestamo(p).path("capitalPendiente"))).isEqualByComparingTo("5000");
        assertThat(saldo(bcp)).isEqualByComparingTo("3000");
        assertThat(r.get(1).estado()).isEqualTo(409);
    }

    @Test
    void consultarUnPrestamoMientrasSePaga() throws Exception {
        String p = prestamoMensual();
        List<Respuesta> r = aLaVez(fila("prestamo", p), List.of(),
                () -> pagar(p, "capital", 2000, "origen", "EXTERNO"), () -> get_(PRESTAMOS + "/" + p, e.token()));
        exigir(r.get(0), 201);
        JsonNode despues = prestamo(p);
        assertThat(d(despues.path("capitalPendiente"))).isEqualByComparingTo("3000");
        assertThat(d(exigir(r.get(1), 200).path("capitalPendiente"))).isEqualByComparingTo("3000");
    }
}
