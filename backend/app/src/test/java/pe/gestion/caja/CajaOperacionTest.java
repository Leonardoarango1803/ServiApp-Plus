package pe.gestion.caja;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

/** Tareas 3.5 a 3.9 y 2.1: modo de caja, movimientos, cierre en cada modo de ventas, guardado y consultas. */
class CajaOperacionTest extends PruebaCaja {

    private List<JsonNode> movimientos(String sesion) {
        List<JsonNode> r = new java.util.ArrayList<>();
        sesion(e.token(), sesion).path("movimientos").forEach(r::add);
        return r;
    }

    // ---------- Movimientos automáticos y modo de caja ----------

    @Test
    void ventaYAnulacionEnEfectivoConSesionAbierta() {
        String producto = producto("P1", 25, 10);
        String sesion = abrirOk(e.token(), caja("CAJA-1"), 100);
        Respuesta venta = vender(e.token(), producto, 2, List.of(pago("EFECTIVO", 30), pago("YAPE", 20)), null);
        assertThat(venta.estado()).isEqualTo(201);

        JsonNode s = sesion(e.token(), sesion);
        assertThat(d(s.path("esperado"))).isEqualByComparingTo("130");
        assertThat(d(s.path("resumen").path("porMedioPago").path("YAPE"))).isEqualByComparingTo("20");
        JsonNode ingreso = s.path("movimientos").get(0);
        assertThat(ingreso.path("tipo").asText()).isEqualTo("INGRESO");
        assertThat(ingreso.path("referenciaId").asText()).isEqualTo(venta.texto("id"));

        Respuesta anulada = post_("/api/v1/ventas/" + venta.texto("id") + "/anulacion", e.token(),
                Map.of("motivo", "Error de cobro"));
        assertThat(anulada.estado()).isEqualTo(200);
        assertThat(anulada.texto("estado")).isEqualTo("ANULADA");
        s = sesion(e.token(), sesion);
        assertThat(d(s.path("esperado"))).isEqualByComparingTo("100");
        JsonNode egreso = movimientos(sesion).stream()
                .filter(m -> m.path("origen").asText().equals("ANULACION_VENTA") && m.path("efectivo").asBoolean())
                .findFirst().orElseThrow();
        assertThat(egreso.path("tipo").asText()).isEqualTo("EGRESO");
        assertThat(d(egreso.path("monto"))).isEqualByComparingTo("30");
        assertThat(egreso.path("referenciaId").asText()).isEqualTo(venta.texto("id"));
    }

    @Test
    void cajaCompartidaConUnaYConDosSesiones() {
        String producto = producto("P1", 10, 20);
        configurarCaja(Map.of("modoCaja", "COMPARTIDA"));
        String caja1 = caja("CAJA-1");
        String sesion1 = abrirOk(e.token(), caja1, 0);
        String vendedor = usuario("Vendedor", Set.of("VENTAS:VER", "VENTAS:CREAR"));

        assertThat(vender(vendedor, producto, 1, List.of(pago("EFECTIVO", 10)), null).estado()).isEqualTo(201);
        JsonNode m = movimientos(sesion1).get(0);
        assertThat(m.path("usuarioId").asText()).isNotEqualTo(sesion(e.token(), sesion1).path("usuarioId").asText());
        assertThat(d(sesion(e.token(), sesion1).path("esperado"))).isEqualByComparingTo("10");

        String otro = cajero("Otro");
        String caja2 = caja("CAJA-2");
        String sesion2 = abrirOk(otro, caja2, 0);
        Respuesta indeterminada = vender(vendedor, producto, 1, List.of(pago("EFECTIVO", 10)), null);
        assertThat(indeterminada.estado()).isEqualTo(422);
        assertThat(indeterminada.codigo()).isEqualTo("CAJA_NO_DETERMINADA");
        assertThat(vender(vendedor, producto, 1, List.of(pago("EFECTIVO", 10)), caja2).estado()).isEqualTo(201);
        assertThat(d(sesion(e.token(), sesion2).path("esperado"))).isEqualByComparingTo("10");
    }

