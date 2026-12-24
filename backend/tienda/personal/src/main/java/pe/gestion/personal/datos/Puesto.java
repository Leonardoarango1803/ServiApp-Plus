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

import pe.gestion.compartido.persistencia.EntidadAuditada;

@Entity
@Table(name = "puesto")
public class Puesto extends EntidadAuditada {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private String nombre;
    private String descripcion;
    private String tipoRemuneracion;
    private BigDecimal montoBase;
    private boolean activo = true;

    protected Puesto() {}

    public Puesto(String nombre, String descripcion, String tipoRemuneracion, BigDecimal montoBase) {
        this.nombre = nombre;
        this.descripcion = descripcion;
        this.tipoRemuneracion = tipoRemuneracion;
        this.montoBase = montoBase;
    }

    public UUID getId() { return id; }
    public String getNombre() { return nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }
    public String getDescripcion() { return descripcion; }
    public void setDescripcion(String descripcion) { this.descripcion = descripcion; }
    public String getTipoRemuneracion() { return tipoRemuneracion; }
    public void setTipoRemuneracion(String tipoRemuneracion) { this.tipoRemuneracion = tipoRemuneracion; }
    public BigDecimal getMontoBase() { return montoBase; }
    public void setMontoBase(BigDecimal montoBase) { this.montoBase = montoBase; }
    public boolean isActivo() { return activo; }
    public void setActivo(boolean activo) { this.activo = activo; }

    @Entity
    @Table(name = "puesto_remuneracion")
    public static class Remuneracion {
        @Id
        @GeneratedValue(strategy = GenerationType.UUID)
        private UUID id;
        private UUID puestoId;
        private BigDecimal monto;
        private LocalDate vigenteDesde;
        private OffsetDateTime registradoEn;
        private UUID usuarioId;

        protected Remuneracion() {}

        public Remuneracion(UUID puestoId, BigDecimal monto, LocalDate vigenteDesde, UUID usuarioId) {
            this.puestoId = puestoId;
            this.monto = monto;
            this.vigenteDesde = vigenteDesde;
            this.usuarioId = usuarioId;
            this.registradoEn = OffsetDateTime.now();
        }

        public UUID getId() { return id; }
        public UUID getPuestoId() { return puestoId; }
        public BigDecimal getMonto() { return monto; }
        public LocalDate getVigenteDesde() { return vigenteDesde; }
        public OffsetDateTime getRegistradoEn() { return registradoEn; }
        public UUID getUsuarioId() { return usuarioId; }
    }
}
