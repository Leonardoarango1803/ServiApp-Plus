package pe.gestion.precios;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.tiendaweb.PruebaTiendaWeb;

/** Precio propio por sede (grupo 5): fijar, historial, lote por sede, venta, promoción, margen y tienda web. */
class PreciosSedeTest extends PruebaTiendaWeb {

    private String aeropuerto;
    private String almAeropuerto;

    private void sedeAeropuerto() {
        assertThat(post_("/api/v1/plataforma/empresas/" + e.id() + "/plan", tokenOperador(), Map.of("plan", "PRO"))
                .estado()).isLessThan(300);
        aeropuerto = exigir(post_("/api/v1/sedes", e.token(), Map.of("codigo", "AEROPUERTO", "nombre", "Aeropuerto")),
                201).path("id").asText();
        almAeropuerto = exigir(post_("/api/v1/almacenes", e.token(), Map.of("codigo", "T-AER",
                "nombre", "Tienda Aeropuerto", "tipo", "TIENDA", "sedeId", aeropuerto)), 201).path("id").asText();
    }

    private String url(String producto) {
        return "/api/v1/productos/" + producto + "/precios-sede";
    }

    private JsonNode calculo(String sedeId, String producto) {
        return exigir(post_(VENTAS + "/calculo", e.token(), Map.of("sedeId", sedeId,
                "lineas", List.of(linea(producto, 1)))), 200);
    }

    @Test
    void precioDeSedeHistorialLoteVentaYMargen() {
        sedeAeropuerto();
        String herramientas = categoria("Herramientas", null);
        String martillo = producto("MART-01", 20, 28, herramientas, 10);

        assertThat(put_(url(martillo) + "/" + aeropuerto, e.token(), Map.of("precio", 0)).estado()).isEqualTo(400);
        JsonNode fijado = exigir(put_(url(martillo) + "/" + aeropuerto, e.token(),
                Map.of("precio", 32, "motivo", "Local del aeropuerto")), 200);
        assertThat(fijado).hasSize(1);
        assertThat(fijado.get(0).path("precio").decimalValue()).isEqualByComparingTo("32");
        assertThat(fijado.get(0).path("precioBase").decimalValue()).isEqualByComparingTo("28");

        // La venta propone el precio de la sede; las demás sedes siguen con el base.
        assertThat(calculo(aeropuerto, martillo).path("total").decimalValue()).isEqualByComparingTo("32");
        assertThat(calculo(sede, martillo).path("total").decimalValue()).isEqualByComparingTo("28");

        // Promoción del 10 % en el aeropuerto: sobre 32.
        crearPromocion("Aeropuerto 10", "DESCUENTO", Map.of("porcentaje", 10, "productos", List.of(martillo),
                "sedes", List.of(aeropuerto)));
        assertThat(calculo(aeropuerto, martillo).path("total").decimalValue()).isEqualByComparingTo("28.80");

        // Lote +10 % en la categoría, solo para el aeropuerto: parte de 32 y no toca el base.
        JsonNode lote = exigir(post_(PRECIOS + "/lotes", e.token(), Map.of("categoriaId", herramientas,
                "modo", "PORCENTAJE", "porcentaje", 10, "sedeId", aeropuerto, "motivo", "Temporada")), 201);
        assertThat(lote.path("productos").get(0).path("precioActual").decimalValue()).isEqualByComparingTo("32");
        assertThat(lote.path("productos").get(0).path("precioNuevo").decimalValue()).isEqualByComparingTo("35.20");
        assertThat(precio(martillo).path("precio").decimalValue()).isEqualByComparingTo("28");
        assertThat(exigir(get_(url(martillo), e.token()), 200).get(0).path("precio").decimalValue())
                .isEqualByComparingTo("35.20");

        // Cambio programado en la sede: queda pendiente y no toca el precio vigente.
        String manana = pe.gestion.compartido.tiempo.Fechas.hoy().plusDays(1).toString();
        JsonNode programado = exigir(put_(url(martillo) + "/" + aeropuerto, e.token(),
                Map.of("precio", 36, "desde", manana)), 200);
        assertThat(programado.get(0).path("precio").decimalValue()).isEqualByComparingTo("35.20");
        assertThat(programado.get(0).path("programados")).hasSize(1);
        assertThat(precio(martillo).path("programados")).isEmpty();

        // Margen bajo con el precio de la sede (21 sobre costo 20 = 5 %, objetivo 30 %).
        exigir(put_(url(martillo) + "/" + aeropuerto, e.token(), Map.of("precio", 21)), 200);
        JsonNode bajo = exigir(get_(PRECIOS + "/margen-bajo?sedeId=" + aeropuerto, e.token()), 200);
        assertThat(bajo.findValuesAsText("codigo")).contains("MART-01");
        assertThat(exigir(get_(PRECIOS + "/margen-bajo", e.token()), 200).findValuesAsText("codigo"))
                .doesNotContain("MART-01");

        // Quitar: vuelve el precio base.
        exigir(delete_(url(martillo) + "/" + aeropuerto + "?motivo=Fin", e.token()), 200);
        assertThat(calculo(aeropuerto, martillo).path("lineas").get(0).path("precioUnitario").decimalValue())
                .isEqualByComparingTo("28");
        assertThat(delete_(url(martillo) + "/" + aeropuerto, e.token()).estado()).isEqualTo(404);

        // Historial filtrado por sede: fijar, lote, cambio y quitar, con origen y usuario.
        JsonNode historial = exigir(get_(PRECIOS + "/productos/" + martillo + "/historial?sedeId=" + aeropuerto,
                e.token()), 200);
        assertThat(historial.findValuesAsText("origen")).containsExactly("CAMBIO", "CAMBIO", "LOTE", "CAMBIO");
        assertThat(historial.get(0).path("nuevo").isValueNode()).isFalse();
        assertThat(historial.get(3).path("anterior").isValueNode()).isFalse();
        assertThat(historial.get(3).path("usuarioId").asText()).isNotBlank();
        assertThat(exigir(get_(PRECIOS + "/productos/" + martillo + "/historial?sedeId=" + sede, e.token()), 200))
                .isEmpty();
    }

