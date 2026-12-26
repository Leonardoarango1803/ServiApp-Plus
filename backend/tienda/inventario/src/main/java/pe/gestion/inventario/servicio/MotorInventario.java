package pe.gestion.inventario.servicio;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Component;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import pe.gestion.almacenes.AlmacenesApi.AlmacenInfo;
import pe.gestion.catalogo.CatalogoApi;
import pe.gestion.catalogo.CatalogoApi.ProductoInfo;
import pe.gestion.compartido.api.Parametros;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.seguridad.UsuarioActual;
import pe.gestion.inventario.datos.Kardex;
import pe.gestion.inventario.datos.Movimiento;
import pe.gestion.inventario.datos.RepositoriosInventario.KardexRepositorio;
import pe.gestion.inventario.datos.RepositoriosInventario.StockRepositorio;
import pe.gestion.inventario.datos.Stock;

/**
 * Núcleo de inventario: única vía para modificar el stock. Serializa los cambios por producto
 * con un bloqueo transaccional de PostgreSQL, actualiza el saldo, recalcula el costo promedio
 * ponderado y escribe la línea de kárdex. Debe llamarse dentro de una transacción de empresa.
 */
@Component
class MotorInventario {

    static final int ESCALA_COSTO = 4;

    @PersistenceContext
    private EntityManager em;

    private final StockRepositorio stock;
    private final KardexRepositorio kardex;
    private final CatalogoApi catalogo;
    private final Parametros parametros;

    MotorInventario(StockRepositorio stock, KardexRepositorio kardex, CatalogoApi catalogo, Parametros parametros) {
        this.stock = stock;
        this.kardex = kardex;
        this.catalogo = catalogo;
        this.parametros = parametros;
    }

    /** Bloquea los productos en orden estable para evitar interbloqueos. */
    void bloquear(Collection<UUID> productos) {
        productos.stream().distinct().sorted().forEach(p ->
                em.createNativeQuery("select cast(pg_advisory_xact_lock(:clave) as text)")
                        .setParameter("clave", p.getMostSignificantBits() ^ p.getLeastSignificantBits())
                        .getSingleResult());
    }

    /**
     * Bloquea los productos y después fija los almacenes de la operación ({@code FOR SHARE}, en orden de identificador):
     * varios movimientos comparten ese bloqueo, pero una mudanza o un cierre esperan. Si la sede o el estado de un
     * almacén ya no son los que se leyeron al empezar, responde 409 ALMACEN_CAMBIO sin mover stock (cambio
     * cuadrar-stock-al-revertir-y-mudar, D2).
     */
    void bloquear(Collection<UUID> productos, Collection<AlmacenInfo> almacenes) {
        bloquear(productos);
        Map<UUID, AlmacenInfo> porId = new java.util.TreeMap<>();
        almacenes.stream().filter(java.util.Objects::nonNull).forEach(a -> porId.put(a.id(), a));
        for (AlmacenInfo a : porId.values()) {
            // Solo las dos columnas, leídas de la base: no la entidad que pudiera estar en memoria.
            List<?> fila = em.createNativeQuery("select sede_id, activo from almacen where id = :id for share")
                    .setParameter("id", a.id()).getResultList();
            Object[] f = fila.isEmpty() ? null : (Object[]) fila.get(0);
            if (f == null || !java.util.Objects.equals(f[0], a.sedeId()) || !Boolean.valueOf(a.activo()).equals(f[1])) {
                throw new ErrorNegocio(org.springframework.http.HttpStatus.CONFLICT, "ALMACEN_CAMBIO",
                        "El almacén cambió mientras se registraba la operación; vuelva a intentarlo");
            }
        }
    }

    BigDecimal saldo(UUID productoId, UUID almacenId, UUID ubicacionId) {
        return fila(productoId, almacenId, ubicacionId, false).map(Stock::getCantidad).orElse(BigDecimal.ZERO);
    }

    private java.util.Optional<Stock> fila(UUID productoId, UUID almacenId, UUID ubicacionId, boolean crear) {
        java.util.Optional<Stock> s = ubicacionId == null
                ? stock.sinUbicacion(productoId, almacenId)
                : stock.conUbicacion(productoId, almacenId, ubicacionId);
        if (s.isEmpty() && crear) {
            return java.util.Optional.of(stock.save(new Stock(productoId, almacenId, ubicacionId)));
        }
        return s;
    }

