package pe.gestion.precios.servicio;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.catalogo.CatalogoApi;
import pe.gestion.catalogo.CatalogoApi.CambioPrecio;
import pe.gestion.catalogo.CatalogoApi.ProductoInfo;
import pe.gestion.compartido.auditoria.Accion;
import pe.gestion.compartido.auditoria.Cambios;
import pe.gestion.compartido.auditoria.RegistroAuditoria;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.UsuarioActual;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.precios.datos.PrecioProgramado;
import pe.gestion.precios.datos.RepositoriosPrecios.PrecioProgramadoRepositorio;

/** Precio base de cada producto: consulta con margen y sugerido, cambios inmediatos y programados, margen bajo. */
@Service
public class PreciosServicio {

    public static final String PRECIO_PROGRAMADO_DUPLICADO = "PRECIO_PROGRAMADO_DUPLICADO";

    public record CambioDatos(BigDecimal precio, String motivo, LocalDate desde) {}

    public record ProgramadoVista(UUID id, BigDecimal precio, LocalDate desde, String motivo, UUID loteId) {}

    public record ProductoPrecio(UUID productoId, String codigo, String nombre, UUID categoriaId, boolean activo,
                                 BigDecimal precio, BigDecimal costoPromedio, BigDecimal ultimoCosto,
                                 BigDecimal costoBase, String baseCosto, BigDecimal margenReal,
                                 BigDecimal margenObjetivo, String origenMargen, UUID origenMargenId,
                                 BigDecimal precioSugerido, BigDecimal diferencia, String motivoSinSugerido,
                                 List<ProgramadoVista> programados) {}

    public record MargenBajo(UUID productoId, String codigo, String nombre, UUID categoriaId, BigDecimal costoBase,
                             BigDecimal precio, BigDecimal margenReal, BigDecimal margenObjetivo,
                             BigDecimal brecha, BigDecimal precioSugerido, BigDecimal diferencia) {}

    private final CatalogoApi catalogo;
    private final MargenesServicio margenes;
    private final PrecioProgramadoRepositorio programados;
    private final pe.gestion.compartido.api.SedeConsulta sedes;
    private final PreciosSedeServicio preciosSede;
    private final RegistroAuditoria auditoria;

    PreciosServicio(CatalogoApi catalogo, MargenesServicio margenes, PrecioProgramadoRepositorio programados,
                    pe.gestion.compartido.api.SedeConsulta sedes, PreciosSedeServicio preciosSede,
                    RegistroAuditoria auditoria) {
        this.auditoria = auditoria;
        this.sedes = sedes;
        this.preciosSede = preciosSede;
        this.catalogo = catalogo;
        this.margenes = margenes;
        this.programados = programados;
    }

    ProductoInfo productoRequerido(UUID id) {
        return catalogo.producto(id).orElseThrow(() -> ErrorNegocio.noEncontrado("Producto no encontrado"));
    }

    @Transactional(readOnly = true)
    public ProductoPrecio consultar(UUID productoId) {
        ProductoInfo p = productoRequerido(productoId);
        Tarifario t = margenes.tarifario(List.of(productoId));
        Tarifario.Calculo c = t.calcular(p);
        List<ProgramadoVista> pendientes = programados
                .findByProductoIdAndEstadoOrderByDesdeAsc(productoId, PrecioProgramado.PENDIENTE).stream()
                .filter(x -> x.getSedeId() == null)
                .map(x -> new ProgramadoVista(x.getId(), x.getPrecio(), x.getDesde(), x.getMotivo(), x.getLoteId()))
                .toList();
        return new ProductoPrecio(p.id(), p.codigo(), p.nombre(), p.categoriaId(), p.activo(), p.precio(),
                c.costoPromedio(), c.ultimoCosto(), c.costoBase(), t.baseCosto(), c.margenReal(), c.margenObjetivo(),
                c.origenMargen(), c.origenMargenId(), c.precioSugerido(),
                c.precioSugerido() == null ? null : c.precioSugerido().subtract(p.precio()), c.motivoSinSugerido(),
                pendientes);
    }

    @Transactional(readOnly = true)
    public List<CambioPrecio> historial(UUID productoId) {
        return historial(productoId, null);
    }

    /** Con sede, solo los cambios del precio de esa sede; sin ella, el precio base y las sedes del usuario. */
    @Transactional(readOnly = true)
    public List<CambioPrecio> historial(UUID productoId, UUID sedeId) {
        productoRequerido(productoId);
        if (sedeId != null) {
            return catalogo.historialPrecio(productoId, sedes.resolver(sedeId));
        }
        return catalogo.historialPrecio(productoId).stream()
                .filter(c -> c.sedeId() == null || sedes.tieneAcceso(c.sedeId())).toList();
    }

    /** Sin fecha o con la de hoy cambia ya; con una fecha futura programa el cambio. */
    @Transactional
    public ProductoPrecio cambiar(UUID productoId, CambioDatos d) {
        ProductoInfo p = productoRequerido(productoId);
        if (d == null || d.precio() == null || d.precio().signum() < 0) {
            throw ErrorNegocio.validacion("precio", "El precio es obligatorio y no puede ser negativo");
        }
        BigDecimal precio = d.precio().setScale(2, java.math.RoundingMode.HALF_UP);
        LocalDate hoy = Fechas.hoy();
        String motivo = motivo(d.motivo());
        if (d.desde() == null || d.desde().equals(hoy)) {
            if (catalogo.cambiarPrecio(productoId, precio, CatalogoApi.ORIGEN_CAMBIO, motivo)) {
                auditoria.accion(precioCambiado(productoId, null, p.precio(), precio, CatalogoApi.ORIGEN_CAMBIO,
                        motivo));
            }
        } else {
            UUID id = programar(productoId, precio, d.desde(), motivo, null, hoy);
            auditoria.accion(precioProgramado(id, productoId, null, precio, d.desde(), motivo));
        }
        return consultar(productoId);
    }

