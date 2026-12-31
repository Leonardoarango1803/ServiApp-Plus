package pe.gestion.auth;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.RejectedExecutionHandler;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.util.HtmlUtils;

import jakarta.annotation.PreDestroy;
import pe.gestion.auth.control.EnlaceContrasena;
import pe.gestion.auth.control.EnlaceContrasenaRepositorio;
import pe.gestion.auth.control.Usuario;
import pe.gestion.auth.control.UsuarioRepositorio;
import pe.gestion.auth.seguridad.PropiedadesSeguridad;
import pe.gestion.auth.servicio.EmisorTokens;
import pe.gestion.auth.servicio.SesionesPersona;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.persistencia.ConfiguracionPersistencia;
import pe.gestion.compartido.persistencia.TransaccionControl;
import pe.gestion.compartido.tiempo.Fechas;

/**
 * Recuperación de la contraseña: envía al correo de la cuenta un enlace para crear otra. Pedirlo no cambia nada; la
 * contraseña cambia cuando alguien usa el enlace ({@link AccesosApi#crearContrasena}).
 */
@Service
public class RecuperacionApi {

    private static final Logger log = LoggerFactory.getLogger(RecuperacionApi.class);

    /** Enlace ya guardado, por enviar. {@code token} solo existe aquí. */
    public record Emitido(UUID enlaceId, UUID usuarioId, String correo, String saludo, OffsetDateTime vence,
                          String token) {
        @Override
        public String toString() {
            return "Emitido[usuarioId=" + usuarioId + ", vence=" + vence + "]";
        }
    }

    /** Lo que ve el operador que lo pidió: a qué correo fue y si salió. Nunca el enlace. */
    public record Enviado(String correo, OffsetDateTime vence, boolean correoEnviado) {}

    private final UsuarioRepositorio usuarios;
    private final EnlaceContrasenaRepositorio enlaces;
    private final SesionesPersona sesiones;
    private final AccesosApi accesos;
    private final PropiedadesSeguridad.Recuperacion propiedades;
    private final TransactionTemplate tx;

    /** Pedidos públicos. Con la cola llena se descartan: la persona puede volver a pedirlo. */
    private final ThreadPoolExecutor pedidos = hilos(2, "recuperacion-", new ThreadPoolExecutor.AbortPolicy());
    /** Avisos de contraseña cambiada: nadie los repetiría, así que con la cola llena los envía quien llama. */
    private final ThreadPoolExecutor avisos = hilos(1, "aviso-contrasena-", new ThreadPoolExecutor.CallerRunsPolicy());

    private static ThreadPoolExecutor hilos(int n, String nombre, RejectedExecutionHandler siEstaLlena) {
        return new ThreadPoolExecutor(n, n, 0, TimeUnit.SECONDS, new ArrayBlockingQueue<>(200),
                Thread.ofPlatform().name(nombre, 0).daemon(true).factory(), siEstaLlena);
    }

    RecuperacionApi(UsuarioRepositorio usuarios, EnlaceContrasenaRepositorio enlaces, SesionesPersona sesiones,
                    AccesosApi accesos, PropiedadesSeguridad.Recuperacion propiedades,
                    @Qualifier(ConfiguracionPersistencia.TX_CONTROL) PlatformTransactionManager txControl) {
        this.usuarios = usuarios;
        this.enlaces = enlaces;
        this.sesiones = sesiones;
        this.accesos = accesos;
        this.propiedades = propiedades;
        this.tx = new TransactionTemplate(txControl);
    }

    @PreDestroy
    void cerrar() throws InterruptedException {
        pedidos.shutdown();
        avisos.shutdown();
        pedidos.awaitTermination(10, TimeUnit.SECONDS);
        avisos.awaitTermination(30, TimeUnit.SECONDS);
    }

    /** Tareas terminadas desde el arranque: así una prueba espera lo que ocurre después de responder. */
    long tareasTerminadas() {
        return pedidos.getCompletedTaskCount() + avisos.getCompletedTaskCount();
    }

