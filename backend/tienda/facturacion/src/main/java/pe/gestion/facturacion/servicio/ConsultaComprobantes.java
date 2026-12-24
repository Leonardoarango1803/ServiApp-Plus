package pe.gestion.facturacion.servicio;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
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

import jakarta.persistence.criteria.Predicate;
import pe.gestion.compartido.api.EmpresaActual;
import pe.gestion.compartido.api.Pagina;
import pe.gestion.compartido.api.SedeConsulta;
import pe.gestion.compartido.archivos.AlmacenArchivos;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.facturacion.datos.Comprobante;
import pe.gestion.facturacion.datos.ComprobanteCuota;
import pe.gestion.facturacion.datos.ComprobanteEvento;
import pe.gestion.facturacion.datos.ComprobanteLinea;
import pe.gestion.facturacion.datos.RepositoriosComprobantes.ComprobanteCuotaRepositorio;
import pe.gestion.facturacion.datos.RepositoriosComprobantes.ComprobanteEventoRepositorio;
import pe.gestion.facturacion.datos.RepositoriosComprobantes.ComprobanteLineaRepositorio;
import pe.gestion.facturacion.datos.RepositoriosComprobantes.ComprobanteRepositorio;
import pe.gestion.facturacion.datos.RepositoriosConsultaComprobantes.ComprobanteConsultaRepositorio;
import pe.gestion.facturacion.datos.RepositoriosConsultaComprobantes.VentaPorEmitirConsultaRepositorio;
import pe.gestion.facturacion.datos.VentaPorEmitir;

/**
 * Consulta de comprobantes ({@code FACTURACION:CONSULTAR}): lista paginada con filtros, ventas por emitir, detalle con
 * los datos para la representación impresa (hash y texto del QR) y descarga de los archivos del proveedor.
 * <p>
 * Un usuario sin acceso a todas las sedes solo ve los comprobantes de sus sedes: el de otra sede responde 404, igual
 * que uno inexistente. La sede se comprueba antes de leer un archivo, y la ruta del archivo es la guardada en el
 * comprobante, nunca una que llegue en la solicitud.
 */
@Service
public class ConsultaComprobantes {

    /** Tamaño de página por defecto y máximo. */
    public static final int TAMANO_DEFECTO = 50;
    public static final int TAMANO_MAXIMO = 100;

    private static final Set<String> TIPOS = Set.of(Comprobante.BOLETA, Comprobante.FACTURA, Comprobante.NOTA_CREDITO);
    private static final Set<String> ESTADOS = Set.of(Comprobante.PENDIENTE, Comprobante.ENVIADO, Comprobante.ACEPTADO,
            Comprobante.ACEPTADO_CON_OBSERVACIONES, Comprobante.RECHAZADO, Comprobante.ANULADO);

    /** Filtros de la lista; todos opcionales. {@code cliente} busca en el nombre o el documento, sin mayúsculas. */
    public record Filtros(LocalDate desde, LocalDate hasta, UUID sedeId, String tipo, String serie, Long numero,
                          String estado, String cliente, UUID ventaId) {}

    /** Fila de la lista de comprobantes. {@code referencia} es la serie-número del comprobante de una nota. */
    public record ComprobanteFila(UUID id, String tipo, String tipoSunat, String serie, long numero,
                                  String numeroCompleto, UUID sedeId, String sedeNombre, String origen, UUID ventaId,
                                  LocalDate fechaEmision, OffsetDateTime emitidoEn, String clienteTipoDocumento,
                                  String clienteNumeroDocumento, String clienteNombre, BigDecimal igv,
                                  BigDecimal total, String estado, boolean prueba, boolean fueraDePlazo,
                                  String referencia) {}

    /** Venta por emitir: el comprobante pedido, el motivo y el último día para emitirlo dentro del plazo de envío. */
    public record VentaPorEmitirVista(UUID ventaId, Long ventaNumero, UUID sedeId, String sedeNombre, String tipo,
                                      String motivo, LocalDate fechaVenta, LocalDate vencimientoEnvio,
                                      boolean dentroDelPlazo, BigDecimal total, String clienteNombre,
                                      OffsetDateTime creadoEn) {}

    // ---------- Detalle ----------

    /** Emisor: RUC y razón social de la empresa; sede con su dirección y código de establecimiento SUNAT. */
    public record Emisor(String ruc, String razonSocial, UUID sedeId, String sedeNombre, String direccion,
                         String codigoEstablecimiento) {}

    /** Cliente con su tipo de documento SUNAT (catálogo 06: 0 sin documento, 1 DNI, 4 CE, 6 RUC, 7 pasaporte). */
    public record ClienteVista(UUID id, String tipoDocumento, String numeroDocumento, String nombre,
                               String direccion) {}

