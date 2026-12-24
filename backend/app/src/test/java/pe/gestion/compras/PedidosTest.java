package pe.gestion.compras;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.tiempo.Fechas;

/** Tareas 4.1 a 4.6: lista de faltantes, sugerencias, envío y mensaje, seguimiento, cierre, anulación y trazabilidad. */
class PedidosTest extends PruebaCompras {

    private String cajera() {
        return usuario("Cajera", Set.of("COMPRAS:ANOTAR"));
    }

    private static Map<String, Object> decision(String linea, String decision, String motivo) {
        return mapa("lineaId", linea, "decision", decision, "motivo", motivo);
    }

    @Test
    void anotarDuranteLaSemanaYQuitarLineas() {
        String cajera = cajera();
        JsonNode polo = anotar(cajera, "descripcion", "Polo varón cuello redondo");
        anotar(e.token(), "descripcion", "Short chalis dama");
        JsonNode l = lista();
        assertThat(l.path("estado").asText()).isEqualTo("ABIERTA");
        assertThat(l.path("lineas")).hasSize(2);
        assertThat(l.path("lineas").get(0).path("anotadoPor").asText()).isNotBlank();
        assertThat(l.path("lineas").get(0).path("anotadoPor").asText())
                .isNotEqualTo(l.path("lineas").get(1).path("anotadoPor").asText());
        assertThat(l.path("lineas").get(0).path("anotadoEn").asText()).isNotBlank();

        // Una línea anotada por error se borra
        assertThat(delete_("/api/v1/compras/pedidos/lineas/" + polo.path("id").asText(), cajera).estado())
                .isEqualTo(204);
        assertThat(lista().path("lineas")).hasSize(1);
        // Quien solo anota no marca ni ve otras cosas
        assertThat(get_("/api/v1/compras", cajera).estado()).isEqualTo(403);
    }

    @Test
    void tallasColoresYProductoVinculado() {
        JsonNode jean = anotar(e.token(), "descripcion", "Pantalón jean varón clásico", "tallas", List.of("28", "30"));
        assertThat(jean.path("tallas").toString()).isEqualTo("[\"28\",\"30\"]");
        assertThat(jean.path("cantidad").isMissingNode() || jean.path("cantidad").isNull()).isTrue();

        JsonNode polo = anotar(e.token(), "descripcion", "Polo varón", "colores", List.of("rojo", "verde", "negro"),
                "cantidad", 12, "precioReferencia", 45);
        assertThat(polo.path("colores")).hasSize(3);
        assertThat(d(polo.path("cantidad"))).isEqualByComparingTo("12");
        assertThat(d(polo.path("precioReferencia"))).isEqualByComparingTo("45");

        String p = exigir(post_("/api/v1/productos", e.token(), Map.of("codigo", "POL-001",
                "nombre", "Polo básico blanco", "unidad", "UND", "costo", 15, "precio", 30)), 201).path("id").asText();
        JsonNode vinculada = anotar(e.token(), "productoId", p, "cantidad", 24);
        assertThat(vinculada.path("descripcion").asText()).isEqualTo("Polo básico blanco");
        assertThat(vinculada.path("productoCodigo").asText()).isEqualTo("POL-001");
    }

    @Test
    void sugerenciasPorStockMinimo() {
        String p = exigir(post_("/api/v1/productos", e.token(), Map.of("codigo", "POL-001",
                "nombre", "Polo básico blanco", "unidad", "UND", "costo", 15, "precio", 30, "stockMinimo", 20)), 201)
                .path("id").asText();
        String q = exigir(post_("/api/v1/productos", e.token(), Map.of("codigo", "SHO-001",
                "nombre", "Short chalis", "unidad", "UND", "costo", 10, "precio", 20, "stockMinimo", 5)), 201)
                .path("id").asText();
        post_("/api/v1/inventario/ingresos", e.token(), Map.of("almacenId", tienda, "motivo", "INVENTARIO_INICIAL",
                "lineas", List.of(Map.of("productoId", p, "cantidad", 6, "costoUnitario", 15))));

        JsonNode s = exigir(get_("/api/v1/compras/listas/" + sede + "/sugerencias", e.token()), 200);
        assertThat(s).hasSize(2);
        assertThat(s.get(0).path("productoId").asText()).isEqualTo(p);
        assertThat(d(s.get(0).path("falta"))).isEqualByComparingTo("14");

        anotar(e.token(), "productoId", p, "cantidad", 10);
        s = exigir(get_("/api/v1/compras/listas/" + sede + "/sugerencias", e.token()), 200);
        assertThat(s).hasSize(1);
        assertThat(s.get(0).path("productoId").asText()).isEqualTo(q);

        JsonNode l = exigir(post_("/api/v1/compras/listas/" + sede + "/sugerencias", e.token(), null), 200);
        assertThat(l.path("lineas")).hasSize(2);
        JsonNode agregada = linea(l, "Short chalis");
        assertThat(agregada.path("productoId").asText()).isEqualTo(q);
        assertThat(d(agregada.path("cantidad"))).isEqualByComparingTo("5");
    }

