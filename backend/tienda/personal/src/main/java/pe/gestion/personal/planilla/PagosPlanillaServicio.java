package pe.gestion.personal.planilla;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.compartido.api.AccesoModulo;
import pe.gestion.compartido.api.EmpresaActual;
import pe.gestion.compartido.api.PagosPersonalCaja;
import pe.gestion.compartido.api.SedeConsulta;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.personal.datos.Empleado;
import pe.gestion.personal.datos.PagoPlanilla;
import pe.gestion.personal.datos.PeriodoPago;
import pe.gestion.personal.datos.Puesto;
import pe.gestion.personal.datos.RepositoriosPersonal.EmpleadoRepositorio;
import pe.gestion.personal.datos.RepositoriosPersonal.PagoPlanillaRepositorio;
import pe.gestion.personal.datos.RepositoriosPersonal.PeriodoRepositorio;
import pe.gestion.personal.datos.RepositoriosPersonal.PuestoRepositorio;
import pe.gestion.personal.planilla.PlanillaServicio.PagoVista;
import pe.gestion.personal.planilla.PlanillaServicio.PeriodoVista;
import pe.gestion.personal.servicio.AccesoPersonal;

/** Pagos de periodos desde la caja, el fondo de guardado o un medio externo; su anulación; resumen y boleta. */
@Service
public class PagosPlanillaServicio {

    public static final List<String> ORIGENES = List.of(PagoPlanilla.CAJA, PagoPlanilla.FONDO, PagoPlanilla.EXTERNO);

    public record Pago(List<UUID> periodos, String origen, UUID cajaId, UUID apartadoId, String medio,
                       String numeroOperacion, LocalDate fecha) {}

    public record ResultadoPago(List<PagoVista> pagos, List<PeriodoVista> periodos, BigDecimal total,
                                boolean repetido) {}

    public record Resumen(UUID sedeId, LocalDate fecha, int periodos, BigDecimal ingresos, BigDecimal descuentos,
                          BigDecimal neto, BigDecimal pagado, BigDecimal porPagar, List<PeriodoVista> detalle) {}

    public record EmpleadoBoleta(UUID id, String nombres, String apellidos, String tipoDocumento,
                                 String numeroDocumento, String puesto, String regimenLaboral, String sistemaPension,
                                 String afp, String cuspp) {}

    public record Boleta(String ruc, String razonSocial, UUID sedeId, String sede, EmpleadoBoleta empleado,
                         PeriodoVista periodo, PagoVista pago) {}

    private final PlanillaServicio planilla;
    private final PeriodoRepositorio periodos;
    private final PagoPlanillaRepositorio pagos;
    private final EmpleadoRepositorio empleados;
    private final PuestoRepositorio puestos;
    private final ObjectProvider<PagosPersonalCaja> caja;
    private final AccesoModulo acceso;
    private final SedeConsulta sedes;
    private final AccesoPersonal accesoSede;
    private final EmpresaActual empresa;

    PagosPlanillaServicio(PlanillaServicio planilla, PeriodoRepositorio periodos, PagoPlanillaRepositorio pagos,
                          EmpleadoRepositorio empleados, PuestoRepositorio puestos,
                          ObjectProvider<PagosPersonalCaja> caja, AccesoModulo acceso, SedeConsulta sedes,
                          EmpresaActual empresa, AccesoPersonal accesoSede) {
        this.accesoSede = accesoSede;
        this.planilla = planilla;
        this.periodos = periodos;
        this.pagos = pagos;
        this.empleados = empleados;
        this.puestos = puestos;
        this.caja = caja;
        this.acceso = acceso;
        this.sedes = sedes;
        this.empresa = empresa;
    }

    private Empleado empleado(UUID id) {
        return empleados.findById(id).orElseThrow(() -> ErrorNegocio.noEncontrado("Empleado no encontrado"));
    }

    private PagosPersonalCaja cajaDisponible() {
        PagosPersonalCaja c = caja.getIfAvailable();
        if (c == null || !acceso.activo(Modulos.CAJA) || !c.disponible()) {
            throw ErrorNegocio.regla("CAJA_NO_DISPONIBLE",
                    "La caja no está disponible: contrate o active el módulo de caja, o pague por un medio externo");
        }
        return c;
    }

    private static String motivo(Empleado e, PeriodoPago p) {
        return (p.liquidacion() ? "Liquidación de " : "Pago de planilla de ") + e.nombreCompleto() + " del "
                + p.getDesde() + " al " + p.getHasta();
    }

    // ---------- Pago ----------