    @Test
    void cajaPorUsuarioYCajaObligatoria() {
        String producto = producto("P1", 10, 20);
        abrirOk(e.token(), caja("CAJA-1"), 0);
        String vendedor = usuario("Vendedor", Set.of("VENTAS:VER", "VENTAS:CREAR"));

        // POR_USUARIO sin sesión propia y caja no obligatoria: la venta va sin caja
        assertThat(vender(vendedor, producto, 1, List.of(pago("EFECTIVO", 10)), null).estado()).isEqualTo(201);
        assertThat(d(get_("/api/v1/cajas/sesiones?estado=ABIERTA", e.token()).cuerpo().get(0).path("esperado")))
                .isEqualByComparingTo("0");

        configurarCaja(Map.of("cajaObligatoria", true));
        Respuesta rechazada = vender(vendedor, producto, 1, List.of(pago("EFECTIVO", 10)), null);
        assertThat(rechazada.estado()).isEqualTo(422);
        assertThat(rechazada.codigo()).isEqualTo("CAJA_NO_ABIERTA");
        assertThat(vender(vendedor, producto, 1, List.of(pago("YAPE", 10)), null).estado()).isEqualTo(201);

        configurarCaja(Map.of("cajaObligatoria", false));
        assertThat(vender(vendedor, producto, 1, List.of(pago("EFECTIVO", 10)), null).estado()).isEqualTo(201);
    }

    @Test
    void sinModuloCajaLasVentasFuncionanIgual() {
        String producto = producto("P1", 10, 20);
        String sesion = abrirOk(e.token(), caja("CAJA-1"), 0);
        configurarCaja(Map.of("cajaObligatoria", true));
        assertThat(patch_("/api/v1/modulos/CAJA", e.token(), Map.of("activo", false)).estado()).isEqualTo(200);
        assertThat(vender(e.token(), producto, 1, List.of(pago("EFECTIVO", 10)), null).estado()).isEqualTo(201);
        assertThat(patch_("/api/v1/modulos/CAJA", e.token(), Map.of("activo", true)).estado()).isEqualTo(200);
        assertThat(movimientos(sesion)).isEmpty();
    }

    // ---------- Movimientos manuales ----------

    @Test
    void movimientosManualesPagoAdelantoPrestamoYLimite() {
        String leonardo = empleado("Leonardo", "40000001");
        String sesion = abrirOk(e.token(), caja("CAJA-1"), 130);

        Respuesta pago = movimiento(e.token(), sesion, "EGRESO", "PAGO_PERSONAL", 100, "Pago semanal", leonardo);
        assertThat(pago.estado()).isEqualTo(201);
        assertThat(pago.texto("naturaleza")).isEqualTo("PAGO_PERSONAL");
        assertThat(pago.texto("empleadoId")).isEqualTo(leonardo);

        Respuesta sinEmpleado = movimiento(e.token(), sesion, "EGRESO", "ADELANTO_PERSONAL", 10, "Adelanto", null);
        assertThat(sinEmpleado.estado()).isEqualTo(400);
        assertThat(sinEmpleado.cuerpo().path("errores").get(0).path("campo").asText()).isEqualTo("empleadoId");

        Respuesta prestamo = movimiento(e.token(), sesion, "INGRESO", "PRESTAMO_RECIBIDO", 1000,
                "Préstamo de Leo para compras", null);
        assertThat(prestamo.estado()).isEqualTo(201);
        assertThat(prestamo.texto("naturaleza")).isEqualTo("FINANCIAMIENTO");
        JsonNode s = sesion(e.token(), sesion);
        assertThat(d(s.path("esperado"))).isEqualByComparingTo("1030");
        assertThat(d(s.path("resumen").path("ingresosPorNaturaleza").path("FINANCIAMIENTO"))).isEqualByComparingTo("1000");
        assertThat(s.path("resumen").path("porMedioPago").size()).isZero();

        Respuesta excede = movimiento(e.token(), sesion, "EGRESO", "GASTO_MENOR", 2000, "Gasto", null);
        assertThat(excede.estado()).isEqualTo(422);
        assertThat(excede.codigo()).isEqualTo("EFECTIVO_INSUFICIENTE");
        assertThat(excede.decimal("disponible")).isEqualByComparingTo("1030");

        Respuesta sistema = movimiento(e.token(), sesion, "EGRESO", "GUARDADO", 10, "Guardar", null);
        assertThat(sistema.estado()).isEqualTo(400);
    }

