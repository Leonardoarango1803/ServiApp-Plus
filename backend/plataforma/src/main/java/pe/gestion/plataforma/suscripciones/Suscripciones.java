package pe.gestion.plataforma.suscripciones;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.persistencia.TransaccionControl;
import pe.gestion.compartido.seguridad.UsuarioActual;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.plataforma.control.Condiciones;
import pe.gestion.plataforma.control.Empresa;
import pe.gestion.plataforma.control.EmpresaModulo;
import pe.gestion.plataforma.control.Implementacion;
import pe.gestion.plataforma.control.PagoSuscripcion;
import pe.gestion.plataforma.control.PeriodoSuscripcion;
import pe.gestion.plataforma.control.Plan;
import pe.gestion.plataforma.control.Repositorios.EmpresaModuloRepositorio;
import pe.gestion.plataforma.control.Repositorios.EmpresaRepositorio;
import pe.gestion.plataforma.control.Repositorios.ParametroGlobalRepositorio;
import pe.gestion.plataforma.control.Repositorios.PlanRepositorio;
import pe.gestion.plataforma.control.RepositoriosBackoffice.ImplementacionRepositorio;
import pe.gestion.plataforma.control.RepositoriosBackoffice.PagoRepositorio;
import pe.gestion.plataforma.control.RepositoriosBackoffice.PeriodoRepositorio;
import pe.gestion.plataforma.control.RepositoriosBackoffice.SuscripcionRepositorio;
import pe.gestion.plataforma.control.Suscripcion;
import pe.gestion.plataforma.empresas.EstadoEmpresas;
import pe.gestion.plataforma.empresas.HistorialEmpresas;
import pe.gestion.plataforma.modulos.ContratacionCambiada;

/**
 * Suscripción de las empresas: períodos con condiciones copiadas, pagos manuales, gracia y vencimiento.
 * Todo lo que depende del período vigente se recalcula en {@link #aplicar(UUID)}.
 */
@Service
public class Suscripciones {

    public static final String MENSUAL = "MENSUAL";
    public static final String ANUAL = "ANUAL";
    public static final Set<String> MEDIOS = Set.of("TRANSFERENCIA", "YAPE", "PLIN", "EFECTIVO", "TARJETA", "OTRO");
    public static final String DIAS_GRACIA = "DIAS_GRACIA";
    public static final int MAX_EXTENSION = 60;

    public record SolicitudPago(LocalDate fecha, BigDecimal monto, String medio, String referencia,
                                String observacion, String plan, String ciclo, Integer periodos) {}

    public record PagoVista(UUID id, UUID empresaId, LocalDate fecha, BigDecimal monto, BigDecimal esperado,
                            BigDecimal diferencia, String medio, String referencia, String observacion, String plan,
                            String ciclo, int periodos, LocalDate desde, LocalDate hasta, UUID operadorId,
                            boolean anulado, String motivoAnulacion) {}

    public record PagoEmpresaVista(LocalDate fecha, BigDecimal monto, String medio, String plan, String ciclo,
                                   int periodos, LocalDate desde, LocalDate hasta) {}

    public record SuscripcionVista(String plan, String planNombre, boolean prueba, String ciclo, BigDecimal precio,
                                   LocalDate inicio, LocalDate fin, boolean enGracia, LocalDate graciaHasta,
                                   long diasRestantes, String estado, Condiciones condiciones) {}

    public record SuscripcionEmpresa(String plan, String planNombre, boolean prueba, String ciclo, BigDecimal precio,
                                     LocalDate fin, long diasRestantes, boolean enGracia, LocalDate graciaHasta,
                                     String estado, List<PagoEmpresaVista> pagos) {}

    public record Cobrado(List<PagoVista> pagos, BigDecimal total) {}

    private final EmpresaRepositorio empresas;
    private final PlanRepositorio planes;
    private final PeriodoRepositorio periodos;
    private final SuscripcionRepositorio suscripciones;
    private final PagoRepositorio pagos;
    private final EmpresaModuloRepositorio contrataciones;
    private final ImplementacionRepositorio implementaciones;
    private final ParametroGlobalRepositorio globales;
    private final EstadoEmpresas estados;
    private final HistorialEmpresas historial;
    private final ApplicationEventPublisher eventos;

