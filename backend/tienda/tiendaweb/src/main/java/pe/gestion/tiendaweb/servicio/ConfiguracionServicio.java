package pe.gestion.tiendaweb.servicio;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

import org.springframework.http.HttpStatus;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import pe.gestion.almacenes.AlmacenesApi;
import pe.gestion.almacenes.AlmacenesApi.AlmacenInfo;
import pe.gestion.catalogo.CatalogoApi;
import pe.gestion.catalogo.CatalogoApi.ProductoInfo;
import pe.gestion.compartido.api.DirectorioTiendas;
import pe.gestion.compartido.api.ListasValores;
import pe.gestion.compartido.api.Parametros;
import pe.gestion.compartido.api.SedeConsulta;
import pe.gestion.compartido.api.SedeDesactivada;
import pe.gestion.compartido.archivos.AlmacenArchivos;
import pe.gestion.compartido.archivos.Imagenes;
import pe.gestion.compartido.contexto.ContextoEmpresa;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.seguridad.UsuarioActual;
import pe.gestion.tiendaweb.datos.Pedidos;
import pe.gestion.tiendaweb.datos.RepositoriosTienda.BannerRepositorio;
import pe.gestion.tiendaweb.datos.RepositoriosTienda.ModeloPublicadoRepositorio;
import pe.gestion.tiendaweb.datos.RepositoriosTienda.ProductoPublicadoRepositorio;
import pe.gestion.tiendaweb.datos.RepositoriosTienda.RecojoRepositorio;
import pe.gestion.tiendaweb.datos.RepositoriosTienda.TiendaRepositorio;
import pe.gestion.tiendaweb.datos.RepositoriosTienda.ZonaRepositorio;
import pe.gestion.tiendaweb.datos.Tienda;
import pe.gestion.tiendaweb.datos.Tienda.Banner;
import pe.gestion.tiendaweb.datos.Tienda.ModeloPublicado;
import pe.gestion.tiendaweb.datos.Tienda.ProductoPublicado;
import pe.gestion.tiendaweb.datos.Tienda.Recojo;
import pe.gestion.tiendaweb.datos.Tienda.TiendaWeb;
import pe.gestion.tiendaweb.datos.Tienda.Zona;

/** Configuración de la tienda web ({@code TIENDA_WEB:CONFIGURAR}): datos, canales, apariencia, entregas y productos. */
@Service
public class ConfiguracionServicio {

    public static final Pattern WHATSAPP = Pattern.compile("^\\+519\\d{8}$");
    private static final Pattern COLOR = Pattern.compile("^#[0-9A-Fa-f]{6}$");
    private static final Set<String> CANALES = Set.of(Tienda.WHATSAPP, Tienda.WEB);
    private static final Set<String> MODOS_RESERVA = Set.of(Tienda.SIN_RESERVA, Tienda.AL_CONFIRMAR, Tienda.AL_PEDIR);
    private static final Set<String> MODOS_DISPONIBILIDAD = Set.of(Tienda.SOLO_ESTADO, Tienda.POCAS_UNIDADES,
            Tienda.CANTIDAD);
    public static final int MAX_BANNERS = 5;
    static final String MAX_PEDIDOS_TELEFONO_DIA = "TIENDA_WEB_MAX_PEDIDOS_TELEFONO_DIA";
    static final String MAX_PENDIENTES_TELEFONO = "TIENDA_WEB_MAX_PENDIENTES_TELEFONO";

    public record Datos(String slug, String nombre, String descripcion, String whatsapp, String horario,
                        String bienvenida, List<String> mediosPago, List<String> canales, String color,
                        String modoReserva, Integer horasConfirmar, Integer horasReserva, String modoDisponibilidad,
                        Integer umbral, Integer cantidadMaxima, Integer maxPendientes, Integer pedidosTelefonoDia,
                        Integer pendientesTelefono, Boolean mostrarCupo, Boolean pagoEnLinea, Integer minutosPago) {}

    public record BannerVista(UUID id, String titulo, UUID categoriaId, UUID modeloId, int orden, LocalDate desde,
                              LocalDate hasta) {
        static BannerVista de(Banner b) {
            return new BannerVista(b.id, b.titulo, b.categoriaId, b.modeloId, b.orden, b.desde, b.hasta);
        }
    }

    public record RecojoVista(UUID sedeId, String sede, UUID almacenId) {}

