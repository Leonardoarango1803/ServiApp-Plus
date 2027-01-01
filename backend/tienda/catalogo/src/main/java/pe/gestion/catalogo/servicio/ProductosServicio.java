package pe.gestion.catalogo.servicio;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import pe.gestion.catalogo.CatalogoApi;
import pe.gestion.catalogo.datos.Atributo;
import pe.gestion.catalogo.datos.AtributoValor;
import pe.gestion.catalogo.datos.Categoria;
import pe.gestion.catalogo.datos.Modelo;
import pe.gestion.catalogo.datos.PrecioHistorial;
import pe.gestion.catalogo.datos.Presentacion;
import pe.gestion.catalogo.datos.Producto;
import pe.gestion.catalogo.datos.RepositoriosCatalogo.AtributoRepositorio;
import pe.gestion.catalogo.datos.RepositoriosCatalogo.AtributoValorRepositorio;
import pe.gestion.catalogo.datos.RepositoriosCatalogo.CategoriaRepositorio;
import pe.gestion.catalogo.datos.RepositoriosCatalogo.ModeloRepositorio;
import pe.gestion.catalogo.datos.RepositoriosCatalogo.PrecioHistorialRepositorio;
import pe.gestion.catalogo.datos.RepositoriosCatalogo.PresentacionRepositorio;
import pe.gestion.catalogo.datos.RepositoriosCatalogo.ProductoRepositorio;
import pe.gestion.compartido.api.ListasValores;
import pe.gestion.compartido.api.Pagina;
import pe.gestion.compartido.api.VerificadorLimites;
import pe.gestion.compartido.api.VerificadorUsoLista;
import pe.gestion.compartido.api.UsuariosEmpresa;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.seguridad.Costos;
import pe.gestion.compartido.seguridad.UsuarioActual;

/** Productos, códigos de barras, presentaciones y búsqueda. */
@Service
public class ProductosServicio implements CatalogoApi, VerificadorUsoLista {

    public static final String MARGEN_NEGATIVO = "MARGEN_NEGATIVO";

    private static final String PERMISO_PRECIOS = "INVENTARIO:PRECIOS";

    /**
     * Datos de alta o edición. {@code afectacionIgv} es GRAVADO, EXONERADO o INAFECTO: nula, GRAVADO al crear y la
     * actual al editar. Un costo o un precio nulo conserva el actual al editar; al crear, el costo queda en 0 y el
     * producto, sin precio.
     */
    public record Datos(String codigo, String nombre, String descripcion, UUID categoriaId, String unidad,
                        BigDecimal costo, BigDecimal precio, BigDecimal stockMinimo, String rubro,
                        List<String> codigosBarras, String afectacionIgv) {

        public Datos(String codigo, String nombre, String descripcion, UUID categoriaId, String unidad,
                     BigDecimal costo, BigDecimal precio, BigDecimal stockMinimo, String rubro,
                     List<String> codigosBarras) {
            this(codigo, nombre, descripcion, categoriaId, unidad, costo, precio, stockMinimo, rubro, codigosBarras,
                    null);
        }
    }

    private static final Set<String> AFECTACIONES = Set.of(CatalogoApi.GRAVADO, CatalogoApi.EXONERADO,
            CatalogoApi.INAFECTO);

    public record PresentacionVista(UUID id, String nombre, BigDecimal factor) {}

    public record ProductoVista(UUID id, String codigo, String nombre, String descripcion, UUID categoriaId,
                                String unidad, BigDecimal costo, BigDecimal precio, BigDecimal margen,
                                BigDecimal margenPorcentaje, BigDecimal stockMinimo, String rubro, boolean activo,
                                List<String> codigosBarras, List<PresentacionVista> presentaciones,
                                List<String> advertencias, UUID modeloId, List<ValorVariante> atributos,
                                boolean precioPropio, String afectacionIgv, boolean sinPrecio, Autor creadoPor,
                                OffsetDateTime creadoEn) {}

    /** Quién creó el producto; sin nombre si ya no es un usuario activo o si la respuesta no lo busca. */
    public record Autor(UUID id, String nombre) {}

    /** Atributos y valores de la empresa, cargados una vez para armar varias vistas. */
    record Diccionario(Map<UUID, Atributo> atributos, Map<UUID, AtributoValor> valores) {
        static final Diccionario VACIO = new Diccionario(Map.of(), Map.of());
    }

    private final ProductoRepositorio productos;
    private final CategoriaRepositorio categorias;
    private final PresentacionRepositorio presentaciones;
    private final ListasValores listas;
    private final VerificadorLimites limites;
    private final PrecioHistorialRepositorio historial;
    private final ModeloRepositorio modelos;
    private final AtributoRepositorio atributos;
    private final AtributoValorRepositorio valores;
    private final UsuariosEmpresa usuarios;
    @PersistenceContext
    private EntityManager em;