    @Test
    void tiendaWebConRecojoEnLaSede() {
        sedeAeropuerto();
        String martillo = producto("MART-01", 20, 28, null, 10);
        exigir(post_("/api/v1/inventario/ingresos", e.token(), Map.of("almacenId", almAeropuerto, "motivo", "COMPRA",
                "lineas", List.of(Map.of("productoId", martillo, "cantidad", 10, "costoUnitario", 20)))), 201);
        exigir(put_(url(martillo) + "/" + aeropuerto, e.token(), Map.of("precio", 32)), 200);
        tiendaLista(martillo);
        exigir(put_(TW + "/recojos/" + aeropuerto, e.token(), Map.of("almacenId", almAeropuerto)), 200);
        Map<String, Object> enAeropuerto = Map.of("tipo", "RECOJO", "sedeId", aeropuerto);

        JsonNode carrito = exigir(publico(post(pub("/calculo-carrito")), ipAzar(),
                Map.of("lineas", List.of(lineaPedido(martillo, 1)), "entrega", enAeropuerto)), 200);
        assertThat(carrito.path("total").decimalValue()).isEqualByComparingTo("32");
        JsonNode principal = exigir(publico(post(pub("/calculo-carrito")), ipAzar(),
                Map.of("lineas", List.of(lineaPedido(martillo, 1)), "entrega", recojo())), 200);
        assertThat(principal.path("total").decimalValue()).isEqualByComparingTo("28");

        // El pedido y su venta conservan el precio guardado aunque luego cambie el de la sede.
        JsonNode pedido = registrarOk(pedido("WEB", List.of(lineaPedido(martillo, 1)), enAeropuerto, 32));
        exigir(put_(url(martillo) + "/" + aeropuerto, e.token(), Map.of("precio", 40)), 200);
        String id = idPedido(pedido.path("numero").asText());
        assertThat(detalle(id).path("total").decimalValue()).isEqualByComparingTo("32");
        exigir(post_(PW + "/" + id + "/confirmacion", e.token(), null), 200);
        JsonNode entregado = exigir(post_(PW + "/" + id + "/entrega", e.token(), null), 200);
        assertThat(exigir(get_("/api/v1/ventas/" + entregado.path("ventaId").asText(), e.token()), 200).path("total")
                .decimalValue()).isEqualByComparingTo("32");
    }
}
