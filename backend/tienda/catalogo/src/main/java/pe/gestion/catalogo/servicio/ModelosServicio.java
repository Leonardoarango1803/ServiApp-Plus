package pe.gestion.catalogo.servicio;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.catalogo.CatalogoApi;
import pe.gestion.catalogo.CatalogoApi.ValorVariante;
import pe.gestion.catalogo.datos.Atributo;
import pe.gestion.catalogo.datos.AtributoValor;
import pe.gestion.catalogo.datos.Modelo;
import pe.gestion.catalogo.datos.PrecioHistorial;
import pe.gestion.catalogo.datos.Producto;
import pe.gestion.catalogo.datos.RepositoriosCatalogo.AtributoRepositorio;
import pe.gestion.catalogo.datos.RepositoriosCatalogo.AtributoValorRepositorio;
import pe.gestion.catalogo.datos.RepositoriosCatalogo.CategoriaRepositorio;
import pe.gestion.catalogo.datos.RepositoriosCatalogo.ModeloRepositorio;
import pe.gestion.catalogo.datos.RepositoriosCatalogo.PrecioHistorialRepositorio;
import pe.gestion.catalogo.datos.RepositoriosCatalogo.ProductoRepositorio;
import pe.gestion.catalogo.servicio.ProductosServicio.Diccionario;
import pe.gestion.catalogo.servicio.ProductosServicio.ProductoVista;
import pe.gestion.compartido.api.ListasValores;
import pe.gestion.compartido.api.VerificadorLimites;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.seguridad.Costos;
import pe.gestion.compartido.seguridad.UsuarioActual;

/** Modelos de producto, generación de variantes y herencia del modelo a sus variantes. */
@Service
public class ModelosServicio {

    public static final int MAX_ATRIBUTOS = 3;
    public static final int MAX_GENERACION = 200;
    public static final String DEMASIADAS_VARIANTES = "DEMASIADAS_VARIANTES";
    public static final String MODELO_CON_VARIANTES = "MODELO_CON_VARIANTES";
    public static final String MODELO_SIN_PRECIO = "MODELO_SIN_PRECIO";
    public static final String MODELO_INACTIVO = "MODELO_INACTIVO";
    public static final String CODIGO_EXISTENTE = "CODIGO_EXISTENTE";
    public static final String CODIGO_LARGO = "CODIGO_LARGO";
    public static final String LIMITE_PLAN = "LIMITE_PLAN";

    /**
     * Datos de alta o edición. {@code afectacionIgv} es GRAVADO, EXONERADO o INAFECTO: nula, GRAVADO al crear y la
     * actual al editar.
     */
    public record Datos(String codigo, String nombre, String descripcion, UUID categoriaId, String unidad,
                        BigDecimal costo, BigDecimal precio, List<String> atributos, String afectacionIgv) {

        public Datos(String codigo, String nombre, String descripcion, UUID categoriaId, String unidad,
                     BigDecimal costo, BigDecimal precio, List<String> atributos) {
            this(codigo, nombre, descripcion, categoriaId, unidad, costo, precio, atributos, null);
        }
    }

    public record AtributoVista(UUID id, String codigo, String nombre) {}

    public record ModeloVista(UUID id, String codigo, String nombre, String descripcion, UUID categoriaId,
                              String unidad, BigDecimal costo, BigDecimal precio, boolean activo,
                              List<AtributoVista> atributos, long cantidadVariantes, List<ProductoVista> variantes,
                              String afectacionIgv, boolean sinPrecio) {}

    /** Combinación que no se creó, con su motivo. */
    public record Omitida(String combinacion, String codigo, String motivo) {}

    public record Generacion(List<ProductoVista> creadas, List<Omitida> omitidas) {}

    private final ModeloRepositorio modelos;
    private final ProductoRepositorio productos;
    private final AtributoRepositorio atributos;
    private final AtributoValorRepositorio valores;
    private final CategoriaRepositorio categorias;
    private final PrecioHistorialRepositorio historial;
    private final ProductosServicio productosServicio;
    private final ListasValores listas;
    private final VerificadorLimites limites;

    ModelosServicio(ModeloRepositorio modelos, ProductoRepositorio productos, AtributoRepositorio atributos,
                    AtributoValorRepositorio valores, CategoriaRepositorio categorias,
                    PrecioHistorialRepositorio historial, ProductosServicio productosServicio, ListasValores listas,
                    VerificadorLimites limites) {
        this.modelos = modelos;
        this.productos = productos;
        this.atributos = atributos;
        this.valores = valores;
        this.categorias = categorias;
        this.historial = historial;
        this.productosServicio = productosServicio;
        this.listas = listas;
        this.limites = limites;
    }