    ProductosServicio(ProductoRepositorio productos, CategoriaRepositorio categorias,
                      PresentacionRepositorio presentaciones, ListasValores listas, VerificadorLimites limites,
                      PrecioHistorialRepositorio historial, ModeloRepositorio modelos, AtributoRepositorio atributos,
                      AtributoValorRepositorio valores, UsuariosEmpresa usuarios) {
        this.usuarios = usuarios;
        this.historial = historial;
        this.modelos = modelos;
        this.atributos = atributos;
        this.valores = valores;
        this.productos = productos;
        this.categorias = categorias;
        this.presentaciones = presentaciones;
        this.listas = listas;
        this.limites = limites;
    }

    // ---------- Vistas ----------

    Diccionario diccionario(Collection<Producto> lista) {
        if (lista.stream().allMatch(p -> p.getValores().isEmpty())) {
            return Diccionario.VACIO;
        }
        return new Diccionario(atributos.findAll().stream().collect(Collectors.toMap(Atributo::getId, a -> a)),
                valores.findAll().stream().collect(Collectors.toMap(AtributoValor::getId, v -> v)));
    }

    /** Valores de la variante en el orden del modelo (el de su combinación). */
    static List<ValorVariante> atributosDe(Producto p, Diccionario d) {
        if (p.getValores().isEmpty()) {
            return List.of();
        }
        List<String> orden = p.getCombinacion() == null ? List.of()
                : Arrays.stream(p.getCombinacion().split(";")).map(x -> x.split("=")[0]).toList();
        List<ValorVariante> lista = new ArrayList<>();
        p.getValores().forEach((atributoId, valorId) -> {
            Atributo a = d.atributos().get(atributoId);
            AtributoValor v = d.valores().get(valorId);
            if (a != null && v != null) {
                lista.add(new ValorVariante(a.getCodigo(), v.getCodigo(), v.getNombre()));
            }
        });
        lista.sort(Comparator.comparingInt(x -> {
            int i = orden.indexOf(x.atributo());
            return i < 0 ? Integer.MAX_VALUE : i;
        }));
        return lista;
    }

    ProductoVista vista(Producto p, boolean conPresentaciones) {
        return vista(p, conPresentaciones, diccionario(List.of(p)));
    }

    ProductoVista vista(Producto p, boolean conPresentaciones, Diccionario d) {
        return vista(p, conPresentaciones, d, Map.of());
    }

    private ProductoVista vista(Producto p, boolean conPresentaciones, Diccionario d, Map<UUID, String> nombres) {
        boolean conCosto = Costos.visiblesEnFicha();
        BigDecimal margen = !conCosto || p.isSinPrecio() ? null : p.getPrecio().subtract(p.getCosto());
        BigDecimal porcentaje = margen != null && p.getCosto().signum() > 0
                ? margen.multiply(BigDecimal.valueOf(100)).divide(p.getCosto(), 2, RoundingMode.HALF_UP)
                : null;
        List<PresentacionVista> pres = conPresentaciones
                ? presentaciones.findByProductoIdOrderByFactorAsc(p.getId()).stream()
                        .map(x -> new PresentacionVista(x.getId(), x.getNombre(), x.getFactor())).toList()
                : null;
        List<String> advertencias = margen != null && margen.signum() < 0 ? List.of(MARGEN_NEGATIVO) : null;
        return new ProductoVista(p.getId(), p.getCodigo(), p.getNombre(), p.getDescripcion(), p.getCategoriaId(),
                p.getUnidad(), conCosto ? p.getCosto() : null, p.precioPuesto(), margen, porcentaje,
                p.getStockMinimo(), p.getRubro(), p.isActivo(), List.copyOf(p.getCodigosBarras()), pres,
                advertencias, p.getModeloId(), atributosDe(p, d), p.isPrecioPropio(), p.getAfectacionIgv(), p.isSinPrecio(),
                p.getCreadoPor() == null ? null : new Autor(p.getCreadoPor(), nombres.get(p.getCreadoPor())),
                p.getCreadoEn());
    }

    static ProductoInfo info(Producto p, Diccionario d) {
        return new ProductoInfo(p.getId(), p.getCodigo(), p.getNombre(), p.getUnidad(), p.getCosto(), p.getPrecio(),
                p.getStockMinimo(), p.isActivo(), p.getCategoriaId(), p.getModeloId(), atributosDe(p, d),
                p.getAfectacionIgv(), p.isSinPrecio());
    }

    List<ProductoInfo> infos(Collection<Producto> lista) {
        Diccionario d = diccionario(lista);
        return lista.stream().map(p -> info(p, d)).toList();
    }

    private ProductoInfo info(Producto p) {
        return info(p, diccionario(List.of(p)));
    }

    /** Texto sin tildes y en minúsculas, como la columna {@code busqueda}. */
    public static String normalizar(String texto) {
        return Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase();
    }

    private Producto entidad(UUID id) {
        return productos.findById(id).orElseThrow(() -> ErrorNegocio.noEncontrado("Producto no encontrado"));
    }