    /** Acción {@code PRECIOS.PRECIO_CAMBIADO} del producto, con la sede si el precio es de una sede. */
    static Accion precioCambiado(UUID productoId, UUID sedeId, BigDecimal antes, BigDecimal despues, String origen,
                                 String motivo) {
        return Accion.de(Modulos.PRECIOS, "PRECIOS.PRECIO_CAMBIADO", "PRODUCTO", productoId).sede(sedeId)
                .cambios(Cambios.nuevos().de("precio", antes, despues)).detalle("origen", origen)
                .detalle("motivo", motivo);
    }

    /** Acción {@code PRECIOS.PRECIO_PROGRAMADO}: el precio nuevo y su fecha, que todavía no rige. */
    static Accion precioProgramado(UUID programadoId, UUID productoId, UUID sedeId, BigDecimal precio, LocalDate desde,
                                   String motivo) {
        return Accion.de(Modulos.PRECIOS, "PRECIOS.PRECIO_PROGRAMADO", "PRODUCTO", productoId).sede(sedeId)
                .detalle("programadoId", programadoId).detalle("precio", precio).detalle("desde", desde.toString())
                .detalle("motivo", motivo);
    }

    UUID programar(UUID productoId, BigDecimal precio, LocalDate desde, String motivo, UUID loteId, LocalDate hoy) {
        if (desde.isBefore(hoy)) {
            throw ErrorNegocio.validacion("desde", "La fecha del cambio no puede ser anterior a hoy");
        }
        if (programados.pendienteEn(productoId, desde, null)) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, PRECIO_PROGRAMADO_DUPLICADO,
                    "El producto ya tiene un cambio de precio programado para el " + desde)
                    .con("productoId", productoId).con("desde", desde);
        }
        return programados.save(new PrecioProgramado(productoId, precio, desde, motivo, loteId,
                UsuarioActual.id().orElse(null))).getId();
    }

    @Transactional
    public void cancelar(UUID programadoId) {
        PrecioProgramado p = programados.findById(programadoId)
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Cambio programado no encontrado"));
        // El cambio de una sede ajena no se cancela (403); el de toda la empresa sigue como hoy.
        if (p.getSedeId() != null && !sedes.tieneAcceso(p.getSedeId())) {
            throw ErrorNegocio.accesoDenegado("SEDE_NO_PERMITIDA", "No tiene acceso a la sede de este cambio de precio");
        }
        if (!PrecioProgramado.PENDIENTE.equals(p.getEstado())) {
            throw ErrorNegocio.conflicto("El cambio programado ya está " + p.getEstado());
        }
        String antes = p.getEstado();
        p.cancelar(UsuarioActual.id().orElse(null));
        auditoria.accion(Accion.de(Modulos.PRECIOS, "PRECIOS.PROGRAMADO_CANCELADO", "PRECIO_PROGRAMADO", programadoId)
                .sede(p.getSedeId()).cambios(Cambios.nuevos().de("estado", antes, p.getEstado()))
                .detalle("productoId", p.getProductoId()).detalle("precio", p.getPrecio())
                .detalle("desde", p.getDesde().toString()));
    }

    /** Productos activos con costo cuyo margen real está por debajo del objetivo, de mayor a menor brecha. */
    @Transactional(readOnly = true)
    public List<MargenBajo> margenBajo(UUID categoriaId) {
        return margenBajo(categoriaId, null);
    }

    /** Con sede, cada producto se evalúa con su precio vigente en ella. */
    @Transactional(readOnly = true)
    public List<MargenBajo> margenBajo(UUID categoriaId, UUID sedeId) {
        UUID sede = sedeId == null ? null : sedes.resolver(sedeId);
        List<ProductoInfo> activos = catalogo.activos();
        java.util.Map<UUID, BigDecimal> deSede = sede == null ? java.util.Map.of()
                : preciosSede.preciosDeSede(sede, activos.stream().map(ProductoInfo::id).toList());
        Tarifario t = margenes.tarifario(activos.stream().map(ProductoInfo::id).toList());
        Set<UUID> categorias = null;
        if (categoriaId != null) {
            if (!t.existeCategoria(categoriaId)) {
                throw ErrorNegocio.validacion("categoriaId", "Categoría no válida");
            }
            categorias = t.descendientes(categoriaId);
        }
        final Set<UUID> filtro = categorias;
        return activos.stream()
                .filter(p -> filtro == null || (p.categoriaId() != null && filtro.contains(p.categoriaId())))
                .map(p -> {
                    Tarifario.Calculo c = t.calcular(p);
                    BigDecimal precio = deSede.getOrDefault(p.id(), p.precio());
                    BigDecimal margen = deSede.containsKey(p.id()) && c.costoBase() != null
                            ? CalculoPrecio.margen(precio, c.costoBase()) : c.margenReal();
                    if (margen == null || margen.compareTo(c.margenObjetivo()) >= 0) return null;
                    return new MargenBajo(p.id(), p.codigo(), p.nombre(), p.categoriaId(), c.costoBase(), precio,
                            margen, c.margenObjetivo(), c.margenObjetivo().subtract(margen),
                            c.precioSugerido(), c.precioSugerido().subtract(precio));
                })
                .filter(java.util.Objects::nonNull)
                .sorted(Comparator.comparing(MargenBajo::brecha).reversed())
                .toList();
    }

    static String motivo(String m) {
        if (m == null || m.isBlank()) return null;
        if (m.length() > 300) throw ErrorNegocio.validacion("motivo", "El motivo no puede pasar de 300 caracteres");
        return m.trim();
    }
}
