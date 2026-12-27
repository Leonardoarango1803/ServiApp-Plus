package pe.gestion.pagos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import com.fasterxml.jackson.databind.JsonNode;

import pe.gestion.compartido.api.CobrosEnLinea;
import pe.gestion.compartido.contexto.ContextoEmpresa;
import pe.gestion.pagos.pasarelas.PasarelaSimulada;
import pe.gestion.pagos.servicio.ConsultaCobros;
import pe.gestion.pagos.servicio.ReembolsosServicio;
import pe.gestion.soporte.CanalesDePrueba;
import pe.gestion.tiendaweb.PruebaTiendaWeb;

/** Base de las pruebas de pagos en línea: cuenta de la pasarela simulada y entrega de sus notificaciones. */
public abstract class PruebaPagos extends PruebaTiendaWeb {

    protected static final String CUENTAS = "/api/v1/cuentas-pasarela";
    protected static final String COBROS = "/api/v1/cobros-en-linea";
    protected static final String CLAVE_PUBLICA = "pk_test_publica9876";
    protected static final String CLAVE_SECRETA = "sk_test_abcd1234";

    @Autowired
    protected PasarelaSimulada simulada;

    @Autowired
    protected CanalesDePrueba.NotificacionesDePrueba notificaciones;

    @Autowired
    protected CobrosEnLinea cobros;

    @Autowired
    protected ConsultaCobros consulta;

    @Autowired
    protected ReembolsosServicio reembolsos;

    @BeforeEach
    void prepararPagos() {
        notificaciones.enviadas.clear();
        simulada.caida(false);
        simulada.rechazarReembolsos(false);
        simulada.reembolsarSinResponder(false);
        simulada.consultarReembolsos(true);
        simulada.alReembolsar(() -> { });
    }

    @Autowired
    protected pe.gestion.plataforma.pagos.CatalogoPasarelasServicio catalogo;

    @AfterEach
    void restaurarPasarela() {
        simulada.caida(false);
        simulada.rechazarReembolsos(false);
        simulada.reembolsarSinResponder(false);
        simulada.consultarReembolsos(true);
        simulada.alReembolsar(() -> { });
        catalogo.cambiarEstado("SIMULADA", true);
    }

    protected static Map<String, Object> conexion(String secreta, String... medios) {
        return Map.of("pasarela", "SIMULADA", "modo", "PRUEBA",
                "credenciales", Map.of("clavePublica", CLAVE_PUBLICA, "claveSecreta", secreta),
                "medios", medios.length == 0 ? List.of("TARJETA") : List.of(medios));
    }

    /** Conecta y activa una cuenta de la pasarela simulada en modo de prueba; devuelve la cuenta. */
    protected JsonNode cuentaActiva() {
        JsonNode cuenta = exigir(post_(CUENTAS, e.token(), conexion(CLAVE_SECRETA)), 201);
        return exigir(patch_(CUENTAS + "/" + cuenta.path("id").asText() + "/estado", e.token(),
                Map.of("activa", true)), 200);
    }

    protected <T> T enEmpresa(Supplier<T> accion) {
        return ContextoEmpresa.ejecutarComo(e.id(), accion);
    }

    protected CobrosEnLinea.CobroCreado crearCobro(String referencia, String monto, int minutos) {
        return enEmpresa(() -> cobros.crearCobro(referencia, "Cobro " + referencia, new BigDecimal(monto),
                OffsetDateTime.now().plusMinutes(minutos), "https://tienda.test/retorno/" + referencia));
    }

    protected static String idExterno(CobrosEnLinea.CobroCreado c) {
        return c.urlPago().substring(c.urlPago().lastIndexOf('/') + 1);
    }

    protected String estadoCobro(UUID cobroId) {
        return exigir(get_(COBROS + "/" + cobroId, e.token()), 200).path("estado").asText();
    }

    protected JsonNode cobro(UUID cobroId) {
        return exigir(get_(COBROS + "/" + cobroId, e.token()), 200);
    }

    /** Entrega por HTTP una notificación (sin autenticación, como la pasarela); devuelve el estado HTTP. */
    protected int entregar(String url, Map<String, String> cabeceras, String cuerpo) {
        try {
            var b = post(url.replace("https://api.plataforma.test", "")).contentType(MediaType.APPLICATION_JSON)
                    .content(cuerpo);
            cabeceras.forEach(b::header);
            MvcResult r = mvc.perform(b).andReturn();
            return r.getResponse().getStatus();
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    /** Entrega la última notificación que envió la pasarela simulada. */
    protected int entregarUltima() {
        assertThat(notificaciones.enviadas).isNotEmpty();
        CanalesDePrueba.NotificacionesDePrueba.Enviada n = notificaciones.enviadas.get(notificaciones.enviadas.size() - 1);
        return entregar(n.url(), n.cabeceras(), n.cuerpo());
    }

    /** Un pedido de la tienda web (3 unidades de 20 más 8 de envío) ya pagado en línea; devuelve su id. */
    protected String pedidoPagado(String productoId) {
        JsonNode registro = registrarOk(pedido("WEB", List.of(lineaPedido(productoId, 3)), delivery(), 68,
                "medioPago", "PAGO_EN_LINEA"));
        String url = registro.path("pago").path("urlPago").asText();
        simulada.resolver(url.substring(url.lastIndexOf('/') + 1), "APROBADO", true);
        assertThat(entregarUltima()).isEqualTo(200);
        String id = idPedido(registro.path("numero").asText());
        assertThat(detalle(id).path("estado").asText()).isEqualTo("PAGADO");
        return id;
    }
}
