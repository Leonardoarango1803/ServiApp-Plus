package pe.gestion.personal.planilla;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.compartido.api.SedeConsulta;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.seguridad.UsuarioActual;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.personal.datos.Cargo;
import pe.gestion.personal.datos.CondicionPago;
import pe.gestion.personal.datos.DetallePeriodo;
import pe.gestion.personal.datos.Empleado;
import pe.gestion.personal.datos.PagoPlanilla;
import pe.gestion.personal.datos.PeriodoPago;
import pe.gestion.personal.datos.RepositoriosPersonal.AsistenciaRepositorio;
import pe.gestion.personal.datos.RepositoriosPersonal.CargoRepositorio;
import pe.gestion.personal.datos.RepositoriosPersonal.ConceptoRepositorio;
import pe.gestion.personal.datos.RepositoriosPersonal.DescuentoCargoRepositorio;
import pe.gestion.personal.datos.RepositoriosPersonal.DiaPeriodoRepositorio;
import pe.gestion.personal.datos.RepositoriosPersonal.EmpleadoRepositorio;
import pe.gestion.personal.datos.RepositoriosPersonal.PagoCuentaRepositorio;
import pe.gestion.personal.datos.RepositoriosPersonal.PagoPlanillaRepositorio;
import pe.gestion.personal.datos.RepositoriosPersonal.PeriodoRepositorio;
import pe.gestion.personal.servicio.AccesoPersonal;
import pe.gestion.personal.servicio.CondicionesPagoServicio;

/** Periodos de pago: pagos por hacer, generación, edición, confirmación, anulación y liquidación por cese. */
@Service
public class PlanillaServicio {

    public record DiaVista(LocalDate fecha, String marca, BigDecimal horasExtra, BigDecimal tarifa, BigDecimal importe) {}

    public record ConceptoVista(UUID id, String tipo, String descripcion, BigDecimal monto) {}

    public record PagoCuentaVista(UUID movimientoCajaId, LocalDate fecha, BigDecimal monto, boolean excluido) {}

    /** Cargo del empleado con lo que el periodo descuenta (propuesto en borrador, aplicado al confirmar). */
    public record CargoPeriodo(UUID cargoId, String tipo, LocalDate fecha, String descripcion, BigDecimal monto,
                               BigDecimal saldo, String estado, BigDecimal descuento) {}

    public record PagoVista(UUID id, UUID periodoId, UUID empleadoId, String origen, BigDecimal monto, LocalDate fecha,
                            String medio, String numeroOperacion, UUID cajaId, UUID sesionCajaId, UUID movimientoId,
                            UUID apartadoId, String estado, String motivoAnulacion, UUID movimientoReversionId) {}

    public record PeriodoVista(UUID id, UUID empleadoId, String empleado, UUID sedeId, String tipo, String frecuencia,
                               String modalidad, LocalDate desde, LocalDate hasta, String estado, int diasCompletos,
                               int mediosDias, int descansos, int faltas, int sinMarcar, BigDecimal horasExtra,
                               BigDecimal base, BigDecimal importeHorasExtra, BigDecimal bonos, BigDecimal ingresos,
                               BigDecimal descuentoFaltas, BigDecimal descuentoMedios, BigDecimal pagosACuenta,
                               BigDecimal otrosDescuentos, BigDecimal cargosPendientes, BigDecimal descuentoCargos,
                               boolean descuentoCargosFijado, BigDecimal cargosNoCubiertos, BigDecimal neto,
                               Boolean condonarNoCubierto, String motivoCondonacion, String motivoAnulacion,
                               List<LocalDate> diasSinMarcar, List<DiaVista> dias, List<ConceptoVista> conceptos,
                               List<PagoCuentaVista> pagosACuentaDetalle, List<CargoPeriodo> cargos,
                               List<PagoVista> pagos) {}

    public record PorHacer(UUID empleadoId, String empleado, String tipo, LocalDate desde, LocalDate hasta,
                           boolean generado, UUID periodoId, String estado, boolean atrasado, BigDecimal neto) {}

