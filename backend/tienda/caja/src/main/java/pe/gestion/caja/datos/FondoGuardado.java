package pe.gestion.caja.datos;

import java.math.BigDecimal;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Dinero guardado en el negocio por sede: saldo general (sin apartado). */
@Entity
@Table(name = "fondo_guardado")
public class FondoGuardado {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID sedeId;
    private BigDecimal saldoGeneral = BigDecimal.ZERO;

    protected FondoGuardado() {}

    public FondoGuardado(UUID sedeId) {
        this.sedeId = sedeId;
    }

    public void sumar(BigDecimal monto) { saldoGeneral = saldoGeneral.add(monto); }

    public UUID getId() { return id; }
    public UUID getSedeId() { return sedeId; }
    public BigDecimal getSaldoGeneral() { return saldoGeneral; }
}
