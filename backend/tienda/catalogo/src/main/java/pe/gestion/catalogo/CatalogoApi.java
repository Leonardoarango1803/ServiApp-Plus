package pe.gestion.catalogo;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** API pública del catálogo para otros módulos (inventario, ventas). */
public interface CatalogoApi {

    /** Valor de atributo de una variante: atributo (código) y valor (código y nombre). */
    record ValorVariante(String atributo, String codigo, String nombre) {}

    /**
     * Producto del catálogo. Una variante tiene {@code modeloId} y sus {@code atributos} en el orden del modelo; un
     * producto suelto, modelo nulo y atributos vacíos. Con {@code sinPrecio}, el producto espera precio y
     * {@code precio} es 0: no se vende, salvo donde tenga un precio de sede.
     */
    record ProductoInfo(UUID id, String codigo, String nombre, String unidad, BigDecimal costo, BigDecimal precio,
                        BigDecimal stockMinimo, boolean activo, UUID categoriaId, UUID modeloId,
                        List<ValorVariante> atributos, String afectacionIgv, boolean sinPrecio) {

        /** El precio base, o nulo si el producto está sin precio. */
        public BigDecimal precioPuesto() {
            return sinPrecio ? null : precio;
        }

        public ProductoInfo(UUID id, String codigo, String nombre, String unidad, BigDecimal costo, BigDecimal precio,
                            BigDecimal stockMinimo, boolean activo, UUID categoriaId, UUID modeloId,
                            List<ValorVariante> atributos) {
            this(id, codigo, nombre, unidad, costo, precio, stockMinimo, activo, categoriaId, modeloId, atributos,
                    GRAVADO, false);
        }

        public ProductoInfo(UUID id, String codigo, String nombre, String unidad, BigDecimal costo, BigDecimal precio,
                            BigDecimal stockMinimo, boolean activo, UUID categoriaId) {
            this(id, codigo, nombre, unidad, costo, precio, stockMinimo, activo, categoriaId, null, List.of());
        }
    }

    /** Afectación al IGV de un producto. Los precios de un producto gravado incluyen el IGV. */
    String GRAVADO = "GRAVADO";
    String EXONERADO = "EXONERADO";
    String INAFECTO = "INAFECTO";

    /** Valor de un atributo. */
    record ValorInfo(UUID id, String codigo, String nombre, int orden, boolean activo) {}

    /** Atributo de un modelo con todos sus valores, en orden. */
    record AtributoInfo(UUID id, String codigo, String nombre, List<ValorInfo> valores) {}

    /** Modelo con sus atributos (en su orden) y sus variantes. */
    record ModeloInfo(UUID id, String codigo, String nombre, boolean activo, List<AtributoInfo> atributos,
                      List<ProductoInfo> variantes) {}

    record CategoriaInfo(UUID id, String nombre, UUID padreId, boolean activo) {}

    /** Orígenes de un cambio del precio base. */
    String ORIGEN_CATALOGO = "CATALOGO";
    String ORIGEN_CAMBIO = "CAMBIO";
    String ORIGEN_PROGRAMADO = "PROGRAMADO";
    String ORIGEN_LOTE = "LOTE";
    String ORIGEN_MODELO = "MODELO";

    /** {@code sedeId} vacío = precio base; con sede, {@code nuevo} vacío = se quitó el precio de la sede. */
    record CambioPrecio(UUID id, BigDecimal anterior, BigDecimal nuevo, String origen, String motivo, UUID usuarioId,
                        OffsetDateTime registradoEn, UUID sedeId) {}

    Optional<ProductoInfo> producto(UUID id);

    /** Producto activo o error de validación sobre {@code campo}. */
    ProductoInfo activoRequerido(UUID id, String campo);

    /** Busca por código interno o código de barras. */
    Optional<ProductoInfo> porCodigo(String codigo);

    Map<UUID, ProductoInfo> productos(Collection<UUID> ids);

    /** Productos activos con stock mínimo mayor que cero. */
    List<ProductoInfo> conStockMinimo();

    /** Factor de conversión a unidad base de una presentación del producto. */
    BigDecimal factorPresentacion(UUID productoId, UUID presentacionId);

    /** Actualiza el costo del producto (costo promedio calculado por inventario). */
    void actualizarCosto(UUID productoId, BigDecimal costo);

    /** Productos activos, ordenados por nombre. */
    List<ProductoInfo> activos();

    /** Todas las categorías, con su padre. */
    List<CategoriaInfo> categorias();