    public record LineaVista(int orden, UUID productoId, String codigo, String descripcion, String unidad,
                             BigDecimal cantidad, BigDecimal precioUnitario, BigDecimal valorUnitario,
                             String afectacion, String codigoAfectacion, BigDecimal valorVenta, BigDecimal igv,
                             BigDecimal importe) {}

    /** Totales por afectación, IGV (con la tasa usada) y total. */
    public record Importes(String moneda, BigDecimal tasaIgv, BigDecimal gravadas, BigDecimal exoneradas,
                           BigDecimal inafectas, BigDecimal igv, BigDecimal total) {}

    public record CuotaVista(int numero, BigDecimal monto, LocalDate vencimiento) {}

    /** Forma de pago (CONTADO o CREDITO) con lo pendiente y sus cuotas. */
    public record Pago(String forma, BigDecimal montoPendiente, List<CuotaVista> cuotas) {}

    /** Comprobante al que se refiere una nota de crédito y el motivo de la nota (catálogo 09). */
    public record Referencia(UUID id, String tipo, String tipoSunat, String numeroCompleto, LocalDate fechaEmision,
                             String motivoCodigo, String motivo) {}

    /** Nota de crédito emitida sobre el comprobante. */
    public record NotaVista(UUID id, String numeroCompleto, String estado, LocalDate fechaEmision,
                            BigDecimal total) {}

    public record EventoVista(String origen, String estado, String anterior, String codigo, String detalle,
                              UUID usuarioId, OffsetDateTime registradoEn) {}

    /** Respuesta del proveedor y estado de los intentos de envío. */
    public record RespuestaProveedor(String proveedor, String codigo, String mensaje, List<String> observaciones,
                                     int intentos, OffsetDateTime proximoIntento, String ultimoError,
                                     OffsetDateTime aceptadoEn) {}

    /** Archivos que entregó el proveedor y se pueden descargar. */
    public record ArchivosDisponibles(boolean xml, boolean cdr, boolean pdf) {}

    /**
     * Detalle de un comprobante. {@code qr} es el texto del código QR en el formato de SUNAT (nulo sin hash):
     * {@code RUC|tipo|serie|número|IGV|total|fecha AAAA-MM-DD|tipo de documento del cliente|número|hash}.
     */
    public record ComprobanteDetalle(UUID id, String tipo, String tipoSunat, String serie, long numero,
                                     String numeroCompleto, String origen, UUID ventaId, UUID devolucionId,
                                     LocalDate fechaEmision, OffsetDateTime emitidoEn, String estado, boolean prueba,
                                     boolean fueraDePlazo, Emisor emisor, ClienteVista cliente,
                                     List<LineaVista> lineas, Importes importes, Pago pago, Referencia referencia,
                                     List<NotaVista> notas, List<EventoVista> historial,
                                     RespuestaProveedor respuesta, String hash, String qr,
                                     ArchivosDisponibles archivos) {}

    // ---------- Archivos ----------

    /** Archivos de un comprobante: XML firmado, constancia de recepción (CDR) y representación impresa. */
    public enum Archivo { XML, CDR, PDF }

    /** Contenido de un archivo con su nombre de descarga y su tipo. */
    public record ArchivoDescarga(String nombre, String tipoContenido, byte[] contenido) {}

    private final ComprobanteRepositorio comprobantes;
    private final ComprobanteConsultaRepositorio consulta;
    private final VentaPorEmitirConsultaRepositorio porEmitir;
    private final ComprobanteLineaRepositorio lineas;
    private final ComprobanteCuotaRepositorio cuotas;
    private final ComprobanteEventoRepositorio eventos;
    private final SeriesFacturacionServicio series;
    private final EmisionComprobantes emision;
    private final SedeConsulta sedes;
    private final EmpresaActual empresa;
    private final AlmacenArchivos almacen;

    ConsultaComprobantes(ComprobanteRepositorio comprobantes, ComprobanteConsultaRepositorio consulta,
                         VentaPorEmitirConsultaRepositorio porEmitir, ComprobanteLineaRepositorio lineas,
                         ComprobanteCuotaRepositorio cuotas, ComprobanteEventoRepositorio eventos,
                         SeriesFacturacionServicio series, EmisionComprobantes emision, SedeConsulta sedes,
                         EmpresaActual empresa, AlmacenArchivos almacen) {
        this.comprobantes = comprobantes;
        this.consulta = consulta;
        this.porEmitir = porEmitir;
        this.lineas = lineas;
        this.cuotas = cuotas;
        this.eventos = eventos;
        this.series = series;
        this.emision = emision;
        this.sedes = sedes;
        this.empresa = empresa;
        this.almacen = almacen;
    }