    /** Nombre de una variante: el del modelo seguido de los nombres de sus valores. */
    static String nombreVariante(Modelo m, List<ValorVariante> valores) {
        StringBuilder sb = new StringBuilder(m.getNombre());
        valores.forEach(v -> sb.append(' ').append(v.nombre()));
        return sb.toString();
    }

    // ---------- Vistas ----------

    private ModeloVista vista(Modelo m, boolean conVariantes) {
        List<AtributoVista> attrs = m.atributoIds().stream().map(atributos::findById).flatMap(Optional::stream)
                .map(a -> new AtributoVista(a.getId(), a.getCodigo(), a.getNombre())).toList();
        List<ProductoVista> variantes = null;
        long cantidad;
        if (conVariantes) {
            List<Producto> lista = productos.findByModeloIdOrderByCodigoAsc(m.getId());
            Diccionario d = productosServicio.diccionario(lista);
            variantes = lista.stream().map(p -> productosServicio.vista(p, false, d)).toList();
            cantidad = lista.size();
        } else {
            cantidad = productos.countByModeloId(m.getId());
        }
        return new ModeloVista(m.getId(), m.getCodigo(), m.getNombre(), m.getDescripcion(), m.getCategoriaId(),
                m.getUnidad(), Costos.visiblesEnFicha() ? m.getCosto() : null,
                m.isSinPrecio() ? null : m.getPrecio(), m.isActivo(), attrs, cantidad, variantes,
                m.getAfectacionIgv(), m.isSinPrecio());
    }

    private Modelo entidad(UUID id) {
        return modelos.findById(id).orElseThrow(() -> ErrorNegocio.noEncontrado("Modelo no encontrado"));
    }

    @Transactional(readOnly = true)
    public List<ModeloVista> listar(String texto) {
        String t = texto == null || texto.isBlank() ? null : ProductosServicio.normalizar(texto.trim());
        return modelos.findAllByOrderByNombreAsc().stream()
                .filter(m -> t == null || ProductosServicio.normalizar(m.getCodigo() + " " + m.getNombre()).contains(t))
                .map(m -> vista(m, false)).toList();
    }

    @Transactional(readOnly = true)
    public ModeloVista consultar(UUID id) {
        return vista(entidad(id), true);
    }

    // ---------- Alta y edición ----------

    @Transactional
    public ModeloVista crear(Datos d) {
        ProductosServicio.exigirPrecios(d.costo(), d.precio());
        if (d.codigo() == null || d.codigo().isBlank()) {
            throw ErrorNegocio.validacion("codigo", "El código es obligatorio");
        }
        String codigo = d.codigo().trim();
        if (modelos.existsByCodigo(codigo)) {
            throw ErrorNegocio.conflicto("Ya existe un modelo con el código " + codigo);
        }
        Modelo m = new Modelo(codigo);
        m.crearSinPrecio();
        aplicar(m, d);
        List<UUID> ids = atributosValidos(d.atributos());
        for (int i = 0; i < ids.size(); i++) {
            m.getAtributos().add(new Modelo.AtributoModelo(ids.get(i), (short) (i + 1)));
        }
        return vista(modelos.saveAndFlush(m), true);
    }

    @Transactional
    public ModeloVista actualizar(UUID id, Datos d) {
        ProductosServicio.exigirPrecios(d.costo(), d.precio());
        Modelo m = entidad(id);
        if (d.codigo() != null && !d.codigo().trim().equals(m.getCodigo())) {
            throw ErrorNegocio.validacion("codigo", "El código del modelo no se puede modificar");
        }
        if (d.atributos() != null) {
            List<UUID> ids = atributosValidos(d.atributos());
            if (!ids.equals(m.atributoIds())) {
                if (productos.countByModeloId(id) > 0) {
                    throw new ErrorNegocio(org.springframework.http.HttpStatus.CONFLICT, MODELO_CON_VARIANTES,
                            "El modelo ya tiene variantes: sus atributos no se pueden cambiar").con("modeloId", id);
                }
                m.getAtributos().clear();
                for (int i = 0; i < ids.size(); i++) {
                    m.getAtributos().add(new Modelo.AtributoModelo(ids.get(i), (short) (i + 1)));
                }
            }
        }
        String afectacionAnterior = m.getAfectacionIgv();
        aplicar(m, d);
        heredar(m, afectacionAnterior, d.costo() != null, d.precio() != null);
        return vista(modelos.saveAndFlush(m), true);
    }