    Suscripciones(EmpresaRepositorio empresas, PlanRepositorio planes, PeriodoRepositorio periodos,
                  SuscripcionRepositorio suscripciones, PagoRepositorio pagos,
                  EmpresaModuloRepositorio contrataciones, ImplementacionRepositorio implementaciones,
                  ParametroGlobalRepositorio globales, EstadoEmpresas estados, HistorialEmpresas historial,
                  ApplicationEventPublisher eventos) {
        this.empresas = empresas;
        this.planes = planes;
        this.periodos = periodos;
        this.suscripciones = suscripciones;
        this.pagos = pagos;
        this.contrataciones = contrataciones;
        this.implementaciones = implementaciones;
        this.globales = globales;
        this.estados = estados;
        this.historial = historial;
        this.eventos = eventos;
    }

    // ---------- Consultas de apoyo ----------

    private Empresa empresa(UUID id) {
        return empresas.findById(id).orElseThrow(() -> ErrorNegocio.noEncontrado("Empresa no encontrada"));
    }

    private Plan plan(UUID id) {
        return planes.findById(id).orElseThrow();
    }

    /** Días de gracia de los planes pagados: parámetro global, de 0 a 30. */
    public int diasGracia() {
        return globales.findById(DIAS_GRACIA).map(g -> {
            try {
                return Math.max(0, Math.min(30, Integer.parseInt(g.getValor().trim())));
            } catch (NumberFormatException e) {
                return 7;
            }
        }).orElse(7);
    }

    private Suscripcion exigirSuscripcion(UUID empresaId) {
        return suscripciones.findById(empresaId).orElseThrow(() -> new ErrorNegocio(HttpStatus.CONFLICT,
                "SIN_SUSCRIPCION", "La empresa aún no está activada"));
    }

    private static LocalDate hastaDe(LocalDate desde, String ciclo, int cantidad) {
        return (ANUAL.equals(ciclo) ? desde.plusYears(cantidad) : desde.plusMonths(cantidad)).minusDays(1);
    }

    /** Fecha límite para operar: el fin del período, más la gracia si el plan es pagado. */
    private LocalDate limite(Suscripcion s, boolean prueba) {
        return prueba ? s.getFin() : s.getFin().plusDays(diasGracia());
    }

    /** Último día en que la empresa pudo operar: el fin del período, más la gracia si el plan es pagado. */
    @TransaccionControl(readOnly = true)
    public java.util.Optional<LocalDate> limiteOperacion(UUID empresaId) {
        return suscripciones.findById(empresaId).map(s -> limite(s, plan(s.getPlanId()).isEsPrueba()));
    }

    // ---------- Período vigente ----------

    /** Recalcula la foto de la suscripción, el plan, el vencimiento, los módulos y el estado de la empresa. */
    @TransaccionControl
    public void aplicar(UUID empresaId) {
        aplicar(empresaId, "SUSCRIPCION");
    }

