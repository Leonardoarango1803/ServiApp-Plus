package pe.gestion.personal.servicio;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.compartido.api.SedeConsulta;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.personal.datos.Empleado;
import pe.gestion.personal.datos.Horario;
import pe.gestion.personal.datos.RepositoriosPersonal.EmpleadoRepositorio;
import pe.gestion.personal.datos.RepositoriosPersonal.HorarioRepositorio;
import pe.gestion.personal.datos.RepositoriosPersonal.TurnoRepositorio;
import pe.gestion.personal.datos.Turno;

/** Turnos y programación de horarios del personal. */
@Service
public class HorariosServicio {

    private static final int MAX_DIAS = 366;

    public record TurnoVista(UUID id, String nombre, LocalTime horaInicio, LocalTime horaFin, int descansoMinutos,
                             BigDecimal duracionHoras, boolean cruzaMedianoche, boolean activo, String jornada) {
        static TurnoVista de(Turno t) {
            return new TurnoVista(t.getId(), t.getNombre(), t.getHoraInicio(), t.getHoraFin(), t.getDescansoMinutos(),
                    horas(t.duracion()), !t.getHoraFin().isAfter(t.getHoraInicio()), t.isActivo(), t.getJornada());
        }
    }

    /** Asignación por fechas sueltas o por patrón semanal (desde, hasta y días de la semana). */
    public record Asignacion(UUID empleadoId, UUID turnoId, List<LocalDate> fechas, LocalDate desde, LocalDate hasta,
                             Set<DayOfWeek> diasSemana) {}

    public record Programado(UUID horarioId, UUID empleadoId, String empleado, UUID turnoId, String turno,
                             LocalDateTime inicio, LocalDateTime fin, BigDecimal horas) {}

    public record Dia(LocalDate fecha, List<Programado> asignaciones) {}

    public record TotalEmpleado(UUID empleadoId, String empleado, BigDecimal horas) {}

    public record Programacion(LocalDate desde, LocalDate hasta, List<Dia> dias, List<TotalEmpleado> totales) {}

    private final TurnoRepositorio turnos;
    private final HorarioRepositorio horarios;
    private final EmpleadoRepositorio empleados;
    private final SedeConsulta sedes;
    private final AccesoPersonal acceso;

    HorariosServicio(TurnoRepositorio turnos, HorarioRepositorio horarios, EmpleadoRepositorio empleados,
                     SedeConsulta sedes, AccesoPersonal acceso) {
        this.acceso = acceso;
        this.turnos = turnos;
        this.horarios = horarios;
        this.empleados = empleados;
        this.sedes = sedes;
    }

    static BigDecimal horas(Duration d) {
        return BigDecimal.valueOf(d.toMinutes()).divide(BigDecimal.valueOf(60), 2, RoundingMode.HALF_UP);
    }

    // ---------- Turnos ----------

    @Transactional(readOnly = true)
    public List<TurnoVista> turnos() {
        return turnos.findAll().stream().sorted(Comparator.comparing(Turno::getHoraInicio)).map(TurnoVista::de).toList();
    }

    @Transactional
    public TurnoVista crearTurno(String nombre, LocalTime inicio, LocalTime fin, Integer descanso, String jornada) {
        acceso.escribirEnTodas();
        if (jornada != null && !Turno.COMPLETA.equals(jornada) && !Turno.MEDIA.equals(jornada)) {
            throw ErrorNegocio.validacion("jornada", "Jornada no válida; use COMPLETA o MEDIA");
        }
        if (inicio == null || fin == null) {
            throw ErrorNegocio.validacion("horaInicio", "Las horas de inicio y fin son obligatorias");
        }
        if (inicio.equals(fin)) {
            throw ErrorNegocio.validacion("horaFin", "La hora de fin debe ser distinta de la de inicio");
        }
        if (turnos.existsByNombreIgnoreCase(nombre)) {
            throw ErrorNegocio.conflicto("Ya existe el turno " + nombre);
        }
        int d = descanso == null ? 0 : descanso;
        Turno t = new Turno(nombre, inicio, fin, d);
        if (jornada != null) t.setJornada(jornada);
        if (d < 0 || t.duracion().isNegative() || t.duracion().isZero()) {
            throw ErrorNegocio.validacion("descansoMinutos", "El descanso no puede igualar o superar la duración del turno");
        }
        return TurnoVista.de(turnos.saveAndFlush(t));
    }

    // ---------- Horarios ----------

    @Transactional
    public List<Programado> asignar(Asignacion a) {
        Empleado e = acceso.escribir(empleados.findById(a.empleadoId())
                .orElseThrow(() -> ErrorNegocio.validacion("empleadoId", "Empleado no encontrado")));
        if (!e.activo()) {
            throw ErrorNegocio.regla("EMPLEADO_CESADO", "No se programan horarios a un empleado cesado");
        }
        Turno t = turnos.findById(a.turnoId()).filter(Turno::isActivo)
                .orElseThrow(() -> ErrorNegocio.validacion("turnoId", "Turno no válido"));
        List<LocalDate> fechas = fechas(a);
        List<Horario> nuevos = new ArrayList<>();
        for (LocalDate f : fechas) {
            if (f.isBefore(e.getFechaIngreso())) {
                throw ErrorNegocio.validacion("fechas", "La fecha " + f + " es anterior al ingreso del empleado");
            }
            LocalDateTime inicio = t.inicioEn(f);
            LocalDateTime fin = t.finEn(f);
            for (Horario n : nuevos) {
                if (n.getInicio().isBefore(fin) && n.getFin().isAfter(inicio)) {
                    throw superposicion(f, t, n.getFecha(), t);
                }
            }
            List<Horario> choques = horarios.superpuestos(e.getId(), inicio, fin);
            if (!choques.isEmpty()) {
                Horario c = choques.getFirst();
                throw superposicion(f, t, c.getFecha(), turnos.findById(c.getTurnoId()).orElse(t));
            }
            nuevos.add(new Horario(e.getId(), t.getId(), f, inicio, fin));
        }
        horarios.saveAll(nuevos);
        return nuevos.stream().map(h -> programado(h, e, t)).toList();
    }