    /**
     * Aplica una variación de stock.
     *
     * @param costoUnitario costo del ingreso (o del ingreso revertido) para recalcular el promedio; nulo si no aplica
     */
    Kardex aplicar(Movimiento mov, ProductoInfo producto, AlmacenInfo almacen, UUID ubicacionId, BigDecimal delta,
                   BigDecimal costoUnitario, BigDecimal contada, BigDecimal sistema) {
        return aplicar(mov, producto, almacen, ubicacionId, delta, costoUnitario, contada, sistema, true);
    }

    /**
     * Ingreso de un traslado (recepción o anulación): suma stock al costo guardado en el traslado sin recalcular el
     * costo promedio, porque la mercadería ya era de la empresa.
     */
    Kardex ingresarSinRecalculo(Movimiento mov, ProductoInfo producto, AlmacenInfo almacen, UUID ubicacionId,
                                BigDecimal cantidad, BigDecimal costoUnitario) {
        return aplicar(mov, producto, almacen, ubicacionId, cantidad, costoUnitario, null, null, false);
    }

    /** El almacén admite quedar con stock negativo (parámetro de su sede). */
    boolean permiteNegativo(AlmacenInfo almacen) {
        return parametros.booleano(Parametros.STOCK_NEGATIVO, almacen.sedeId(), false);
    }

    /** Con {@code recalcular} falso, mueve el stock sin tocar el costo promedio. */
    Kardex aplicar(Movimiento mov, ProductoInfo producto, AlmacenInfo almacen, UUID ubicacionId,
                           BigDecimal delta, BigDecimal costoUnitario, BigDecimal contada, BigDecimal sistema,
                           boolean recalcular) {
        Stock fila = fila(producto.id(), almacen.id(), ubicacionId, true).orElseThrow();
        BigDecimal nuevo = fila.getCantidad().add(delta);
        if (delta.signum() < 0 && nuevo.signum() < 0
                && !parametros.booleano(Parametros.STOCK_NEGATIVO, almacen.sedeId(), false)) {
            throw ErrorNegocio.regla("STOCK_INSUFICIENTE",
                            "Stock insuficiente de " + producto.codigo() + " en " + almacen.codigo()
                                    + ": disponible " + texto(fila.getCantidad()) + ", solicitado " + texto(delta.negate()))
                    .con("productoId", producto.id())
                    .con("disponible", fila.getCantidad());
        }

        BigDecimal promedioActual = catalogo.producto(producto.id()).map(ProductoInfo::costo).orElse(BigDecimal.ZERO);
        BigDecimal promedio = promedioActual;
        if (recalcular && costoUnitario != null && delta.signum() != 0) {
            BigDecimal totalAntes = stock.total(producto.id());
            BigDecimal totalDespues = totalAntes.add(delta);
            boolean primerCosto = promedioActual.signum() == 0 && costoUnitario.signum() > 0;
            if (delta.signum() > 0 && (totalAntes.signum() <= 0 || primerCosto)) {
                // El primer costo conocido vale para todo el stock: costo 0 significa que faltaba.
                promedio = costoUnitario.setScale(ESCALA_COSTO, RoundingMode.HALF_UP);
            } else if (totalDespues.signum() > 0) {
                BigDecimal calculado = totalAntes.multiply(promedioActual).add(delta.multiply(costoUnitario))
                        .divide(totalDespues, ESCALA_COSTO, RoundingMode.HALF_UP);
                if (calculado.signum() >= 0) {
                    promedio = calculado;
                }
            }
            if (promedio.compareTo(promedioActual) != 0) {
                catalogo.actualizarCosto(producto.id(), promedio);
            }
        }

        fila.setCantidad(nuevo);
        stock.flush();
        BigDecimal saldoAlmacen = stock.totalEnAlmacen(producto.id(), almacen.id());
        return kardex.save(new Kardex(mov.getId(), producto.id(), almacen.id(), ubicacionId, delta,
                costoUnitario != null ? costoUnitario : promedioActual, saldoAlmacen, promedio, contada, sistema,
                mov.getFecha(), UsuarioActual.id().orElse(null)));
    }

    static String texto(BigDecimal valor) {
        return valor.stripTrailingZeros().toPlainString();
    }
}