    private void aplicar(UUID empresaId, String motivo) {
        Empresa e = empresa(empresaId);
        List<PeriodoSuscripcion> lista = periodos.vigentesDe(empresaId);
        if (lista.isEmpty()) {
            return;
        }
        LocalDate hoy = Fechas.hoy();
        PeriodoSuscripcion vigente = lista.get(0);
        for (PeriodoSuscripcion p : lista) {
            if (!p.getDesde().isAfter(hoy)) vigente = p;
        }
        LocalDate desdeVigente = vigente.getDesde();
        LocalDate fin = lista.stream().filter(p -> !p.getDesde().isBefore(desdeVigente))
                .map(PeriodoSuscripcion::getHasta).max(Comparator.naturalOrder()).orElse(vigente.getHasta());

        Suscripcion s = suscripciones.findById(empresaId).orElseGet(() -> new Suscripcion(empresaId));
        boolean nueva = s.getPeriodoId() == null;
        List<String> modulosAntes = nueva ? null : s.getCondiciones().modulos();
        s.tomar(vigente, fin);
        suscripciones.save(s);

        e.setPlanId(vigente.getPlanId());
        e.setVenceEn(fin);
        if (!nueva && !vigente.getCondiciones().modulos().equals(modulosAntes)) {
            sincronizarModulos(empresaId, vigente.getCondiciones().modulos());
        }

        if (e.getEstado() == Empresa.Estado.ACTIVA || e.getEstado() == Empresa.Estado.VENCIDA) {
            boolean prueba = plan(vigente.getPlanId()).isEsPrueba();
            Empresa.Estado nuevo = hoy.isAfter(limite(s, prueba)) ? Empresa.Estado.VENCIDA : Empresa.Estado.ACTIVA;
            if (nuevo != e.getEstado()) {
                historial.registrar(empresaId, HistorialEmpresas.ESTADO, HistorialEmpresas.detalle(
                        "de", e.getEstado(), "a", nuevo, "motivo", motivo, "fin", fin,
                        "graciaHasta", prueba ? null : fin.plusDays(diasGracia())));
                e.setEstado(nuevo);
            }
        }
        estados.invalidar(empresaId);
    }

    /** Proyecta los módulos de las condiciones como contrataciones de origen PLAN. */
    private void sincronizarModulos(UUID empresaId, List<String> modulos) {
        LocalDate hoy = Fechas.hoy();
        Map<String, EmpresaModulo> actuales = new HashMap<>();
        contrataciones.findByEmpresaId(empresaId).forEach(m -> actuales.put(m.getModulo(), m));
        for (EmpresaModulo m : actuales.values()) {
            if (EmpresaModulo.ORIGEN_PLAN.equals(m.getOrigen()) && !modulos.contains(m.getModulo())) {
                contrataciones.delete(m);
            }
        }
        for (String modulo : modulos) {
            EmpresaModulo existente = actuales.get(modulo);
            if (existente == null) {
                contrataciones.save(new EmpresaModulo(empresaId, modulo, EmpresaModulo.ORIGEN_PLAN, hoy, null));
            } else {
                existente.setOrigen(EmpresaModulo.ORIGEN_PLAN);
                existente.setFin(null);
            }
        }
        eventos.publishEvent(new ContratacionCambiada(empresaId));
    }

    /** Primer período al activar la empresa: la prueba o un mes del plan pagado con que se registró. */
    @TransaccionControl
    public void activar(UUID empresaId) {
        if (suscripciones.existsById(empresaId)) {
            return;
        }
        Empresa e = empresa(empresaId);
        Plan plan = plan(e.getPlanId());
        LocalDate hoy = Fechas.hoy();
        PeriodoSuscripcion p = plan.isEsPrueba()
                ? new PeriodoSuscripcion(empresaId, plan, MENSUAL, BigDecimal.ZERO, hoy,
                        hoy.plusDays(plan.getDuracionDias() == null ? 30 : plan.getDuracionDias()),
                        PeriodoSuscripcion.PRUEBA)
                : new PeriodoSuscripcion(empresaId, plan, MENSUAL, plan.getPrecio(), hoy, hastaDe(hoy, MENSUAL, 1),
                        PeriodoSuscripcion.ASIGNACION);
        periodos.save(p);
        if (!implementaciones.existsById(empresaId)) {
            implementaciones.save(new Implementacion(empresaId));
        }
        aplicar(empresaId, "ACTIVACION");
    }

    // ---------- Pagos ----------