    /** Corre después de responder, con el id de la solicitud en el log. */
    private static void despues(ThreadPoolExecutor donde, String que, Runnable tarea) {
        Map<String, String> contexto = MDC.getCopyOfContextMap();
        try {
            donde.execute(() -> {
                Map<String, String> anterior = MDC.getCopyOfContextMap();
                try {
                    ponerContexto(contexto);
                    tarea.run();
                } catch (RuntimeException e) {
                    log.warn("No se pudo {}", que, e);
                } finally {
                    ponerContexto(anterior);
                }
            });
        } catch (RejectedExecutionException e) {
            log.warn("No se pudo {}: hay demasiados en espera", que);
        }
    }

    private static void ponerContexto(Map<String, String> contexto) {
        if (contexto == null) {
            MDC.clear();
        } else {
            MDC.setContextMap(contexto);
        }
    }

    // ---------- Pedir el enlace ----------

    /**
     * Pedido público. Vuelve enseguida: buscar la cuenta y enviar el correo ocurren después, para que ni la respuesta
     * ni su tiempo digan si ese correo tiene cuenta.
     */
    public void pedir(String correo) {
        accesos.correoConfigurado("La plataforma no tiene correo saliente configurado; escriba a soporte");
        despues(pedidos, "preparar un enlace de recuperación", () -> {
            Emitido emitido = tx.execute(estado -> emitirParaLaPersona(correo));
            if (emitido != null) {
                entregar(emitido);
            }
        });
    }

    private Emitido emitirParaLaPersona(String correo) {
        Usuario u = usuarios.buscarPorCorreo(correo).flatMap(x -> sesiones.tomarTurno(x.getId()))
                .filter(Usuario::isActivo).orElse(null);
        if (u == null || alcanzoElMaximo(u)) {
            return null;
        }
        return emitir(u, null, null);
    }

