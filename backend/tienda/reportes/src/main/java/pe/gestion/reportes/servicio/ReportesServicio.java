package pe.gestion.reportes.servicio;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.compartido.api.FuenteReporte;
import pe.gestion.compartido.auditoria.Accion;
import pe.gestion.compartido.auditoria.RegistroAuditoria;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.seguridad.Costos;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.reportes.consulta.ConstructorConsulta;
import pe.gestion.reportes.consulta.Definicion;
import pe.gestion.reportes.consulta.Definicion.Filtro;
import pe.gestion.reportes.consulta.LimpiezaCostos;
import pe.gestion.reportes.consulta.ValidadorDefinicion;
import pe.gestion.reportes.datos.Reporte;
import pe.gestion.reportes.datos.ReporteRepositorio;
import pe.gestion.reportes.servicio.EjecucionReportes.Resultado;

/**
 * Reportes personalizados de la empresa: catálogo de fuentes, guardado, duplicado, ejecución y vista previa. Quien no
 * tiene {@code INVENTARIO:COSTOS} usa los reportes guardados sin sus costos ni su ganancia ({@link LimpiezaCostos}) y
 * no puede armar ni cambiar uno que los tenga.
 */
@Service
public class ReportesServicio {

    private static final Logger LOG = LoggerFactory.getLogger(ReportesServicio.class);

    public static final int MAX_NOMBRE = 120;
    public static final int MAX_DESCRIPCION = 500;
    public static final int TAMANO_PAGINA = 100;
    public static final int MAX_TAMANO_PAGINA = 500;

    public record CampoVista(String codigo, String etiqueta, String tipo, List<String> valores) {}

    public record FuenteVista(String codigo, String nombre, String grupo, String campoFecha, List<CampoVista> campos) {}

    public record Guardar(String nombre, String descripcion, String fuente, Definicion definicion) {}

    public record ReporteResumen(UUID id, String nombre, String descripcion, String fuente, String fuenteNombre,
                                 OffsetDateTime creadoEn, OffsetDateTime modificadoEn) {}

    public record ReporteVista(UUID id, String nombre, String descripcion, String fuente, Definicion definicion,
                               UUID creadoPor, OffsetDateTime creadoEn, UUID modificadoPor,
                               OffsetDateTime modificadoEn, boolean costosOcultos) {}

    public record Ejecucion(List<Filtro> filtros, Integer pagina, Integer tamano) {}

    public record VistaPrevia(String fuente, Definicion definicion, Integer pagina, Integer tamano) {}

    /** Lo que se necesita para exportar un reporte: su nombre, la fuente, el diseño, los filtros y el resultado. */
    public record ParaExportar(String nombre, FuenteReporte fuente, Definicion definicion, List<Filtro> filtros,
                               Resultado resultado) {}

    private final ReporteRepositorio reportes;
    private final CatalogoFuentes catalogo;
    private final EjecucionReportes ejecucion;
    private final RegistroAuditoria auditoria;

    ReportesServicio(ReporteRepositorio reportes, CatalogoFuentes catalogo, EjecucionReportes ejecucion,
                     RegistroAuditoria auditoria) {
        this.auditoria = auditoria;
        this.reportes = reportes;
        this.catalogo = catalogo;
        this.ejecucion = ejecucion;
    }

    // ---------- Fuentes ----------

    public List<FuenteVista> fuentes() {
        boolean costos = Costos.visibles();
        return catalogo.usables().stream().map(f -> new FuenteVista(f.codigo(), f.nombre(), f.grupo(), f.campoFecha(),
                f.campos().stream().filter(c -> costos || !c.costo()).map(c -> new CampoVista(c.codigo(),
                        c.etiqueta(), c.tipo(), c.valores().isEmpty() ? null : c.valores())).toList())).toList();
    }

    // ---------- Reportes guardados ----------

    @Transactional(readOnly = true)
    public List<ReporteResumen> listar() {
        return reportes.findAllByOrderByNombreAsc().stream().filter(r -> catalogo.puedeUsar(r.getFuente()))
                .filter(this::listable)
                .map(r -> new ReporteResumen(r.getId(), r.getNombre(), r.getDescripcion(), r.getFuente(),
                        catalogo.exigir(r.getFuente()).nombre(), r.getCreadoEn(), r.getModificadoEn()))
                .toList();
    }

    @Transactional(readOnly = true)
    public ReporteVista consultar(UUID id) {
        return vista(buscar(id));
    }

    @Transactional
    public ReporteVista crear(Guardar datos) {
        Datos d = validar(datos);
        nombreLibre(d.nombre(), null);
        return guardar(new Reporte(d.nombre(), d.descripcion(), d.fuente().codigo(), datos.definicion()));
    }

