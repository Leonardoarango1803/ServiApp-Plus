package pe.gestion.inventario.servicio;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.almacenes.AlmacenesApi;
import pe.gestion.almacenes.AlmacenesApi.AlmacenInfo;
import pe.gestion.almacenes.AlmacenesApi.UbicacionInfo;
import pe.gestion.catalogo.CatalogoApi;
import pe.gestion.catalogo.CatalogoApi.ProductoInfo;
import pe.gestion.compartido.api.SedeConsulta;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.inventario.datos.Kardex;
import pe.gestion.inventario.datos.RepositoriosInventario.KardexRepositorio;
import pe.gestion.inventario.datos.RepositoriosInventario.MovimientoRepositorio;
import pe.gestion.inventario.datos.RepositoriosInventario.StockRepositorio;
import pe.gestion.inventario.datos.Stock;

/** Consultas de stock, disponibilidad, alertas de mínimo y kárdex. */
@Service
public class ConsultasInventario {

    public record DetalleStock(UUID almacenId, String almacenCodigo, String almacenTipo, UUID ubicacionId,
                               String ubicacion, BigDecimal cantidad) {}

    public record StockProducto(UUID productoId, String codigo, String nombre, BigDecimal total,
                                List<DetalleStock> detalle) {}

    public record Disponibilidad(UUID productoId, String codigo, String nombre, UUID almacenTiendaId,
                                 BigDecimal enTienda, boolean hayEnTienda, List<DetalleStock> otrosLugares,
                                 String mensaje, List<TrasladosServicio.Transito> enTransito,
                                 BigDecimal totalEmpresa) {}

    public record BajoMinimo(UUID productoId, String codigo, String nombre, BigDecimal stockMinimo,
                             BigDecimal stockTotal, BigDecimal stockTienda, BigDecimal faltante,
                             BigDecimal faltanteTienda) {}

    public record LineaKardex(Long id, UUID movimientoId, String tipo, String motivo, String documentoRef,
                              LocalDate fecha, UUID almacenId, UUID ubicacionId, BigDecimal cantidad,
                              BigDecimal costoUnitario, BigDecimal saldo, BigDecimal costoPromedio,
                              BigDecimal cantidadContada, BigDecimal cantidadSistema, UUID usuarioId) {}

    private final StockRepositorio stock;
    private final KardexRepositorio kardex;
    private final MovimientoRepositorio movimientos;
    private final CatalogoApi catalogo;
    private final AlmacenesApi almacenes;
    private final SedeConsulta sedes;
    private final TrasladosServicio traslados;

    ConsultasInventario(StockRepositorio stock, KardexRepositorio kardex, MovimientoRepositorio movimientos,
                        CatalogoApi catalogo, AlmacenesApi almacenes, SedeConsulta sedes,
                        TrasladosServicio traslados) {
        this.traslados = traslados;
        this.stock = stock;
        this.kardex = kardex;
        this.movimientos = movimientos;
        this.catalogo = catalogo;
        this.almacenes = almacenes;
        this.sedes = sedes;
    }

    private ProductoInfo producto(UUID id) {
        return catalogo.producto(id).orElseThrow(() -> ErrorNegocio.noEncontrado("Producto no encontrado"));
    }

    private List<DetalleStock> detalle(List<Stock> filas) {
        Map<UUID, AlmacenInfo> alm = almacenes.almacenes(filas.stream().map(Stock::getAlmacenId).distinct().toList());
        Map<UUID, UbicacionInfo> ubi = almacenes.ubicaciones(
                filas.stream().map(Stock::getUbicacionId).filter(java.util.Objects::nonNull).distinct().toList());
        return filas.stream().map(s -> {
            AlmacenInfo a = alm.get(s.getAlmacenId());
            UbicacionInfo u = s.getUbicacionId() == null ? null : ubi.get(s.getUbicacionId());
            return new DetalleStock(s.getAlmacenId(), a == null ? null : a.codigo(), a == null ? null : a.tipo(),
                    s.getUbicacionId(), u == null ? null : u.ruta(), s.getCantidad());
        }).toList();
    }

