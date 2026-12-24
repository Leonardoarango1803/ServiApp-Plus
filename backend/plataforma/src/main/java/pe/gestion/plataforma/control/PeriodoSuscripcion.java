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

/** Un tramo de la suscripción de una empresa con su plan, precio y condiciones. */
@Entity
@Table(name = "periodo_suscripcion", schema = "plataforma")
public class PeriodoSuscripcion {

    public static final String PRUEBA = "PRUEBA";
    public static final String EXTENSION = "EXTENSION";
    public static final String PAGO = "PAGO";
    public static final String ASIGNACION = "ASIGNACION";
    public static final String MIGRACION = "MIGRACION";

    @Id
    private UUID id;
    private UUID empresaId;
    private UUID planId;
    private String ciclo;
    private BigDecimal precio;
    @JdbcTypeCode(SqlTypes.JSON)
    private Condiciones condiciones;
    private LocalDate desde;
    private LocalDate hasta;
    private String origen;
    private Integer dias;
    private UUID pagoId;
    private boolean anulado;
    private OffsetDateTime creadoEn = OffsetDateTime.now();

    protected PeriodoSuscripcion() {}

    public PeriodoSuscripcion(UUID empresaId, Plan plan, String ciclo, BigDecimal precio, LocalDate desde,
                              LocalDate hasta, String origen) {
        this.id = UUID.randomUUID();
        this.empresaId = empresaId;
        this.planId = plan.getId();
        this.ciclo = ciclo;
        this.precio = precio;
        this.condiciones = Condiciones.de(plan);
        this.desde = desde;
        this.hasta = hasta;
        this.origen = origen;
    }

    public UUID getId() { return id; }
    public UUID getEmpresaId() { return empresaId; }
    public UUID getPlanId() { return planId; }
    public String getCiclo() { return ciclo; }
    public BigDecimal getPrecio() { return precio; }
    public Condiciones getCondiciones() { return condiciones; }
    public LocalDate getDesde() { return desde; }
    public LocalDate getHasta() { return hasta; }
    public String getOrigen() { return origen; }
    public Integer getDias() { return dias; }
    public void setDias(Integer dias) { this.dias = dias; }
    public UUID getPagoId() { return pagoId; }
    public void setPagoId(UUID pagoId) { this.pagoId = pagoId; }
    public boolean isAnulado() { return anulado; }
    public void anular() { this.anulado = true; }
    public OffsetDateTime getCreadoEn() { return creadoEn; }
}