    @Transactional
    public ReporteVista actualizar(UUID id, Guardar datos) {
        Reporte r = buscar(id);
        exigirSinCostos(catalogo.exigir(r.getFuente()), r.getDefinicion());
        Datos d = validar(datos);
        nombreLibre(d.nombre(), id);
        r.cambiar(d.nombre(), d.descripcion(), d.fuente().codigo(), datos.definicion());
        return guardar(r);
    }

    @Transactional
    public void eliminar(UUID id) {
        Reporte r = buscar(id);
        exigirSinCostos(catalogo.exigir(r.getFuente()), r.getDefinicion());
        reportes.delete(r);
    }

    @Transactional
    public ReporteVista duplicar(UUID id) {
        Reporte r = buscar(id);
        exigirSinCostos(catalogo.exigir(r.getFuente()), r.getDefinicion());
        String nombre = null;
        for (int i = 1; i <= 1000 && nombre == null; i++) {
            String sufijo = i == 1 ? " (copia)" : " (copia " + i + ")";
            String base = r.getNombre();
            if (base.length() + sufijo.length() > MAX_NOMBRE) base = base.substring(0, MAX_NOMBRE - sufijo.length());
            String candidato = base + sufijo;
            if (reportes.conNombre(candidato).isEmpty()) nombre = candidato;
        }
        if (nombre == null) throw duplicado(r.getNombre() + " (copia)");
        return guardar(new Reporte(nombre, r.getDescripcion(), r.getFuente(), r.getDefinicion()));
    }

    // ---------- Ejecución ----------

    public Resultado ejecutar(UUID id, Ejecucion datos) {
        Reporte r = buscar(id);
        FuenteReporte fuente = catalogo.exigir(r.getFuente());
        Definicion d = exigirVisible(fuente, r.getDefinicion());
        List<Filtro> filtros = filtros(fuente, d, datos == null ? null : datos.filtros());
        return ejecucion.ejecutar(fuente, d, filtros, pagina(datos == null ? null : datos.pagina()),
                tamano(datos == null ? null : datos.tamano())).conCostosOcultos(ocultos(fuente, r.getDefinicion()));
    }

    public Resultado vistaPrevia(VistaPrevia datos) {
        if (datos == null) throw ErrorNegocio.validacion("fuente", "Indique la fuente y el diseño");
        FuenteReporte fuente = catalogo.exigir(datos.fuente());
        ValidadorDefinicion.validar(fuente, datos.definicion());
        exigirSinCostos(fuente, datos.definicion());
        return ejecucion.ejecutar(fuente, datos.definicion(), datos.definicion().filtrosSeguros(),
                pagina(datos.pagina()), tamano(datos.tamano()));
    }

    /**
     * Todas las filas de un reporte guardado, para exportar en el formato indicado. La exportación queda en la
     * auditoría como {@code REPORTES.REPORTE_EXPORTADO} con el reporte y el formato.
     */
    public ParaExportar paraExportar(UUID id, List<Filtro> adicionales, String formato) {
        Reporte r = buscar(id);
        FuenteReporte fuente = catalogo.exigir(r.getFuente());
        Definicion d = exigirVisible(fuente, r.getDefinicion());
        List<Filtro> filtros = filtros(fuente, d, adicionales);
        Resultado resultado = ejecucion.ejecutarTodo(fuente, d, filtros)
                .conCostosOcultos(ocultos(fuente, r.getDefinicion()));
        auditoria.accion(Accion.de(Modulos.REPORTES, "REPORTES.REPORTE_EXPORTADO", "REPORTE", r.getId())
                .detalle("nombre", r.getNombre())
                .detalle("fuente", fuente.codigo())
                .detalle("formato", formato)
                .detalle("filtros", adicionales == null || adicionales.isEmpty() ? null : adicionales)
                .detalle("filas", resultado.filas() == null ? null : resultado.filas().size()));
        return new ParaExportar(r.getNombre(), fuente, d, filtros, resultado);
    }

    private static List<Filtro> filtros(FuenteReporte fuente, Definicion d, List<Filtro> adicionales) {
        if (adicionales != null) {
            ValidadorDefinicion.filtros(fuente, adicionales, "filtros");
            // Filtrar por un costo permitiría averiguarlo por aproximación.
            if (!Costos.visibles() && LimpiezaCostos.usa(fuente, adicionales)) throw costosNoPermitidos();
        }
        return ConstructorConsulta.combinar(d.filtrosSeguros(), adicionales);
    }

