package pe.gestion.tiendaweb.servicio;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.catalogo.CatalogoApi;
import pe.gestion.catalogo.CatalogoApi.CategoriaInfo;
import pe.gestion.catalogo.CatalogoApi.ProductoInfo;
import pe.gestion.catalogo.CatalogoApi.ValorVariante;
import pe.gestion.catalogo.FotosApi;
import pe.gestion.catalogo.FotosApi.FotoArchivo;
import pe.gestion.catalogo.FotosApi.FotoInfo;
import pe.gestion.compartido.api.CampanasConsulta;
import pe.gestion.compartido.api.ListasValores;
import pe.gestion.compartido.api.Pagina;
import pe.gestion.compartido.archivos.AlmacenArchivos;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.tiendaweb.datos.RepositoriosTienda.BannerRepositorio;
import pe.gestion.tiendaweb.datos.Tienda.Banner;
import pe.gestion.tiendaweb.datos.Tienda.TiendaWeb;
import pe.gestion.compartido.api.VerificadorCaptcha;
import pe.gestion.tiendaweb.servicio.CalculoServicio.Disponibilidad;
import pe.gestion.tiendaweb.servicio.CalculoServicio.FormaEntrega;
import pe.gestion.tiendaweb.servicio.CalculoServicio.Precio;
import pe.gestion.tiendaweb.servicio.Vitrina.Articulo;

/**
 * Catálogo público de la tienda, con DTOs propios: nunca expone costo, stock, margen ni datos internos. Las rutas de
 * imágenes son relativas a {@code /api/v1/publico/tiendas/{slug}}.
 */
@Service
public class CatalogoPublicoServicio {

    public record FormaPublica(String tipo, UUID sedeId, String sede, UUID zonaId, String zona, BigDecimal costoEnvio,
                               BigDecimal minimo) {
        static FormaPublica de(FormaEntrega f) {
            return new FormaPublica(f.tipo(), f.sedeId(), f.sede(), f.zonaId(), f.zona(), f.costoEnvio(), f.minimo());
        }
    }

    public record MedioPublico(String codigo, String nombre) {}

    public record BannerPublico(UUID id, String titulo, UUID categoriaId, UUID modeloId, String imagen) {}

    public record TiendaPublica(String slug, String nombre, String descripcion, String horario, String bienvenida,
                                List<String> canales, String whatsapp, String color, String logo,
                                List<FormaPublica> entregas, List<MedioPublico> mediosPago,
                                List<BannerPublico> banners, String captchaClave, int cantidadMaxima,
                                PagosTienda.PagoPublico pagoEnLinea, boolean chat) {}

    public record CategoriaPublica(UUID id, String nombre, UUID padreId, int articulos) {}

    /**
     * Oferta relámpago de un precio: hasta qué día y hora rige, y las unidades restantes si la tienda las muestra.
     * {@code preciosPorCanal}: el precio de cada canal, solo cuando difieren.
     */
    public record OfertaPublica(java.time.LocalDate hasta, java.time.LocalTime horaFin, BigDecimal cupoRestante) {
        static OfertaPublica de(Precio p) {
            return p.ofertaHasta() == null ? null : new OfertaPublica(p.ofertaHasta(), p.ofertaHoraFin(),
                    p.cupoRestante());
        }
    }

    public record ArticuloPublico(String tipo, UUID id, String nombre, String descripcion, String unidad,
                                  UUID categoriaId, boolean destacado, BigDecimal precioBase,
                                  BigDecimal precioVigente, BigDecimal precioDesde, BigDecimal precioHasta,
                                  String promocion, String foto, Disponibilidad disponibilidad, OfertaPublica oferta,
                                  List<CalculoServicio.PrecioCanal> preciosPorCanal) {}

    public record DetalleProducto(UUID id, String codigo, String nombre, String descripcion, String unidad,
                                  UUID categoriaId, List<String> fotos, BigDecimal precioBase,
                                  BigDecimal precioVigente, String promocion, Disponibilidad disponibilidad,
                                  OfertaPublica oferta, List<CalculoServicio.PrecioCanal> preciosPorCanal) {}

    public record ValorPublico(String codigo, String nombre) {}

    public record AtributoPublico(String codigo, String nombre, List<ValorPublico> valores) {}

