package pe.gestion.tiendaweb;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadLocalRandom;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.contexto.ContextoEmpresa;
import pe.gestion.simuladores.PruebaSimuladores;
import pe.gestion.soporte.CanalesDePrueba;
import pe.gestion.tiendaweb.servicio.VencimientosPedidos;

/** Cambio tienda-web: configuración, catálogo público, pedidos, reservas, gestión y protección. */
class TiendaWebTest extends PruebaTiendaWeb {

    // ---------- Configuración y publicación ----------

    @Test
    void publicarExigeLoMinimoYLaDireccionEsUnica() {
        Respuesta incompleta = patch_(TW + "/estado", e.token(), Map.of("publicada", true));
        assertThat(incompleta.estado()).isEqualTo(422);
        assertThat(incompleta.codigo()).isEqualTo("TIENDA_INCOMPLETA");
        assertThat(textos(incompleta.cuerpo().path("faltantes")))
                .contains("DIRECCION", "NOMBRE", "MEDIOS_PAGO", "ENTREGA", "PRODUCTOS");

        assertThat(verPublico("").codigo()).isEqualTo("TIENDA_NO_DISPONIBLE");
        assertThat(put_(TW, e.token(), datos("whatsapp", null)).codigo()).isEqualTo("WHATSAPP_REQUERIDO");
        assertThat(put_(TW, e.token(), datos("slug", "admin")).estado()).isEqualTo(400);
        assertThat(put_(TW, e.token(), datos("slug", "Con Espacios")).estado()).isEqualTo(400);
        assertThat(put_(TW, e.token(), datos("mediosPago", List.of("A_CUENTA"))).estado()).isEqualTo(400);

        String arroz = producto("ARROZ", 3, 5, null, 50);
        tiendaLista(arroz);
        JsonNode t = exigir(verPublico(""), 200);
        assertThat(t.path("nombre").asText()).isEqualTo("Bodega " + e.ruc());
        assertThat(t.path("captchaClave").asText()).isEqualTo("clave-publica-prueba");
        assertThat(t.path("entregas")).hasSize(2);

        // Un token de otra empresa no cambia la empresa resuelta por la dirección.
        EmpresaPrueba otra = nuevaEmpresa();
        JsonNode conToken = exigir(ejecutar(get(pub("")), otra.token(), null), 200);
        assertThat(conToken.path("nombre").asText()).isEqualTo("Bodega " + e.ruc());

        Respuesta enUso = put_(TW, otra.token(), Map.of("slug", slug, "nombre", "Otra", "canales", List.of("WEB")));
        assertThat(enUso.estado()).isEqualTo(409);
        assertThat(enUso.codigo()).isEqualTo("DIRECCION_EN_USO");

        exigir(patch_(TW + "/estado", e.token(), Map.of("publicada", false)), 200);
        assertThat(verPublico("").codigo()).isEqualTo("TIENDA_NO_DISPONIBLE");
    }

    @Test
    void catalogoPublicoSinCostoNiStockYConFotosPublicadas() throws Exception {
        String azucar = exigir(post_("/api/v1/productos", e.token(), Map.of("codigo", "AZU", "nombre", "Azúcar rubia",
                "unidad", "UND", "costo", 2, "precio", 4)), 201).path("id").asText();
        ingreso(azucar, "INVENTARIO_INICIAL", 2, 2);
        String oculto = producto("OCULTO", 1, 2, null, 5);
        tiendaLista(azucar, "modoDisponibilidad", "POCAS_UNIDADES", "umbral", 3);

        Respuesta lista = verPublico("/productos?q=azucar&sedeId=" + sede);
        JsonNode contenido = exigir(lista, 200).path("contenido");
        assertThat(contenido).hasSize(1);
        assertThat(contenido.get(0).path("nombre").asText()).isEqualTo("Azúcar rubia");
        assertThat(contenido.get(0).path("disponibilidad").path("estado").asText()).isEqualTo("ULTIMAS_UNIDADES");
        String texto = lista.cuerpo().toString();
        assertThat(texto).doesNotContain("\"costo\"").doesNotContain("stock");

        String carrito = exigir(publico(post(pub("/calculo-carrito")), ipAzar(),
                Map.of("lineas", List.of(lineaPedido(azucar, 1)), "entrega", recojo())), 200).toString();
        assertThat(carrito).doesNotContain("\"costo\"").doesNotContain("\"disponible\"");

        assertThat(verPublico("/productos/" + oculto).estado()).isEqualTo(404);

        // Fotos: el tipo sale del contenido; un archivo disfrazado se rechaza.
        assertThat(subirFoto(azucar, "no soy una imagen".getBytes(), e.token()).estado()).isEqualTo(400);
        String foto = exigir(subirFoto(azucar, png(300, 300), e.token()), 201).path("id").asText();
        String fotoOculta = exigir(subirFoto(oculto, png(300, 300), e.token()), 201).path("id").asText();

        MvcResult r = mvc.perform(get(pub("/fotos/" + foto)).with(x -> {
            x.setRemoteAddr(ipAzar());
            return x;
        })).andReturn();
        assertThat(r.getResponse().getStatus()).isEqualTo(200);
        assertThat(r.getResponse().getContentType()).isEqualTo("image/png");
        assertThat(r.getResponse().getHeader("X-Content-Type-Options")).isEqualTo("nosniff");
        assertThat(r.getResponse().getHeader("ETag")).isNotBlank();
        assertThat(verPublico("/fotos/" + fotoOculta).estado()).isEqualTo(404);

        // Hasta 5 fotos por producto.
        for (int i = 0; i < 4; i++) exigir(subirFoto(azucar, png(300, 300), e.token()), 201);
        Respuesta sexta = subirFoto(azucar, png(300, 300), e.token());
        assertThat(sexta.estado()).isEqualTo(422);
        assertThat(sexta.codigo()).isEqualTo("LIMITE_FOTOS");

        // Aislamiento: otra empresa no ve ni sube fotos a este producto.
        EmpresaPrueba otra = nuevaEmpresa();
        assertThat(get_("/api/v1/productos/" + azucar + "/fotos/" + foto, otra.token()).estado()).isEqualTo(404);
        assertThat(subirFoto(azucar, png(300, 300), otra.token()).estado()).isEqualTo(404);
    }