    @Test
    void elMinimoPorSedeIgnoraOtrasSedes() {
        String otraSede = exigir(post_("/api/v1/sedes", e.token(), Map.of("codigo", "SEDE-2", "nombre", "Tienda Norte")),
                201).path("id").asText();
        String otroAlmacen = exigir(post_("/api/v1/almacenes", e.token(), Map.of("codigo", "ALM-N",
                "nombre", "Tienda Norte", "tipo", "TIENDA", "sedeId", otraSede)), 201).path("id").asText();
        String p = exigir(post_("/api/v1/productos", e.token(), Map.of("codigo", "POL-001",
                "nombre", "Polo básico blanco", "unidad", "UND", "costo", 15, "precio", 30, "stockMinimo", 20)), 201)
                .path("id").asText();
        post_("/api/v1/inventario/ingresos", e.token(), Map.of("almacenId", tienda, "motivo", "INVENTARIO_INICIAL",
                "lineas", List.of(Map.of("productoId", p, "cantidad", 15, "costoUnitario", 15))));
        post_("/api/v1/inventario/ingresos", e.token(), Map.of("almacenId", otroAlmacen, "motivo", "INVENTARIO_INICIAL",
                "lineas", List.of(Map.of("productoId", p, "cantidad", 50, "costoUnitario", 15))));
        JsonNode s = exigir(get_("/api/v1/compras/listas/" + sede + "/sugerencias", e.token()), 200);
        assertThat(s).hasSize(1);
        assertThat(d(s.get(0).path("stock"))).isEqualByComparingTo("15");
        assertThat(d(s.get(0).path("falta"))).isEqualByComparingTo("5");
        assertThat(exigir(get_("/api/v1/compras/listas/" + otraSede + "/sugerencias", e.token()), 200)).isEmpty();
    }

    @Test
    void lineasAnotadasEnParaleloAlEnvioNoSePierden() throws Exception {
        anotar(e.token(), "descripcion", "Polo inicial");
        java.util.concurrent.ExecutorService hilos = java.util.concurrent.Executors.newFixedThreadPool(6);
        try {
            List<java.util.concurrent.Future<Respuesta>> anotadas = new java.util.ArrayList<>();
            for (int i = 0; i < 8; i++) {
                String descripcion = "Paralela " + i;
                anotadas.add(hilos.submit(() -> post_("/api/v1/compras/listas/" + sede + "/lineas", e.token(),
                        Map.of("descripcion", descripcion))));
                if (i == 3) {
                    anotadas.add(hilos.submit(() -> post_("/api/v1/compras/listas/" + sede + "/envio", e.token(),
                            Map.of())));
                }
            }
            for (var f : anotadas) {
                assertThat(f.get().estado()).as(f.get().cuerpo().toString()).isIn(200, 201);
            }
        } finally {
            hilos.shutdown();
        }
        JsonNode enviado = exigir(get_("/api/v1/compras/pedidos?sedeId=" + sede, e.token()), 200)
                .path("contenido").get(0);
        int enPedido = pedido(enviado.path("id").asText()).path("lineas").size();
        int enLista = lista().path("lineas").size();
        assertThat(enPedido + enLista).isEqualTo(9);
        assertThat(enPedido).isGreaterThanOrEqualTo(1);
        // El mensaje del pedido tiene exactamente sus líneas
        String texto = exigir(get_("/api/v1/compras/pedidos/" + enviado.path("id").asText() + "/mensaje", e.token()),
                200).path("texto").asText();
        assertThat(texto.split("\n• ").length - 1).isEqualTo(enPedido);
    }