    public record CombinacionPublica(UUID productoId, String codigo, List<ValorVariante> valores,
                                     BigDecimal precioBase, BigDecimal precioVigente, String promocion,
                                     Disponibilidad disponibilidad, List<String> fotos, OfertaPublica oferta,
                                     List<CalculoServicio.PrecioCanal> preciosPorCanal) {}

    public record DetalleModelo(UUID id, String nombre, String descripcion, String unidad, UUID categoriaId,
                                List<String> fotos, BigDecimal precioDesde, BigDecimal precioHasta,
                                List<AtributoPublico> atributos, List<CombinacionPublica> combinaciones) {}

    public record PromocionCampana(String nombre, String tipo, java.time.LocalDate hasta) {}

    /** Página pública de una campaña; la ruta del banner es relativa a la tienda. */
    public record CampanaPagina(String codigo, String nombre, String descripcion, java.time.LocalDate desde,
                                java.time.LocalDate hasta, String banner, List<ArticuloPublico> destacados,
                                List<PromocionCampana> promociones) {}

    /** Imagen para servir: tipo, huella y contenido. */
    public record Imagen(String tipo, String sha256, byte[] contenido) {}

    private final CalculoServicio calculo;
    private final Vitrina vitrina;
    private final CatalogoApi catalogo;
    private final FotosApi fotos;
    private final BannerRepositorio banners;
    private final ListasValores listas;
    private final VerificadorCaptcha captcha;
    private final AlmacenArchivos archivos;
    private final org.springframework.beans.factory.ObjectProvider<CampanasConsulta> campanas;
    private final PagosTienda pagos;
    private final org.springframework.beans.factory.ObjectProvider<pe.gestion.compartido.api.ChatAtencion> chat;

    CatalogoPublicoServicio(CalculoServicio calculo, Vitrina vitrina, CatalogoApi catalogo, FotosApi fotos,
                            BannerRepositorio banners, ListasValores listas, VerificadorCaptcha captcha,
                            AlmacenArchivos archivos,
                            org.springframework.beans.factory.ObjectProvider<CampanasConsulta> campanas,
                            PagosTienda pagos,
                            org.springframework.beans.factory.ObjectProvider<pe.gestion.compartido.api.ChatAtencion> chat) {
        this.pagos = pagos;
        this.chat = chat;
        this.campanas = campanas;
        this.calculo = calculo;
        this.vitrina = vitrina;
        this.catalogo = catalogo;
        this.fotos = fotos;
        this.banners = banners;
        this.listas = listas;
        this.captcha = captcha;
        this.archivos = archivos;
    }

    private static String rutaFoto(FotoInfo f) {
        return "fotos/" + f.id();
    }

    @Transactional(readOnly = true)
    public TiendaPublica tienda() {
        TiendaWeb t = calculo.tienda();
        List<MedioPublico> medios = t.mediosPago.stream().map(m -> new MedioPublico(m,
                listas.item(ListasValores.MEDIO_PAGO, m).map(ListasValores.Item::nombre).orElse(m))).toList();
        var hoy = Fechas.hoy();
        List<BannerPublico> bs = banners.findAllByOrderByOrdenAsc().stream().filter(b -> b.vigente(hoy))
                .map(b -> new BannerPublico(b.id, b.titulo, b.categoriaId, b.modeloId, "banners/" + b.id + "/imagen"))
                .toList();
        return new TiendaPublica(t.slug, t.nombre, t.descripcion, t.horario, t.bienvenida, t.canales,
                t.canales.contains(pe.gestion.tiendaweb.datos.Tienda.WHATSAPP) ? t.whatsapp : null, t.color,
                t.logoRuta == null ? null : "logo", calculo.formas().stream().map(FormaPublica::de).toList(), medios,
                bs, captcha.clavePublica(), t.cantidadMaxima, pagos.publico(t), chatDisponible());
    }

    private boolean chatDisponible() {
        pe.gestion.compartido.api.ChatAtencion c = chat.getIfAvailable();
        return c != null && c.disponible();
    }

