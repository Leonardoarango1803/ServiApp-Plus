package pe.gestion.compras;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * Tarea 8.3: el cuaderno de ingresos del 2026-12-03 de punta a punta. La cajera anota los faltantes de la semana,
 * el encargado envía la lista al dueño por WhatsApp, el dueño compra a Confecciones Rosita (en parte con el fondo,
 * el resto a crédito) y no encuentra el jean, la encomienda llega al terminal y Ángel la trae pagando pasajes y flete
 * desde la caja, la cajera cuenta por partes ("12+14", "8+5+5"), el dueño observa, se recuenta y aprueba; luego se
 * comprueban el stock, el kárdex, la deuda y la caja, y se registra y anula un abono.
 */
class CuadernoExtremoAExtremoTest extends PruebaCompras {

    private static Map<String, Object> conteo(JsonNode linea, String partes) {
        return Map.of("lineaId", linea.path("id").asText(), "partes", partes);
    }

    @Test
    void cuadernoDeIngresosDelTresDeDiciembre() {
        modoVentas("DETALLADO");
        String cajera = usuario("Melany", Set.of("CAJA:VER", "CAJA:OPERAR", "COMPRAS:ANOTAR", "COMPRAS:RECIBIR"));
        String encargado = usuario("Encargado", Set.of("COMPRAS:ANOTAR", "COMPRAS:VER"));
        assertThat(put_("/api/v1/parametros/WHATSAPP_PEDIDOS", e.token(), Map.of("valor", "987111222")).estado())
                .isEqualTo(200);
        assertThat(post_("/api/v1/fondo-guardado/entradas", e.token(), Map.of("categoria", "APORTE_DUENO",
                "monto", 1000, "motivo", "Guardado de la semana")).estado()).isEqualTo(201);
        String polos = exigir(post_("/api/v1/productos", e.token(), Map.of("codigo", "POL-DEP",
                "nombre", "Polos deportivos dama", "unidad", "UND", "costo", 12, "precio", 25)), 201).path("id").asText();
        String shorts = exigir(post_("/api/v1/productos", e.token(), Map.of("codigo", "SHO-VA",
                "nombre", "Shorts varón", "unidad", "UND", "costo", 10, "precio", 20)), 201).path("id").asText();
        String rosita = proveedor("Confecciones Rosita", "whatsapp", "987654321", "lugar", "Gamarra");

        // 1. La lista de la semana, con tallas y colores
        anotar(cajera, "productoId", polos, "cantidad", 26, "colores", List.of("NEGRO", "ROSADO"));
        anotar(cajera, "productoId", shorts, "cantidad", 18, "tallas", List.of("S", "M", "L"));
        anotar(encargado, "descripcion", "Pantalón jean varón clásico", "tallas", List.of("28", "30"),
                "precioReferencia", 60);

        // 2. El encargado la envía al dueño con el mensaje de WhatsApp
        JsonNode pedido = enviar(encargado);
        String pedidoId = pedido.path("id").asText();
        assertThat(pedido.path("numero").asText()).isEqualTo("P-0001");
        JsonNode mensaje = exigir(get_("/api/v1/compras/pedidos/" + pedidoId + "/mensaje", encargado), 200);
        assertThat(mensaje.path("texto").asText()).contains(
                "26 Polos deportivos dama · colores: negro, rosado",
                "18 Shorts varón · tallas: S, M, L",
                "Pantalón jean varón clásico · tallas: 28, 30 · ref. S/ 60.00");
        assertThat(mensaje.path("enlace").asText()).startsWith("https://wa.me/51987111222?text=");

        // 3. El dueño compra polos y shorts; el jean no había
        String lineaPolos = linea(pedido, "Polos deportivos dama").path("id").asText();
        String lineaShorts = linea(pedido, "Shorts varón").path("id").asText();
        String lineaJean = linea(pedido, "Pantalón jean varón clásico").path("id").asText();
        exigir(marcar(lineaJean, "estado", "NO_COMPRADO", "motivo", "NO_HABIA"), 200);

        // 4. Compra mixta: 200 del fondo y el resto a crédito con Rosita
        JsonNode compra = comprarOk(mapa("proveedorId", rosita, "pedidoId", pedidoId, "tipoComprobante", "NOTA_VENTA",
                "numero", "001-778", "pagos", List.of(pagoCompra("FONDO", 200)), "lineas", List.of(
                        lineaCompra(null, 26, 12, "productoId", polos, "pedidoLineaId", lineaPolos),
                        lineaCompra(null, 18, 10, "productoId", shorts, "pedidoLineaId", lineaShorts))));
        assertThat(d(compra.path("total"))).isEqualByComparingTo("492");
        assertThat(d(compra.path("credito"))).isEqualByComparingTo("292");
        JsonNode seguimiento = pedido(pedidoId);
        assertThat(linea(seguimiento, "Polos deportivos dama").path("estado").asText()).isEqualTo("COMPRADO");
        assertThat(linea(seguimiento, "Shorts varón").path("estado").asText()).isEqualTo("COMPRADO");
        String resumen = exigir(get_("/api/v1/compras/pedidos/" + pedidoId + "/resumen", e.token()), 200)
                .path("texto").asText();
        assertThat(resumen).contains("Comprado (2):", "No comprado (1):", "Pantalón jean varón clásico (No había)");
        // El jean pasa al siguiente pedido
        exigir(post_("/api/v1/compras/pedidos/" + pedidoId + "/cierre", e.token(), Map.of("decisiones",
                List.of(Map.of("lineaId", lineaJean, "decision", "TRASLADAR")))), 200);

        // 5. Encomienda Shalom al terminal; Ángel la recoge con pasajes y paga el flete desde la caja
        String caja = caja("CAJA-1");
        String sesion = abrirOk(cajera, caja, 300);
        String angel = empleado("Ángel", "41000001");
        JsonNode rec = recibir(mapa("origen", "ENCOMIENDA", "agencia", "SHALOM", "lugarEntrega", "TERMINAL",
                "guia", "0045-778812", "bultos", 2, "compras", List.of(compra.path("id").asText())));
        String r = rec.path("id").asText();
        exigir(post_("/api/v1/compras/recepciones/" + r + "/llegada-terminal", cajera, null), 200);
        exigir(post_("/api/v1/compras/recepciones/" + r + "/gastos", cajera, Map.of("categoria", "PASAJES_MERCADERIA",
                "monto", 6, "cajaId", caja, "empleadoId", angel, "nota", "Pasajes de Ángel")), 201);
        exigir(post_("/api/v1/compras/recepciones/" + r + "/gastos", cajera, Map.of("categoria", "ENCOMIENDA",
                "monto", 30, "cajaId", caja, "nota", "Flete Shalom")), 201);
        exigir(post_("/api/v1/compras/recepciones/" + r + "/llegada-tienda", cajera, Map.of("recibidoPor", "Ángel",
                "bultosRecibidos", 2)), 200);

        // 6. Conteo a ciegas por partes, con un faltante
        JsonNode ciego = recepcion(r, cajera);
        assertThat(ciego.path("conteoACiegas").asBoolean()).isTrue();
        JsonNode lp = lineaRecepcion(ciego, "Polos deportivos dama");
        JsonNode ls = lineaRecepcion(ciego, "Shorts varón");
        exigir(put_("/api/v1/compras/recepciones/" + r + "/conteo", cajera, Map.of("lineas",
                List.of(conteo(lp, "12+12"), conteo(ls, "8+5+5")))), 200);
        exigir(post_("/api/v1/compras/recepciones/" + r + "/conteo/fin", cajera, null), 200);
        JsonNode revisada = recepcion(r, e.token());
        assertThat(lineaRecepcion(revisada, "Polos deportivos dama").path("comparacion").asText()).isEqualTo("FALTANTE");
        assertThat(lineaRecepcion(revisada, "Shorts varón").path("comparacion").asText()).isEqualTo("COMPLETA");

        // 7. El dueño compara con su foto, observa, se recuenta y aprueba
        exigir(post_("/api/v1/compras/recepciones/" + r + "/observacion", e.token(),
                Map.of("nota", "Cuenten de nuevo los polos, mandé 26")), 200);
        exigir(put_("/api/v1/compras/recepciones/" + r + "/conteo", cajera, Map.of("lineas",
                List.of(conteo(lp, "12+13")))), 200);
        exigir(post_("/api/v1/compras/recepciones/" + r + "/conteo/fin", cajera, null), 200);
        JsonNode aprobada = exigir(post_("/api/v1/compras/recepciones/" + r + "/aprobacion", e.token(),
                Map.of("faltantesALista", List.of(lp.path("id").asText()))), 200);
        assertThat(aprobada.path("estado").asText()).isEqualTo("APROBADA");
        assertThat(d(aprobada.path("costo").path("total"))).isEqualByComparingTo("528");
        assertThat(d(aprobada.path("costo").path("gastoPorUnidad"))).isEqualByComparingTo("0.84");

        // 8. Stock, kárdex, deuda y caja
        assertThat(d(stock(polos).path("total"))).isEqualByComparingTo("25");
        assertThat(d(stock(shorts).path("total"))).isEqualByComparingTo("18");
        JsonNode kardex = get_("/api/v1/inventario/productos/" + polos + "/kardex", e.token()).cuerpo();
        assertThat(kardex.get(kardex.size() - 1).path("documentoRef").asText()).isEqualTo("R-0001");
        assertThat(kardex.get(kardex.size() - 1).path("motivo").asText()).isEqualTo("COMPRA");
        assertThat(d(exigir(get_("/api/v1/proveedores/" + rosita, e.token()), 200).path("deuda")))
                .isEqualByComparingTo("292");
        // La cajera no ve el esperado de su sesión abierta; quien supervisa sí (cambio proteger-arqueo-y-fondo).
        assertThat(sesion(cajera, sesion).has("esperado")).isFalse();
        JsonNode s = sesion(e.token(), sesion);
        assertThat(d(s.path("esperado"))).isEqualByComparingTo("264");
        assertThat(d(s.path("resumen").path("gastoNegocio"))).isEqualByComparingTo("36");
        assertThat(d(fondo().path("saldoGeneral"))).isEqualByComparingTo("800");
        JsonNode l = lista();
        assertThat(l.path("lineas").findValuesAsText("descripcion"))
                .containsExactlyInAnyOrder("Pantalón jean varón clásico", "Polos deportivos dama");
        assertThat(d(linea(l, "Polos deportivos dama").path("cantidad"))).isEqualByComparingTo("1");

        // 9. Abono desde el fondo y su anulación
        JsonNode abono = exigir(post_("/api/v1/cuentas-por-pagar/abonos", e.token(), Map.of("proveedorId", rosita,
                "origen", "FONDO", "monto", 100)), 201);
        assertThat(d(abono.path("deudaProveedor"))).isEqualByComparingTo("192");
        assertThat(d(fondo().path("saldoGeneral"))).isEqualByComparingTo("700");
        exigir(post_("/api/v1/cuentas-por-pagar/abonos/" + abono.path("id").asText() + "/anulacion", e.token(),
                Map.of("motivo", "Monto equivocado")), 200);
        assertThat(d(exigir(get_("/api/v1/proveedores/" + rosita, e.token()), 200).path("deuda")))
                .isEqualByComparingTo("292");
        assertThat(d(fondo().path("saldoGeneral"))).isEqualByComparingTo("800");
    }
}
