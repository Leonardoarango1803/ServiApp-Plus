package pe.gestion.inventario.servicio;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import pe.gestion.almacenes.AlmacenesApi;
import pe.gestion.almacenes.AlmacenesApi.AlmacenInfo;
import pe.gestion.catalogo.CatalogoApi;
import pe.gestion.catalogo.CatalogoApi.Autoria;
import pe.gestion.catalogo.CatalogoApi.FiltroTarjetas;
import pe.gestion.catalogo.CatalogoApi.ProductoInfo;
import pe.gestion.catalogo.CatalogoApi.Tarjeta;
import pe.gestion.catalogo.CatalogoApi.Tarjetas;
import pe.gestion.catalogo.FotosApi;
import pe.gestion.catalogo.FotosApi.FotoInfo;
import pe.gestion.compartido.api.PreciosConsulta;
import pe.gestion.compartido.api.SedeConsulta;
import pe.gestion.compartido.api.UsuariosEmpresa;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.inventario.InventarioApi.Faltante;
import pe.gestion.inventario.datos.RepositoriosInventario.StockRepositorio;

/**
 * Lista de productos y modelos con su stock en la tienda y en toda la sede, su precio en la sede y su foto principal.
 * No trae costos: la usa quien solo tiene {@code INVENTARIO:VER}.
 *
 * <p>Sin transacción propia: cada lectura lleva la suya, y si falla la de los nombres de quien creó un producto, no
 * deja marcada para deshacer una transacción de la lista, que sale igual sin los nombres.
 */
@Service
public class ExistenciasServicio {

    private static final Logger LOG = LoggerFactory.getLogger(ExistenciasServicio.class);

    public static final String ACTIVOS = "ACTIVOS";
    public static final String INACTIVOS = "INACTIVOS";
    public static final String PRODUCTO = "PRODUCTO";
    public static final String MODELO = "MODELO";

    /** Quién creó el producto o el modelo; sin nombre si ya no es un usuario activo o si no se pudo leer. */
    public record Autor(UUID id, String nombre) {}

    /**
     * Tarjeta de un producto suelto o de un modelo. Sin {@code precio} si {@code sinPrecio}. {@code stockTienda} no
     * cuenta lo que está en una ubicación. En un modelo, el precio es el menor de sus variantes, el stock la suma sin
     * las variantes en negativo, el mínimo la suma de los mínimos y {@code porReponer} si alguna variante lo está.
     * {@code modeloId} solo viene en la variante leída por su código; {@code variantes}, solo en un modelo;
     * {@code creadoPor} y {@code creadoEn}, solo sin precio.
     */
    public record Existencia(UUID id, String tipo, String codigo, String nombre, String unidad, UUID categoriaId,
                             boolean activo, BigDecimal precio, boolean sinPrecio, UUID fotoId, UUID fotoProductoId,
                             BigDecimal stockTienda, BigDecimal stockSede, BigDecimal stockMinimo, boolean porReponer,
                             UUID modeloId, Integer variantes, Autor creadoPor, OffsetDateTime creadoEn) {}

    /**
     * {@code total} cuenta tarjetas. {@code exacto}: el texto es el código o el código de barras de lo devuelto.
     * {@code almacenTiendaId}: el almacén de tienda activo de la sede, el primero por código, o vacío si no tiene.
     */
    public record Existencias(List<Existencia> contenido, long total, int pagina, int tamano, boolean exacto,
                              UUID sedeId, UUID almacenTiendaId) {}

    private final SedeConsulta sedes;
    private final AlmacenesApi almacenes;
    private final StockRepositorio stock;
    private final CatalogoApi catalogo;
    private final FotosApi fotos;
    private final ConsultasInventario consultas;
    private final UsuariosEmpresa usuarios;
    private final ObjectProvider<PreciosConsulta> precios;

    ExistenciasServicio(SedeConsulta sedes, AlmacenesApi almacenes, StockRepositorio stock, CatalogoApi catalogo,
                        FotosApi fotos, ConsultasInventario consultas, UsuariosEmpresa usuarios,
                        ObjectProvider<PreciosConsulta> precios) {
        this.sedes = sedes;
        this.almacenes = almacenes;
        this.stock = stock;
        this.catalogo = catalogo;
        this.fotos = fotos;
        this.consultas = consultas;
        this.usuarios = usuarios;
        this.precios = precios;
    }

