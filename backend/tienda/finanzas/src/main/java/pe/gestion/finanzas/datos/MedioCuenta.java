package pe.gestion.finanzas.datos;

import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Cuenta a la que va un medio de pago, para toda la empresa (sede nula) o para una sede. */
@Entity
@Table(name = "medio_cuenta")
public class MedioCuenta {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private String medioPago;
    private UUID sedeId;
    private UUID cuentaId;

    protected MedioCuenta() {}

    public MedioCuenta(String medioPago, UUID sedeId, UUID cuentaId) {
        this.medioPago = medioPago;
        this.sedeId = sedeId;
        this.cuentaId = cuentaId;
    }

    public UUID getId() { return id; }
    public String getMedioPago() { return medioPago; }
    public UUID getSedeId() { return sedeId; }
    public UUID getCuentaId() { return cuentaId; }
    public void setCuentaId(UUID cuentaId) { this.cuentaId = cuentaId; }
}
