package pe.gestion.plataforma.inicio;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import pe.gestion.compartido.api.AccesoModulo;
import pe.gestion.compartido.api.FuenteAgenda;
import pe.gestion.compartido.api.FuenteTareas;
import pe.gestion.compartido.api.FuenteVencimientos;
import pe.gestion.compartido.api.SedeConsulta;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.seguridad.UsuarioActual;
import pe.gestion.compartido.tiempo.Fechas;

/**
 * Tareas de hoy y agenda de la semana del inicio, calculadas al consultar de los módulos activos. Basta una sesión
 * con empresa: no depende del módulo de notificaciones. Filtra por módulo, permiso y sede antes de consultar cada
 * fuente, y vuelve a filtrar lo que devuelve. Una fuente que falla no tumba la respuesta: su módulo va en
 * {@code incompletas}.
 *
 * <p>Sin transacción propia: cada fuente usa la suya, para que la falla de una no deje las demás sin poder leer.
 */
@Service
public class TareasAgendaServicio {

    private static final Logger log = LoggerFactory.getLogger(TareasAgendaServicio.class);

    public static final String PENDIENTE = "PENDIENTE";
    public static final String HECHA = "HECHA";
    /** Eventos que se entregan por día; el total del día va aparte. */
    public static final int MAX_EVENTOS_DIA = 50;
    /** Años antes o después de hoy que acepta la agenda: más allá no hay nada que planear. */
    static final int ANIOS_AGENDA = 5;

    /** Fuentes de vencimientos que entran en la agenda. Una fuente nueva no entra sola (D7). */
    static final List<String> VENCIMIENTOS_AGENDA = List.of(FuenteVencimientos.GASTO_FIJO,
            FuenteVencimientos.ALQUILER, FuenteVencimientos.PRESTAMO, FuenteVencimientos.CUENTA_POR_PAGAR,
            FuenteVencimientos.CUENTA_POR_COBRAR, FuenteVencimientos.TRIBUTO, FuenteVencimientos.SUSCRIPCION,
            FuenteVencimientos.BAJA_EMPRESA, FuenteVencimientos.FECHA_ESPECIAL);

    public record TareaVista(String codigo, UUID sedeId, String sede, long pendientes, long hechas, String estado) {}

    public record TareasVista(LocalDate fecha, int total, int hechas, List<TareaVista> tareas, TareaVista siguiente,
                              List<String> incompletas) {}

    public record EventoVista(String tipo, UUID sedeId, String sede, UUID referenciaId, String titulo,
                              String detalle, BigDecimal monto, boolean vencido) {}

    public record DiaVista(LocalDate fecha, int total, List<EventoVista> eventos) {}

    public record AgendaVista(LocalDate desde, LocalDate hasta, List<DiaVista> dias, List<String> incompletas) {}

    private final ObjectProvider<FuenteTareas> fuentesTareas;
    private final ObjectProvider<FuenteAgenda> fuentesAgenda;
    private final ObjectProvider<FuenteVencimientos> fuentesVencimientos;
    private final AccesoModulo modulos;
    private final SedeConsulta sedes;

    TareasAgendaServicio(ObjectProvider<FuenteTareas> fuentesTareas, ObjectProvider<FuenteAgenda> fuentesAgenda,
                         ObjectProvider<FuenteVencimientos> fuentesVencimientos, AccesoModulo modulos,
                         SedeConsulta sedes) {
        this.fuentesTareas = fuentesTareas;
        this.fuentesAgenda = fuentesAgenda;
        this.fuentesVencimientos = fuentesVencimientos;
        this.modulos = modulos;
        this.sedes = sedes;
    }

    // ---- Tareas ----