    @Test
    void modelosCategoriasBannersYLogoEnLaTiendaPublica() throws Exception {
        String polo = exigir(post_("/api/v1/modelos-producto", e.token(), Map.of("codigo", "POLO", "nombre", "Polo",
                "unidad", "UND", "precio", 40, "costo", 22, "atributos", List.of("TALLA", "COLOR"))), 201)
                .path("id").asText();
        JsonNode generadas = exigir(post_("/api/v1/modelos-producto/" + polo + "/variantes/generacion", e.token(),
                Map.of("valores", Map.of("TALLA", List.of("S", "M"), "COLOR", List.of("NEG")))), 200);
        String talla1 = generadas.path("creadas").get(0).path("id").asText();
        String talla2 = generadas.path("creadas").get(1).path("id").asText();
        ingreso(talla1, "INVENTARIO_INICIAL", 4, 22);

        String abarrotes = categoria("Abarrotes", null);
        String granos = categoria("Granos", abarrotes);
        producto("ARROZ", 3, 5, granos, 10);
        producto("AZUCAR", 2, 4, abarrotes, 10);

        configurar();
        exigir(put_(TW + "/recojos/" + sede, e.token(), Map.of("almacenId", tienda)), 200);
        assertThat(put_(TW + "/modelos/" + polo, e.token(), Map.of("descripcion", "Algodón peruano")).estado())
                .isEqualTo(204);
        assertThat(put_(TW + "/modelos/" + polo + "/exclusiones/" + talla2, e.token(), null).estado()).isEqualTo(204);
        Respuesta variante = put_(TW + "/productos/" + talla1, e.token(), Map.of());
        assertThat(variante.estado()).isEqualTo(422);
        assertThat(variante.codigo()).isEqualTo("VARIANTE_DE_MODELO");
        assertThat(exigir(post_(TW + "/categorias/" + abarrotes + "/publicacion", e.token(), null), 200)
                .path("publicados").asInt()).isEqualTo(2);
        exigir(patch_(TW + "/estado", e.token(), Map.of("publicada", true)), 200);

        // Apariencia: logo y banners con vigencia.
        exigir(ejecutar(multipart(org.springframework.http.HttpMethod.PUT, TW + "/logo")
                .file(new MockMultipartFile("archivo", "logo.png", MediaType.IMAGE_PNG_VALUE, png(128, 128))),
                e.token(), null), 200);
        String banner = exigir(ejecutar(multipart(TW + "/banners")
                .file(new MockMultipartFile("archivo", "b.png", MediaType.IMAGE_PNG_VALUE, png(800, 300)))
                .param("titulo", "Polos de temporada").param("modeloId", polo), e.token(), null), 201)
                .path("id").asText();
        String hoy = pe.gestion.compartido.tiempo.Fechas.hoy().toString();
        String ayer = pe.gestion.compartido.tiempo.Fechas.hoy().minusDays(1).toString();
        exigir(ejecutar(multipart(TW + "/banners")
                .file(new MockMultipartFile("archivo", "v.png", MediaType.IMAGE_PNG_VALUE, png(800, 300)))
                .param("titulo", "Vencido").param("desde", ayer).param("hasta", ayer), e.token(), null), 201);

        JsonNode t = exigir(verPublico(""), 200);
        assertThat(t.path("logo").asText()).isEqualTo("logo");
        assertThat(t.path("banners")).hasSize(1);
        assertThat(t.path("banners").get(0).path("imagen").asText()).isEqualTo("banners/" + banner + "/imagen");
        assertThat(verPublico("/logo").estado()).isEqualTo(200);
        assertThat(verPublico("/banners/" + banner + "/imagen").estado()).isEqualTo(200);

        // El modelo es un solo artículo; su detalle muestra solo las combinaciones publicadas.
        JsonNode articulos = exigir(verPublico("/productos?sedeId=" + sede), 200).path("contenido");
        List<String> tipos = new ArrayList<>();
        articulos.forEach(a -> tipos.add(a.path("tipo").asText() + ":" + a.path("nombre").asText()));
        assertThat(tipos).containsExactlyInAnyOrder("MODELO:Polo", "PRODUCTO:Producto ARROZ",
                "PRODUCTO:Producto AZUCAR");
        JsonNode modelo = exigir(verPublico("/modelos/" + polo + "?sedeId=" + sede), 200);
        assertThat(modelo.path("combinaciones")).hasSize(1);
        assertThat(modelo.path("combinaciones").get(0).path("productoId").asText()).isEqualTo(talla1);
        assertThat(modelo.path("atributos")).isNotEmpty();
        assertThat(exigir(verPublico("/productos?categoriaId=" + abarrotes), 200).path("contenido")).hasSize(2);
        assertThat(exigir(verPublico("/categorias"), 200).toString()).contains("Abarrotes", "Granos");
        assertThat(hoy).isNotBlank();
    }

    // ---------- Pedidos ----------

