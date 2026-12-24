package pe.gestion.precios;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.tiempo.Fechas;

/** Cambio precios-y-promociones, tareas 4.1 a 4.3: promociones y cupón en la venta, cálculo previo y reportes. */
class VentasPromocionesTest extends PruebaPrecios {

    private JsonNode calcular(Map<String, Object> venta) {
        return exigir(post_(VENTAS + "/calculo", e.token(), venta), 200);
    }

    private JsonNode cuponPorCodigo(String codigo) {
        return elementos(exigir(get_(CUPONES, e.token()), 200)).stream()
                .filter(c -> c.path("codigo").asText().equalsIgnoreCase(codigo)).findFirst().orElseThrow();
    }

    /** Ropa con "Fiestas Patrias" al 15 % y el cupón BIENVENIDO10 (10 %, tope 20, mínimo 50, 100 usos). */
    private String[] fiestasPatrias() {
        String ropa = categoria("Ropa", null);
        String polos = categoria("Polos", ropa);
        String polo = producto("POLO", 20, 40, polos, 20);
        String gorra = producto("GORRA", 20, 40, null, 20);
        crearPromocion("Fiestas Patrias", "DESCUENTO", Map.of("porcentaje", 15, "categorias", List.of(ropa)));
        crearCupon("BIENVENIDO10", "PORCENTAJE", 10, Map.of("tope", 20, "minimo", 50, "limiteUsos", 100));
        return new String[] {polo, gorra};
    }

    @Test
    void calculoPrevioYVentaConPromocionYCupon() {
        String[] p = fiestasPatrias();
        String polo = p[0], gorra = p[1];

        JsonNode calculo = calcular(venta(List.of(linea(polo, 2)), "bienvenido10", null));
        JsonNode l = calculo.path("lineas").get(0);
        assertThat(l.path("descuento").decimalValue()).isEqualByComparingTo("12.00");
        assertThat(l.path("promocion").asText()).isEqualTo("Fiestas Patrias");
        assertThat(l.path("origenDescuento").asText()).isEqualTo("PROMOCION");
        assertThat(calculo.path("subtotal").decimalValue()).isEqualByComparingTo("80.00");
        assertThat(calculo.path("cupon").path("aplicado").asBoolean()).isTrue();
        assertThat(calculo.path("descuentoCupon").decimalValue()).isEqualByComparingTo("6.80");
        assertThat(calculo.path("total").decimalValue()).isEqualByComparingTo("61.20");
        assertThat(cuponPorCodigo("BIENVENIDO10").path("usos").asLong()).isZero();

        JsonNode minimo = calcular(venta(List.of(linea(gorra, 1)), "BIENVENIDO10", null));
        assertThat(minimo.path("cupon").path("aplicado").asBoolean()).isFalse();
        assertThat(minimo.path("cupon").path("motivo").asText()).isEqualTo("MONTO_MINIMO");
        assertThat(minimo.path("cupon").path("falta").decimalValue()).isEqualByComparingTo("10.00");
        assertThat(minimo.path("total").decimalValue()).isEqualByComparingTo("40.00");

        JsonNode v = exigir(post_(VENTAS, e.token(), venta(List.of(linea(polo, 2)), "BIENVENIDO10", 61.20)), 201);
        assertThat(v.path("subtotal").decimalValue()).isEqualByComparingTo("80.00");
        assertThat(v.path("descuento").decimalValue()).isEqualByComparingTo("12.00");
        assertThat(v.path("cupon").asText()).isEqualTo("BIENVENIDO10");
        assertThat(v.path("descuentoCupon").decimalValue()).isEqualByComparingTo("6.80");
        assertThat(v.path("total").decimalValue()).isEqualByComparingTo("61.20");
        assertThat(v.path("lineas").get(0).path("promocion").asText()).isEqualTo("Fiestas Patrias");
        assertThat(v.path("lineas").get(0).path("origenDescuento").asText()).isEqualTo("PROMOCION");
        assertThat(cuponPorCodigo("BIENVENIDO10").path("usos").asLong()).isEqualTo(1);

        // Cupón no válido al confirmar: se rechaza la venta con el motivo.
        Respuesta noValido = post_(VENTAS, e.token(), venta(List.of(linea(gorra, 1)), "BIENVENIDO10", 40));
        assertThat(noValido.estado()).isEqualTo(422);
        assertThat(noValido.codigo()).isEqualTo("CUPON_NO_VALIDO");
        assertThat(noValido.texto("motivo")).isEqualTo("MONTO_MINIMO");
        assertThat(noValido.decimal("falta")).isEqualByComparingTo("10.00");
        Respuesta noExiste = post_(VENTAS, e.token(), venta(List.of(linea(gorra, 2)), "NOEXISTE", 80));
        assertThat(noExiste.texto("motivo")).isEqualTo("NO_EXISTE");

        // Precio cambiado a mano o descuento manual: sin promoción.
        JsonNode otroPrecio = calcular(venta(List.of(linea(polo, 1, "precioUnitario", 35)), null, null));
        assertThat(otroPrecio.path("lineas").get(0).path("origenDescuento").asText()).isEqualTo("NINGUNO");
        assertThat(otroPrecio.path("total").decimalValue()).isEqualByComparingTo("35.00");
        JsonNode manual = calcular(venta(List.of(linea(polo, 1, "descuento", 1)), null, null));
        assertThat(manual.path("lineas").get(0).path("origenDescuento").asText()).isEqualTo("MANUAL");
        assertThat(manual.path("lineas").get(0).hasNonNull("promocionId")).isFalse();
        assertThat(manual.path("total").decimalValue()).isEqualByComparingTo("39.00");

        // Anular la venta libera el cupón.
        exigir(post_(VENTAS + "/" + v.path("id").asText() + "/anulacion", e.token(), Map.of("motivo", "Prueba")), 200);
        assertThat(cuponPorCodigo("BIENVENIDO10").path("usos").asLong()).isZero();
    }