    @Test
    void egresoMayorAlEfectivoEnModoDetallado() {
        String sesion = abrirOk(e.token(), caja("CAJA-1"), 130);
        Respuesta r = movimiento(e.token(), sesion, "EGRESO", "GASTO_MENOR", 200, "Compra", null);
        assertThat(r.estado()).isEqualTo(422);
        assertThat(r.decimal("disponible")).isEqualByComparingTo("130");
    }

    @Test
    void gastosDelCuadernoPorNaturaleza() {
        modoVentas("REPORTE_DIARIO");
        String angel = empleado("Ángel", "40000002");
        String leonardo = empleado("Leonardo", "40000003");
        String apartado = apartado("Casa semana 1", 500, null);
        String sesion = abrirOk(e.token(), caja("CAJA-1"), 40.90);

        assertThat(movimiento(e.token(), sesion, "EGRESO", "PAGO_PERSONAL", 280, "Pago Leonardo", leonardo).estado())
                .isEqualTo(201);
        assertThat(movimiento(e.token(), sesion, "EGRESO", "ADELANTO_PERSONAL", 50, "Adelanto Ángel", angel).estado())
                .isEqualTo(201);
        egreso(e.token(), sesion, "GASTO_MENOR", 17, "Encomienda");
        egreso(e.token(), sesion, "GASTO_MENOR", 6, "Cebada");
        egreso(e.token(), sesion, "GASTO_MENOR", 6, "Gaseosa");
        egreso(e.token(), sesion, "SERVICIOS", 20, "Luz y agua");
        egreso(e.token(), sesion, "GASTO_MENOR", 20, "Menú");
        egreso(e.token(), sesion, "INTERES_PRESTAMO", 100, "Interés Sra. Lucy");
        assertThat(separar(e.token(), sesion, 100, apartado).estado()).isEqualTo(201);

        JsonNode resumen = sesion(e.token(), sesion).path("resumen");
        assertThat(d(resumen.path("totalEgresos"))).isEqualByComparingTo("599");
        assertThat(d(resumen.path("gastoNegocio"))).isEqualByComparingTo("449");
        assertThat(d(resumen.path("egresosPorNaturaleza").path("ADELANTO_PERSONAL"))).isEqualByComparingTo("50");
        assertThat(d(resumen.path("egresosPorNaturaleza").path("TRASLADO"))).isEqualByComparingTo("100");
        assertThat(d(apartadoDe(fondo(), apartado).path("saldo"))).isEqualByComparingTo("100");
    }

    @Test
    void separacionDuranteElDiaBajaElEsperadoYSubeElApartado() {
        String apartado = apartado("Casa semana 1", 500, null);
        String sesion = abrirOk(e.token(), caja("CAJA-1"), 300);
        Respuesta r = separar(e.token(), sesion, 100, apartado);
        assertThat(r.estado()).isEqualTo(201);
        assertThat(r.texto("naturaleza")).isEqualTo("TRASLADO");
        assertThat(d(sesion(e.token(), sesion).path("esperado"))).isEqualByComparingTo("200");
        assertThat(d(apartadoDe(fondo(), apartado).path("saldo"))).isEqualByComparingTo("100");
        assertThat(separar(e.token(), sesion, 500, null).codigo()).isEqualTo("EFECTIVO_INSUFICIENTE");
    }