    public record ZonaVista(UUID id, String nombre, BigDecimal costoEnvio, BigDecimal minimo, UUID sedeId,
                            UUID almacenId, boolean activo) {
        static ZonaVista de(Zona z) {
            return new ZonaVista(z.id, z.nombre, z.costoEnvio, z.minimo, z.sedeId, z.almacenId, z.activo);
        }
    }

    public record Vista(String slug, String nombre, String descripcion, String whatsapp, String horario,
                        String bienvenida, List<String> mediosPago, List<String> canales, String color, boolean logo,
                        String modoReserva, int horasConfirmar, int horasReserva, String modoDisponibilidad,
                        int umbral, int cantidadMaxima, int maxPendientes, int pedidosTelefonoDia,
                        int pendientesTelefono, boolean publicada, List<BannerVista> banners,
                        List<RecojoVista> recojos, List<ZonaVista> zonas, OffsetDateTime modificadoEn,
                        boolean mostrarCupo, boolean pagoEnLinea, int minutosPago,
                        PagosTienda.PagoPublico pagoEnLineaEstado) {}

    public record PublicacionDatos(String descripcion, Integer orden, Boolean destacado) {}

    public record PublicadoVista(String tipo, UUID id, String codigo, String nombre, String descripcion, int orden,
                                 boolean destacado, boolean activo, List<UUID> excluidas) {}

    public record ZonaDatos(String nombre, BigDecimal costoEnvio, BigDecimal minimo, UUID sedeId, UUID almacenId,
                            Boolean activo) {}

    public record BannerDatos(String titulo, UUID categoriaId, UUID modeloId, Integer orden, LocalDate desde,
                              LocalDate hasta) {}

    private final TiendaRepositorio tiendas;
    private final BannerRepositorio banners;
    private final RecojoRepositorio recojos;
    private final ZonaRepositorio zonas;
    private final ProductoPublicadoRepositorio productos;
    private final ModeloPublicadoRepositorio modelos;
    private final DirectorioTiendas directorio;
    private final ListasValores listas;
    private final Parametros parametros;
    private final SedeConsulta sedes;
    private final AlmacenesApi almacenes;
    private final CatalogoApi catalogo;
    private final AlmacenArchivos archivos;
    private final Vitrina vitrina;
    private final CalculoServicio calculo;
    private final PagosTienda pagos;

    ConfiguracionServicio(TiendaRepositorio tiendas, BannerRepositorio banners, RecojoRepositorio recojos,
                          ZonaRepositorio zonas, ProductoPublicadoRepositorio productos,
                          ModeloPublicadoRepositorio modelos, DirectorioTiendas directorio, ListasValores listas,
                          Parametros parametros, SedeConsulta sedes, AlmacenesApi almacenes, CatalogoApi catalogo,
                          AlmacenArchivos archivos, Vitrina vitrina, CalculoServicio calculo, PagosTienda pagos) {
        this.pagos = pagos;
        this.tiendas = tiendas;
        this.banners = banners;
        this.recojos = recojos;
        this.zonas = zonas;
        this.productos = productos;
        this.modelos = modelos;
        this.directorio = directorio;
        this.listas = listas;
        this.parametros = parametros;
        this.sedes = sedes;
        this.almacenes = almacenes;
        this.catalogo = catalogo;
        this.archivos = archivos;
        this.vitrina = vitrina;
        this.calculo = calculo;
    }

    private TiendaWeb tiendaParaCambiar() {
        TiendaWeb t = tiendas.findById((short) 1).orElseGet(() -> tiendas.save(new TiendaWeb()));
        t.modificadoPor = UsuarioActual.id().orElse(null);
        t.modificadoEn = OffsetDateTime.now();
        return t;
    }

    private static String limpio(String s, int max, String campo) {
        if (s == null || s.isBlank()) return null;
        String t = s.trim();
        if (t.length() > max) throw ErrorNegocio.validacion(campo, "Máximo " + max + " caracteres");
        return t;
    }

    private static int rango(Integer valor, int defecto, int min, int max, String campo) {
        int v = valor == null ? defecto : valor;
        if (v < min || v > max) throw ErrorNegocio.validacion(campo, "Debe estar entre " + min + " y " + max);
        return v;
    }

    // ---------- Datos ----------

    @Transactional(readOnly = true)
    public Vista consultar() {
        return vista(calculo.tienda());
    }

