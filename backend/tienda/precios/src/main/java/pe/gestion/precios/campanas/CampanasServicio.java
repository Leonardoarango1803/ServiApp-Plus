package pe.gestion.precios.campanas;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import pe.gestion.catalogo.CatalogoApi;
import pe.gestion.compartido.api.SedeConsulta;
import pe.gestion.compartido.archivos.AlmacenArchivos;
import pe.gestion.compartido.archivos.Imagenes;
import pe.gestion.compartido.auditoria.Accion;
import pe.gestion.compartido.auditoria.Cambios;
import pe.gestion.compartido.auditoria.RegistroAuditoria;
import pe.gestion.compartido.contexto.ContextoEmpresa;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.UsuarioActual;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.precios.datos.Campana;
import pe.gestion.precios.datos.Cupon;
import pe.gestion.precios.datos.Promocion;
import pe.gestion.precios.datos.RepositoriosPrecios.CampanaRepositorio;
import pe.gestion.precios.datos.RepositoriosPrecios.CuponRepositorio;
import pe.gestion.precios.datos.RepositoriosPrecios.PromocionRepositorio;
import pe.gestion.precios.promociones.PromocionesServicio;

/**
 * Campañas de fechas especiales: alta, edición, vínculo con promociones y cupones (a lo sumo una campaña por cada uno),
 * banner y cancelación, que pausa sus promociones y desactiva sus cupones.
 */
@Service
public class CampanasServicio {

    public static final String PROMOCION_EN_OTRA_CAMPANA = "PROMOCION_EN_OTRA_CAMPANA";
    public static final String CAMPANA_CANCELADA = "CAMPANA_CANCELADA";
    public static final String CAMPANA_FINALIZADA = "CAMPANA_FINALIZADA";
    static final int MAX_DESTACADOS = 60;
    /** Duración máxima de una campaña: su simulación se arma por día (cambio limitar-rangos-y-ejecuciones). */
    static final int MAX_DIAS = 366;
    private static final Pattern CODIGO = Pattern.compile("[A-Za-z0-9_-]{3,40}");

    /** Producto o modelo destacado: uno de los dos. */
    public record DestacadoDatos(UUID productoId, UUID modeloId) {}

    /**
     * {@code canales} vacío = todos. {@code borrador}: la campaña queda en BORRADOR; nulo al editar conserva lo que
     * tenía.
     */
    public record CampanaDatos(String codigo, String nombre, String descripcion, LocalDate desde, LocalDate hasta,
                               List<String> canales, List<DestacadoDatos> destacados, List<UUID> promociones,
                               List<UUID> cupones, Boolean borrador) {}

    public record PromocionVinculada(UUID id, String nombre, String tipo, String estado) {}

    public record CuponVinculado(UUID id, String codigo, boolean activo) {}

    public record CampanaVista(UUID id, String codigo, String nombre, String descripcion, LocalDate desde,
                               LocalDate hasta, String estado, List<String> canales, List<DestacadoDatos> destacados,
                               List<PromocionVinculada> promociones, List<CuponVinculado> cupones, boolean conBanner,
                               OffsetDateTime canceladaEn, OffsetDateTime modificadoEn) {}

    /** Imagen para servir: tipo, huella y contenido. */
    public record Banner(String tipo, String sha256, byte[] contenido) {}

    private final CampanaRepositorio campanas;
    private final PromocionRepositorio promociones;
    private final CuponRepositorio cupones;
    private final CatalogoApi catalogo;
    private final AlmacenArchivos archivos;
    private final RegistroAuditoria auditoria;
    private final SedeConsulta sedes;

    CampanasServicio(CampanaRepositorio campanas, PromocionRepositorio promociones, CuponRepositorio cupones,
                     CatalogoApi catalogo, AlmacenArchivos archivos, RegistroAuditoria auditoria,
                     SedeConsulta sedes) {
        this.sedes = sedes;
        this.auditoria = auditoria;
        this.campanas = campanas;
        this.promociones = promociones;
        this.cupones = cupones;
        this.catalogo = catalogo;
        this.archivos = archivos;
    }

    @Transactional(readOnly = true)
    public List<CampanaVista> listar(String estado) {
        LocalDate hoy = Fechas.hoy();
        String filtro = estado == null || estado.isBlank() ? null : estado.trim().toUpperCase();
        return campanas.findAllByOrderByDesdeDescCodigoAsc().stream()
                .filter(c -> filtro == null || filtro.equals(c.estado(hoy)))
                .map(this::vista).toList();
    }

    @Transactional(readOnly = true)
    public CampanaVista consultar(UUID id) {
        return vista(entidad(id));
    }

