package pe.gestion.mesaayuda.servicio;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.locks.ReentrantLock;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import pe.gestion.compartido.archivos.AlmacenArchivos;
import pe.gestion.compartido.contexto.ContextoEmpresa;
import pe.gestion.compartido.persistencia.EsperaBloqueos;
import pe.gestion.mesaayuda.canales.CanalMensajeria;
import pe.gestion.mesaayuda.datos.MesaAyuda;
import pe.gestion.mesaayuda.datos.MesaAyuda.Adjunto;
import pe.gestion.mesaayuda.datos.MesaAyuda.Canal;
import pe.gestion.mesaayuda.datos.MesaAyuda.Contacto;
import pe.gestion.mesaayuda.datos.MesaAyuda.Conversacion;
import pe.gestion.mesaayuda.datos.MesaAyuda.Mensaje;
import pe.gestion.mesaayuda.datos.RepositoriosMesaAyuda.AdjuntoRepositorio;
import pe.gestion.mesaayuda.datos.RepositoriosMesaAyuda.CanalRepositorio;
import pe.gestion.mesaayuda.datos.RepositoriosMesaAyuda.ContactoRepositorio;
import pe.gestion.mesaayuda.datos.RepositoriosMesaAyuda.ConversacionRepositorio;
import pe.gestion.mesaayuda.datos.RepositoriosMesaAyuda.MensajeRepositorio;

/**
 * Envía los mensajes salientes de WhatsApp después del commit, en un hilo virtual (en el mismo hilo con
 * {@code app.mesa-ayuda.procesamiento-sincrono=true}). Los envíos de una misma conversación se serializan para que no
 * se desordenen. El resultado deja el mensaje ENVIADO con su id externo, o FALLIDO con el error sin credenciales.
 * También descarga los adjuntos entrantes.
 */
@Service
public class Envios {

    private static final Logger LOG = LoggerFactory.getLogger(Envios.class);

    private final MensajeRepositorio mensajes;
    private final ConversacionRepositorio conversaciones;
    private final ContactoRepositorio contactos;
    private final CanalRepositorio canales;
    private final AdjuntoRepositorio adjuntos;
    private final CanalesServicio canalesServicio;
    private final Adjuntos archivos;
    private final AlmacenArchivos almacen;
    private final TransactionTemplate tx;
    private final Executor ejecutor;
    private final Cache<UUID, ReentrantLock> candados = Caffeine.newBuilder()
            .expireAfterAccess(Duration.ofMinutes(10)).build();

    @PersistenceContext
    private EntityManager em;

