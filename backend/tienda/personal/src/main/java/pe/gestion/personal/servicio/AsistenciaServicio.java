package pe.gestion.personal.servicio;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.compartido.api.Parametros;
import pe.gestion.compartido.api.SedeConsulta;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.personal.datos.AlertaAtendida;
import pe.gestion.personal.datos.Asistencia;
import pe.gestion.personal.datos.Cargo;
import pe.gestion.personal.datos.Empleado;
import pe.gestion.personal.datos.Horario;
import pe.gestion.personal.datos.PeriodoPago;
import pe.gestion.personal.datos.RepositoriosPersonal.AlertaAtendidaRepositorio;
import pe.gestion.personal.datos.RepositoriosPersonal.AsistenciaRepositorio;
import pe.gestion.personal.datos.RepositoriosPersonal.CargoRepositorio;
import pe.gestion.personal.datos.RepositoriosPersonal.EmpleadoRepositorio;
import pe.gestion.personal.datos.RepositoriosPersonal.HorarioRepositorio;
import pe.gestion.personal.datos.RepositoriosPersonal.PagoPlanillaRepositorio;
import pe.gestion.personal.datos.RepositoriosPersonal.PeriodoRepositorio;
import pe.gestion.personal.datos.RepositoriosPersonal.TurnoRepositorio;
import pe.gestion.personal.datos.Turno;

/** Asistencia diaria (la libreta de la tienda): marcas, propuesta desde horarios, grilla y alertas de ausencia. */
@Service
public class AsistenciaServicio {

    public static final Set<String> MARCAS = Set.of(Asistencia.COMPLETO, Asistencia.MEDIO_DIA, Asistencia.DESCANSO,
            Asistencia.FALTA_JUSTIFICADA, Asistencia.FALTA_INJUSTIFICADA);
    public static final String CONTAR_COMPLETO = "CONTAR_COMPLETO";
    public static final String HORAS_EXTRA = "HORAS_EXTRA";
    public static final String SIN_MARCAR = "SIN_MARCAR";
    public static final String FUERA_DE_VINCULO = "FUERA_DE_VINCULO";
    private static final int MAX_DIAS = 62;
    private static final int VENTANA_ALERTAS = 30;

    public record Marca(String marca, LocalTime horaSalida, String decision, BigDecimal horasExtra,
                        String observacion) {}

    public record MarcaVista(UUID empleadoId, LocalDate fecha, String marca, LocalTime horaSalida, String decision,
                             BigDecimal horasExtra, String observacion, boolean cerrada) {}

    public record Propuesta(UUID sedeId, UUID empleadoId, LocalDate desde, LocalDate hasta) {}

    public record PropuestaResultado(int propuestas, List<MarcaVista> marcas) {}

    public record CargoDia(UUID id, String tipo, BigDecimal monto, String descripcion) {}

    public record DiaGrilla(LocalDate fecha, String marca, BigDecimal horasExtra, String observacion,
                            List<CargoDia> cargos, boolean pago) {}

    public record Totales(int completos, int mediosDias, int descansos, int faltas, int sinMarcar,
                          BigDecimal horasExtra) {}

    public record Alerta(UUID empleadoId, String empleado, LocalDate desde, LocalDate hasta, int dias,
                         boolean atendida, String nota) {}

    public record FilaGrilla(UUID empleadoId, String empleado, String estado, List<DiaGrilla> dias, Totales totales,
                             List<Alerta> alertas) {}

    public record Grilla(UUID sedeId, LocalDate desde, LocalDate hasta, List<FilaGrilla> empleados,
                         List<Alerta> alertas) {}

    private final AsistenciaRepositorio asistencias;
    private final EmpleadoRepositorio empleados;
    private final HorarioRepositorio horarios;
    private final TurnoRepositorio turnos;
    private final PeriodoRepositorio periodos;
    private final CargoRepositorio cargos;
    private final PagoPlanillaRepositorio pagos;
    private final AlertaAtendidaRepositorio atendidas;
    private final Parametros parametros;
    private final SedeConsulta sedes;
    private final AccesoPersonal acceso;

    AsistenciaServicio(AsistenciaRepositorio asistencias, EmpleadoRepositorio empleados, HorarioRepositorio horarios,
                       TurnoRepositorio turnos, PeriodoRepositorio periodos, CargoRepositorio cargos,
                       PagoPlanillaRepositorio pagos, AlertaAtendidaRepositorio atendidas, Parametros parametros,
                       SedeConsulta sedes, AccesoPersonal acceso) {
        this.acceso = acceso;
        this.asistencias = asistencias;
        this.empleados = empleados;
        this.horarios = horarios;
        this.turnos = turnos;
        this.periodos = periodos;
        this.cargos = cargos;
        this.pagos = pagos;
        this.atendidas = atendidas;
        this.parametros = parametros;
        this.sedes = sedes;
    }