    // ---------- Lista ----------

    /**
     * Comprobantes de las sedes del usuario (o de la sede indicada, 403 {@code SEDE_NO_PERMITIDA} sin acceso), del más
     * reciente al más antiguo por fecha de emisión y momento de emisión. 400 {@code VALIDACION} con un tipo o estado
     * desconocido, fechas invertidas o una página fuera de rango.
     */
    @Transactional(readOnly = true)
    public Pagina<ComprobanteFila> listar(Filtros f, int pagina, int tamano) {
        validarPagina(pagina, tamano);
        String tipo = opcion("tipo", f.tipo(), TIPOS);
        String estado = opcion("estado", f.estado(), ESTADOS);
        if (f.desde() != null && f.hasta() != null && f.desde().isAfter(f.hasta())) {
            throw ErrorNegocio.validacion("hasta", "La fecha final no puede ser anterior a la inicial");
        }
        Optional<Set<UUID>> visibles = sedes.paraConsulta(f.sedeId());
        String serie = texto(f.serie()).map(s -> s.toUpperCase(Locale.ROOT)).orElse(null);
        String cliente = texto(f.cliente()).map(s -> "%" + escaparLike(s.toLowerCase(Locale.ROOT)) + "%")
                .orElse(null);
        Specification<Comprobante> spec = (root, query, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            visibles.ifPresent(v -> ps.add(v.isEmpty() ? cb.disjunction() : root.get("sedeId").in(v)));
            if (f.desde() != null) ps.add(cb.greaterThanOrEqualTo(root.get("fechaEmision"), f.desde()));
            if (f.hasta() != null) ps.add(cb.lessThanOrEqualTo(root.get("fechaEmision"), f.hasta()));
            if (tipo != null) ps.add(cb.equal(root.get("tipo"), tipo));
            if (serie != null) ps.add(cb.equal(root.get("serie"), serie));
            if (f.numero() != null) ps.add(cb.equal(root.get("numero"), f.numero()));
            if (estado != null) ps.add(cb.equal(root.get("estado"), estado));
            if (f.ventaId() != null) ps.add(cb.equal(root.get("ventaId"), f.ventaId()));
            if (cliente != null) {
                ps.add(cb.or(cb.like(cb.lower(root.<String>get("clienteNombre")), cliente, '\\'),
                        cb.like(cb.lower(cb.coalesce(root.<String>get("clienteNumeroDocumento"), "")), cliente,
                                '\\')));
            }
            return cb.and(ps.toArray(Predicate[]::new));
        };
        Sort orden = Sort.by(Sort.Order.desc("fechaEmision"), Sort.Order.desc("emitidoEn"), Sort.Order.asc("serie"),
                Sort.Order.desc("numero"));
        var page = consulta.findAll(spec, PageRequest.of(pagina, tamano, orden));
        Map<UUID, Comprobante> referencias = referencias(page.getContent());
        Map<UUID, String> nombres = new HashMap<>();
        return Pagina.de(page, c -> fila(c, referencias, nombres));
    }

    /**
     * Ventas por emitir de las sedes del usuario (o de la sede indicada), de la más antigua a la más reciente: las
     * primeras son las más próximas a vencer su plazo de envío.
     */
    @Transactional(readOnly = true)
    public Pagina<VentaPorEmitirVista> porEmitir(UUID sedeId, int pagina, int tamano) {
        validarPagina(pagina, tamano);
        Optional<Set<UUID>> visibles = sedes.paraConsulta(sedeId);
        Specification<VentaPorEmitir> spec = (root, query, cb) -> visibles
                .map(v -> v.isEmpty() ? cb.disjunction() : root.get("sedeId").in(v)).orElse(cb.conjunction());
        Sort orden = Sort.by(Sort.Order.asc("fechaVenta"), Sort.Order.asc("creadoEn"), Sort.Order.asc("ventaId"));
        Map<UUID, String> nombres = new HashMap<>();
        return Pagina.de(porEmitir.findAll(spec, PageRequest.of(pagina, tamano, orden)), v -> {
            LocalDate vence = emision.vencimientoEnvio(v.fechaVenta);
            return new VentaPorEmitirVista(v.ventaId, v.ventaNumero, v.sedeId, nombre(v.sedeId, nombres), v.tipo,
                    v.motivo, v.fechaVenta, vence, emision.dentroDelPlazo(v.fechaVenta), v.total, v.clienteNombre,
                    v.creadoEn);
        });
    }

