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

/** Base de las pruebas de la tienda web: tienda configurada y publicada, pedidos públicos y gestión. */
public abstract class PruebaTiendaWeb extends PruebaSimuladores {

    protected static final String TW = "/api/v1/tienda-web";
    protected static final String PW = "/api/v1/pedidos-web";
    protected static final String WHATSAPP_TIENDA = "+51987654321";

    @Autowired
    protected VencimientosPedidos vencimientos;

    @Autowired
    protected CanalesDePrueba.WhatsAppDePrueba whatsapp;

    @Autowired
    protected CanalesDePrueba.CaptchaDePrueba captcha;

    protected String slug;
    protected String zona;
    protected int secuenciaTelefono;

    @BeforeEach
    void prepararTienda() {
        slug = "tienda-" + e.ruc();
        whatsapp.configurado.set(false);
        captcha.configurado.set(true);
    }

    // ---------- Utilidades ----------

    protected String pub(String ruta) {
        return "/api/v1/publico/tiendas/" + slug + ruta;
    }

    protected static String ipAzar() {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        return "10." + r.nextInt(1, 255) + "." + r.nextInt(1, 255) + "." + r.nextInt(1, 255);
    }

    protected Respuesta publico(MockHttpServletRequestBuilder b, String ip, Object cuerpo) {
        b.with(r -> {
            r.setRemoteAddr(ip);
            return r;
        });
        return ejecutar(b, null, cuerpo);
    }

    protected Respuesta verPublico(String ruta) {
        return publico(get(pub(ruta)), ipAzar(), null);
    }

    protected String telefono() {
        return String.format("+519%08d", 10_000_000 + (++secuenciaTelefono) + ThreadLocalRandom.current().nextInt(1000) * 100);
    }

    protected Map<String, Object> datos(Object... extra) {
        Map<String, Object> d = new HashMap<>(Map.of("slug", slug, "nombre", "Bodega " + e.ruc(),
                "whatsapp", WHATSAPP_TIENDA, "mediosPago", List.of("EFECTIVO", "YAPE"),
                "canales", List.of("WHATSAPP", "WEB")));
        for (int i = 0; i < extra.length; i += 2) d.put((String) extra[i], extra[i + 1]);
        return d;
    }

    protected JsonNode configurar(Object... extra) {
        return exigir(put_(TW, e.token(), datos(extra)), 200);
    }

    /** Tienda publicada con recojo en la sede, una zona (envío 8, mínimo 30) y el producto indicado. */
    protected void tiendaLista(String producto, Object... extra) {
        configurar(extra);
        exigir(put_(TW + "/recojos/" + sede, e.token(), Map.of("almacenId", tienda)), 200);
        zona = exigir(post_(TW + "/zonas", e.token(), Map.of("nombre", "Miraflores", "costoEnvio", 8, "minimo", 30,
                "sedeId", sede, "almacenId", tienda)), 201).path("id").asText();
        publicar(producto);
        exigir(patch_(TW + "/estado", e.token(), Map.of("publicada", true)), 200);
    }

    protected void publicar(String producto) {
        assertThat(put_(TW + "/productos/" + producto, e.token(), Map.of("destacado", true)).estado()).isEqualTo(204);
    }

    protected static Map<String, Object> lineaPedido(String producto, Object cantidad) {
        return Map.of("productoId", producto, "cantidad", cantidad);
    }

    protected Map<String, Object> recojo() {
        return Map.of("tipo", "RECOJO", "sedeId", sede);
    }

    protected Map<String, Object> delivery() {
        return Map.of("tipo", "DELIVERY", "zonaId", zona);
    }

    protected Map<String, Object> pedido(String canal, List<Map<String, Object>> lineas, Map<String, Object> entrega,
                                       Object total, Object... extra) {
        Map<String, Object> p = new HashMap<>(Map.of("canal", canal, "lineas", lineas, "entrega", entrega,
                "medioPago", "EFECTIVO", "nombre", "Cliente Prueba", "telefono", telefono(),
                "totalVisto", total, "captcha", "ok"));
        if ("DELIVERY".equals(entrega.get("tipo"))) {
            p.put("direccion", "Av. Larco 123, Miraflores");
        }
        for (int i = 0; i < extra.length; i += 2) {
            if (extra[i + 1] == null) p.remove((String) extra[i]); else p.put((String) extra[i], extra[i + 1]);
        }
        return p;
    }

    protected Respuesta registrar(Map<String, Object> pedido, String clave, String ip) {
        MockHttpServletRequestBuilder b = post(pub("/pedidos"));
        if (clave != null) b.header("Idempotency-Key", clave);
        return publico(b, ip, pedido);
    }

    protected Respuesta registrar(Map<String, Object> pedido) {
        return registrar(pedido, UUID.randomUUID().toString(), ipAzar());
    }

    protected JsonNode registrarOk(Map<String, Object> pedido) {
        return exigir(registrar(pedido), 201);
    }

    /** Id del pedido en la bandeja a partir de su número. */
    protected String idPedido(String numero) {
        for (JsonNode p : exigir(get_(PW + "?q=" + numero, e.token()), 200).path("contenido")) {
            if (p.path("numero").asText().equals(numero)) return p.path("id").asText();
        }
        throw new AssertionError("No está el pedido " + numero);
    }

    protected JsonNode detalle(String id) {
        return exigir(get_(PW + "/" + id, e.token()), 200);
    }

    protected BigDecimal stockTienda(String producto) {
        BigDecimal total = BigDecimal.ZERO;
        for (JsonNode d : stock(producto).path("detalle")) {
            if (d.path("almacenId").asText().equals(tienda)) total = total.add(d.path("cantidad").decimalValue());
        }
        return total;
    }

    protected void procesarVencimientos(OffsetDateTime ahora) {
        ContextoEmpresa.ejecutarComo(e.id(), () -> vencimientos.procesar(ahora));
    }

    protected static byte[] png(int ancho, int alto) throws Exception {
        BufferedImage img = new BufferedImage(ancho, alto, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }

    protected Respuesta subirFoto(String producto, byte[] contenido, String token) {
        return ejecutar(multipart("/api/v1/productos/" + producto + "/fotos")
                .file(new MockMultipartFile("archivo", "foto.png", MediaType.IMAGE_PNG_VALUE, contenido)), token, null);
    }

    protected static List<String> textos(JsonNode arreglo) {
        List<String> r = new ArrayList<>();
        arreglo.forEach(n -> r.add(n.asText()));
        return r;
    }

}
