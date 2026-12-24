package pe.gestion.notificaciones;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.tiempo.Fechas;

/**
 * Cambio notificaciones-y-tributos, tareas 4.1 a 4.3: fuentes de vencimientos, bandeja, permisos, anticipación,
 * leídos, descartados y reaparición.
 */
class AvisosBandejaTest extends PruebaNotificaciones {

    private static String dias(int n) {
        return Fechas.hoy().plusDays(n).toString();
    }

    private JsonNode bandeja(String token, String fuente) {
        return exigir(get_(AVISOS + (fuente == null ? "" : "?fuente=" + fuente), token), 200);
    }

    private List<JsonNode> avisos(String token) {
        return lista(bandeja(token, null).path("avisos"));
    }

    private List<JsonNode> de(String token, String fuente) {
        return avisos(token).stream().filter(a -> a.path("fuente").asText().equals(fuente)).toList();
    }

    private String stand(String inicio, Object renta) {
        return exigir(post_(ALQUILERES, e.token(), mapa("direccion", "COBRADO", "contraparte", "Rosa Huamán",
                "espacio", "Stand 2", "inicio", inicio, "diaPago", 5, "renta", renta)), 201).path("id").asText();
    }

    private String deudaProveedor(String nombre, Object monto, String vencimiento) {
        String p = proveedor(nombre);
        exigir(post_("/api/v1/cuentas-por-pagar/deudas-iniciales", e.token(), mapa("proveedorId", p, "monto", monto,
                "emision", dias(-20), "vencimiento", vencimiento, "nota", "Saldo del cuaderno")), 201);
        return p;
    }

    private void ventaAlCredito(Object monto) {
        exigir(put_("/api/v1/parametros/PLAZO_CREDITO_DIAS", e.token(), Map.of("valor", "1")), 200);
        String producto = producto("UNI", 1, 100000);
        String cliente = exigir(post_("/api/v1/clientes", e.token(), Map.of("tipoDocumento", "DNI",
                "numeroDocumento", "4" + e.ruc().substring(4), "nombre", "Doña Carmen")), 201).path("id").asText();
        exigir(post_("/api/v1/ventas", e.token(), Map.of("clienteId", cliente, "lineas",
                List.of(Map.of("productoId", producto, "cantidad", monto)), "pagos", List.of(pago("A_CUENTA", monto)))),
                201);
    }

    private void configurar(Map<String, Object> c) {
        exigir(put_(AVISOS + "/configuracion", e.token(), c), 200);
    }

    // ---------- 4.1 y 4.2 Fuentes y bandeja ----------