    public record Edicion(BigDecimal descuentoCargos, List<UUID> pagosACuentaExcluidos) {}

    public record Concepto(String tipo, String descripcion, BigDecimal monto) {}

    public record Filtro(UUID sedeId, UUID empleadoId, String estado, String tipo, LocalDate desde, LocalDate hasta) {}

    private final PeriodoRepositorio periodos;
    private final EmpleadoRepositorio empleados;
    private final DiaPeriodoRepositorio dias;
    private final ConceptoRepositorio conceptos;
    private final PagoCuentaRepositorio pagosCuenta;
    private final DescuentoCargoRepositorio descuentos;
    private final CargoRepositorio cargos;
    private final AsistenciaRepositorio asistencias;
    private final PagoPlanillaRepositorio pagos;
    private final CalculoPlanilla calculo;
    private final SedeConsulta sedes;
    private final AccesoPersonal acceso;
    private final CondicionesPagoServicio condiciones;

    @PersistenceContext
    private EntityManager em;

    PlanillaServicio(PeriodoRepositorio periodos, EmpleadoRepositorio empleados, DiaPeriodoRepositorio dias,
                     ConceptoRepositorio conceptos, PagoCuentaRepositorio pagosCuenta,
                     DescuentoCargoRepositorio descuentos, CargoRepositorio cargos, AsistenciaRepositorio asistencias,
                     PagoPlanillaRepositorio pagos, CalculoPlanilla calculo, SedeConsulta sedes,
                     CondicionesPagoServicio condiciones, AccesoPersonal acceso) {
        this.condiciones = condiciones;
        this.periodos = periodos;
        this.empleados = empleados;
        this.dias = dias;
        this.conceptos = conceptos;
        this.pagosCuenta = pagosCuenta;
        this.descuentos = descuentos;
        this.cargos = cargos;
        this.asistencias = asistencias;
        this.pagos = pagos;
        this.calculo = calculo;
        this.sedes = sedes;
        this.acceso = acceso;
    }

    // ---------- Lecturas ----------

    /** Periodo que se va a consultar: uno de otra sede responde 404. */
    PeriodoPago periodo(UUID id) {
        return periodos.findById(id).filter(p -> acceso.visible(p.getSedeId()))
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Periodo no encontrado"));
    }

    /** Periodo que se va a cambiar, bloqueado: uno de otra sede responde 403. */
    PeriodoPago bloquear(UUID id) {
        PeriodoPago p = periodos.bloquear(id).orElseThrow(() -> ErrorNegocio.noEncontrado("Periodo no encontrado"));
        acceso.escribir(p.getSedeId());
        return p;
    }

    private Empleado empleado(UUID id) {
        return empleados.findById(id).orElseThrow(() -> ErrorNegocio.noEncontrado("Empleado no encontrado"));
    }

    private static void exigirBorrador(PeriodoPago p) {
        if (!p.borrador()) {
            throw ErrorNegocio.conflicto("El periodo está " + p.getEstado() + ": solo se edita en BORRADOR");
        }
    }

    static PagoVista vista(PagoPlanilla g, UUID empleadoId) {
        return new PagoVista(g.getId(), g.getPeriodoId(), empleadoId, g.getOrigen(), g.getMonto(), g.getFecha(),
                g.getMedio(), g.getNumeroOperacion(), g.getCajaId(), g.getSesionCajaId(), g.getMovimientoId(),
                g.getApartadoId(), g.getEstado(), g.getMotivoAnulacion(), g.getMovimientoReversionId());
    }

    /** Reparto FIFO de un descuento sobre cargos pendientes (para mostrar el borrador). */
    private static Map<UUID, BigDecimal> repartir(List<Cargo> pendientes, BigDecimal descuento) {
        Map<UUID, BigDecimal> r = new HashMap<>();
        BigDecimal resto = descuento;
        for (Cargo c : pendientes) {
            if (resto.signum() <= 0) break;
            BigDecimal parte = c.getSaldo().min(resto);
            r.put(c.getId(), parte);
            resto = resto.subtract(parte);
        }
        return r;
    }