    @Test
    void pedidoPorWhatsappDeExtremoAExtremo() {
        String arroz = producto("ARROZ", 3, 5, null, 50);
        tiendaLista(arroz);
        whatsapp.configurado.set(true);

        JsonNode calculo = exigir(publico(post(pub("/calculo-carrito")), ipAzar(),
                Map.of("lineas", List.of(lineaPedido(arroz, 7)), "entrega", delivery())), 200);
        assertThat(calculo.path("total").decimalValue()).isEqualByComparingTo("43");
        assertThat(calculo.path("minimoAlcanzado").asBoolean()).isTrue();
        JsonNode corto = exigir(publico(post(pub("/calculo-carrito")), ipAzar(),
                Map.of("lineas", List.of(lineaPedido(arroz, 2)), "entrega", delivery())), 200);
        assertThat(corto.path("minimoAlcanzado").asBoolean()).isFalse();
        assertThat(corto.path("faltaMinimo").decimalValue()).isEqualByComparingTo("20");

        Map<String, Object> datos = pedido("WHATSAPP", List.of(lineaPedido(arroz, 7)), delivery(), 43,
                "nota", "Tocar el timbre");
        String clave = UUID.randomUUID().toString();
        JsonNode r = exigir(registrar(datos, clave, ipAzar()), 201);
        assertThat(r.path("numero").asText()).isEqualTo("WEB-000001");
        assertThat(r.path("codigo").asText()).hasSize(8);
        assertThat(r.path("enlaceWhatsapp").asText()).startsWith("https://wa.me/51987654321?text=");
        assertThat(r.path("enlaceWhatsapp").asText()).contains("WEB-000001").doesNotContain("+");

        // La misma clave devuelve el mismo pedido; con otro contenido, 409.
        JsonNode repetido = exigir(registrar(datos, clave, ipAzar()), 201);
        assertThat(repetido.path("numero").asText()).isEqualTo("WEB-000001");
        assertThat(repetido.path("codigo").asText()).isEqualTo(r.path("codigo").asText());
        Map<String, Object> otro = new HashMap<>(datos);
        otro.put("nota", "Otra nota");
        assertThat(registrar(otro, clave, ipAzar()).codigo()).isEqualTo("CLAVE_REUTILIZADA");

        Respuesta cambiaron = registrar(pedido("WHATSAPP", List.of(lineaPedido(arroz, 7)), delivery(), 40));
        assertThat(cambiaron.estado()).isEqualTo(409);
        assertThat(cambiaron.codigo()).isEqualTo("PRECIOS_CAMBIARON");

        // Seguimiento: el código correcto muestra el pedido con el teléfono enmascarado; otro código, 404.
        String codigo = r.path("codigo").asText();
        JsonNode seguimiento = exigir(verPublico("/pedidos/WEB-000001?codigo=" + codigo), 200);
        assertThat(seguimiento.path("estado").asText()).isEqualTo("PENDIENTE");
        assertThat(seguimiento.path("telefono").asText()).contains("*");
        assertThat(verPublico("/pedidos/WEB-000001?codigo=XXXXXXXX").estado()).isEqualTo(404);
        assertThat(verPublico("/pedidos/WEB-000099?codigo=" + codigo).estado()).isEqualTo(404);

        // Aviso a la tienda después del commit.
        String id = idPedido("WEB-000001");
        assertThat(detalle(id).path("aviso").asText()).isEqualTo("ENVIADO");
        assertThat(whatsapp.plantillas).contains("aviso_pedido");
        assertThat(exigir(get_(PW + "/cantidad-pendientes", e.token()), 200).path("cantidad").asLong()).isEqualTo(1);

        // Ajuste, confirmación, listo y entrega.
        String linea = detalle(id).path("lineas").get(0).path("id").asText();
        JsonNode ajustado = exigir(post_(PW + "/" + id + "/ajuste", e.token(), Map.of("motivo", "Solo quedan 6",
                "lineas", List.of(Map.of("lineaId", linea, "cantidad", 6)))), 200);
        assertThat(ajustado.path("total").decimalValue()).isEqualByComparingTo("38");
        assertThat(post_(PW + "/" + id + "/ajuste", e.token(), Map.of("motivo", "x",
                "lineas", List.of(Map.of("lineaId", linea, "cantidad", 9)))).estado()).isEqualTo(400);
        JsonNode seguido = exigir(verPublico("/pedidos/WEB-000001?codigo=" + codigo), 200);
        assertThat(seguido.path("ajustes")).hasSize(1);

        JsonNode confirmado = exigir(post_(PW + "/" + id + "/confirmacion", e.token(), null), 200);
        assertThat(confirmado.path("pedido").path("estado").asText()).isEqualTo("CONFIRMADO");
        assertThat(confirmado.path("pedido").path("conReserva").asBoolean()).isTrue();
        assertThat(post_(PW + "/" + id + "/confirmacion", e.token(), null).estado()).isEqualTo(409);
        exigir(patch_(PW + "/" + id + "/estado", e.token(), Map.of("estado", "LISTO")), 200);

        JsonNode entregado = exigir(post_(PW + "/" + id + "/entrega", e.token(), null), 200);
        assertThat(entregado.path("estado").asText()).isEqualTo("ENTREGADO");
        JsonNode venta = exigir(get_("/api/v1/ventas/" + entregado.path("ventaId").asText(), e.token()), 200);
        assertThat(venta.path("total").decimalValue()).isEqualByComparingTo("38");
        assertThat(venta.path("cargoEnvio").decimalValue()).isEqualByComparingTo("8");
        assertThat(venta.path("origen").asText()).isEqualTo("WEB");
        assertThat(stockTienda(arroz)).isEqualByComparingTo("44");
        assertThat(post_(PW + "/" + id + "/cancelacion", e.token(), Map.of("motivo", "Tarde")).estado())
                .isEqualTo(409);

        // El envío no cuenta como venta de productos en la rentabilidad.
        String hoy = pe.gestion.compartido.tiempo.Fechas.hoy().toString();
        JsonNode rentabilidad = exigir(get_(SIMULADORES + "/rentabilidad?desde=" + hoy + "&hasta=" + hoy, e.token()),
                200);
        assertThat(rentabilidad.path("totales").path("ventaNeta").decimalValue()).isEqualByComparingTo("30");

        // El seguimiento sigue disponible con la tienda despublicada; el catálogo no.
        exigir(patch_(TW + "/estado", e.token(), Map.of("publicada", false)), 200);
        assertThat(verPublico("/pedidos/WEB-000001?codigo=" + codigo).estado()).isEqualTo(200);
        assertThat(verPublico("/productos").codigo()).isEqualTo("TIENDA_NO_DISPONIBLE");

        // Anular la venta devuelve el stock y el pedido lo muestra.
        exigir(post_("/api/v1/ventas/" + entregado.path("ventaId").asText() + "/anulacion", e.token(),
                Map.of("motivo", "Cliente devolvió el pedido")), 200);
        assertThat(stockTienda(arroz)).isEqualByComparingTo("50");
        assertThat(detalle(id).path("ventaEstado").asText()).isEqualTo("ANULADA");
    }

    @Test
    void pedidoPorWebConCuponLimitadoYAvisos() {
        String arroz = producto("ARROZ", 3, 10, null, 50);
        crearCupon("WEB5", "MONTO", 5, Map.of("limiteUsos", 1));
        tiendaLista(arroz);

        JsonNode r = registrarOk(pedido("WEB", List.of(lineaPedido(arroz, 2)), recojo(), 15, "cupon", "web5"));
        assertThat(r.hasNonNull("enlaceWhatsapp")).isFalse();
        assertThat(r.path("enlaceConsulta").asText()).startsWith("https://wa.me/51987654321");
        String id = idPedido(r.path("numero").asText());
        assertThat(detalle(id).path("aviso").asText()).isEqualTo("NO_CONFIGURADO");

        // El cupón con límite cuenta el pedido confirmado: otro pedido ya registrado no puede confirmarse con él.
        JsonNode segundo = registrarOk(pedido("WEB", List.of(lineaPedido(arroz, 2)), recojo(), 15, "cupon", "WEB5"));
        String idSegundo = idPedido(segundo.path("numero").asText());
        exigir(post_(PW + "/" + id + "/confirmacion", e.token(), null), 200);
        Respuesta agotado = registrar(pedido("WEB", List.of(lineaPedido(arroz, 2)), recojo(), 15, "cupon", "WEB5"));
        assertThat(agotado.estado()).isEqualTo(422);
        assertThat(agotado.codigo()).isEqualTo("CUPON_NO_VALIDO");
        Respuesta alConfirmar = post_(PW + "/" + idSegundo + "/confirmacion", e.token(), null);
        assertThat(alConfirmar.estado()).isEqualTo(422);
        assertThat(alConfirmar.codigo()).isEqualTo("CUPON_NO_VALIDO");
        JsonNode sinCupon = exigir(post_(PW + "/" + idSegundo + "/confirmacion", e.token(), Map.of("quitarCupon", true)),
                200);
        assertThat(sinCupon.path("pedido").path("total").decimalValue()).isEqualByComparingTo("20");
        assertThat(sinCupon.path("pedido").path("cupon").isNull() || !sinCupon.path("pedido").has("cupon")).isTrue();
        exigir(post_(PW + "/" + idSegundo + "/cancelacion", e.token(), Map.of("motivo", "Prueba")), 200);

        // Cancelar el pedido confirmado libera el uso del cupón y la reserva.
        exigir(post_(PW + "/" + id + "/cancelacion", e.token(), Map.of("motivo", "Sin respuesta del cliente")), 200);
        JsonNode tercero = registrarOk(pedido("WEB", List.of(lineaPedido(arroz, 2)), recojo(), 15, "cupon", "WEB5"));

        // Entregado, el uso pasa a la venta; anular la venta libera el cupón para otro pedido.
        String idTercero = idPedido(tercero.path("numero").asText());
        JsonNode cuarto = registrarOk(pedido("WEB", List.of(lineaPedido(arroz, 2)), recojo(), 15, "cupon", "WEB5"));
        String idCuarto = idPedido(cuarto.path("numero").asText());
        exigir(post_(PW + "/" + idTercero + "/confirmacion", e.token(), null), 200);
        JsonNode venta = exigir(post_(PW + "/" + idTercero + "/entrega", e.token(), null), 200);
        assertThat(post_(PW + "/" + idCuarto + "/confirmacion", e.token(), null).codigo()).isEqualTo("CUPON_NO_VALIDO");
        exigir(post_("/api/v1/ventas/" + venta.path("ventaId").asText() + "/anulacion", e.token(),
                Map.of("motivo", "Prueba")), 200);
        exigir(post_(PW + "/" + idCuarto + "/confirmacion", e.token(), null), 200);

        // Aviso fallido: el pedido queda registrado igual.
        whatsapp.configurado.set(true);
        whatsapp.fallosPendientes.set(1);
        JsonNode fallido = registrarOk(pedido("WEB", List.of(lineaPedido(arroz, 1)), recojo(), 10));
        JsonNode d = detalle(idPedido(fallido.path("numero").asText()));
        assertThat(d.path("aviso").asText()).isEqualTo("FALLIDO");
        assertThat(d.path("avisoError").asText()).contains("503");
    }