    // ---------- Cierre en DETALLADO o AMBOS ----------

    @Test
    void cierreCuadradoConToleranciaYJustificacion() {
        configurarCaja(Map.of("toleranciaCaja", 5));
        String caja = caja("CAJA-1");

        String s1 = abrirOk(e.token(), caja, 130);
        Respuesta cuadrada = cerrar(e.token(), s1, Map.of("contado", 130));
        assertThat(cuadrada.estado()).isEqualTo(200);
        assertThat(cuadrada.texto("estado")).isEqualTo("CERRADA");
        assertThat(cuadrada.decimal("diferencia")).isEqualByComparingTo("0");
        assertThat(cuadrada.cuerpo().path("deteccionFaltantes").asBoolean()).isTrue();

        Respuesta enCerrada = movimiento(e.token(), s1, "EGRESO", "GASTO_MENOR", 1, "Tarde", null);
        assertThat(enCerrada.estado()).isEqualTo(409);
        assertThat(enCerrada.codigo()).isEqualTo("SESION_CERRADA");

        String s2 = abrirOk(e.token(), caja, 130);
        Respuesta dentro = cerrar(e.token(), s2, Map.of("contado", 127));
        assertThat(dentro.estado()).isEqualTo(200);
        assertThat(dentro.decimal("diferencia")).isEqualByComparingTo("-3");

        String s3 = abrirOk(e.token(), caja, 130);
        Respuesta fuera = cerrar(e.token(), s3, Map.of("contado", 110));
        assertThat(fuera.estado()).isEqualTo(422);
        assertThat(fuera.codigo()).isEqualTo("JUSTIFICACION_REQUERIDA");
        assertThat(fuera.decimal("faltante")).isEqualByComparingTo("20");
        Respuesta justificada = cerrar(e.token(), s3, Map.of("contado", 110, "justificacion", "Vuelto mal dado",
                "observaciones", "Revisar con el cajero"));
        assertThat(justificada.estado()).isEqualTo(200);
        assertThat(justificada.texto("justificacion")).isEqualTo("Vuelto mal dado");
    }

    @Test
    void conteoPorDenominacion() {
        String sesion = abrirOk(e.token(), caja("CAJA-1"), 130);
        Respuesta r = cerrar(e.token(), sesion, Map.of("desglose", List.of(
                Map.of("denominacion", 100, "cantidad", 1), Map.of("denominacion", 20, "cantidad", 1),
                Map.of("denominacion", 5, "cantidad", 2)), "declarados", Map.of("YAPE", 40)));
        assertThat(r.estado()).isEqualTo(200);
        assertThat(r.decimal("contado")).isEqualByComparingTo("130");
        assertThat(r.cuerpo().path("desglose").path("100").asInt()).isEqualTo(1);
        assertThat(r.cuerpo().path("desglose").path("5").asInt()).isEqualTo(2);
        assertThat(d(r.cuerpo().path("declarados").path("YAPE"))).isEqualByComparingTo("40");
    }

    @Test
    void ventasSinGuiaYResumenDeVentas() {
        String producto = producto("GEN", 1648, 2);
        String sesion = abrirOk(e.token(), caja("CAJA-1"), 10.40);
        assertThat(vender(e.token(), producto, 1, List.of(pago("EFECTIVO", 1648)), null).estado()).isEqualTo(201);
        egreso(e.token(), sesion, "PAGO_PERSONAL", 296, "Pago Melany");
        egreso(e.token(), sesion, "GASTO_MENOR", 13.50, "Gastos");

        Respuesta r = cerrar(e.token(), sesion, Map.of("contado", 1638.90, "ventaSinRegistro", 290));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(200);
        assertThat(r.decimal("esperado")).isEqualByComparingTo("1348.90");
        assertThat(r.decimal("ventaSinRegistro")).isEqualByComparingTo("290");
        assertThat(r.decimal("diferencia")).isEqualByComparingTo("0");

        JsonNode dia = get_("/api/v1/ventas/resumen", e.token()).cuerpo().path("dias").get(0);
        assertThat(d(dia.path("porMedioPago").path("EFECTIVO"))).isEqualByComparingTo("1938");
        assertThat(d(dia.path("totalDetallado"))).isEqualByComparingTo("1648");
        assertThat(d(dia.path("ventasSinRegistro"))).isEqualByComparingTo("290");
        assertThat(d(dia.path("total"))).isEqualByComparingTo("1938");
    }

