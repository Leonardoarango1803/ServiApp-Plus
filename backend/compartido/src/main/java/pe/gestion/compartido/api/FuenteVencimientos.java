package pe.gestion.compartido.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Una fuente de vencimientos para la bandeja de avisos: lo pendiente con fecha de un módulo. La implementa cada módulo
 * que tiene pagos, cobros u obligaciones con vencimiento; la consume notificaciones en la empresa actual.
 */
public interface FuenteVencimientos {

    String GASTO_FIJO = "GASTO_FIJO";
    String ALQUILER = "ALQUILER";
    String PRESTAMO = "PRESTAMO";
    String CUENTA_POR_PAGAR = "CUENTA_POR_PAGAR";
    String CUENTA_POR_COBRAR = "CUENTA_POR_COBRAR";
    String TRIBUTO = "TRIBUTO";
    String SUSCRIPCION = "SUSCRIPCION";
    String PEDIDO_WEB = "PEDIDO_WEB";
    /** Fecha especial próxima sin campaña. */
    String FECHA_ESPECIAL = "FECHA_ESPECIAL";
    /** Cobro en línea en revisión por un monto distinto. */
    String COBRO_EN_LINEA = "COBRO_EN_LINEA";
    /** Ticket de atención abierto con su plazo de resolución vencido. */
    String TICKET_ATENCION = "TICKET_ATENCION";
    /** Baja automática próxima de una empresa vencida. */
    String BAJA_EMPRESA = "BAJA_EMPRESA";
    /** Comprobante electrónico rechazado o por vencer su plazo de envío, resumen rechazado o venta por emitir. */
    String COMPROBANTE = "COMPROBANTE";

    /**
     * Lo pendiente con un vencimiento: referencia a su origen, título legible, monto (nulo si no aplica), sede del
     * origen (nula si es de toda la empresa) y responsable (nulo si no tiene). Con responsable, el aviso lo ven solo
     * esa persona y quien tiene el permiso {@link FuenteVencimientos#permisoTodos()}.
     */
    record Vencimiento(UUID referenciaId, String titulo, String contraparte, BigDecimal monto, LocalDate vencimiento,
                       UUID sedeId, UUID responsableId) {

        public Vencimiento(UUID referenciaId, String titulo, String contraparte, BigDecimal monto,
                           LocalDate vencimiento, UUID sedeId) {
            this(referenciaId, titulo, contraparte, monto, vencimiento, sedeId, null);
        }

        public Vencimiento(UUID referenciaId, String titulo, String contraparte, BigDecimal monto,
                           LocalDate vencimiento) {
            this(referenciaId, titulo, contraparte, monto, vencimiento, null);
        }
    }

    String fuente();

    /** Módulo que debe estar activo para consultar la fuente. */
    String modulo();

    /** Basta uno de estos permisos para ver los avisos de la fuente. */
    Set<String> permisos();

    /** Permiso que ve también los avisos con responsable de otra persona; nulo si nadie los ve todos. */
    default String permisoTodos() {
        return null;
    }

    /** Todo lo pendiente que vence hasta la fecha indicada, incluido lo ya vencido. */
    List<Vencimiento> pendientes(LocalDate hasta);
}