    @Test
    void elClienteCancelaSoloMientrasEstaPendiente() {
        String arroz = producto("ARROZ", 3, 5, null, 50);
        tiendaLista(arroz, "modoReserva", "AL_PEDIR");
        JsonNode r = registrarOk(pedido("WEB", List.of(lineaPedido(arroz, 2)), recojo(), 10));
        String numero = r.path("numero").asText();
        String codigo = r.path("codigo").asText();

        JsonNode cancelado = exigir(publico(post(pub("/pedidos/" + numero + "/cancelacion")), ipAzar(),
                Map.of("codigo", codigo)), 200);
        assertThat(cancelado.path("estado").asText()).isEqualTo("CANCELADO");
        Respuesta otra = publico(post(pub("/pedidos/" + numero + "/cancelacion")), ipAzar(), Map.of("codigo", codigo));
        assertThat(otra.codigo()).isEqualTo("PEDIDO_NO_CANCELABLE");
        assertThat(publico(post(pub("/pedidos/" + numero + "/cancelacion")), ipAzar(), Map.of("codigo", "MALO123"))
                .estado()).isEqualTo(404);

        JsonNode confirmable = registrarOk(pedido("WEB", List.of(lineaPedido(arroz, 2)), recojo(), 10));
        String id = idPedido(confirmable.path("numero").asText());
        exigir(post_(PW + "/" + id + "/confirmacion", e.token(), null), 200);
        Respuesta tarde = publico(post(pub("/pedidos/" + confirmable.path("numero").asText() + "/cancelacion")),
                ipAzar(), Map.of("codigo", confirmable.path("codigo").asText()));
        assertThat(tarde.codigo()).isEqualTo("PEDIDO_NO_CANCELABLE");
    }