    @Transactional
    public ResultadoPago pagar(Pago d, String clave) {
        if (d.periodos() == null || d.periodos().isEmpty()) {
            throw ErrorNegocio.validacion("periodos", "Indique los periodos a pagar");
        }
        String origen = d.origen() == null ? "" : d.origen().trim().toUpperCase();
        if (!ORIGENES.contains(origen)) {
            throw ErrorNegocio.validacion("origen", "El origen del pago es CAJA, FONDO o EXTERNO");
        }
        List<UUID> ids = new ArrayList<>(new LinkedHashSet<>(d.periodos()));
        if (clave != null && !clave.isBlank()) {
            List<PagoPlanilla> previos = pagos.findByIdempotenciaStartingWith(clave + ":");
            if (!previos.isEmpty()) {
                List<PeriodoPago> pagados = previos.stream().map(PagoPlanilla::getPeriodoId).distinct()
                        .map(id -> periodos.findById(id).orElseThrow()).toList();
                pagados.forEach(p -> accesoSede.escribir(p.getSedeId()));
                return resultado(pagados, previos, true);
            }
        }
        if (PagoPlanilla.EXTERNO.equals(origen) && (d.medio() == null || d.medio().isBlank())) {
            throw ErrorNegocio.validacion("medio", "Indique el medio del pago externo");
        }
        PagosPersonalCaja c = PagoPlanilla.EXTERNO.equals(origen) ? null : cajaDisponible();
        LocalDate hoy = Fechas.hoy();
        LocalDate fecha = PagoPlanilla.CAJA.equals(origen) || d.fecha() == null ? hoy : d.fecha();
        if (fecha.isAfter(hoy)) {
            throw ErrorNegocio.validacion("fecha", "La fecha del pago no puede ser futura");
        }
        // Bloqueo en orden estable para evitar abrazos mortales entre pagos concurrentes
        List<PeriodoPago> lista = ids.stream().sorted().map(planilla::bloquear).toList();
        List<PagoPlanilla> registrados = new ArrayList<>();
        for (UUID id : ids) {
            PeriodoPago p = lista.stream().filter(x -> x.getId().equals(id)).findFirst().orElseThrow();
            if (!PeriodoPago.BORRADOR.equals(p.getEstado()) && !PeriodoPago.CONFIRMADO.equals(p.getEstado())) {
                throw ErrorNegocio.conflicto("El periodo del " + p.getDesde() + " al " + p.getHasta() + " está "
                        + p.getEstado() + ": no se puede pagar").con("periodoId", p.getId());
            }
            if (p.borrador()) {
                planilla.confirmar(p, null, null);
            }
            if (PeriodoPago.PAGADO.equals(p.getEstado())) {
                continue; // neto 0.00: queda pagado sin mover dinero
            }
            Empleado e = empleado(p.getEmpleadoId());
            PagoPlanilla pago = new PagoPlanilla(p.getId(), origen, p.getNeto(), fecha,
                    PagoPlanilla.EXTERNO.equals(origen) ? d.medio().trim() : null,
                    d.numeroOperacion() == null || d.numeroOperacion().isBlank() ? null : d.numeroOperacion().trim(),
                    PagoPlanilla.CAJA.equals(origen) ? d.cajaId() : null,
                    PagoPlanilla.FONDO.equals(origen) ? d.apartadoId() : null,
                    clave == null || clave.isBlank() ? null : clave + ":" + p.getId());
            if (PagoPlanilla.CAJA.equals(origen)) {
                PagosPersonalCaja.Salida s = c.pagarDesdeCaja(p.getSedeId(), d.cajaId(), e.getId(), p.getNeto(),
                        pago.getId(), motivo(e, p));
                pago.registrado(s.movimientoId(), s.sesionId(), s.apartadoId());
            } else if (PagoPlanilla.FONDO.equals(origen)) {
                PagosPersonalCaja.Salida s = c.pagarDesdeFondo(p.getSedeId(), d.apartadoId(), e.nombreCompleto(),
                        p.getNeto(), fecha, pago.getId(), motivo(e, p));
                pago.registrado(s.movimientoId(), s.sesionId(), s.apartadoId());
            }
            registrados.add(pagos.save(pago));
            p.setEstado(PeriodoPago.PAGADO);
        }
        periodos.saveAll(lista);
        pagos.flush();
        periodos.flush();
        return resultado(ids.stream().map(id -> lista.stream().filter(x -> x.getId().equals(id)).findFirst()
                .orElseThrow()).toList(), registrados, false);
    }

    private ResultadoPago resultado(List<PeriodoPago> ps, List<PagoPlanilla> gs, boolean repetido) {
        Map<UUID, UUID> empleadoDe = ps.stream().collect(Collectors.toMap(PeriodoPago::getId,
                PeriodoPago::getEmpleadoId, (a, b) -> a));
        List<PagoVista> vistas = gs.stream().map(g -> PlanillaServicio.vista(g, empleadoDe.get(g.getPeriodoId())))
                .toList();
        BigDecimal total = gs.stream().map(PagoPlanilla::getMonto).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new ResultadoPago(vistas, ps.stream().map(planilla::vista).toList(), CalculoPlanilla.dinero(total),
                repetido);
    }