    @Test
    void cadaFuenteReuneLoPendienteYOmiteLoPagado() {
        // Gasto fijo con recibo de 196.40 que vence en dos días.
        String luz = gastoOk("nombre", "Luz del local", "categoria", "SERVICIOS", "frecuencia", "MENSUAL", "dia", 15,
                "mesInicio", mes(0), "forma", "RECIBO", "estimado", 180).path("id").asText();
        String recibo = obligacionId(luz, mes(0));
        exigir(recibo(recibo, "monto", 196.40, "vencimiento", dias(2)), 200);
        // Cuota de alquiler vencida, préstamo con cuota en dos días, deuda con proveedor mañana y venta al crédito.
        stand(mes(-1) + "-01", 300);
        prestamoOk("direccion", "RECIBIDO", "contraparte", "Don Pepe", "capital", 1000, "modalidad", "MONTO_FIJO",
                "totalDevolver", 1200, "numeroCuotas", 10, "frecuencia", "SEMANAL", "primerVencimiento", dias(2),
                "destino", "EXTERNO");
        deudaProveedor("Confecciones Rosita", 640, dias(1));
        ventaAlCredito(50);
        // Tributos: IGV-Renta del mes pasado, con anticipación de 30 días para verlo siempre.
        cronograma(periodo(-1), periodo(0));
        exigir(perfil(e.token(), "RMT", periodo(-1), null, null), 200);
        configurar(Map.of("anticipacion", Map.of("TRIBUTO", 30)));

        JsonNode b = bandeja(e.token(), null);
        List<JsonNode> todos = lista(b.path("avisos"));
        assertThat(de(e.token(), "GASTO_FIJO")).singleElement().satisfies(a -> {
            assertThat(a.path("titulo").asText()).isEqualTo("Luz del local");
            assertThat(d(a.path("monto"))).isEqualByComparingTo("196.40");
            assertThat(a.path("vencimiento").asText()).isEqualTo(dias(2));
            assertThat(a.path("vencido").asBoolean()).isFalse();
        });
        assertThat(de(e.token(), "ALQUILER")).isNotEmpty().allSatisfy(a -> {
            assertThat(a.path("contraparte").asText()).isEqualTo("Rosa Huamán");
            assertThat(a.path("titulo").asText()).startsWith("Cobro de alquiler");
        });
        assertThat(de(e.token(), "PRESTAMO")).singleElement().satisfies(a -> {
            assertThat(a.path("contraparte").asText()).isEqualTo("Don Pepe");
            assertThat(d(a.path("monto"))).isEqualByComparingTo("120");
        });
        assertThat(de(e.token(), "CUENTA_POR_PAGAR")).singleElement().satisfies(a -> {
            assertThat(a.path("contraparte").asText()).isEqualTo("Confecciones Rosita");
            assertThat(d(a.path("monto"))).isEqualByComparingTo("640");
        });
        assertThat(de(e.token(), "CUENTA_POR_COBRAR")).singleElement().satisfies(a -> {
            assertThat(a.path("contraparte").asText()).isEqualTo("Doña Carmen");
            assertThat(a.path("vencimiento").asText()).isEqualTo(dias(1));
        });
        assertThat(de(e.token(), "TRIBUTO")).anyMatch(a -> a.path("titulo").asText().equals("IGV-Renta " + periodo(-1)));

        // Lo vencido primero: la cuota de alquiler vencida va antes que la deuda de mañana.
        assertThat(todos.get(0).path("vencido").asBoolean()).isTrue();
        int alquiler = todos.indexOf(de(e.token(), "ALQUILER").get(0));
        int proveedor = todos.indexOf(de(e.token(), "CUENTA_POR_PAGAR").get(0));
        assertThat(alquiler).isLessThan(proveedor);
        assertThat(b.path("noLeidos").asInt()).isEqualTo(todos.size());
        assertThat(lista(b.path("totales"))).filteredOn(t -> t.path("fuente").asText().equals("CUENTA_POR_PAGAR"))
                .singleElement().satisfies(t -> assertThat(d(t.path("monto"))).isEqualByComparingTo("640"));
        assertThat(lista(bandeja(e.token(), "GASTO_FIJO").path("avisos"))).hasSize(1);

        // Pagar el recibo lo saca de la bandeja y baja el contador.
        String banco = banco("BCP Tienda", 1000, null);
        pagarGastoOk(recibo, "monto", 196.40, "origen", "CUENTA", "cuentaId", banco);
        assertThat(de(e.token(), "GASTO_FIJO")).isEmpty();
        assertThat(exigir(get_(AVISOS + "/cantidad-no-leidos", e.token()), 200).path("noLeidos").asInt())
                .isEqualTo(todos.size() - 1);

        // El IGV-Renta marcado como presentado deja de avisarse.
        exigir(marcar(e.token(), "IGV_RENTA", periodo(-1).toString(), Fechas.hoy(), null), 200);
        assertThat(de(e.token(), "TRIBUTO")).noneMatch(a -> a.path("titulo").asText().equals("IGV-Renta " + periodo(-1)));
    }

    @Test
    void cadaUsuarioVeLasFuentesDeSusPermisosYDeModulosActivos() {
        stand(mes(-1) + "-01", 300);
        deudaProveedor("Norte", 200, dias(1));
        ventaAlCredito(80);
        String cajero = usuario("Cajero", Set.of("NOTIFICACIONES:VER", "VENTAS:COBRAR"));
        assertThat(avisos(cajero)).isNotEmpty()
                .allMatch(a -> a.path("fuente").asText().equals("CUENTA_POR_COBRAR"));
        String vendedor = usuario("Vendedor", Set.of("VENTAS:COBRAR"));
        assertThat(get_(AVISOS, vendedor).estado()).isEqualTo(403);

        assertThat(de(e.token(), "CUENTA_POR_PAGAR")).hasSize(1);
        modulo("COMPRAS", false);
        assertThat(de(e.token(), "CUENTA_POR_PAGAR")).isEmpty();
        assertThat(de(e.token(), "ALQUILER")).isNotEmpty();
        modulo("NOTIFICACIONES", false);
        assertThat(get_(AVISOS, e.token()).estado()).isEqualTo(403);
    }

