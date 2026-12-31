package pe.gestion.plataforma.datos;

import java.time.OffsetDateTime;
import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Inicio que armó la empresa para un rol. Se borra con el rol. */
@Entity
@Table(name = "inicio_rol")
public class InicioRol {

    @Id
    private UUID rolId;
    @JdbcTypeCode(SqlTypes.JSON)
    private ContenidoInicio contenido;
    private UUID modificadoPor;
    private OffsetDateTime modificadoEn;

    protected InicioRol() {}

    public UUID getRolId() { return rolId; }
    public ContenidoInicio getContenido() { return contenido; }
    public UUID getModificadoPor() { return modificadoPor; }
    public OffsetDateTime getModificadoEn() { return modificadoEn; }
}
