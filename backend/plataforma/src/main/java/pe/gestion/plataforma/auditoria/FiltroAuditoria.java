package pe.gestion.plataforma.auditoria;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerMapping;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import pe.gestion.compartido.auditoria.Accion;
import pe.gestion.compartido.contexto.ContextoEmpresa;
import pe.gestion.compartido.error.ManejadorErroresGenerales;
import pe.gestion.compartido.red.FiltroIdSolicitud;
import pe.gestion.plataforma.datos.RegistroAuditoriaFila;
import pe.gestion.plataforma.datos.RegistroAuditoriaFila.Actor;
import pe.gestion.plataforma.datos.RegistroAuditoriaFila.Solicitud;
import pe.gestion.plataforma.observabilidad.MetricasEmpresa;

/**
 * Registro automático de auditoría. Corre dentro de {@code FiltroContextoEmpresa}, con la empresa ya fijada. Al
 * terminar una solicitud de un usuario o de soporte sobre la API de la empresa:
 * <ul>
 *   <li>si respondió 2xx, guarda las acciones sensibles que registraron los servicios o, si no hubo ninguna y fue una
 *   escritura, un registro {@code SOLICITUD};</li>
 *   <li>si fue una escritura rechazada con 403, guarda un registro {@code SOLICITUD}.</li>
 * </ul>
 * Las rutas públicas (tienda web, notificaciones de pasarelas y webhooks) no se registran.
 * <p>Alimenta también {@link MetricasEmpresa} con toda solicitud que tenga empresa, incluidas lecturas y rutas públicas.
 */
@Component
@Order(Ordered.LOWEST_PRECEDENCE - 50)
class FiltroAuditoria extends OncePerRequestFilter {

    private static final Set<String> ESCRITURAS = Set.of("POST", "PUT", "PATCH", "DELETE");
    private static final String PREFIJO_API = "/api/v1/";

    private final ServicioAuditoria servicio;
    private final MetricasEmpresa metricas;

    FiltroAuditoria(ServicioAuditoria servicio, MetricasEmpresa metricas) {
        this.servicio = servicio;
        this.metricas = metricas;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        Optional<UUID> empresa = ContextoEmpresa.actual();
        if (empresa.isEmpty()) {
            chain.doFilter(req, res);
            return;
        }
        // Métricas de toda solicitud con empresa (lecturas y rutas públicas incluidas); una excepción que escapa
        // cuenta como error del servidor.
        long inicio = System.nanoTime();
        boolean termino = false;
        try {
            auditar(req, res, chain, empresa.get());
            termino = true;
        } finally {
            int estado = termino ? res.getStatus() : HttpServletResponse.SC_INTERNAL_SERVER_ERROR;
            metricas.registrar(empresa.get(), estado, Duration.ofNanos(System.nanoTime() - inicio),
                    ServicioAuditoria.recortar(req.getMethod() + " " + ManejadorErroresGenerales.ruta(req), 300),
                    FiltroIdSolicitud.actual().orElse(null));
        }
    }

    private void auditar(HttpServletRequest req, HttpServletResponse res, FilterChain chain, UUID empresa)
            throws ServletException, IOException {
        Optional<Actor> actor = ServicioAuditoria.actorActual();
        String uri = req.getRequestURI();
        if (actor.isEmpty() || !uri.startsWith(PREFIJO_API) || uri.startsWith("/api/v1/publico/")) {
            chain.doFilter(req, res);
            return;
        }
        SolicitudAuditada.abrir();
        boolean termino = false;
        try {
            chain.doFilter(req, res);
            termino = true;
        } finally {
            List<Accion> acciones = SolicitudAuditada.cerrar();
            if (termino) {
                registrar(req, res.getStatus(), empresa, actor.get(), acciones);
            }
        }
    }

    private void registrar(HttpServletRequest req, int estado, UUID empresa, Actor actor, List<Accion> acciones) {
        boolean escritura = ESCRITURAS.contains(req.getMethod());
        boolean exito = estado >= 200 && estado < 300;
        Solicitud solicitud = ServicioAuditoria.solicitudActual(estado);
        if (exito && !acciones.isEmpty()) {
            servicio.guardar(empresa, acciones.stream().map(a -> servicio.fila(actor, a, solicitud)).toList());
        } else if (escritura && (exito || estado == HttpServletResponse.SC_FORBIDDEN)) {
            servicio.guardar(empresa, List.of(solicitud(req, actor, solicitud)));
        }
    }

    /** Registro automático: módulo del controlador, recurso según la ruta y el último identificador de la ruta. */
    private static RegistroAuditoriaFila solicitud(HttpServletRequest req, Actor actor, Solicitud solicitud) {
        String modulo = (String) req.getAttribute(InterceptorAuditoria.ATRIBUTO_MODULO);
        String resto = req.getRequestURI().substring(PREFIJO_API.length());
        String recursoTipo = ServicioAuditoria.recortar(resto.split("/", 2)[0], 60);
        String recursoId = null;
        if (req.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE) instanceof Map<?, ?> variables
                && !variables.isEmpty()) {
            Object ultimo = null;
            for (Object v : variables.values()) ultimo = v;
            recursoId = ServicioAuditoria.recortar(String.valueOf(ultimo), 80);
        }
        return new RegistroAuditoriaFila(actor, RegistroAuditoriaFila.SOLICITUD, modulo, null, recursoTipo, recursoId,
                null, solicitud, null, null);
    }
}
