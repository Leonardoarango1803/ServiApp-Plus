package pe.gestion.plataforma.control;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Foto del período vigente de la suscripción de una empresa. */
@Entity
@Table(name = "suscripcion", schema = "plataforma")
public class Suscripcion {

    @Id
    private UUID empresaId;
    private UUID periodoId;
    private UUID planId;
    private String ciclo;
    private BigDecimal precio;
    @JdbcTypeCode(SqlTypes.JSON)
    private Condiciones condiciones;
    private LocalDate inicio;
    private LocalDate fin;
    private OffsetDateTime modificadoEn = OffsetDateTime.now();

    protected Suscripcion() {}

    public Suscripcion(UUID empresaId) {
        this.empresaId = empresaId;
    }

    public void tomar(PeriodoSuscripcion vigente, LocalDate fin) {
        this.periodoId = vigente.getId();
        this.planId = vigente.getPlanId();
        this.ciclo = vigente.getCiclo();
        this.precio = vigente.getPrecio();
        this.condiciones = vigente.getCondiciones();
        this.inicio = vigente.getDesde();
        this.fin = fin;
        this.modificadoEn = OffsetDateTime.now();
    }

    public UUID getEmpresaId() { return empresaId; }
    public UUID getPeriodoId() { return periodoId; }
    public UUID getPlanId() { return planId; }
    public String getCiclo() { return ciclo; }
    public BigDecimal getPrecio() { return precio; }
    public Condiciones getCondiciones() { return condiciones; }
    public LocalDate getInicio() { return inicio; }
    public LocalDate getFin() { return fin; }
}