    /**
     * Poner o cambiar el costo o el precio pide su permiso, aunque el valor enviado sea el que ya tiene: así nadie
     * averigua un costo probando valores.
     */
    static void exigirPrecios(BigDecimal costo, BigDecimal precio) {
        if ((costo != null || precio != null) && !UsuarioActual.permisos().contains(PERMISO_PRECIOS)) {
            throw ErrorNegocio.accesoDenegado("ACCESO_DENEGADO", "No tiene permiso para poner costos ni precios");
        }
    }

    // ---------- CRUD ----------

    @Transactional
    public ProductoVista crear(Datos d) {
        exigirPrecios(d.costo(), d.precio());
        if (productos.existsByCodigo(d.codigo())) {
            throw ErrorNegocio.conflicto("Ya existe un producto con el código " + d.codigo()).con("codigo", d.codigo());
        }
        limites.verificar(VerificadorLimites.PRODUCTOS, () -> productos.count());
        Producto p = new Producto(d.codigo());
        p.crearSinPrecio();
        aplicar(p, d);
        return vista(productos.saveAndFlush(p), true);
    }

    @Transactional
    public ProductoVista actualizar(UUID id, Datos d) {
        exigirPrecios(d.costo(), d.precio());
        Producto p = entidad(id);
        if (d.codigo() != null && !d.codigo().equals(p.getCodigo())) {
            throw ErrorNegocio.validacion("codigo", "El código interno no se puede modificar");
        }
        BigDecimal anterior = p.precioPuesto();
        aplicar(p, d);
        if (p.getModeloId() != null) {
            // Una variante toma del modelo su nombre, descripción, categoría y unidad; un precio distinto es propio.
            Modelo m = modelos.findById(p.getModeloId()).orElseThrow();
            p.setNombre(ModelosServicio.nombreVariante(m, atributosDe(p, diccionario(List.of(p)))));
            p.setDescripcion(m.getDescripcion());
            p.setCategoriaId(m.getCategoriaId());
            p.setUnidad(m.getUnidad());
            if (d.precio() != null && (m.isSinPrecio() || p.getPrecio().compareTo(m.getPrecio()) != 0)) {
                p.setPrecioPropio(true);
            }
        }
        if (d.precio() != null && (anterior == null || anterior.compareTo(p.getPrecio()) != 0)) {
            historial.save(new PrecioHistorial(p.getId(), anterior, p.getPrecio(), ORIGEN_CATALOGO, null,
                    UsuarioActual.id().orElse(null)));
        }
        return vista(productos.saveAndFlush(p), true);
    }

    private void aplicar(Producto p, Datos d) {
        if (d.costo() != null && d.costo().signum() < 0) {
            throw ErrorNegocio.validacion("costo", "El costo no puede ser negativo");
        }
        if (d.precio() != null && d.precio().signum() < 0) {
            throw ErrorNegocio.validacion("precio", "El precio no puede ser negativo");
        }
        if (d.stockMinimo() != null && d.stockMinimo().signum() < 0) {
            throw ErrorNegocio.validacion("stockMinimo", "El stock mínimo no puede ser negativo");
        }
        if (d.categoriaId() != null && !categorias.existsById(d.categoriaId())) {
            throw ErrorNegocio.validacion("categoriaId", "Categoría no válida");
        }
        listas.activoRequerido(ListasValores.UNIDAD_MEDIDA, d.unidad(), "unidad");
        String afectacion = afectacion(d.afectacionIgv());
        p.setNombre(d.nombre());
        p.setDescripcion(d.descripcion());
        p.setCategoriaId(d.categoriaId());
        p.setUnidad(d.unidad());
        if (d.costo() != null) {
            p.setCosto(d.costo());
        }
        if (d.precio() != null) {
            p.setPrecio(d.precio());
        }
        p.setStockMinimo(d.stockMinimo() == null ? BigDecimal.ZERO : d.stockMinimo());
        p.setRubro(d.rubro());
        if (afectacion != null) {
            // Solo cambia el producto: los comprobantes ya emitidos guardan su propia afectación.
            p.setAfectacionIgv(afectacion);
        }
        if (d.codigosBarras() != null) {
            Set<String> nuevos = new HashSet<>();
            for (String cb : d.codigosBarras()) {
                if (cb == null || cb.isBlank()) continue;
                String codigo = cb.trim();
                productos.porCodigoBarras(codigo).filter(o -> !o.getId().equals(p.getId())).ifPresent(o -> {
                    throw ErrorNegocio.conflicto("El código de barras " + codigo + " ya pertenece al producto "
                            + o.getCodigo()).con("codigoBarras", codigo);
                });
                if (productos.findByCodigo(codigo).filter(o -> !o.getId().equals(p.getId())).isPresent()) {
                    throw ErrorNegocio.conflicto("El código de barras " + codigo + " coincide con el código de otro producto");
                }
                nuevos.add(codigo);
            }
            p.getCodigosBarras().retainAll(nuevos);
            p.getCodigosBarras().addAll(nuevos);
        }
    }

