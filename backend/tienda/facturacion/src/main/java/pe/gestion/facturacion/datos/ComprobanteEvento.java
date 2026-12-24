package pe.gestion.facturacion.datos;

import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Historial de un comprobante: cada cambio de estado (y cada intento de envío fallido) con su origen, el estado nuevo
 * y el anterior, el código del proveedor y un detalle sin datos sensibles (nunca credenciales).
 */
@Entity(name = "ComprobanteEvento")
@Table(name = "comprobante_evento")
public class ComprobanteEvento {

    // Orígenes.
    public static final String EMISION = "EMISION";
    public static final String ENVIO = "ENVIO";
    public static final String CONSULTA = "CONSULTA";
    public static final String RESUMEN = "RESUMEN";
    public static final String BAJA = "BAJA";
    public static final String REENVIO = "REENVIO";
    public static final String NOTA = "NOTA";

    @Id
    public UUID id = UUID.randomUUID();
    public UUID comprobanteId;
    public String origen;
    public String estado;
    public String anterior;
    public String codigo;
    public String detalle;
    public UUID usuarioId;
    public OffsetDateTime registradoEn = OffsetDateTime.now();

    public static ComprobanteEvento de(Comprobante c, String origen, String anterior, String codigo, String detalle,
                                       UUID usuarioId) {
        ComprobanteEvento e = new ComprobanteEvento();
        e.comprobanteId = c.id;
        e.origen = origen;
        e.estado = c.estado;
        e.anterior = anterior;
        e.codigo = codigo;
        e.detalle = detalle == null || detalle.length() <= 500 ? detalle : detalle.substring(0, 500);
        e.usuarioId = usuarioId;
        return e;
    }
}
