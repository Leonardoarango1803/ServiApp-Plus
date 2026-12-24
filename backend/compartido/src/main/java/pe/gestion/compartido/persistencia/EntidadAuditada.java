package pe.gestion.compartido.persistencia;

import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;

import pe.gestion.compartido.seguridad.UsuarioActual;

/** Columnas de auditoría comunes a las tablas de empresa. */
@MappedSuperclass
public abstract class EntidadAuditada {

    @Column(name = "creado_por", updatable = false)
    protected UUID creadoPor;

    @Column(name = "creado_en", updatable = false)
    protected OffsetDateTime creadoEn;

    @Column(name = "modificado_por")
    protected UUID modificadoPor;

    @Column(name = "modificado_en")
    protected OffsetDateTime modificadoEn;

    @PrePersist
    protected void alCrear() {
        creadoEn = OffsetDateTime.now();
        creadoPor = UsuarioActual.id().orElse(null);
        modificadoEn = creadoEn;
        modificadoPor = creadoPor;
    }

    @PreUpdate
    protected void alModificar() {
        modificadoEn = OffsetDateTime.now();
        modificadoPor = UsuarioActual.id().orElse(null);
    }

    public UUID getCreadoPor() { return creadoPor; }
    public OffsetDateTime getCreadoEn() { return creadoEn; }
    public UUID getModificadoPor() { return modificadoPor; }
    public OffsetDateTime getModificadoEn() { return modificadoEn; }
}