    /**
     * Sin {@code sedeId}, la sede del usuario; una sede que no puede ver da 403. {@code estado}: ACTIVOS (por omisión)
     * o INACTIVOS. {@code porReponer} y {@code sinPrecio} filtran antes de paginar.
     */
    public Existencias listar(UUID sedeId, String texto, UUID categoriaId, String estado, boolean porReponer,
                              Boolean sinPrecio, int pagina, int tamano) {
        boolean activos = activos(estado);
        UUID sede = sedes.resolver(sedeId);
        List<AlmacenInfo> deSede = almacenes.deSede(sede);
        List<UUID> todos = deSede.stream().map(AlmacenInfo::id).toList();
        List<AlmacenInfo> tiendas = deSede.stream().filter(AlmacenInfo::esTienda)
                .sorted(Comparator.comparing(AlmacenInfo::codigo)).toList();
        UUID almacenTienda = tiendas.isEmpty() ? null : tiendas.getFirst().id();

        List<UUID> bajoMinimo = porReponer
                ? consultas.bajoMinimoEnSede(sede).stream().map(Faltante::productoId).toList() : null;
        PreciosConsulta consulta = precios.getIfAvailable();
        Set<UUID> quedanSinPrecio = sinPrecio == null ? null : quedanSinPrecio(sede, consulta);
        Tarjetas t = catalogo.tarjetas(new FiltroTarjetas(texto, categoriaId, activos, sinPrecio, quedanSinPrecio,
                bajoMinimo), pagina, tamano);

        List<ProductoInfo> productos = t.contenido().stream().flatMap(x -> x.variantes().stream()).toList();
        List<UUID> ids = productos.stream().map(ProductoInfo::id).toList();
        Map<UUID, BigDecimal> enTienda = ids.isEmpty() || tiendas.isEmpty() ? Map.of()
                : aMapa(stock.sinUbicacionEnAlmacenes(ids, tiendas.stream().map(AlmacenInfo::id).toList()));
        Map<UUID, BigDecimal> enSede = ids.isEmpty() || todos.isEmpty() ? Map.of()
                : aMapa(stock.totalesEnAlmacenes(ids, todos));
        Map<UUID, BigDecimal> deSedePrecio = consulta == null || ids.isEmpty() ? Map.of()
                : consulta.preciosDeSede(sede, ids);
        Map<UUID, BigDecimal> precio = new HashMap<>();
        productos.forEach(p -> precio.put(p.id(), deSedePrecio.getOrDefault(p.id(), p.precioPuesto())));
        Map<UUID, List<FotoInfo>> imagenes = ids.isEmpty() ? Map.of() : fotos.fotos(ids);

        List<Existencia> contenido = new ArrayList<>();
        for (Tarjeta x : t.contenido()) {
            contenido.add(x.modeloId() == null ? producto(x, t.exacto(), precio, enTienda, enSede, imagenes)
                    : modelo(x, precio, enTienda, enSede, imagenes));
        }
        return new Existencias(conAutores(contenido), t.total(), t.pagina(), t.tamano(), t.exacto(), sede,
                almacenTienda);
    }

    /** Por tandas: cada consulta de precios lleva una lista de ids. */
    private static final int TANDA = 1_000;

    /**
     * Productos que quedan sin precio en la sede: los marcados sin precio que no tienen precio propio en ella (D4). Así
     * la lista de pendientes trae solo tarjetas sin precio, y se filtra antes de paginar.
     */
    private Set<UUID> quedanSinPrecio(UUID sede, PreciosConsulta consulta) {
        Set<UUID> quedan = new java.util.HashSet<>(catalogo.marcadosSinPrecio());
        if (consulta != null && !quedan.isEmpty()) {
            List<UUID> marcados = List.copyOf(quedan);
            for (int i = 0; i < marcados.size(); i += TANDA) {
                quedan.removeAll(consulta.preciosDeSede(sede,
                        marcados.subList(i, Math.min(i + TANDA, marcados.size()))).keySet());
            }
        }
        return quedan;
    }

    private static boolean activos(String estado) {
        if (estado == null || estado.isBlank() || ACTIVOS.equals(estado)) {
            return true;
        }
        if (INACTIVOS.equals(estado)) {
            return false;
        }
        throw ErrorNegocio.validacion("estado", "El estado es " + ACTIVOS + " o " + INACTIVOS);
    }

    private static Existencia producto(Tarjeta x, boolean exacto, Map<UUID, BigDecimal> precio,
                                       Map<UUID, BigDecimal> enTienda, Map<UUID, BigDecimal> enSede,
                                       Map<UUID, List<FotoInfo>> imagenes) {
        ProductoInfo p = x.variantes().getFirst();
        BigDecimal sede = enSede.getOrDefault(p.id(), BigDecimal.ZERO);
        UUID foto = foto(imagenes, p.id());
        // Una variante solo sale como producto si se leyó su código: lleva el id de su modelo.
        return new Existencia(p.id(), PRODUCTO, p.codigo(), p.nombre(), p.unidad(), p.categoriaId(), p.activo(),
                precio.get(p.id()), precio.get(p.id()) == null, foto, foto == null ? null : p.id(),
                enTienda.getOrDefault(p.id(), BigDecimal.ZERO), sede, p.stockMinimo(), porReponer(p, sede),
                exacto ? p.modeloId() : null, null, null, null);
    }