    private static ErrorNegocio superposicion(LocalDate fecha, Turno nuevo, LocalDate fechaExistente, Turno existente) {
        return ErrorNegocio.regla("HORARIO_SUPERPUESTO",
                        "El turno " + nuevo.getNombre() + " del " + fecha + " se superpone con el turno "
                                + existente.getNombre() + " (" + existente.getHoraInicio() + "-" + existente.getHoraFin()
                                + ") del " + fechaExistente)
                .con("fecha", fecha)
                .con("turnoEnConflicto", existente.getNombre());
    }

    private static List<LocalDate> fechas(Asignacion a) {
        List<LocalDate> fechas = new ArrayList<>();
        if (a.fechas() != null && !a.fechas().isEmpty()) {
            fechas.addAll(a.fechas().stream().distinct().sorted().toList());
        } else if (a.desde() != null && a.hasta() != null) {
            if (a.hasta().isBefore(a.desde())) {
                throw ErrorNegocio.validacion("hasta", "El rango de fechas no es válido");
            }
            Set<DayOfWeek> dias = a.diasSemana() == null || a.diasSemana().isEmpty()
                    ? Set.of(DayOfWeek.values()) : a.diasSemana();
            for (LocalDate f = a.desde(); !f.isAfter(a.hasta()); f = f.plusDays(1)) {
                if (dias.contains(f.getDayOfWeek())) fechas.add(f);
            }
        } else {
            throw ErrorNegocio.validacion("fechas", "Indique fechas o un rango con días de la semana");
        }
        if (fechas.isEmpty()) {
            throw ErrorNegocio.validacion("diasSemana", "El patrón no genera ninguna fecha");
        }
        if (fechas.size() > MAX_DIAS) {
            throw ErrorNegocio.validacion("hasta", "Máximo " + MAX_DIAS + " días por asignación");
        }
        return fechas;
    }

    @Transactional
    public void eliminar(UUID horarioId) {
        Horario h = horarios.findById(horarioId)
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Horario no encontrado"));
        acceso.escribir(empleados.findById(h.getEmpleadoId()).orElseThrow());
        horarios.delete(h);
    }

    /** Programación por empleado o por sede (solo empleados activos) con horas totales por empleado. */
    @Transactional(readOnly = true)
    public Programacion programacion(UUID empleadoId, UUID sedeId, LocalDate desde, LocalDate hasta) {
        if (desde == null || hasta == null || hasta.isBefore(desde)) {
            throw ErrorNegocio.validacion("desde", "Indique un rango de fechas válido");
        }
        List<Empleado> lista;
        if (empleadoId != null) {
            lista = List.of(acceso.leer(empleados.findById(empleadoId)
                    .orElseThrow(() -> ErrorNegocio.noEncontrado("Empleado no encontrado"))));
        } else {
            lista = empleados.findBySedeIdOrderByApellidosAscNombresAsc(sedes.resolver(sedeId)).stream()
                    .filter(Empleado::activo).toList();
        }
        Map<UUID, Empleado> porId = lista.stream().collect(Collectors.toMap(Empleado::getId, Function.identity()));
        Map<UUID, Turno> turnosPorId = turnos.findAll().stream().collect(Collectors.toMap(Turno::getId, Function.identity()));
        List<Horario> hs = porId.isEmpty() ? List.of() : horarios.deEmpleados(porId.keySet(), desde, hasta);

        TreeMap<LocalDate, List<Programado>> dias = new TreeMap<>();
        Map<UUID, Duration> totales = new LinkedHashMap<>();
        for (Horario h : hs) {
            Empleado e = porId.get(h.getEmpleadoId());
            Turno t = turnosPorId.get(h.getTurnoId());
            dias.computeIfAbsent(h.getFecha(), k -> new ArrayList<>()).add(programado(h, e, t));
            totales.merge(e.getId(), t.duracion(), Duration::plus);
        }
        List<TotalEmpleado> tot = lista.stream()
                .map(e -> new TotalEmpleado(e.getId(), e.nombreCompleto(), horas(totales.getOrDefault(e.getId(), Duration.ZERO))))
                .toList();
        return new Programacion(desde, hasta,
                dias.entrySet().stream().map(x -> new Dia(x.getKey(), x.getValue())).toList(), tot);
    }

    private static Programado programado(Horario h, Empleado e, Turno t) {
        return new Programado(h.getId(), e.getId(), e.nombreCompleto(), t.getId(), t.getNombre(), h.getInicio(),
                h.getFin(), horas(t.duracion()));
    }
}