    @Test
    void envioMensajeYDestinos() {
        Respuesta vacia = post_("/api/v1/compras/listas/" + sede + "/envio", e.token(), Map.of());
        assertThat(vacia.estado()).isEqualTo(422);
        assertThat(vacia.codigo()).isEqualTo("LISTA_VACIA");

        anotar(e.token(), "descripcion", "Polo varón", "colores", List.of("ROJO", "VERDE", "NEGRO"), "cantidad", 12,
                "precioReferencia", 45);
        anotar(e.token(), "descripcion", "Pantalón jean varón clásico", "tallas", List.of("28", "30"));
        assertThat(put_("/api/v1/parametros/WHATSAPP_PEDIDOS", e.token(), Map.of("valor", "51987111222")).estado())
                .isEqualTo(200);
        JsonNode p = enviar(e.token());
        assertThat(p.path("numero").asText()).isEqualTo("P-0001");
        assertThat(p.path("estado").asText()).isEqualTo("ENVIADO");
        assertThat(p.path("destino").asText()).isEqualTo("DUENO");
        assertThat(p.path("fecha").asText()).isEqualTo(Fechas.hoy().toString());
        assertThat(p.path("lineas")).hasSize(2);
        assertThat(p.path("lineas").findValuesAsText("estado")).containsOnly("PENDIENTE");
        JsonNode nueva = lista();
        assertThat(nueva.path("id").asText()).isNotEqualTo(p.path("id").asText());
        assertThat(nueva.path("lineas")).isEmpty();

        JsonNode m = exigir(get_("/api/v1/compras/pedidos/" + p.path("id").asText() + "/mensaje", e.token()), 200);
        String texto = m.path("texto").asText();
        assertThat(texto).startsWith("Pedido de mercadería");
        assertThat(texto).contains("Pedido P-0001 del ");
        assertThat(texto).contains("12 Polo varón · colores: rojo, verde, negro · ref. S/ 45.00");
        assertThat(texto).contains("Pantalón jean varón clásico · tallas: 28, 30");
        String enlace = m.path("enlace").asText();
        assertThat(enlace).startsWith("https://wa.me/51987111222?text=");
        assertThat(URLDecoder.decode(enlace.substring(enlace.indexOf("=") + 1), StandardCharsets.UTF_8))
                .isEqualTo(texto);

        // Sin número configurado el enlace deja elegir el contacto
        assertThat(put_("/api/v1/parametros/WHATSAPP_PEDIDOS", e.token(), Map.of("valor", "")).estado())
                .isEqualTo(200);
        m = exigir(get_("/api/v1/compras/pedidos/" + p.path("id").asText() + "/mensaje", e.token()), 200);
        assertThat(m.path("enlace").asText()).startsWith("https://wa.me/?text=");

        // Pedido directo al proveedor: va a su WhatsApp
        String rosita = proveedor("Confecciones Rosita", "whatsapp", "987 654 321");
        anotar(e.token(), "descripcion", "Blusa");
        JsonNode p2 = enviar(e.token(), "destino", "PROVEEDOR", "proveedorId", rosita);
        assertThat(p2.path("numero").asText()).isEqualTo("P-0002");
        assertThat(p2.path("proveedor").asText()).isEqualTo("Confecciones Rosita");
        m = exigir(get_("/api/v1/compras/pedidos/" + p2.path("id").asText() + "/mensaje", e.token()), 200);
        assertThat(m.path("enlace").asText()).startsWith("https://wa.me/51987654321?text=");
    }