    /**
     * Enlace pedido por un operador para otra persona, en la transacción de quien llama. Se envía después de confirmar,
     * con {@link #entregar}.
     */
    @TransaccionControl
    public Emitido emitirPorOperador(UUID usuarioId, UUID operadorId, String motivo) {
        if (motivo == null || motivo.isBlank() || motivo.strip().length() > 300) {
            throw ErrorNegocio.validacion("motivo", "Escriba el motivo, de hasta 300 caracteres");
        }
        accesos.correoConfigurado("La plataforma no tiene correo saliente configurado");
        Usuario u = sesiones.tomarTurno(usuarioId)
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Cuenta no encontrada"));
        if (!u.isActivo()) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "CUENTA_INACTIVA", "La cuenta está desactivada");
        }
        if (u.accesoPendiente()) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "ACCESO_PENDIENTE",
                    "Esta persona aún no creó su contraseña: genérele otro acceso");
        }
        if (alcanzoElMaximo(u)) {
            throw new ErrorNegocio(HttpStatus.TOO_MANY_REQUESTS, "DEMASIADOS_ENVIOS",
                    "Ya se enviaron " + propiedades.maximoPorHora() + " enlaces a esta cuenta en la última hora");
        }
        return emitir(u, operadorId, motivo.strip());
    }

    private boolean alcanzoElMaximo(Usuario u) {
        return enlaces.recuperacionesDesde(u.getId(), ahora().minusHours(1)) >= propiedades.maximoPorHora();
    }

    /** Con el turno de la cuenta tomado. No toca el primer acceso: lo pudo pedir cualquiera que sepa el correo. */
    private Emitido emitir(Usuario u, UUID operadorId, String motivo) {
        String token = EmisorTokens.tokenAleatorio();
        OffsetDateTime vence = ahora().plus(propiedades.vigencia());
        EnlaceContrasena e = enlaces.save(EnlaceContrasena.deRecuperacion(u.getId(), EmisorTokens.hash(token), vence,
                operadorId, motivo));
        return new Emitido(e.getId(), u.getId(), u.getCorreo(), AccesosApi.saludo(u), vence, token);
    }

    private static OffsetDateTime ahora() {
        return OffsetDateTime.now(ZoneOffset.UTC);
    }

    // ---------- Enviar ----------

    /**
     * Envía un enlace ya confirmado en la base y dice si salió. Solo entonces anula los de recuperación anteriores; si
     * no salió, lo descarta y el anterior sigue sirviendo.
     */
    public Enviado entregar(Emitido emitido) {
        boolean enviado = false;
        try {
            enviar(emitido);
            enviado = true;
        } catch (RuntimeException e) {
            log.warn("No se pudo enviar el enlace de recuperación a la cuenta {}", emitido.usuarioId(), e);
        }
        boolean salio = enviado;
        tx.executeWithoutResult(estado -> cerrarEnvio(emitido, salio));
        return new Enviado(emitido.correo(), emitido.vence(), enviado);
    }

    private void cerrarEnvio(Emitido emitido, boolean salio) {
        if (sesiones.tomarTurno(emitido.usuarioId()).isEmpty()) {
            return;
        }
        if (!salio) {
            enlaces.descartar(emitido.enlaceId());
            return;
        }
        OffsetDateTime ahora = ahora();
        List<EnlaceContrasena> abiertos = enlaces.abiertos(emitido.usuarioId()).stream()
                .filter(e -> !e.esDePrimerAcceso()).toList();
        abiertos.stream().filter(e -> e.getId().equals(emitido.enlaceId())).findFirst().ifPresent(este ->
                abiertos.stream().filter(e -> e.getCreadoEn().isBefore(este.getCreadoEn()))
                        .forEach(e -> e.anular(ahora)));
    }

    private void enviar(Emitido e) {
        String enlace = accesos.enlace(e.token());
        String vence = Fechas.escrita(e.vence());
        String texto = e.saludo() + "\n\n"
                + "Para crear una contraseña nueva, abre este enlace antes del " + vence + ":\n\n" + enlace + "\n\n"
                + "Sirve una sola vez. Si no lo pediste, ignóralo: tu contraseña sigue siendo la misma.\n";
        String html = "<p>" + HtmlUtils.htmlEscape(e.saludo()) + "</p>"
                + "<p>Para crear una contraseña nueva, abre este enlace antes del " + vence + ":</p><p><a href=\""
                + HtmlUtils.htmlEscape(enlace) + "\">Crear una contraseña nueva</a></p>"
                + "<p>Sirve una sola vez. Si no lo pediste, ignóralo: tu contraseña sigue siendo la misma.</p>";
        accesos.correoConfigurado("La plataforma no tiene correo saliente configurado")
                .enviar(e.correo(), "Recupera tu contraseña", texto, html);
    }

    // ---------- Usar el enlace ----------

    /** Guarda la contraseña con el token de un enlace y, si era de recuperación, avisa del cambio a su correo. */
    public void crearContrasena(String token, String clave) {
        AccesosApi.ContrasenaCreada creada = accesos.crearContrasena(token, clave);
        if (creada.recuperada()) {
            despues(avisos, "avisar del cambio de contraseña a la cuenta " + creada.usuarioId(), () -> avisar(creada));
        }
    }

    private void avisar(AccesosApi.ContrasenaCreada c) {
        String aviso = "Tu contraseña cambió y cerramos las sesiones que tenías abiertas.";
        String consejo = "Si no fuiste tú, pide otro enlace de recuperación y revisa quién puede abrir este correo.";
        accesos.correoConfigurado("La plataforma no tiene correo saliente configurado").enviar(c.correo(),
                "Tu contraseña cambió", c.saludo() + "\n\n" + aviso + "\n\n" + consejo + "\n",
                "<p>" + HtmlUtils.htmlEscape(c.saludo()) + "</p><p>" + aviso + "</p><p>" + consejo + "</p>");
    }
}