    /** Categorías con artículos publicados, con sus ancestros para armar el árbol. */
    @Transactional(readOnly = true)
    public List<CategoriaPublica> categorias() {
        Map<UUID, Integer> cuenta = new HashMap<>();
        for (Articulo a : vitrina.contenido().articulos()) {
            if (a.categoriaId() != null) cuenta.merge(a.categoriaId(), 1, Integer::sum);
        }
        Map<UUID, CategoriaInfo> todas = new LinkedHashMap<>();
        catalogo.categorias().forEach(c -> todas.put(c.id(), c));
        Set<UUID> visibles = new HashSet<>();
        for (UUID id : cuenta.keySet()) {
            UUID c = id;
            while (c != null && visibles.add(c)) c = todas.containsKey(c) ? todas.get(c).padreId() : null;
        }
        return todas.values().stream().filter(c -> visibles.contains(c.id()) && c.activo())
                .sorted(Comparator.comparing(c -> Vitrina.normalizar(c.nombre())))
                .map(c -> new CategoriaPublica(c.id(), c.nombre(), c.padreId(), cuenta.getOrDefault(c.id(), 0)))
                .toList();
    }

    private Optional<FormaEntrega> entrega(UUID sedeId, UUID zonaId, List<FormaEntrega> formas) {
        if (sedeId == null && zonaId == null) return Optional.empty();
        return Optional.of(CalculoServicio.forma(new CalculoServicio.Entrega(
                zonaId != null ? pe.gestion.tiendaweb.datos.Pedidos.DELIVERY : pe.gestion.tiendaweb.datos.Pedidos.RECOJO,
                sedeId, zonaId), formas));
    }

    private static int rango(Disponibilidad d) {
        return switch (d.estado()) {
            case CalculoServicio.DISPONIBLE -> 2;
            case CalculoServicio.ULTIMAS_UNIDADES -> 1;
            default -> 0;
        };
    }

    @Transactional(readOnly = true)
    public Pagina<ArticuloPublico> articulos(UUID categoriaId, String q, Boolean destacados, UUID sedeId,
                                             UUID zonaId, int pagina, int tamano) {
        if (pagina < 0) throw ErrorNegocio.validacion("pagina", "La página empieza en 0");
        if (tamano < 1 || tamano > 48) throw ErrorNegocio.validacion("tamano", "El tamaño es de 1 a 48");
        TiendaWeb t = calculo.tienda();
        List<FormaEntrega> formas = calculo.formas();
        FormaEntrega forma = entrega(sedeId, zonaId, formas).orElse(null);
        Set<UUID> cats = categoriaId == null ? null : vitrina.conSubcategorias(categoriaId);
        List<Articulo> filtrados = vitrina.contenido().articulos().stream()
                .filter(a -> cats == null || a.categoriaId() != null && cats.contains(a.categoriaId()))
                .filter(a -> !Boolean.TRUE.equals(destacados) || a.destacado())
                .filter(a -> Vitrina.coincide(a, q)).toList();
        int desde = Math.min(pagina * tamano, filtrados.size());
        List<Articulo> pag = filtrados.subList(desde, Math.min(desde + tamano, filtrados.size()));
        return new Pagina<>(publicos(pag, t, forma, formas), filtrados.size(), pagina, tamano);
    }

    /** Artículos con sus precios (por canal y ofertas), foto y disponibilidad en la entrega. */
    private List<ArticuloPublico> publicos(List<Articulo> pag, TiendaWeb t, FormaEntrega forma,
                                           List<FormaEntrega> formas) {
        List<ProductoInfo> productos = pag.stream().flatMap(a -> a.productos().stream()).toList();
        Map<UUID, Precio> precios = calculo.precios(t, productos, forma, formas);
        Map<UUID, BigDecimal> disp = calculo.disponibles(productos.stream().map(ProductoInfo::id).toList(), forma, formas);
        Map<UUID, List<FotoInfo>> fs = fotos.fotos(productos.stream().map(ProductoInfo::id).toList());

        List<ArticuloPublico> r = new ArrayList<>();
        for (Articulo a : pag) {
            BigDecimal min = null, max = null, baseMin = null;
            String promo = null;
            Precio unico = a.productos().size() == 1 ? precios.get(a.productos().get(0).id()) : null;
            Disponibilidad mejor = null;
            String foto = null;
            for (ProductoInfo p : a.productos()) {
                Precio pr = precios.get(p.id());
                if (min == null || pr.vigente().compareTo(min) < 0) {
                    min = pr.vigente();
                    baseMin = pr.base();
                }
                if (max == null || pr.vigente().compareTo(max) > 0) max = pr.vigente();
                if (promo == null) promo = pr.promocion();
                Disponibilidad d = CalculoServicio.mostrar(disp.get(p.id()), p.unidad(), t);
                if (mejor == null || rango(d) > rango(mejor)) mejor = d;
                if (foto == null && fs.containsKey(p.id())) foto = rutaFoto(fs.get(p.id()).get(0));
            }
            boolean modelo = Vitrina.MODELO.equals(a.tipo());
            if (modelo && mejor != null && mejor.cantidad() != null) {
                mejor = new Disponibilidad(mejor.estado(), null);
            }
            r.add(new ArticuloPublico(a.tipo(), a.id(), a.nombre(), a.descripcion(), a.unidad(), a.categoriaId(),
                    a.destacado(), modelo ? null : baseMin, modelo ? null : min, modelo ? min : null,
                    modelo ? max : null, promo, foto, mejor, modelo || unico == null ? null : OfertaPublica.de(unico),
                    modelo || unico == null ? null : unico.canales()));
        }
        return r;
    }