    @Test
    void seguimientoResumenYCierre() {
        String producto = exigir(post_("/api/v1/productos", e.token(), Map.of("codigo", "POL-001",
                "nombre", "Polo básico blanco", "unidad", "UND", "costo", 15, "precio", 30)), 201).path("id").asText();
        anotar(e.token(), "productoId", producto, "cantidad", 24);
        anotar(e.token(), "descripcion", "Short chalis dama");
        anotar(e.token(), "descripcion", "Polo varón", "cantidad", 12, "colores", List.of("ROJO"));
        anotar(e.token(), "descripcion", "Casaca");
        JsonNode p = enviar(e.token());
        String id = p.path("id").asText();

        JsonNode comprado = exigir(marcar(linea(p, "Polo básico blanco").path("id").asText(), "estado", "COMPRADO"),
                200);
        assertThat(comprado.path("estado").asText()).isEqualTo("COMPRADO");
        assertThat(d(comprado.path("cantidadComprada"))).isEqualByComparingTo("24");
        assertThat(pedido(id).path("estado").asText()).isEqualTo("EN_COMPRA");

        String shortId = linea(p, "Short chalis dama").path("id").asText();
        Respuesta sinMotivo = marcar(shortId, "estado", "NO_COMPRADO");
        assertThat(sinMotivo.estado()).isEqualTo(400);
        assertThat(sinMotivo.cuerpo().path("errores").get(0).path("campo").asText()).isEqualTo("motivo");
        JsonNode noHay = exigir(marcar(shortId, "estado", "NO_COMPRADO", "motivo", "YA_NO_FABRICAN"), 200);
        assertThat(noHay.path("estado").asText()).isEqualTo("NO_COMPRADO");
        assertThat(noHay.path("motivoNoCompra").asText()).isEqualTo("YA_NO_FABRICAN");
        assertThat(noHay.path("marcadoPor").asText()).isNotBlank();

        String poloVaron = linea(p, "Polo varón").path("id").asText();
        JsonNode parcial = exigir(marcar(poloVaron, "estado", "COMPRADO", "cantidad", 8, "costoUnitario", 20), 200);
        assertThat(parcial.path("estado").asText()).isEqualTo("COMPRADO_PARCIAL");
        assertThat(d(parcial.path("pendiente"))).isEqualByComparingTo("4");

        JsonNode resumen = exigir(get_("/api/v1/compras/pedidos/" + id + "/resumen", e.token()), 200);
        String texto = resumen.path("texto").asText();
        assertThat(texto).contains("Comprado (1):", "Comprado en parte (1):", "No comprado (1):", "Pendiente (1):");
        assertThat(texto).contains("Short chalis dama (Ya no lo fabrican)");
        assertThat(texto).contains("Polo varón: 8 de 12, faltan 4");

        // Anular un pedido con seguimiento no se permite
        Respuesta anular = post_("/api/v1/compras/pedidos/" + id + "/anulacion", e.token(), Map.of("motivo", "x"));
        assertThat(anular.estado()).isEqualTo(422);

        String casaca = linea(p, "Casaca").path("id").asText();
        Respuesta falta = post_("/api/v1/compras/pedidos/" + id + "/cierre", e.token(),
                Map.of("decisiones", List.of(decision(poloVaron, "TRASLADAR", null))));
        assertThat(falta.estado()).isEqualTo(422);
        assertThat(falta.codigo()).isEqualTo("DECISION_FALTANTE");
        assertThat(falta.cuerpo().path("lineas").toString()).contains(shortId, casaca);

        JsonNode cerrado = exigir(post_("/api/v1/compras/pedidos/" + id + "/cierre", e.token(), Map.of("decisiones",
                List.of(decision(poloVaron, "TRASLADAR", null), decision(casaca, "TRASLADAR", null),
                        decision(shortId, "DESISTIR", "Ya no lo fabrican")))), 200);
        assertThat(cerrado.path("estado").asText()).isEqualTo("CERRADO");
        JsonNode corto = linea(cerrado, "Short chalis dama");
        assertThat(corto.path("estado").asText()).isEqualTo("DESISTIDO");
        assertThat(corto.path("motivoDecision").asText()).isEqualTo("Ya no lo fabrican");
        assertThat(linea(cerrado, "Polo varón").path("decision").asText()).isEqualTo("TRASLADAR");

        JsonNode l = lista();
        assertThat(l.path("lineas")).hasSize(2);
        JsonNode trasladado = linea(l, "Polo varón");
        assertThat(d(trasladado.path("cantidad"))).isEqualByComparingTo("4");
        assertThat(trasladado.path("origenLineaId").asText()).isEqualTo(poloVaron);
        assertThat(trasladado.path("colores").toString()).isEqualTo("[\"ROJO\"]");
        assertThat(trasladado.path("vecesEnPedidos").asInt()).isEqualTo(1);

        // Una línea trasladada se quita con motivo y queda desistida
        String t = trasladado.path("id").asText();
        assertThat(delete_("/api/v1/compras/pedidos/lineas/" + t, e.token()).estado()).isEqualTo(400);
        assertThat(delete_("/api/v1/compras/pedidos/lineas/" + t + "?motivo=Descontinuado", e.token())
                .estado()).isEqualTo(204);
        JsonNode desistida = linea(lista(), "Polo varón");
        assertThat(desistida.path("estado").asText()).isEqualTo("DESISTIDO");
        assertThat(lineasActivas(lista())).hasSize(1);

        JsonNode desistidos = exigir(get_("/api/v1/compras/pedidos/desistidos?sedeId=" + sede, e.token()), 200);
        assertThat(desistidos).hasSize(2);
        assertThat(desistidos.findValuesAsText("pedido")).contains("P-0001", "Lista abierta");
        assertThat(desistidos.findValuesAsText("motivo")).contains("Ya no lo fabrican", "Descontinuado");
        assertThat(desistidos.get(0).path("decididoPor").asText()).isNotBlank();
    }

