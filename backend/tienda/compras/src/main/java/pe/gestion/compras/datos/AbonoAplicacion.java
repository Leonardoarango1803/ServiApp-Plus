package pe.gestion.compras.datos;

import java.math.BigDecimal;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Parte de un abono aplicada a un documento por pagar. */
@Entity
@Table(name = "abono_aplicacion")
public class AbonoAplicacion {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID abonoId;
    private UUID documentoId;
    private BigDecimal monto;

    public AbonoAplicacion() {}

    public UUID getId() { return id; }
    public UUID getAbonoId() { return abonoId; }
    public void setAbonoId(UUID abonoId) { this.abonoId = abonoId; }
    public UUID getDocumentoId() { return documentoId; }
    public void setDocumentoId(UUID documentoId) { this.documentoId = documentoId; }
    public BigDecimal getMonto() { return monto; }
    public void setMonto(BigDecimal monto) { this.monto = monto; }
}
