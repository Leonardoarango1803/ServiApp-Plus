package pe.gestion.facturacion.datos;

import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/**
 * Baja de un comprobante aceptado, con su motivo. Una factura (o una boleta con un proveedor que no espera el resumen
 * de la plataforma) se da de baja por comunicación de baja, con su {@code identificador} RA-AAAAMMDD-n y un ticket; una
 * boleta con un proveedor que espera el resumen viaja en el siguiente resumen diario con la condición ANULAR, sin
 * identificador propio.
 * <p>
 * Estados: {@value #PENDIENTE}, {@value #ENVIADO} (con el ticket o el resumen en curso), {@value #ACEPTADO} (el
 * comprobante queda ANULADO) y {@value #RECHAZADO} (el comprobante sigue aceptado; se puede pedir otra baja). A lo sumo
 * una baja no rechazada por comprobante.
 */
@Entity(name = "ComunicacionBaja")
@Table(name = "comunicacion_baja")
public class ComunicacionBaja {

    public static final String PENDIENTE = "PENDIENTE";
    public static final String ENVIADO = "ENVIADO";
    public static final String ACEPTADO = "ACEPTADO";
    public static final String RECHAZADO = "RECHAZADO";
    /** Prefijo del identificador: RA-AAAAMMDD-n, con la fecha de la solicitud y n correlativo en ese día. */
    public static final String PREFIJO = "RA";

    @Id
    public UUID id = UUID.randomUUID();
    public UUID comprobanteId;
    public String motivo;
    /** RA-AAAAMMDD-n; nulo si la baja viaja en el resumen diario. */
    public String identificador;
    public String estado = PENDIENTE;
    public UUID cuentaId;
    public String ticket;
    public int intentos;
    public OffsetDateTime proximoIntento;
    public String codigoRespuesta;
    public String mensajeRespuesta;
    public UUID usuarioId;
    public OffsetDateTime creadoEn = OffsetDateTime.now();
    public OffsetDateTime actualizadoEn = OffsetDateTime.now();
    @Version
    public long version;

    /** Viaja en el resumen diario (sin comunicación de baja propia). */
    public boolean porResumen() {
        return identificador == null;
    }
}
