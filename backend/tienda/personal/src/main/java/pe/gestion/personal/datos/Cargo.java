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

/** Cargo al personal (adelanto entregado o consumo con descuento por planilla); el saldo se descuenta en planilla. */
@Entity
@Table(name = "cargo_personal")
public class Cargo extends EntidadAuditada {

    public static final String PENDIENTE = "PENDIENTE";
    public static final String DESCONTADO = "DESCONTADO";
    public static final String CONDONADO = "CONDONADO";
    public static final String ANULADO = "ANULADO";

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private String tipo;
    private UUID empleadoId;
    private LocalDate fecha;
    private BigDecimal monto;
    private BigDecimal saldo;
    private UUID referenciaId;
    private String estado = PENDIENTE;
    private String descripcion;
    private String origen;
    private String motivoCondonacion;

    protected Cargo() {}

    public Cargo(String tipo, UUID empleadoId, LocalDate fecha, BigDecimal monto, String descripcion, String origen,
                 UUID referenciaId) {
        this.tipo = tipo;
        this.empleadoId = empleadoId;
        this.fecha = fecha;
        this.monto = monto;
        this.saldo = monto;
        this.descripcion = descripcion;
        this.origen = origen;
        this.referenciaId = referenciaId;
    }

    public boolean pendiente() {
        return PENDIENTE.equals(estado);
    }

    /** Baja el saldo; llegado a cero el cargo queda DESCONTADO. */
    public void descontar(BigDecimal importe) {
        saldo = saldo.subtract(importe);
        estado = saldo.signum() == 0 ? DESCONTADO : PENDIENTE;
    }

    /** Devuelve un descuento anulado: el cargo recupera el saldo y vuelve a PENDIENTE (o sigue CONDONADO). */
    public void restituir(BigDecimal importe) {
        saldo = saldo.add(importe);
        if (!CONDONADO.equals(estado)) {
            estado = PENDIENTE;
        }
    }

    /** Perdona el saldo en una liquidación; el saldo se conserva como el monto condonado. */
    public void condonar(String motivo) {
        estado = CONDONADO;
        motivoCondonacion = motivo;
    }

    public void revertirCondonacion() {
        estado = saldo.signum() == 0 ? DESCONTADO : PENDIENTE;
        motivoCondonacion = null;
    }

    public void anular() {
        estado = ANULADO;
        saldo = BigDecimal.ZERO.setScale(2);
    }

    public UUID getId() { return id; }
    public String getTipo() { return tipo; }
    public UUID getEmpleadoId() { return empleadoId; }
    public LocalDate getFecha() { return fecha; }
    public BigDecimal getMonto() { return monto; }
    public BigDecimal getSaldo() { return saldo; }
    public UUID getReferenciaId() { return referenciaId; }
    public String getEstado() { return estado; }
    public String getDescripcion() { return descripcion; }
    public String getOrigen() { return origen; }
    public String getMotivoCondonacion() { return motivoCondonacion; }
}