    @Transactional(readOnly = true)
    public PeriodoVista consultar(UUID id) {
        return vista(periodo(id));
    }

    PeriodoVista vista(PeriodoPago p) {
        Empleado e = empleado(p.getEmpleadoId());
        List<DiaVista> ds = dias.findByPeriodoIdOrderByFechaAsc(p.getId()).stream()
                .map(d -> new DiaVista(d.getFecha(), d.getMarca(), d.getHorasExtra(), d.getTarifa(), d.getImporte()))
                .toList();
        List<CargoPeriodo> cs;
        if (!acceso.visible(e.getSedeId())) {
            // El empleado pasó a una sede ajena al usuario: sus cargos no se detallan, solo cuentan los totales.
            cs = List.of();
        } else if (p.borrador()) {
            List<Cargo> pendientes = cargos.pendientes(p.getEmpleadoId());
            Map<UUID, BigDecimal> reparto = repartir(pendientes, p.getDescuentoCargos());
            cs = pendientes.stream().map(c -> new CargoPeriodo(c.getId(), c.getTipo(), c.getFecha(), c.getDescripcion(),
                    c.getMonto(), c.getSaldo(), c.getEstado(),
                    reparto.getOrDefault(c.getId(), CalculoPlanilla.CERO))).toList();
        } else {
            List<DetallePeriodo.DescuentoCargo> aplicados = descuentos.findByPeriodoIdAndVigenteTrue(p.getId());
            Map<UUID, Cargo> porId = cargos.findAllById(aplicados.stream().map(DetallePeriodo.DescuentoCargo::getCargoId)
                    .toList()).stream().collect(Collectors.toMap(Cargo::getId, Function.identity()));
            cs = new ArrayList<>(aplicados.stream().map(a -> {
                Cargo c = porId.get(a.getCargoId());
                return new CargoPeriodo(c.getId(), c.getTipo(), c.getFecha(), c.getDescripcion(), c.getMonto(),
                        c.getSaldo(), c.getEstado(), a.getMonto());
            }).toList());
            if (p.liquidacion() && Boolean.TRUE.equals(p.getCondonarNoCubierto())) {
                cargos.findByEmpleadoIdOrderByFechaAscCreadoEnAsc(p.getEmpleadoId()).stream()
                        .filter(c -> Cargo.CONDONADO.equals(c.getEstado()) && !porId.containsKey(c.getId()))
                        .forEach(c -> cs.add(new CargoPeriodo(c.getId(), c.getTipo(), c.getFecha(), c.getDescripcion(),
                                c.getMonto(), c.getSaldo(), c.getEstado(), CalculoPlanilla.CERO)));
            }
        }
        BigDecimal noCubiertos = p.getCargosPendientes().subtract(p.getDescuentoCargos()).max(BigDecimal.ZERO);
        return new PeriodoVista(p.getId(), p.getEmpleadoId(), e.nombreCompleto(), p.getSedeId(), p.getTipo(),
                p.getFrecuencia(), p.getModalidad(), p.getDesde(), p.getHasta(), p.getEstado(), p.getDiasCompletos(),
                p.getMediosDias(), p.getDescansos(), p.getFaltas(), p.getSinMarcar(), p.getHorasExtra(), p.getBase(),
                p.getImporteHorasExtra(), p.getBonos(), p.ingresos(), p.getDescuentoFaltas(), p.getDescuentoMedios(),
                p.getPagosACuenta(), p.getOtrosDescuentos(), p.getCargosPendientes(), p.getDescuentoCargos(),
                p.isDescuentoCargosFijado(), noCubiertos, p.getNeto(), p.getCondonarNoCubierto(),
                p.getMotivoCondonacion(), p.getMotivoAnulacion(),
                ds.stream().filter(d -> d.marca() == null).map(DiaVista::fecha).toList(), ds,
                conceptos.findByPeriodoId(p.getId()).stream()
                        .map(c -> new ConceptoVista(c.getId(), c.getTipo(), c.getDescripcion(), c.getMonto())).toList(),
                pagosCuenta.findByPeriodoIdAndVigenteTrue(p.getId()).stream()
                        .sorted(Comparator.comparing(DetallePeriodo.PagoCuenta::getFecha))
                        .map(x -> new PagoCuentaVista(x.getMovimientoCajaId(), x.getFecha(), x.getMonto(), x.isExcluido()))
                        .toList(),
                cs,
                pagos.findByPeriodoIdOrderByCreadoEnAsc(p.getId()).stream().map(g -> vista(g, p.getEmpleadoId())).toList());
    }