    @Test
    void dosPedidosConcurrentesRecibenNumerosConsecutivos() throws Exception {
        String arroz = producto("ARROZ", 3, 5, null, 50);
        tiendaLista(arroz);
        CountDownLatch salida = new CountDownLatch(1);
        ExecutorService hilos = Executors.newFixedThreadPool(2);
        try {
            List<Future<Respuesta>> futuros = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                Map<String, Object> p = pedido("WEB", List.of(lineaPedido(arroz, 1)), recojo(), 5);
                Callable<Respuesta> tarea = () -> {
                    salida.await();
                    return registrar(p);
                };
                futuros.add(hilos.submit(tarea));
            }
            salida.countDown();
            List<String> numeros = new ArrayList<>();
            for (Future<Respuesta> f : futuros) numeros.add(exigir(f.get(), 201).path("numero").asText());
            assertThat(numeros).containsExactlyInAnyOrder("WEB-000001", "WEB-000002");
        } finally {
            hilos.shutdownNow();
        }
    }

    // ---------- Reservas ----------

    @Test
    void reservaAlPedirApartaElStockYVenceConElPedido() {
        String arroz = producto("ARROZ", 3, 5, null, 5);
        tiendaLista(arroz, "modoReserva", "AL_PEDIR", "horasConfirmar", 2);

        registrarOk(pedido("WEB", List.of(lineaPedido(arroz, 5)), recojo(), 25));
        assertThat(detalle(idPedido("WEB-000001")).path("conReserva").asBoolean()).isTrue();
        JsonNode articulo = exigir(verPublico("/productos/" + arroz + "?sedeId=" + sede), 200);
        assertThat(articulo.path("disponibilidad").path("estado").asText()).isEqualTo("AGOTADO");
        Respuesta sinStock = registrar(pedido("WEB", List.of(lineaPedido(arroz, 1)), recojo(), 5));
        assertThat(sinStock.estado()).isEqualTo(422);
        assertThat(sinStock.codigo()).isEqualTo("SIN_STOCK");

        procesarVencimientos(OffsetDateTime.now().plusHours(3));
        JsonNode vencido = detalle(idPedido("WEB-000001"));
        assertThat(vencido.path("estado").asText()).isEqualTo("VENCIDO");
        assertThat(vencido.path("conReserva").asBoolean()).isFalse();
        registrarOk(pedido("WEB", List.of(lineaPedido(arroz, 1)), recojo(), 5));
    }

    @Test
    void dosPedidosConcurrentesNoReservanElMismoUltimoStock() throws Exception {
        String arroz = producto("ARROZ", 3, 5, null, 1);
        tiendaLista(arroz, "modoReserva", "AL_PEDIR");
        CountDownLatch salida = new CountDownLatch(1);
        ExecutorService hilos = Executors.newFixedThreadPool(2);
        try {
            List<Future<Respuesta>> futuros = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                Map<String, Object> p = pedido("WEB", List.of(lineaPedido(arroz, 1)), recojo(), 5);
                futuros.add(hilos.submit(() -> {
                    salida.await();
                    return registrar(p);
                }));
            }
            salida.countDown();
            List<Integer> estados = new ArrayList<>();
            List<String> codigos = new ArrayList<>();
            for (Future<Respuesta> f : futuros) {
                estados.add(f.get().estado());
                codigos.add(f.get().codigo());
            }
            assertThat(estados).containsExactlyInAnyOrder(201, 422);
            assertThat(codigos).contains("SIN_STOCK");
        } finally {
            hilos.shutdownNow();
        }
    }

    @Test
    void reservaAlConfirmarVenceYSeRenueva() {
        String arroz = producto("ARROZ", 3, 5, null, 10);
        tiendaLista(arroz, "modoReserva", "AL_CONFIRMAR", "horasReserva", 1);
        JsonNode r = registrarOk(pedido("WEB", List.of(lineaPedido(arroz, 4)), recojo(), 20));
        String id = idPedido(r.path("numero").asText());
        assertThat(detalle(id).path("conReserva").asBoolean()).isFalse();
        exigir(post_(PW + "/" + id + "/confirmacion", e.token(), null), 200);

        procesarVencimientos(OffsetDateTime.now().plusHours(2));
        JsonNode vencida = detalle(id);
        assertThat(vencida.path("estado").asText()).isEqualTo("CONFIRMADO");
        assertThat(vencida.path("reservaVencida").asBoolean()).isTrue();
        JsonNode bandeja = exigir(get_("/api/v1/avisos?fuente=PEDIDO_WEB", e.token()), 200);
        assertThat(bandeja.path("avisos").toString()).contains("con la reserva vencida");

        JsonNode renovada = exigir(post_(PW + "/" + id + "/renovacion-reserva", e.token(), null), 200);
        assertThat(renovada.path("reservaVencida").asBoolean()).isFalse();
        assertThat(renovada.path("conReserva").asBoolean()).isTrue();
    }

    @Test
    void sinReservaLaConfirmacionInformaLosFaltantes() {
        String arroz = producto("ARROZ", 3, 5, null, 3);
        tiendaLista(arroz, "modoReserva", "SIN_RESERVA");
        modoVentas("AMBOS");
        JsonNode r = registrarOk(pedido("WEB", List.of(lineaPedido(arroz, 3)), recojo(), 15));
        exigir(post_("/api/v1/ventas", e.token(), venta(List.of(linea(arroz, 2)), null, 10)), 201);

        JsonNode confirmado = exigir(post_(PW + "/" + idPedido(r.path("numero").asText()) + "/confirmacion",
                e.token(), null), 200);
        assertThat(confirmado.path("faltantes")).hasSize(1);
        assertThat(confirmado.path("pedido").path("conReserva").asBoolean()).isFalse();

        // La entrega sin stock se rechaza y el pedido sigue confirmado.
        String id = idPedido(r.path("numero").asText());
        Respuesta entrega = post_(PW + "/" + id + "/entrega", e.token(), null);
        assertThat(entrega.estado()).isEqualTo(422);
        assertThat(entrega.codigo()).isEqualTo("SIN_STOCK");
        assertThat(detalle(id).path("estado").asText()).isEqualTo("CONFIRMADO");
    }

    // ---------- Protección ----------

    @Test
    void elRegistroRechazaLosAbusos() throws Exception {
        String arroz = producto("ARROZ", 3, 5, null, 3);
        tiendaLista(arroz, "canales", List.of("WHATSAPP"));
        List<Map<String, Object>> una = List.of(lineaPedido(arroz, 1));

        assertThat(registrar(pedido("WHATSAPP", una, recojo(), 5, "sitioWeb", "http://spam")).codigo())
                .isEqualTo("SOLICITUD_INVALIDA");
        assertThat(registrar(pedido("WHATSAPP", una, recojo(), 5, "captcha", "malo")).codigo())
                .isEqualTo("CAPTCHA_INVALIDO");
        Respuesta caido = registrar(pedido("WHATSAPP", una, recojo(), 5, "captcha", "caido"));
        assertThat(caido.estado()).isEqualTo(503);
        assertThat(caido.codigo()).isEqualTo("CAPTCHA_NO_DISPONIBLE");
        assertThat(registrar(pedido("WHATSAPP", una, recojo(), 5), null, ipAzar()).estado()).isEqualTo(400);
        assertThat(registrar(pedido("WEB", una, recojo(), 5)).codigo()).isEqualTo("CANAL_NO_HABILITADO");
        assertThat(registrar(pedido("WHATSAPP", List.of(lineaPedido(arroz, 11)), recojo(), 55)).codigo())
                .isEqualTo("CANTIDAD_MAXIMA");
        assertThat(registrar(pedido("WHATSAPP", List.of(lineaPedido(arroz, 4)), recojo(), 20)).codigo())
                .isEqualTo("SIN_STOCK");
        assertThat(registrar(pedido("WHATSAPP", una, delivery(), 13)).codigo()).isEqualTo("PEDIDO_MINIMO");

        String bloqueado = telefono();
        exigir(post_(TW + "/telefonos-bloqueados", e.token(), Map.of("telefono", bloqueado, "motivo", "Pedidos falsos")),
                201);
        Respuesta rechazado = registrar(pedido("WHATSAPP", una, recojo(), 5, "telefono", bloqueado));
        assertThat(rechazado.estado()).isEqualTo(403);
        assertThat(rechazado.codigo()).isEqualTo("TELEFONO_BLOQUEADO");

        // Tope de pendientes por teléfono (2 por defecto).
        String insistente = telefono();
        registrarOk(pedido("WHATSAPP", una, recojo(), 5, "telefono", insistente));
        registrarOk(pedido("WHATSAPP", una, recojo(), 5, "telefono", insistente));
        assertThat(registrar(pedido("WHATSAPP", una, recojo(), 5, "telefono", insistente)).codigo())
                .isEqualTo("PEDIDOS_PENDIENTES");

        // Límite por IP: el sexto registro de la hora desde la misma IP recibe 429 con Retry-After.
        String ip = ipAzar();
        for (int i = 0; i < 5; i++) {
            registrar(pedido("WHATSAPP", una, recojo(), 5, "captcha", "malo"), UUID.randomUUID().toString(), ip);
        }
        MvcResult limitado = mvc.perform(post(pub("/pedidos")).header("Idempotency-Key", "x")
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(pedido("WHATSAPP", una, recojo(), 5)))
                .with(x -> {
                    x.setRemoteAddr(ip);
                    return x;
                })).andReturn();
        assertThat(limitado.getResponse().getStatus()).isEqualTo(429);
        assertThat(limitado.getResponse().getHeader("Retry-After")).isNotBlank();

        List<String> motivos = new ArrayList<>();
        exigir(get_(TW + "/rechazos", e.token()), 200).forEach(m -> motivos.add(m.path("motivo").asText()));
        assertThat(motivos).contains("CAMPO_TRAMPA", "CAPTCHA_INVALIDO", "TELEFONO_BLOQUEADO", "PEDIDOS_PENDIENTES",
                "LIMITE_IP");
        assertThat(exigir(get_(TW + "/rechazos", e.token()), 200).toString()).doesNotContain(ip);

        assertThat(delete_(TW + "/telefonos-bloqueados/" + bloqueado, e.token()).estado()).isEqualTo(204);
        String ipCliente = ipAzar();
        exigir(registrar(pedido("WHATSAPP", una, recojo(), 5, "telefono", bloqueado), UUID.randomUUID().toString(),
                ipCliente), 201);

        // La IP se guarda como HMAC, nunca en claro; los rechazos se borran a los 30 días.
        List<Map<String, Object>> huellas = filas(baseDe(e.id()), "SELECT ip_hash FROM pedido_web");
        assertThat(huellas).isNotEmpty().allSatisfy(f -> assertThat(String.valueOf(f.get("ip_hash")))
                .doesNotContain("10.").hasSizeGreaterThanOrEqualTo(32));
        ContextoEmpresa.ejecutarComo(e.id(), () -> vencimientos.limpiarRechazos(OffsetDateTime.now().plusDays(31)));
        assertThat(exigir(get_(TW + "/rechazos", e.token()), 200)).isEmpty();
    }

    @Test
    void sinCaptchaConfiguradoNoSeRegistranPedidos() {
        String arroz = producto("ARROZ", 3, 5, null, 3);
        tiendaLista(arroz);
        captcha.configurado.set(false);
        try {
            Respuesta r = registrar(pedido("WEB", List.of(lineaPedido(arroz, 1)), recojo(), 5));
            assertThat(r.estado()).isEqualTo(503);
            assertThat(r.codigo()).isEqualTo("CAPTCHA_NO_CONFIGURADO");
        } finally {
            captcha.configurado.set(true);
        }
    }

    @Test
    void laGestionExigeSusPermisos() {
        String arroz = producto("ARROZ", 3, 5, null, 3);
        tiendaLista(arroz);
        String vendedor = usuario("Vendedorweb", java.util.Set.of("TIENDA_WEB:PEDIDOS"));
        assertThat(get_(PW, vendedor).estado()).isEqualTo(200);
        assertThat(get_(TW, vendedor).estado()).isEqualTo(403);
        JsonNode r = registrarOk(pedido("WEB", List.of(lineaPedido(arroz, 1)), recojo(), 5));
        String id = idPedido(r.path("numero").asText());
        exigir(post_(PW + "/" + id + "/confirmacion", vendedor, null), 200);
        assertThat(post_(PW + "/" + id + "/entrega", vendedor, null).estado()).isEqualTo(403);
    }

    // ---------- Extremo a extremo ----------

    private BigDecimal cantidadPublica(String producto) {
        return exigir(verPublico("/productos/" + producto + "?sedeId=" + sede), 200).path("disponibilidad")
                .path("cantidad").decimalValue();
    }

    private JsonNode combinacion(String modelo, String producto) {
        for (JsonNode c : exigir(verPublico("/modelos/" + modelo + "?sedeId=" + sede), 200).path("combinaciones")) {
            if (c.path("productoId").asText().equals(producto)) return c;
        }
        throw new AssertionError("Sin combinación " + producto);
    }

    @Test
    void deExtremoAExtremo() throws Exception {
        // 1. La empresa configura y publica su tienda: dos canales, recojo, zona, banner, modelo, fotos y promoción.
        String gaseosa = producto("GASEOSA", 3, 5, null, 20);
        crearPromocion("Verano", "DESCUENTO", Map.of("porcentaje", 20, "productos", List.of(gaseosa)));
        crearCupon("BIENVENIDA", "MONTO", 2, Map.of());
        String polo = exigir(post_("/api/v1/modelos-producto", e.token(), Map.of("codigo", "POLO", "nombre", "Polo",
                "unidad", "UND", "precio", 40, "costo", 22, "atributos", List.of("TALLA", "COLOR"))), 201)
                .path("id").asText();
        JsonNode variantes = exigir(post_("/api/v1/modelos-producto/" + polo + "/variantes/generacion", e.token(),
                Map.of("valores", Map.of("TALLA", List.of("S", "M"), "COLOR", List.of("NEG")))), 200);
        String poloS = variantes.path("creadas").get(0).path("id").asText();
        ingreso(poloS, "INVENTARIO_INICIAL", 5, 22);
        exigir(subirFoto(gaseosa, png(400, 400), e.token()), 201);

        tiendaLista(gaseosa, "modoDisponibilidad", "CANTIDAD", "umbral", 20);
        assertThat(put_(TW + "/modelos/" + polo, e.token(), Map.of()).estado()).isEqualTo(204);
        exigir(ejecutar(multipart(TW + "/banners")
                .file(new MockMultipartFile("archivo", "b.png", MediaType.IMAGE_PNG_VALUE, png(800, 300)))
                .param("titulo", "Verano").param("modeloId", polo), e.token(), null), 201);
        JsonNode t = exigir(verPublico(""), 200);
        assertThat(textos(t.path("canales"))).containsExactly("WHATSAPP", "WEB");
        assertThat(t.path("banners")).hasSize(1);

        JsonNode detalleGaseosa = exigir(verPublico("/productos/" + gaseosa + "?sedeId=" + sede), 200);
        assertThat(detalleGaseosa.path("precioVigente").decimalValue()).isEqualByComparingTo("4");
        assertThat(detalleGaseosa.path("promocion").asText()).isEqualTo("Verano");
        assertThat(detalleGaseosa.path("fotos")).hasSize(1);
        assertThat(cantidadPublica(gaseosa)).isEqualByComparingTo("20");

        // 2. Un visitante calcula su carrito y pide por WhatsApp con cupón; otro compra por la web.
        List<Map<String, Object>> carrito = List.of(lineaPedido(gaseosa, 3), lineaPedido(poloS, 1));
        JsonNode calculo = exigir(publico(post(pub("/calculo-carrito")), ipAzar(),
                Map.of("lineas", carrito, "entrega", delivery(), "cupon", "BIENVENIDA")), 200);
        assertThat(calculo.path("total").decimalValue()).isEqualByComparingTo("58");
        JsonNode porWhatsapp = registrarOk(pedido("WHATSAPP", carrito, delivery(), calculo.path("total"),
                "cupon", "BIENVENIDA"));
        assertThat(porWhatsapp.path("enlaceWhatsapp").asText()).startsWith("https://wa.me/51987654321?text=");
        assertThat(exigir(verPublico("/pedidos/" + porWhatsapp.path("numero").asText() + "?codigo="
                + porWhatsapp.path("codigo").asText()), 200).path("total").decimalValue()).isEqualByComparingTo("58");
        JsonNode porWeb = registrarOk(pedido("WEB", List.of(lineaPedido(gaseosa, 1)), recojo(), 4));

        // 3. La tienda ajusta, confirma (la tienda web muestra la reserva) y entrega.
        String id = idPedido(porWhatsapp.path("numero").asText());
        String lineaGaseosa = null;
        for (JsonNode l : detalle(id).path("lineas")) {
            if (l.path("productoId").asText().equals(gaseosa)) lineaGaseosa = l.path("id").asText();
        }
        JsonNode ajustado = exigir(post_(PW + "/" + id + "/ajuste", e.token(), Map.of("motivo", "Quedan 2 frías",
                "lineas", List.of(Map.of("lineaId", lineaGaseosa, "cantidad", 2)))), 200);
        assertThat(ajustado.path("total").decimalValue()).isEqualByComparingTo("54");
        exigir(post_(PW + "/" + id + "/confirmacion", e.token(), null), 200);
        assertThat(cantidadPublica(gaseosa)).isEqualByComparingTo("18");
        JsonNode entregado = exigir(post_(PW + "/" + id + "/entrega", e.token(),
                Map.of("pagos", List.of(Map.of("medioPago", "YAPE", "monto", 54)))), 200);
        JsonNode venta = exigir(get_("/api/v1/ventas/" + entregado.path("ventaId").asText(), e.token()), 200);
        assertThat(venta.path("total").decimalValue()).isEqualByComparingTo("54");
        assertThat(venta.path("cargoEnvio").decimalValue()).isEqualByComparingTo("8");
        assertThat(stockTienda(gaseosa)).isEqualByComparingTo("18");
        assertThat(stockTienda(poloS)).isEqualByComparingTo("4");

        // 4. El pedido web no se confirma y vence; con AL_PEDIR, la reserva vence y el stock vuelve.
        procesarVencimientos(OffsetDateTime.now().plusHours(25));
        assertThat(detalle(idPedido(porWeb.path("numero").asText())).path("estado").asText()).isEqualTo("VENCIDO");

        configurar("modoReserva", "AL_PEDIR", "horasConfirmar", 1, "modoDisponibilidad", "CANTIDAD", "umbral", 20);
        JsonNode apartado = registrarOk(pedido("WEB", List.of(lineaPedido(poloS, 4)), recojo(), 160));
        assertThat(combinacion(polo, poloS).path("disponibilidad").path("estado").asText()).isEqualTo("AGOTADO");
        procesarVencimientos(OffsetDateTime.now().plusHours(2));
        assertThat(detalle(idPedido(apartado.path("numero").asText())).path("estado").asText()).isEqualTo("VENCIDO");
        assertThat(combinacion(polo, poloS).path("disponibilidad").path("cantidad").decimalValue())
                .isEqualByComparingTo("4");

        // 5. Un teléfono bloqueado y un captcha inválido son rechazados.
        String bloqueado = telefono();
        exigir(post_(TW + "/telefonos-bloqueados", e.token(), Map.of("telefono", bloqueado, "motivo", "Abuso")), 201);
        assertThat(registrar(pedido("WEB", List.of(lineaPedido(gaseosa, 1)), recojo(), 4, "telefono", bloqueado))
                .codigo()).isEqualTo("TELEFONO_BLOQUEADO");
        assertThat(registrar(pedido("WEB", List.of(lineaPedido(gaseosa, 1)), recojo(), 4, "captcha", "x")).codigo())
                .isEqualTo("CAPTCHA_INVALIDO");
    }

    // ---------- Escenarios de configuración, catálogo y pedidos ----------

    @Test
    void configuracionDireccionSedesYModulo() {
        assertThat(put_(TW, e.token(), datos("whatsapp", "01 4567890")).estado()).isEqualTo(400);
        exigir(put_(TW, e.token(), datos("canales", List.of("WEB"), "whatsapp", null)), 200);

        String norte = exigir(post_("/api/v1/sedes", e.token(), Map.of("codigo", "NORTE", "nombre", "Tienda Norte")),
                201).path("id").asText();
        sql(baseDe(e.id()), "UPDATE sede SET activo = false WHERE id = '" + norte + "'");
        Respuesta inactiva = put_(TW + "/recojos/" + norte, e.token(), Map.of("almacenId", tienda));
        assertThat(inactiva.estado()).isEqualTo(422);
        assertThat(inactiva.codigo()).isEqualTo("SEDE_INACTIVA");

        String arroz = producto("ARROZ", 3, 5, null, 10);
        String azucar = producto("AZUCAR", 2, 4, null, 10);
        tiendaLista(arroz);
        publicar(azucar);

        // Cambio de dirección: la nueva sirve la tienda y la anterior responde 404.
        String anterior = slug;
        slug = "nueva-" + e.ruc();
        configurar();
        assertThat(verPublico("").estado()).isEqualTo(200);
        assertThat(publico(get("/api/v1/publico/tiendas/" + anterior), ipAzar(), null).codigo())
                .isEqualTo("TIENDA_NO_DISPONIBLE");

        // Un producto desactivado en el catálogo deja de aparecer.
        exigir(patch_("/api/v1/productos/" + azucar + "/estado", e.token(), Map.of("activo", false)), 200);
        List<String> nombres = new ArrayList<>();
        exigir(verPublico("/productos"), 200).path("contenido").forEach(a -> nombres.add(a.path("nombre").asText()));
        assertThat(nombres).containsExactly("Producto ARROZ");

        // Sin el módulo, la tienda pública responde 404 y la configuración 403.
        exigir(patch_("/api/v1/modulos/TIENDA_WEB", e.token(), Map.of("activo", false)), 200);
        assertThat(verPublico("").codigo()).isEqualTo("TIENDA_NO_DISPONIBLE");
        assertThat(get_(TW, e.token()).estado()).isEqualTo(403);
    }

    @Test
    void planSinElModulo() {
        String ruc = nuevoRuc();
        String correo = "admin" + ruc + "@empresa.test";
        Respuesta r = registrarPorPlataforma(tokenOperador(), ruc, "GENERAL", correo, "BASICO", false);
        assertThat(r.estado()).isEqualTo(202);
        aprovisionador.procesarPendientes();
        String token = tokenEmpresa(correo, CLAVE, r.id());
        Respuesta sinModulo = get_(TW, token);
        assertThat(sinModulo.estado()).isEqualTo(403);
        assertThat(sinModulo.codigo()).isEqualTo("MODULO_SIN_ACCESO");
    }

    @Test
    void disponibilidadPorFormaDeEntrega() {
        String gaseosa = producto("GASEOSA", 3, 5, null, null);
        String almacen2 = exigir(post_("/api/v1/almacenes", e.token(), Map.of("codigo", "ALM-02", "nombre", "Almacén 2",
                "tipo", "SECUNDARIO")), 201).path("id").asText();
        exigir(post_("/api/v1/inventario/ingresos", e.token(), Map.of("almacenId", almacen2, "motivo",
                "INVENTARIO_INICIAL", "lineas", List.of(Map.of("productoId", gaseosa, "cantidad", 6,
                        "costoUnitario", 3)))), 201);
        configurar();
        exigir(put_(TW + "/recojos/" + sede, e.token(), Map.of("almacenId", tienda)), 200);
        zona = exigir(post_(TW + "/zonas", e.token(), Map.of("nombre", "Surco", "costoEnvio", 6, "sedeId", sede,
                "almacenId", almacen2)), 201).path("id").asText();
        publicar(gaseosa);
        exigir(patch_(TW + "/estado", e.token(), Map.of("publicada", true)), 200);

        assertThat(exigir(verPublico("/productos/" + gaseosa), 200).path("disponibilidad").path("estado").asText())
                .isEqualTo("DISPONIBLE");
        assertThat(exigir(verPublico("/productos/" + gaseosa + "?sedeId=" + sede), 200).path("disponibilidad")
                .path("estado").asText()).isEqualTo("AGOTADO");
        assertThat(exigir(verPublico("/productos/" + gaseosa + "?zonaId=" + zona), 200).path("disponibilidad")
                .path("estado").asText()).isEqualTo("DISPONIBLE");
        assertThat(registrar(pedido("WEB", List.of(lineaPedido(gaseosa, 1)), recojo(), 5)).codigo())
                .isEqualTo("SIN_STOCK");
        registrarOk(pedido("WEB", List.of(lineaPedido(gaseosa, 1)), delivery(), 11));
    }

    @Test
    void carritoPreciosCongeladosYConfirmacionSinStock() {
        String arroz = producto("ARROZ", 3, 5, null, 10);
        String gaseosa = producto("GASEOSA", 3, 5, null, 3);
        String oculto = producto("OCULTO", 1, 2, null, 5);
        tiendaLista(arroz);
        publicar(gaseosa);

        // Un producto no publicado en el carrito es una línea no válida; el resto se calcula.
        JsonNode c = exigir(publico(post(pub("/calculo-carrito")), ipAzar(), Map.of("lineas",
                List.of(lineaPedido(arroz, 1), lineaPedido(oculto, 1)), "entrega", recojo())), 200);
        List<Boolean> validas = new ArrayList<>();
        c.path("lineas").forEach(l -> validas.add(l.path("valida").asBoolean()));
        assertThat(validas).containsExactlyInAnyOrder(true, false);
        assertThat(c.path("total").decimalValue()).isEqualByComparingTo("5");

        Respuesta sinDireccion = registrar(pedido("WEB", List.of(lineaPedido(arroz, 6)), delivery(), 38,
                "direccion", null));
        assertThat(sinDireccion.estado()).isEqualTo(400);
        assertThat(sinDireccion.cuerpo().path("errores").get(0).path("campo").asText()).isEqualTo("direccion");

        // El precio queda congelado en el pedido y en su venta.
        JsonNode congelado = registrarOk(pedido("WEB", List.of(lineaPedido(arroz, 2)), recojo(), 10));
        exigir(put_("/api/v1/precios/productos/" + arroz, e.token(), Map.of("precio", 6, "motivo", "Subió el proveedor")), 200);
        String id = idPedido(congelado.path("numero").asText());
        assertThat(detalle(id).path("total").decimalValue()).isEqualByComparingTo("10");
        exigir(post_(PW + "/" + id + "/confirmacion", e.token(), null), 200);
        JsonNode entregado = exigir(post_(PW + "/" + id + "/entrega", e.token(), null), 200);
        assertThat(exigir(get_("/api/v1/ventas/" + entregado.path("ventaId").asText(), e.token()), 200).path("total")
                .decimalValue()).isEqualByComparingTo("10");

        // Al confirmar con AL_CONFIRMAR sin stock suficiente: 422 y el pedido sigue pendiente.
        JsonNode tres = registrarOk(pedido("WEB", List.of(lineaPedido(gaseosa, 3)), recojo(), 15));
        exigir(post_("/api/v1/ventas", e.token(), venta(List.of(linea(gaseosa, 1)), null, 5)), 201);
        String idTres = idPedido(tres.path("numero").asText());
        Respuesta sinStock = post_(PW + "/" + idTres + "/confirmacion", e.token(), null);
        assertThat(sinStock.estado()).isEqualTo(422);
        assertThat(sinStock.codigo()).isEqualTo("SIN_STOCK");
        assertThat(detalle(idTres).path("estado").asText()).isEqualTo("PENDIENTE");

        // Un confirmado con más de 2 días sin entregar aparece en la bandeja de avisos.
        JsonNode olvidado = registrarOk(pedido("WEB", List.of(lineaPedido(arroz, 1)), recojo(), 6));
        String idOlvidado = idPedido(olvidado.path("numero").asText());
        exigir(post_(PW + "/" + idOlvidado + "/confirmacion", e.token(), null), 200);
        sql(baseDe(e.id()), "UPDATE pedido_web SET confirmado_en = now() - interval '3 days' WHERE id = '"
                + idOlvidado + "'");
        assertThat(exigir(get_("/api/v1/avisos?fuente=PEDIDO_WEB", e.token()), 200).path("avisos").toString())
                .contains(olvidado.path("numero").asText() + " confirmado sin entregar")
                .contains(tres.path("numero").asText() + " por confirmar");
    }

    @Test
    void seguimientoAdivinadoYTiendaSaturada() {
        String arroz = producto("ARROZ", 3, 5, null, 50);
        tiendaLista(arroz, "maxPendientes", 10);
        JsonNode r = registrarOk(pedido("WEB", List.of(lineaPedido(arroz, 1)), recojo(), 5));
        String numero = r.path("numero").asText();

        String ip = ipAzar();
        for (int i = 0; i < 10; i++) {
            assertThat(publico(get(pub("/pedidos/" + numero + "?codigo=MAL" + i)), ip, null).estado()).isEqualTo(404);
        }
        Respuesta bloqueado = publico(get(pub("/pedidos/" + numero + "?codigo=" + r.path("codigo").asText())), ip, null);
        assertThat(bloqueado.estado()).isEqualTo(429);
        assertThat(verPublico("/pedidos/" + numero + "?codigo=" + r.path("codigo").asText()).estado()).isEqualTo(200);

        for (int i = 0; i < 9; i++) {
            registrarOk(pedido("WEB", List.of(lineaPedido(arroz, 1)), recojo(), 5));
        }
        Respuesta saturada = registrar(pedido("WEB", List.of(lineaPedido(arroz, 1)), recojo(), 5));
        assertThat(saturada.estado()).isEqualTo(503);
        assertThat(saturada.codigo()).isEqualTo("TIENDA_SATURADA");
        assertThat(saturada.cuerpo().path("reintentarEn").asInt()).isPositive();
        assertThat(exigir(get_(PW + "/cantidad-pendientes", e.token()), 200).path("cantidad").asLong()).isEqualTo(10);
    }

    // ---------- Productos sin precio (cambio crear-productos-sin-precio) ----------

    @Test
    void unProductoPublicadoSinPrecioApareceAlCompletarlo() {
        String arroz = producto("ARROZ", 3, 5, null, 50);
        String gorra = exigir(post_("/api/v1/productos", e.token(), Map.of("codigo", "GORRA", "nombre", "Gorra",
                "unidad", "UND")), 201).path("id").asText();
        ingreso(gorra, "INVENTARIO_INICIAL", 10, null);
        tiendaLista(arroz);
        assertThat(put_(TW + "/productos/" + gorra, e.token(), Map.of()).estado()).isEqualTo(204);

        assertThat(exigir(verPublico("/productos"), 200).path("contenido")).hasSize(1);
        assertThat(verPublico("/productos/" + gorra).estado()).isEqualTo(404);
        JsonNode linea = exigir(publico(post(pub("/calculo-carrito")), ipAzar(),
                Map.of("lineas", List.of(lineaPedido(gorra, 1)), "entrega", recojo())), 200).path("lineas").get(0);
        assertThat(linea.toString()).contains("NO_DISPONIBLE");
        assertThat(registrar(pedido("WHATSAPP", List.of(lineaPedido(gorra, 1)), recojo(), 0)).estado())
                .isBetween(400, 499);

        exigir(put_("/api/v1/productos/" + gorra, e.token(), Map.of("codigo", "GORRA", "nombre", "Gorra",
                "unidad", "UND", "precio", 25)), 200);
        assertThat(exigir(verPublico("/productos"), 200).path("contenido")).hasSize(2);
        assertThat(exigir(verPublico("/productos/" + gorra), 200).path("precioVigente").decimalValue())
                .isEqualByComparingTo("25");
    }

    @Test
    void deUnModeloSeOfrecenSoloLasVariantesConPrecio() {
        String arroz = producto("ARROZ", 3, 5, null, 50);
        String polo = exigir(post_("/api/v1/modelos-producto", e.token(), Map.of("codigo", "POLO", "nombre", "Polo",
                "unidad", "UND", "atributos", List.of("TALLA"))), 201).path("id").asText();
        JsonNode creadas = exigir(post_("/api/v1/modelos-producto/" + polo + "/variantes/generacion", e.token(),
                Map.of("valores", Map.of("TALLA", List.of("XS", "S", "M", "L", "XL", "XXL")))), 200).path("creadas");
        String xxl = null;
        for (JsonNode v : creadas) if (v.path("codigo").asText().equals("POLO-XXL")) xxl = v.path("id").asText();
        tiendaLista(arroz);
        assertThat(put_(TW + "/modelos/" + polo, e.token(), Map.of()).estado()).isEqualTo(204);
        assertThat(verPublico("/modelos/" + polo).estado()).isEqualTo(404);

        exigir(put_("/api/v1/modelos-producto/" + polo + "/variantes/" + xxl + "/precio-propio", e.token(),
                Map.of("precio", 45)), 200);
        JsonNode m = exigir(verPublico("/modelos/" + polo), 200);
        assertThat(m.path("combinaciones")).hasSize(1);
        assertThat(m.path("combinaciones").get(0).path("productoId").asText()).isEqualTo(xxl);
        assertThat(m.path("precioDesde").decimalValue()).isEqualByComparingTo("45");
        assertThat(m.path("atributos").toString()).contains("XXL").doesNotContain("\"XS\"");
    }
}
