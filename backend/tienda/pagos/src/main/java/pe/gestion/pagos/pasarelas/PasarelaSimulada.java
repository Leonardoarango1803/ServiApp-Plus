package pe.gestion.pagos.pasarelas;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;

/**
 * Pasarela de prueba que se comporta como una real: checkout alojado en la página
 * {@code /api/v1/publico/pagos/cobros-simulados/{idExterno}}, notificaciones firmadas con HMAC-SHA256 usando la clave
 * secreta de la cuenta, consulta y reembolsos. Guarda sus cobros en memoria por 24 horas y cobra 4 % de comisión.
 * Solo admite el modo de prueba: la clave pública empieza con {@code pk_test_} y la secreta con {@code sk_test_}.
 * Las pruebas la controlan con los métodos de simulación, sin red.
 */
@Component
public class PasarelaSimulada implements PasarelaPago {

    public static final String CODIGO = "SIMULADA";
    public static final String CABECERA_FIRMA = "X-Firma-Simulada";
    static final String RUTA = "/api/v1/publico/pagos/cobros-simulados/";
    private static final BigDecimal COMISION = new BigDecimal("0.04");

    /** Un cobro guardado por la pasarela. */
    public static final class CobroSimulado {
        final String idExterno;
        final String descripcion;
        final BigDecimal monto;
        final String moneda;
        final OffsetDateTime venceEn;
        final String medio;
        final String urlNotificacion;
        final String urlRetorno;
        final String claveSecreta;
        volatile String estado = "CREADO";
        volatile BigDecimal montoInformado;
        volatile BigDecimal reembolsado = BigDecimal.ZERO;
        /** Resultado de cada reembolso por su clave: repetir la clave no lo repite. */
        final Map<String, ResultadoReembolso> reembolsos = new ConcurrentHashMap<>();

        CobroSimulado(String idExterno, PasarelaPago.SolicitudCobro s, String claveSecreta) {
            this.idExterno = idExterno;
            this.descripcion = s.descripcion();
            this.monto = s.monto();
            this.moneda = s.moneda();
            this.venceEn = s.venceEn();
            this.medio = s.medios() == null || s.medios().isEmpty() ? "TARJETA" : s.medios().get(0);
            this.urlNotificacion = s.urlNotificacion();
            this.urlRetorno = s.urlRetorno();
            this.claveSecreta = claveSecreta;
        }

        public String estado() { return estado; }
        public BigDecimal monto() { return monto; }
        public String descripcion() { return descripcion; }
        public String urlRetorno() { return urlRetorno; }
        public OffsetDateTime venceEn() { return venceEn; }
    }

    /** Envía una notificación firmada a la dirección de la cuenta. */
    public interface Notificador {
        void enviar(String url, Map<String, String> cabeceras, String cuerpo);
    }

    /** Una notificación lista para enviar. */
    public record Notificacion(String url, Map<String, String> cabeceras, String cuerpo) {}

    private final Cache<String, CobroSimulado> cobros = Caffeine.newBuilder()
            .expireAfterWrite(Duration.ofHours(24)).maximumSize(100_000).build();
    private final ObjectMapper mapper;
    private final Notificador notificador;
    private final String urlPublica;
    private final AtomicBoolean caida = new AtomicBoolean();
    private final AtomicBoolean rechazaReembolsos = new AtomicBoolean();
    private final AtomicBoolean reembolsaSinResponder = new AtomicBoolean();
    private final AtomicBoolean consultaReembolsos = new AtomicBoolean(true);
    private final AtomicInteger reembolsosPedidos = new AtomicInteger();
    private volatile Runnable alReembolsar = () -> { };

    PasarelaSimulada(ObjectMapper mapper, Notificador notificador,
                     @Value("${app.pagos.url-publica:http://localhost:8080}") String urlPublica) {
        this.mapper = mapper;
        this.notificador = notificador;
        this.urlPublica = urlPublica.endsWith("/") ? urlPublica.substring(0, urlPublica.length() - 1) : urlPublica;
    }

    @Override public String codigo() { return CODIGO; }
    @Override public List<String> credenciales() { return List.of("clavePublica", "claveSecreta"); }
    @Override public boolean admiteReembolsos() { return true; }

