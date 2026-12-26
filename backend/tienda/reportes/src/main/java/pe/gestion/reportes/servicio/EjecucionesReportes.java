package pe.gestion.reportes.servicio;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import pe.gestion.compartido.error.ErrorNegocio;

/**
 * Cuántos reportes corren a la vez por usuario y por empresa (cambio limitar-rangos-y-ejecuciones). Cada ejecución ocupa
 * una conexión hasta 30 segundos: pasado el tope se responde 429 {@code DEMASIADAS_SOLICITUDES} sin consultar la base.
 * Es por instancia de la aplicación; los contadores en cero se borran, así que los mapas no crecen.
 */
@Component
public class EjecucionesReportes {

    /** Segundos sugeridos para reintentar. */
    static final int REINTENTAR_EN = 5;

    private final LimitesReportes limites;
    private final Map<UUID, Integer> porUsuario = new HashMap<>();
    private final Map<UUID, Integer> porEmpresa = new HashMap<>();

    EjecucionesReportes(LimitesReportes limites) {
        this.limites = limites;
    }

    /** Toma un lugar para la empresa y el usuario de la solicitud en curso. */
    public Permiso tomarActual() {
        return tomar(pe.gestion.compartido.contexto.ContextoEmpresa.actual().orElse(null),
                pe.gestion.compartido.seguridad.UsuarioActual.id().orElse(null));
    }

    /** Toma un lugar para una ejecución, sin esperar; se suelta al cerrar el permiso. Un id nulo no cuenta. */
    public synchronized Permiso tomar(UUID empresa, UUID usuario) {
        if (usuario != null && porUsuario.getOrDefault(usuario, 0) >= limites.maxEjecucionesUsuario()) {
            throw demasiadas("Ya tiene " + limites.maxEjecucionesUsuario()
                    + " reportes corriendo; espere a que termine uno");
        }
        if (empresa != null && porEmpresa.getOrDefault(empresa, 0) >= limites.maxEjecucionesEmpresa()) {
            throw demasiadas("La empresa ya tiene " + limites.maxEjecucionesEmpresa()
                    + " reportes corriendo; intente en unos segundos");
        }
        if (usuario != null) porUsuario.merge(usuario, 1, Integer::sum);
        if (empresa != null) porEmpresa.merge(empresa, 1, Integer::sum);
        return new Permiso(empresa, usuario);
    }

    private synchronized void soltar(UUID empresa, UUID usuario) {
        if (usuario != null) porUsuario.computeIfPresent(usuario, (k, v) -> v > 1 ? v - 1 : null);
        if (empresa != null) porEmpresa.computeIfPresent(empresa, (k, v) -> v > 1 ? v - 1 : null);
    }

    private static ErrorNegocio demasiadas(String mensaje) {
        return new ErrorNegocio(HttpStatus.TOO_MANY_REQUESTS, "DEMASIADAS_SOLICITUDES", mensaje)
                .con(ErrorNegocio.REINTENTAR_EN, REINTENTAR_EN);
    }

    /** Lugar tomado; cerrarlo más de una vez no suelta otro. */
    public final class Permiso implements AutoCloseable {

        private final UUID empresa;
        private final UUID usuario;
        private final AtomicBoolean cerrado = new AtomicBoolean();

        private Permiso(UUID empresa, UUID usuario) {
            this.empresa = empresa;
            this.usuario = usuario;
        }

        @Override
        public void close() {
            if (cerrado.compareAndSet(false, true)) {
                soltar(empresa, usuario);
            }
        }
    }
}