    @Transactional
    public Vista configurar(Datos d) {
        TiendaWeb t = tiendaParaCambiar();
        String whatsapp = d.whatsapp() == null || d.whatsapp().isBlank() ? null : d.whatsapp().trim();
        if (whatsapp != null && !WHATSAPP.matcher(whatsapp).matches()) {
            throw ErrorNegocio.validacion("whatsapp", "El WhatsApp es +51 seguido de 9 dígitos que empieza con 9");
        }
        String color = d.color() == null || d.color().isBlank() ? null : d.color().trim();
        if (color != null && !COLOR.matcher(color).matches()) {
            throw ErrorNegocio.validacion("color", "El color es hexadecimal #RRGGBB");
        }
        List<String> canales = d.canales() == null || d.canales().isEmpty() ? List.of(Tienda.WHATSAPP)
                : List.copyOf(new LinkedHashSet<>(d.canales()));
        if (!CANALES.containsAll(canales)) {
            throw ErrorNegocio.validacion("canales", "Los canales son WHATSAPP y WEB");
        }
        if (canales.contains(Tienda.WHATSAPP) && whatsapp == null) {
            throw ErrorNegocio.regla("WHATSAPP_REQUERIDO", "El canal WHATSAPP requiere el número de WhatsApp de la tienda");
        }
        List<String> medios = new ArrayList<>();
        for (String m : d.mediosPago() == null ? List.<String>of() : d.mediosPago()) {
            ListasValores.Item item = listas.activoRequerido(ListasValores.MEDIO_PAGO, m, "mediosPago");
            if (item.atributoVerdadero("aCuenta") || item.atributoVerdadero("planilla")
                    || item.atributoVerdadero("enLinea")) {
                throw ErrorNegocio.validacion("mediosPago", "El medio " + m + " no se acepta contra entrega");
            }
            if (!medios.contains(item.codigo())) medios.add(item.codigo());
        }
        String modoReserva = d.modoReserva() == null ? Tienda.AL_CONFIRMAR : d.modoReserva();
        if (!MODOS_RESERVA.contains(modoReserva)) {
            throw ErrorNegocio.validacion("modoReserva", "El modo de reserva es SIN_RESERVA, AL_CONFIRMAR o AL_PEDIR");
        }
        String modoDisp = d.modoDisponibilidad() == null ? Tienda.POCAS_UNIDADES : d.modoDisponibilidad();
        if (!MODOS_DISPONIBILIDAD.contains(modoDisp)) {
            throw ErrorNegocio.validacion("modoDisponibilidad", "El modo es SOLO_ESTADO, POCAS_UNIDADES o CANTIDAD");
        }
        int maxDia = parametros.entero(MAX_PEDIDOS_TELEFONO_DIA, null, 20);
        int maxPendientes = parametros.entero(MAX_PENDIENTES_TELEFONO, null, 5);

        String nombre = limpio(d.nombre(), 80, "nombre");
        String slug = d.slug() == null || d.slug().isBlank() ? null : d.slug().trim();
        if (slug != null) {
            directorio.reservar(ContextoEmpresa.requerida(), slug);
        } else if (t.slug != null) {
            throw ErrorNegocio.validacion("slug", "La dirección no se puede quitar; cámbiala por otra");
        }
        t.slug = slug;
        t.nombre = nombre;
        t.descripcion = limpio(d.descripcion(), 300, "descripcion");
        t.whatsapp = whatsapp;
        t.horario = limpio(d.horario(), 200, "horario");
        t.bienvenida = limpio(d.bienvenida(), 300, "bienvenida");
        t.mediosPago = medios;
        t.canales = new ArrayList<>(canales);
        t.color = color;
        t.modoReserva = modoReserva;
        t.horasConfirmar = rango(d.horasConfirmar(), 24, 1, 72, "horasConfirmar");
        t.horasReserva = rango(d.horasReserva(), 48, 1, 168, "horasReserva");
        t.modoDisponibilidad = modoDisp;
        t.umbral = rango(d.umbral(), 3, 1, 20, "umbral");
        t.cantidadMaxima = rango(d.cantidadMaxima(), 10, 1, 999, "cantidadMaxima");
        t.maxPendientes = rango(d.maxPendientes(), 50, 10, 200, "maxPendientes");
        t.pedidosTelefonoDia = rango(d.pedidosTelefonoDia(), Math.min(5, maxDia), 1, maxDia, "pedidosTelefonoDia");
        t.pendientesTelefono = rango(d.pendientesTelefono(), Math.min(2, maxPendientes), 1, maxPendientes,
                "pendientesTelefono");
        t.mostrarCupo = d.mostrarCupo() != null && d.mostrarCupo();
        t.pagoEnLinea = d.pagoEnLinea() != null && d.pagoEnLinea();
        t.minutosPago = rango(d.minutosPago(), 30, 10, 60, "minutosPago");
        if (t.pagoEnLinea && !canales.contains(Tienda.WEB)) {
            throw ErrorNegocio.regla("PAGO_EN_LINEA_SOLO_WEB", "El pago en línea se ofrece en el canal WEB");
        }
        if (t.publicada) {
            List<String> faltan = faltantes(t);
            if (!faltan.isEmpty()) throw incompleta(faltan);
        }
        return vista(tiendas.save(t));
    }