    @Override
    public Optional<String> verificarCredenciales(Map<String, String> credenciales) {
        caer();
        String publica = credenciales.getOrDefault("clavePublica", "");
        String secreta = credenciales.getOrDefault("claveSecreta", "");
        if (!publica.startsWith("pk_test_") || publica.length() < 12) {
            return Optional.of("La pasarela simulada rechazó la clave pública: debe empezar con pk_test_");
        }
        if (!secreta.startsWith("sk_test_") || secreta.length() < 12) {
            return Optional.of("La pasarela simulada rechazó la clave secreta: debe empezar con sk_test_");
        }
        return Optional.empty();
    }

    @Override
    public CobroCreado crearCobro(Map<String, String> credenciales, SolicitudCobro solicitud) {
        caer();
        String id = "sim_" + UUID.randomUUID().toString().replace("-", "");
        cobros.put(id, new CobroSimulado(id, solicitud, credenciales.get("claveSecreta")));
        return new CobroCreado(id, urlPublica + RUTA + id);
    }

    @Override
    public EstadoExterno consultar(Map<String, String> credenciales, String idExterno) {
        caer();
        CobroSimulado c = requerido(idExterno);
        String estado = vigente(c);
        BigDecimal monto = c.montoInformado != null ? c.montoInformado : c.monto;
        BigDecimal comision = "APROBADO".equals(estado) ? monto.multiply(COMISION).setScale(2, RoundingMode.HALF_UP)
                : null;
        return new EstadoExterno(estado, monto, c.moneda, comision, "APROBADO".equals(estado) ? c.medio : null);
    }

