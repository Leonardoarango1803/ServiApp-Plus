package pe.gestion.caja;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.tiempo.Fechas;

/** Tareas 4.1 a 4.4 y 2.2: fondo de guardado, salidas, apartados con meta, traspasos, consulta y adelantos. */
class FondoGuardadoTest extends PruebaCaja {

    /** Cierra una sesión de una caja nueva guardando el monto indicado en el saldo general. */
    private String guardar(String codigo, Object monto) {
        String sesion = abrirOk(e.token(), caja(codigo), monto);
        Respuesta r = cerrar(e.token(), sesion, Map.of("contado", monto, "guardado", monto));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(200);
        return sesion;
    }

    private Respuesta salida(Map<String, Object> datos) {
        return post_("/api/v1/fondo-guardado/salidas", e.token(), datos);
    }

    private Respuesta entrada(String apartado, Object monto, String fecha) {
        Map<String, Object> m = new HashMap<>(Map.of("categoria", "APORTE_DUENO", "monto", monto,
                "motivo", "Aporte"));
        if (apartado != null) m.put("apartadoId", apartado);
        if (fecha != null) m.put("fecha", fecha);
        return post_("/api/v1/fondo-guardado/entradas", e.token(), m);
    }

    private BigDecimal sumaMovimientos() {
        JsonNode c = get_("/api/v1/fondo-guardado/movimientos?desde=2020-01-01&hasta=" + Fechas.hoy().plusYears(1),
                e.token()).cuerpo();
        return d(c.path("entradas")).subtract(d(c.path("salidas")));
    }

    @Test
    void guardadoDeVariosDiasYSalidaMayorAlSaldo() {
        String s1 = guardar("CAJA-1", 2050);
        String s2 = guardar("CAJA-2", 650);
        JsonNode f = fondo();
        assertThat(d(f.path("saldoGeneral"))).isEqualByComparingTo("2700");
        JsonNode movs = get_("/api/v1/fondo-guardado/movimientos", e.token()).cuerpo().path("movimientos");
        assertThat(movs).hasSize(2);
        assertThat(movs.get(0).path("sesionId").asText()).isEqualTo(s1);
        assertThat(movs.get(1).path("sesionId").asText()).isEqualTo(s2);
        assertThat(movs.get(0).path("origen").asText()).isEqualTo("GUARDADO_CIERRE");

        Respuesta mayor = salida(Map.of("categoria", "RETIRO_DUENO", "monto", 3000, "responsable", "Dueño",
                "motivo", "Para la casa"));
        assertThat(mayor.estado()).isEqualTo(422);
        assertThat(mayor.codigo()).isEqualTo("SALDO_INSUFICIENTE");
        assertThat(mayor.decimal("disponible")).isEqualByComparingTo("2700");
    }

    @Test
    void depositosPagoAProveedorYDepositoSinOperacion() {
        sinFinanzas();
        guardar("CAJA-1", 3500);
        Respuesta sinOperacion = salida(Map.of("categoria", "DEPOSITO_BANCO", "monto", 100, "responsable", "Melany",
                "banco", "BCP", "motivo", "Depósito"));
        assertThat(sinOperacion.estado()).isEqualTo(400);
        assertThat(sinOperacion.cuerpo().path("errores").get(0).path("campo").asText()).isEqualTo("numeroOperacion");

        Respuesta deposito = salida(Map.of("categoria", "DEPOSITO_BANCO", "monto", 2000, "responsable", "Melany",
                "banco", "BCP", "numeroOperacion", "00123456", "motivo", "Depósito de ventas"));
        assertThat(deposito.estado()).isEqualTo(201);
        assertThat(deposito.texto("naturaleza")).isEqualTo("TRASLADO");
        assertThat(deposito.texto("numeroOperacion")).isEqualTo("00123456");

        Respuesta mercaderia = salida(Map.of("categoria", "COMPRA_MERCADERIA", "monto", 800, "responsable", "Dueño",
                "proveedor", "Distribuidora Lima", "motivo", "Factura a crédito"));
        assertThat(mercaderia.estado()).isEqualTo(201);
        assertThat(mercaderia.texto("naturaleza")).isEqualTo("COMPRA_MERCADERIA");
        assertThat(mercaderia.texto("proveedor")).isEqualTo("Distribuidora Lima");
        assertThat(d(fondo().path("saldoGeneral"))).isEqualByComparingTo("700");

        assertThat(salida(Map.of("categoria", "GUARDADO", "monto", 1, "responsable", "X", "motivo", "X")).estado())
                .isEqualTo(400);
        assertThat(salida(Map.of("categoria", "ADELANTO_PERSONAL", "monto", 1, "responsable", "X", "motivo", "X"))
                .estado()).isEqualTo(400);
        assertThat(sumaMovimientos()).isEqualByComparingTo(d(fondo().path("saldoTotal")));
    }

