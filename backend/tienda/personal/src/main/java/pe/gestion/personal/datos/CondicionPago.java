package pe.gestion.personal.datos;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Tarifas o sueldo de un empleado desde una fecha de vigencia; el historial conserva las anteriores. */
@Entity
@Table(name = "condicion_pago")
public class CondicionPago {

    public static final String POR_DIA = "POR_DIA";
    public static final String SUELDO_FIJO = "SUELDO_FIJO";

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID empleadoId;
    private LocalDate vigenteDesde;
    private String modalidad;
    private BigDecimal tarifaCompleto;
    private BigDecimal tarifaMedio;
    private BigDecimal tarifaHoraExtra;
    private BigDecimal sueldo;
    private OffsetDateTime registradoEn = OffsetDateTime.now();
    private UUID usuarioId;

    protected CondicionPago() {}

    public CondicionPago(UUID empleadoId, LocalDate vigenteDesde, String modalidad, BigDecimal tarifaCompleto,
                         BigDecimal tarifaMedio, BigDecimal tarifaHoraExtra, BigDecimal sueldo, UUID usuarioId) {
        this.empleadoId = empleadoId;
        this.vigenteDesde = vigenteDesde;
        actualizar(modalidad, tarifaCompleto, tarifaMedio, tarifaHoraExtra, sueldo, usuarioId);
    }

    public void actualizar(String modalidad, BigDecimal tarifaCompleto, BigDecimal tarifaMedio,
                           BigDecimal tarifaHoraExtra, BigDecimal sueldo, UUID usuarioId) {
        this.modalidad = modalidad;
        this.tarifaCompleto = tarifaCompleto;
        this.tarifaMedio = tarifaMedio;
        this.tarifaHoraExtra = tarifaHoraExtra;
        this.sueldo = sueldo;
        this.usuarioId = usuarioId;
        this.registradoEn = OffsetDateTime.now();
    }

    public boolean porDia() {
        return POR_DIA.equals(modalidad);
    }

    public UUID getId() { return id; }
    public UUID getEmpleadoId() { return empleadoId; }
    public LocalDate getVigenteDesde() { return vigenteDesde; }
    public String getModalidad() { return modalidad; }
    public BigDecimal getTarifaCompleto() { return tarifaCompleto; }
    public BigDecimal getTarifaMedio() { return tarifaMedio; }
    public BigDecimal getTarifaHoraExtra() { return tarifaHoraExtra; }
    public BigDecimal getSueldo() { return sueldo; }
    public OffsetDateTime getRegistradoEn() { return registradoEn; }
}
