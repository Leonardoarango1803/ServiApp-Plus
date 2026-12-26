package pe.gestion.ventas.servicio;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import pe.gestion.compartido.api.MovimientosCuentas;
import pe.gestion.compartido.api.SedeConsulta;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.persistencia.BloqueoTransaccional;
import pe.gestion.compartido.seguridad.UsuarioActual;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.ventas.datos.ReporteDiario;
import pe.gestion.ventas.datos.ReporteDiarioHistorial;
import pe.gestion.ventas.datos.RepositoriosVentas.DiaReporte;
import pe.gestion.ventas.datos.RepositoriosVentas.HistorialReporteRepositorio;
import pe.gestion.ventas.datos.RepositoriosVentas.ReporteDiarioRepositorio;

/** Reporte diario de ventas por sede y fecha, con cuadre por medio de pago e historial de correcciones. */
@Service
public class ReportesDiariosServicio {

    /** Días máximos del listado de reportes diarios (cambio limitar-rangos-y-ejecuciones). */
    static final int MAX_DIAS_LISTADO = 92;

    public record Pago(String medioPago, BigDecimal monto) {}

    /** {@code descuentos}: total declarado de descuentos del día, informativo (nulo = 0). */
    public record Datos(UUID sedeId, LocalDate fecha, BigDecimal total, List<Pago> pagos, String observaciones,
                        BigDecimal descuentos) {
        public Datos(UUID sedeId, LocalDate fecha, BigDecimal total, List<Pago> pagos, String observaciones) {
            this(sedeId, fecha, total, pagos, observaciones, null);
        }
    }

    public record Cambio(Map<String, Object> datosAnteriores, UUID usuarioId, OffsetDateTime fecha, String origen,
                         UUID sesionId) {}

    public record ReporteVista(UUID id, UUID sedeId, LocalDate fecha, BigDecimal total, Map<String, BigDecimal> pagos,
                               String observaciones, BigDecimal descuentos, List<Cambio> historial) {}

    private final ReporteDiarioRepositorio reportes;
    private final HistorialReporteRepositorio historial;
    private final ModoVentas modo;
    private final SedeConsulta sedes;
    private final ObjectMapper json;
    private final ObjectProvider<MovimientosCuentas> cuentasDinero;

    @PersistenceContext
    private EntityManager em;

    ReportesDiariosServicio(ReporteDiarioRepositorio reportes, HistorialReporteRepositorio historial, ModoVentas modo,
                            SedeConsulta sedes, ObjectMapper json, ObjectProvider<MovimientosCuentas> cuentasDinero) {
        this.cuentasDinero = cuentasDinero;
        this.reportes = reportes;
        this.historial = historial;
        this.modo = modo;
        this.sedes = sedes;
        this.json = json;
    }

    /**
     * Atiende de uno en uno los cambios al reporte de una sede y una fecha, aunque el reporte aún no exista. Se toma
     * antes de leerlo: así cada cambio parte de lo que dejó el anterior.
     */
    private void bloquearDia(UUID sede, LocalDate fecha) {
        BloqueoTransaccional.tomar(em, "REPORTE_DIARIO:" + sede + ":" + fecha);
    }

    private Map<String, BigDecimal> validar(Datos d) {
        if (d.total() == null || d.total().signum() < 0) {
            throw ErrorNegocio.validacion("total", "El total es obligatorio y no puede ser negativo");
        }
        if (d.descuentos() != null && d.descuentos().signum() < 0) {
            throw ErrorNegocio.validacion("descuentos", "Los descuentos del día no pueden ser negativos");
        }
        Map<String, BigDecimal> pagos = new LinkedHashMap<>();
        if (d.pagos() != null) {
            for (Pago p : d.pagos()) {
                if (pagos.containsKey(p.medioPago())) {
                    throw ErrorNegocio.validacion("pagos", "Medio de pago repetido: " + p.medioPago());
                }
                pagos.put(p.medioPago(), p.monto());
            }
        }
        modo.validarPagos(pagos);
        modo.rechazarPlanilla(pagos);
        modo.rechazarEnLinea(pagos, "pagos");
        BigDecimal suma = pagos.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        if (suma.compareTo(d.total()) != 0) {
            BigDecimal diferencia = d.total().subtract(suma);
            throw ErrorNegocio.regla("REPORTE_DESCUADRADO",
                            "El desglose suma " + suma.toPlainString() + " y el total es " + d.total().toPlainString()
                                    + ": diferencia de " + diferencia.abs().toPlainString())
                    .con("diferencia", diferencia)
                    .con("sumaDesglose", suma);
        }
        return pagos;
    }