    @Override
    public Optional<String> verificarNotificacion(Map<String, String> credenciales, Map<String, String> cabeceras,
                                                  String cuerpo) {
        String firma = cabeceras.entrySet().stream().filter(e -> e.getKey().equalsIgnoreCase(CABECERA_FIRMA))
                .map(Map.Entry::getValue).findFirst().orElse(null);
        String secreta = credenciales.get("claveSecreta");
        if (firma == null || secreta == null || cuerpo == null) {
            return Optional.empty();
        }
        byte[] esperada = HexFormat.of().parseHex(firmar(secreta, cuerpo));
        byte[] recibida;
        try {
            recibida = HexFormat.of().parseHex(firma);
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
        if (!MessageDigest.isEqual(esperada, recibida)) {
            return Optional.empty();
        }
        try {
            JsonNode json = mapper.readTree(cuerpo);
            return Optional.ofNullable(json.path("id").textValue());
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    @Override
    public ResultadoReembolso reembolsar(Map<String, String> credenciales, String idExterno, BigDecimal monto,
                                         String clave) {
        reembolsosPedidos.incrementAndGet();
        alReembolsar.run();
        caer();
        CobroSimulado c = requerido(idExterno);
        ResultadoReembolso r;
        synchronized (c) {
            r = c.reembolsos.computeIfAbsent(clave, k -> devolver(c, monto));
        }
        if (reembolsaSinResponder.get()) {
            throw new PasarelaNoDisponible("La pasarela simulada no respondió el reembolso");
        }
        return r;
    }

    private ResultadoReembolso devolver(CobroSimulado c, BigDecimal monto) {
        if (rechazaReembolsos.get()) {
            return new ResultadoReembolso(false, null, "La pasarela simulada rechazó el reembolso");
        }
        if (!"APROBADO".equals(c.estado) || c.reembolsado.add(monto).compareTo(c.monto) > 0) {
            return new ResultadoReembolso(false, null, "El monto supera lo cobrado o el cobro no está aprobado");
        }
        c.reembolsado = c.reembolsado.add(monto);
        return new ResultadoReembolso(true, "sim_ref_" + UUID.randomUUID().toString().substring(0, 8), null);
    }

    @Override
    public ReembolsoExterno consultarReembolso(Map<String, String> credenciales, String idExterno, String clave) {
        caer();
        if (!consultaReembolsos.get()) {
            return ReembolsoExterno.sinDefinir();
        }
        ResultadoReembolso r = requerido(idExterno).reembolsos.get(clave);
        if (r == null) {
            return new ReembolsoExterno(EstadoReembolso.NO_EXISTE, null, null);
        }
        return new ReembolsoExterno(r.exitoso() ? EstadoReembolso.DEVUELTO : EstadoReembolso.RECHAZADO,
                r.referencia(), r.error());
    }

    // ---------- Página de pago ----------

    /** El cobro, si la pasarela lo tiene. */
    public Optional<CobroSimulado> cobro(String idExterno) {
        return Optional.ofNullable(cobros.getIfPresent(idExterno));
    }

    /** El cliente abrió la página de pago: el cobro queda pendiente. */
    public void iniciar(String idExterno) {
        CobroSimulado c = requerido(idExterno);
        if ("CREADO".equals(vigente(c)) || "RECHAZADO".equals(c.estado)) {
            c.estado = "PENDIENTE";
        }
    }

    /**
     * El cliente eligió un resultado en la página. APROBADO y RECHAZADO notifican; SIN_RESPUESTA deja el cobro
     * pendiente sin avisar. Un cobro vencido ya no se puede pagar.
     */
    public String elegir(String idExterno, String resultado) {
        CobroSimulado c = requerido(idExterno);
        String estado = vigente(c);
        if ("EXPIRADO".equals(estado) || "APROBADO".equals(estado)) {
            return estado;
        }
        return switch (resultado) {
            case "APROBADO", "RECHAZADO" -> resolver(idExterno, resultado, true);
            default -> {
                c.estado = "PENDIENTE";
                yield "PENDIENTE";
            }
        };
    }

    // ---------- Simulación (pruebas y demostraciones) ----------

    /** Fija el estado del cobro, aunque haya vencido (pago tardío), y opcionalmente envía la notificación. */
    public String resolver(String idExterno, String estado, boolean notificar) {
        CobroSimulado c = requerido(idExterno);
        c.estado = estado;
        if (notificar && c.urlNotificacion != null) {
            Notificacion n = notificacion(idExterno);
            notificador.enviar(n.url(), n.cabeceras(), n.cuerpo());
        }
        return estado;
    }

    /** La notificación firmada que la pasarela enviaría por el cobro. */
    public Notificacion notificacion(String idExterno) {
        CobroSimulado c = requerido(idExterno);
        String cuerpo = "{\"id\":\"" + idExterno + "\",\"tipo\":\"cobro.actualizado\"}";
        return new Notificacion(c.urlNotificacion, Map.of(CABECERA_FIRMA, firmar(c.claveSecreta, cuerpo)), cuerpo);
    }

    /** La pasarela informará este monto al consultar el cobro (para probar un monto distinto). */
    public void informarMonto(String idExterno, BigDecimal monto) {
        requerido(idExterno).montoInformado = monto;
    }

    /** Con {@code true}, la pasarela deja de responder. */
    public void caida(boolean valor) {
        caida.set(valor);
    }

    /** Con {@code true}, la pasarela rechaza los reembolsos. */
    public void rechazarReembolsos(boolean valor) {
        rechazaReembolsos.set(valor);
    }

    /** Con {@code true}, la pasarela atiende el reembolso pero su respuesta no llega. */
    public void reembolsarSinResponder(boolean valor) {
        reembolsaSinResponder.set(valor);
    }

    /** Con {@code false}, la pasarela no permite preguntar por un reembolso. */
    public void consultarReembolsos(boolean valor) {
        consultaReembolsos.set(valor);
    }

    /** Se ejecuta al recibir cada reembolso, antes de atenderlo. */
    public void alReembolsar(Runnable accion) {
        alReembolsar = accion;
    }

    /** Cuántos reembolsos recibió la pasarela desde que arrancó. */
    public int reembolsosPedidos() {
        return reembolsosPedidos.get();
    }

    // ---------- Internos ----------

    private String vigente(CobroSimulado c) {
        String e = c.estado;
        if (("CREADO".equals(e) || "PENDIENTE".equals(e) || "RECHAZADO".equals(e))
                && c.venceEn != null && OffsetDateTime.now().isAfter(c.venceEn)) {
            c.estado = "EXPIRADO";
        }
        return c.estado;
    }

    private CobroSimulado requerido(String idExterno) {
        CobroSimulado c = idExterno == null ? null : cobros.getIfPresent(idExterno);
        if (c == null) {
            throw new PasarelaNoDisponible("La pasarela simulada no tiene el cobro " + idExterno);
        }
        return c;
    }

    private void caer() {
        if (caida.get()) {
            throw new PasarelaNoDisponible("La pasarela simulada no responde");
        }
    }

    static String firmar(String clave, String cuerpo) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(clave.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(cuerpo.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("No se pudo firmar la notificación", e);
        }
    }
}
