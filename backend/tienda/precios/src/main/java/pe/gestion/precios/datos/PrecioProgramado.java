package pe.gestion.precios.datos;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Un precio base que se aplicará al iniciar el día {@code desde}. */
@Entity
@Table(name = "precio_programado")
public class PrecioProgramado {

    public static final String PENDIENTE = "PENDIENTE";
    public static final String APLICADO = "APLICADO";
    public static final String CANCELADO = "CANCELADO";

    @Id
    private UUID id;
    private UUID productoId;
    private BigDecimal precio;
    private LocalDate desde;
    private String estado = PENDIENTE;
    private String motivo;
    private UUID loteId;
    private UUID creadoPor;
    private OffsetDateTime creadoEn;
    private OffsetDateTime aplicadoEn;
    private UUID canceladoPor;
    private OffsetDateTime canceladoEn;
    /** Sede cuyo precio cambia; vacía = precio base. */
    private UUID sedeId;

    protected PrecioProgramado() {}

    public PrecioProgramado(UUID productoId, BigDecimal precio, LocalDate desde, String motivo, UUID loteId,
                            UUID creadoPor) {
        this.id = UUID.randomUUID();
        this.productoId = productoId;
        this.precio = precio;
        this.desde = desde;
        this.motivo = motivo;
        this.loteId = loteId;
        this.creadoPor = creadoPor;
        this.creadoEn = OffsetDateTime.now();
    }

    public PrecioProgramado(UUID productoId, UUID sedeId, BigDecimal precio, LocalDate desde, String motivo,
                            UUID loteId, UUID creadoPor) {
        this(productoId, precio, desde, motivo, loteId, creadoPor);
        this.sedeId = sedeId;
    }

    public void aplicar() {
        this.estado = APLICADO;
        this.aplicadoEn = OffsetDateTime.now();
    }

    public void cancelar(UUID usuario) {
        this.estado = CANCELADO;
        this.canceladoPor = usuario;
        this.canceladoEn = OffsetDateTime.now();
    }

    public UUID getId() { return id; }
    public UUID getProductoId() { return productoId; }
    public BigDecimal getPrecio() { return precio; }
    public LocalDate getDesde() { return desde; }
    public String getEstado() { return estado; }
    public String getMotivo() { return motivo; }
    public UUID getLoteId() { return loteId; }
    public UUID getSedeId() { return sedeId; }
    public OffsetDateTime getCreadoEn() { return creadoEn; }
}
