package pe.gestion.caja.datos;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Efectivo contado en una sesión abierta, con lo que debía haber en ese momento. Solo se insertan filas. */
@Entity
@Table(name = "caja_conteo")
public class CajaConteo {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID sesionId;
    private int orden;
    private BigDecimal contado;
    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, Integer> desglose;
    private BigDecimal esperado;
    private UUID usuarioId;
    private OffsetDateTime fechaHora;

    protected CajaConteo() {}

    public CajaConteo(UUID sesionId, int orden, BigDecimal contado, Map<String, Integer> desglose, BigDecimal esperado,
                      UUID usuarioId) {
        this.sesionId = sesionId;
        this.orden = orden;
        this.contado = contado;
        this.desglose = desglose;
        this.esperado = esperado;
        this.usuarioId = usuarioId;
        this.fechaHora = OffsetDateTime.now();
    }

    public UUID getId() { return id; }
    public UUID getSesionId() { return sesionId; }
    public int getOrden() { return orden; }
    public BigDecimal getContado() { return contado; }
    public Map<String, Integer> getDesglose() { return desglose; }
    public BigDecimal getEsperado() { return esperado; }
    public UUID getUsuarioId() { return usuarioId; }
    public OffsetDateTime getFechaHora() { return fechaHora; }
}
