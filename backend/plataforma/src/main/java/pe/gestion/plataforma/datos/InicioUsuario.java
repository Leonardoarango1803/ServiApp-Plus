package pe.gestion.plataforma.datos;

import java.time.OffsetDateTime;
import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Inicio que una persona personalizó. Es una preferencia suya: no se audita. */
@Entity
@Table(name = "inicio_usuario")
public class InicioUsuario {

    @Id
    private UUID usuarioId;
    @JdbcTypeCode(SqlTypes.JSON)
    private ContenidoInicio contenido;
    private OffsetDateTime modificadoEn;

    protected InicioUsuario() {}

    public UUID getUsuarioId() { return usuarioId; }
    public ContenidoInicio getContenido() { return contenido; }
    public OffsetDateTime getModificadoEn() { return modificadoEn; }
}