    // ---------- Detalle ----------

    /** Detalle del comprobante; 404 si no existe o es de una sede sin acceso. */
    @Transactional(readOnly = true)
    public ComprobanteDetalle detalle(UUID id) {
        Comprobante c = visible(id);
        EmpresaActual.Datos datos = empresa.datos();
        Emisor emisor = new Emisor(datos.ruc(), datos.razonSocial(), c.sedeId, sedes.nombre(c.sedeId),
                sedes.direccion(c.sedeId), series.codigoEstablecimiento(c.sedeId).orElse(null));
        ClienteVista cliente = new ClienteVista(c.clienteId, c.clienteTipoDocumento, c.clienteNumeroDocumento,
                c.clienteNombre, c.clienteDireccion);
        List<LineaVista> ls = lineas.findByComprobanteIdOrderByOrdenAsc(c.id).stream().map(ConsultaComprobantes::linea)
                .toList();
        Importes importes = new Importes(c.moneda, c.tasaIgv, c.gravadas, c.exoneradas, c.inafectas, c.igv, c.total);
        List<CuotaVista> qs = cuotas.findByComprobanteIdOrderByNumeroAsc(c.id).stream()
                .map((ComprobanteCuota q) -> new CuotaVista(q.numero, q.monto, q.vencimiento)).toList();
        Referencia referencia = c.referenciaId == null ? null : comprobantes.findById(c.referenciaId)
                .map(r -> new Referencia(r.id, r.tipo, r.tipoSunat, r.numeroCompleto(), r.fechaEmision,
                        c.motivoNotaCodigo, c.motivoNota)).orElse(null);
        List<NotaVista> notas = consulta.findByReferenciaIdOrderByEmitidoEnAsc(c.id).stream()
                .map(n -> new NotaVista(n.id, n.numeroCompleto(), n.estado, n.fechaEmision, n.total)).toList();
        List<EventoVista> historial = eventos.findByComprobanteIdOrderByRegistradoEnAsc(c.id).stream()
                .map((ComprobanteEvento e) -> new EventoVista(e.origen, e.estado, e.anterior, e.codigo, e.detalle,
                        e.usuarioId, e.registradoEn)).toList();
        RespuestaProveedor respuesta = new RespuestaProveedor(c.proveedor, c.codigoRespuesta, c.mensajeRespuesta,
                c.observaciones == null ? List.of() : List.copyOf(c.observaciones), c.intentos, c.proximoIntento,
                c.ultimoError, c.aceptadoEn);
        ArchivosDisponibles archivos = new ArchivosDisponibles(c.xmlRuta != null, c.cdrRuta != null,
                c.pdfRuta != null);
        return new ComprobanteDetalle(c.id, c.tipo, c.tipoSunat, c.serie, c.numero, c.numeroCompleto(), c.origen,
                c.ventaId, c.devolucionId, c.fechaEmision, c.emitidoEn, c.estado, c.prueba, c.fueraDePlazo, emisor,
                cliente, ls, importes, new Pago(c.formaPago, c.montoPendiente, qs), referencia, notas, historial,
                respuesta, c.hash, qr(datos.ruc(), c), archivos);
    }

    /**
     * Texto del QR de la representación impresa, en el formato de SUNAT separado por {@code |}: RUC del emisor, tipo
     * (01, 03, 07), serie, número, IGV, total, fecha de emisión AAAA-MM-DD, tipo y número de documento del cliente y
     * hash. Un cliente sin documento va con tipo 0 y número "-". Sin hash no hay QR (nulo).
     */
    public static String qr(String ruc, Comprobante c) {
        if (c.hash == null || c.hash.isBlank()) {
            return null;
        }
        String documento = c.clienteNumeroDocumento == null || c.clienteNumeroDocumento.isBlank() ? "-"
                : c.clienteNumeroDocumento;
        return String.join("|", ruc, c.tipoSunat, c.serie, Long.toString(c.numero), dinero(c.igv), dinero(c.total),
                c.fechaEmision.toString(), c.clienteTipoDocumento, documento, c.hash);
    }

    // ---------- Archivos ----------