    @Test
    void sobranteNoClasificadoQuedaComoDiferencia() {
        String sesion = abrirOk(e.token(), caja("CAJA-1"), 100);
        Respuesta r = cerrar(e.token(), sesion, Map.of("contado", 115));
        assertThat(r.decimal("diferencia")).isEqualByComparingTo("15");
        assertThat(r.cuerpo().has("ventaSinRegistro")).isFalse();
        assertThat(get_("/api/v1/ventas/resumen", e.token()).cuerpo().path("dias")).isEmpty();
        Respuesta otra = cerrar(e.token(), abrirOk(e.token(), caja("CAJA-2"), 100),
                Map.of("contado", 110, "ventaSinRegistro", 20));
        assertThat(otra.estado()).isEqualTo(400);
    }

    // ---------- Cierre en REPORTE_DIARIO ----------

    @Test
    void cuadreDelCuadernoAlimentaElReporteDiario() {
        modoVentas("REPORTE_DIARIO");
        String caja1 = caja("CAJA-1");
        String sesion = abrirOk(e.token(), caja1, 10.40);
        egreso(e.token(), sesion, "PAGO_PERSONAL", 296, "Pago Melany");
        egreso(e.token(), sesion, "GASTO_MENOR", 13.50, "Gastos");
        Respuesta r = cerrar(e.token(), sesion, Map.of("contado", 1638.90, "declarados", Map.of("YAPE", 594)));
        assertThat(r.estado()).as(r.cuerpo().toString()).isEqualTo(200);
        assertThat(r.decimal("ventasEfectivoCalculadas")).isEqualByComparingTo("1938");
        assertThat(r.cuerpo().path("deteccionFaltantes").asBoolean()).isFalse();
        assertThat(r.cuerpo().has("diferencia")).isFalse();

        String hoy = r.texto("fecha");
        JsonNode reporte = get_("/api/v1/ventas/reportes-diarios?desde=" + hoy + "&hasta=" + hoy, e.token())
                .cuerpo().get(0);
        assertThat(d(reporte.path("pagos").path("EFECTIVO"))).isEqualByComparingTo("1938");
        assertThat(d(reporte.path("pagos").path("YAPE"))).isEqualByComparingTo("594");
        assertThat(d(reporte.path("total"))).isEqualByComparingTo("2532");
        assertThat(reporte.path("historial").get(0).path("sesionId").asText()).isEqualTo(sesion);
        assertThat(reporte.path("historial").get(0).path("origen").asText()).isEqualTo("CIERRE");

        // Segundo cierre del mismo día
        String otro = cajero("Otro");
        String sesion2 = abrirOk(otro, caja("CAJA-2"), 0);
        assertThat(cerrar(otro, sesion2, Map.of("contado", 300)).decimal("ventasEfectivoCalculadas"))
                .isEqualByComparingTo("300");
        reporte = get_("/api/v1/ventas/reportes-diarios/" + reporte.path("id").asText(), e.token()).cuerpo();
        assertThat(d(reporte.path("pagos").path("EFECTIVO"))).isEqualByComparingTo("2238");
        assertThat(d(reporte.path("total"))).isEqualByComparingTo("2832");
        assertThat(reporte.path("historial")).hasSize(2);

        // El registro manual del mismo día se rechaza como duplicado
        Respuesta manual = post_("/api/v1/ventas/reportes-diarios", e.token(), Map.of("total", 10,
                "pagos", List.of(pago("EFECTIVO", 10))));
        assertThat(manual.codigo()).isEqualTo("REPORTE_DUPLICADO");
    }

