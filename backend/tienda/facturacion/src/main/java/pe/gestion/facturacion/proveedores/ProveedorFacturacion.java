package pe.gestion.facturacion.proveedores;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * Proveedor de facturación electrónica (OSE/PSE): recibe el comprobante en el modelo de la plataforma, genera y firma
 * el XML, lo envía a SUNAT y devuelve el resultado con sus archivos. La plataforma no maneja certificados.
 * <p>
 * Cada método recibe las credenciales ya descifradas y el modo (PRUEBA o PRODUCCION) de la cuenta. Un fallo de
 * comunicación lanza {@link ProveedorNoDisponible}; un rechazo es un {@link Resultado} con estado RECHAZADO.
 */
public interface ProveedorFacturacion {

    /** Resultados del proveedor. EN_PROCESO: recibió el envío y responderá por su ticket. */
    String ACEPTADO = "ACEPTADO";
    String ACEPTADO_CON_OBSERVACIONES = "ACEPTADO_CON_OBSERVACIONES";
    String RECHAZADO = "RECHAZADO";
    String EN_PROCESO = "EN_PROCESO";

    /** Código del catálogo de proveedores, por ejemplo SIMULADO. */
    String codigo();

    /** Nombres de las credenciales que pide, en orden. */
    List<String> credenciales();

    /** Si espera que la plataforma arme el resumen diario de boletas (si no, las boletas se envían una por una). */
    boolean resumenPorPlataforma();

    /** Comprueba las credenciales; lanza {@link CredencialesRechazadas} si el proveedor las rechaza. */
    void verificarCredenciales(Map<String, String> credenciales, String modo);

    /** Emisor del comprobante. */
    record Emisor(String ruc, String razonSocial, String direccion, String codigoEstablecimiento) {}

    /** Cliente con su tipo de documento SUNAT (catálogo 06: 0, 1, 4, 6 o 7). */
    record Cliente(String tipoDocumento, String numeroDocumento, String nombre, String direccion) {}

    /**
     * Línea: precio unitario con IGV y valor unitario sin IGV; afectación con su código del catálogo 07 (10, 20, 30).
     */
    record Linea(int orden, String codigo, String descripcion, String unidadSunat, BigDecimal cantidad,
                 BigDecimal precioUnitario, BigDecimal valorUnitario, String codigoAfectacion, BigDecimal valorVenta,
                 BigDecimal igv, BigDecimal importe) {}

    record Cuota(int numero, BigDecimal monto, LocalDate vencimiento) {}

    /** Comprobante al que se refiere una nota de crédito, con el motivo del catálogo 09 (01 anulación, 07 devolución). */
    record Referencia(String tipoSunat, String serie, long numero, String motivoCodigo, String motivo) {}

    /**
     * Comprobante a enviar. {@code tipoSunat} es 01 (factura), 03 (boleta) o 07 (nota de crédito); {@code formaPago}
     * CONTADO o CREDITO, con sus cuotas; {@code referencia} solo en notas de crédito.
     */
    record Documento(String tipoSunat, String serie, long numero, LocalDate fechaEmision, Emisor emisor,
                     Cliente cliente, String moneda, BigDecimal tasaIgv, List<Linea> lineas, BigDecimal gravadas,
                     BigDecimal exoneradas, BigDecimal inafectas, BigDecimal igv, BigDecimal total, String formaPago,
                     BigDecimal montoPendiente, List<Cuota> cuotas, Referencia referencia) {}

    /** Archivos que entrega el proveedor; cualquiera puede ser nulo. */
    record Archivos(byte[] xml, byte[] cdr, byte[] pdf) {
        public static Archivos ninguno() {
            return new Archivos(null, null, null);
        }
    }

    /**
     * Resultado de un envío o de la consulta de un ticket: estado, código y mensaje del proveedor o de SUNAT,
     * observaciones, hash del comprobante, ticket (si quedó EN_PROCESO) y archivos.
     */
    record Resultado(String estado, String codigo, String mensaje, List<String> observaciones, String hash,
                     String ticket, Archivos archivos) {}

    /** Envía una boleta, factura o nota de crédito. */
    Resultado enviar(Map<String, String> credenciales, String modo, Documento documento);

    /** Ítem del resumen diario: comprobante y condición (ADICIONAR o ANULAR). */
    record ItemResumen(Documento documento, String condicion) {}

    /** Resumen diario de boletas y sus notas: devuelve EN_PROCESO con su ticket, o un rechazo inmediato. */
    Resultado enviarResumen(Map<String, String> credenciales, String modo, String identificador,
                            LocalDate fechaReferencia, Emisor emisor, List<ItemResumen> items);

    /** Comunicación de baja de una factura (o de una boleta si el proveedor no usa el resumen de la plataforma). */
    Resultado enviarBaja(Map<String, String> credenciales, String modo, String identificador, Emisor emisor,
                         Documento documento, String motivo);

    /** Consulta el ticket de un resumen o de una baja. */
    Resultado consultarTicket(Map<String, String> credenciales, String modo, String ticket);
}