    private void aplicar(Modelo m, Datos d) {
        if (d.nombre() == null || d.nombre().isBlank() || d.nombre().trim().length() > 160) {
            throw ErrorNegocio.validacion("nombre", "El nombre es obligatorio y tiene hasta 160 caracteres");
        }
        if (d.costo() != null && d.costo().signum() < 0) {
            throw ErrorNegocio.validacion("costo", "El costo no puede ser negativo");
        }
        if (d.precio() != null && d.precio().signum() < 0) {
            throw ErrorNegocio.validacion("precio", "El precio no puede ser negativo");
        }
        if (d.categoriaId() != null && !categorias.existsById(d.categoriaId())) {
            throw ErrorNegocio.validacion("categoriaId", "Categoría no válida");
        }
        listas.activoRequerido(ListasValores.UNIDAD_MEDIDA, d.unidad(), "unidad");
        String afectacion = ProductosServicio.afectacion(d.afectacionIgv());
        if (afectacion != null) {
            m.setAfectacionIgv(afectacion);
        }
        m.setNombre(d.nombre().trim());
        m.setDescripcion(d.descripcion());
        m.setCategoriaId(d.categoriaId());
        m.setUnidad(d.unidad());
        if (d.costo() != null) {
            m.setCosto(d.costo());
        }
        if (d.precio() != null) {
            m.setPrecio(d.precio().setScale(2, java.math.RoundingMode.HALF_UP));
        }
    }

    private List<UUID> atributosValidos(List<String> codigos) {
        if (codigos == null || codigos.isEmpty() || codigos.size() > MAX_ATRIBUTOS) {
            throw ErrorNegocio.validacion("atributos", "Indique de 1 a " + MAX_ATRIBUTOS + " atributos");
        }
        List<UUID> ids = new ArrayList<>();
        for (String c : codigos) {
            Atributo a = atributos.findByCodigo(c == null ? "" : c.trim())
                    .orElseThrow(() -> ErrorNegocio.validacion("atributos", "Atributo no encontrado: " + c));
            if (ids.contains(a.getId())) {
                throw ErrorNegocio.validacion("atributos", "Atributo repetido: " + c);
            }
            ids.add(a.getId());
        }
        return ids;
    }

    /**
     * Lleva a las variantes la categoría, unidad, descripción y nombre del modelo, y su
     * afectación al IGV si cambió: la toman las variantes que tenían la del modelo; una variante a la que se le cambió
     * la afectación conserva la suya. Si la edición trae el precio, lo toman las que no tienen uno propio; si trae el
     * costo, las que todavía no tienen costo.
     */
    private void heredar(Modelo m, String afectacionAnterior, boolean conCosto, boolean conPrecio) {
        boolean afectacionCambio = !m.getAfectacionIgv().equals(afectacionAnterior);
        List<Producto> lista = productos.findByModeloIdOrderByCodigoAsc(m.getId());
        Diccionario d = productosServicio.diccionario(lista);
        for (Producto p : lista) {
            p.setNombre(nombreVariante(m, ProductosServicio.atributosDe(p, d)));
            p.setDescripcion(m.getDescripcion());
            p.setCategoriaId(m.getCategoriaId());
            p.setUnidad(m.getUnidad());
            if (afectacionCambio && afectacionAnterior.equals(p.getAfectacionIgv())) {
                p.setAfectacionIgv(m.getAfectacionIgv());
            }
            if (conCosto && p.getCosto().signum() == 0) {
                p.setCosto(m.getCosto());
            }
            if (conPrecio && !p.isPrecioPropio()) {
                cambiarPrecioHeredado(p, m.getPrecio());
            }
        }
    }

    private void cambiarPrecioHeredado(Producto p, BigDecimal nuevo) {
        BigDecimal anterior = p.precioPuesto();
        if (anterior == null || anterior.compareTo(nuevo) != 0) {
            p.setPrecio(nuevo);
            historial.save(new PrecioHistorial(p.getId(), anterior, nuevo, CatalogoApi.ORIGEN_MODELO, null,
                    UsuarioActual.id().orElse(null)));
        }
    }

