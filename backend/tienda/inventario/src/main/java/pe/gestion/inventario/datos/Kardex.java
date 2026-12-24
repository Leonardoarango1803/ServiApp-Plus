package pe.gestion.inventario.datos;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

import org.hibernate.annotations.Immutable;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Línea inmutable del kárdex (la base además lo impide con un trigger). */
@Entity
@Immutable
@Table(name = "kardex")
public class Kardex {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private UUID movimientoId;
    private UUID productoId;
    private UUID almacenId;
    private UUID ubicacionId;
    private BigDecimal cantidad;
    private BigDecimal costoUnitario;
    private BigDecimal saldo;
    private BigDecimal costoPromedio;
    private BigDecimal cantidadContada;
    private BigDecimal cantidadSistema;
    private LocalDate fecha;
    private OffsetDateTime registradoEn;
    private UUID usuarioId;

    protected Kardex() {}

    public Kardex(UUID movimientoId, UUID productoId, UUID almacenId, UUID ubicacionId, BigDecimal cantidad,
                  BigDecimal costoUnitario, BigDecimal saldo, BigDecimal costoPromedio, BigDecimal cantidadContada,
                  BigDecimal cantidadSistema, LocalDate fecha, UUID usuarioId) {
        this.movimientoId = movimientoId;
        this.productoId = productoId;
        this.almacenId = almacenId;
        this.ubicacionId = ubicacionId;
        this.cantidad = cantidad;
        this.costoUnitario = costoUnitario;
        this.saldo = saldo;
        this.costoPromedio = costoPromedio;
        this.cantidadContada = cantidadContada;
        this.cantidadSistema = cantidadSistema;
        this.fecha = fecha;
        this.registradoEn = OffsetDateTime.now();
        this.usuarioId = usuarioId;
    }

    public Long getId() { return id; }
    public UUID getMovimientoId() { return movimientoId; }
    public UUID getProductoId() { return productoId; }
    public UUID getAlmacenId() { return almacenId; }
    public UUID getUbicacionId() { return ubicacionId; }
    public BigDecimal getCantidad() { return cantidad; }
    public BigDecimal getCostoUnitario() { return costoUnitario; }
    public BigDecimal getSaldo() { return saldo; }
    public BigDecimal getCostoPromedio() { return costoPromedio; }
    public BigDecimal getCantidadContada() { return cantidadContada; }
    public BigDecimal getCantidadSistema() { return cantidadSistema; }
    public LocalDate getFecha() { return fecha; }
    public OffsetDateTime getRegistradoEn() { return registradoEn; }
    public UUID getUsuarioId() { return usuarioId; }
}