    @Test
    void todoCompradoCierraSinDecisionesYListadoConAvance() {
        anotar(e.token(), "descripcion", "Polo", "cantidad", 5);
        anotar(e.token(), "descripcion", "Short");
        JsonNode p = enviar(e.token());
        for (JsonNode l : p.path("lineas")) {
            exigir(marcar(l.path("id").asText(), "estado", "COMPRADO"), 200);
        }
        JsonNode enCompra = exigir(get_("/api/v1/compras/pedidos?estado=EN_COMPRA&sedeId=" + sede, e.token()), 200);
        assertThat(enCompra.path("contenido")).hasSize(1);
        JsonNode item = enCompra.path("contenido").get(0);
        assertThat(item.path("numero").asText()).isEqualTo("P-0001");
        assertThat(item.path("destino").asText()).isEqualTo("DUENO");
        assertThat(item.path("enviadoEn").asText()).isNotBlank();
        assertThat(item.path("avance").path("comprados").asInt()).isEqualTo(2);

        JsonNode c = exigir(post_("/api/v1/compras/pedidos/" + p.path("id").asText() + "/cierre", e.token(),
                Map.of()), 200);
        assertThat(c.path("estado").asText()).isEqualTo("CERRADO");
        assertThat(lista().path("lineas")).isEmpty();
    }

    @Test
    void anularPedidoEnviadoPorError() {
        anotar(e.token(), "descripcion", "Polo", "cantidad", 5);
        anotar(e.token(), "descripcion", "Short");
        JsonNode p = enviar(e.token());
        anotar(e.token(), "descripcion", "Casaca");
        JsonNode a = exigir(post_("/api/v1/compras/pedidos/" + p.path("id").asText() + "/anulacion", e.token(),
                Map.of("motivo", "Faltaba revisar el almacén")), 200);
        assertThat(a.path("estado").asText()).isEqualTo("ANULADO");
        assertThat(a.path("motivoAnulacion").asText()).isEqualTo("Faltaba revisar el almacén");
        JsonNode l = lista();
        assertThat(l.path("lineas")).hasSize(3);
        assertThat(d(linea(l, "Polo").path("cantidad"))).isEqualByComparingTo("5");
        assertThat(linea(l, "Polo").path("vecesEnPedidos").asInt()).isZero();
    }

    @Test
    void faltanteRecurrenteYTrazabilidad() {
        JsonNode jean = anotar(e.token(), "descripcion", "Pantalón jean varón clásico", "tallas", List.of("28"));
        String raiz = jean.path("id").asText();
        for (int i = 0; i < 2; i++) {
            JsonNode p = enviar(e.token());
            String l = linea(p, "Pantalón jean varón clásico").path("id").asText();
            exigir(marcar(l, "estado", "NO_COMPRADO", "motivo", "NO_HABIA"), 200);
            exigir(post_("/api/v1/compras/pedidos/" + p.path("id").asText() + "/cierre", e.token(),
                    Map.of("decisiones", List.of(decision(l, "TRASLADAR", null)))), 200);
        }
        JsonNode r = exigir(get_("/api/v1/compras/listas/" + sede + "/recurrentes", e.token()), 200);
        assertThat(r).hasSize(1);
        assertThat(r.get(0).path("vecesEnPedidos").asInt()).isEqualTo(2);
        assertThat(r.get(0).path("tallas").toString()).isEqualTo("[\"28\"]");

        JsonNode t = exigir(get_("/api/v1/compras/pedidos/lineas/" + r.get(0).path("id").asText() + "/trazabilidad",
                e.token()), 200);
        assertThat(t.path("raizLineaId").asText()).isEqualTo(raiz);
        assertThat(t.path("vecesEnPedidos").asInt()).isEqualTo(2);
        assertThat(t.path("recorrido")).hasSize(3);
        assertThat(t.path("recorrido").findValuesAsText("pedido")).containsExactly("P-0001", "P-0002", "Lista abierta");
        assertThat(t.path("recorrido").get(0).path("motivoNoCompra").asText()).isEqualTo("NO_HABIA");
        assertThat(t.path("resultado").asText()).isEqualTo("EN_CURSO");
    }
}