    /** Vuelve a armar el nombre de las variantes que usan el valor (al renombrarlo). */
    @Transactional
    public void renombrarVariantesConValor(UUID valorId) {
        Map<UUID, Modelo> cache = new LinkedHashMap<>();
        List<Producto> lista = productos.findAllById(productos.conValor(valorId));
        Diccionario d = productosServicio.diccionario(lista);
        for (Producto p : lista) {
            Modelo m = cache.computeIfAbsent(p.getModeloId(), this::entidad);
            p.setNombre(nombreVariante(m, ProductosServicio.atributosDe(p, d)));
        }
    }

    @Transactional
    public ModeloVista cambiarEstado(UUID id, boolean activo) {
        Modelo m = entidad(id);
        m.setActivo(activo);
        if (!activo) {
            productos.findByModeloIdOrderByCodigoAsc(id).forEach(p -> p.setActivo(false));
        }
        return vista(m, true);
    }

    /** Fija el precio propio de una variante o, con {@code precio} nulo, lo quita y vuelve al del modelo. */
    @Transactional
    public ProductoVista precioVariante(UUID modeloId, UUID productoId, BigDecimal precio) {
        Modelo m = entidad(modeloId);
        Producto p = productos.findById(productoId).filter(x -> modeloId.equals(x.getModeloId()))
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Variante no encontrada en el modelo"));
        if (precio == null) {
            if (m.isSinPrecio()) {
                throw ErrorNegocio.regla(MODELO_SIN_PRECIO,
                        "El modelo no tiene precio: sin el suyo, la variante quedaría sin precio").con("modeloId", modeloId);
            }
            p.setPrecioPropio(false);
            cambiarPrecioHeredado(p, m.getPrecio());
        } else {
            productosServicio.cambiarPrecio(productoId, precio, CatalogoApi.ORIGEN_CATALOGO, null);
            p.setPrecioPropio(true);
        }
        return productosServicio.vista(p, false);
    }

    // ---------- Generación ----------