    // ---------- Publicación ----------

    private List<String> faltantes(TiendaWeb t) {
        List<String> f = new ArrayList<>();
        if (t.slug == null) f.add("DIRECCION");
        if (t.nombre == null) f.add("NOMBRE");
        if (t.canales == null || t.canales.isEmpty()
                || t.canales.contains(Tienda.WHATSAPP) && t.whatsapp == null) f.add("CANALES");
        if ((t.mediosPago == null || t.mediosPago.isEmpty()) && !t.pagoEnLinea) f.add("MEDIOS_PAGO");
        if (calculo.formas().isEmpty()) f.add("ENTREGA");
        if (vitrina.contenido().articulos().isEmpty()) f.add("PRODUCTOS");
        return f;
    }

    private static ErrorNegocio incompleta(List<String> faltan) {
        return ErrorNegocio.regla("TIENDA_INCOMPLETA", "A la tienda le falta: " + String.join(", ", faltan))
                .con("faltantes", faltan);
    }

    @Transactional
    public Vista cambiarEstado(boolean publicada) {
        TiendaWeb t = tiendaParaCambiar();
        if (publicada) {
            List<String> faltan = faltantes(t);
            if (!faltan.isEmpty()) throw incompleta(faltan);
        }
        t.publicada = publicada;
        tiendas.save(t);
        UUID empresa = ContextoEmpresa.requerida();
        if (t.slug != null) directorio.publicar(empresa, publicada);
        return vista(t);
    }

    // ---------- Apariencia ----------

    @Transactional
    public Vista cambiarLogo(byte[] contenido) {
        Imagenes.Imagen img = Imagenes.validar(contenido, 1024L * 1024, 64, 2000, "archivo");
        TiendaWeb t = tiendaParaCambiar();
        String anterior = t.logoRuta;
        t.logoRuta = guardar(img, "tienda");
        t.logoTipo = img.tipo();
        t.logoSha256 = img.sha256();
        tiendas.save(t);
        borrarAlConfirmar(anterior);
        return vista(t);
    }

    @Transactional
    public Vista quitarLogo() {
        TiendaWeb t = tiendaParaCambiar();
        String anterior = t.logoRuta;
        t.logoRuta = null;
        t.logoTipo = null;
        t.logoSha256 = null;
        tiendas.save(t);
        borrarAlConfirmar(anterior);
        return vista(t);
    }

    private void validarBanner(BannerDatos d) {
        if (d.desde() != null && d.hasta() != null && d.hasta().isBefore(d.desde())) {
            throw ErrorNegocio.validacion("hasta", "La vigencia termina antes de empezar");
        }
        if (d.categoriaId() != null && d.modeloId() != null) {
            throw ErrorNegocio.validacion("modeloId", "El banner enlaza a una categoría o a un modelo, no a ambos");
        }
        if (d.categoriaId() != null && catalogo.categorias().stream().noneMatch(c -> c.id().equals(d.categoriaId()))) {
            throw ErrorNegocio.validacion("categoriaId", "Categoría no encontrada");
        }
        if (d.modeloId() != null && catalogo.modelo(d.modeloId()).isEmpty()) {
            throw ErrorNegocio.validacion("modeloId", "Modelo no encontrado");
        }
    }

    private static void datosBanner(Banner b, BannerDatos d) {
        b.titulo = limpio(d.titulo(), 80, "titulo");
        b.categoriaId = d.categoriaId();
        b.modeloId = d.modeloId();
        b.orden = d.orden() == null ? 0 : d.orden();
        b.desde = d.desde();
        b.hasta = d.hasta();
    }

