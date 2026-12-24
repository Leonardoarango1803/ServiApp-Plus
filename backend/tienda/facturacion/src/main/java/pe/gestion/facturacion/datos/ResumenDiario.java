package pe.gestion.facturacion.datos;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/**
 * Resumen diario de boletas y notas de crédito de boleta (y de las boletas dadas de baja) de una fecha de emisión,
 * para un proveedor que espera que la plataforma lo arme. Sus comprobantes están en {@link ResumenItem}.
 * <p>
 * Estados: {@value #PENDIENTE} (armado, sin respuesta del proveedor; se reintenta con espera creciente),
 * {@value #ENVIADO} (recibido, con su {@code ticket} por consultar), {@value #ACEPTADO} y {@value #RECHAZADO} (sus
 * comprobantes vuelven a PENDIENTE para el siguiente resumen).
 */
@Entity(name = "ResumenDiario")
@Table(name = "resumen_diario")
public class ResumenDiario {

    public static final String PENDIENTE = "PENDIENTE";
    public static final String ENVIADO = "ENVIADO";
    public static final String ACEPTADO = "ACEPTADO";
    public static final String RECHAZADO = "RECHAZADO";
    /** Prefijo del identificador: RC-AAAAMMDD-n, con la fecha de su armado y n correlativo en ese día. */
    public static final String PREFIJO = "RC";

    @Id
    public UUID id = UUID.randomUUID();
    /** Fecha de emisión de los comprobantes que reúne. */
    public LocalDate fechaReferencia;
    public String identificador;
    public String estado = PENDIENTE;
    public UUID cuentaId;
    public boolean prueba;
    public String ticket;
    /** Envíos y consultas de ticket hechos al proveedor. */
    public int intentos;
    public OffsetDateTime proximoIntento;
    /** Respuesta del proveedor, o el último fallo al comunicarse con él (sin credenciales). */
    public String codigoRespuesta;
    public String mensajeRespuesta;
    public OffsetDateTime creadoEn = OffsetDateTime.now();
    public OffsetDateTime actualizadoEn = OffsetDateTime.now();
    @Version
    public long version;
}
