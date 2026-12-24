package pe.gestion.ventas.datos;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapKeyColumn;
import jakarta.persistence.Table;

import pe.gestion.compartido.persistencia.EntidadAuditada;

@Entity
@Table(name = "reporte_diario")
public class ReporteDiario extends EntidadAuditada {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID sedeId;
    private LocalDate fecha;
    private BigDecimal total;
    private String observaciones;
    private BigDecimal descuentos = BigDecimal.ZERO;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "reporte_diario_pago", joinColumns = @JoinColumn(name = "reporte_id"))
    @MapKeyColumn(name = "medio_pago")
    @Column(name = "monto")
    private Map<String, BigDecimal> pagos = new LinkedHashMap<>();

    protected ReporteDiario() {}

    public ReporteDiario(UUID sedeId, LocalDate fecha) {
        this.sedeId = sedeId;
        this.fecha = fecha;
    }

    public UUID getId() { return id; }
    public UUID getSedeId() { return sedeId; }
    public LocalDate getFecha() { return fecha; }
    public BigDecimal getTotal() { return total; }
    public BigDecimal getDescuentos() { return descuentos; }
    public void setDescuentos(BigDecimal descuentos) { this.descuentos = descuentos; }
    public void setTotal(BigDecimal total) { this.total = total; }
    public String getObservaciones() { return observaciones; }
    public void setObservaciones(String observaciones) { this.observaciones = observaciones; }
    public Map<String, BigDecimal> getPagos() { return pagos; }
}