    @Test
    void aporteSugeridoMetaCumplidaYRetiroDelDueno() {
        String viernes = Fechas.hoy().plusDays(4).toString();
        String casa = apartado("Casa semana 1", 500, viernes);
        JsonNode a = apartadoDe(fondo(), casa);
        assertThat(d(a.path("saldo"))).isEqualByComparingTo("0");
        assertThat(d(a.path("avance"))).isEqualByComparingTo("0");
        assertThat(d(a.path("aporteSugerido"))).isEqualByComparingTo("100");

        // El lunes, después de aportar 100, la sugerencia sigue en 100 para los cuatro días que faltan
        String sesion = abrirOk(e.token(), caja("CAJA-1"), 300);
        assertThat(separar(e.token(), sesion, 100, casa).estado()).isEqualTo(201);
        a = apartadoDe(fondo(), casa);
        assertThat(d(a.path("saldo"))).isEqualByComparingTo("100");
        assertThat(d(a.path("avance"))).isEqualByComparingTo("20");
        assertThat(d(a.path("aporteSugerido"))).isEqualByComparingTo("100");

        // Los aportes de martes a viernes (las fechas futuras no se admiten, se registran hoy)
        for (int i = 1; i <= 4; i++) {
            assertThat(entrada(casa, 100, null).estado()).isEqualTo(201);
        }
        a = apartadoDe(fondo(), casa);
        assertThat(d(a.path("saldo"))).isEqualByComparingTo("500");
        assertThat(d(a.path("avance"))).isEqualByComparingTo("100");
        assertThat(a.path("cumplida").asBoolean()).isTrue();
        assertThat(a.path("cumplidoEn").asText()).isNotBlank();

        Respuesta retiro = salida(Map.of("apartadoId", casa, "categoria", "RETIRO_DUENO", "monto", 500,
                "responsable", "Dueño", "motivo", "Para la casa"));
        assertThat(retiro.estado()).isEqualTo(201);
        assertThat(retiro.texto("naturaleza")).isEqualTo("RETIRO_DUENO");
        JsonNode cerrado = apartadoDe(fondo(), casa);
        assertThat(d(cerrado.path("saldo"))).isEqualByComparingTo("0");
        assertThat(cerrado.path("estado").asText()).isEqualTo("CERRADO");
        assertThat(entrada(casa, 1, null).estado()).isIn(400, 409, 422);
    }

    @Test
    void completarUnaMetaConElSaldoGeneralYCierreDeApartado() {
        guardar("CAJA-1", 1000);
        String casa = apartado("Casa semana 1", 500, null);
        assertThat(post_("/api/v1/fondo-guardado/traspasos", e.token(), Map.of("haciaApartadoId", casa,
                "monto", 400, "motivo", "Primeros días")).estado()).isEqualTo(201);
        BigDecimal total = d(fondo().path("saldoTotal"));

        Respuesta t = post_("/api/v1/fondo-guardado/traspasos", e.token(), Map.of("haciaApartadoId", casa,
                "monto", 100, "motivo", "Completar la meta"));
        assertThat(t.estado()).isEqualTo(201);
        JsonNode f = fondo();
        assertThat(d(apartadoDe(f, casa).path("saldo"))).isEqualByComparingTo("500");
        assertThat(apartadoDe(f, casa).path("cumplida").asBoolean()).isTrue();
        assertThat(d(f.path("saldoGeneral"))).isEqualByComparingTo("500");
        assertThat(d(f.path("saldoTotal"))).isEqualByComparingTo(total);

        Respuesta conSaldo = post_("/api/v1/fondo-guardado/apartados/" + casa + "/cierre", e.token(), Map.of());
        assertThat(conSaldo.codigo()).isEqualTo("APARTADO_CON_SALDO");
        String otro = apartado("Vacaciones", null, null);
        Respuesta cierre = post_("/api/v1/fondo-guardado/apartados/" + otro + "/cierre", e.token(), Map.of());
        assertThat(cierre.estado()).isEqualTo(200);
        assertThat(cierre.texto("estado")).isEqualTo("CERRADO");
        assertThat(sumaMovimientos()).isEqualByComparingTo(d(fondo().path("saldoTotal")));
    }