    @Test
    void cuponNoAcumulableYAgotado() {
        String jabon = producto("JABON", 2, 4.5, null, 50);
        String toalla = producto("TOALLA", 10, 20, null, 50);
        crearPromocion("3x2 jabón", "NXM", Map.of("lleva", 3, "paga", 2, "productos", List.of(jabon)));
        crearCupon("SOLO5", "MONTO", 5, Map.of("acumulable", false, "limiteUsos", 1));

        JsonNode c = calcular(venta(List.of(linea(jabon, 3), linea(toalla, 1)), "SOLO5", null));
        assertThat(c.path("descuento").decimalValue()).isEqualByComparingTo("4.50");
        assertThat(c.path("descuentoCupon").decimalValue()).isEqualByComparingTo("5.00");
        assertThat(c.path("total").decimalValue()).isEqualByComparingTo("24.00");
        assertThat(calcular(venta(List.of(linea(jabon, 3)), "SOLO5", null)).path("cupon").path("motivo").asText())
                .isEqualTo("SIN_LINEAS_APLICABLES");

        String primera = exigir(post_(VENTAS, e.token(), venta(List.of(linea(toalla, 1)), "SOLO5", 15)), 201)
                .path("id").asText();
        Respuesta agotado = post_(VENTAS, e.token(), venta(List.of(linea(toalla, 1)), "SOLO5", 15));
        assertThat(agotado.estado()).isEqualTo(422);
        assertThat(agotado.texto("motivo")).isEqualTo("AGOTADO");
        exigir(post_(VENTAS + "/" + primera + "/anulacion", e.token(), Map.of("motivo", "Prueba")), 200);
        exigir(post_(VENTAS, e.token(), venta(List.of(linea(toalla, 1)), "SOLO5", 15)), 201);
    }

