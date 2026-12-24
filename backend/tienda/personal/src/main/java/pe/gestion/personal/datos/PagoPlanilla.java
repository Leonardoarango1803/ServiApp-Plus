package pe.gestion.personal.datos;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import pe.gestion.compartido.persistencia.EntidadAuditada;

/** Pago del neto de un periodo, desde la caja, el fondo de guardado o por un medio externo. */
@Entity
@Table(name = "pago_planilla")
public class PagoPlanilla extends EntidadAuditada {

    public static final String CAJA = "CAJA";
    public static final String FONDO = "FONDO";
    public static final String EXTERNO = "EXTERNO";
    public static final String VIGENTE = "VIGENTE";
    public static final String ANULADO = "ANULADO";

    @Id
    private UUID id;
    private UUID periodoId;
    private String origen;
    private BigDecimal monto;
    private LocalDate fecha;
    private String medio;
    private String numeroOperacion;
    private UUID cajaId;
    private UUID sesionCajaId;
    private UUID movimientoId;
    private UUID apartadoId;
    private String estado = VIGENTE;
    private String motivoAnulacion;
    private UUID movimientoReversionId;
    private String idempotencia;

    protected PagoPlanilla() {}

    public PagoPlanilla(UUID periodoId, String origen, BigDecimal monto, LocalDate fecha, String medio,
                        String numeroOperacion, UUID cajaId, UUID apartadoId, String idempotencia) {
        this.id = UUID.randomUUID();
        this.periodoId = periodoId;
        this.origen = origen;
        this.monto = monto;
        this.fecha = fecha;
        this.medio = medio;
        this.numeroOperacion = numeroOperacion;
        this.cajaId = cajaId;
        this.apartadoId = apartadoId;
        this.idempotencia = idempotencia;
    }

    public void registrado(UUID movimientoId, UUID sesionId, UUID apartadoId) {
        this.movimientoId = movimientoId;
        this.sesionCajaId = sesionId;
        if (apartadoId != null) this.apartadoId = apartadoId;
    }

    public void anular(String motivo, UUID movimientoReversion) {
        this.estado = ANULADO;
        this.motivoAnulacion = motivo;
        this.movimientoReversionId = movimientoReversion;
    }

    public boolean vigente() { return VIGENTE.equals(estado); }

    public UUID getId() { return id; }
    public UUID getPeriodoId() { return periodoId; }
    public String getOrigen() { return origen; }
    public BigDecimal getMonto() { return monto; }
    public LocalDate getFecha() { return fecha; }
    public String getMedio() { return medio; }
    public String getNumeroOperacion() { return numeroOperacion; }
    public UUID getCajaId() { return cajaId; }
    public UUID getSesionCajaId() { return sesionCajaId; }
    public UUID getMovimientoId() { return movimientoId; }
    public UUID getApartadoId() { return apartadoId; }
    public String getEstado() { return estado; }
    public String getMotivoAnulacion() { return motivoAnulacion; }
    public UUID getMovimientoReversionId() { return movimientoReversionId; }
    public String getIdempotencia() { return idempotencia; }
}