    @Transactional
    public PagoVista anular(UUID pagoId, String motivo, UUID cajaId) {
        if (motivo == null || motivo.isBlank()) {
            throw ErrorNegocio.validacion("motivo", "El motivo de anulación es obligatorio");
        }
        PagoPlanilla pago = pagos.findById(pagoId).orElseThrow(() -> ErrorNegocio.noEncontrado("Pago no encontrado"));
        PeriodoPago p = planilla.bloquear(pago.getPeriodoId());
        pago = pagos.findById(pagoId).orElseThrow();
        if (!pago.vigente()) {
            throw ErrorNegocio.conflicto("El pago ya está anulado");
        }
        Empleado e = empleado(p.getEmpleadoId());
        String detalle = "Anulación: " + motivo(e, p) + " (" + motivo.trim() + ")";
        UUID reversion = null;
        if (PagoPlanilla.CAJA.equals(pago.getOrigen())) {
            reversion = cajaDisponible().revertirEnCaja(p.getSedeId(), cajaId, e.getId(), pago.getMonto(),
                    pago.getId(), detalle).movimientoId();
        } else if (PagoPlanilla.FONDO.equals(pago.getOrigen())) {
            reversion = cajaDisponible().revertirEnFondo(p.getSedeId(), pago.getApartadoId(), pago.getMonto(),
                    Fechas.hoy(), pago.getId(), detalle).movimientoId();
        }
        pago.anular(motivo.trim(), reversion);
        p.setEstado(PeriodoPago.CONFIRMADO);
        periodos.saveAndFlush(p);
        return PlanillaServicio.vista(pagos.saveAndFlush(pago), p.getEmpleadoId());
    }

    // ---------- Consultas ----------

    @Transactional(readOnly = true)
    public Resumen resumen(UUID sedeId, LocalDate fecha) {
        UUID sede = sedes.resolver(sedeId);
        LocalDate dia = fecha == null ? Fechas.hoy() : fecha;
        List<PeriodoPago> ps = periodos.deSedeYFecha(sede, dia);
        Map<UUID, List<PagoPlanilla>> porPeriodo = pagos.findByPeriodoIdIn(ps.stream().map(PeriodoPago::getId).toList())
                .stream().filter(PagoPlanilla::vigente).collect(Collectors.groupingBy(PagoPlanilla::getPeriodoId));
        BigDecimal ingresos = BigDecimal.ZERO, descuentos = BigDecimal.ZERO, neto = BigDecimal.ZERO,
                pagado = BigDecimal.ZERO;
        for (PeriodoPago p : ps) {
            ingresos = ingresos.add(p.ingresos());
            descuentos = descuentos.add(p.descuentosSinCargos()).add(p.getDescuentoCargos());
            neto = neto.add(p.getNeto());
            if (PeriodoPago.PAGADO.equals(p.getEstado())) {
                pagado = pagado.add(porPeriodo.getOrDefault(p.getId(), List.of()).stream()
                        .map(PagoPlanilla::getMonto).reduce(BigDecimal.ZERO, BigDecimal::add));
            }
        }
        return new Resumen(sede, dia, ps.size(), CalculoPlanilla.dinero(ingresos), CalculoPlanilla.dinero(descuentos),
                CalculoPlanilla.dinero(neto), CalculoPlanilla.dinero(pagado),
                CalculoPlanilla.dinero(neto.subtract(pagado)),
                ps.stream().sorted(Comparator.comparing(PeriodoPago::getDesde)).map(planilla::vista).toList());
    }

    @Transactional(readOnly = true)
    public List<PagoVista> historial(UUID empleadoId) {
        accesoSede.leer(empleado(empleadoId));
        // Si cambió de sede, solo los pagos de las sedes de quien consulta.
        List<PeriodoPago> ps = periodos.findByEmpleadoIdOrderByDesdeDesc(empleadoId).stream()
                .filter(p -> accesoSede.visible(p.getSedeId())).toList();
        return pagos.findByPeriodoIdIn(ps.stream().map(PeriodoPago::getId).toList()).stream()
                .sorted(Comparator.comparing(PagoPlanilla::getFecha).reversed())
                .map(g -> PlanillaServicio.vista(g, empleadoId)).toList();
    }

    @Transactional(readOnly = true)
    public Boleta boleta(UUID periodoId) {
        PeriodoPago p = planilla.periodo(periodoId);
        Empleado e = empleado(p.getEmpleadoId());
        String puesto = e.getPuestoId() == null ? null
                : puestos.findById(e.getPuestoId()).map(Puesto::getNombre).orElse(null);
        EmpresaActual.Datos emp = empresa.datos();
        PeriodoVista vista = planilla.vista(p);
        PagoVista pago = vista.pagos().stream().filter(x -> PagoPlanilla.VIGENTE.equals(x.estado())).findFirst()
                .orElse(null);
        return new Boleta(emp.ruc(), emp.razonSocial(), p.getSedeId(), sedes.nombre(p.getSedeId()),
                new EmpleadoBoleta(e.getId(), e.getNombres(), e.getApellidos(), e.getTipoDocumento(),
                        e.getNumeroDocumento(), puesto, e.getRegimenLaboral(), e.getSistemaPension(), e.getAfp(),
                        e.getCuspp()),
                vista, pago);
    }
}