    private static Existencia modelo(Tarjeta x, Map<UUID, BigDecimal> precio, Map<UUID, BigDecimal> enTienda,
                                     Map<UUID, BigDecimal> enSede, Map<UUID, List<FotoInfo>> imagenes) {
        List<ProductoInfo> vs = x.variantes();
        BigDecimal desde = vs.stream().map(p -> precio.get(p.id())).filter(Objects::nonNull)
                .min(BigDecimal::compareTo).orElse(null);
        UUID conFoto = vs.stream().map(ProductoInfo::id).filter(id -> foto(imagenes, id) != null).findFirst()
                .orElse(null);
        ProductoInfo primera = vs.getFirst();
        return new Existencia(x.modeloId(), MODELO, x.codigo(), x.nombre(), primera.unidad(), primera.categoriaId(),
                x.activo(), desde, desde == null, conFoto == null ? null : foto(imagenes, conFoto), conFoto,
                sumaSinNegativos(vs, enTienda), sumaSinNegativos(vs, enSede),
                vs.stream().map(ProductoInfo::stockMinimo).reduce(BigDecimal.ZERO, BigDecimal::add),
                vs.stream().anyMatch(p -> porReponer(p, enSede.getOrDefault(p.id(), BigDecimal.ZERO))), null,
                vs.size(), null, null);
    }

    /** Una variante en negativo cuenta como 0: no quita las unidades de otra. */
    private static BigDecimal sumaSinNegativos(List<ProductoInfo> vs, Map<UUID, BigDecimal> stock) {
        return vs.stream().map(p -> stock.getOrDefault(p.id(), BigDecimal.ZERO).max(BigDecimal.ZERO))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** La misma regla que {@code bajoMinimoEnSede}: activo, con mínimo, y su stock en la sede no llega. */
    private static boolean porReponer(ProductoInfo p, BigDecimal enSede) {
        return p.activo() && p.stockMinimo() != null && p.stockMinimo().signum() > 0
                && enSede.compareTo(p.stockMinimo()) < 0;
    }

    private static UUID foto(Map<UUID, List<FotoInfo>> imagenes, UUID productoId) {
        List<FotoInfo> lista = imagenes.get(productoId);
        return lista == null || lista.isEmpty() ? null : lista.getFirst().id();
    }

    /** Agrega quién creó cada tarjeta sin precio y cuándo, con una lectura de autorías y una de nombres por página. */
    private List<Existencia> conAutores(List<Existencia> contenido) {
        List<UUID> sinPrecio = contenido.stream().filter(Existencia::sinPrecio).map(Existencia::id).toList();
        if (sinPrecio.isEmpty()) {
            return contenido;
        }
        Map<UUID, Autoria> autorias = catalogo.autorias(sinPrecio);
        Map<UUID, String> nombres = nombres(autorias.values().stream().map(Autoria::usuarioId)
                .filter(Objects::nonNull).collect(Collectors.toSet()));
        return contenido.stream().map(x -> {
            Autoria a = x.sinPrecio() ? autorias.get(x.id()) : null;
            if (a == null) {
                return x;
            }
            Autor autor = a.usuarioId() == null ? null : new Autor(a.usuarioId(), nombres.get(a.usuarioId()));
            return new Existencia(x.id(), x.tipo(), x.codigo(), x.nombre(), x.unidad(), x.categoriaId(), x.activo(),
                    x.precio(), x.sinPrecio(), x.fotoId(), x.fotoProductoId(), x.stockTienda(), x.stockSede(),
                    x.stockMinimo(), x.porReponer(), x.modeloId(), x.variantes(), autor, a.creadoEn());
        }).toList();
    }

    /** Nombres de los usuarios activos entre los dados; vacío si no se pueden leer (issue #86). */
    private Map<UUID, String> nombres(Set<UUID> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        try {
            Map<UUID, String> r = new HashMap<>();
            usuarios.activos().stream().filter(u -> ids.contains(u.id()) && u.nombre() != null)
                    .forEach(u -> r.put(u.id(), u.nombre()));
            return r;
        } catch (RuntimeException ex) {
            LOG.warn("No se pudieron leer los nombres de quienes crearon los productos: {}", ex.toString());
            return Map.of();
        }
    }

    private static Map<UUID, BigDecimal> aMapa(Collection<Object[]> filas) {
        Map<UUID, BigDecimal> m = new HashMap<>();
        filas.forEach(f -> m.put((UUID) f[0], (BigDecimal) f[1]));
        return m;
    }
}
