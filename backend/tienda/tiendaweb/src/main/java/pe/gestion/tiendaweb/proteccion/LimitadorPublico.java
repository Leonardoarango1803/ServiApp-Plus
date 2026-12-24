package pe.gestion.tiendaweb.proteccion;

import java.time.Duration;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;

import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;
import pe.gestion.compartido.api.Parametros;
import pe.gestion.compartido.error.ErrorNegocio;

/**
 * Límites por IP de la tienda web pública, en memoria (Bucket4j y Caffeine), con el patrón del limitador de
 * {@code /auth}. Los límites salen de parámetros globales protegidos: consultas por minuto, imágenes por minuto,
 * registros de pedido por hora y por tienda, y seguimientos con código equivocado por hora. Al superarlos responde 429
 * {@code DEMASIADAS_SOLICITUDES} con {@code Retry-After}.
 */
@Component
public class LimitadorPublico {

    public static final String CONSULTAS_MINUTO = "TIENDA_WEB_CONSULTAS_MINUTO";
    public static final String PEDIDOS_HORA = "TIENDA_WEB_PEDIDOS_HORA";
    public static final String SEGUIMIENTO_HORA = "TIENDA_WEB_SEGUIMIENTO_HORA";
    public static final String CHATS_HORA = "TIENDA_WEB_CHATS_HORA";
    public static final String CHAT_MENSAJES_MINUTO = "TIENDA_WEB_CHAT_MENSAJES_MINUTO";
    public static final String CHAT_CONVERSACION_MINUTO = "TIENDA_WEB_CHAT_CONVERSACION_MINUTO";
    public static final String IMAGENES_MINUTO = "TIENDA_WEB_IMAGENES_MINUTO";

    private final Parametros parametros;
    private final Cache<String, Bucket> cubetas = Caffeine.newBuilder()
            .expireAfterAccess(Duration.ofHours(2))
            .maximumSize(200_000)
            .build();

    public LimitadorPublico(Parametros parametros) {
        this.parametros = parametros;
    }

    /** Consulta al catálogo o al carrito. */
    public void consulta(String ip) {
        consumir("C", ip, parametros.entero(CONSULTAS_MINUTO, null, 120), Duration.ofMinutes(1));
    }

    /** Foto de producto, logo, banner o imagen de campaña: límite propio, más alto que el de las consultas. */
    public void imagen(String ip) {
        consumir("I", ip, parametros.entero(IMAGENES_MINUTO, null, 600), Duration.ofMinutes(1));
    }

    /** Registro de pedido en una tienda (también los rechazados por el campo trampa). */
    public void pedido(UUID empresaId, String ip) {
        consumir("P:" + empresaId, ip, parametros.entero(PEDIDOS_HORA, null, 5), Duration.ofHours(1));
    }

    /** Inicio de un chat en una tienda. */
    public void chat(UUID empresaId, String ip) {
        consumir("CH:" + empresaId, ip, parametros.entero(CHATS_HORA, null, 5), Duration.ofHours(1));
    }

    /** Mensaje de chat: por IP y por conversación, por minuto. */
    public void mensajeChat(String ip, UUID conversacionId) {
        consumir("CM", ip, parametros.entero(CHAT_MENSAJES_MINUTO, null, 30), Duration.ofMinutes(1));
        consumir("CC", conversacionId.toString(), parametros.entero(CHAT_CONVERSACION_MINUTO, null, 10),
                Duration.ofMinutes(1));
    }

    /**
     * Antes de comparar el código de un seguimiento, una cancelación o un retorno del pago: descuenta un intento de la
     * cubeta de códigos equivocados y responde 429 si no queda, aunque el código sea correcto. Al descontar antes de
     * comparar, las consultas en paralelo no pasan del límite.
     */
    public void intentoSeguimiento(String ip) {
        consumir("S", ip, limiteSeguimiento(), Duration.ofHours(1));
    }

    /** El código era correcto: devuelve el intento descontado (sin pasar de la capacidad de la cubeta). */
    public void devolverIntento(String ip) {
        cubeta("S", ip, limiteSeguimiento(), Duration.ofHours(1)).addTokens(1);
    }

    private int limiteSeguimiento() {
        return parametros.entero(SEGUIMIENTO_HORA, null, 10);
    }

    private void consumir(String tipo, String ip, int limite, Duration periodo) {
        ConsumptionProbe p = cubeta(tipo, ip, limite, periodo).tryConsumeAndReturnRemaining(1);
        if (!p.isConsumed()) throw demasiadas(p.getNanosToWaitForRefill());
    }

    private Bucket cubeta(String tipo, String ip, int limite, Duration periodo) {
        int capacidad = Math.max(1, limite);
        return cubetas.get(tipo + ":" + capacidad + ":" + pe.gestion.compartido.red.DireccionIp.clave(ip), k -> Bucket.builder()
                .addLimit(l -> l.capacity(capacidad).refillIntervally(capacidad, periodo))
                .build());
    }

    private static ErrorNegocio demasiadas(long nanos) {
        long segundos = Math.max(1, (nanos + 999_999_999L) / 1_000_000_000L);
        return new ErrorNegocio(HttpStatus.TOO_MANY_REQUESTS, "DEMASIADAS_SOLICITUDES",
                "Demasiadas solicitudes desde esta dirección; intente más tarde")
                .con(ErrorNegocio.REINTENTAR_EN, segundos);
    }
}