    @Test
    void prestamoNoCuentaComoVentaYCuadreNegativo() {
        modoVentas("REPORTE_DIARIO");
        String caja = caja("CAJA-1");
        String sesion = abrirOk(e.token(), caja, 0);
        assertThat(movimiento(e.token(), sesion, "INGRESO", "PRESTAMO_RECIBIDO", 1000, "Préstamo de Leo", null)
                .estado()).isEqualTo(201);
        assertThat(cerrar(e.token(), sesion, Map.of("contado", 1500)).decimal("ventasEfectivoCalculadas"))
                .isEqualByComparingTo("500");

        String otra = abrirOk(e.token(), caja, 100);
        Respuesta negativo = cerrar(e.token(), otra, Map.of("contado", 50));
        assertThat(negativo.estado()).isEqualTo(422);
        assertThat(negativo.codigo()).isEqualTo("CUADRE_NEGATIVO");
    }

    /** Cambio gastos-fijos-y-alquileres, tarea 1.1: OTRO_INGRESO solo de ingreso, que no es venta ni financiero. */
    @Test
    void alquilerCobradoEsOtroIngreso() {
        String sesion = abrirOk(e.token(), caja("CAJA-1"), 100);
        Respuesta alquiler = movimiento(e.token(), sesion, "INGRESO", "ALQUILER_COBRADO", 600, "Stand 2", null);
        assertThat(alquiler.estado()).isEqualTo(201);
        assertThat(alquiler.texto("naturaleza")).isEqualTo("OTRO_INGRESO");
        JsonNode s = sesion(e.token(), sesion);
        assertThat(d(s.path("esperado"))).isEqualByComparingTo("700");
        assertThat(d(s.path("resumen").path("ingresosPorNaturaleza").path("OTRO_INGRESO"))).isEqualByComparingTo("600");
        assertThat(s.path("resumen").path("ingresosPorNaturaleza").path("INGRESO_FINANCIERO").isMissingNode()
                || d(s.path("resumen").path("ingresosPorNaturaleza").path("INGRESO_FINANCIERO")).signum() == 0).isTrue();

        // OTRO_INGRESO no es naturaleza de egreso
        Respuesta egreso = post_("/api/v1/listas/CATEGORIA_EGRESO_CAJA", e.token(), Map.of("codigo", "RARO",
                "nombre", "Raro", "atributos", Map.of("naturaleza", "OTRO_INGRESO")));
        assertThat(egreso.estado()).isEqualTo(400);
        assertThat(post_("/api/v1/listas/CATEGORIA_INGRESO_CAJA", e.token(), Map.of("codigo", "PROPINAS",
                "nombre", "Propinas del local", "atributos", Map.of("naturaleza", "OTRO_INGRESO"))).estado())
                .isEqualTo(201);
    }

    @Test
    void alquilerCobradoEnModoReporteDiario() {
        modoVentas("REPORTE_DIARIO");
        String sesion = abrirOk(e.token(), caja("CAJA-1"), 0);
        assertThat(movimiento(e.token(), sesion, "INGRESO", "ALQUILER_COBRADO", 600, "Stand 2", null).estado())
                .isEqualTo(201);
        assertThat(cerrar(e.token(), sesion, Map.of("contado", 1600)).decimal("ventasEfectivoCalculadas"))
                .isEqualByComparingTo("1000");
    }

    // ---------- Guardado al cierre ----------