    @Test
    void anticipacionPorFuenteYConfiguracion() {
        JsonNode c = exigir(get_(AVISOS + "/configuracion", e.token()), 200);
        assertThat(c.path("horaResumen").asText()).isEqualTo("07:00");
        assertThat(c.path("anticipacion").path("TRIBUTO").asInt()).isEqualTo(5);
        assertThat(c.path("anticipacion").path("ALQUILER").asInt()).isEqualTo(3);

        deudaProveedor("Lejano", 90, dias(5));
        assertThat(de(e.token(), "CUENTA_POR_PAGAR")).isEmpty();
        configurar(Map.of("anticipacion", Map.of("CUENTA_POR_PAGAR", 5)));
        assertThat(de(e.token(), "CUENTA_POR_PAGAR")).hasSize(1);

        assertThat(put_(AVISOS + "/configuracion", e.token(), Map.of("anticipacion", Map.of("ALQUILER", 45)))
                .estado()).isEqualTo(400);
        assertThat(put_(AVISOS + "/configuracion", e.token(), Map.of("anticipacion", Map.of("OTRA", 2)))
                .estado()).isEqualTo(400);
        assertThat(put_(AVISOS + "/configuracion", e.token(), Map.of("horaResumen", "25:00")).estado())
                .isEqualTo(400);
        c = exigir(put_(AVISOS + "/configuracion", e.token(), Map.of("horaResumen", "06:30")), 200);
        assertThat(c.path("horaResumen").asText()).isEqualTo("06:30");
        assertThat(c.path("anticipacion").path("CUENTA_POR_PAGAR").asInt()).isEqualTo(5);

        String cajero = usuario("Cajero", Set.of("NOTIFICACIONES:VER"));
        assertThat(get_(AVISOS + "/configuracion", cajero).estado()).isEqualTo(403);
    }

    @Test
    void leidosYDescartadosPorUsuarioYReaparicion() {
        String contrato = stand(mes(-1) + "-01", 300);
        String duenio = usuario("Duenio", Set.of("NOTIFICACIONES:VER", "FINANZAS:VER"));
        JsonNode cuota = de(duenio, "ALQUILER").stream()
                .filter(a -> a.path("titulo").asText().contains(mes(-1))).findFirst().orElseThrow();
        BigDecimal antes = d(cuota.path("monto"));

        assertThat(post_(AVISOS + "/" + cuota.path("id").asText() + "/descarte", duenio, null).estado())
                .isEqualTo(204);
        assertThat(avisos(duenio)).noneMatch(a -> a.path("id").asText().equals(cuota.path("id").asText()));
        assertThat(avisos(e.token())).anyMatch(a -> a.path("id").asText().equals(cuota.path("id").asText()));

        int noLeidos = bandeja(e.token(), null).path("noLeidos").asInt();
        assertThat(noLeidos).isPositive();
        assertThat(exigir(post_(AVISOS + "/lectura", e.token(), Map.of("ids", List.of(cuota.path("id").asText()))),
                200).path("marcados").asInt()).isEqualTo(1);
        assertThat(bandeja(e.token(), null).path("noLeidos").asInt()).isEqualTo(noLeidos - 1);
        assertThat(post_(AVISOS + "/lectura", e.token(), Map.of()).estado()).isEqualTo(400);
        exigir(post_(AVISOS + "/lectura", e.token(), Map.of("todos", true)), 200);
        assertThat(bandeja(e.token(), null).path("noLeidos").asInt()).isZero();
        assertThat(avisos(e.token())).allMatch(a -> a.path("leido").asBoolean());

        // Un cargo nuevo cambia el monto: el aviso vuelve para el dueño y como no leído para el administrador.
        exigir(post_(ALQUILERES + "/cuotas/" + cuota(contrato, mes(-1)).path("id").asText() + "/cargos", e.token(),
                mapa("concepto", "Mora acordada", "monto", 25)), 200);
        JsonNode nueva = de(duenio, "ALQUILER").stream()
                .filter(a -> a.path("titulo").asText().contains(mes(-1))).findFirst().orElseThrow();
        assertThat(d(nueva.path("monto"))).isEqualByComparingTo(antes.add(new BigDecimal("25")));
        assertThat(nueva.path("id").asText()).isNotEqualTo(cuota.path("id").asText());
        assertThat(nueva.path("leido").asBoolean()).isFalse();
        assertThat(bandeja(e.token(), null).path("noLeidos").asInt()).isEqualTo(1);

        String ajeno = usuario("Cajero", Set.of("NOTIFICACIONES:VER", "VENTAS:COBRAR"));
        assertThat(post_(AVISOS + "/" + nueva.path("id").asText() + "/descarte", ajeno, null).estado())
                .isEqualTo(404);
    }
}