    /** Campos de la campaña que se comparan en la auditoría; las fechas como texto. */
    static java.util.Map<String, Object> foto(Campana c) {
        java.util.Map<String, Object> f = new java.util.LinkedHashMap<>();
        f.put("codigo", c.getCodigo());
        f.put("nombre", c.getNombre());
        f.put("descripcion", c.getDescripcion());
        f.put("desde", c.getDesde() == null ? null : c.getDesde().toString());
        f.put("hasta", c.getHasta() == null ? null : c.getHasta().toString());
        f.put("canales", Set.copyOf(c.getCanales()));
        f.put("estado", c.getEstadoManual());
        return f;
    }

    private void auditar(String codigo, Campana c, Cambios cambios, CampanaDatos d) {
        Accion a = Accion.de(Modulos.PRECIOS, codigo, "CAMPANA", c.getId()).cambios(cambios)
                .detalle("codigo", c.getCodigo());
        if (d != null) {
            a = a.detalle("promociones", d.promociones()).detalle("cupones", d.cupones());
        }
        auditoria.accion(a);
    }

    @Transactional
    public CampanaVista crear(CampanaDatos d) {
        validar(d);
        if (campanas.existsByCodigoNormalizado(Campana.normalizar(d.codigo()))) {
            throw ErrorNegocio.conflicto("Ya existe una campaña con el código " + d.codigo().trim())
                    .con("codigo", d.codigo().trim());
        }
        Campana c = new Campana();
        aplicar(c, d);
        c.setEstadoManual(Boolean.TRUE.equals(d.borrador()) ? Campana.BORRADOR : null);
        campanas.saveAndFlush(c);
        vincular(c, d);
        auditar("PRECIOS.CAMPANA_CREADA", c, PromocionesServicio.cambios(null, foto(c)), d);
        return vista(c);
    }

    @Transactional
    public CampanaVista actualizar(UUID id, CampanaDatos d) {
        Campana c = entidad(id);
        if (Campana.CANCELADA.equals(c.getEstadoManual())) {
            throw ErrorNegocio.regla(CAMPANA_CANCELADA, "La campaña está cancelada y ya no se edita");
        }
        java.util.Map<String, Object> antes = foto(c);
        validar(d);
        String normalizado = Campana.normalizar(d.codigo());
        if (!normalizado.equals(c.getCodigoNormalizado()) && campanas.existsByCodigoNormalizado(normalizado)) {
            throw ErrorNegocio.conflicto("Ya existe una campaña con el código " + d.codigo().trim())
                    .con("codigo", d.codigo().trim());
        }
        aplicar(c, d);
        if (d.borrador() != null) c.setEstadoManual(d.borrador() ? Campana.BORRADOR : null);
        vincular(c, d);
        CampanaVista v = vista(campanas.saveAndFlush(c));
        auditar("PRECIOS.CAMPANA_EDITADA", c, PromocionesServicio.cambios(antes, foto(c)), d);
        return v;
    }

    /** Cancela la campaña: pausa sus promociones y desactiva sus cupones. Las ventas hechas no cambian. */
    @Transactional
    public CampanaVista cancelar(UUID id) {
        Campana c = entidad(id);
        // Pausa sus promociones: exige poder cambiarlas todas, o no cancela nada.
        List<Promocion> suyas = promociones.findByCampanaIdOrderByNombreAsc(id);
        suyas.forEach(p -> PromocionesServicio.exigirCambio(p.getSedes(), sedes));
        String estado = c.estado(Fechas.hoy());
        if (Campana.CANCELADA.equals(estado)) {
            throw ErrorNegocio.conflicto("La campaña ya está cancelada");
        }
        if (Campana.FINALIZADA.equals(estado)) {
            throw ErrorNegocio.regla(CAMPANA_FINALIZADA, "Una campaña finalizada no se cancela");
        }
        c.cancelar(UsuarioActual.id().orElse(null));
        auditar("PRECIOS.CAMPANA_CANCELADA", c, Cambios.nuevos().de("estado", estado, Campana.CANCELADA), null);
        suyas.forEach(p -> {
            if (Promocion.ACTIVA.equals(p.getEstado())) p.setEstado(Promocion.PAUSADA);
        });
        cupones.findByCampanaIdOrderByCodigoAsc(id).forEach(x -> x.setActivo(false));
        return vista(c);
    }

    // ---------- Banner ----------

    @Transactional
    public CampanaVista subirBanner(UUID id, byte[] contenido) {
        Campana c = entidad(id);
        Imagenes.Imagen img = Imagenes.validar(contenido, 2L * 1024 * 1024, 200, 4000, "archivo");
        String anterior = c.getBannerRuta();
        String ruta = archivos.guardar(ContextoEmpresa.requerida(), "campanas", img.extension(), img.contenido());
        alTerminar(ruta, false);
        c.setBanner(ruta, img.tipo(), img.sha256());
        alTerminar(anterior, true);
        return vista(c);
    }

