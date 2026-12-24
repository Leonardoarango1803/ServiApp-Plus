package pe.gestion.compras.datos;

import java.math.BigDecimal;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Pago de una compra al registrarla: desde la caja, el fondo de guardado o un medio externo. */
@Entity
@Table(name = "compra_pago")
public class CompraPago {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID compraId;
    private String origen;
    private BigDecimal monto;
    private String medio;
    private String referencia;
    private UUID sesionId;
    private UUID apartadoId;
    private UUID movimientoId;
    private UUID cuentaId;
    private boolean revertido;

    public CompraPago() {}

    public UUID getId() { return id; }
    public UUID getCompraId() { return compraId; }
    public void setCompraId(UUID compraId) { this.compraId = compraId; }
    public String getOrigen() { return origen; }
    public void setOrigen(String origen) { this.origen = origen; }
    public BigDecimal getMonto() { return monto; }
    public void setMonto(BigDecimal monto) { this.monto = monto; }
    public String getMedio() { return medio; }
    public void setMedio(String medio) { this.medio = medio; }
    public String getReferencia() { return referencia; }
    public void setReferencia(String referencia) { this.referencia = referencia; }
    public UUID getSesionId() { return sesionId; }
    public void setSesionId(UUID sesionId) { this.sesionId = sesionId; }
    public UUID getApartadoId() { return apartadoId; }
    public void setApartadoId(UUID apartadoId) { this.apartadoId = apartadoId; }
    public UUID getMovimientoId() { return movimientoId; }
    public UUID getCuentaId() { return cuentaId; }
    public void setCuentaId(UUID cuentaId) { this.cuentaId = cuentaId; }
    public void setMovimientoId(UUID movimientoId) { this.movimientoId = movimientoId; }
    public boolean isRevertido() { return revertido; }
    public void setRevertido(boolean revertido) { this.revertido = revertido; }
}
