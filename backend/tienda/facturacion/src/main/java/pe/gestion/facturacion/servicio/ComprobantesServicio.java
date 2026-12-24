package pe.gestion.facturacion.servicio;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.compartido.api.SedeConsulta;
import pe.gestion.compartido.api.VentasComprobante;
import pe.gestion.compartido.auditoria.Accion;
import pe.gestion.compartido.auditoria.Cambios;
import pe.gestion.compartido.auditoria.RegistroAuditoria;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.facturacion.datos.Comprobante;
import pe.gestion.facturacion.datos.ComprobanteEvento;
import pe.gestion.facturacion.datos.ComprobanteLinea;
import pe.gestion.facturacion.datos.RepositoriosComprobantes.ComprobanteRepositorio;
import pe.gestion.facturacion.servicio.EmisionComprobantes.Cliente;
import pe.gestion.facturacion.servicio.EmisionComprobantes.Emision;

/**
 * Emisión manual de boletas y facturas y reenvío inmediato ({@code FACTURACION:EMITIR}).
 * <p>
 * Un comprobante manual (origen MANUAL) no tiene venta detallada y no mueve stock, caja, cuentas por cobrar ni los
 * reportes de ventas: solo se numera y se envía, con las mismas reglas e importes que el de una venta. Sirve, por
 * ejemplo, a una tienda en modo de reporte diario.
 */
@Service
public class ComprobantesServicio {

    private static final Set<String> TIPOS_DOCUMENTO = Set.of("DNI", "RUC", "CE", "PASAPORTE");
    /*
     * Topes de las columnas (cantidad NUMERIC(14,3), importe NUMERIC(14,2)). Se comprueban antes de cualquier cálculo:
     * un número como 1E+999999999 tiene escala negativa y redondearlo a 2 decimales construiría un entero de mil
     * millones de dígitos.
     */
    static final BigDecimal MAXIMO_CANTIDAD = new BigDecimal("99999999999.999");
    static final BigDecimal MAXIMO_PRECIO = new BigDecimal("999999999999.99");
    static final BigDecimal MAXIMO_IMPORTE = new BigDecimal("999999999999.99");

    /** Cliente: tipo de documento de la lista TIPO_DOCUMENTO (DNI, RUC, CE, PASAPORTE) o ninguno, número y nombre. */
    public record ClienteManual(String tipoDocumento, String numeroDocumento, String nombre, UUID clienteId) {}

    /**
     * Línea: descripción, producto opcional (si se indica, su código, descripción, unidad y afectación se toman del
     * catálogo salvo que vengan en la línea), unidad (código de UNIDAD_MEDIDA o código SUNAT), cantidad mayor que
     * cero, precio unitario con IGV mayor o igual a cero y afectación (GRAVADO si no se indica).
     */
    public record LineaManual(String descripcion, UUID productoId, String codigo, String unidad, BigDecimal cantidad,
                              BigDecimal precio, String afectacion) {}

    /** Comprobante manual: sede, tipo BOLETA o FACTURA, fecha de emisión (hoy si no se indica), cliente y líneas. */
    public record EmisionManual(UUID sedeId, String tipo, LocalDate fecha, ClienteManual cliente,
                                List<LineaManual> lineas) {}

    private final EmisionComprobantes emision;
    private final EnvioComprobantes envio;
    private final ComprobanteRepositorio comprobantes;
    private final VentasComprobante ventas;
    private final SedeConsulta sedes;
    private final RegistroAuditoria auditoria;

    ComprobantesServicio(EmisionComprobantes emision, EnvioComprobantes envio, ComprobanteRepositorio comprobantes,
                         VentasComprobante ventas, SedeConsulta sedes, RegistroAuditoria auditoria) {
        this.emision = emision;
        this.envio = envio;
        this.comprobantes = comprobantes;
        this.ventas = ventas;
        this.sedes = sedes;
        this.auditoria = auditoria;
    }

