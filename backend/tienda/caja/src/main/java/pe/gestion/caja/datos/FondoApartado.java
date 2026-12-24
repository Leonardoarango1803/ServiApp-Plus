package pe.gestion.caja.datos;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import pe.gestion.compartido.persistencia.EntidadAuditada;

/** Parte del fondo de guardado separada para un fin, opcionalmente con meta de ahorro. */
@Entity
@Table(name = "fondo_apartado")
public class FondoApartado extends EntidadAuditada {

    public static final String ABIERTO = "ABIERTO";
    public static final String CERRADO = "CERRADO";

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID sedeId;
    private String nombre;
    private BigDecimal meta;
    private LocalDate fechaObjetivo;
    private BigDecimal saldo = BigDecimal.ZERO;
    private String estado = ABIERTO;
    private OffsetDateTime cumplidoEn;

    protected FondoApartado() {}

    public FondoApartado(UUID sedeId, String nombre, BigDecimal meta, LocalDate fechaObjetivo) {
        this.sedeId = sedeId;
        this.nombre = nombre;
        this.meta = meta;
        this.fechaObjetivo = fechaObjetivo;
    }

    public boolean abierto() { return ABIERTO.equals(estado); }

    public boolean cumplido() { return cumplidoEn != null; }

    /** Suma (o resta, si es negativo) al saldo; marca la meta cumplida y cierra el apartado cuando corresponde. */
    public void sumar(BigDecimal monto) {
        saldo = saldo.add(monto);
        if (meta != null && cumplidoEn == null && saldo.compareTo(meta) >= 0) {
            cumplidoEn = OffsetDateTime.now();
        }
        if (cumplidoEn != null && saldo.signum() == 0) {
            estado = CERRADO;
        }
    }

    public void cerrar() { estado = CERRADO; }

    public UUID getId() { return id; }
    public UUID getSedeId() { return sedeId; }
    public String getNombre() { return nombre; }
    public BigDecimal getMeta() { return meta; }
    public LocalDate getFechaObjetivo() { return fechaObjetivo; }
    public BigDecimal getSaldo() { return saldo; }
    public String getEstado() { return estado; }
    public OffsetDateTime getCumplidoEn() { return cumplidoEn; }
}
