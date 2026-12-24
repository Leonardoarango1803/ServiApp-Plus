package pe.gestion.finanzas.datos;

import java.math.BigDecimal;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Gasto fijo del local que el inquilino reembolsa, por monto fijo o porcentaje del monto real. */
@Entity
@Table(name = "alquiler_servicio")
public class AlquilerServicio {
    public static final String MONTO = "MONTO";
    public static final String PORCENTAJE = "PORCENTAJE";

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID contratoId;
    private UUID gastoId;
    private String tipo;
    private BigDecimal valor;

    public AlquilerServicio() {}

    public UUID getId() { return id; }
    public UUID getContratoId() { return contratoId; }
    public void setContratoId(UUID contratoId) { this.contratoId = contratoId; }
    public UUID getGastoId() { return gastoId; }
    public void setGastoId(UUID gastoId) { this.gastoId = gastoId; }
    public String getTipo() { return tipo; }
    public void setTipo(String tipo) { this.tipo = tipo; }
    public BigDecimal getValor() { return valor; }
    public void setValor(BigDecimal valor) { this.valor = valor; }
}