    /**
     * Crea un producto por cada combinación nueva de los valores elegidos ({@code atributo → códigos de valor}).
     * Las combinaciones con código ya usado, o que superan el límite del plan, se informan sin crearse.
     */
    @Transactional
    public Generacion generar(UUID modeloId, Map<String, List<String>> elegidos) {
        Modelo m = entidad(modeloId);
        if (!m.isActivo()) {
            throw ErrorNegocio.regla(MODELO_INACTIVO, "El modelo está desactivado");
        }
        List<Atributo> attrs = m.atributoIds().stream().map(atributos::findById).flatMap(Optional::stream).toList();
        Map<String, List<String>> pedidos = elegidos == null ? Map.of() : elegidos;
        if (!pedidos.keySet().equals(attrs.stream().map(Atributo::getCodigo).collect(Collectors.toSet()))) {
            throw ErrorNegocio.validacion("valores", "Indique valores para cada atributo del modelo: "
                    + attrs.stream().map(Atributo::getCodigo).collect(Collectors.joining(", ")));
        }
        // Valores por atributo, en el orden del atributo
        List<List<AtributoValor>> ejes = new ArrayList<>();
        for (Atributo a : attrs) {
            List<String> lista = pedidos.get(a.getCodigo());
            if (lista != null && lista.size() > AtributosServicio.MAX_VALORES_ATRIBUTO) {
                throw ErrorNegocio.validacion("valores", "Indique hasta " + AtributosServicio.MAX_VALORES_ATRIBUTO
                        + " valores de " + a.getCodigo());
            }
            Set<String> codigos = lista == null ? Set.of() : new LinkedHashSet<>(lista);
            if (codigos.isEmpty()) {
                throw ErrorNegocio.validacion("valores", "Indique al menos un valor de " + a.getCodigo());
            }
            List<AtributoValor> eje = new ArrayList<>();
            for (String c : codigos) {
                AtributoValor v = valores.findByAtributoIdAndCodigo(a.getId(), c)
                        .orElseThrow(() -> ErrorNegocio.validacion("valores",
                                "Valor no encontrado en " + a.getCodigo() + ": " + c));
                if (!v.isActivo()) {
                    throw ErrorNegocio.validacion("valores", "El valor " + c + " de " + a.getCodigo() + " está inactivo");
                }
                eje.add(v);
            }
            eje.sort(Comparator.comparingInt(AtributoValor::getOrden).thenComparing(AtributoValor::getNombre));
            ejes.add(eje);
        }
        Set<String> existentes = productos.findByModeloIdOrderByCodigoAsc(modeloId).stream()
                .map(Producto::getCombinacion).collect(Collectors.toCollection(HashSet::new));
        // Cota de las combinaciones antes de armarlas: si ni descontando las existentes caben, se rechaza aquí.
        long pedidas = 1;
        for (List<AtributoValor> eje : ejes) {
            pedidas = Math.multiplyExact(pedidas, (long) eje.size());
        }
        if (pedidas > MAX_GENERACION + (long) existentes.size()) {
            throw ErrorNegocio.regla(DEMASIADAS_VARIANTES, "Se pueden generar hasta " + MAX_GENERACION
                    + " variantes a la vez; pidió " + pedidas + " combinaciones").con("cantidad", pedidas);
        }
        List<List<AtributoValor>> nuevas = new ArrayList<>();
        for (List<AtributoValor> combo : cartesiano(ejes)) {
            if (!existentes.contains(combinacion(attrs, combo))) {
                nuevas.add(combo);
            }
        }
        if (nuevas.size() > MAX_GENERACION) {
            throw ErrorNegocio.regla(DEMASIADAS_VARIANTES, "Se pueden generar hasta " + MAX_GENERACION
                    + " variantes a la vez; pidió " + nuevas.size()).con("cantidad", nuevas.size());
        }

        List<Producto> creadas = new ArrayList<>();
        List<Omitida> omitidas = new ArrayList<>();
        boolean sinCupo = false;
        for (List<AtributoValor> combo : nuevas) {
            String comb = combinacion(attrs, combo);
            String codigo = m.getCodigo() + "-" + combo.stream().map(AtributoValor::getCodigo)
                    .collect(Collectors.joining("-"));
            if (sinCupo) {
                omitidas.add(new Omitida(comb, codigo, LIMITE_PLAN));
                continue;
            }
            if (codigo.length() > 60) {
                omitidas.add(new Omitida(comb, codigo, CODIGO_LARGO));
                continue;
            }
            if (productos.existsByCodigo(codigo) || productos.porCodigoBarras(codigo).isPresent()) {
                omitidas.add(new Omitida(comb, codigo, CODIGO_EXISTENTE));
                continue;
            }
            try {
                // La primera verificación toma el bloqueo del límite y lo mantiene hasta el commit de la carga; las
                // siguientes lo vuelven a pedir sin esperar y cuentan también las variantes ya creadas aquí.
                limites.verificar(VerificadorLimites.PRODUCTOS, () -> productos.count());
            } catch (ErrorNegocio e) {
                if (!LIMITE_PLAN.equals(e.codigo())) throw e;
                sinCupo = true;
                omitidas.add(new Omitida(comb, codigo, LIMITE_PLAN));
                continue;
            }
            Producto p = new Producto(codigo);
            p.setModeloId(m.getId());
            p.setCombinacion(comb);
            for (int i = 0; i < attrs.size(); i++) {
                p.getValores().put(attrs.get(i).getId(), combo.get(i).getId());
            }
            p.setNombre(nombreVariante(m, combo.stream()
                    .map(v -> new ValorVariante(null, v.getCodigo(), v.getNombre())).toList()));
            p.setDescripcion(m.getDescripcion());
            p.setCategoriaId(m.getCategoriaId());
            p.setUnidad(m.getUnidad());
            p.setCosto(m.getCosto());
            if (m.isSinPrecio()) {
                p.crearSinPrecio();
            } else {
                p.setPrecio(m.getPrecio());
            }
            p.setAfectacionIgv(m.getAfectacionIgv());
            creadas.add(productos.saveAndFlush(p));
        }
        Diccionario d = productosServicio.diccionario(creadas);
        return new Generacion(creadas.stream().map(p -> productosServicio.vista(p, false, d)).toList(), omitidas);
    }

    static String combinacion(List<Atributo> attrs, List<AtributoValor> combo) {
        List<String> partes = new ArrayList<>();
        for (int i = 0; i < attrs.size(); i++) {
            partes.add(attrs.get(i).getCodigo() + "=" + combo.get(i).getCodigo());
        }
        return String.join(";", partes);
    }

    private static List<List<AtributoValor>> cartesiano(List<List<AtributoValor>> ejes) {
        List<List<AtributoValor>> resultado = new ArrayList<>();
        resultado.add(List.of());
        for (List<AtributoValor> eje : ejes) {
            List<List<AtributoValor>> siguiente = new ArrayList<>();
            for (List<AtributoValor> parcial : resultado) {
                for (AtributoValor v : eje) {
                    List<AtributoValor> nueva = new ArrayList<>(parcial);
                    nueva.add(v);
                    siguiente.add(nueva);
                }
            }
            resultado = siguiente;
        }
        return resultado;
    }
}