    /**
     * Página pública de una campaña ACTIVA que incluye un canal de la tienda: datos, banner, destacados publicados
     * con sus precios vigentes y promociones vigentes. Si no, 404.
     */
    @Transactional(readOnly = true)
    public CampanaPagina campana(String codigo, UUID sedeId, UUID zonaId) {
        TiendaWeb t = calculo.tienda();
        CampanasConsulta consulta = campanas.getIfAvailable();
        CampanasConsulta.CampanaVigente c = consulta == null ? null
                : consulta.activa(codigo, Fechas.hoy()).orElse(null);
        if (c == null || !c.canales().isEmpty() && c.canales().stream().noneMatch(t.canales::contains)) {
            throw ErrorNegocio.noEncontrado("Campaña no encontrada");
        }
        Vitrina.Contenido v = vitrina.contenido();
        Map<UUID, Articulo> modelos = new HashMap<>();
        v.articulos().stream().filter(a -> Vitrina.MODELO.equals(a.tipo())).forEach(a -> modelos.put(a.id(), a));
        LinkedHashMap<String, Articulo> destacados = new LinkedHashMap<>();
        for (CampanasConsulta.Destacado d : c.destacados()) {
            Articulo a = d.productoId() != null ? v.articuloDeProducto().get(d.productoId()) : modelos.get(d.modeloId());
            if (a != null) destacados.putIfAbsent(a.tipo() + "/" + a.id(), a);
        }
        List<FormaEntrega> formas = calculo.formas();
        FormaEntrega forma = entrega(sedeId, zonaId, formas).orElse(null);
        return new CampanaPagina(c.codigo(), c.nombre(), c.descripcion(), c.desde(), c.hasta(),
                c.conBanner() ? "campanas/" + c.codigo() + "/banner" : null,
                publicos(new ArrayList<>(destacados.values()), t, forma, formas), c.promociones().stream()
                .map(p -> new PromocionCampana(p.nombre(), p.tipo(), p.hasta())).toList());
    }

    @Transactional(readOnly = true)
    public Imagen bannerCampana(String codigo) {
        TiendaWeb t = calculo.tienda();
        CampanasConsulta consulta = campanas.getIfAvailable();
        CampanasConsulta.CampanaVigente c = consulta == null ? null
                : consulta.activa(codigo, Fechas.hoy()).orElse(null);
        if (c == null || !c.canales().isEmpty() && c.canales().stream().noneMatch(t.canales::contains)) {
            throw ErrorNegocio.noEncontrado("Campaña no encontrada");
        }
        return consulta.banner(codigo, Fechas.hoy()).map(b -> new Imagen(b.tipo(), b.sha256(), b.contenido()))
                .orElseThrow(() -> ErrorNegocio.noEncontrado("La campaña no tiene banner"));
    }

    @Transactional(readOnly = true)
    public DetalleProducto producto(UUID productoId, UUID sedeId, UUID zonaId) {
        Vitrina.Contenido v = vitrina.contenido();
        Articulo a = v.articuloDeProducto().get(productoId);
        if (a == null || !Vitrina.PRODUCTO.equals(a.tipo())) throw ErrorNegocio.noEncontrado("Producto no encontrado");
        ProductoInfo p = a.productos().get(0);
        List<FormaEntrega> formas = calculo.formas();
        FormaEntrega forma = entrega(sedeId, zonaId, formas).orElse(null);
        TiendaWeb t = calculo.tienda();
        Precio pr = calculo.precios(t, List.of(p), forma, formas).get(p.id());
        BigDecimal d = calculo.disponibles(List.of(p.id()), forma, formas).get(p.id());
        List<String> fs = fotos.fotos(List.of(p.id())).getOrDefault(p.id(), List.of()).stream()
                .map(CatalogoPublicoServicio::rutaFoto).toList();
        return new DetalleProducto(p.id(), p.codigo(), p.nombre(), a.descripcion(), p.unidad(), p.categoriaId(), fs,
                pr.base(), pr.vigente(), pr.promocion(), CalculoServicio.mostrar(d, p.unidad(), t),
                OfertaPublica.de(pr), pr.canales());
    }