    Envios(MensajeRepositorio mensajes, ConversacionRepositorio conversaciones, ContactoRepositorio contactos,
           CanalRepositorio canales, AdjuntoRepositorio adjuntos, CanalesServicio canalesServicio, Adjuntos archivos,
           AlmacenArchivos almacen, PlatformTransactionManager transacciones,
           @Value("${app.mesa-ayuda.procesamiento-sincrono:false}") boolean sincrono) {
        this.mensajes = mensajes;
        this.conversaciones = conversaciones;
        this.contactos = contactos;
        this.canales = canales;
        this.adjuntos = adjuntos;
        this.canalesServicio = canalesServicio;
        this.archivos = archivos;
        this.almacen = almacen;
        this.tx = new TransactionTemplate(transacciones);
        // REQUIRES_NEW: después del commit, los recursos de la transacción anterior pueden seguir ligados al hilo.
        this.tx.setPropagationBehavior(org.springframework.transaction.TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.ejecutor = sincrono ? Runnable::run : Executors.newVirtualThreadPerTaskExecutor();
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    void alEncolar(Atencion.MensajePorEnviar e) {
        ejecutor.execute(() -> {
            try {
                ContextoEmpresa.ejecutarComo(e.empresaId(), () -> enviar(e.mensajeId()));
            } catch (RuntimeException ex) {
                LOG.warn("No se pudo enviar el mensaje {}: {}", e.mensajeId(), ex.getMessage());
            }
        });
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    void alRecibirAdjunto(Atencion.AdjuntoPorDescargar e) {
        ejecutor.execute(() -> {
            try {
                ContextoEmpresa.ejecutarComo(e.empresaId(), () -> descargar(e.adjuntoId()));
            } catch (RuntimeException ex) {
                LOG.warn("No se pudo descargar el adjunto {}: {}", e.adjuntoId(), ex.getMessage());
            }
        });
    }

    /** Lo que hace falta para enviar, leído en una transacción corta. */
    private record Envio(Mensaje mensaje, Canal canal, String telefono, Adjunto adjunto) {}

    /** Envía un mensaje PENDIENTE de WhatsApp y guarda el resultado. */
    public void enviar(UUID mensajeId) {
        Mensaje previo = mensajes.findById(mensajeId).orElse(null);
        if (previo == null) return;
        ReentrantLock candado = candados.get(previo.conversacionId, k -> new ReentrantLock());
        candado.lock();
        try {
            Envio envio = tx.execute(s -> {
                Mensaje m = mensajes.findById(mensajeId).orElse(null);
                if (m == null || !MesaAyuda.M_PENDIENTE.equals(m.estado)) return null;
                Conversacion conv = conversaciones.findById(m.conversacionId).orElseThrow();
                Contacto contacto = contactos.findById(conv.contactoId).orElseThrow();
                Canal canal = canales.findById(m.canalId).orElseThrow();
                Adjunto a = adjuntos.findByMensajeIdIn(java.util.List.of(m.id)).stream().findFirst().orElse(null);
                return new Envio(m, canal, contacto.telefono, a);
            });
            if (envio == null) return;
            String idExterno = null;
            String error = null;
            Map<String, String> cred = null;
            try {
                if (!envio.canal().activo) {
                    throw new CanalMensajeria.EnvioRechazado("El canal está desactivado");
                }
                if (envio.telefono() == null) {
                    throw new CanalMensajeria.EnvioRechazado("El contacto no tiene teléfono");
                }
                cred = canalesServicio.credencialesDe(envio.canal());
                CanalMensajeria impl = canalesServicio.implementacion(envio.canal());
                Mensaje m = envio.mensaje();
                if (MesaAyuda.PLANTILLA.equals(m.tipo)) {
                    String[] partes = m.plantilla.split("\\|", 2);
                    idExterno = impl.enviarPlantilla(cred, envio.telefono(), partes[0], partes.length > 1 ? partes[1] : "es",
                            m.parametros);
                } else if (envio.adjunto() != null) {
                    Adjunto a = envio.adjunto();
                    byte[] contenido = almacen.abrir(a.ruta)
                            .orElseThrow(() -> new CanalMensajeria.EnvioRechazado("El adjunto ya no existe"));
                    idExterno = impl.enviarAdjunto(cred, envio.telefono(), m.tipo, a.tipo, a.nombre, contenido, m.texto);
                } else {
                    idExterno = impl.enviarTexto(cred, envio.telefono(), m.texto);
                }
            } catch (CanalMensajeria.EnvioRechazado ex) {
                error = CredencialesCanal.limpiar(ex.getMessage(), cred);
            } catch (RuntimeException ex) {
                error = CredencialesCanal.limpiar("No se pudo enviar: " + ex.getMessage(), cred);
            }
            String id = idExterno;
            String err = error;
            tx.executeWithoutResult(s -> mensajes.findById(mensajeId).ifPresent(m -> {
                // El mensaje ya salió: su resultado se guarda aunque haya que esperar, para no enviarlo dos veces.
                EsperaBloqueos.sinLimite(em);
                m.intentos++;
                m.actualizadoEn = OffsetDateTime.now();
                if (id != null) {
                    m.idExterno = id;
                    if (MesaAyuda.orden(m.estado) < MesaAyuda.orden(MesaAyuda.M_ENVIADO)) {
                        m.estado = MesaAyuda.M_ENVIADO;
                    }
                    m.error = null;
                } else {
                    m.estado = MesaAyuda.M_FALLIDO;
                    m.error = err == null ? "No se pudo enviar" : err;
                }
                mensajes.save(m);
                conversaciones.findById(m.conversacionId).ifPresent(c -> {
                    c.actualizadoEn = OffsetDateTime.now();
                    conversaciones.save(c);
                });
            }));
        } finally {
            candado.unlock();
        }
    }

    /** Descarga un adjunto entrante y lo guarda; si falla queda FALLIDO para reintentarlo (hasta 3 intentos). */
    public void descargar(UUID adjuntoId) {
        record Datos(Adjunto adjunto, Canal canal) {}
        Datos d = tx.execute(s -> adjuntos.findById(adjuntoId)
                .filter(a -> !MesaAyuda.A_DESCARGADO.equals(a.estado) && !MesaAyuda.A_BORRADO.equals(a.estado))
                .map(a -> new Datos(a, canales.findById(mensajes.findById(a.mensajeId).orElseThrow().canalId)
                        .orElseThrow())).orElse(null));
        if (d == null) return;
        String ruta = null;
        String tipo = null;
        long tamano = 0;
        String sha = null;
        String error = null;
        Map<String, String> cred = null;
        try {
            cred = canalesServicio.credencialesDe(d.canal());
            CanalMensajeria.Descarga descarga = canalesServicio.implementacion(d.canal())
                    .descargarAdjunto(cred, d.adjunto().mediaId);
            Adjuntos.Archivo archivo = archivos.entrante(descarga.contenido(), descarga.mime());
            ruta = archivo.ruta();
            tipo = archivo.tipo();
            tamano = archivo.tamano();
            sha = archivo.sha256();
        } catch (CanalMensajeria.EnvioRechazado | pe.gestion.compartido.error.ErrorNegocio ex) {
            error = CredencialesCanal.limpiar(ex.getMessage(), cred);
        } catch (RuntimeException ex) {
            error = CredencialesCanal.limpiar("No se pudo descargar: " + ex.getMessage(), cred);
        }
        String r = ruta;
        String t = tipo;
        long tam = tamano;
        String h = sha;
        String err = error;
        tx.executeWithoutResult(s -> adjuntos.findById(adjuntoId).ifPresent(a -> {
            a.intentos++;
            if (r != null) {
                a.ruta = r;
                a.tipo = t;
                a.tamano = tam;
                a.sha256 = h;
                a.estado = MesaAyuda.A_DESCARGADO;
                a.error = null;
            } else {
                a.estado = MesaAyuda.A_FALLIDO;
                a.error = err;
            }
            adjuntos.save(a);
        }));
    }
}
