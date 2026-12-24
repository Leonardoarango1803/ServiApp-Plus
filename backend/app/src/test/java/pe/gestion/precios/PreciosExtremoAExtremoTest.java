package pe.gestion.precios;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.tiempo.Fechas;

/**
 * Cambio precios-y-promociones, tarea 5.1: una tienda de ropa fija márgenes, ajusta precios tras una compra cara, lanza
 * su campaña con un 3x2, precio por media docena y un cupón, y revisa el balance del día.
 */
class PreciosExtremoAExtremoTest extends PruebaPrecios {

    private JsonNode vender(Map<String, Object> v) {
        return exigir(post_(VENTAS, e.token(), v), 201);
    }

    private JsonNode promocionDelReporte(JsonNode reporte, String nombre) {
        return elementos(reporte.path("promociones")).stream().filter(p -> p.path("nombre").asText().equals(nombre))
                .findFirst().orElseThrow();
    }

    @Test
    void tiendaDeRopaEnFiestasPatrias() {
        String hoy = Fechas.hoy().toString();

        // 1. Margen objetivo: 40 % para la ropa (los polos heredan de la categoría padre).
        String ropa = categoria("Ropa", null);
        String polos = categoria("Polos", ropa);
        exigir(put_(PRECIOS + "/margenes/categorias/" + ropa, e.token(), Map.of("porcentaje", 40)), 200);
        String polo = producto("POLO", 20, 30, polos, 20);
        String medias = producto("MEDIAS", 3, 5, ropa, 50);
        String boxer = producto("BOXER", 5, 10, null, 30);
        assertThat(precio(polo).path("precioSugerido").decimalValue()).isEqualByComparingTo("28.00");
        assertThat(elementos(exigir(get_(PRECIOS + "/margen-bajo?categoriaId=" + ropa, e.token()), 200))).isEmpty();

        // 2. Llega una compra más cara: el costo promedio del polo sube a 23 y su margen cae a 30.43 %.
        ingreso(polo, "COMPRA", 20, 26);
        List<JsonNode> bajos = elementos(exigir(get_(PRECIOS + "/margen-bajo?categoriaId=" + ropa, e.token()), 200));
        assertThat(bajos).extracting(b -> b.path("codigo").asText()).containsExactly("POLO");
        assertThat(bajos.get(0).path("margenReal").decimalValue()).isEqualByComparingTo("30.43");
        assertThat(bajos.get(0).path("precioSugerido").decimalValue()).isEqualByComparingTo("32.20");

        // 3. Lote con el precio sugerido: el polo pasa a 32.20 y el margen bajo queda vacío.
        JsonNode lote = exigir(post_(PRECIOS + "/lotes", e.token(), Map.of("productoIds", List.of(polo),
                "modo", "SUGERIDO", "motivo", "Subió el proveedor")), 201);
        assertThat(lote.path("cambian").asInt()).isEqualTo(1);
        assertThat(precio(polo).path("precio").decimalValue()).isEqualByComparingTo("32.20");
        assertThat(elementos(exigir(get_(PRECIOS + "/margen-bajo", e.token()), 200))).isEmpty();
        assertThat(elementos(exigir(get_(PRECIOS + "/productos/" + polo + "/historial", e.token()), 200)).get(0)
                .path("origen").asText()).isEqualTo("LOTE");

        // 4. Campaña: 15 % en ropa, 3x2 en medias, bóxer a 8.00 desde 6 unidades, y el cupón ROPA10.
        crearPromocion("Fiestas Patrias", "DESCUENTO", Map.of("porcentaje", 15, "categorias", List.of(ropa)));
        crearPromocion("3x2 medias", "NXM", Map.of("lleva", 3, "paga", 2, "productos", List.of(medias)));
        crearPromocion("Bóxer por media docena", "PRECIO_CANTIDAD", Map.of("productos", List.of(boxer),
                "escalas", List.of(Map.of("desde", 6, "precio", 8))));
        crearCupon("ROPA10", "PORCENTAJE", 10, Map.of("tope", 20, "minimo", 50, "limiteUsos", 2));

        // 5. Melany compra un polo con su descuento de personal (20 % = 6.44, mayor que el 15 % = 4.83).
        assertThat(put_("/api/v1/parametros/DESCUENTO_PERSONAL", e.token(), Map.of("valor", "20")).estado())
                .isEqualTo(200);
        String melany = empleado("Melany", "70000002");
        Map<String, Object> dePersonal = venta(List.of(linea(polo, 1)), null, 25.76);
        dePersonal.put("empleadoId", melany);
        dePersonal.put("aplicarDescuentoPersonal", true);
        JsonNode v1 = vender(dePersonal);
        assertThat(v1.path("lineas").get(0).path("origenDescuento").asText()).isEqualTo("PERSONAL");
        assertThat(v1.path("total").decimalValue()).isEqualByComparingTo("25.76");

        // 6. Un cliente lleva 2 polos, 3 medias y 6 bóxer con ROPA10: cada línea recibe su mejor promoción.
        Map<String, Object> grande = venta(List.of(linea(polo, 2), linea(medias, 3), linea(boxer, 6)), "ropa10", null);
        JsonNode previo = exigir(post_(VENTAS + "/calculo", e.token(), grande), 200);
        assertThat(previo.path("lineas").get(0).path("descuento").decimalValue()).isEqualByComparingTo("9.66");
        assertThat(previo.path("lineas").get(1).path("promocion").asText()).isEqualTo("3x2 medias");
        assertThat(previo.path("lineas").get(1).path("descuento").decimalValue()).isEqualByComparingTo("5.00");
        assertThat(previo.path("lineas").get(2).path("descuento").decimalValue()).isEqualByComparingTo("12.00");
        assertThat(previo.path("descuentoCupon").decimalValue()).isEqualByComparingTo("11.27");
        assertThat(previo.path("total").decimalValue()).isEqualByComparingTo("101.47");
        grande.put("pagos", List.of(pago("EFECTIVO", 101.47)));
        JsonNode v2 = vender(grande);
        assertThat(v2.path("descuento").decimalValue()).isEqualByComparingTo("26.66");
        assertThat(v2.path("total").decimalValue()).isEqualByComparingTo("101.47");

        // 7. El segundo uso agota el cupón; anular esa venta lo libera para otro cliente.
        JsonNode v3 = vender(venta(List.of(linea(polo, 2)), "ROPA10", 49.27));
        Respuesta agotado = post_(VENTAS, e.token(), venta(List.of(linea(polo, 2)), "ROPA10", 49.27));
        assertThat(agotado.estado()).isEqualTo(422);
        assertThat(agotado.texto("motivo")).isEqualTo("AGOTADO");
        exigir(post_(VENTAS + "/" + v3.path("id").asText() + "/anulacion", e.token(),
                Map.of("motivo", "El cliente devolvió los polos")), 200);
        vender(venta(List.of(linea(polo, 2)), "ROPA10", 49.27));

        // 8. Balance del día: sin la venta anulada.
        JsonNode reporte = exigir(get_(PROMOCIONES + "/uso?desde=" + hoy + "&hasta=" + hoy, e.token()), 200);
        JsonNode fiestas = promocionDelReporte(reporte, "Fiestas Patrias");
        assertThat(fiestas.path("lineas").asLong()).isEqualTo(2);
        assertThat(fiestas.path("unidades").decimalValue()).isEqualByComparingTo("4");
        assertThat(fiestas.path("descuento").decimalValue()).isEqualByComparingTo("19.32");
        assertThat(promocionDelReporte(reporte, "3x2 medias").path("descuento").decimalValue())
                .isEqualByComparingTo("5.00");
        assertThat(promocionDelReporte(reporte, "Bóxer por media docena").path("unidades").decimalValue())
                .isEqualByComparingTo("6");
        JsonNode ropa10 = reporte.path("cupones").get(0);
        assertThat(ropa10.path("usos").asLong()).isEqualTo(2);
        assertThat(ropa10.path("descuento").decimalValue()).isEqualByComparingTo("16.74");

        JsonNode resumen = exigir(get_(VENTAS + "/resumen?desde=" + hoy + "&hasta=" + hoy, e.token()), 200);
        assertThat(resumen.path("dias").get(0).path("descuentos").decimalValue()).isEqualByComparingTo("59.50");
        assertThat(resumen.path("total").decimalValue()).isEqualByComparingTo("176.50");
    }
}