    @Test
    void descuentoDePersonalContraPromocion() {
        assertThat(put_("/api/v1/parametros/DESCUENTO_PERSONAL", e.token(), Map.of("valor", "20")).estado())
                .isEqualTo(200);
        String melany = empleado("Melany", "70000001");
        String prenda = producto("PRENDA", 25, 50, null, 10);
        String jabon = producto("JABON", 2, 4.5, null, 10);
        crearPromocion("Prendas 15", "DESCUENTO", Map.of("porcentaje", 15, "productos", List.of(prenda)));
        crearPromocion("3x2 jabón", "NXM", Map.of("lleva", 3, "paga", 2, "productos", List.of(jabon)));

        Map<String, Object> v = venta(List.of(linea(prenda, 1), linea(jabon, 3)), null, 49);
        v.put("empleadoId", melany);
        v.put("aplicarDescuentoPersonal", true);
        JsonNode venta = exigir(post_(VENTAS, e.token(), v), 201);
        JsonNode lPrenda = venta.path("lineas").get(0);
        assertThat(lPrenda.path("descuento").decimalValue()).isEqualByComparingTo("10.00");
        assertThat(lPrenda.path("origenDescuento").asText()).isEqualTo("PERSONAL");
        assertThat(lPrenda.hasNonNull("promocionId")).isFalse();
        JsonNode lJabon = venta.path("lineas").get(1);
        assertThat(lJabon.path("descuento").decimalValue()).isEqualByComparingTo("4.50");
        assertThat(lJabon.path("origenDescuento").asText()).isEqualTo("PROMOCION");
        assertThat(venta.path("total").decimalValue()).isEqualByComparingTo("49.00");
    }

    @Test
    void sinElModuloNoHayCuponesNiPromociones() {
        String[] p = fiestasPatrias();
        desactivarPrecios();
        Respuesta conCupon = post_(VENTAS, e.token(), venta(List.of(linea(p[0], 2)), "BIENVENIDO10", 61.20));
        assertThat(conCupon.estado()).isEqualTo(422);
        assertThat(conCupon.codigo()).isEqualTo("CUPONES_NO_DISPONIBLES");
        JsonNode v = exigir(post_(VENTAS, e.token(), venta(List.of(linea(p[0], 2)), null, 80)), 201);
        assertThat(v.path("descuento").decimalValue()).isEqualByComparingTo("0");
        assertThat(v.path("lineas").get(0).path("origenDescuento").asText()).isEqualTo("NINGUNO");
    }

    @Test
    void precioProgramadoVencidoSeAplicaAlVender() {
        String martillo = producto("MART-01", 18, 28, null, 10);
        exigir(put_(PRECIOS + "/productos/" + martillo, e.token(), Map.of("precio", 30, "desde",
                Fechas.hoy().plusDays(1).toString())), 200);
        // Simula una tarea atrasada: el cambio queda con fecha de hoy.
        sql(baseDe(e.id()), "UPDATE precio_programado SET desde = DATE '" + Fechas.hoy() + "' WHERE producto_id = '"
                + martillo + "'");
        JsonNode c = calcular(venta(List.of(linea(martillo, 1)), null, null));
        assertThat(c.path("total").decimalValue()).isEqualByComparingTo("30.00");
        assertThat(precio(martillo).path("precio").decimalValue()).isEqualByComparingTo("30");
    }

