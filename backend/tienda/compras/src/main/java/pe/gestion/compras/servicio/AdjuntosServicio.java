package pe.gestion.compras.servicio;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.compartido.api.SedeConsulta;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compras.datos.Adjunto;
import pe.gestion.compras.datos.AdjuntoContenido;
import pe.gestion.compras.datos.Compra;
import pe.gestion.compras.datos.PedidoCompra;
import pe.gestion.compras.datos.Recepcion;
import pe.gestion.compras.datos.RepositoriosCompras.AdjuntoContenidoRepositorio;
import pe.gestion.compras.datos.RepositoriosCompras.AdjuntoRepositorio;
import pe.gestion.compras.datos.RepositoriosCompras.CompraRepositorio;
import pe.gestion.compras.datos.RepositoriosCompras.PedidoRepositorio;
import pe.gestion.compras.datos.RepositoriosCompras.RecepcionRepositorio;

/**
 * Fotos y documentos adjuntos a pedidos, compras y recepciones (design D6): JPG, PNG, WEBP o PDF de hasta 5 MB,
 * validados por extensión, tipo declarado y bytes iniciales; hasta 10 por documento.
 */
@Service
public class AdjuntosServicio {

    public static final String COMPRA = "COMPRA";
    public static final long MAXIMO_BYTES = 5L * 1024 * 1024;
    public static final int MAXIMO_POR_ENTIDAD = 10;

    public record AdjuntoVista(UUID id, String entidad, UUID entidadId, String nombre, String tipoContenido,
                               long tamano, String descripcion, UUID registradoPor, OffsetDateTime registradoEn) {}

    public record Archivo(String nombre, String tipoContenido, byte[] contenido) {}

    private static final Map<String, String> TIPOS = Map.of(
            "jpg", "image/jpeg", "jpeg", "image/jpeg", "png", "image/png", "webp", "image/webp",
            "pdf", "application/pdf");

    private final AdjuntoRepositorio adjuntos;
    private final AdjuntoContenidoRepositorio contenidos;
    private final PedidoRepositorio pedidos;
    private final CompraRepositorio compras;
    private final RecepcionRepositorio recepciones;
    private final SedeConsulta sedes;

    AdjuntosServicio(AdjuntoRepositorio adjuntos, AdjuntoContenidoRepositorio contenidos, PedidoRepositorio pedidos,
                     CompraRepositorio compras, RecepcionRepositorio recepciones, SedeConsulta sedes) {
        this.sedes = sedes;
        this.adjuntos = adjuntos;
        this.contenidos = contenidos;
        this.pedidos = pedidos;
        this.compras = compras;
        this.recepciones = recepciones;
    }

    /** Tipo de entidad según el tramo de la ruta: pedidos, compras o recepciones. */
    public static String entidad(String tipo) {
        String t = tipo == null ? "" : tipo.toUpperCase(Locale.ROOT);
        return switch (t) {
            case "PEDIDOS" -> SoporteCompras.PEDIDO;
            case "COMPRAS" -> COMPRA;
            case "RECEPCIONES" -> SoporteCompras.RECEPCION;
            default -> throw ErrorNegocio.noEncontrado("Tipo de documento no reconocido: " + tipo);
        };
    }

    /** Sede del documento al que pertenecen los adjuntos; 404 si no existe. */
    private UUID sedeDe(String entidad, UUID id) {
        return (switch (entidad) {
            case SoporteCompras.PEDIDO -> pedidos.findById(id).map(PedidoCompra::getSedeId);
            case COMPRA -> compras.findById(id).map(Compra::getSedeId);
            default -> recepciones.findById(id).map(Recepcion::getSedeId);
        }).orElseThrow(() -> ErrorNegocio.noEncontrado("Documento no encontrado"));
    }

    private void exigirVisible(String entidad, UUID id) {
        if (!sedes.visible(sedeDe(entidad, id))) {
            throw ErrorNegocio.noEncontrado("Documento no encontrado");
        }
    }

    private static boolean empieza(byte[] b, int... firma) {
        if (b.length < firma.length) return false;
        for (int i = 0; i < firma.length; i++) {
            if ((b[i] & 0xFF) != firma[i]) return false;
        }
        return true;
    }

    /** Tipo real según los bytes iniciales, o null si no es un formato permitido. */
    static String tipoReal(byte[] b) {
        if (empieza(b, 0xFF, 0xD8, 0xFF)) return "image/jpeg";
        if (empieza(b, 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)) return "image/png";
        if (empieza(b, 0x25, 0x50, 0x44, 0x46, 0x2D)) return "application/pdf";
        if (b.length >= 12 && empieza(b, 0x52, 0x49, 0x46, 0x46) && b[8] == 'W' && b[9] == 'E' && b[10] == 'B'
                && b[11] == 'P') return "image/webp";
        return null;
    }

