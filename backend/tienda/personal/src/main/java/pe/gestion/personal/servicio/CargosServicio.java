package pe.gestion.personal.servicio;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.compartido.api.AccesoModulo;
import pe.gestion.compartido.api.CargosPersonal;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.personal.datos.Cargo;
import pe.gestion.personal.datos.CondicionPago;
import pe.gestion.personal.datos.DetallePeriodo;
import pe.gestion.personal.datos.Empleado;
import pe.gestion.personal.datos.PeriodoPago;
import pe.gestion.personal.datos.RepositoriosPersonal.CargoRepositorio;
import pe.gestion.personal.datos.RepositoriosPersonal.CondicionPagoRepositorio;
import pe.gestion.personal.datos.RepositoriosPersonal.DescuentoCargoRepositorio;
import pe.gestion.personal.datos.RepositoriosPersonal.EmpleadoRepositorio;
import pe.gestion.personal.datos.RepositoriosPersonal.PeriodoRepositorio;

/** Cargos al personal: adelantos entregados desde la caja y consumos con descuento por planilla. */
@Service
public class CargosServicio implements CargosPersonal {

    public static final Set<String> TIPOS = Set.of(ADELANTO, CONSUMO);
    public static final Set<String> ESTADOS = Set.of(Cargo.PENDIENTE, Cargo.DESCONTADO, Cargo.CONDONADO, Cargo.ANULADO);

    public record Descuento(UUID periodoId, BigDecimal monto) {}

    public record CargoVista(UUID id, String tipo, LocalDate fecha, BigDecimal monto, BigDecimal saldo, String estado,
                             String descripcion, String origen, UUID referenciaId, UUID movimientoCajaId,
                             String motivoCondonacion, List<Descuento> descuentos) {}

    public record CargosEmpleado(UUID empleadoId, List<CargoVista> cargos, BigDecimal totalPendiente) {}

    public record AdelantosEmpleado(UUID empleadoId, List<CargoVista> adelantos, BigDecimal totalPendiente) {}

    private final CargoRepositorio cargos;
    private final EmpleadoRepositorio empleados;
    private final DescuentoCargoRepositorio descuentos;
    private final AccesoPersonal acceso;
    private final PeriodoRepositorio periodos;
    private final CondicionPagoRepositorio condiciones;
    private final AccesoModulo modulos;

    CargosServicio(CargoRepositorio cargos, EmpleadoRepositorio empleados, DescuentoCargoRepositorio descuentos,
                   AccesoPersonal acceso, PeriodoRepositorio periodos, CondicionPagoRepositorio condiciones,
                   AccesoModulo modulos) {
        this.periodos = periodos;
        this.condiciones = condiciones;
        this.modulos = modulos;
        this.acceso = acceso;
        this.cargos = cargos;
        this.empleados = empleados;
        this.descuentos = descuentos;
    }