    /** Empleado cuya asistencia se va a cambiar. */
    private Empleado paraEscribir(UUID id) {
        return acceso.escribir(empleados.findById(id)
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Empleado no encontrado")));
    }

    private static MarcaVista vista(Asistencia a) {
        return new MarcaVista(a.getEmpleadoId(), a.getFecha(), a.getMarca(), a.getHoraSalida(), a.getDecision(),
                a.getHorasExtra(), a.getObservacion(), a.getPeriodoId() != null);
    }

    /** Un día incluido en un periodo confirmado o pagado no se modifica. */
    private void exigirAbierta(Empleado e, LocalDate fecha, Asistencia a) {
        if ((a != null && a.getPeriodoId() != null)
                || !periodos.cerradosEntre(List.of(e.getId()), fecha, fecha).isEmpty()) {
            throw ErrorNegocio.regla("ASISTENCIA_CERRADA",
                    "El " + fecha + " ya está en un periodo de pago confirmado; anule el periodo para corregirlo")
                    .con("fecha", fecha);
        }
    }

    /** Fin del turno del empleado ese día; sin horario, la hora de cambio de turno de la sede. */
    private LocalTime finTurno(Empleado e, LocalDate fecha) {
        Optional<LocalDateTime> fin = horarios.deEmpleados(List.of(e.getId()), fecha, fecha).stream()
                .map(Horario::getFin).max(LocalDateTime::compareTo);
        if (fin.isPresent()) {
            return fin.get().toLocalDate().isAfter(fecha) ? LocalTime.MAX : fin.get().toLocalTime();
        }
        String valor = parametros.valor(Parametros.HORA_CAMBIO_TURNO, e.getSedeId()).orElse("14:00");
        try {
            return LocalTime.parse(valor.trim());
        } catch (DateTimeParseException ex) {
            return LocalTime.of(14, 0);
        }
    }

    private static BigDecimal horas(BigDecimal valor) {
        if (valor == null) return null;
        if (valor.signum() < 0 || valor.compareTo(BigDecimal.valueOf(24)) > 0) {
            throw ErrorNegocio.validacion("horasExtra", "Las horas extra van de 0 a 24");
        }
        return valor.setScale(2, RoundingMode.HALF_UP);
    }

    @Transactional
    public MarcaVista marcar(UUID empleadoId, LocalDate fecha, Marca m) {
        Empleado e = paraEscribir(empleadoId);
        String marca = m.marca() == null ? "" : m.marca().trim().toUpperCase();
        if (!MARCAS.contains(marca)) {
            throw ErrorNegocio.validacion("marca", "Marca no válida; use una de " + MARCAS);
        }
        if (fecha.isAfter(Fechas.hoy()) && !Asistencia.DESCANSO.equals(marca)) {
            throw ErrorNegocio.validacion("fecha", "Solo el descanso se puede registrar en una fecha futura");
        }
        if (!e.enVinculo(fecha)) {
            throw ErrorNegocio.regla("FUERA_DE_VINCULO", "El " + fecha + " está fuera del vínculo de "
                    + e.nombreCompleto() + " (ingreso " + e.getFechaIngreso()
                    + (e.getFechaCese() == null ? "" : ", cese " + e.getFechaCese()) + ")").con("fecha", fecha);
        }
        String decision = m.decision() == null || m.decision().isBlank() ? null : m.decision().trim().toUpperCase();
        if (decision != null && !CONTAR_COMPLETO.equals(decision) && !HORAS_EXTRA.equals(decision)) {
            throw ErrorNegocio.validacion("decision", "Decisión no válida; use CONTAR_COMPLETO o HORAS_EXTRA");
        }
        Asistencia a = asistencias.findByEmpleadoIdAndFecha(e.getId(), fecha).orElse(null);
        exigirAbierta(e, fecha, a);
        BigDecimal extra = horas(m.horasExtra());
        LocalTime salida = m.horaSalida();
        if (Asistencia.MEDIO_DIA.equals(marca) && salida != null) {
            LocalTime fin = finTurno(e, fecha);
            if (salida.isAfter(fin)) {
                BigDecimal calculadas = BigDecimal.valueOf(Duration.between(fin, salida).toMinutes())
                        .divide(BigDecimal.valueOf(60), 2, RoundingMode.HALF_UP);
                if (decision == null) {
                    throw ErrorNegocio.regla("DECISION_REQUERIDA", "Salió a las " + salida + ", después del fin de su turno ("
                                    + fin + "): indique si cuenta como día completo o como horas extra")
                            .con("horasCalculadas", calculadas).con("finTurno", fin);
                }
                if (CONTAR_COMPLETO.equals(decision)) {
                    marca = Asistencia.COMPLETO;
                    extra = BigDecimal.ZERO.setScale(2);
                } else if (extra == null) {
                    extra = calculadas;
                }
            } else {
                decision = null;
            }
        } else {
            decision = null;
        }
        boolean trabajado = Asistencia.COMPLETO.equals(marca) || Asistencia.MEDIO_DIA.equals(marca);
        if (extra != null && extra.signum() > 0 && !trabajado) {
            throw ErrorNegocio.validacion("horasExtra", "Solo un día trabajado lleva horas extra");
        }
        if (a == null) {
            a = new Asistencia(e.getId(), fecha);
        }
        String observacion = m.observacion() == null || m.observacion().isBlank() ? null : m.observacion().trim();
        a.marcar(marca, salida, decision, extra, observacion);
        return vista(asistencias.saveAndFlush(a));
    }

    @Transactional
    public void eliminar(UUID empleadoId, LocalDate fecha) {
        Empleado e = paraEscribir(empleadoId);
        Asistencia a = asistencias.findByEmpleadoIdAndFecha(e.getId(), fecha)
                .orElseThrow(() -> ErrorNegocio.noEncontrado("No hay marca de asistencia ese día"));
        exigirAbierta(e, fecha, a);
        asistencias.delete(a);
    }

    private static void validarRango(LocalDate desde, LocalDate hasta) {
        if (desde == null || hasta == null) {
            throw ErrorNegocio.validacion("desde", "Indique el rango de fechas (desde y hasta)");
        }
        if (hasta.isBefore(desde)) {
            throw ErrorNegocio.validacion("hasta", "El rango de fechas no es válido");
        }
        if (ChronoUnit.DAYS.between(desde, hasta) >= MAX_DIAS) {
            throw ErrorNegocio.validacion("hasta", "El rango no puede superar " + MAX_DIAS + " días");
        }
    }

    /** Empleados de la sede cuyo vínculo se cruza con el rango. */
    private List<Empleado> deSede(UUID sede, LocalDate desde, LocalDate hasta) {
        return empleados.findBySedeIdOrderByApellidosAscNombresAsc(sede).stream()
                .filter(e -> !e.getFechaIngreso().isAfter(hasta)
                        && (e.getFechaCese() == null || !e.getFechaCese().isBefore(desde)))
                .toList();
    }

    @Transactional
    public PropuestaResultado proponer(Propuesta p) {
        validarRango(p.desde(), p.hasta());
        if (p.hasta().isAfter(Fechas.hoy())) {
            throw ErrorNegocio.validacion("hasta", "Las marcas se proponen hasta hoy");
        }
        List<Empleado> lista = p.empleadoId() != null ? List.of(paraEscribir(p.empleadoId()))
                : deSede(sedes.resolverParaEscribir(p.sedeId()), p.desde(), p.hasta());
        if (lista.isEmpty()) {
            return new PropuestaResultado(0, List.of());
        }
        List<UUID> ids = lista.stream().map(Empleado::getId).toList();
        Map<UUID, Empleado> porId = lista.stream().collect(Collectors.toMap(Empleado::getId, Function.identity()));
        List<Horario> hs = horarios.deEmpleados(ids, p.desde(), p.hasta());
        Map<UUID, Turno> ts = turnos.findAllById(hs.stream().map(Horario::getTurnoId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(Turno::getId, Function.identity()));
        Set<String> marcados = asistencias.findByEmpleadoIdInAndFechaBetween(ids, p.desde(), p.hasta()).stream()
                .map(a -> a.getEmpleadoId() + "|" + a.getFecha()).collect(Collectors.toSet());
        List<PeriodoPago> cerrados = periodos.cerradosEntre(ids, p.desde(), p.hasta());
        // Por empleado y día: COMPLETO si algún turno es de jornada completa; si no, MEDIO_DIA.
        Map<String, String> propuestas = new java.util.TreeMap<>();
        for (Horario h : hs) {
            Turno t = ts.get(h.getTurnoId());
            String marca = t != null && Turno.MEDIA.equals(t.getJornada()) ? Asistencia.MEDIO_DIA : Asistencia.COMPLETO;
            propuestas.merge(h.getFecha() + "|" + h.getEmpleadoId(), marca,
                    (x, y) -> Asistencia.COMPLETO.equals(x) || Asistencia.COMPLETO.equals(y) ? Asistencia.COMPLETO : x);
        }
        List<MarcaVista> creadas = new ArrayList<>();
        propuestas.forEach((clave, marca) -> {
            String[] partes = clave.split("\\|");
            LocalDate fecha = LocalDate.parse(partes[0]);
            UUID empleadoId = UUID.fromString(partes[1]);
            Empleado e = porId.get(empleadoId);
            boolean cerrado = cerrados.stream().anyMatch(x -> x.getEmpleadoId().equals(empleadoId)
                    && !fecha.isBefore(x.getDesde()) && !fecha.isAfter(x.getHasta()));
            if (e == null || marcados.contains(empleadoId + "|" + fecha) || !e.enVinculo(fecha) || cerrado) {
                return;
            }
            Asistencia a = new Asistencia(empleadoId, fecha);
            a.marcar(marca, null, null, null, "Propuesta desde el horario");
            creadas.add(vista(asistencias.save(a)));
        });
        asistencias.flush();
        return new PropuestaResultado(creadas.size(), creadas);
    }

    // ---------- Grilla y alertas ----------

    @Transactional(readOnly = true)
    public Grilla grilla(UUID sedeId, LocalDate desde, LocalDate hasta) {
        validarRango(desde, hasta);
        UUID sede = sedes.resolver(sedeId);
        List<Empleado> lista = deSede(sede, desde, hasta);
        List<UUID> ids = lista.stream().map(Empleado::getId).toList();
        Map<String, Asistencia> marcas = asistencias.findByEmpleadoIdInAndFechaBetween(ids, desde, hasta).stream()
                .collect(Collectors.toMap(a -> a.getEmpleadoId() + "|" + a.getFecha(), Function.identity()));
        Map<String, List<CargoDia>> cargosDia = new HashMap<>();
        for (Cargo c : ids.isEmpty() ? List.<Cargo>of() : cargos.findByEmpleadoIdInAndFechaBetween(ids, desde, hasta)) {
            if (Cargo.ANULADO.equals(c.getEstado())) continue;
            cargosDia.computeIfAbsent(c.getEmpleadoId() + "|" + c.getFecha(), k -> new ArrayList<>())
                    .add(new CargoDia(c.getId(), c.getTipo(), c.getMonto(), c.getDescripcion()));
        }
        Set<String> pagados = new HashSet<>();
        if (!ids.isEmpty()) {
            pagos.pagosEntre(ids, desde, hasta).forEach(r -> pagados.add(r[0] + "|" + r[1]));
        }
        List<Alerta> alertas = alertas(lista);
        List<FilaGrilla> filas = new ArrayList<>();
        for (Empleado e : lista) {
            List<DiaGrilla> dias = new ArrayList<>();
            int completos = 0, medios = 0, descansos = 0, faltas = 0, sinMarcar = 0;
            BigDecimal extra = BigDecimal.ZERO.setScale(2);
            for (LocalDate f = desde; !f.isAfter(hasta); f = f.plusDays(1)) {
                String clave = e.getId() + "|" + f;
                Asistencia a = marcas.get(clave);
                String marca;
                if (!e.enVinculo(f)) {
                    marca = FUERA_DE_VINCULO;
                } else if (a == null) {
                    marca = SIN_MARCAR;
                    if (!f.isAfter(Fechas.hoy())) sinMarcar++;
                } else {
                    marca = a.getMarca();
                    switch (marca) {
                        case Asistencia.COMPLETO -> completos++;
                        case Asistencia.MEDIO_DIA -> medios++;
                        case Asistencia.DESCANSO -> descansos++;
                        default -> faltas++;
                    }
                    extra = extra.add(a.getHorasExtra());
                }
                dias.add(new DiaGrilla(f, marca, a == null ? null : a.getHorasExtra(),
                        a == null ? null : a.getObservacion(), cargosDia.getOrDefault(clave, List.of()),
                        pagados.contains(clave)));
            }
            filas.add(new FilaGrilla(e.getId(), e.nombreCompleto(), e.getEstado(), dias,
                    new Totales(completos, medios, descansos, faltas, sinMarcar, extra),
                    alertas.stream().filter(x -> x.empleadoId().equals(e.getId())).toList()));
        }
        return new Grilla(sede, desde, hasta, filas, alertas);
    }

    @Transactional(readOnly = true)
    public List<Alerta> alertas(UUID sedeId) {
        UUID sede = sedes.resolver(sedeId);
        return alertas(empleados.findBySedeIdOrderByApellidosAscNombresAsc(sede));
    }

    /**
     * Rachas de dos o más días con falta o sin marcar, hasta ayer y en los últimos 30 días, para los empleados activos.
     * Los descansos se saltan: no cortan la racha ni suman a ella.
     */
    private List<Alerta> alertas(Collection<Empleado> lista) {
        LocalDate ayer = Fechas.hoy().minusDays(1);
        LocalDate inicioVentana = Fechas.hoy().minusDays(VENTANA_ALERTAS);
        List<Empleado> activos = lista.stream().filter(Empleado::activo)
                .filter(e -> !e.getFechaIngreso().isAfter(ayer)).toList();
        if (activos.isEmpty()) {
            return List.of();
        }
        List<UUID> ids = activos.stream().map(Empleado::getId).toList();
        Map<String, Asistencia> marcas = asistencias.findByEmpleadoIdInAndFechaBetween(ids, inicioVentana, ayer).stream()
                .collect(Collectors.toMap(a -> a.getEmpleadoId() + "|" + a.getFecha(), Function.identity()));
        Map<String, AlertaAtendida> atencion = atendidas.findByEmpleadoIdIn(ids).stream()
                .collect(Collectors.toMap(a -> a.getEmpleadoId() + "|" + a.getDesde(), Function.identity()));
        List<Alerta> resultado = new ArrayList<>();
        for (Empleado e : activos) {
            LocalDate inicio = e.getFechaIngreso().isAfter(inicioVentana) ? e.getFechaIngreso() : inicioVentana;
            LocalDate rachaDesde = null;
            LocalDate rachaHasta = null;
            int dias = 0;
            for (LocalDate f = inicio; !f.isAfter(ayer); f = f.plusDays(1)) {
                Asistencia a = marcas.get(e.getId() + "|" + f);
                if (a != null && Asistencia.DESCANSO.equals(a.getMarca())) {
                    continue;
                }
                boolean ausente = a == null || a.falta();
                if (ausente) {
                    if (rachaDesde == null) rachaDesde = f;
                    rachaHasta = f;
                    dias++;
                } else {
                    agregar(resultado, atencion, e, rachaDesde, rachaHasta, dias);
                    rachaDesde = null;
                    rachaHasta = null;
                    dias = 0;
                }
            }
            agregar(resultado, atencion, e, rachaDesde, rachaHasta, dias);
        }
        return resultado;
    }

    private static void agregar(List<Alerta> resultado, Map<String, AlertaAtendida> atencion, Empleado e,
                                LocalDate desde, LocalDate hasta, int dias) {
        if (desde == null || dias < 2) {
            return;
        }
        AlertaAtendida a = atencion.get(e.getId() + "|" + desde);
        resultado.add(new Alerta(e.getId(), e.nombreCompleto(), desde, hasta, dias, a != null,
                a == null ? null : a.getNota()));
    }

    @Transactional
    public Alerta atender(UUID empleadoId, LocalDate desde, String nota) {
        Empleado e = paraEscribir(empleadoId);
        if (desde == null) {
            throw ErrorNegocio.validacion("desde", "Indique el inicio de la alerta");
        }
        if (nota == null || nota.isBlank()) {
            throw ErrorNegocio.validacion("nota", "Indique una nota de la atención");
        }
        Alerta alerta = alertas(List.of(e)).stream().filter(a -> a.desde().equals(desde)).findFirst()
                .orElseThrow(() -> ErrorNegocio.noEncontrado("No hay una alerta de ausencia de ese empleado desde " + desde));
        AlertaAtendida a = atendidas.findByEmpleadoIdAndDesde(e.getId(), desde)
                .orElseGet(() -> new AlertaAtendida(e.getId(), desde, nota.trim()));
        a.setNota(nota.trim());
        atendidas.saveAndFlush(a);
        return new Alerta(alerta.empleadoId(), alerta.empleado(), alerta.desde(), alerta.hasta(), alerta.dias(), true,
                a.getNota());
    }

    /** Marcas del empleado en el rango, por fecha (para el cálculo de la planilla). */
    @Transactional(readOnly = true)
    public Map<LocalDate, Asistencia> marcas(UUID empleadoId, LocalDate desde, LocalDate hasta) {
        return asistencias.findByEmpleadoIdAndFechaBetweenOrderByFechaAsc(empleadoId, desde, hasta).stream()
                .collect(Collectors.toMap(Asistencia::getFecha, Function.identity()));
    }
}