    @Transactional
    public AdjuntoVista adjuntar(String tipo, UUID id, Archivo archivo, String descripcion) {
        String entidad = entidad(tipo);
        sedes.resolver(sedeDe(entidad, id));
        if (archivo == null || archivo.contenido() == null || archivo.contenido().length == 0) {
            throw ErrorNegocio.validacion("archivo", "Adjunte un archivo");
        }
        if (archivo.contenido().length > MAXIMO_BYTES) {
            throw ErrorNegocio.validacion("archivo", "El archivo supera los 5 MB");
        }
        String nombre = SoporteCompras.texto(archivo.nombre());
        if (nombre == null) nombre = "adjunto";
        nombre = nombre.replaceAll("[\\\\/]", "_");
        int punto = nombre.lastIndexOf('.');
        String extension = punto < 0 ? "" : nombre.substring(punto + 1).toLowerCase(Locale.ROOT);
        String esperado = TIPOS.get(extension);
        String real = tipoReal(archivo.contenido());
        String declarado = archivo.tipoContenido() == null ? null
                : archivo.tipoContenido().toLowerCase(Locale.ROOT).split(";")[0].trim();
        if (esperado == null || real == null || !esperado.equals(real)
                || declarado != null && !declarado.isEmpty() && !"application/octet-stream".equals(declarado)
                && !declarado.equals(real)) {
            throw ErrorNegocio.validacion("archivo", "Solo se aceptan archivos JPG, PNG, WEBP o PDF");
        }
        if (adjuntos.countByEntidadAndEntidadId(entidad, id) >= MAXIMO_POR_ENTIDAD) {
            throw ErrorNegocio.regla("ADJUNTOS_MAXIMO", "El documento ya tiene " + MAXIMO_POR_ENTIDAD + " adjuntos");
        }
        Adjunto a = new Adjunto();
        a.setEntidad(entidad);
        a.setEntidadId(id);
        a.setNombre(SoporteCompras.largo(nombre.length() > 200 ? nombre.substring(nombre.length() - 200) : nombre,
                200, "archivo"));
        a.setTipoContenido(real);
        a.setTamano(archivo.contenido().length);
        a.setDescripcion(SoporteCompras.largo(SoporteCompras.texto(descripcion), 300, "descripcion"));
        a = adjuntos.saveAndFlush(a);
        contenidos.save(new AdjuntoContenido(a.getId(), archivo.contenido()));
        return vista(a);
    }

    @Transactional(readOnly = true)
    public List<AdjuntoVista> listar(String tipo, UUID id) {
        String entidad = entidad(tipo);
        exigirVisible(entidad, id);
        return adjuntos.findByEntidadAndEntidadIdOrderByCreadoEnAsc(entidad, id).stream().map(this::vista).toList();
    }

    /** Adjuntos de un documento, para incluirlos en su detalle. */
    List<AdjuntoVista> de(String entidad, UUID id) {
        return adjuntos.findByEntidadAndEntidadIdOrderByCreadoEnAsc(entidad, id).stream().map(this::vista).toList();
    }

    private Adjunto propio(String tipo, UUID id, UUID adjuntoId) {
        String entidad = entidad(tipo);
        return adjuntos.findById(adjuntoId).filter(a -> a.getEntidad().equals(entidad) && a.getEntidadId().equals(id))
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Adjunto no encontrado"));
    }

    @Transactional(readOnly = true)
    public Archivo descargar(String tipo, UUID id, UUID adjuntoId) {
        exigirVisible(entidad(tipo), id);
        Adjunto a = propio(tipo, id, adjuntoId);
        byte[] bytes = contenidos.findById(a.getId()).map(AdjuntoContenido::getContenido)
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Adjunto sin contenido"));
        return new Archivo(a.getNombre(), a.getTipoContenido(), bytes);
    }

    @Transactional
    public void quitar(String tipo, UUID id, UUID adjuntoId) {
        sedes.resolver(sedeDe(entidad(tipo), id));
        Adjunto a = propio(tipo, id, adjuntoId);
        contenidos.deleteById(a.getId());
        adjuntos.delete(a);
    }

    private AdjuntoVista vista(Adjunto a) {
        return new AdjuntoVista(a.getId(), a.getEntidad(), a.getEntidadId(), a.getNombre(), a.getTipoContenido(),
                a.getTamano(), a.getDescripcion(), a.getCreadoPor(), a.getCreadoEn());
    }
}
