package pe.gestion.facturacion.datos;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/**
 * Comprobante electrónico: boleta (03), factura (01) o nota de crédito (07), con su numeración (serie y número), el
 * cliente con su tipo de documento SUNAT (catálogo 06), los importes por afectación, la forma de pago y el estado del
 * envío al proveedor. Las líneas, las cuotas y el historial viven en {@link ComprobanteLinea},
 * {@link ComprobanteCuota} y {@link ComprobanteEvento}.
 * <p>
 * Estados: {@value #PENDIENTE} (sin respuesta del proveedor), {@value #ENVIADO} (recibido, con la respuesta en curso
 * por su {@code ticket}), {@value #ACEPTADO} y {@value #ACEPTADO_CON_OBSERVACIONES} (válidos), {@value #RECHAZADO}
 * (final; su correlativo queda usado) y {@value #ANULADO} (dado de baja).
 */
@Entity(name = "Comprobante")
@Table(name = "comprobante")
public class Comprobante {

    // Tipos y su código SUNAT (catálogo 01).
    public static final String BOLETA = "BOLETA";
    public static final String FACTURA = "FACTURA";
    public static final String NOTA_CREDITO = "NOTA_CREDITO";
    public static final String SUNAT_FACTURA = "01";
    public static final String SUNAT_BOLETA = "03";
    public static final String SUNAT_NOTA_CREDITO = "07";

    // Orígenes.
    public static final String VENTA = "VENTA";
    public static final String MANUAL = "MANUAL";
    public static final String ANULACION = "ANULACION";
    public static final String DEVOLUCION = "DEVOLUCION";

    // Estados.
    public static final String PENDIENTE = "PENDIENTE";
    public static final String ENVIADO = "ENVIADO";
    public static final String ACEPTADO = "ACEPTADO";
    public static final String ACEPTADO_CON_OBSERVACIONES = "ACEPTADO_CON_OBSERVACIONES";
    public static final String RECHAZADO = "RECHAZADO";
    public static final String ANULADO = "ANULADO";
    /** Estados válidos ante SUNAT. */
    public static final Set<String> ACEPTADOS = Set.of(ACEPTADO, ACEPTADO_CON_OBSERVACIONES);
    /** Estados sin respuesta final del proveedor. */
    public static final Set<String> EN_CURSO = Set.of(PENDIENTE, ENVIADO);

    // Formas de pago.
    public static final String CONTADO = "CONTADO";
    public static final String CREDITO = "CREDITO";

    /** Tipo de documento SUNAT (catálogo 06) del cliente sin documento ("Clientes varios"). */
    public static final String SIN_DOCUMENTO = "0";
    public static final String CLIENTES_VARIOS = "Clientes varios";

    @Id
    public UUID id = UUID.randomUUID();
    public String tipo;
    public String tipoSunat;
    public String serie;
    public long numero;
    public UUID sedeId;
    public String origen;
    public UUID ventaId;
    public UUID devolucionId;
    /** Comprobante al que se refiere una nota de crédito. */
    public UUID referenciaId;
    /** Motivo de la nota de crédito (catálogo 09: 01 anulación de la operación, 07 devolución por ítem). */
    public String motivoNotaCodigo;
    public String motivoNota;
    public LocalDate fechaEmision;
    public OffsetDateTime emitidoEn = OffsetDateTime.now();
    public UUID clienteId;
    /** Catálogo 06: 0 sin documento, 1 DNI, 4 carné de extranjería, 6 RUC, 7 pasaporte. */
    public String clienteTipoDocumento;
    public String clienteNumeroDocumento;
    public String clienteNombre;
    public String clienteDireccion;
    public String moneda = "PEN";
    /** Tasa del IGV vigente al emitir (0.18 = 18 %). */
    public BigDecimal tasaIgv;
    public BigDecimal gravadas = BigDecimal.ZERO;
    public BigDecimal exoneradas = BigDecimal.ZERO;
    public BigDecimal inafectas = BigDecimal.ZERO;
    public BigDecimal igv = BigDecimal.ZERO;
    public BigDecimal total;
    public String formaPago = CONTADO;
    /** Monto pendiente de una factura al crédito. */
    public BigDecimal montoPendiente;
    public String estado = PENDIENTE;
    /** Emitido con una cuenta de prueba: sin validez ante SUNAT. */
    public boolean prueba;
    /** Cuenta con la que se emitió (y con la que se envía mientras exista). */
    public UUID cuentaId;
    public String proveedor;
    /** Envíos intentados al proveedor. */
    public int intentos;
    /** Desde cuándo se puede reintentar el envío; nulo: en cuanto se pueda. */
    public OffsetDateTime proximoIntento;
    /** Último fallo de comunicación con el proveedor, sin credenciales. */
    public String ultimoError;
    public String codigoRespuesta;
    public String mensajeRespuesta;
    @JdbcTypeCode(SqlTypes.JSON)
    public List<String> observaciones = new ArrayList<>();
    public String hash;
    /** Ticket del proveedor mientras el comprobante está ENVIADO. */
    public String ticket;
    public String xmlRuta;
    public String cdrRuta;
    public String pdfRuta;
    /** El plazo de envío pasó sin quedar aceptado: se sigue intentando. */
    public boolean fueraDePlazo;
    public OffsetDateTime aceptadoEn;
    public UUID creadoPor;
    public OffsetDateTime creadoEn = OffsetDateTime.now();
    public OffsetDateTime actualizadoEn = OffsetDateTime.now();
    @Version
    public long version;

    /** Número legible, por ejemplo F001-121. */
    public String numeroCompleto() {
        return serie + "-" + numero;
    }

    public boolean aceptado() {
        return ACEPTADOS.contains(estado);
    }

    /** Boleta, o nota de crédito de una boleta (serie B): viaja en el resumen diario si el proveedor lo espera. */
    public boolean deResumen() {
        return BOLETA.equals(tipo) || (NOTA_CREDITO.equals(tipo) && serie != null && serie.startsWith("B"));
    }

    /** Nombre del tipo para mensajes: Boleta, Factura o Nota de crédito. */
    public String tipoLegible() {
        return switch (tipo) {
            case BOLETA -> "Boleta";
            case FACTURA -> "Factura";
            default -> "Nota de crédito";
        };
    }

    public static String tipoSunat(String tipo) {
        return switch (tipo) {
            case BOLETA -> SUNAT_BOLETA;
            case FACTURA -> SUNAT_FACTURA;
            case NOTA_CREDITO -> SUNAT_NOTA_CREDITO;
            default -> throw new IllegalArgumentException("Tipo de comprobante desconocido: " + tipo);
        };
    }
}