    /** Afectación al IGV validada (nula si no se indicó); otro valor responde 400 en {@code afectacionIgv}. */
    static String afectacion(String valor) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        String v = valor.trim();
        if (!AFECTACIONES.contains(v)) {
            throw ErrorNegocio.validacion("afectacionIgv", "La afectación al IGV es GRAVADO, EXONERADO o INAFECTO");
        }
        return v;
    }

    @Transactional(readOnly = true)
    public ProductoVista consultar(UUID id) {
        return vista(entidad(id), true);
    }

    @Transactional
    public ProductoVista cambiarEstado(UUID id, boolean activo) {
        Producto p = entidad(id);
        if (activo && p.getModeloId() != null && !modelos.findById(p.getModeloId()).map(Modelo::isActivo).orElse(true)) {
            throw ErrorNegocio.regla("MODELO_INACTIVO", "El modelo de la variante está desactivado");
        }
        p.setActivo(activo);
        return vista(p, true);
    }

    /** Búsqueda paginada por texto (código, nombre o código de barras), categoría con subcategorías y estado. */
    @Transactional(readOnly = true)
    public Pagina<ProductoVista> buscar(String texto, UUID categoriaId, Boolean activo, int pagina, int tamano) {
        return buscar(texto, categoriaId, activo, null, null, pagina, tamano);
    }

    /**
     * Búsqueda paginada: cada palabra del texto debe estar en el código o el nombre (sin tildes ni mayúsculas, que
     * en una variante incluye el modelo y sus valores), o el texto completo es un código de barras. La lista de los
     * que esperan precio trae además el nombre de quien creó cada producto.
     */
    @Transactional(readOnly = true)
    public Pagina<ProductoVista> buscar(String texto, UUID categoriaId, Boolean activo, UUID modeloId,
                                        Boolean sinPrecio, int pagina, int tamano) {
        Specification<Producto> spec = (root, q, cb) -> cb.conjunction();
        if (texto != null && !texto.isBlank()) {
            String t = texto.trim();
            List<String> palabras = Arrays.stream(normalizar(t).split("\\s+")).filter(x -> !x.isBlank())
                    .map(x -> "%" + x.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%")
                    .toList();
            spec = spec.and((root, q, cb) -> {
                var sub = q.subquery(UUID.class);
                var p2 = sub.from(Producto.class);
                var barras = p2.join("codigosBarras");
                sub.select(p2.get("id")).where(cb.equal(barras, t));
                var todas = cb.and(palabras.stream().map(w -> cb.like(root.get("busqueda"), w, '\\'))
                        .toArray(jakarta.persistence.criteria.Predicate[]::new));
                return cb.or(todas, root.get("id").in(sub));
            });
        }
        if (modeloId != null) {
            spec = spec.and((root, q, cb) -> cb.equal(root.get("modeloId"), modeloId));
        }
        if (categoriaId != null) {
            Set<UUID> ids = descendientes(categoriaId);
            spec = spec.and((root, q, cb) -> root.get("categoriaId").in(ids));
        }
        if (activo != null) {
            spec = spec.and((root, q, cb) -> cb.equal(root.get("activo"), activo));
        }
        if (sinPrecio != null) {
            spec = spec.and((root, q, cb) -> cb.equal(root.get("sinPrecio"), sinPrecio));
        }
        int t = Math.min(Math.max(tamano, 1), 200);
        var resultado = productos.findAll(spec, PageRequest.of(Math.max(pagina, 0), t, Sort.by("nombre", "codigo")));
        Diccionario d = diccionario(resultado.getContent());
        Map<UUID, String> nombres = Boolean.TRUE.equals(sinPrecio) && resultado.hasContent()
                ? usuarios.activos().stream().collect(Collectors.toMap(UsuariosEmpresa.Destinatario::id,
                        UsuariosEmpresa.Destinatario::nombre))
                : Map.of();
        return Pagina.de(resultado, p -> vista(p, false, d, nombres));
    }

    // ---------- Búsqueda para vender ----------

    /** Nombre normalizado en la base, como la columna {@code busqueda} pero sin el código. */
    private static final String NOMBRE = "lower(translate(p.nombre, 'ÁÉÍÓÚÜÑáéíóúüñ', 'AEIOUUNaeiouun'))";

    @Override
    @Transactional(readOnly = true)
    public Tarjetas paraVender(String texto, UUID categoriaId, int pagina, int tamano) {
        int tam = Math.min(Math.max(tamano, 1), 60);
        int pag = Math.min(Math.max(pagina, 0), 100_000);
        String t = textoBuscado(texto);
        if (!t.isEmpty()) {
            Optional<Producto> exacto = productos.findByCodigo(t).filter(Producto::isActivo)
                    .or(() -> productos.porCodigoBarras(t).filter(Producto::isActivo));
            if (exacto.isPresent()) {
                ProductoInfo p = info(exacto.get());
                return new Tarjetas(List.of(suelto(p)), 1, 0, tam, true);
            }
        }
        Map<String, Object> valoresFiltro = new LinkedHashMap<>();
        String filtro = filtroTarjetas(new StringBuilder("p.activo"), t, categoriaId, valoresFiltro);
        return paginarTarjetas(filtro, valoresFiltro, true, pag, tam);
    }

    /** El texto de una búsqueda por tarjetas, sin espacios a los lados; error de validación si es largo o raro. */
    private static String textoBuscado(String texto) {
        String t = texto == null ? "" : texto.trim();
        if (t.length() > MAX_TEXTO) {
            throw ErrorNegocio.validacion("q", "El texto admite hasta " + MAX_TEXTO + " caracteres");
        }
        if (t.chars().anyMatch(Character::isISOControl)) {
            throw ErrorNegocio.validacion("q", "El texto tiene caracteres no válidos");
        }
        return t;
    }

    @Override
    @Transactional(readOnly = true)
    public Tarjetas tarjetas(FiltroTarjetas f, int pagina, int tamano) {
        int tam = Math.min(Math.max(tamano, 1), MAX_TARJETAS);
        int pag = Math.min(Math.max(pagina, 0), 100_000);
        String t = textoBuscado(f.texto());
        if (f.ids() != null && f.ids().isEmpty()) {
            return new Tarjetas(List.of(), 0, pag, tam, false);
        }
        if (!t.isEmpty()) {
            // Lo leído con el lector va solo si cumple los filtros: una variante como su propia tarjeta, con su precio.
            Optional<Producto> leido = productos.findByCodigo(t).or(() -> productos.porCodigoBarras(t));
            if (leido.isPresent()) {
                Map<String, Object> v = new LinkedHashMap<>();
                String filtro = filtroTarjetas(base(f, true, v), "", f.categoriaId(), v) + " AND p.id = :leido";
                v.put("leido", leido.get().getId());
                if (contar("SELECT count(*) FROM producto p WHERE " + filtro, v) > 0) {
                    return new Tarjetas(List.of(suelto(info(leido.get()))), 1, 0, tam, true);
                }
            }
            Optional<Modelo> modelo = modelos.findByCodigo(t);
            if (modelo.isPresent()) {
                Map<String, Object> v = new LinkedHashMap<>();
                String filtro = filtroTarjetas(base(f, false, v), "", f.categoriaId(), v)
                        + " AND p.modelo_id = :modelo";
                v.put("modelo", modelo.get().getId());
                Tarjetas delModelo = paginarTarjetas(filtro, v, f.activos(), 0, tam);
                if (delModelo.total() > 0) {
                    return new Tarjetas(delModelo.contenido(), delModelo.total(), 0, tam, true);
                }
            }
        }
        Map<String, Object> valores = new LinkedHashMap<>();
        return paginarTarjetas(filtroTarjetas(base(f, false, valores), t, f.categoriaId(), valores), valores,
                f.activos(), pag, tam);
    }

    /**
     * Estado, precio e ids de {@link #tarjetas}, fila por fila. Un modelo va según su propio estado y, si está activo,
     * solo con sus variantes activas. Sin precio es una condición de la tarjeta: en un modelo, todas sus variantes del
     * estado pedido; {@code comoProducto} la evalúa en el producto, para una variante leída con el lector.
     */
    private static StringBuilder base(FiltroTarjetas f, boolean comoProducto, Map<String, Object> valores) {
        StringBuilder filtro = new StringBuilder(f.activos()
                ? "p.activo AND (p.modelo_id IS NULL OR EXISTS (SELECT 1 FROM modelo mo WHERE mo.id = p.modelo_id "
                        + "AND mo.activo))"
                : "(CASE WHEN p.modelo_id IS NULL THEN NOT p.activo ELSE EXISTS (SELECT 1 FROM modelo mo "
                        + "WHERE mo.id = p.modelo_id AND NOT mo.activo) END)");
        if (f.sinPrecio() != null) {
            if (f.quedanSinPrecio() != null) {
                valores.put("quedan", arreglo(f.quedanSinPrecio()));
            }
            String propio = sinPrecioDe("p", f);
            // Alguna variante del estado pedido tiene precio: el modelo tiene precio.
            String conPrecio = "EXISTS (SELECT 1 FROM producto v WHERE v.modelo_id = p.modelo_id AND "
                    + (f.activos() ? "v.activo" : "true") + " AND NOT (" + sinPrecioDe("v", f) + "))";
            String sinPrecio = comoProducto ? propio
                    : "(CASE WHEN p.modelo_id IS NULL THEN " + propio + " ELSE NOT " + conPrecio + " END)";
            filtro.append(" AND ").append(f.sinPrecio() ? sinPrecio : "NOT " + sinPrecio);
        }
        if (f.ids() != null) {
            // Como arreglo: una lista larga no choca con el límite de parámetros de la consulta.
            filtro.append(" AND p.id = ANY(cast(:ids AS uuid[]))");
            valores.put("ids", arreglo(f.ids()));
        }
        return filtro;
    }

    private static String sinPrecioDe(String alias, FiltroTarjetas f) {
        return f.quedanSinPrecio() == null ? alias + ".sin_precio"
                : alias + ".id = ANY(cast(:quedan AS uuid[]))";
    }

    /** Ids como literal de arreglo de PostgreSQL, para {@code cast(:x AS uuid[])}. */
    private static String arreglo(Collection<UUID> ids) {
        return ids.stream().map(UUID::toString).collect(Collectors.joining(",", "{", "}"));
    }

    @Override
    @Transactional(readOnly = true)
    public Set<UUID> marcadosSinPrecio() {
        return new HashSet<>(productos.marcadosSinPrecio());
    }

    private long contar(String sql, Map<String, Object> valores) {
        Query q = em.createNativeQuery(sql);
        valores.forEach(q::setParameter);
        return ((Number) q.getSingleResult()).longValue();
    }

    /** Cuenta y pagina por tarjeta: cada modelo cuenta una sola vez, con sus variantes activas o inactivas. */
    private Tarjetas paginarTarjetas(String filtro, Map<String, Object> valoresFiltro, boolean activos, int pag,
                                     int tam) {
        Query cuenta = em.createNativeQuery("SELECT count(DISTINCT coalesce(p.modelo_id, p.id)) FROM producto p WHERE "
                + filtro);
        // La clave desempata los nombres iguales: sin ella una tarjeta podría salir en dos páginas.
        Query consulta = em.createNativeQuery("SELECT coalesce(p.modelo_id, p.id) AS clave, "
                + "string_agg(cast(p.id AS text), ',') FROM producto p LEFT JOIN modelo m ON m.id = p.modelo_id WHERE "
                + filtro + " GROUP BY 1 ORDER BY min(lower(coalesce(m.nombre, p.nombre))), 1");
        valoresFiltro.forEach((k, v) -> {
            cuenta.setParameter(k, v);
            consulta.setParameter(k, v);
        });
        long total = ((Number) cuenta.getSingleResult()).longValue();
        if (total == 0) {
            return new Tarjetas(List.of(), 0, pag, tam, false);
        }
        @SuppressWarnings("unchecked")
        List<Object[]> filas = consulta.setFirstResult(pag * tam).setMaxResults(tam).getResultList();
        Map<UUID, Set<UUID>> coinciden = new LinkedHashMap<>();
        for (Object[] f : filas) {
            coinciden.put((UUID) f[0], Arrays.stream(((String) f[1]).split(",")).map(UUID::fromString)
                    .collect(Collectors.toSet()));
        }
        return new Tarjetas(tarjetas(coinciden, activos), total, pag, tam, false);
    }

    /** Agrega al filtro dado la categoría con sus subcategorías y cada palabra del texto. */
    private String filtroTarjetas(StringBuilder filtro, String texto, UUID categoriaId,
                                  Map<String, Object> valoresFiltro) {
        if (categoriaId != null) {
            filtro.append(" AND p.categoria_id IN (:categorias)");
            valoresFiltro.put("categorias", descendientes(categoriaId));
        }
        int i = 0;
        for (String palabra : normalizar(texto).split("\\s+")) {
            if (palabra.isBlank()) continue;
            String nombre = "w" + i++;
            if (palabra.length() == 1 && Character.isLetterOrDigit(palabra.charAt(0))) {
                filtro.append(" AND ").append(NOMBRE).append(" ~ :").append(nombre);
                valoresFiltro.put(nombre, "(^|[^a-z0-9])" + palabra + "([^a-z0-9]|$)");
            } else {
                filtro.append(" AND p.busqueda LIKE :").append(nombre);
                valoresFiltro.put(nombre, "%" + palabra.replace("\\", "\\\\").replace("%", "\\%")
                        .replace("_", "\\_") + "%");
            }
        }
        return filtro.toString();
    }

    /** Arma las tarjetas en el orden dado; las claves son ids de modelos o de productos sueltos. */
    private List<Tarjeta> tarjetas(Map<UUID, Set<UUID>> coinciden, boolean activos) {
        Map<UUID, Modelo> deModelo = modelos.findByIdIn(coinciden.keySet()).stream()
                .collect(Collectors.toMap(Modelo::getId, Function.identity()));
        // Un modelo activo va con sus variantes activas; uno inactivo, con todas.
        List<Producto> lista = new ArrayList<>(deModelo.isEmpty() ? List.of() : activos
                ? productos.findByModeloIdInAndActivoTrueOrderByCodigoAsc(deModelo.keySet())
                : productos.findByModeloIdInOrderByCodigoAsc(deModelo.keySet()));
        lista.addAll(productos.findAllById(coinciden.keySet().stream().filter(k -> !deModelo.containsKey(k)).toList()));
        Map<UUID, List<ProductoInfo>> porClave = infos(lista).stream()
                .collect(Collectors.groupingBy(p -> deModelo.containsKey(p.modeloId()) ? p.modeloId() : p.id()));
        // Una clave cuyos productos ya no están (cambiaron entre las dos lecturas) se descarta.
        return coinciden.entrySet().stream().filter(x -> porClave.containsKey(x.getKey())).map(x -> {
            List<ProductoInfo> variantes = porClave.get(x.getKey());
            Modelo m = deModelo.get(x.getKey());
            return m == null ? suelto(variantes.getFirst())
                    : new Tarjeta(m.getId(), m.getCodigo(), m.getNombre(), variantes, x.getValue(), m.isActivo());
        }).toList();
    }

    private static Tarjeta suelto(ProductoInfo p) {
        return new Tarjeta(null, p.codigo(), p.nombre(), List.of(p), Set.of(p.id()), p.activo());
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, Autoria> autorias(Collection<UUID> ids) {
        if (ids == null || ids.isEmpty()) {
            return Map.of();
        }
        Map<UUID, Autoria> resultado = new java.util.HashMap<>();
        productos.findAllById(ids).forEach(p -> resultado.put(p.getId(), new Autoria(p.getCreadoPor(), p.getCreadoEn())));
        modelos.findAllById(ids).forEach(m -> resultado.put(m.getId(), new Autoria(m.getCreadoPor(), m.getCreadoEn())));
        return resultado;
    }

    @Override
    @Transactional(readOnly = true)
    public Tarjeta modeloParaVender(UUID modeloId) {
        Modelo m = modelos.findById(modeloId).orElseThrow(() -> ErrorNegocio.noEncontrado("Modelo no encontrado"));
        List<ProductoInfo> variantes = infos(productos.findByModeloIdInAndActivoTrueOrderByCodigoAsc(List.of(modeloId)));
        return new Tarjeta(m.getId(), m.getCodigo(), m.getNombre(), variantes,
                variantes.stream().map(ProductoInfo::id).collect(Collectors.toSet()));
    }

    private Set<UUID> descendientes(UUID raiz) {
        if (!categorias.existsById(raiz)) {
            throw ErrorNegocio.validacion("categoriaId", "Categoría no válida");
        }
        Map<UUID, List<UUID>> hijos = categorias.findAll().stream().filter(c -> c.getPadreId() != null)
                .collect(Collectors.groupingBy(Categoria::getPadreId,
                        Collectors.mapping(Categoria::getId, Collectors.toList())));
        Set<UUID> resultado = new HashSet<>();
        List<UUID> pendientes = new ArrayList<>(List.of(raiz));
        while (!pendientes.isEmpty()) {
            UUID actual = pendientes.removeLast();
            if (resultado.add(actual)) {
                pendientes.addAll(hijos.getOrDefault(actual, List.of()));
            }
        }
        return resultado;
    }

    // ---------- Presentaciones ----------

    @Transactional
    public PresentacionVista agregarPresentacion(UUID productoId, String nombre, BigDecimal factor) {
        entidad(productoId);
        if (factor == null || factor.signum() <= 0) {
            throw ErrorNegocio.validacion("factor", "El factor de conversión debe ser mayor que cero");
        }
        if (presentaciones.existsByProductoIdAndNombreIgnoreCase(productoId, nombre)) {
            throw ErrorNegocio.conflicto("El producto ya tiene la presentación " + nombre);
        }
        Presentacion p = presentaciones.save(new Presentacion(productoId, nombre, factor));
        return new PresentacionVista(p.getId(), p.getNombre(), p.getFactor());
    }

    @Transactional
    public void eliminarPresentacion(UUID productoId, UUID presentacionId) {
        Presentacion p = presentaciones.findById(presentacionId).filter(x -> x.getProductoId().equals(productoId))
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Presentación no encontrada"));
        presentaciones.delete(p);
    }

    // ---------- CatalogoApi ----------

    @Override
    @Transactional(readOnly = true)
    public Optional<ProductoInfo> producto(UUID id) {
        return productos.findById(id).map(this::info);
    }

    @Override
    @Transactional(readOnly = true)
    public ProductoInfo activoRequerido(UUID id, String campo) {
        if (id == null) {
            throw ErrorNegocio.validacion(campo, "El producto es obligatorio");
        }
        Producto p = productos.findById(id)
                .orElseThrow(() -> ErrorNegocio.validacion(campo, "Producto no encontrado: " + id));
        if (!p.isActivo()) {
            throw ErrorNegocio.regla("PRODUCTO_INACTIVO", "El producto " + p.getCodigo() + " está desactivado")
                    .con("productoId", id);
        }
        return info(p);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ProductoInfo> porCodigo(String codigo) {
        if (codigo == null || codigo.isBlank()) {
            return Optional.empty();
        }
        String c = codigo.trim();
        return productos.findByCodigo(c).or(() -> productos.porCodigoBarras(c)).map(this::info);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, ProductoInfo> productos(Collection<UUID> ids) {
        return infos(productos.findAllById(ids)).stream()
                .collect(Collectors.toMap(ProductoInfo::id, Function.identity()));
    }

    @Override
    @Transactional(readOnly = true)
    public List<ProductoInfo> conStockMinimo() {
        return infos(productos.conStockMinimo());
    }

    @Override
    @Transactional(readOnly = true)
    public BigDecimal factorPresentacion(UUID productoId, UUID presentacionId) {
        if (presentacionId == null) {
            return BigDecimal.ONE;
        }
        return presentaciones.findById(presentacionId).filter(x -> x.getProductoId().equals(productoId))
                .map(Presentacion::getFactor)
                .orElseThrow(() -> ErrorNegocio.validacion("presentacionId", "Presentación no válida para el producto"));
    }

    @Override
    @Transactional
    public void actualizarCosto(UUID productoId, BigDecimal costo) {
        productos.findById(productoId).ifPresent(p -> p.setCosto(costo));
    }

    @Override
    @Transactional(readOnly = true)
    public List<ProductoInfo> activos() {
        return infos(productos.findByActivoTrueOrderByNombreAsc());
    }

    @Override
    @Transactional(readOnly = true)
    public List<CategoriaInfo> categorias() {
        return categorias.findAll().stream()
                .map(c -> new CategoriaInfo(c.getId(), c.getNombre(), c.getPadreId(), c.isActivo())).toList();
    }

    @Override
    @Transactional
    public boolean cambiarPrecio(UUID productoId, BigDecimal precio, String origen, String motivo) {
        if (precio == null || precio.signum() < 0) {
            throw ErrorNegocio.validacion("precio", "El precio no puede ser negativo");
        }
        Producto p = entidad(productoId);
        BigDecimal nuevo = precio.setScale(2, RoundingMode.HALF_UP);
        BigDecimal anterior = p.precioPuesto();
        if (anterior != null && anterior.compareTo(nuevo) == 0) {
            return false;
        }
        p.setPrecio(nuevo);
        if (p.getModeloId() != null && !ORIGEN_MODELO.equals(origen)) {
            p.setPrecioPropio(true);
        }
        historial.save(new PrecioHistorial(productoId, anterior, nuevo, origen, motivo, UsuarioActual.id().orElse(null)));
        return true;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ModeloInfo> modelo(UUID id) {
        return modelos.findById(id).map(m -> {
            List<AtributoInfo> attrs = m.atributoIds().stream().map(atributos::findById).flatMap(Optional::stream)
                    .map(a -> new AtributoInfo(a.getId(), a.getCodigo(), a.getNombre(),
                            valores.findByAtributoIdOrderByOrdenAscNombreAsc(a.getId()).stream()
                                    .map(v -> new ValorInfo(v.getId(), v.getCodigo(), v.getNombre(), v.getOrden(),
                                            v.isActivo()))
                                    .toList()))
                    .toList();
            return new ModeloInfo(m.getId(), m.getCodigo(), m.getNombre(), m.isActivo(), attrs,
                    infos(productos.findByModeloIdOrderByCodigoAsc(id)));
        });
    }

    @Override
    @Transactional(readOnly = true)
    public Set<UUID> modelosExistentes(Collection<UUID> ids) {
        if (ids == null || ids.isEmpty()) {
            return Set.of();
        }
        return modelos.findByIdIn(ids).stream().map(Modelo::getId).collect(Collectors.toSet());
    }

    @Override
    @Transactional(readOnly = true)
    public List<CambioPrecio> historialPrecio(UUID productoId) {
        return historial.findByProductoIdOrderByRegistradoEnDesc(productoId).stream().map(ProductosServicio::cambio)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<CambioPrecio> historialPrecio(UUID productoId, UUID sedeId) {
        return historial.findByProductoIdAndSedeIdOrderByRegistradoEnDesc(productoId, sedeId).stream()
                .map(ProductosServicio::cambio).toList();
    }

    private static CambioPrecio cambio(PrecioHistorial h) {
        return new CambioPrecio(h.getId(), h.getAnterior(), h.getNuevo(), h.getOrigen(), h.getMotivo(),
                h.getUsuarioId(), h.getRegistradoEn(), h.getSedeId());
    }

    @Override
    @Transactional
    public void registrarCambioPrecioSede(UUID productoId, UUID sedeId, BigDecimal anterior, BigDecimal nuevo,
                                          String origen, String motivo) {
        historial.save(new PrecioHistorial(productoId, sedeId, anterior, nuevo, origen, motivo,
                UsuarioActual.id().orElse(null)));
    }

    @Override
    @Transactional(readOnly = true)
    public boolean enUso(String lista, String codigo) {
        return ListasValores.UNIDAD_MEDIDA.equals(lista) && productos.existsByUnidad(codigo);
    }
}
