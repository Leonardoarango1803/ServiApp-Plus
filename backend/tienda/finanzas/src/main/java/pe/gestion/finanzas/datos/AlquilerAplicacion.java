package pe.gestion.finanzas.datos;

import java.math.BigDecimal;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Parte de un cobro o pago aplicada a la renta, a un cargo o a la mora de una cuota. */
@Entity
@Table(name = "alquiler_aplicacion")
public class AlquilerAplicacion {
    public static final String RENTA = "RENTA";
    public static final String CARGO = "CARGO";
    public static final String MORA = "MORA";

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID pagoId;
    private UUID cuotaId;
    private UUID cargoId;
    private String concepto;
    private BigDecimal monto;
    private boolean fijo;

    public AlquilerAplicacion() {}

    public UUID getId() { return id; }
    public UUID getPagoId() { return pagoId; }
    public void setPagoId(UUID pagoId) { this.pagoId = pagoId; }
    public UUID getCuotaId() { return cuotaId; }
    public void setCuotaId(UUID cuotaId) { this.cuotaId = cuotaId; }
    public UUID getCargoId() { return cargoId; }
    public void setCargoId(UUID cargoId) { this.cargoId = cargoId; }
    public String getConcepto() { return concepto; }
    public void setConcepto(String concepto) { this.concepto = concepto; }
    public BigDecimal getMonto() { return monto; }
    public void setMonto(BigDecimal monto) { this.monto = monto; }
    public boolean isFijo() { return fijo; }
    public void setFijo(boolean fijo) { this.fijo = fijo; }
}