    @Transactional(readOnly = true)
    public List<PeriodoVista> listar(Filtro f) {
        // Sin sedeId, los periodos de las sedes del usuario.
        java.util.Optional<java.util.Set<UUID>> visibles = sedes.paraConsulta(f.sedeId());
        List<PeriodoPago> lista = f.empleadoId() != null ? periodos.findByEmpleadoIdOrderByDesdeDesc(f.empleadoId())
                : periodos.findAll(org.springframework.data.domain.Sort.by(
                        org.springframework.data.domain.Sort.Order.desc("hasta"),
                        org.springframework.data.domain.Sort.Order.desc("desde")));
        return lista.stream()
                .filter(p -> visibles.map(v -> v.contains(p.getSedeId())).orElse(true))
                .filter(p -> f.estado() == null || f.estado().equals(p.getEstado()))
                .filter(p -> f.tipo() == null || f.tipo().equals(p.getTipo()))
                .filter(p -> f.desde() == null || !p.getHasta().isBefore(f.desde()))
                .filter(p -> f.hasta() == null || !p.getHasta().isAfter(f.hasta()))
                .map(this::vista).toList();
    }

    /** Liquidación no anulada del empleado, si existe. */
    private Optional<PeriodoPago> liquidacion(UUID empleadoId) {
        return periodos.vigentesDe(empleadoId).stream().filter(PeriodoPago::liquidacion).findFirst();
    }

    @Transactional(readOnly = true)
    public List<PorHacer> porHacer(UUID sedeId, LocalDate fecha) {
        UUID sede = sedes.resolver(sedeId);
        LocalDate corte = fecha == null ? Fechas.hoy() : fecha;
        List<PorHacer> r = new ArrayList<>();
        for (Empleado e : empleados.findBySedeIdOrderByApellidosAscNombresAsc(sede)) {
            if (e.activo()) {
                for (CalculoPlanilla.Rango rango : calculo.pendientes(e, corte)) {
                    r.add(new PorHacer(e.getId(), e.nombreCompleto(), PeriodoPago.REGULAR, rango.desde(), rango.hasta(),
                            false, null, null, rango.hasta().isBefore(corte), null));
                }
            } else if (liquidacion(e.getId()).isEmpty()) {
                LocalDate desde = calculo.inicioSiguiente(e);
                r.add(new PorHacer(e.getId(), e.nombreCompleto(), PeriodoPago.LIQUIDACION, desde, e.getFechaCese(),
                        false, null, null, e.getFechaCese().isBefore(corte), null));
            }
        }
        for (PeriodoPago p : periodos.pendientesDeSede(sede)) {
            if (p.getHasta().isAfter(corte) && !p.liquidacion()) continue;
            r.add(new PorHacer(p.getEmpleadoId(), empleado(p.getEmpleadoId()).nombreCompleto(), p.getTipo(),
                    p.getDesde(), p.getHasta(), true, p.getId(), p.getEstado(), p.getHasta().isBefore(corte),
                    p.getNeto()));
        }
        r.sort(Comparator.comparing(PorHacer::hasta).thenComparing(PorHacer::empleado));
        return r;
    }

    // ---------- Generación ----------