    @Transactional
    public ReporteVista registrar(Datos d) {
        UUID sede = sedes.resolverParaEscribir(d.sedeId());
        modo.exigirReporte(sede);
        LocalDate fecha = d.fecha() == null ? Fechas.hoy() : d.fecha();
        if (fecha.isAfter(Fechas.hoy())) {
            throw ErrorNegocio.validacion("fecha", "La fecha no puede ser futura");
        }
        Map<String, BigDecimal> pagos = validar(d);
        bloquearDia(sede, fecha);
        reportes.findBySedeIdAndFecha(sede, fecha).ifPresent(r -> {
            throw new ErrorNegocio(org.springframework.http.HttpStatus.CONFLICT, "REPORTE_DUPLICADO",
                    "Ya existe el reporte de la sede para el " + fecha + "; corríjalo en lugar de registrar otro")
                    .con("reporteId", r.getId());
        });
        ReporteDiario r = new ReporteDiario(sede, fecha);
        r.setTotal(d.total());
        r.setObservaciones(d.observaciones());
        r.setDescuentos(descuentos(d));
        r.getPagos().putAll(pagos);
        return vista(sincronizar(reportes.saveAndFlush(r)));
    }

    private static BigDecimal descuentos(Datos d) {
        return d.descuentos() == null ? BigDecimal.ZERO : d.descuentos().setScale(2, java.math.RoundingMode.HALF_UP);
    }

    /** Deja el aporte del reporte a las cuentas de dinero igual a sus montos vigentes (módulo FINANZAS). */
    private ReporteDiario sincronizar(ReporteDiario r) {
        MovimientosCuentas finanzas = cuentasDinero.getIfAvailable();
        if (finanzas != null) {
            finanzas.sincronizarReporte(r.getId(), r.getSedeId(), r.getFecha(), new LinkedHashMap<>(r.getPagos()));
        }
        return r;
    }

