package pe.gestion.compartido.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Movimientos en las cuentas de dinero (banco, billetera, tarjeta) de las operaciones de otros módulos: cobros de
 * ventas con medios que no son efectivo, reportes diarios, depósitos desde la caja o el fondo y pagos a proveedores.
 * Lo implementa el módulo de finanzas; si el módulo no tiene acceso efectivo en la empresa, no registra nada.
 */
public interface MovimientosCuentas {

    String NATURALEZA_TRASLADO = "TRASLADO";
    String NATURALEZA_COMPRA = "COMPRA_MERCADERIA";

    record Pago(String medioPago, BigDecimal monto) {}

    /** Verdadero si el módulo FINANZAS tiene acceso efectivo en la empresa. */
    boolean disponible();

    /**
     * Ingresos de los pagos de una operación (venta, cobro) en las cuentas asociadas a sus medios en la sede. Los
     * medios sin cuenta, el efectivo y los medios a cuenta no mueven nada.
     */
    void entradas(UUID sedeId, LocalDate fecha, String origen, UUID referenciaId, List<Pago> pagos);

    /** Revierte en su misma cuenta cada movimiento vigente registrado con ese origen y referencia. */
    void revertir(String origen, UUID referenciaId, String origenReversion, String motivo);

    /**
     * Como {@link #revertir(String, UUID, String, String)}, pero revierte por cada medio de pago como mucho el tope
     * indicado, en el orden en que se registraron los movimientos. Un movimiento cuyo medio no está en {@code topes},
     * o cuyo tope ya se consumió, no se revierte. Lo usa la anulación de una venta con devoluciones en efectivo.
     */
    void revertir(String origen, UUID referenciaId, String origenReversion, String motivo,
                  Map<String, BigDecimal> topes);

    /**
     * Deja el aporte del reporte diario a cada cuenta igual a sus montos vigentes por medio, registrando solo la
     * diferencia con lo ya aportado.
     */
    void sincronizarReporte(UUID reporteId, UUID sedeId, LocalDate fecha, Map<String, BigDecimal> montos);

    /**
     * Valida que la cuenta sea de una sede del usuario o de toda la empresa (403 si no), esté activa y reciba depósitos
     * (BANCO, BILLETERA u OTRA); devuelve su entidad.
     */
    String validarCuentaDeposito(UUID cuentaId, String campo);

    /**
     * Exige que la cuenta sea de una sede del usuario o de toda la empresa (403 {@code SEDE_NO_PERMITIDA}), sin mirar
     * su estado; la deja bloqueada.
     */
    void exigirSede(UUID cuentaId, String campo);

    /** Ingreso en una cuenta con su naturaleza, origen y referencia; devuelve el id del movimiento. */
    UUID ingreso(UUID cuentaId, LocalDate fecha, BigDecimal monto, String naturaleza, String categoria, String origen,
                 UUID referenciaId, String motivo);

    /** Egreso de una cuenta sin superar su saldo (SALDO_CUENTA_INSUFICIENTE); devuelve el id del movimiento. */
    UUID egreso(UUID cuentaId, LocalDate fecha, BigDecimal monto, String naturaleza, String categoria,
                UUID proveedorId, String proveedor, String origen, UUID referenciaId, String motivo);
}