    @Test
    void descuentosEnElReporteDiarioYEnElResumen() {
        String hoy = Fechas.hoy().toString();
        // Día detallado: 120.00 de descuento de línea y 15.00 de cupón.
        modoVentas("DETALLADO");
        String tv = producto("TV", 300, 400, null, 5);
        crearPromocion("TV 30", "DESCUENTO", Map.of("porcentaje", 30, "productos", List.of(tv)));
        crearCupon("QUINCE", "MONTO", 15, Map.of());
        exigir(post_(VENTAS, e.token(), venta(List.of(linea(tv, 1)), "QUINCE", 265)), 201);
        String anulada = exigir(post_(VENTAS, e.token(), venta(List.of(linea(tv, 1)), null, 280)), 201).path("id").asText();
        exigir(post_(VENTAS + "/" + anulada + "/anulacion", e.token(), Map.of("motivo", "Prueba")), 200);
        JsonNode resumen = exigir(get_(VENTAS + "/resumen?desde=" + hoy + "&hasta=" + hoy, e.token()), 200);
        assertThat(resumen.path("dias").get(0).path("descuentos").decimalValue()).isEqualByComparingTo("135.00");
        assertThat(resumen.path("descuentos").decimalValue()).isEqualByComparingTo("135.00");

        // Con reporte diario, los descuentos del día son los declarados.
        modoVentas("AMBOS");
        assertThat(post_(VENTAS + "/reportes-diarios", e.token(), Map.of("total", 1500, "descuentos", -5,
                "pagos", List.of(pago("EFECTIVO", 1500)))).estado()).isEqualTo(400);
        JsonNode reporte = exigir(post_(VENTAS + "/reportes-diarios", e.token(), Map.of("total", 1500, "descuentos", 45,
                "pagos", List.of(pago("EFECTIVO", 1500)))), 201);
        assertThat(reporte.path("descuentos").decimalValue()).isEqualByComparingTo("45.00");
        resumen = exigir(get_(VENTAS + "/resumen?desde=" + hoy + "&hasta=" + hoy, e.token()), 200);
        assertThat(resumen.path("dias").get(0).path("descuentos").decimalValue()).isEqualByComparingTo("45.00");

        JsonNode corregido = exigir(put_(VENTAS + "/reportes-diarios/" + reporte.path("id").asText(), e.token(),
                Map.of("total", 1500, "descuentos", 50, "pagos", List.of(pago("EFECTIVO", 1500)))), 200);
        assertThat(corregido.path("descuentos").decimalValue()).isEqualByComparingTo("50.00");
        List<JsonNode> historial = new ArrayList<>(elementos(corregido.path("historial")));
        assertThat(historial.get(historial.size() - 1).path("datosAnteriores").path("descuentos").decimalValue())
                .isEqualByComparingTo("45.00");
        // Sin indicar descuentos, el reporte queda en 0.
        JsonNode sinDescuentos = exigir(put_(VENTAS + "/reportes-diarios/" + reporte.path("id").asText(), e.token(),
                Map.of("total", 1500, "pagos", List.of(pago("EFECTIVO", 1500)))), 200);
        assertThat(sinDescuentos.path("descuentos").decimalValue()).isEqualByComparingTo("0");
    }

    @Test
    void balanceDeFiestasPatrias() {
        String[] p = fiestasPatrias();
        String polo = p[0];
        String hoy = Fechas.hoy().toString();
        exigir(post_(VENTAS, e.token(), venta(List.of(linea(polo, 2)), "BIENVENIDO10", 61.20)), 201);
        exigir(post_(VENTAS, e.token(), venta(List.of(linea(polo, 3)), null, 102)), 201);
        String anulada = exigir(post_(VENTAS, e.token(), venta(List.of(linea(polo, 1)), null, 34)), 201)
                .path("id").asText();
        exigir(post_(VENTAS + "/" + anulada + "/anulacion", e.token(), Map.of("motivo", "Prueba")), 200);

        JsonNode r = exigir(get_(PROMOCIONES + "/uso?desde=" + hoy + "&hasta=" + hoy, e.token()), 200);
        assertThat(r.path("promociones")).hasSize(1);
        JsonNode fiestas = r.path("promociones").get(0);
        assertThat(fiestas.path("nombre").asText()).isEqualTo("Fiestas Patrias");
        assertThat(fiestas.path("lineas").asLong()).isEqualTo(2);
        assertThat(fiestas.path("unidades").decimalValue()).isEqualByComparingTo("5");
        assertThat(fiestas.path("descuento").decimalValue()).isEqualByComparingTo("30.00");
        assertThat(r.path("cupones").get(0).path("codigo").asText()).isEqualTo("BIENVENIDO10");
        assertThat(r.path("cupones").get(0).path("usos").asLong()).isEqualTo(1);
        assertThat(r.path("cupones").get(0).path("descuento").decimalValue()).isEqualByComparingTo("6.80");
        assertThat(r.path("descuentoPromociones").decimalValue()).isEqualByComparingTo("30.00");

        String sede = get_("/api/v1/sedes", e.token()).cuerpo().get(0).path("id").asText();
        assertThat(exigir(get_(PROMOCIONES + "/uso?desde=" + hoy + "&hasta=" + hoy + "&sedeId=" + sede, e.token()),
                200).path("promociones")).hasSize(1);
        String ayer = Fechas.hoy().minusDays(1).toString();
        assertThat(exigir(get_(PROMOCIONES + "/uso?desde=" + ayer + "&hasta=" + ayer, e.token()), 200)
                .path("promociones")).isEmpty();
        assertThat(get_(PROMOCIONES + "/uso?desde=" + hoy + "&hasta=" + ayer, e.token()).estado()).isEqualTo(400);
    }
}