    /**
     * Emite un comprobante manual PENDIENTE. La fecha no puede ser futura (400 {@code VALIDACION}) ni estar fuera del
     * plazo de envío (422 {@code FUERA_DE_PLAZO}); aplica las reglas del comprobante y, sin cuenta o serie, responde
     * 422 {@code SIN_CUENTA} o {@code SIN_SERIE}.
     */
    @Transactional
    public ComprobanteResumen emitirManual(EmisionManual s) {
        if (s == null) {
            throw ErrorNegocio.validacion("tipo", "Indique el comprobante a emitir");
        }
        String tipo = EmisionDeVentas.tipoPedido(s.tipo());
        UUID sede = sedes.resolverParaEscribir(s.sedeId());
        LocalDate hoy = Fechas.hoy();
        LocalDate fecha = s.fecha() == null ? hoy : s.fecha();
        if (fecha.isAfter(hoy)) {
            throw ErrorNegocio.validacion("fecha", "La fecha de emisión no puede ser futura");
        }
        if (!emision.dentroDelPlazo(fecha)) {
            throw EmisionDeVentas.fueraDePlazo(emision.vencimientoEnvio(fecha));
        }
        Cliente cliente = cliente(s.cliente());
        List<CalculoComprobante.Entrada> lineas = lineas(s.lineas());
        Emision e = emision.emitir(new EmisionComprobantes.Solicitud(sede, tipo, Comprobante.MANUAL, null, fecha,
                cliente, lineas, null, BigDecimal.ZERO, null));
        if (!e.emitido()) {
            throw EmisionDeVentas.faltante(e.faltante());
        }
        Comprobante c = e.comprobante();
        auditoria.accion(Accion.de(Modulos.FACTURACION, "FACTURACION.COMPROBANTE_EMITIDO", "COMPROBANTE", c.id)
                .sede(c.sedeId)
                .cambios(Cambios.nuevos().de("estado", null, c.estado))
                .detalle("numero", c.numeroCompleto()).detalle("tipo", c.tipo).detalle("origen", c.origen)
                .detalle("fechaEmision", c.fechaEmision.toString()).detalle("total", c.total));
        return ComprobanteResumen.de(c);
    }