    public TareasVista tareas(UUID sedeId) {
        Optional<Set<UUID>> suyas = sedes.paraConsulta(sedeId);
        Set<String> permisos = UsuarioActual.permisos();
        LocalDate hoy = Fechas.hoy();
        LocalDateTime ahora = LocalDateTime.now(Fechas.ZONA);
        UUID yo = UsuarioActual.id().orElse(null);
        Map<String, FuenteTareas.Tarea> juntas = new LinkedHashMap<>();
        Set<String> incompletas = new LinkedHashSet<>();
        for (FuenteTareas f : fuentesTareas.orderedStream().toList()) {
            if (!modulos.activo(f.modulo())) continue;
            Set<String> codigos = new LinkedHashSet<>();
            f.codigos().forEach((codigo, quienes) -> {
                if (quienes.stream().anyMatch(permisos::contains)) codigos.add(codigo);
            });
            if (codigos.isEmpty()) continue;
            FuenteTareas.Consulta c = new FuenteTareas.Consulta(yo, permisos, suyas, hoy, ahora, Set.copyOf(codigos));
            List<FuenteTareas.Tarea> lista;
            try {
                lista = f.tareas(c);
            } catch (RuntimeException ex) {
                // Sin datos de clientes: solo el módulo y el tipo de error.
                log.warn("La fuente de tareas de {} falló: {}", f.modulo(), ex.getClass().getSimpleName());
                incompletas.add(f.modulo());
                continue;
            }
            for (FuenteTareas.Tarea t : lista) {
                if (!codigos.contains(t.codigo())) continue;
                boolean sinSede = t.sedeId() == null;
                // Los mensajes son de toda la empresa y siguen solo su permiso (D3).
                if (!(sinSede && FuenteTareas.RESPONDER_MENSAJES.equals(t.codigo())) && !c.incluye(t.sedeId())) continue;
                if (t.pendientes() <= 0 && t.hechas() <= 0) continue;
                juntas.merge(t.codigo() + "|" + t.sedeId(), t, (a, b) -> new FuenteTareas.Tarea(a.codigo(),
                        a.sedeId(), Math.max(a.pendientes(), b.pendientes()), Math.max(a.hechas(), b.hechas())));
            }
        }
        List<TareaVista> tareas = juntas.values().stream()
                .map(t -> new TareaVista(t.codigo(), t.sedeId(), t.sedeId() == null ? null : sedes.codigo(t.sedeId()),
                        Math.max(0, t.pendientes()), Math.max(0, t.hechas()), t.pendientes() > 0 ? PENDIENTE : HECHA))
                .sorted(Comparator.comparingInt((TareaVista t) -> orden(t.codigo()))
                        .thenComparing(t -> t.sede() == null ? "" : t.sede()))
                .toList();
        TareaVista siguiente = tareas.stream()
                .filter(t -> PENDIENTE.equals(t.estado()) && !FuenteTareas.CERRAR_CAJA.equals(t.codigo())).findFirst()
                .orElseGet(() -> tareas.stream().filter(t -> PENDIENTE.equals(t.estado())).findFirst().orElse(null));
        int hechas = (int) tareas.stream().filter(t -> HECHA.equals(t.estado())).count();
        return new TareasVista(hoy, tareas.size(), hechas, tareas, siguiente, List.copyOf(incompletas));
    }

    private static int orden(String codigo) {
        int i = FuenteTareas.ORDEN.indexOf(codigo);
        return i < 0 ? FuenteTareas.ORDEN.size() : i;
    }

    // ---- Agenda ----