    @Transactional(readOnly = true)
    public DetalleModelo modelo(UUID modeloId, UUID sedeId, UUID zonaId) {
        Articulo a = vitrina.contenido().articulos().stream()
                .filter(x -> Vitrina.MODELO.equals(x.tipo()) && x.id().equals(modeloId)).findFirst()
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Modelo no encontrado"));
        TiendaWeb t = calculo.tienda();
        List<FormaEntrega> formas = calculo.formas();
        FormaEntrega forma = entrega(sedeId, zonaId, formas).orElse(null);
        List<UUID> ids = a.productos().stream().map(ProductoInfo::id).toList();
        Map<UUID, Precio> precios = calculo.precios(t, a.productos(), forma, formas);
        Map<UUID, BigDecimal> disp = calculo.disponibles(ids, forma, formas);
        Map<UUID, List<FotoInfo>> fs = fotos.fotos(ids);

        // Atributos con los valores que tienen variantes publicadas, en el orden del modelo.
        Map<String, Set<String>> usados = new HashMap<>();
        for (ProductoInfo p : a.productos()) {
            p.atributos().forEach(x -> usados.computeIfAbsent(x.atributo(), k -> new HashSet<>()).add(x.codigo()));
        }
        List<AtributoPublico> atributos = a.modelo().atributos().stream().map(at -> new AtributoPublico(at.codigo(),
                at.nombre(), at.valores().stream()
                .filter(val -> usados.getOrDefault(at.codigo(), Set.of()).contains(val.codigo()))
                .map(val -> new ValorPublico(val.codigo(), val.nombre())).toList())).toList();

        List<CombinacionPublica> combinaciones = new ArrayList<>();
        List<String> fotosModelo = new ArrayList<>();
        BigDecimal min = null, max = null;
        for (ProductoInfo p : a.productos()) {
            Precio pr = precios.get(p.id());
            List<String> f = fs.getOrDefault(p.id(), List.of()).stream().map(CatalogoPublicoServicio::rutaFoto).toList();
            if (fotosModelo.isEmpty()) fotosModelo.addAll(f);
            min = min == null || pr.vigente().compareTo(min) < 0 ? pr.vigente() : min;
            max = max == null || pr.vigente().compareTo(max) > 0 ? pr.vigente() : max;
            combinaciones.add(new CombinacionPublica(p.id(), p.codigo(), p.atributos(), pr.base(), pr.vigente(),
                    pr.promocion(), CalculoServicio.mostrar(disp.get(p.id()), p.unidad(), t), f, OfertaPublica.de(pr),
                    pr.canales()));
        }
        return new DetalleModelo(a.id(), a.nombre(), a.descripcion(), a.unidad(), a.categoriaId(), fotosModelo, min,
                max, atributos, combinaciones);
    }

    /** Foto de un producto publicado; 404 si no existe o el producto no está publicado. */
    @Transactional(readOnly = true)
    public Imagen foto(UUID fotoId) {
        FotoArchivo f = fotos.archivo(fotoId).filter(x -> vitrina.contenido().publicado(x.info().productoId()))
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Foto no encontrada"));
        return new Imagen(f.info().tipo(), f.info().sha256(), f.contenido());
    }

    @Transactional(readOnly = true)
    public Imagen logo() {
        TiendaWeb t = calculo.tienda();
        return archivos.abrir(t.logoRuta).map(c -> new Imagen(t.logoTipo, t.logoSha256, c))
                .orElseThrow(() -> ErrorNegocio.noEncontrado("La tienda no tiene logo"));
    }

    @Transactional(readOnly = true)
    public Imagen banner(UUID bannerId) {
        Banner b = banners.findById(bannerId).filter(x -> x.vigente(Fechas.hoy()))
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Banner no encontrado"));
        return archivos.abrir(b.imagenRuta).map(c -> new Imagen(b.imagenTipo, b.sha256, c))
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Banner no encontrado"));
    }
}