    @Override
    @Transactional(readOnly = true)
    public void verificarActivo(UUID empleadoId, String campo) {
        Empleado e = empleados.findById(empleadoId)
                .orElseThrow(() -> ErrorNegocio.validacion(campo, "Empleado no encontrado"));
        if (!e.activo()) {
            throw ErrorNegocio.regla("EMPLEADO_CESADO", "El empleado " + e.nombreCompleto() + " está cesado")
                    .con("empleadoId", empleadoId);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public void verificarActivoEnSede(UUID empleadoId, String campo) {
        empleados.findById(empleadoId).ifPresent(acceso::escribir);
        verificarActivo(empleadoId, campo);
    }

    @Override
    @Transactional(readOnly = true)
    public java.util.Map<UUID, String> nombres(java.util.Collection<UUID> empleadoIds) {
        return empleados.findAllById(empleadoIds).stream()
                .collect(java.util.stream.Collectors.toMap(Empleado::getId, Empleado::nombreCompleto));
    }

    @Override
    @Transactional
    public UUID registrarCargo(String tipo, UUID empleadoId, LocalDate fecha, BigDecimal monto, String descripcion,
                               String origen, UUID referenciaId) {
        if (!TIPOS.contains(tipo)) {
            throw new IllegalArgumentException("Tipo de cargo no válido: " + tipo);
        }
        verificarActivo(empleadoId, "empleadoId");
        return cargos.save(new Cargo(tipo, empleadoId, fecha, monto, descripcion, origen, referenciaId)).getId();
    }

    @Override
    @Transactional
    public void anularCargo(UUID cargoId) {
        // Bloqueado antes de mirar sus descuentos: una planilla puede estar descontándolo.
        Cargo c = cargos.bloquear(cargoId).orElseThrow(() -> ErrorNegocio.noEncontrado("Cargo no encontrado"));
        if (Cargo.ANULADO.equals(c.getEstado())) {
            return;
        }
        if (descuentos.existsByCargoIdAndVigenteTrue(cargoId) || !c.pendiente()) {
            throw ErrorNegocio.regla("CONSUMO_DESCONTADO",
                    "El cargo ya se descontó en una planilla; anule primero el periodo que lo descontó")
                    .con("cargoId", cargoId);
        }
        c.anular();
    }

    @Override
    @Transactional(readOnly = true)
    public boolean superaProximoPago(UUID empleadoId, BigDecimal cargo) {
        return proximoPago(empleadoId).map(pago -> pendiente(empleadoId).add(cargo).compareTo(pago) > 0).orElse(false);
    }

    /**
     * Estimación del próximo pago: el sueldo vigente o, por día, los ingresos del último periodo regular confirmado.
     * Vacío sin el módulo PLANILLA, con pago al término o si faltan esos datos.
     */
    private Optional<BigDecimal> proximoPago(UUID empleadoId) {
        if (!modulos.activo(Modulos.PLANILLA) || empleados.findById(empleadoId)
                .filter(e -> !CondicionesPagoServicio.AL_TERMINO.equals(e.getFrecuenciaPago())).isEmpty()) {
            return Optional.empty();
        }
        Optional<CondicionPago> vigente = CondicionesPagoServicio.vigente(
                condiciones.findByEmpleadoIdOrderByVigenteDesdeAsc(empleadoId), Fechas.hoy());
        if (vigente.isEmpty()) {
            return Optional.empty();
        }
        if (!vigente.get().porDia()) {
            return Optional.ofNullable(vigente.get().getSueldo()).filter(s -> s.signum() > 0);
        }
        return periodos.vigentesDe(empleadoId).stream().filter(p -> !p.borrador() && !p.liquidacion()).findFirst()
                .map(PeriodoPago::ingresos);
    }

    @Transactional(readOnly = true)
    public BigDecimal pendiente(UUID empleadoId) {
        return pendiente(empleadoId, null);
    }

    private BigDecimal pendiente(UUID empleadoId, String tipo) {
        return cargos.pendientes(empleadoId).stream().filter(c -> tipo == null || tipo.equals(c.getTipo()))
                .map(Cargo::getSaldo).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private List<CargoVista> lista(UUID empleadoId, String tipo, String estado) {
        acceso.leer(empleados.findById(empleadoId)
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Empleado no encontrado")));
        if (tipo != null && !TIPOS.contains(tipo)) {
            throw ErrorNegocio.validacion("tipo", "Tipo de cargo no válido; use uno de " + TIPOS);
        }
        if (estado != null && !ESTADOS.contains(estado)) {
            throw ErrorNegocio.validacion("estado", "Estado de cargo no válido; use uno de " + ESTADOS);
        }
        List<Cargo> lista = cargos.findByEmpleadoIdOrderByFechaAscCreadoEnAsc(empleadoId).stream()
                .filter(c -> tipo == null || tipo.equals(c.getTipo()))
                .filter(c -> estado == null || estado.equals(c.getEstado())).toList();
        Map<UUID, List<Descuento>> porCargo = descuentos.findByCargoIdInAndVigenteTrue(
                        lista.stream().map(Cargo::getId).toList()).stream()
                .collect(Collectors.groupingBy(DetallePeriodo.DescuentoCargo::getCargoId,
                        Collectors.mapping(d -> new Descuento(d.getPeriodoId(), d.getMonto()), Collectors.toList())));
        return lista.stream().map(c -> vista(c, porCargo.getOrDefault(c.getId(), List.of()))).toList();
    }

    static CargoVista vista(Cargo c, List<Descuento> descuentos) {
        return new CargoVista(c.getId(), c.getTipo(), c.getFecha(), c.getMonto(), c.getSaldo(), c.getEstado(),
                c.getDescripcion(), c.getOrigen(), c.getReferenciaId(),
                "CAJA".equals(c.getOrigen()) ? c.getReferenciaId() : null, c.getMotivoCondonacion(), descuentos);
    }

    @Transactional(readOnly = true)
    public CargosEmpleado deEmpleado(UUID empleadoId, String tipo, String estado) {
        return new CargosEmpleado(empleadoId, lista(empleadoId, tipo, estado), pendiente(empleadoId, tipo));
    }

    @Transactional(readOnly = true)
    public AdelantosEmpleado adelantos(UUID empleadoId) {
        return new AdelantosEmpleado(empleadoId, lista(empleadoId, ADELANTO, null), pendiente(empleadoId, ADELANTO));
    }
}