    /**
     * Reenvía ya un comprobante PENDIENTE (409 {@code COMPROBANTE_NO_PENDIENTE} en otro estado; 404 si no existe o es
     * de una sede sin acceso): lo deja para reintentarse ahora y lo envía en el acto. Una boleta que espera el resumen
     * diario de su proveedor sigue esperándolo.
     */
    public ComprobanteResumen reenviar(UUID id) {
        Comprobante c = visible(id);
        if (!Comprobante.PENDIENTE.equals(c.estado) || comprobantes.reintentarYa(id, OffsetDateTime.now()) == 0) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "COMPROBANTE_NO_PENDIENTE", "Solo se reenvía un comprobante "
                    + "PENDIENTE; " + c.numeroCompleto() + " está " + c.estado).con("estado", c.estado);
        }
        auditoria.accion(Accion.de(Modulos.FACTURACION, "FACTURACION.COMPROBANTE_REENVIADO", "COMPROBANTE", c.id)
                .sede(c.sedeId).detalle("numero", c.numeroCompleto()).detalle("tipo", c.tipo)
                .detalle("intentos", c.intentos));
        envio.enviar(id, OffsetDateTime.now(), ComprobanteEvento.REENVIO);
        return ComprobanteResumen.de(visible(id));
    }

    // ---------- Internos ----------

    private Comprobante visible(UUID id) {
        return comprobantes.findById(id).filter(c -> sedes.tieneAcceso(c.sedeId))
                .orElseThrow(() -> ErrorNegocio.noEncontrado("No existe el comprobante " + id));
    }

    private static Cliente cliente(ClienteManual c) {
        if (c == null || ((c.tipoDocumento() == null || c.tipoDocumento().isBlank())
                && (c.numeroDocumento() == null || c.numeroDocumento().isBlank()))) {
            String nombre = c == null || c.nombre() == null || c.nombre().isBlank() ? Comprobante.CLIENTES_VARIOS
                    : c.nombre().trim();
            return new Cliente(c == null ? null : c.clienteId(), Comprobante.SIN_DOCUMENTO, null, nombre);
        }
        String tipo = c.tipoDocumento() == null ? "" : c.tipoDocumento().trim().toUpperCase(Locale.ROOT);
        if (!TIPOS_DOCUMENTO.contains(tipo)) {
            throw ErrorNegocio.validacion("cliente.tipoDocumento", "El tipo de documento es DNI, RUC, CE o PASAPORTE");
        }
        String numero = c.numeroDocumento() == null ? "" : c.numeroDocumento().trim();
        if (numero.isEmpty() || numero.length() > 15) {
            throw ErrorNegocio.validacion("cliente.numeroDocumento", "Indique el número de documento del cliente");
        }
        if (c.nombre() == null || c.nombre().isBlank()) {
            throw ErrorNegocio.validacion("cliente.nombre", "Indique el nombre o la razón social del cliente");
        }
        return new Cliente(c.clienteId(), EmisionComprobantes.tipoDocumentoSunat(tipo), numero, c.nombre().trim());
    }

    private List<CalculoComprobante.Entrada> lineas(List<LineaManual> lineas) {
        if (lineas == null || lineas.isEmpty()) {
            throw ErrorNegocio.validacion("lineas", "Indique al menos una línea");
        }
        List<CalculoComprobante.Entrada> r = new ArrayList<>();
        for (int i = 0; i < lineas.size(); i++) {
            LineaManual l = lineas.get(i);
            String campo = "lineas[" + i + "]";
            if (l == null) {
                throw ErrorNegocio.validacion(campo, "Línea vacía");
            }
            Optional<VentasComprobante.Linea> producto = Optional.empty();
            if (l.productoId() != null) {
                producto = ventas.producto(l.productoId());
                if (producto.isEmpty()) {
                    throw ErrorNegocio.validacion(campo + ".productoId", "No existe el producto " + l.productoId());
                }
            }
            String descripcion = texto(l.descripcion()).orElse(producto.map(VentasComprobante.Linea::descripcion)
                    .orElse(null));
            if (descripcion == null || descripcion.isBlank()) {
                throw ErrorNegocio.validacion(campo + ".descripcion", "Indique la descripción de la línea");
            }
            if (l.cantidad() == null || l.cantidad().signum() <= 0 || l.cantidad().compareTo(MAXIMO_CANTIDAD) > 0
                    || l.cantidad().stripTrailingZeros().scale() > 3) {
                throw ErrorNegocio.validacion(campo + ".cantidad",
                        "La cantidad debe ser mayor que cero y hasta " + MAXIMO_CANTIDAD.toPlainString()
                                + ", con hasta 3 decimales");
            }
            if (l.precio() == null || l.precio().signum() < 0 || l.precio().compareTo(MAXIMO_PRECIO) > 0
                    || l.precio().stripTrailingZeros().scale() > 6) {
                throw ErrorNegocio.validacion(campo + ".precio", "El precio con IGV debe estar entre 0 y "
                        + MAXIMO_PRECIO.toPlainString() + ", con hasta 6 decimales");
            }
            if (l.cantidad().multiply(l.precio()).compareTo(MAXIMO_IMPORTE) > 0) {
                throw ErrorNegocio.validacion(campo + ".precio", "El importe de la línea no puede superar "
                        + MAXIMO_IMPORTE.toPlainString());
            }
            String afectacion = texto(l.afectacion()).map(a -> a.toUpperCase(Locale.ROOT))
                    .orElse(producto.map(VentasComprobante.Linea::afectacion).orElse(ComprobanteLinea.GRAVADO));
            if (!Set.of(ComprobanteLinea.GRAVADO, ComprobanteLinea.EXONERADO, ComprobanteLinea.INAFECTO)
                    .contains(afectacion)) {
                throw ErrorNegocio.validacion(campo + ".afectacion", "La afectación es GRAVADO, EXONERADO o INAFECTO");
            }
            String unidad = texto(l.unidad()).orElse(producto.map(VentasComprobante.Linea::unidad).orElse(null));
            String unidadSunat = emision.unidadSunat(unidad).orElseThrow(() -> ErrorNegocio.validacion(
                    campo + ".unidad", "Unidad no válida: indique una unidad de medida o su código SUNAT"));
            String codigo = texto(l.codigo()).orElse(producto.map(VentasComprobante.Linea::codigo).orElse(null));
            BigDecimal importe = CalculoComprobante.dinero(l.cantidad().multiply(l.precio()));
            r.add(new CalculoComprobante.Entrada(null, l.productoId(), codigo, descripcion.trim(), unidadSunat,
                    l.cantidad(), importe, afectacion));
        }
        return r;
    }

    private static Optional<String> texto(String s) {
        return s == null || s.isBlank() ? Optional.empty() : Optional.of(s.trim());
    }
}