    /** La semana, de lunes a domingo, que contiene la fecha indicada o, sin ella, hoy en Lima. */
    public AgendaVista agenda(LocalDate fecha, UUID sedeId) {
        Optional<Set<UUID>> suyas = sedes.paraConsulta(sedeId);
        Set<String> permisos = UsuarioActual.permisos();
        LocalDate hoy = Fechas.hoy();
        if (fecha != null && (fecha.isBefore(hoy.minusYears(ANIOS_AGENDA)) || fecha.isAfter(hoy.plusYears(ANIOS_AGENDA)))) {
            throw ErrorNegocio.validacion("fecha", "La agenda se consulta hasta " + ANIOS_AGENDA
                    + " años antes o después de hoy");
        }
        LocalDate desde = (fecha == null ? hoy : fecha).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate hasta = desde.plusDays(6);
        boolean conHoy = !hoy.isBefore(desde) && !hoy.isAfter(hasta);
        UUID yo = UsuarioActual.id().orElse(null);
        FuenteTareas.Consulta c = new FuenteTareas.Consulta(yo, permisos, suyas, hoy, LocalDateTime.now(Fechas.ZONA),
                Set.of());
        Map<LocalDate, List<EventoVista>> porDia = new TreeMap<>();
        for (LocalDate d = desde; !d.isAfter(hasta); d = d.plusDays(1)) porDia.put(d, new ArrayList<>());
        Set<String> incompletas = new LinkedHashSet<>();

        for (FuenteVencimientos f : fuentesVencimientos.orderedStream().toList()) {
            if (!VENCIMIENTOS_AGENDA.contains(f.fuente()) || !modulos.activo(f.modulo())
                    || f.permisos().stream().noneMatch(permisos::contains)) continue;
            List<FuenteVencimientos.Vencimiento> lista;
            try {
                lista = f.pendientes(hasta);
            } catch (RuntimeException ex) {
                log.warn("La fuente de vencimientos {} falló en la agenda: {}", f.fuente(),
                        ex.getClass().getSimpleName());
                incompletas.add(f.modulo());
                continue;
            }
            boolean todos = f.permisoTodos() != null && permisos.contains(f.permisoTodos());
            for (FuenteVencimientos.Vencimiento v : lista) {
                if (v.vencimiento() == null || !c.incluye(v.sedeId())) continue;
                if (v.responsableId() != null && !v.responsableId().equals(yo) && !todos) continue;
                boolean vencido = v.vencimiento().isBefore(hoy);
                LocalDate dia = vencido ? (conHoy ? hoy : null) : v.vencimiento();
                if (dia == null || dia.isBefore(desde) || dia.isAfter(hasta)) continue;
                porDia.get(dia).add(new EventoVista(f.fuente(), v.sedeId(), codigo(v.sedeId()), v.referenciaId(),
                        v.titulo(), v.contraparte(), v.monto(), vencido));
            }
        }
        for (FuenteAgenda f : fuentesAgenda.orderedStream().toList()) {
            if (!modulos.activo(f.modulo())
                    || (!f.permisos().isEmpty() && f.permisos().stream().noneMatch(permisos::contains))) continue;
            List<FuenteAgenda.Evento> lista;
            try {
                lista = f.eventos(c, desde, hasta);
            } catch (RuntimeException ex) {
                log.warn("La fuente de agenda {} falló: {}", f.fuente(), ex.getClass().getSimpleName());
                incompletas.add(f.modulo());
                continue;
            }
            for (FuenteAgenda.Evento e : lista) {
                if (e.fecha() == null || e.fecha().isBefore(desde) || e.fecha().isAfter(hasta)
                        || !c.incluye(e.sedeId())) continue;
                porDia.get(e.fecha()).add(new EventoVista(e.tipo(), e.sedeId(), codigo(e.sedeId()), e.referenciaId(),
                        e.titulo(), e.detalle(), e.monto(), false));
            }
        }
        Comparator<EventoVista> orden = Comparator.comparing((EventoVista e) -> !e.vencido())
                .thenComparing(EventoVista::tipo).thenComparing(e -> e.titulo() == null ? "" : e.titulo());
        List<DiaVista> dias = porDia.entrySet().stream()
                .map(en -> new DiaVista(en.getKey(), en.getValue().size(),
                        en.getValue().stream().sorted(orden).limit(MAX_EVENTOS_DIA).toList()))
                .toList();
        return new AgendaVista(desde, hasta, dias, List.copyOf(incompletas));
    }

    private String codigo(UUID sedeId) {
        return sedeId == null ? null : sedes.codigo(sedeId);
    }
}
