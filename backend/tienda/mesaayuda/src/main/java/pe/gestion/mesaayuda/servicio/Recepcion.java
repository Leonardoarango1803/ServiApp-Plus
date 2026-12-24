package pe.gestion.mesaayuda.servicio;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import pe.gestion.compartido.api.DirectorioCanales;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.mesaayuda.canales.CanalMensajeria;
import pe.gestion.mesaayuda.datos.MesaAyuda.Canal;
import pe.gestion.mesaayuda.datos.RepositoriosMesaAyuda.CanalRepositorio;

/**
 * Webhook de WhatsApp de cada canal. El filtro de contexto ya resolvió la empresa del token y exigió el módulo.
 * <ul>
 *   <li>Desafío de suscripción: devuelve el {@code hub.challenge} solo con el token de verificación correcto; si no,
 *   403.</li>
 *   <li>Notificación: verifica la firma con el secreto de la aplicación (401 sin registrar nada si no coincide) y
 *   registra cada mensaje y cada estado en su propia transacción; los repetidos se ignoran. Con el canal desactivado
 *   no registra nada.</li>
 * </ul>
 */
@Service
public class Recepcion {

    private static final Logger LOG = LoggerFactory.getLogger(Recepcion.class);

    private final DirectorioCanales directorio;
    private final CanalRepositorio canales;
    private final CanalesServicio canalesServicio;
    private final CredencialesCanal credenciales;
    private final Atencion atencion;

    Recepcion(DirectorioCanales directorio, CanalRepositorio canales, CanalesServicio canalesServicio,
              CredencialesCanal credenciales, Atencion atencion) {
        this.directorio = directorio;
        this.canales = canales;
        this.canalesServicio = canalesServicio;
        this.credenciales = credenciales;
        this.atencion = atencion;
    }

    public String desafio(String token, String modo, String tokenVerificacion, String reto) {
        Canal canal = canal(token);
        String esperado = canal == null || canal.tokenVerificacion == null || !credenciales.configurado() ? null
                : canalesServicio.tokenVerificacion(canal);
        if (!"subscribe".equals(modo) || esperado == null || tokenVerificacion == null
                || !MessageDigest.isEqual(esperado.getBytes(StandardCharsets.UTF_8),
                tokenVerificacion.getBytes(StandardCharsets.UTF_8))) {
            throw ErrorNegocio.accesoDenegado("VERIFICACION_INVALIDA", "El token de verificación no corresponde");
        }
        return reto == null ? "" : reto;
    }

    public void recibir(String token, Map<String, String> cabeceras, String cuerpo) {
        Canal canal = canal(token);
        if (canal == null || canal.credenciales == null || !credenciales.configurado()) {
            throw firmaInvalida();
        }
        Map<String, String> cred = canalesServicio.credencialesDe(canal);
        CanalMensajeria impl = canalesServicio.implementacion(canal);
        if (!impl.verificarFirma(cred, cabeceras, cuerpo)) {
            LOG.warn("Notificación de WhatsApp con firma inválida para el canal {}", canal.id);
            throw firmaInvalida();
        }
        if (!canal.activo) {
            LOG.info("Notificación para el canal desactivado {}: no se registra", canal.id);
            return;
        }
        CanalMensajeria.Notificacion n = impl.interpretar(cuerpo);
        for (CanalMensajeria.Entrante e : n.mensajes()) {
            try {
                atencion.registrarWhatsApp(canal, e);
            } catch (org.springframework.dao.DataIntegrityViolationException ex) {
                LOG.info("Mensaje {} ya registrado por otra notificación", e.idExterno());
            }
        }
        for (CanalMensajeria.EstadoEntrega e : n.estados()) {
            atencion.aplicarEstado(canal, e);
        }
    }

    private Canal canal(String token) {
        UUID id = directorio.resolver(token).map(DirectorioCanales.Destino::canalId).orElse(null);
        return id == null ? null : canales.findById(id).filter(c -> !c.eliminado).orElse(null);
    }

    private static ErrorNegocio firmaInvalida() {
        return new ErrorNegocio(HttpStatus.UNAUTHORIZED, "FIRMA_INVALIDA", "La firma de la notificación no es válida");
    }
}