    @Transactional(readOnly = true)
    public StockProducto stockDe(UUID productoId) {
        ProductoInfo p = producto(productoId);
        List<Stock> filas = stock.findByProductoId(productoId).stream()
                .filter(s -> s.getCantidad().signum() != 0).toList();
        BigDecimal total = filas.stream().map(Stock::getCantidad).reduce(BigDecimal.ZERO, BigDecimal::add);
        List<DetalleStock> det = detalle(filas).stream()
                .sorted(Comparator.comparing(DetalleStock::almacenCodigo, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(DetalleStock::ubicacion, Comparator.nullsFirst(Comparator.naturalOrder())))
                .toList();
        return new StockProducto(p.id(), p.codigo(), p.nombre(), total, det);
    }

    /** Si no hay en la tienda de la sede, indica dónde hay stock, ordenado por cantidad. */
    @Transactional(readOnly = true)
    public Disponibilidad disponibilidad(UUID productoId, UUID sedeId) {
        ProductoInfo p = producto(productoId);
        UUID sede = sedes.resolver(sedeId);
        Optional<AlmacenInfo> tienda = almacenes.tiendaDeSede(sede);
        List<Stock> filas = stock.findByProductoId(productoId);
        BigDecimal enTienda = tienda.map(t -> filas.stream().filter(s -> s.getAlmacenId().equals(t.id()))
                .map(Stock::getCantidad).reduce(BigDecimal.ZERO, BigDecimal::add)).orElse(BigDecimal.ZERO);
        List<DetalleStock> otros = detalle(filas.stream()
                .filter(s -> s.getCantidad().signum() > 0)
                .filter(s -> tienda.isEmpty() || !s.getAlmacenId().equals(tienda.get().id()))
                .toList()).stream()
                .sorted(Comparator.comparing(DetalleStock::cantidad).reversed())
                .toList();
        boolean hay = enTienda.signum() > 0;
        String mensaje;
        if (hay) {
            mensaje = "Hay " + MotorInventario.texto(enTienda) + " en tienda";
        } else if (otros.isEmpty()) {
            mensaje = "No hay en tienda ni en otros almacenes";
        } else {
            mensaje = "No hay en tienda; hay " + otros.stream()
                    .map(d -> MotorInventario.texto(d.cantidad()) + " unidades en " + d.almacenCodigo()
                            + (d.ubicacion() == null ? "" : ", " + d.ubicacion()))
                    .collect(Collectors.joining("; "));
        }
        // Lo que va de camino no está en ningún almacén, pero sigue siendo de la empresa.
        List<TrasladosServicio.Transito> transito = traslados.enTransito(p.id());
        BigDecimal totalEmpresa = filas.stream().map(Stock::getCantidad).reduce(BigDecimal.ZERO, BigDecimal::add)
                .add(transito.stream().map(TrasladosServicio.Transito::cantidad)
                        .reduce(BigDecimal.ZERO, BigDecimal::add));
        if (!transito.isEmpty()) {
            mensaje += ". En tránsito: " + transito.stream()
                    .map(x -> MotorInventario.texto(x.cantidad()) + " hacia " + x.sedeDestino() + " (" + x.numero() + ")")
                    .collect(Collectors.joining("; "));
        }
        return new Disponibilidad(p.id(), p.codigo(), p.nombre(), tienda.map(AlmacenInfo::id).orElse(null), enTienda,
                hay, otros, mensaje, transito, totalEmpresa);
    }

    @Transactional(readOnly = true)
    public List<DetalleStock> lugaresConStock(UUID productoId) {
        return detalle(stock.findByProductoId(productoId).stream().filter(s -> s.getCantidad().signum() > 0).toList())
                .stream().sorted(Comparator.comparing(DetalleStock::cantidad).reversed()).toList();
    }

    /**
     * Productos cuyo stock total o en tienda está por debajo de su stock mínimo. Con {@code sedeId}, en los almacenes
     * activos de esa sede; sin él, en los de las sedes del usuario (todos si tiene acceso total).
     */
    @Transactional(readOnly = true)
    public List<BajoMinimo> bajoMinimo(UUID sedeId) {
        java.util.Optional<java.util.Set<UUID>> visibles = sedes.paraConsulta(sedeId);
        List<ProductoInfo> productos = catalogo.conStockMinimo();
        if (productos.isEmpty()) {
            return List.of();
        }
        List<UUID> ids = productos.stream().map(ProductoInfo::id).toList();
        Map<UUID, BigDecimal> totales;
        if (visibles.isEmpty()) {
            totales = aMapa(stock.totales(ids));
        } else {
            List<UUID> deSedes = visibles.get().stream().flatMap(s -> almacenes.deSede(s).stream())
                    .map(AlmacenInfo::id).toList();
            totales = deSedes.isEmpty() ? Map.of() : aMapa(stock.totalesEnAlmacenes(ids, deSedes));
        }
        List<UUID> tiendas = almacenes.tiendas().stream()
                .filter(t -> visibles.map(v -> v.contains(t.sedeId())).orElse(true))
                .map(AlmacenInfo::id).toList();
        Map<UUID, BigDecimal> enTiendas = tiendas.isEmpty() ? Map.of() : aMapa(stock.totalesEnAlmacenes(ids, tiendas));
        return productos.stream().map(p -> {
                    BigDecimal total = totales.getOrDefault(p.id(), BigDecimal.ZERO);
                    BigDecimal tienda = enTiendas.getOrDefault(p.id(), BigDecimal.ZERO);
                    return new BajoMinimo(p.id(), p.codigo(), p.nombre(), p.stockMinimo(), total, tienda,
                            p.stockMinimo().subtract(total).max(BigDecimal.ZERO),
                            p.stockMinimo().subtract(tienda).max(BigDecimal.ZERO));
                })
                .filter(b -> b.faltante().signum() > 0 || b.faltanteTienda().signum() > 0)
                .sorted(Comparator.comparing(BajoMinimo::faltante).reversed().thenComparing(BajoMinimo::codigo))
                .toList();
    }

    /** Productos con stock mínimo cuyo stock en los almacenes activos de la sede no llega al mínimo. */
    @Transactional(readOnly = true)
    public List<pe.gestion.inventario.InventarioApi.Faltante> bajoMinimoEnSede(UUID sedeId) {
        List<ProductoInfo> productos = catalogo.conStockMinimo();
        List<UUID> deSede = almacenes.deSede(sedeId).stream().map(AlmacenInfo::id).toList();
        if (productos.isEmpty()) {
            return List.of();
        }
        List<UUID> ids = productos.stream().map(ProductoInfo::id).toList();
        Map<UUID, BigDecimal> totales = deSede.isEmpty() ? Map.of() : aMapa(stock.totalesEnAlmacenes(ids, deSede));
        return productos.stream().map(p -> {
                    BigDecimal total = totales.getOrDefault(p.id(), BigDecimal.ZERO);
                    return new pe.gestion.inventario.InventarioApi.Faltante(p.id(), p.codigo(), p.nombre(),
                            p.stockMinimo(), total, p.stockMinimo().subtract(total).max(BigDecimal.ZERO));
                })
                .filter(f -> f.falta().signum() > 0)
                .sorted(Comparator.comparing(pe.gestion.inventario.InventarioApi.Faltante::falta).reversed()
                        .thenComparing(pe.gestion.inventario.InventarioApi.Faltante::codigo))
                .toList();
    }

    private static Map<UUID, BigDecimal> aMapa(List<Object[]> filas) {
        Map<UUID, BigDecimal> m = new HashMap<>();
        filas.forEach(f -> m.put((UUID) f[0], (BigDecimal) f[1]));
        return m;
    }

    @Transactional(readOnly = true)
    public List<LineaKardex> kardex(UUID productoId, UUID almacenId, LocalDate desde, LocalDate hasta) {
        producto(productoId);
        LocalDate d = desde == null ? LocalDate.of(2000, 1, 1) : desde;
        LocalDate h = hasta == null ? Fechas.hoy() : hasta;
        List<Kardex> lineas = almacenId == null
                ? kardex.deProducto(productoId, d, h)
                : kardex.deProductoEnAlmacen(productoId, almacenId, d, h);
        var movs = movimientos.findAllById(lineas.stream().map(Kardex::getMovimientoId).distinct().toList()).stream()
                .collect(Collectors.toMap(m -> m.getId(), m -> m));
        return lineas.stream().map(k -> {
            var m = movs.get(k.getMovimientoId());
            return new LineaKardex(k.getId(), k.getMovimientoId(), m.getTipo(), m.getMotivo(), m.getDocumentoRef(),
                    k.getFecha(), k.getAlmacenId(), k.getUbicacionId(), k.getCantidad(), k.getCostoUnitario(),
                    k.getSaldo(), k.getCostoPromedio(), k.getCantidadContada(), k.getCantidadSistema(), k.getUsuarioId());
        }).toList();
    }
}
