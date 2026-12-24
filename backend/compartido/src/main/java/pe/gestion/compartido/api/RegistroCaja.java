package pe.gestion.compartido.api;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Registro en caja de las operaciones de otros módulos (ventas, anulaciones, cobros). Lo implementa el
 * módulo de caja; si el módulo no tiene acceso efectivo en la empresa, no registra nada.
 */
public interface RegistroCaja {

    String INGRESO = "INGRESO";
    String EGRESO = "EGRESO";

    record Pago(String medioPago, BigDecimal monto) {}

    /**
     * @param sedeId      sede de la operación
     * @param cajaId      caja indicada por el usuario (opcional, se usa en modo COMPARTIDA)
     * @param tipo        INGRESO o EGRESO
     * @param origen      origen de la operación, por ejemplo VENTA o ANULACION_VENTA
     * @param referenciaId id de la operación de origen
     */
    record Operacion(UUID sedeId, UUID cajaId, String tipo, String origen, UUID referenciaId, String motivo,
                     List<Pago> pagos) {}

    /**
     * Registra los pagos de la operación en la sesión que corresponda según MODO_CAJA. Lanza CAJA_NO_ABIERTA o
     * CAJA_NO_DETERMINADA si la operación mueve efectivo y no se puede determinar la sesión cuando es obligatorio.
     *
     * @return la sesión donde se registró, o vacío si se registró sin caja
     */
    Optional<UUID> registrar(Operacion operacion);
}