    private PeriodoPago guardarNuevo(PeriodoPago p, Empleado e) {
        LocalDate desde = p.getDesde();
        if (periodos.vigentesDe(e.getId()).stream().anyMatch(x -> x.getDesde().equals(desde))) {
            throw ErrorNegocio.conflicto("El periodo de " + e.nombreCompleto() + " desde " + desde + " ya se generó");
        }
        try {
            p = periodos.saveAndFlush(p);
        } catch (DataIntegrityViolationException ex) {
            if (String.valueOf(ex.getMostSpecificCause().getMessage()).contains("ux_periodo_pago_empleado_desde")) {
                throw ErrorNegocio.conflicto("El periodo de " + e.nombreCompleto() + " desde " + desde
                        + " ya se generó");
            }
            throw ex;
        }
        calculo.calcular(p, e);
        return periodos.saveAndFlush(p);
    }

    private String modalidad(Empleado e, LocalDate fecha) {
        return condiciones.vigente(e.getId(), fecha).map(CondicionPago::getModalidad).orElse(CondicionPago.POR_DIA);
    }

    @Transactional
    public PeriodoVista generar(UUID empleadoId) {
        Empleado e = acceso.escribir(empleados.bloquear(empleadoId)
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Empleado no encontrado")));
        if (CondicionesPagoServicio.AL_TERMINO.equals(e.getFrecuenciaPago())) {
            throw ErrorNegocio.regla("PAGO_AL_TERMINO",
                    e.nombreCompleto() + " cobra al terminar: se le paga con su liquidación");
        }
        LocalDate desde = calculo.inicioSiguiente(e);
        LocalDate hasta = CalculoPlanilla.fin(e, desde).orElseThrow();
        if (!e.activo() && hasta.isAfter(e.getFechaCese())) {
            throw ErrorNegocio.regla("LIQUIDACION_CORRESPONDE",
                    e.nombreCompleto() + " está cesado: genere su liquidación");
        }
        if (hasta.isAfter(Fechas.hoy())) {
            throw ErrorNegocio.regla("PERIODO_EN_CURSO", "El periodo de " + e.nombreCompleto() + " del " + desde
                    + " al " + hasta + " aún no termina").con("desde", desde).con("hasta", hasta);
        }
        return vista(guardarNuevo(new PeriodoPago(e.getId(), e.getSedeId(), PeriodoPago.REGULAR,
                e.getFrecuenciaPago(), modalidad(e, hasta), desde, hasta), e));
    }

    /** Genera en BORRADOR todos los periodos regulares de la sede que vencen hasta la fecha (y hasta hoy). */
    @Transactional
    public List<PeriodoVista> generarLote(UUID sedeId, LocalDate fecha) {
        UUID sede = sedes.resolverParaEscribir(sedeId);
        LocalDate corte = fecha == null || fecha.isAfter(Fechas.hoy()) ? Fechas.hoy() : fecha;
        List<PeriodoVista> r = new ArrayList<>();
        for (Empleado e : empleados.findBySedeIdOrderByApellidosAscNombresAsc(sede)) {
            if (!e.activo() || calculo.pendientes(e, corte).isEmpty()) continue;
            // Se vuelve a leer ya bloqueado: pudo cambiar de sede o cesar desde que se cargó la lista.
            em.refresh(e, LockModeType.PESSIMISTIC_WRITE);
            if (!e.activo() || !sede.equals(e.getSedeId())) continue;
            int n = calculo.pendientes(e, corte).size();
            for (int i = 0; i < n; i++) {
                r.add(generar(e.getId()));
            }
        }
        return r;
    }

    @Transactional
    public PeriodoVista liquidar(UUID empleadoId) {
        Empleado e = acceso.escribir(empleados.bloquear(empleadoId)
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Empleado no encontrado")));
        if (e.activo()) {
            throw ErrorNegocio.regla("EMPLEADO_NO_CESADO",
                    e.nombreCompleto() + " sigue activo: la liquidación se genera después del cese");
        }
        if (liquidacion(e.getId()).isPresent()) {
            throw ErrorNegocio.conflicto(e.nombreCompleto() + " ya tiene una liquidación");
        }
        LocalDate desde = calculo.inicioSiguiente(e);
        return vista(guardarNuevo(new PeriodoPago(e.getId(), e.getSedeId(), PeriodoPago.LIQUIDACION,
                e.getFrecuenciaPago(), modalidad(e, e.getFechaCese()), desde, e.getFechaCese()), e));
    }

    // ---------- Edición del borrador ----------

    @Transactional
    public PeriodoVista recalcular(UUID id) {
        PeriodoPago p = bloquear(id);
        exigirBorrador(p);
        p.setDescuentoCargosFijado(false);
        calculo.calcular(p, empleado(p.getEmpleadoId()));
        return vista(periodos.saveAndFlush(p));
    }

    @Transactional
    public void eliminar(UUID id) {
        PeriodoPago p = bloquear(id);
        exigirBorrador(p);
        dias.eliminarDe(p.getId());
        conceptos.eliminarDe(p.getId());
        pagosCuenta.eliminarDe(p.getId());
        periodos.delete(p);
    }

    private static void exigirNetoPositivo(PeriodoPago p) {
        if (p.getNeto().signum() < 0) {
            throw ErrorNegocio.regla("NETO_NEGATIVO", "El neto del periodo quedaría en " + p.getNeto().toPlainString())
                    .con("neto", p.getNeto());
        }
    }

    @Transactional
    public PeriodoVista editar(UUID id, Edicion d) {
        PeriodoPago p = bloquear(id);
        exigirBorrador(p);
        if (d.pagosACuentaExcluidos() != null) {
            Set<UUID> excluidos = Set.copyOf(d.pagosACuentaExcluidos());
            for (DetallePeriodo.PagoCuenta pc : pagosCuenta.findByPeriodoIdAndVigenteTrue(p.getId())) {
                pc.setExcluido(excluidos.contains(pc.getMovimientoCajaId()));
            }
            pagosCuenta.flush();
            calculo.totales(p);
        }
        if (d.descuentoCargos() != null) {
            BigDecimal monto = CalculoPlanilla.dinero(d.descuentoCargos());
            BigDecimal maximo = CalculoPlanilla.maximoCargos(p).min(p.getCargosPendientes());
            if (monto.signum() < 0 || monto.compareTo(maximo) > 0) {
                throw ErrorNegocio.validacion("descuentoCargos",
                        "El descuento de cargos va de 0.00 a " + CalculoPlanilla.dinero(maximo).toPlainString());
            }
            p.setDescuentoCargos(monto);
            p.setDescuentoCargosFijado(true);
        }
        calculo.totales(p);
        exigirNetoPositivo(p);
        return vista(periodos.saveAndFlush(p));
    }

    private static DetallePeriodo.Concepto validar(UUID periodoId, Concepto c, DetallePeriodo.Concepto actual) {
        String tipo = c.tipo() == null ? "" : c.tipo().trim().toUpperCase();
        if (!DetallePeriodo.Concepto.BONO.equals(tipo) && !DetallePeriodo.Concepto.DESCUENTO.equals(tipo)) {
            throw ErrorNegocio.validacion("tipo", "El concepto es BONO o DESCUENTO");
        }
        if (c.descripcion() == null || c.descripcion().isBlank()) {
            throw ErrorNegocio.validacion("descripcion", "Indique la descripción del concepto");
        }
        if (c.monto() == null || c.monto().signum() <= 0) {
            throw ErrorNegocio.validacion("monto", "El monto debe ser mayor que cero");
        }
        if (actual == null) {
            return new DetallePeriodo.Concepto(periodoId, tipo, c.descripcion().trim(), CalculoPlanilla.dinero(c.monto()));
        }
        actual.editar(tipo, c.descripcion().trim(), CalculoPlanilla.dinero(c.monto()));
        return actual;
    }

    @Transactional
    public PeriodoVista agregarConcepto(UUID id, Concepto c) {
        PeriodoPago p = bloquear(id);
        exigirBorrador(p);
        conceptos.saveAndFlush(validar(p.getId(), c, null));
        calculo.totales(p);
        exigirNetoPositivo(p);
        return vista(periodos.saveAndFlush(p));
    }

    private DetallePeriodo.Concepto concepto(PeriodoPago p, UUID conceptoId) {
        return conceptos.findById(conceptoId).filter(x -> x.getPeriodoId().equals(p.getId()))
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Concepto no encontrado"));
    }

    @Transactional
    public PeriodoVista editarConcepto(UUID id, UUID conceptoId, Concepto c) {
        PeriodoPago p = bloquear(id);
        exigirBorrador(p);
        conceptos.saveAndFlush(validar(p.getId(), c, concepto(p, conceptoId)));
        calculo.totales(p);
        exigirNetoPositivo(p);
        return vista(periodos.saveAndFlush(p));
    }

    @Transactional
    public PeriodoVista quitarConcepto(UUID id, UUID conceptoId) {
        PeriodoPago p = bloquear(id);
        exigirBorrador(p);
        conceptos.delete(concepto(p, conceptoId));
        conceptos.flush();
        calculo.totales(p);
        exigirNetoPositivo(p);
        return vista(periodos.saveAndFlush(p));
    }

    // ---------- Confirmación y anulación ----------

    /**
     * Confirma un periodo bloqueado en BORRADOR: exige la asistencia completa y vigente, descuenta los cargos (FIFO),
     * decide lo no cubierto en una liquidación y cierra la asistencia. Con neto 0.00 queda PAGADO.
     */
    void confirmar(PeriodoPago p, Boolean condonar, String motivo) {
        exigirBorrador(p);
        Empleado e = empleado(p.getEmpleadoId());
        List<DetallePeriodo.Dia> actual = calculo.fotografia(p, e);
        List<LocalDate> sinMarcar = actual.stream().filter(d -> d.getMarca() == null)
                .map(DetallePeriodo.Dia::getFecha).toList();
        if (!sinMarcar.isEmpty()) {
            throw ErrorNegocio.regla("ASISTENCIA_INCOMPLETA", "Faltan marcar " + sinMarcar.size()
                    + " día(s) del periodo de " + e.nombreCompleto() + ": " + sinMarcar).con("dias", sinMarcar);
        }
        List<DetallePeriodo.Dia> calculado = dias.findByPeriodoIdOrderByFechaAsc(p.getId());
        if (!mismaAsistencia(actual, calculado)) {
            throw ErrorNegocio.regla("PERIODO_DESACTUALIZADO",
                    "La asistencia o las tarifas cambiaron después del cálculo: recalcule el periodo");
        }
        if (calculo.pagosACuentaCambiaron(p)) {
            throw ErrorNegocio.regla("PERIODO_DESACTUALIZADO",
                    "Los pagos a cuenta de la caja cambiaron después del cálculo: recalcule el periodo");
        }
        exigirNetoPositivo(p);
        List<Cargo> pendientes = cargos.pendientesBloqueados(p.getEmpleadoId());
        BigDecimal disponible = pendientes.stream().map(Cargo::getSaldo).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (disponible.compareTo(p.getDescuentoCargos()) < 0) {
            throw ErrorNegocio.regla("PERIODO_DESACTUALIZADO", "Los cargos pendientes ("
                    + disponible.toPlainString() + ") ya no cubren el descuento de "
                    + p.getDescuentoCargos().toPlainString() + ": recalcule el periodo");
        }
        BigDecimal resto = p.getDescuentoCargos();
        for (Cargo c : pendientes) {
            if (resto.signum() <= 0) break;
            BigDecimal parte = c.getSaldo().min(resto);
            c.descontar(parte);
            descuentos.save(new DetallePeriodo.DescuentoCargo(p.getId(), c.getId(), parte));
            resto = resto.subtract(parte);
        }
        BigDecimal noCubierto = disponible.subtract(p.getDescuentoCargos());
        if (p.liquidacion() && noCubierto.signum() > 0) {
            if (condonar == null) {
                throw ErrorNegocio.validacion("condonarNoCubierto", "Quedan " + noCubierto.toPlainString()
                        + " de cargos sin cubrir: indique si se condonan o quedan pendientes");
            }
            if (condonar) {
                if (motivo == null || motivo.isBlank()) {
                    throw ErrorNegocio.validacion("motivoCondonacion", "Indique el motivo de la condonación");
                }
                pendientes.stream().filter(Cargo::pendiente).forEach(c -> c.condonar(motivo.trim()));
            }
            p.condonacion(condonar, condonar ? motivo.trim() : null);
        }
        p.setCargosPendientes(CalculoPlanilla.dinero(disponible));
        asistencias.cerrar(p.getEmpleadoId(), p.getId(), p.getDesde(), p.getHasta());
        p.confirmar(UsuarioActual.id().orElse(null));
        if (p.getNeto().signum() == 0) {
            p.setEstado(PeriodoPago.PAGADO);
        }
    }

    private static boolean mismaAsistencia(List<DetallePeriodo.Dia> a, List<DetallePeriodo.Dia> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) {
            DetallePeriodo.Dia x = a.get(i);
            DetallePeriodo.Dia y = b.get(i);
            if (!x.getFecha().equals(y.getFecha()) || !Objects.equals(x.getMarca(), y.getMarca())
                    || x.getHorasExtra().compareTo(y.getHorasExtra()) != 0
                    || x.getImporte().compareTo(y.getImporte()) != 0) {
                return false;
            }
        }
        return true;
    }

    @Transactional
    public PeriodoVista confirmar(UUID id, Boolean condonar, String motivo) {
        PeriodoPago p = bloquear(id);
        confirmar(p, condonar, motivo);
        return vista(periodos.saveAndFlush(p));
    }

    @Transactional
    public PeriodoVista anular(UUID id, String motivo) {
        if (motivo == null || motivo.isBlank()) {
            throw ErrorNegocio.validacion("motivo", "El motivo de anulación es obligatorio");
        }
        PeriodoPago p = bloquear(id);
        if (PeriodoPago.ANULADO.equals(p.getEstado())) {
            throw ErrorNegocio.conflicto("El periodo ya está anulado");
        }
        if (pagos.findByPeriodoIdOrderByCreadoEnAsc(p.getId()).stream().anyMatch(PagoPlanilla::vigente)) {
            throw ErrorNegocio.conflicto("El periodo tiene un pago vigente: anule primero el pago");
        }
        if (!p.borrador()) {
            if (p.liquidacion() && Boolean.TRUE.equals(p.getCondonarNoCubierto())) {
                cargos.findByEmpleadoIdOrderByFechaAscCreadoEnAsc(p.getEmpleadoId()).stream()
                        .filter(c -> Cargo.CONDONADO.equals(c.getEstado())).forEach(Cargo::revertirCondonacion);
            }
            List<DetallePeriodo.DescuentoCargo> aplicados = descuentos.findByPeriodoIdAndVigenteTrue(p.getId());
            Map<UUID, Cargo> porId = cargos.findAllById(aplicados.stream()
                    .map(DetallePeriodo.DescuentoCargo::getCargoId).toList()).stream()
                    .collect(Collectors.toMap(Cargo::getId, Function.identity()));
            for (DetallePeriodo.DescuentoCargo d : aplicados) {
                porId.get(d.getCargoId()).restituir(d.getMonto());
                d.setVigente(false);
            }
            asistencias.reabrir(p.getId());
        }
        pagosCuenta.findByPeriodoIdAndVigenteTrue(p.getId()).forEach(x -> x.setVigente(false));
        p.anular(motivo.trim());
        return vista(periodos.saveAndFlush(p));
    }
}
