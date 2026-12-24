package pe.gestion.inventario;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** API pública de inventario para otros módulos (ventas). */
public interface InventarioApi {

    record LineaSalida(UUID productoId, BigDecimal cantidad) {}

    /** Registra la salida de stock de una venta; aplica la regla de stock negativo. Devuelve el movimiento. */
    UUID registrarSalidaVenta(UUID almacenId, List<LineaSalida> lineas, LocalDate fecha, String documentoRef);

    /** Revierte un movimiento con un movimiento inverso que lo referencia. Devuelve el movimiento inverso. */
    UUID revertir(UUID movimientoId, String motivo);

    BigDecimal stock(UUID productoId, UUID almacenId);

    record LugarStock(UUID almacenId, String almacen, String ubicacion, BigDecimal cantidad) {}

    /**
     * Almacenes y ubicaciones con stock positivo del producto, de mayor a menor cantidad, solo de las sedes a las que el
     * usuario actual tiene acceso.
     */
    List<LugarStock> lugaresConStock(UUID productoId);

    /** Stock positivo de un producto en una sede, sin detalle de almacén ni ubicación. */
    record StockSede(UUID sedeId, String sede, BigDecimal cantidad) {}

    /**
     * Stock positivo del producto en las sedes a las que el usuario actual no tiene acceso, total por sede y de mayor a
     * menor; vacío si tiene acceso a todas.
     */
    List<StockSede> stockEnOtrasSedes(UUID productoId);

    /** Línea de un ingreso por compra; sin costo se usa el costo vigente del producto. */
    record LineaIngreso(UUID productoId, BigDecimal cantidad, BigDecimal costoUnitario) {}

    /**
     * Ingreso por compra (motivo COMPRA) al almacén, idempotente por {@code clave}: repetirlo devuelve el mismo
     * movimiento sin volver a sumar stock. Agrupa las líneas por producto y costo.
     */
    UUID ingresarCompra(UUID almacenId, List<LineaIngreso> lineas, LocalDate fecha, String documentoRef, String clave);

    /**
     * Ingreso al almacén de lo devuelto de una venta (motivo DEVOLUCION_VENTA), sin recalcular el costo promedio porque
     * la mercadería ya era de la empresa: cada línea entra a su costo (el de la salida de la venta) o, sin él, al costo
     * vigente del producto. No exige que el producto siga activo. Devuelve el movimiento.
     */
    UUID registrarDevolucionVenta(UUID almacenId, List<LineaIngreso> lineas, LocalDate fecha, String documentoRef);

    record Faltante(UUID productoId, String codigo, String nombre, BigDecimal stockMinimo, BigDecimal stock,
                    BigDecimal falta) {}

    /** Productos activos cuyo stock en los almacenes activos de la sede está por debajo de su stock mínimo. */
    List<Faltante> bajoMinimoEnSede(UUID sedeId);

    /**
     * Último costo unitario de compra de cada producto: el del último ingreso por compra (o inventario inicial)
     * con costo y no revertido. Los productos sin ingresos con costo no aparecen.
     */
    Map<UUID, BigDecimal> ultimosCostos(Collection<UUID> productoIds);

    /**
     * Costo de las salidas de cada movimiento por producto: la suma de cantidad × costo unitario registrado en el
     * kárdex al momento de la salida (el costo promedio de ese momento).
     */
    Map<UUID, Map<UUID, BigDecimal>> costosDeSalida(Collection<UUID> movimientoIds);

    /** Stock total de cada producto en todos los almacenes. Los productos sin stock registrado no aparecen. */
    Map<UUID, BigDecimal> stockTotal(Collection<UUID> productoIds);

    /**
     * Stock de cada producto en una sola consulta: en el almacén indicado o, si es nulo, en todos. Los productos sin
     * stock registrado no aparecen.
     */
    Map<UUID, BigDecimal> stockPorProductos(Collection<UUID> productoIds, UUID almacenId);

    /** Línea que no alcanza: lo pedido y lo disponible (stock menos reservas vigentes). */
    record FaltanteReserva(UUID productoId, BigDecimal solicitado, BigDecimal disponible) {}

    /**
     * Disponible de cada producto en el almacén: stock menos reservas vigentes. Puede ser negativo si el mostrador
     * vendió lo reservado. Todos los productos pedidos aparecen.
     */
    Map<UUID, BigDecimal> disponibles(UUID almacenId, Collection<UUID> productoIds);

    /** Líneas que no alcanzan con el disponible actual; vacía si todas alcanzan. */
    List<FaltanteReserva> faltantesReserva(UUID almacenId, List<LineaSalida> lineas);

    /**
     * Reserva las líneas en el almacén hasta {@code venceEn}, reemplazando la reserva anterior de la referencia.
     * Lanza 422 {@code SIN_STOCK} con los {@code faltantes} si alguna no alcanza. No toca el kárdex.
     */
    void reservar(String referencia, UUID almacenId, List<LineaSalida> lineas, java.time.OffsetDateTime venceEn);

    /** Cambia el vencimiento de la reserva de la referencia. */
    void extenderReserva(String referencia, java.time.OffsetDateTime venceEn);

    /** Borra la reserva de la referencia; no falla si no hay. */
    void liberarReserva(String referencia);

    /** Borra las reservas vencidas; devuelve cuántas. */
    int borrarReservasVencidas();
}
