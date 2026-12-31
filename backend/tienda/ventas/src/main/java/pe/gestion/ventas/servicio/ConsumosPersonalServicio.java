package pe.gestion.ventas.servicio;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.compartido.api.CargosPersonal;
import pe.gestion.compartido.api.ListasValores;
import pe.gestion.compartido.api.SedeConsulta;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.ventas.datos.ConsumoPersonal;
import pe.gestion.ventas.datos.RepositoriosVentas.ConsumoPersonalRepositorio;

/** Consumos del personal en modo reporte diario: cargo al empleado y aporte al reporte en el medio de planilla. */
@Service
public class ConsumosPersonalServicio {

    public record Datos(UUID sedeId, LocalDate fecha, UUID empleadoId, BigDecimal monto, String descripcion) {}

    /** {@code superaProximoPago} solo viene al anotar el consumo y cuando es verdadero. */
    public record ConsumoVista(UUID id, UUID sedeId, LocalDate fecha, UUID empleadoId, BigDecimal monto,
                               String descripcion, UUID cargoId, String estado, String motivoAnulacion,
                               Boolean superaProximoPago) {}

    private final ConsumoPersonalRepositorio consumos;
    private final ReportesDiariosServicio reportes;
    private final ModoVentas modo;
    private final PersonalVentas personal;
    private final SedeConsulta sedes;
    private final ListasValores listas;

    ConsumosPersonalServicio(ConsumoPersonalRepositorio consumos, ReportesDiariosServicio reportes, ModoVentas modo,
                             PersonalVentas personal, SedeConsulta sedes, ListasValores listas) {
        this.consumos = consumos;
        this.reportes = reportes;
        this.modo = modo;
        this.personal = personal;
        this.sedes = sedes;
        this.listas = listas;
    }

    /** Código del medio de pago marcado como planilla en la lista MEDIO_PAGO. */
    private String medioPlanilla() {
        return listas.items(ListasValores.MEDIO_PAGO).stream().filter(i -> i.activo() && i.atributoVerdadero("planilla"))
                .map(ListasValores.Item::codigo).findFirst()
                .orElseThrow(() -> ErrorNegocio.regla("MEDIO_PLANILLA_NO_DISPONIBLE",
                        "La empresa no tiene un medio de pago de descuento por planilla activo"));
    }

    private static ConsumoVista vista(ConsumoPersonal c) {
        return vista(c, null);
    }

    private static ConsumoVista vista(ConsumoPersonal c, Boolean superaProximoPago) {
        return new ConsumoVista(c.getId(), c.getSedeId(), c.getFecha(), c.getEmpleadoId(), c.getMonto(),
                c.getDescripcion(), c.getCargoId(), c.getEstado(), c.getMotivoAnulacion(), superaProximoPago);
    }

    @Transactional
    public ConsumoVista registrar(Datos d) {
        UUID sede = sedes.resolverParaEscribir(d.sedeId());
        modo.exigirReporte(sede);
        LocalDate fecha = d.fecha() == null ? Fechas.hoy() : d.fecha();
        if (fecha.isAfter(Fechas.hoy())) {
            throw ErrorNegocio.validacion("fecha", "La fecha no puede ser futura");
        }
        if (d.empleadoId() == null) {
            throw ErrorNegocio.validacion("empleadoId", "Indique el empleado");
        }
        if (d.monto() == null || d.monto().signum() <= 0) {
            throw ErrorNegocio.validacion("monto", "El monto debe ser mayor que cero");
        }
        if (d.descripcion() == null || d.descripcion().isBlank()) {
            throw ErrorNegocio.validacion("descripcion", "Indique qué se llevó el empleado");
        }
        BigDecimal monto = d.monto().setScale(2, RoundingMode.HALF_UP);
        CargosPersonal cargos = personal.disponible();
        cargos.verificarActivo(d.empleadoId(), "empleadoId");
        String medio = medioPlanilla();
        Boolean superaProximoPago = personal.superaProximoPago(d.empleadoId(), monto);
        ConsumoPersonal c = consumos.saveAndFlush(new ConsumoPersonal(sede, fecha, d.empleadoId(), monto,
                d.descripcion().trim()));
        c.setCargoId(cargos.registrarCargo(CargosPersonal.CONSUMO, d.empleadoId(), fecha, monto, c.getDescripcion(),
                "CONSUMO", c.getId()));
        reportes.aportarConsumo(sede, fecha, medio, monto);
        return vista(c, superaProximoPago);
    }

    @Transactional
    public ConsumoVista anular(UUID id, String motivo) {
        ConsumoPersonal c = consumos.bloquear(id)
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Consumo no encontrado"));
        sedes.resolver(c.getSedeId());
        if (motivo == null || motivo.isBlank()) {
            throw ErrorNegocio.validacion("motivo", "El motivo de anulación es obligatorio");
        }
        if (ConsumoPersonal.ANULADO.equals(c.getEstado())) {
            throw ErrorNegocio.conflicto("El consumo ya está anulado");
        }
        if (c.getCargoId() != null) {
            personal.disponible().anularCargo(c.getCargoId());
        }
        reportes.aportarConsumo(c.getSedeId(), c.getFecha(), medioPlanilla(), c.getMonto().negate());
        c.anular(motivo.trim());
        return vista(consumos.saveAndFlush(c));
    }

    @Transactional(readOnly = true)
    public List<ConsumoVista> listar(UUID sedeId, LocalDate desde, LocalDate hasta) {
        java.util.Optional<java.util.Set<UUID>> visibles = sedes.paraConsulta(sedeId);
        LocalDate h = hasta == null ? Fechas.hoy() : hasta;
        LocalDate d = desde == null ? h.withDayOfMonth(1) : desde;
        return consumos.findByFechaBetweenOrderByFechaAsc(d, h).stream()
                .filter(c -> visibles.map(v -> v.contains(c.getSedeId())).orElse(true))
                .map(ConsumosPersonalServicio::vista).toList();
    }
}
