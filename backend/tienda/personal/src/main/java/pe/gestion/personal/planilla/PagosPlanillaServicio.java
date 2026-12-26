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

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.compartido.api.AccesoModulo;
import pe.gestion.compartido.api.EmpresaActual;
import pe.gestion.compartido.api.PagosPersonalCaja;
import pe.gestion.compartido.api.SedeConsulta;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.persistencia.BloqueoTransaccional;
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

    /** Largo máximo de la clave de idempotencia, como en finanzas. */
    static final int MAX_CLAVE = 100;

    /** Orden de la base de datos: el texto de un UUID ordena igual que PostgreSQL, a diferencia de {@code compareTo}. */
    static final Comparator<UUID> ORDEN_BASE = Comparator.comparing(UUID::toString);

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

    @PersistenceContext
    private EntityManager em;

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
        String k = clave(clave);
        if (k != null) {
            // Primer bloqueo de la operación: un segundo envío con la misma clave espera y encuentra el pago (D4).
            BloqueoTransaccional.tomar(em, "PAGO_PLANILLA:" + k);
            // Antes de este cambio la clave se guardaba sin recortar: se busca también así.
            List<String> formas = clave.equals(k) ? List.of(k) : List.of(k, clave);
            List<PagoPlanilla> previos = formas.stream()
                    .flatMap(f -> pagos.findByIdempotenciaStartingWith(f + ":").stream()
                            .filter(g -> (f + ":" + g.getPeriodoId()).equals(g.getIdempotencia())))
                    .distinct().toList();
            if (!previos.isEmpty()) {
                return repetido(previos, ids, origen);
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
        // Un solo orden para los bloqueos (D5): los periodos por id; luego se confirman todos los borradores por
        // empleado y periodo, lo que bloquea sus cargos; recién después se mueve el dinero, en el orden pedido.
        List<PeriodoPago> lista = ids.stream().sorted(ORDEN_BASE).map(planilla::bloquear).toList();
        for (PeriodoPago p : lista) {
            if (!PeriodoPago.BORRADOR.equals(p.getEstado()) && !PeriodoPago.CONFIRMADO.equals(p.getEstado())) {
                throw ErrorNegocio.conflicto("El periodo del " + p.getDesde() + " al " + p.getHasta() + " está "
                        + p.getEstado() + ": no se puede pagar").con("periodoId", p.getId());
            }
        }
        lista.stream().filter(PeriodoPago::borrador)
                .sorted(Comparator.comparing(PeriodoPago::getEmpleadoId, ORDEN_BASE)
                        .thenComparing(PeriodoPago::getId, ORDEN_BASE))
                .forEach(p -> planilla.confirmar(p, null, null));
        // El dinero se mueve por sede, porque la caja y el fondo se bloquean por sede; dentro de una sede, en el orden
        // pedido. La respuesta conserva el orden pedido.
        List<PeriodoPago> porSede = ids.stream()
                .map(id -> lista.stream().filter(x -> x.getId().equals(id)).findFirst().orElseThrow())
                .sorted(Comparator.comparing(PeriodoPago::getSedeId, ORDEN_BASE)).toList();
        List<PagoPlanilla> registrados = new ArrayList<>();
        for (PeriodoPago p : porSede) {
            if (PeriodoPago.PAGADO.equals(p.getEstado())) {
                continue; // neto 0.00: queda pagado sin mover dinero
            }
            Empleado e = empleado(p.getEmpleadoId());
            PagoPlanilla pago = new PagoPlanilla(p.getId(), origen, p.getNeto(), fecha,
                    PagoPlanilla.EXTERNO.equals(origen) ? d.medio().trim() : null,
                    d.numeroOperacion() == null || d.numeroOperacion().isBlank() ? null : d.numeroOperacion().trim(),
                    PagoPlanilla.CAJA.equals(origen) ? d.cajaId() : null,
                    PagoPlanilla.FONDO.equals(origen) ? d.apartadoId() : null,
                    k == null ? null : k + ":" + p.getId());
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
        registrados.sort(Comparator.comparing(g -> ids.indexOf(g.getPeriodoId())));
        periodos.saveAll(lista);
        pagos.flush();
        periodos.flush();
        return resultado(ids.stream().map(id -> lista.stream().filter(x -> x.getId().equals(id)).findFirst()
                .orElseThrow()).toList(), registrados, false);
    }

    /** La clave sin espacios alrededor, nula si viene vacía; hasta {@value #MAX_CLAVE} caracteres. */
    private static String clave(String clave) {
        String k = clave == null || clave.isBlank() ? null : clave.trim();
        if (k != null && k.length() > MAX_CLAVE) {
            throw ErrorNegocio.validacion("Idempotency-Key",
                    "La clave de idempotencia admite hasta " + MAX_CLAVE + " caracteres");
        }
        return k;
    }

    /**
     * Repetición de un pago ya hecho con la misma clave (D3): el mismo origen y los periodos pagados con ella entre los
     * pedidos. Un periodo pedido sin pago con esa clave vale solo si quedó PAGADO con neto 0.00, que no registra pago.
     * Si no, la clave se usó en otra operación y responde 409. Se revisa primero la sede de cada periodo.
     */
    private ResultadoPago repetido(List<PagoPlanilla> previos, List<UUID> ids, String origen) {
        Map<UUID, PeriodoPago> pagados = new java.util.HashMap<>();
        for (PagoPlanilla g : previos) {
            pagados.computeIfAbsent(g.getPeriodoId(), id -> periodos.findById(id).orElseThrow());
        }
        pagados.values().forEach(p -> accesoSede.escribir(p.getSedeId()));
        boolean mismo = previos.stream().allMatch(g -> origen.equals(g.getOrigen())) && ids.containsAll(pagados.keySet());
        List<PeriodoPago> ps = new ArrayList<>();
        for (UUID id : ids) {
            PeriodoPago p = pagados.get(id);
            if (p == null) {
                p = periodos.findById(id).orElse(null);
                if (p != null) {
                    accesoSede.escribir(p.getSedeId());
                }
                if (p == null || !PeriodoPago.PAGADO.equals(p.getEstado()) || p.getNeto().signum() != 0) {
                    mismo = false;
                }
            }
            if (p != null) {
                ps.add(p);
            }
        }
        if (!mismo) {
            throw ErrorNegocio.conflicto("La clave de idempotencia ya se usó en otra operación");
        }
        return resultado(ps, previos, true);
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
        // Solo el id del periodo, sin cargar el pago: leído antes de esperar el bloqueo, quedaría en memoria un pago
        // vigente aunque otra persona lo anulara mientras tanto, y el dinero volvería dos veces (D1).
        UUID periodoId = pagos.periodoDe(pagoId).orElseThrow(() -> ErrorNegocio.noEncontrado("Pago no encontrado"));
        PeriodoPago p = planilla.bloquear(periodoId);
        PagoPlanilla pago = pagos.findById(pagoId).orElseThrow();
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