    private static int pagina(Integer pagina) {
        if (pagina == null) return 0;
        if (pagina < 0) throw ErrorNegocio.validacion("pagina", "La página empieza en 0");
        return pagina;
    }

    private static int tamano(Integer tamano) {
        if (tamano == null) return TAMANO_PAGINA;
        if (tamano < 1 || tamano > MAX_TAMANO_PAGINA) {
            throw ErrorNegocio.validacion("tamano", "El tamaño de página va de 1 a " + MAX_TAMANO_PAGINA);
        }
        return tamano;
    }

    // ---------- Apoyo ----------

    private record Datos(String nombre, String descripcion, FuenteReporte fuente) {}

    private Datos validar(Guardar datos) {
        if (datos == null) throw ErrorNegocio.validacion("nombre", "Indique el nombre, la fuente y el diseño");
        String nombre = datos.nombre() == null ? "" : datos.nombre().trim();
        if (nombre.isEmpty()) throw ErrorNegocio.validacion("nombre", "Indique el nombre del reporte");
        if (nombre.length() > MAX_NOMBRE) {
            throw ErrorNegocio.validacion("nombre", "El nombre admite hasta " + MAX_NOMBRE + " caracteres");
        }
        String descripcion = datos.descripcion() == null || datos.descripcion().isBlank() ? null
                : datos.descripcion().trim();
        if (descripcion != null && descripcion.length() > MAX_DESCRIPCION) {
            throw ErrorNegocio.validacion("descripcion", "La descripción admite hasta " + MAX_DESCRIPCION
                    + " caracteres");
        }
        FuenteReporte fuente = catalogo.exigir(datos.fuente());
        ValidadorDefinicion.validar(fuente, datos.definicion());
        exigirSinCostos(fuente, datos.definicion());
        return new Datos(nombre, descripcion, fuente);
    }

    private void nombreLibre(String nombre, UUID propio) {
        reportes.conNombre(nombre).filter(r -> !r.getId().equals(propio)).ifPresent(r -> {
            throw duplicado(nombre);
        });
    }

    private static ErrorNegocio duplicado(String nombre) {
        return new ErrorNegocio(HttpStatus.CONFLICT, "REPORTE_DUPLICADO", "Ya existe un reporte llamado " + nombre)
                .con("nombre", nombre);
    }

    private ReporteVista guardar(Reporte r) {
        try {
            return vista(reportes.saveAndFlush(r));
        } catch (DataIntegrityViolationException e) {
            throw duplicado(r.getNombre());
        }
    }

    private Reporte buscar(UUID id) {
        return reportes.findById(id).orElseThrow(() -> ErrorNegocio.noEncontrado("Reporte no encontrado"));
    }

    private ReporteVista vista(Reporte r) {
        FuenteReporte fuente = catalogo.exigir(r.getFuente());
        return new ReporteVista(r.getId(), r.getNombre(), r.getDescripcion(), r.getFuente(),
                exigirVisible(fuente, r.getDefinicion()), r.getCreadoPor(), r.getCreadoEn(), r.getModificadoPor(),
                r.getModificadoEn(), ocultos(fuente, r.getDefinicion()));
    }

    // ---------- Costos y ganancia ----------

    /** El diseño que puede ver el usuario; vacío si sin los costos el reporte no se puede usar. */
    private static Optional<Definicion> visible(FuenteReporte fuente, Definicion d) {
        return Costos.visibles() ? Optional.of(d) : LimpiezaCostos.limpiar(fuente, d);
    }

    /** Un diseño dañado fuera de la aplicación deja fuera a ese reporte, no a toda la lista. */
    private boolean listable(Reporte r) {
        if (Costos.visibles()) return true;
        try {
            return visible(catalogo.exigir(r.getFuente()), r.getDefinicion()).isPresent();
        } catch (RuntimeException e) {
            LOG.warn("El reporte {} tiene un diseño que no se puede leer y no se lista", r.getId(), e);
            return false;
        }
    }

    private static Definicion exigirVisible(FuenteReporte fuente, Definicion d) {
        return visible(fuente, d).orElseThrow(() -> new AccessDeniedException("Sin acceso a los costos"));
    }

    private static boolean ocultos(FuenteReporte fuente, Definicion d) {
        return !Costos.visibles() && LimpiezaCostos.usa(fuente, d);
    }

    private static void exigirSinCostos(FuenteReporte fuente, Definicion d) {
        if (ocultos(fuente, d)) throw costosNoPermitidos();
    }

    private static ErrorNegocio costosNoPermitidos() {
        return ErrorNegocio.accesoDenegado("COSTOS_NO_PERMITIDOS",
                "Tu rol no permite usar costos ni ganancia en los reportes");
    }
}