    /**
     * Archivo que entregó el proveedor. Comprueba la sede antes de leer y toma la ruta guardada en el comprobante;
     * 404 si el comprobante no es visible, si el proveedor no entregó ese archivo o si ya no está en el almacén. El
     * nombre es {@code <RUC>-<tipo>-<serie>-<número>.<ext>}, con {@code R-} delante en la constancia, como los nombra
     * SUNAT.
     */
    @Transactional(readOnly = true)
    public ArchivoDescarga archivo(UUID id, Archivo archivo) {
        Comprobante c = visible(id);
        String ruta = switch (archivo) {
            case XML -> c.xmlRuta;
            case CDR -> c.cdrRuta;
            case PDF -> c.pdfRuta;
        };
        String descripcion = switch (archivo) {
            case XML -> "el XML";
            case CDR -> "la constancia de recepción";
            case PDF -> "el PDF";
        };
        if (ruta == null) {
            throw ErrorNegocio.noEncontrado("El proveedor no entregó " + descripcion + " de " + c.numeroCompleto());
        }
        byte[] contenido = almacen.abrir(ruta).orElseThrow(() -> ErrorNegocio.noEncontrado("No se encontró "
                + descripcion + " de " + c.numeroCompleto()));
        String extension = extension(ruta);
        String nombre = (archivo == Archivo.CDR ? "R-" : "") + empresa.datos().ruc() + "-" + c.tipoSunat + "-"
                + c.serie + "-" + c.numero + "." + extension;
        String tipo = switch (extension) {
            case "pdf" -> "application/pdf";
            case "zip" -> "application/zip";
            default -> "application/xml";
        };
        return new ArchivoDescarga(nombre, tipo, contenido);
    }

    // ---------- Internos ----------

    /** El comprobante si existe y es de una sede del usuario; si no, 404 (sin decir si existe en otra sede). */
    private Comprobante visible(UUID id) {
        return comprobantes.findById(id).filter(c -> sedes.tieneAcceso(c.sedeId))
                .orElseThrow(() -> ErrorNegocio.noEncontrado("No existe el comprobante " + id));
    }

    /** Comprobantes referidos por las notas de crédito de la lista, por id. */
    public Map<UUID, Comprobante> referencias(List<Comprobante> lista) {
        Set<UUID> ids = lista.stream().map(c -> c.referenciaId).filter(Objects::nonNull).collect(Collectors.toSet());
        return ids.isEmpty() ? Map.of()
                : consulta.findByIdIn(ids).stream().collect(Collectors.toMap(c -> c.id, Function.identity()));
    }

    private ComprobanteFila fila(Comprobante c, Map<UUID, Comprobante> referencias, Map<UUID, String> nombres) {
        Comprobante r = c.referenciaId == null ? null : referencias.get(c.referenciaId);
        return new ComprobanteFila(c.id, c.tipo, c.tipoSunat, c.serie, c.numero, c.numeroCompleto(), c.sedeId,
                nombre(c.sedeId, nombres), c.origen, c.ventaId, c.fechaEmision, c.emitidoEn, c.clienteTipoDocumento,
                c.clienteNumeroDocumento, c.clienteNombre, c.igv, c.total, c.estado, c.prueba, c.fueraDePlazo,
                r == null ? null : r.numeroCompleto());
    }

    private String nombre(UUID sedeId, Map<UUID, String> nombres) {
        return nombres.computeIfAbsent(sedeId, sedes::nombre);
    }

    private static LineaVista linea(ComprobanteLinea l) {
        return new LineaVista(l.orden, l.productoId, l.codigo, l.descripcion, l.unidadSunat, l.cantidad,
                l.precioUnitario, l.valorUnitario, l.afectacion, l.codigoAfectacion, l.valorVenta, l.igv, l.importe);
    }

    static void validarPagina(int pagina, int tamano) {
        if (pagina < 0) {
            throw ErrorNegocio.validacion("pagina", "La página empieza en 0");
        }
        if (tamano < 1 || tamano > TAMANO_MAXIMO) {
            throw ErrorNegocio.validacion("tamano", "El tamaño es de 1 a " + TAMANO_MAXIMO);
        }
    }

    private static String opcion(String campo, String valor, Set<String> permitidos) {
        Optional<String> v = texto(valor).map(s -> s.toUpperCase(Locale.ROOT));
        if (v.isPresent() && !permitidos.contains(v.get())) {
            throw ErrorNegocio.validacion(campo, "Valor no válido: " + valor + ". Use "
                    + String.join(", ", permitidos.stream().sorted().toList()));
        }
        return v.orElse(null);
    }

    private static Optional<String> texto(String s) {
        return s == null || s.isBlank() ? Optional.empty() : Optional.of(s.trim());
    }

    private static String escaparLike(String s) {
        return s.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    private static String dinero(BigDecimal v) {
        return (v == null ? BigDecimal.ZERO : v).setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private static String extension(String ruta) {
        String r = ruta.toLowerCase(Locale.ROOT);
        return r.endsWith(".pdf") ? "pdf" : r.endsWith(".zip") ? "zip" : "xml";
    }
}
