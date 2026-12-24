package pe.gestion.facturacion.datos;

import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/**
 * Serie de comprobantes de una sede: {@code B…} para boletas y sus notas de crédito, {@code F…} para facturas y sus
 * notas. {@code siguiente} es el próximo número a emitir.
 */
@Entity(name = "SerieComprobante")
@Table(name = "serie_comprobante")
public class SerieComprobante {

    public static final String BOLETA = "BOLETA";
    public static final String FACTURA = "FACTURA";
    public static final String NOTA_CREDITO_BOLETA = "NOTA_CREDITO_BOLETA";
    public static final String NOTA_CREDITO_FACTURA = "NOTA_CREDITO_FACTURA";

    @Id
    public UUID id = UUID.randomUUID();
    public UUID sedeId;
    public String tipo;
    public String serie;
    public long siguiente = 1;
    public boolean activa = true;
    public UUID creadoPor;
    public OffsetDateTime creadoEn = OffsetDateTime.now();
    @Version
    public long version;
}
