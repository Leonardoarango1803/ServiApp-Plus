package pe.gestion.ventas.datos;

import java.math.BigDecimal;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Parte de un cobro aplicada a un documento: indica qué saldo devolver si el cobro se anula. */
@Entity
@Table(name = "cobro_aplicacion")
public class CobroAplicacion {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID cobroId;
    private UUID cuentaId;
    private BigDecimal monto;

    protected CobroAplicacion() {}

    public CobroAplicacion(UUID cobroId, UUID cuentaId, BigDecimal monto) {
        this.cobroId = cobroId;
        this.cuentaId = cuentaId;
        this.monto = monto;
    }

    public UUID getId() { return id; }
    public UUID getCobroId() { return cobroId; }
    public UUID getCuentaId() { return cuentaId; }
    public BigDecimal getMonto() { return monto; }
}