    @TransaccionControl
    public PagoVista registrarPago(UUID empresaId, SolicitudPago s) {
        LocalDate hoy = Fechas.hoy();
        if (s.fecha() == null || s.fecha().isAfter(hoy)) {
            throw ErrorNegocio.validacion("fecha", "La fecha del pago es obligatoria y no puede ser futura");
        }
        if (s.monto() == null || s.monto().signum() <= 0) {
            throw ErrorNegocio.validacion("monto", "El monto debe ser mayor que cero");
        }
        if (s.medio() == null || !MEDIOS.contains(s.medio())) {
            throw ErrorNegocio.validacion("medio", "Medio no válido: use TRANSFERENCIA, YAPE, PLIN, EFECTIVO, TARJETA u OTRO");
        }
        String ciclo = s.ciclo() == null ? MENSUAL : s.ciclo();
        if (!MENSUAL.equals(ciclo) && !ANUAL.equals(ciclo)) {
            throw ErrorNegocio.validacion("ciclo", "El ciclo debe ser MENSUAL o ANUAL");
        }
        int cantidad = s.periodos() == null ? 1 : s.periodos();
        if (cantidad < 1 || cantidad > 12) {
            throw ErrorNegocio.validacion("periodos", "La cantidad de períodos va de 1 a 12");
        }
        if (s.referencia() != null && s.referencia().length() > 120) {
            throw ErrorNegocio.validacion("referencia", "La referencia admite hasta 120 caracteres");
        }
        if (s.observacion() != null && s.observacion().length() > 500) {
            throw ErrorNegocio.validacion("observacion", "La observación admite hasta 500 caracteres");
        }
        Empresa e = empresa(empresaId);
        exigirNoDadaDeBaja(e);
        Suscripcion actual = exigirSuscripcion(empresaId);
        Plan plan = planPagable(s.plan(), e);
        BigDecimal precio = plan.precioDe(ciclo);
        if (precio == null) {
            throw ErrorNegocio.validacion("ciclo", "El plan " + plan.getCodigo() + " no tiene precio anual");
        }
        BigDecimal esperado = precio.multiply(BigDecimal.valueOf(cantidad)).setScale(2, RoundingMode.HALF_UP);
        BigDecimal monto = s.monto().setScale(2, RoundingMode.HALF_UP);
        String observacion = s.observacion() == null || s.observacion().isBlank() ? null : s.observacion().trim();
        if (monto.compareTo(esperado) != 0 && observacion == null) {
            throw ErrorNegocio.validacion("observacion",
                    "El monto esperado es " + esperado.toPlainString() + "; indique una observación para la diferencia")
                    .con("esperado", esperado);
        }
        boolean enPrueba = plan(actual.getPlanId()).isEsPrueba();
        LocalDate desde = enPrueba || e.getEstado() == Empresa.Estado.VENCIDA ? s.fecha() : actual.getFin().plusDays(1);
        LocalDate hasta = hastaDe(desde, ciclo, cantidad);
        UUID planAntes = e.getPlanId();

        PagoSuscripcion pago = pagos.save(new PagoSuscripcion(empresaId, s.fecha(), monto, esperado, s.medio(),
                s.referencia(), observacion, plan.getId(), ciclo, cantidad, desde, hasta,
                UsuarioActual.id().orElse(null)));
        PeriodoSuscripcion periodo = new PeriodoSuscripcion(empresaId, plan, ciclo, precio, desde, hasta,
                PeriodoSuscripcion.PAGO);
        periodo.setPagoId(pago.getId());
        periodos.save(periodo);
        historial.registrar(empresaId, HistorialEmpresas.PAGO, HistorialEmpresas.detalle("pagoId", pago.getId(),
                "monto", monto, "medio", s.medio(), "plan", plan.getCodigo(), "ciclo", ciclo, "periodos", cantidad,
                "desde", desde, "hasta", hasta));
        aplicar(empresaId, "PAGO");
        if (!planAntes.equals(empresa(empresaId).getPlanId())) {
            historial.registrar(empresaId, HistorialEmpresas.PLAN, HistorialEmpresas.detalle(
                    "de", plan(planAntes).getCodigo(), "a", plan.getCodigo(), "motivo", "PAGO"));
        }
        return vista(pago);
    }