    @Transactional
    public BannerVista crearBanner(byte[] contenido, BannerDatos d) {
        validarBanner(d);
        if (banners.count() >= MAX_BANNERS) {
            throw ErrorNegocio.regla("LIMITE_BANNERS", "La tienda admite hasta " + MAX_BANNERS + " banners");
        }
        Imagenes.Imagen img = Imagenes.validar(contenido, 2L * 1024 * 1024, 200, 4000, "archivo");
        tiendaParaCambiar();
        Banner b = new Banner();
        datosBanner(b, d);
        b.imagenRuta = guardar(img, "tienda");
        b.imagenTipo = img.tipo();
        b.sha256 = img.sha256();
        return BannerVista.de(banners.save(b));
    }

    @Transactional
    public BannerVista actualizarBanner(UUID id, BannerDatos d) {
        Banner b = banners.findById(id).orElseThrow(() -> ErrorNegocio.noEncontrado("Banner no encontrado"));
        validarBanner(d);
        datosBanner(b, d);
        tiendaParaCambiar();
        return BannerVista.de(b);
    }

    @Transactional
    public void eliminarBanner(UUID id) {
        Banner b = banners.findById(id).orElseThrow(() -> ErrorNegocio.noEncontrado("Banner no encontrado"));
        banners.delete(b);
        tiendaParaCambiar();
        borrarAlConfirmar(b.imagenRuta);
    }