    @Test
    void guardadoQuedaYRepartoEntreApartados() {
        String caja = caja("CAJA-1");
        String sesion = abrirOk(e.token(), caja, 1141.90);
        Respuesta excede = cerrar(e.token(), sesion, Map.of("contado", 1141.90, "guardado", 1200));
        assertThat(excede.estado()).isEqualTo(422);
        assertThat(excede.codigo()).isEqualTo("GUARDADO_EXCEDE_CONTADO");

        Respuesta r = cerrar(e.token(), sesion, Map.of("contado", 1141.90, "guardado", 1100));
        assertThat(r.decimal("guardado")).isEqualByComparingTo("1100");
        assertThat(r.decimal("queda")).isEqualByComparingTo("41.90");
        assertThat(r.cuerpo().path("movimientos").get(0).path("origen").asText()).isEqualTo("GUARDADO_CIERRE");
        assertThat(d(fondo().path("saldoGeneral"))).isEqualByComparingTo("1100");
        Respuesta siguiente = abrir(e.token(), caja, 41.90);
        assertThat(siguiente.decimal("fondoPropuesto")).isEqualByComparingTo("41.90");

        String apartado = apartado("Casa semana 1", 500, null);
        Map<String, Object> cierre = new HashMap<>(Map.of("contado", 1141.90, "guardado", 1100,
                "apartados", List.of(Map.of("apartadoId", apartado, "monto", 100))));
        String sesion2 = abrirOk(cajero("Otro"), caja("CAJA-2"), 1141.90);
        assertThat(cerrar(e.token(), sesion2, cierre).estado()).isEqualTo(200);
        JsonNode f = fondo();
        assertThat(d(apartadoDe(f, apartado).path("saldo"))).isEqualByComparingTo("100");
        assertThat(d(f.path("saldoGeneral"))).isEqualByComparingTo("2100");
        assertThat(d(f.path("saldoTotal"))).isEqualByComparingTo("2200");
    }

    // ---------- Consultas ----------

    @Test
    void resumenPorNaturalezaVisibilidadYCierresDelDia() {
        modoVentas("REPORTE_DIARIO");
        String cajero = cajero("Cajero");
        String sesion = abrirOk(cajero, caja("CAJA-1"), 0);
        egreso(cajero, sesion, "PAGO_PERSONAL", 296, "Pago");
        egreso(cajero, sesion, "GASTO_MENOR", 13.50, "Gasto");
        assertThat(cerrar(cajero, sesion, Map.of("contado", 1638.90, "guardado", 1600)).estado()).isEqualTo(200);

        JsonNode resumen = sesion(cajero, sesion).path("resumen");
        assertThat(d(resumen.path("egresosPorNaturaleza").path("PAGO_PERSONAL"))).isEqualByComparingTo("296");
        assertThat(d(resumen.path("egresosPorNaturaleza").path("GASTO"))).isEqualByComparingTo("13.50");
        assertThat(d(resumen.path("egresosPorNaturaleza").path("TRASLADO"))).isEqualByComparingTo("1600");
        assertThat(d(resumen.path("gastoNegocio"))).isEqualByComparingTo("309.50");

        String otro = cajero("Otro");
        String ajena = abrirOk(e.token(), caja("CAJA-2"), 50);
        Respuesta denegada = get_("/api/v1/cajas/sesiones/" + ajena, otro);
        assertThat(denegada.estado()).isEqualTo(403);
        assertThat(get_("/api/v1/cajas/sesiones", otro).cuerpo()).isEmpty();
        assertThat(cerrar(otro, ajena, Map.of("contado", 50)).estado()).isEqualTo(403);
        assertThat(cerrar(e.token(), ajena, Map.of("contado", 50)).estado()).isEqualTo(200);

        JsonNode cierres = get_("/api/v1/cajas/sesiones?estado=CERRADA", e.token()).cuerpo();
        assertThat(cierres).hasSize(2);
        for (JsonNode c : cierres) {
            assertThat(c.path("usuarioId").asText()).isNotBlank();
            assertThat(c.has("esperado")).isTrue();
            assertThat(c.has("contado")).isTrue();
            assertThat(c.has("queda")).isTrue();
            assertThat(c.has("movimientos")).isFalse();
        }
        assertThat(get_("/api/v1/cajas/sesiones", cajero).cuerpo()).hasSize(1);
    }
}
