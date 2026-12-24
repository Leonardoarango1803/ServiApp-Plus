package pe.gestion.precios.datos;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Un cambio de precios en lote: criterio de selección, modo y cantidad de productos que cambiaron. */
@Entity
@Table(name = "precio_lote")
public class PrecioLote {

    @Id
    private UUID id;
    private String modo;
    private BigDecimal porcentaje;
    private LocalDate desde;
    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, Object> criterio;
    private int productos;
    private String motivo;
    private UUID creadoPor;
    private OffsetDateTime creadoEn;
    /** Sede cuyo precio cambia el lote; vacía = precio base. */
    private UUID sedeId;

    protected PrecioLote() {}

    public PrecioLote(String modo, BigDecimal porcentaje, LocalDate desde, Map<String, Object> criterio, int productos,
                      String motivo, UUID creadoPor) {
        this.id = UUID.randomUUID();
        this.modo = modo;
        this.porcentaje = porcentaje;
        this.desde = desde;
        this.criterio = criterio;
        this.productos = productos;
        this.motivo = motivo;
        this.creadoPor = creadoPor;
        this.creadoEn = OffsetDateTime.now();
    }

    public UUID getId() { return id; }
    public UUID getSedeId() { return sedeId; }
    public void setSedeId(UUID sedeId) { this.sedeId = sedeId; }
    public String getModo() { return modo; }
    public LocalDate getDesde() { return desde; }
    public int getProductos() { return productos; }
}