    private String guardar(Imagenes.Imagen img, String carpeta) {
        String ruta = archivos.guardar(ContextoEmpresa.requerida(), carpeta, img.extension(), img.contenido());
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    if (status != STATUS_COMMITTED) archivos.eliminar(ruta);
                }
            });
        }
        return ruta;
    }

    private void borrarAlConfirmar(String ruta) {
        if (ruta == null) return;
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    archivos.eliminar(ruta);
                }
            });
        } else {
            archivos.eliminar(ruta);
        }
    }

    // ---------- Entregas ----------

    /** La configuración de entregas de una sede solo la cambia quien tiene acceso a esa sede. */
    private void exigirSede(UUID sedeId) {
        if (!sedes.tieneAcceso(sedeId)) {
            throw ErrorNegocio.accesoDenegado("SEDE_NO_PERMITIDA", "No tiene acceso a esa sede");
        }
    }

    private AlmacenInfo almacenDeSede(UUID sedeId, UUID almacenId) {
        if (sedeId == null) {
            throw ErrorNegocio.regla("SEDE_INACTIVA", "La sede no existe o está desactivada");
        }
        exigirSede(sedeId);
        if (!sedes.activa(sedeId)) {
            throw ErrorNegocio.regla("SEDE_INACTIVA", "La sede no existe o está desactivada");
        }
        if (almacenId == null) throw ErrorNegocio.validacion("almacenId", "Indica el almacén que atiende");
        AlmacenInfo a = almacenes.activoRequerido(almacenId, "almacenId");
        if (a.sedeId() != null && !a.sedeId().equals(sedeId)) {
            throw ErrorNegocio.validacion("almacenId", "El almacén no es de la sede");
        }
        return a;
    }

    @Transactional
    public RecojoVista habilitarRecojo(UUID sedeId, UUID almacenId) {
        almacenDeSede(sedeId, almacenId);
        Recojo r = recojos.findById(sedeId).orElseGet(() -> new Recojo(sedeId, almacenId));
        r.almacenId = almacenId;
        recojos.save(r);
        tiendaParaCambiar();
        return new RecojoVista(sedeId, sedes.nombre(sedeId), almacenId);
    }

    /** Al cerrar una sede, la tienda web deja de ofrecer su recojo y sus zonas de reparto. */
    @EventListener
    void alDesactivarSede(SedeDesactivada evento) {
        boolean cambio = false;
        if (recojos.existsById(evento.sedeId())) {
            recojos.deleteById(evento.sedeId());
            cambio = true;
        }
        for (Zona z : zonas.findAll()) {
            if (evento.sedeId().equals(z.sedeId) && z.activo) {
                z.activo = false;
                cambio = true;
            }
        }
        if (cambio) {
            tiendaParaCambiar();
        }
    }

    @Transactional
    public void quitarRecojo(UUID sedeId) {
        exigirSede(sedeId);
        Recojo r = recojos.findById(sedeId).orElseThrow(() -> ErrorNegocio.noEncontrado("La sede no tiene recojo"));
        recojos.delete(r);
        tiendaParaCambiar();
    }

    private void datosZona(Zona z, ZonaDatos d) {
        String nombre = limpio(d.nombre(), 60, "nombre");
        if (nombre == null) throw ErrorNegocio.validacion("nombre", "Indica el nombre de la zona");
        if (d.costoEnvio() == null || d.costoEnvio().signum() < 0) {
            throw ErrorNegocio.validacion("costoEnvio", "El costo de envío es 0 o más");
        }
        if (d.minimo() != null && d.minimo().signum() < 0) {
            throw ErrorNegocio.validacion("minimo", "El pedido mínimo es 0 o más");
        }
        almacenDeSede(d.sedeId(), d.almacenId());
        zonas.porNombre(nombre).filter(o -> !o.id.equals(z.id)).ifPresent(o -> {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "ZONA_EXISTENTE", "Ya hay una zona " + nombre);
        });
        z.nombre = nombre;
        z.costoEnvio = CalculoServicio.dinero(d.costoEnvio());
        z.minimo = d.minimo() == null ? null : CalculoServicio.dinero(d.minimo());
        z.sedeId = d.sedeId();
        z.almacenId = d.almacenId();
        z.activo = d.activo() == null || d.activo();
    }

    @Transactional
    public ZonaVista crearZona(ZonaDatos d) {
        Zona z = new Zona();
        datosZona(z, d);
        tiendaParaCambiar();
        return ZonaVista.de(zonas.save(z));
    }

    @Transactional
    public ZonaVista actualizarZona(UUID id, ZonaDatos d) {
        Zona z = zonas.findById(id).orElseThrow(() -> ErrorNegocio.noEncontrado("Zona no encontrada"));
        // Hace falta acceso a la sede que atiende la zona hoy y, en datosZona, a la que la atenderá.
        if (z.sedeId != null) exigirSede(z.sedeId);
        datosZona(z, d);
        tiendaParaCambiar();
        return ZonaVista.de(z);
    }

    // ---------- Productos publicados ----------

    @Transactional(readOnly = true)
    public List<PublicadoVista> publicados() {
        List<PublicadoVista> r = new ArrayList<>();
        List<ProductoPublicado> todos = productos.findAll();
        var infos = catalogo.productos(todos.stream().map(p -> p.productoId).toList());
        List<UUID> excluidos = todos.stream().filter(p -> p.excluido).map(p -> p.productoId).toList();
        for (ProductoPublicado p : todos) {
            if (p.excluido) continue;
            ProductoInfo i = infos.get(p.productoId);
            r.add(new PublicadoVista(Vitrina.PRODUCTO, p.productoId, i == null ? null : i.codigo(),
                    i == null ? null : i.nombre(), p.descripcion, p.orden, p.destacado, i != null && i.activo(),
                    List.of()));
        }
        for (ModeloPublicado m : modelos.findAll()) {
            var info = catalogo.modelo(m.modeloId);
            List<UUID> excl = info.map(x -> x.variantes().stream().map(ProductoInfo::id)
                    .filter(excluidos::contains).toList()).orElse(List.of());
            r.add(new PublicadoVista(Vitrina.MODELO, m.modeloId, info.map(x -> x.codigo()).orElse(null),
                    info.map(x -> x.nombre()).orElse(null), m.descripcion, m.orden, m.destacado,
                    info.map(x -> x.activo()).orElse(false), excl));
        }
        return r;
    }

    private static void datosPublicacion(PublicacionDatos d, java.util.function.Consumer<String> descripcion,
                                         java.util.function.IntConsumer orden,
                                         java.util.function.Consumer<Boolean> destacado) {
        descripcion.accept(d == null ? null : limpio(d.descripcion(), 1000, "descripcion"));
        orden.accept(d == null || d.orden() == null ? 0 : d.orden());
        destacado.accept(d != null && Boolean.TRUE.equals(d.destacado()));
    }

    @Transactional
    public void publicarProducto(UUID productoId, PublicacionDatos d) {
        ProductoInfo i = catalogo.activoRequerido(productoId, "productoId");
        if (i.modeloId() != null) {
            throw ErrorNegocio.regla("VARIANTE_DE_MODELO",
                    "El producto es una variante: publica su modelo y excluye las variantes que no quieras mostrar");
        }
        ProductoPublicado p = productos.findById(productoId).orElseGet(() -> new ProductoPublicado(productoId));
        p.excluido = false;
        datosPublicacion(d, x -> p.descripcion = x, x -> p.orden = x, x -> p.destacado = x);
        productos.save(p);
        tiendaParaCambiar();
    }

    @Transactional
    public void despublicarProducto(UUID productoId) {
        productos.findById(productoId).filter(p -> !p.excluido)
                .orElseThrow(() -> ErrorNegocio.noEncontrado("El producto no está publicado"));
        productos.deleteById(productoId);
        tiendaParaCambiar();
    }

    /** Publica los productos sueltos activos de la categoría y sus subcategorías; devuelve cuántos. */
    @Transactional
    public int publicarCategoria(UUID categoriaId) {
        if (catalogo.categorias().stream().noneMatch(c -> c.id().equals(categoriaId))) {
            throw ErrorNegocio.noEncontrado("Categoría no encontrada");
        }
        Set<UUID> cats = vitrina.conSubcategorias(categoriaId);
        int n = 0;
        for (ProductoInfo i : catalogo.activos()) {
            if (i.modeloId() != null || i.categoriaId() == null || !cats.contains(i.categoriaId())) continue;
            ProductoPublicado p = productos.findById(i.id()).orElseGet(() -> new ProductoPublicado(i.id()));
            p.excluido = false;
            productos.save(p);
            n++;
        }
        tiendaParaCambiar();
        return n;
    }

    @Transactional
    public void publicarModelo(UUID modeloId, PublicacionDatos d) {
        if (catalogo.modelo(modeloId).isEmpty()) throw ErrorNegocio.noEncontrado("Modelo no encontrado");
        ModeloPublicado m = modelos.findById(modeloId).orElseGet(() -> new ModeloPublicado(modeloId));
        datosPublicacion(d, x -> m.descripcion = x, x -> m.orden = x, x -> m.destacado = x);
        modelos.save(m);
        tiendaParaCambiar();
    }

    @Transactional
    public void despublicarModelo(UUID modeloId) {
        modelos.findById(modeloId).orElseThrow(() -> ErrorNegocio.noEncontrado("El modelo no está publicado"));
        modelos.deleteById(modeloId);
        tiendaParaCambiar();
    }

    private ProductoInfo varianteDe(UUID modeloId, UUID productoId) {
        ProductoInfo i = catalogo.producto(productoId)
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Producto no encontrado"));
        if (!modeloId.equals(i.modeloId())) throw ErrorNegocio.validacion("productoId", "No es una variante del modelo");
        return i;
    }

    @Transactional
    public void excluirVariante(UUID modeloId, UUID productoId) {
        varianteDe(modeloId, productoId);
        ProductoPublicado p = productos.findById(productoId).orElseGet(() -> new ProductoPublicado(productoId));
        p.excluido = true;
        productos.save(p);
        tiendaParaCambiar();
    }

    @Transactional
    public void incluirVariante(UUID modeloId, UUID productoId) {
        varianteDe(modeloId, productoId);
        productos.findById(productoId).filter(p -> p.excluido).ifPresent(productos::delete);
        tiendaParaCambiar();
    }

    // ---------- Vista ----------

    private Vista vista(TiendaWeb t) {
        List<RecojoVista> rs = recojos.findAll().stream()
                .map(r -> new RecojoVista(r.sedeId, sedes.nombre(r.sedeId), r.almacenId)).toList();
        return new Vista(t.slug, t.nombre, t.descripcion, t.whatsapp, t.horario, t.bienvenida, t.mediosPago, t.canales,
                t.color, t.logoRuta != null, t.modoReserva, t.horasConfirmar, t.horasReserva, t.modoDisponibilidad,
                t.umbral, t.cantidadMaxima, t.maxPendientes, t.pedidosTelefonoDia, t.pendientesTelefono, t.publicada,
                banners.findAllByOrderByOrdenAsc().stream().map(BannerVista::de).toList(), rs,
                zonas.findAllByOrderByNombreAsc().stream().map(ZonaVista::de).toList(), t.modificadoEn, t.mostrarCupo,
                t.pagoEnLinea, t.minutosPago, pagos.publico(t));
    }

    static boolean esCanal(TiendaWeb t, String canal) {
        return t.canales != null && t.canales.contains(canal);
    }

    static boolean esEntrega(String tipo) {
        return Pedidos.RECOJO.equals(tipo) || Pedidos.DELIVERY.equals(tipo);
    }
}