    @Transactional
    public CampanaVista quitarBanner(UUID id) {
        Campana c = entidad(id);
        alTerminar(c.getBannerRuta(), true);
        c.setBanner(null, null, null);
        return vista(c);
    }

    @Transactional(readOnly = true)
    public Banner banner(UUID id) {
        Campana c = entidad(id);
        return banner(c).orElseThrow(() -> ErrorNegocio.noEncontrado("La campaña no tiene banner"));
    }

    java.util.Optional<Banner> banner(Campana c) {
        if (c.getBannerRuta() == null) return java.util.Optional.empty();
        return archivos.abrir(c.getBannerRuta()).map(b -> new Banner(c.getBannerTipo(), c.getBannerSha256(), b));
    }

    /** Borra el archivo si la transacción se confirma ({@code alConfirmar}) o si se revierte (archivo nuevo). */
    private void alTerminar(String ruta, boolean alConfirmar) {
        if (ruta == null) return;
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            if (alConfirmar) archivos.eliminar(ruta);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if ((status == STATUS_COMMITTED) == alConfirmar) archivos.eliminar(ruta);
            }
        });
    }

    // ---------- Apoyo ----------

    public java.util.Optional<Campana> buscar(UUID id) {
        return campanas.findById(id);
    }

    Campana entidad(UUID id) {
        return campanas.findById(id).orElseThrow(() -> ErrorNegocio.noEncontrado("Campaña no encontrada"));
    }

    private void validar(CampanaDatos d) {
        if (d == null || d.codigo() == null || !CODIGO.matcher(d.codigo().trim()).matches()) {
            throw ErrorNegocio.validacion("codigo", "El código tiene de 3 a 40 letras, números, - o _");
        }
        if (d.nombre() == null || d.nombre().isBlank() || d.nombre().trim().length() > 120) {
            throw ErrorNegocio.validacion("nombre", "El nombre es obligatorio, de hasta 120 caracteres");
        }
        if (d.descripcion() != null && d.descripcion().length() > 1000) {
            throw ErrorNegocio.validacion("descripcion", "La descripción tiene hasta 1000 caracteres");
        }
        if (d.desde() == null || d.hasta() == null) {
            throw ErrorNegocio.validacion("desde", "La campaña necesita fecha de inicio y de fin");
        }
        if (d.hasta().isBefore(d.desde())) {
            throw ErrorNegocio.validacion("hasta", "La fecha de fin no puede ser anterior a la de inicio");
        }
        if (java.time.temporal.ChronoUnit.DAYS.between(d.desde(), d.hasta()) + 1 > MAX_DIAS) {
            throw ErrorNegocio.validacion("hasta", "Una campaña dura hasta " + MAX_DIAS + " días");
        }
        List<DestacadoDatos> destacados = d.destacados() == null ? List.of() : d.destacados();
        if (destacados.size() > MAX_DESTACADOS) {
            throw ErrorNegocio.validacion("destacados", "La campaña admite hasta " + MAX_DESTACADOS + " destacados");
        }
        Set<UUID> productos = new HashSet<>();
        Set<UUID> modelos = new HashSet<>();
        for (DestacadoDatos x : destacados) {
            if (x == null || (x.productoId() == null) == (x.modeloId() == null)) {
                throw ErrorNegocio.validacion("destacados", "Cada destacado es un producto o un modelo");
            }
            if (x.productoId() != null && !productos.add(x.productoId())
                    || x.modeloId() != null && !modelos.add(x.modeloId())) {
                throw ErrorNegocio.validacion("destacados", "Hay destacados repetidos");
            }
        }
        if (!productos.isEmpty() && catalogo.productos(productos).size() != productos.size()) {
            throw ErrorNegocio.validacion("destacados", "Algún producto destacado no existe");
        }
        if (!modelos.isEmpty() && catalogo.modelosExistentes(modelos).size() != modelos.size()) {
            throw ErrorNegocio.validacion("destacados", "Algún modelo destacado no existe");
        }
    }

    private static void aplicar(Campana c, CampanaDatos d) {
        c.setCodigo(d.codigo());
        c.setNombre(d.nombre().trim());
        c.setDescripcion(d.descripcion() == null || d.descripcion().isBlank() ? null : d.descripcion().trim());
        c.setDesde(d.desde());
        c.setHasta(d.hasta());
        c.getCanales().clear();
        c.getCanales().addAll(PromocionesServicio.canales(d.canales()));
        c.getDestacados().clear();
        if (d.destacados() != null) {
            d.destacados().forEach(x -> c.getDestacados().add(new Campana.Destacado(x.productoId(), x.modeloId())));
        }
    }

    /** Vincula las promociones y cupones indicados y desvincula los que ya no están. */
    private void vincular(Campana c, CampanaDatos d) {
        Set<UUID> idsPromociones = new LinkedHashSet<>(d.promociones() == null ? List.of() : d.promociones());
        Set<UUID> idsCupones = new LinkedHashSet<>(d.cupones() == null ? List.of() : d.cupones());
        List<Promocion> ps = promociones.findAllById(idsPromociones);
        if (ps.size() != idsPromociones.size()) {
            throw ErrorNegocio.validacion("promociones", "Alguna promoción no existe");
        }
        List<Cupon> cs = cupones.findAllById(idsCupones);
        if (cs.size() != idsCupones.size()) {
            throw ErrorNegocio.validacion("cupones", "Algún cupón no existe");
        }
        // Quita las que ya no vienen, salvo las que el usuario no ve: esas se conservan.
        List<Promocion> quitadas = promociones.findByCampanaIdOrderByNombreAsc(c.getId()).stream()
                .filter(p -> !idsPromociones.contains(p.getId()) && PromocionesServicio.visible(p, sedes)).toList();
        quitadas.forEach(p -> PromocionesServicio.exigirCambio(p.getSedes(), sedes));
        ps.stream().filter(p -> !c.getId().equals(p.getCampanaId()))
                .forEach(p -> PromocionesServicio.exigirCambio(p.getSedes(), sedes));
        for (Promocion p : ps) {
            if (p.getCampanaId() != null && !p.getCampanaId().equals(c.getId())) {
                throw enOtra("La promoción \"" + p.getNombre() + "\" ya pertenece a otra campaña", p.getCampanaId())
                        .con("promocionId", p.getId());
            }
        }
        for (Cupon x : cs) {
            if (x.getCampanaId() != null && !x.getCampanaId().equals(c.getId())) {
                throw enOtra("El cupón " + x.getCodigo() + " ya pertenece a otra campaña", x.getCampanaId())
                        .con("cuponId", x.getId());
            }
        }
        quitadas.forEach(p -> p.setCampanaId(null));
        cupones.findByCampanaIdOrderByCodigoAsc(c.getId()).stream()
                .filter(x -> !idsCupones.contains(x.getId())).forEach(x -> x.setCampanaId(null));
        ps.forEach(p -> p.setCampanaId(c.getId()));
        cs.forEach(x -> x.setCampanaId(c.getId()));
        promociones.flush();
    }

    private static ErrorNegocio enOtra(String mensaje, UUID otra) {
        return new ErrorNegocio(HttpStatus.CONFLICT, PROMOCION_EN_OTRA_CAMPANA, mensaje).con("campanaId", otra);
    }

    CampanaVista vista(Campana c) {
        return new CampanaVista(c.getId(), c.getCodigo(), c.getNombre(), c.getDescripcion(), c.getDesde(),
                c.getHasta(), c.estado(Fechas.hoy()), List.copyOf(c.getCanales()),
                c.getDestacados().stream().map(x -> new DestacadoDatos(x.getProductoId(), x.getModeloId())).toList(),
                promociones.findByCampanaIdOrderByNombreAsc(c.getId()).stream()
                        .filter(p -> PromocionesServicio.visible(p, sedes))
                        .map(p -> new PromocionVinculada(p.getId(), p.getNombre(), p.getTipo(), p.getEstado()))
                        .toList(),
                cupones.findByCampanaIdOrderByCodigoAsc(c.getId()).stream()
                        .map(x -> new CuponVinculado(x.getId(), x.getCodigo(), x.isActivo())).toList(),
                c.getBannerRuta() != null, c.getCanceladaEn(), c.getModificadoEn());
    }

    /** Productos destacados de la campaña, con las variantes de sus modelos destacados. */
    public Set<UUID> productosDestacados(Campana c) {
        Set<UUID> r = new LinkedHashSet<>();
        for (Campana.Destacado x : c.getDestacados()) {
            if (x.getProductoId() != null) r.add(x.getProductoId());
            else catalogo.modelo(x.getModeloId()).ifPresent(m -> m.variantes().forEach(v -> r.add(v.id())));
        }
        return r;
    }

    /** Campañas que se cruzan con el rango, sin las canceladas. */
    List<Campana> queCubren(LocalDate desde, LocalDate hasta) {
        return campanas.queSeCruzanCon(desde, hasta).stream()
                .filter(c -> !Campana.CANCELADA.equals(c.getEstadoManual())).toList();
    }
}
