package pe.gestion.facturacion.datos;

import java.math.BigDecimal;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Línea de un comprobante, en su {@code orden}: unidad SUNAT (catálogo 03; ZZ para servicios), cantidad, precio
 * unitario con IGV y valor unitario sin IGV (6 decimales), afectación con su código del catálogo 07 (10 gravado, 20
 * exonerado, 30 inafecto) y sus importes: valor de venta, IGV e importe con IGV (valor + IGV).
 */
@Entity(name = "ComprobanteLinea")
@Table(name = "comprobante_linea")
public class ComprobanteLinea {

    public static final String GRAVADO = "GRAVADO";
    public static final String EXONERADO = "EXONERADO";
    public static final String INAFECTO = "INAFECTO";

    @Id
    public UUID id = UUID.randomUUID();
    public UUID comprobanteId;
    public int orden;
    /** Línea de la venta de origen, si la hay. */
    public UUID ventaLineaId;
    public UUID productoId;
    public String codigo;
    public String descripcion;
    public String unidadSunat;
    public BigDecimal cantidad;
    public BigDecimal precioUnitario;
    public BigDecimal valorUnitario;
    public String afectacion;
    public String codigoAfectacion;
    public BigDecimal valorVenta;
    public BigDecimal igv;
    public BigDecimal importe;
}
