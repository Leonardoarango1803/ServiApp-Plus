package pe.gestion.compartido.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;

/** Empleados y cargos al personal (adelantos y consumos) para la caja y las ventas. Lo implementa el módulo de personal. */
public interface CargosPersonal {

    String ADELANTO = "ADELANTO";
    String CONSUMO = "CONSUMO";

    /** Lanza un error de validación si el empleado no existe y EMPLEADO_CESADO si no está activo. */
    void verificarActivo(UUID empleadoId, String campo);

    /** Como {@link #verificarActivo}, pero antes exige que el empleado sea de una sede del usuario: 403 si no. */
    void verificarActivoEnSede(UUID empleadoId, String campo);

    /** Nombre completo de cada empleado, en una sola consulta; los que no existen no aparecen. */
    Map<UUID, String> nombres(Collection<UUID> empleadoIds);

    /** Registra un cargo pendiente de descontar en planilla, ligado a su origen (movimiento de caja, venta o consumo). */
    UUID registrarCargo(String tipo, UUID empleadoId, LocalDate fecha, BigDecimal monto, String descripcion,
                        String origen, UUID referenciaId);

    /**
     * Verdadero si los cargos pendientes del empleado más el que se va a registrar superan su próximo pago estimado.
     * Falso también cuando no se puede estimar. No entrega montos: quien vende no debe conocer el sueldo.
     */
    boolean superaProximoPago(UUID empleadoId, BigDecimal cargo);

    /** Anula un cargo sin descuentos; si alguna planilla ya lo descontó, lanza CONSUMO_DESCONTADO. */
    void anularCargo(UUID cargoId);
}