    /**
     * Cambia el precio base y deja el cambio en el historial. Si el precio no cambia, no hace nada y devuelve
     * {@code false}; un producto sin precio siempre cambia, también al fijarle 0, y su anterior queda vacío. Error de validación si el precio es negativo; no encontrado si el producto no existe.
     */
    boolean cambiarPrecio(UUID productoId, BigDecimal precio, String origen, String motivo);

    /** Tope de caracteres del texto de {@link #paraVender}. */
    int MAX_TEXTO = 100;

    /**
     * Tarjeta de la búsqueda para vender: un producto suelto, o un modelo con sus variantes activas por código.
     * {@code coinciden} son las que cumplen lo buscado. Sin {@code modeloId}, {@code variantes} trae un solo producto.
     */
    record Tarjeta(UUID modeloId, String codigo, String nombre, List<ProductoInfo> variantes,
                   java.util.Set<UUID> coinciden, boolean activo) {

        /** Tarjeta de algo que se vende. */
        public Tarjeta(UUID modeloId, String codigo, String nombre, List<ProductoInfo> variantes,
                       java.util.Set<UUID> coinciden) {
            this(modeloId, codigo, nombre, variantes, coinciden, true);
        }
    }

    /** {@code exacto}: el texto es el código o el código de barras del único producto devuelto. */
    record Tarjetas(List<Tarjeta> contenido, long total, int pagina, int tamano, boolean exacto) {}

    /**
     * Productos activos para vender, por tarjetas y ordenados por nombre: cada modelo cuenta una sola vez. Todas las
     * palabras deben estar en el código o el nombre; una de un solo carácter, como palabra completa del nombre (una
     * talla). Un texto igual a un código o código de barras trae solo ese producto.
     */
    Tarjetas paraVender(String texto, UUID categoriaId, int pagina, int tamano);

    /** Tope de tarjetas por página de {@link #tarjetas}. */
    int MAX_TARJETAS = 100;

    /**
     * Filtros de {@link #tarjetas}. {@code activos}: los que se venden o, en falso, los que ya no; un modelo va según su
     * propio estado y, si está activo, solo con sus variantes activas. {@code categoriaId} incluye sus subcategorías.
     * {@code sinPrecio} nulo no filtra; verdadero deja las tarjetas que quedan sin precio (un modelo, si todas sus
     * variantes quedan sin precio) y falso, las demás. {@code quedanSinPrecio} son los productos que quedan sin precio
     * después del precio de la sede; nulo usa la marca del producto. {@code ids} nulo no filtra; vacío no trae nada.
     */
    record FiltroTarjetas(String texto, UUID categoriaId, boolean activos, Boolean sinPrecio,
                          Collection<UUID> quedanSinPrecio, Collection<UUID> ids) {}

    /**
     * Tarjetas como las de {@link #paraVender}, con filtros que se aplican antes de paginar. El código o el código de
     * barras de un producto que cumple los filtros trae solo su tarjeta, también si es una variante; el código de un
     * modelo, solo la del modelo. En los dos casos {@code exacto} es verdadero.
     */
    Tarjetas tarjetas(FiltroTarjetas filtro, int pagina, int tamano);

    /** Ids de los productos marcados sin precio, activos o no. */
    java.util.Set<UUID> marcadosSinPrecio();

    /** Quién creó el producto o el modelo y cuándo; {@code usuarioId} vacío si no se sabe. */
    record Autoria(UUID usuarioId, OffsetDateTime creadoEn) {}

    /** Autoría de los productos y modelos dados, por su id. Los que no existen no aparecen. */
    Map<UUID, Autoria> autorias(Collection<UUID> ids);

    /** El modelo con todas sus variantes activas; no encontrado si no existe. */
    Tarjeta modeloParaVender(UUID modeloId);

    /** Modelo con sus atributos y variantes. */
    Optional<ModeloInfo> modelo(UUID id);

    /** De los ids dados, los que son modelos existentes. */
    java.util.Set<UUID> modelosExistentes(Collection<UUID> ids);

    /** Cambios del precio base del producto, del más reciente al más antiguo. */
    List<CambioPrecio> historialPrecio(UUID productoId);

    /** Historial del precio de una sede. */
    List<CambioPrecio> historialPrecio(UUID productoId, UUID sedeId);

    /** Anota en el historial un cambio del precio de una sede, que guarda el módulo de precios. */
    void registrarCambioPrecioSede(UUID productoId, UUID sedeId, BigDecimal anterior, BigDecimal nuevo, String origen,
                                   String motivo);
}