    @Test
    void adondeFueLoGuardado() {
        sinFinanzas();
        guardar("CAJA-1", 9000);
        salida(Map.of("categoria", "DEPOSITO_BANCO", "monto", 3000, "responsable", "Melany", "banco", "BCP",
                "numeroOperacion", "1", "motivo", "Depósito"));
        salida(Map.of("categoria", "DEPOSITO_BANCO", "monto", 2000, "responsable", "Melany", "banco", "BCP",
                "numeroOperacion", "2", "motivo", "Depósito"));
        salida(Map.of("categoria", "COMPRA_MERCADERIA", "monto", 1200, "responsable", "Dueño", "motivo", "Factura"));
        salida(Map.of("categoria", "SERVICIOS", "monto", 300, "responsable", "Dueño", "motivo", "Alquiler"));
        salida(Map.of("categoria", "RETIRO_DUENO", "monto", 2000, "responsable", "Dueño", "motivo", "Casa"));

        String hoy = Fechas.hoy().toString();
        JsonNode c = get_("/api/v1/fondo-guardado/movimientos?desde=" + hoy + "&hasta=" + hoy, e.token()).cuerpo();
        JsonNode r = c.path("salidasPorNaturaleza");
        assertThat(d(r.path("TRASLADO"))).isEqualByComparingTo("5000");
        assertThat(d(r.path("COMPRA_MERCADERIA"))).isEqualByComparingTo("1200");
        assertThat(d(r.path("GASTO"))).isEqualByComparingTo("300");
        assertThat(d(r.path("RETIRO_DUENO"))).isEqualByComparingTo("2000");
        assertThat(d(c.path("salidas"))).isEqualByComparingTo("8500");

        String cajero = usuario("SoloVer", java.util.Set.of("CAJA:VER"));
        assertThat(get_("/api/v1/fondo-guardado", cajero).estado()).isEqualTo(200);
        assertThat(post_("/api/v1/fondo-guardado/salidas", cajero, Map.of("categoria", "RETIRO_DUENO", "monto", 1,
                "responsable", "X", "motivo", "X")).estado()).isEqualTo(403);
    }

    // ---------- Adelantos al personal ----------

    @Test
    void adelantosPendientesCesadoYCese() {
        String angel = empleado("Ángel", "40000010");
        String sesion = abrirOk(e.token(), caja("CAJA-1"), 200);
        Respuesta mov = movimiento(e.token(), sesion, "EGRESO", "ADELANTO_PERSONAL", 50, "Adelanto", angel);
        assertThat(mov.estado()).isEqualTo(201);

        JsonNode adelantos = get_("/api/v1/personal/empleados/" + angel + "/adelantos", e.token()).cuerpo();
        assertThat(adelantos.path("adelantos")).hasSize(1);
        JsonNode a = adelantos.path("adelantos").get(0);
        assertThat(d(a.path("monto"))).isEqualByComparingTo("50");
        assertThat(d(a.path("saldo"))).isEqualByComparingTo("50");
        assertThat(a.path("estado").asText()).isEqualTo("PENDIENTE");
        assertThat(a.path("movimientoCajaId").asText()).isEqualTo(mov.texto("id"));

        movimiento(e.token(), sesion, "EGRESO", "ADELANTO_PERSONAL", 30, "Otro adelanto", angel);
        adelantos = get_("/api/v1/personal/empleados/" + angel + "/adelantos", e.token()).cuerpo();
        assertThat(adelantos.path("adelantos")).hasSize(2);
        assertThat(d(adelantos.path("totalPendiente"))).isEqualByComparingTo("80");

        Respuesta cese = post_("/api/v1/personal/empleados/" + angel + "/cese", e.token(),
                Map.of("fecha", Fechas.hoy().toString(), "motivo", "Renuncia"));
        assertThat(cese.estado()).isEqualTo(200);
        assertThat(cese.texto("estado")).isEqualTo("CESADO");
        assertThat(cese.decimal("adelantosPendientes")).isEqualByComparingTo("80");
        assertThat(d(get_("/api/v1/personal/empleados/" + angel + "/adelantos", e.token()).cuerpo()
                .path("totalPendiente"))).isEqualByComparingTo("80");

        Respuesta cesado = movimiento(e.token(), sesion, "EGRESO", "ADELANTO_PERSONAL", 10, "Adelanto", angel);
        assertThat(cesado.estado()).isEqualTo(422);
        assertThat(cesado.codigo()).isEqualTo("EMPLEADO_CESADO");
        // El egreso rechazado no deja movimiento en la caja
        assertThat(sesion(e.token(), sesion).path("movimientos")).hasSize(2);
    }

    @Test
    void sinModuloPersonalNoSeIndicaEmpleado() {
        String angel = empleado("Ángel", "40000011");
        String sesion = abrirOk(e.token(), caja("CAJA-1"), 200);
        assertThat(patch_("/api/v1/modulos/PERSONAL", e.token(), Map.of("activo", false)).estado()).isEqualTo(200);
        Respuesta r = movimiento(e.token(), sesion, "EGRESO", "PAGO_PERSONAL", 50, "Pago", angel);
        assertThat(r.estado()).isEqualTo(422);
        assertThat(r.codigo()).isEqualTo("PERSONAL_NO_DISPONIBLE");
        assertThat(movimiento(e.token(), sesion, "EGRESO", "ADELANTO_PERSONAL", 50, "Adelanto", angel).codigo())
                .isEqualTo("PERSONAL_NO_DISPONIBLE");
        assertThat(movimiento(e.token(), sesion, "EGRESO", "PAGO_PERSONAL", 50, "Pago", null).estado()).isEqualTo(201);
    }
}
