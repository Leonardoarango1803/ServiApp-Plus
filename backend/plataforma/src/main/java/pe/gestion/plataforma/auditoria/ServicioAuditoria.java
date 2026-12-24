package pe.gestion.plataforma.auditoria;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.servlet.http.HttpServletRequest;
import pe.gestion.compartido.auditoria.Accion;
import pe.gestion.compartido.auditoria.Cambio;
import pe.gestion.compartido.auditoria.RegistroAuditoria;
import pe.gestion.compartido.contexto.ContextoEmpresa;
import pe.gestion.compartido.persistencia.TrasCommit;
import pe.gestion.compartido.seguridad.UsuarioActual;
import pe.gestion.plataforma.datos.RegistroAuditoriaFila;
import pe.gestion.plataforma.datos.RegistroAuditoriaFila.Actor;
import pe.gestion.plataforma.datos.RegistroAuditoriaFila.Solicitud;
import pe.gestion.plataforma.datos.RegistroAuditoriaRepositorio;

/**
 * Guarda el registro de auditoría en la base de la empresa. La escritura va en una transacción propia y nunca hace
 * fallar la operación del usuario: si falla, queda en el log y en la métrica {@code gestion.auditoria.fallos}.
 */
@Service
class ServicioAuditoria implements RegistroAuditoria {

    private static final Logger log = LoggerFactory.getLogger(ServicioAuditoria.class);
    /** Clave del MDC con el identificador de la solicitud. */
    static final String MDC_SOLICITUD = "solicitud";
    private static final TypeReference<Map<String, Object>> MAPA = new TypeReference<>() {};

    private final RegistroAuditoriaRepositorio registros;
    private final TransactionTemplate txNueva;
    private final ObjectMapper mapper;
    private final Counter fallos;

    ServicioAuditoria(RegistroAuditoriaRepositorio registros, PlatformTransactionManager transactionManager,
                      ObjectMapper mapper, MeterRegistry metricas) {
        this.registros = registros;
        this.txNueva = new TransactionTemplate(transactionManager);
        this.txNueva.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.mapper = mapper;
        this.fallos = Counter.builder("gestion.auditoria.fallos")
                .description("Registros de auditoría que no se pudieron guardar").register(metricas);
    }

    @Override
    public void accion(Accion accion) {
        Optional<List<Accion>> solicitud = SolicitudAuditada.actual();
        if (solicitud.isPresent()) {
            solicitud.get().add(accion);
        } else {
            fueraDeSolicitud(accion, actorActual().orElse(new Actor(RegistroAuditoriaFila.SISTEMA, null, null, null)));
        }
    }

    @Override
    public void sistema(Accion accion) {
        fueraDeSolicitud(accion, new Actor(RegistroAuditoriaFila.SISTEMA, null, null, null));
    }

    @Override
    public void sesionIniciada(UUID empresaId, UUID usuarioId) {
        Accion a = Accion.de("SESION", "SESION.INICIADA", "USUARIO", usuarioId);
        guardar(empresaId, List.of(fila(new Actor(RegistroAuditoriaFila.USUARIO, usuarioId, null, null), a,
                solicitudActual(null))));
    }

    /** Sin solicitud auditada (tarea programada o ruta de plataforma): se guarda tras el commit. */
    private void fueraDeSolicitud(Accion accion, Actor actor) {
        Optional<UUID> empresa = ContextoEmpresa.actual();
        if (empresa.isEmpty()) {
            log.warn("Acción de auditoría {} sin empresa en contexto: no se registra", accion.codigo());
            return;
        }
        RegistroAuditoriaFila f = fila(actor, accion, solicitudActual(null));
        TrasCommit.ejecutar(() -> guardar(empresa.get(), List.of(f)));
    }

    /** Actor del token actual: soporte, usuario de la empresa u operador de la plataforma. */
    static Optional<Actor> actorActual() {
        Optional<UUID> id = UsuarioActual.id();
        if (id.isEmpty()) return Optional.empty();
        Optional<UUID> acceso = UsuarioActual.accesoSoporte();
        if (acceso.isPresent()) {
            return Optional.of(new Actor(RegistroAuditoriaFila.SOPORTE, null, id.get(), acceso.get()));
        }
        if (UsuarioActual.empresaId().isEmpty()) {
            // Token de plataforma: un operador que actúa desde el backoffice.
            return Optional.of(new Actor(RegistroAuditoriaFila.SOPORTE, null, id.get(), null));
        }
        return Optional.of(new Actor(RegistroAuditoriaFila.USUARIO, id.get(), null, null));
    }

    /** Datos de la solicitud HTTP en curso, si la hay. */
    static Solicitud solicitudActual(Integer estado) {
        if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs)) {
            return new Solicitud(null, null, estado, null, MDC.get(MDC_SOLICITUD));
        }
        HttpServletRequest req = attrs.getRequest();
        return new Solicitud(req.getMethod(), recortar(req.getRequestURI(), 300), estado, req.getRemoteAddr(),
                MDC.get(MDC_SOLICITUD));
    }

    RegistroAuditoriaFila fila(Actor actor, Accion a, Solicitud solicitud) {
        return new RegistroAuditoriaFila(actor, RegistroAuditoriaFila.ACCION, a.modulo(), a.codigo(), a.recursoTipo(),
                recortar(a.recursoId(), 80), a.sedeId(), solicitud, cambios(a.cambios()), detalle(a.detalle()));
    }

    private List<Map<String, Object>> cambios(List<Cambio> cambios) {
        List<Map<String, Object>> r = new ArrayList<>();
        for (Cambio c : cambios) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("campo", c.campo());
            if (c.secreto()) {
                m.put("secreto", true);
            } else {
                m.put("antes", plano(c.antes()));
                m.put("despues", plano(c.despues()));
            }
            r.add(m);
        }
        return r;
    }

    private Map<String, Object> detalle(Map<String, Object> detalle) {
        if (detalle.isEmpty()) return Map.of();
        return mapper.convertValue(detalle, MAPA);
    }

    /** Valor como tipo JSON simple (texto, número, booleano, lista o mapa). */
    private Object plano(Object valor) {
        if (valor == null || valor instanceof String || valor instanceof Number || valor instanceof Boolean) {
            return valor;
        }
        return mapper.convertValue(valor, Object.class);
    }

    /** Guarda las filas en la base de la empresa. Nunca lanza. */
    void guardar(UUID empresaId, List<RegistroAuditoriaFila> filas) {
        if (filas.isEmpty()) return;
        try {
            ContextoEmpresa.ejecutarComo(empresaId, () -> txNueva.executeWithoutResult(tx -> registros.saveAll(filas)));
        } catch (RuntimeException e) {
            fallos.increment();
            log.warn("No se pudo guardar la auditoría de la empresa {} (solicitud {}): {}", empresaId,
                    MDC.get(MDC_SOLICITUD), e.getMessage());
        }
    }

    static String recortar(String texto, int max) {
        return texto == null || texto.length() <= max ? texto : texto.substring(0, max);
    }
}