    /** Corrige un reporte existente guardando la versión anterior en el historial. */
    @Transactional
    public ReporteVista corregir(UUID id, Datos d) {
        DiaReporte dia = reportes.diaDe(id).orElseThrow(() -> ErrorNegocio.noEncontrado("Reporte no encontrado"));
        sedes.resolver(dia.sedeId());
        bloquearDia(dia.sedeId(), dia.fecha());
        ReporteDiario r = reportes.findById(id).orElseThrow(() -> ErrorNegocio.noEncontrado("Reporte no encontrado"));
        Map<String, BigDecimal> pagos = validar(d);
        Map<String, Object> anterior = new LinkedHashMap<>();
        anterior.put("total", r.getTotal());
        anterior.put("pagos", new LinkedHashMap<>(r.getPagos()));
        anterior.put("observaciones", r.getObservaciones());
        anterior.put("descuentos", r.getDescuentos());
        try {
            historial.save(new ReporteDiarioHistorial(r.getId(), json.writeValueAsString(anterior),
                    UsuarioActual.id().orElse(null)));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
        // Los consumos del personal (medio de planilla) no se declaran: se conservan al corregir.
        Map<String, BigDecimal> consumos = new LinkedHashMap<>();
        r.getPagos().forEach((medio, monto) -> {
            if (modo.esPlanilla(medio)) consumos.put(medio, monto);
        });
        BigDecimal sumaConsumos = consumos.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        r.setTotal(d.total().add(sumaConsumos));
        r.setObservaciones(d.observaciones());
        r.setDescuentos(descuentos(d));
        r.getPagos().clear();
        r.getPagos().putAll(pagos);
        r.getPagos().putAll(consumos);
        return vista(sincronizar(reportes.saveAndFlush(r)));
    }

    /**
     * Suma al reporte del día los montos de un cierre de caja, creándolo si no existe. El estado anterior queda en el
     * historial con la sesión de origen.
     */
    @Transactional
    public ReporteVista aportarCierre(UUID sedeId, LocalDate fecha, Map<String, BigDecimal> montos, UUID sesionId) {
        UUID sede = sedes.resolverParaEscribir(sedeId);
        Map<String, BigDecimal> aporte = new LinkedHashMap<>(montos);
        modo.validarPagos(aporte);
        modo.rechazarPlanilla(aporte);
        modo.rechazarEnLinea(aporte, "pagos");
        bloquearDia(sede, fecha);
        ReporteDiario r = reportes.findBySedeIdAndFecha(sede, fecha).orElse(null);
        Map<String, Object> anterior = new LinkedHashMap<>();
        if (r == null) {
            r = new ReporteDiario(sede, fecha);
            r.setTotal(BigDecimal.ZERO);
            r.setObservaciones("Generado por cierre de caja");
            anterior.put("total", BigDecimal.ZERO);
            anterior.put("pagos", Map.of());
        } else {
            anterior.put("total", r.getTotal());
            anterior.put("pagos", new LinkedHashMap<>(r.getPagos()));
            anterior.put("observaciones", r.getObservaciones());
        }
        BigDecimal suma = aporte.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        ReporteDiario destino = r;
        aporte.forEach((medio, monto) -> destino.getPagos().merge(medio, monto, BigDecimal::add));
        r.setTotal(r.getTotal().add(suma));
        r = sincronizar(reportes.saveAndFlush(r));
        try {
            historial.save(new ReporteDiarioHistorial(r.getId(), json.writeValueAsString(anterior),
                    UsuarioActual.id().orElse(null), sesionId));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
        return vista(r);
    }

    /**
     * Suma (o resta, con monto negativo) un consumo del personal al reporte de la fecha en el medio de planilla,
     * creando el reporte si no existe. El estado anterior queda en el historial con origen CONSUMO.
     */
    @Transactional
    public void aportarConsumo(UUID sede, LocalDate fecha, String medio, BigDecimal monto) {
        bloquearDia(sede, fecha);
        ReporteDiario r = reportes.findBySedeIdAndFecha(sede, fecha).orElse(null);
        Map<String, Object> anterior = new LinkedHashMap<>();
        if (r == null) {
            r = new ReporteDiario(sede, fecha);
            r.setTotal(BigDecimal.ZERO);
            r.setObservaciones("Generado por consumo del personal");
            anterior.put("total", BigDecimal.ZERO);
            anterior.put("pagos", Map.of());
        } else {
            anterior.put("total", r.getTotal());
            anterior.put("pagos", new LinkedHashMap<>(r.getPagos()));
            anterior.put("observaciones", r.getObservaciones());
        }
        r.getPagos().merge(medio, monto, BigDecimal::add);
        r.setTotal(r.getTotal().add(monto));
        r = reportes.saveAndFlush(r);
        try {
            historial.save(ReporteDiarioHistorial.deConsumo(r.getId(), json.writeValueAsString(anterior),
                    UsuarioActual.id().orElse(null)));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    @Transactional(readOnly = true)
    public ReporteVista consultar(UUID id) {
        // Un reporte de otra sede responde como si no existiera (cambio completar-filtros-por-sede).
        return vista(reportes.findById(id).filter(r -> sedes.visible(r.getSedeId()))
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Reporte no encontrado")));
    }

    @Transactional(readOnly = true)
    public List<ReporteVista> listar(LocalDate desde, LocalDate hasta, UUID sedeId) {
        // Cada reporte se arma con su desglose: el listado abarca hasta un trimestre.
        if (desde == null || hasta == null || hasta.isBefore(desde)) {
            throw ErrorNegocio.validacion("hasta", "Indique un rango de fechas válido");
        }
        if (java.time.temporal.ChronoUnit.DAYS.between(desde, hasta) + 1 > MAX_DIAS_LISTADO) {
            throw ErrorNegocio.validacion("hasta", "El listado abarca hasta " + MAX_DIAS_LISTADO + " días");
        }
        java.util.Optional<java.util.Set<UUID>> visibles = sedes.paraConsulta(sedeId);
        return reportes.findByFechaBetweenOrderByFechaAsc(desde, hasta).stream()
                .filter(r -> visibles.map(v -> v.contains(r.getSedeId())).orElse(true))
                .map(this::vista).toList();
    }

    @SuppressWarnings("unchecked")
    private ReporteVista vista(ReporteDiario r) {
        List<Cambio> cambios = r.getId() == null ? List.of() : historial.findByReporteIdOrderByFechaAsc(r.getId()).stream()
                .map(h -> {
                    try {
                        return new Cambio(json.readValue(h.getDatosAnteriores(), Map.class), h.getUsuarioId(), h.getFecha(),
                                h.getOrigen(), h.getSesionId());
                    } catch (JsonProcessingException e) {
                        throw new IllegalStateException(e);
                    }
                }).toList();
        return new ReporteVista(r.getId(), r.getSedeId(), r.getFecha(), r.getTotal(), new LinkedHashMap<>(r.getPagos()),
                r.getObservaciones(), r.getDescuentos(), cambios);
    }
}