    /** Una empresa dada de baja (o eliminada) no recibe pagos ni cambios de plan: primero se revierte la baja. */
    private static void exigirNoDadaDeBaja(Empresa e) {
        if (e.getEstado() == Empresa.Estado.DADA_DE_BAJA || e.getEstado() == Empresa.Estado.ELIMINADA) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "EMPRESA_DADA_DE_BAJA",
                    "La empresa está dada de baja: revierta la baja antes de registrar pagos o cambiar el plan");
        }
    }

    /** Un plan pagado que se puede cobrar: activo, o desactivado si es el que la empresa ya tiene. */
    private Plan planPagable(String codigo, Empresa e) {
        Plan plan = codigo == null ? null : planes.findByCodigo(codigo).orElse(null);
        if (plan == null) {
            throw ErrorNegocio.validacion("plan", "Plan no válido: " + codigo);
        }
        if (plan.isEsPrueba()) {
            throw ErrorNegocio.validacion("plan", "El plan de prueba no se cobra ni se asigna");
        }
        if (!plan.isActivo() && !plan.getId().equals(e.getPlanId())) {
            throw ErrorNegocio.validacion("plan", "El plan " + codigo + " está desactivado");
        }
        return plan;
    }

    @TransaccionControl
    public PagoVista anularPago(UUID empresaId, UUID pagoId, String motivo) {
        if (motivo == null || motivo.isBlank() || motivo.length() > 300) {
            throw ErrorNegocio.validacion("motivo", "El motivo es obligatorio, de hasta 300 caracteres");
        }
        PagoSuscripcion pago = pagos.findById(pagoId).filter(p -> p.getEmpresaId().equals(empresaId))
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Pago no encontrado"));
        if (pago.isAnulado()) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "PAGO_ANULADO", "El pago ya está anulado");
        }
        PagoSuscripcion ultimo = pagos.findByEmpresaIdOrderByCreadoEnDesc(empresaId).stream()
                .filter(p -> !p.isAnulado()).findFirst().orElseThrow();
        if (!ultimo.getId().equals(pagoId)) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "PAGO_POSTERIOR",
                    "Solo se anula el último pago: primero anule el pago posterior");
        }
        UUID planAntes = empresa(empresaId).getPlanId();
        pago.anular(motivo.trim(), UsuarioActual.id().orElse(null));
        periodos.findByPagoId(pagoId).ifPresent(PeriodoSuscripcion::anular);
        periodos.flush();
        historial.registrar(empresaId, HistorialEmpresas.PAGO_ANULADO, HistorialEmpresas.detalle(
                "pagoId", pagoId, "monto", pago.getMonto(), "motivo", motivo.trim()));
        aplicar(empresaId, "PAGO_ANULADO");
        UUID planDespues = empresa(empresaId).getPlanId();
        if (!planAntes.equals(planDespues)) {
            historial.registrar(empresaId, HistorialEmpresas.PLAN, HistorialEmpresas.detalle(
                    "de", plan(planAntes).getCodigo(), "a", plan(planDespues).getCodigo(), "motivo", "PAGO_ANULADO"));
        }
        return vista(pago);
    }

    // ---------- Plan sin pago y extensión de prueba ----------

    /** Cambia el plan del período vigente sin cambiar su fin; una empresa vencida necesita un pago. */
    @TransaccionControl
    public void asignarPlan(UUID empresaId, String codigo) {
        Empresa e = empresa(empresaId);
        exigirNoDadaDeBaja(e);
        if (e.getEstado() == Empresa.Estado.VENCIDA) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "REQUIERE_PAGO",
                    "La empresa está vencida: registre un pago para reactivarla");
        }
        if (e.getEstado() != Empresa.Estado.ACTIVA && e.getEstado() != Empresa.Estado.SUSPENDIDA) {
            throw ErrorNegocio.conflicto("La empresa no está activa");
        }
        Suscripcion actual = exigirSuscripcion(empresaId);
        Plan plan = planPagable(codigo, e);
        Plan antes = plan(e.getPlanId());
        String ciclo = antes.isEsPrueba() || plan.precioDe(actual.getCiclo()) == null ? MENSUAL : actual.getCiclo();
        LocalDate hoy = Fechas.hoy();
        LocalDate hasta = actual.getFin().isBefore(hoy) ? hoy : actual.getFin();
        periodos.save(new PeriodoSuscripcion(empresaId, plan, ciclo, plan.precioDe(ciclo), hoy, hasta,
                PeriodoSuscripcion.ASIGNACION));
        periodos.flush();
        aplicar(empresaId, "ASIGNACION");
        historial.registrar(empresaId, HistorialEmpresas.PLAN, HistorialEmpresas.detalle(
                "de", antes.getCodigo(), "a", plan.getCodigo(), "motivo", "ASIGNACION"));
    }

    @TransaccionControl
    public void extenderPrueba(UUID empresaId, Integer dias, String motivo) {
        if (dias == null || dias < 1 || dias > 30) {
            throw ErrorNegocio.validacion("dias", "La extensión va de 1 a 30 días");
        }
        if (motivo == null || motivo.isBlank() || motivo.length() > 300) {
            throw ErrorNegocio.validacion("motivo", "El motivo es obligatorio, de hasta 300 caracteres");
        }
        Empresa e = empresa(empresaId);
        Suscripcion actual = exigirSuscripcion(empresaId);
        Plan plan = plan(actual.getPlanId());
        if (!plan.isEsPrueba()) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "NO_ESTA_EN_PRUEBA", "La empresa no está en prueba");
        }
        if (e.getEstado() != Empresa.Estado.ACTIVA && e.getEstado() != Empresa.Estado.VENCIDA) {
            throw ErrorNegocio.conflicto("Solo se extiende la prueba de una empresa activa o vencida");
        }
        long usados = periodos.diasExtendidos(empresaId);
        if (usados + dias > MAX_EXTENSION) {
            long disponibles = Math.max(0, MAX_EXTENSION - usados);
            throw ErrorNegocio.regla("EXTENSION_EXCEDIDA",
                    "La prueba solo puede extenderse " + disponibles + " días más").con("disponibles", disponibles);
        }
        LocalDate hoy = Fechas.hoy();
        boolean vencida = e.getEstado() == Empresa.Estado.VENCIDA || actual.getFin().isBefore(hoy);
        LocalDate desde = vencida ? hoy : actual.getFin().plusDays(1);
        LocalDate hasta = vencida ? hoy.plusDays(dias) : actual.getFin().plusDays(dias);
        PeriodoSuscripcion p = new PeriodoSuscripcion(empresaId, plan, MENSUAL, BigDecimal.ZERO, desde, hasta,
                PeriodoSuscripcion.EXTENSION);
        p.setDias(dias);
        periodos.save(p);
        periodos.flush();
        historial.registrar(empresaId, HistorialEmpresas.PRUEBA_EXTENDIDA, HistorialEmpresas.detalle(
                "dias", dias, "motivo", motivo.trim(), "fin", hasta));
        aplicar(empresaId, "EXTENSION");
    }

    // ---------- Proceso nocturno ----------

    /** Aplica los períodos que empiezan hoy y vence a las empresas fuera de plazo; devuelve las que vencieron. */
    @TransaccionControl
    public int procesar() {
        LocalDate hoy = Fechas.hoy();
        Set<UUID> candidatas = new LinkedHashSet<>(periodos.empresasQueEmpiezan(hoy));
        empresas.vencidasAl(hoy).forEach(e -> candidatas.add(e.getId()));
        int vencidas = 0;
        for (UUID id : candidatas) {
            if (!suscripciones.existsById(id)) continue;
            Empresa.Estado antes = empresa(id).getEstado();
            aplicar(id, "VENCIMIENTO");
            if (antes != Empresa.Estado.VENCIDA && empresa(id).getEstado() == Empresa.Estado.VENCIDA) vencidas++;
        }
        return vencidas;
    }

    // ---------- Vistas ----------

    private PagoVista vista(PagoSuscripcion p) {
        return new PagoVista(p.getId(), p.getEmpresaId(), p.getFecha(), p.getMonto(), p.getEsperado(),
                p.getMonto().subtract(p.getEsperado()), p.getMedio(), p.getReferencia(), p.getObservacion(),
                plan(p.getPlanId()).getCodigo(), p.getCiclo(), p.getPeriodos(), p.getDesde(), p.getHasta(),
                p.getOperadorId(), p.isAnulado(), p.getMotivoAnulacion());
    }

    @TransaccionControl(readOnly = true)
    public Optional<SuscripcionVista> vista(UUID empresaId) {
        return suscripciones.findById(empresaId).map(s -> {
            Plan plan = plan(s.getPlanId());
            LocalDate hoy = Fechas.hoy();
            LocalDate graciaHasta = limite(s, plan.isEsPrueba());
            boolean enGracia = !plan.isEsPrueba() && hoy.isAfter(s.getFin()) && !hoy.isAfter(graciaHasta);
            long dias = Math.max(0, ChronoUnit.DAYS.between(hoy, enGracia ? graciaHasta : s.getFin()));
            return new SuscripcionVista(plan.getCodigo(), plan.getNombre(), plan.isEsPrueba(), s.getCiclo(),
                    s.getPrecio(), s.getInicio(), s.getFin(), enGracia, plan.isEsPrueba() ? null : graciaHasta, dias,
                    empresa(empresaId).getEstado().name(), s.getCondiciones());
        });
    }

    @TransaccionControl(readOnly = true)
    public SuscripcionEmpresa deEmpresa(UUID empresaId) {
        SuscripcionVista v = vista(empresaId).orElseThrow(() -> ErrorNegocio.noEncontrado("La empresa no tiene suscripción"));
        List<PagoEmpresaVista> ultimos = pagos.findByEmpresaIdOrderByCreadoEnDesc(empresaId).stream()
                .filter(p -> !p.isAnulado()).limit(5)
                .map(p -> new PagoEmpresaVista(p.getFecha(), p.getMonto(), p.getMedio(), plan(p.getPlanId()).getCodigo(),
                        p.getCiclo(), p.getPeriodos(), p.getDesde(), p.getHasta()))
                .toList();
        return new SuscripcionEmpresa(v.plan(), v.planNombre(), v.prueba(), v.ciclo(), v.precio(), v.fin(),
                v.diasRestantes(), v.enGracia(), v.graciaHasta(), v.estado(), ultimos);
    }

    @TransaccionControl(readOnly = true)
    public List<PagoVista> pagos(UUID empresaId) {
        empresa(empresaId);
        return pagos.findByEmpresaIdOrderByCreadoEnDesc(empresaId).stream().map(this::vista).toList();
    }

    @TransaccionControl(readOnly = true)
    public Cobrado cobrado(LocalDate desde, LocalDate hasta, String medio, String planCodigo) {
        if (desde == null || hasta == null || hasta.isBefore(desde)) {
            throw ErrorNegocio.validacion("hasta", "Indique un rango de fechas válido");
        }
        UUID planId = null;
        if (planCodigo != null && !planCodigo.isBlank()) {
            planId = planes.findByCodigo(planCodigo)
                    .orElseThrow(() -> ErrorNegocio.validacion("plan", "Plan no válido: " + planCodigo)).getId();
        }
        List<PagoVista> lista = new ArrayList<>(pagos.enRango(desde, hasta, medio, planId).stream()
                .map(this::vista).toList());
        BigDecimal total = lista.stream().filter(p -> !p.anulado()).map(PagoVista::monto)
                .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, RoundingMode.HALF_UP);
        return new Cobrado(lista, total);
    }

    /** Fin del período cubierto y si hay un período posterior al vigente (pagado por adelantado). */
    @TransaccionControl(readOnly = true)
    public Optional<Suscripcion> suscripcion(UUID empresaId) {
        return suscripciones.findById(empresaId);
    }

    @TransaccionControl(readOnly = true)
    public boolean esPrueba(UUID planId) {
        return plan(planId).isEsPrueba();
    }
}
