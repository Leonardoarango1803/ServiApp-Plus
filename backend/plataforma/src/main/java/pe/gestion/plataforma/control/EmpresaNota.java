package pe.gestion.plataforma.control;

import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Nota interna de los operadores sobre una empresa. */
@Entity
@Table(name = "empresa_nota", schema = "plataforma")
public class EmpresaNota {

    @Id
    private UUID id;
    private UUID empresaId;
    private String texto;
    private UUID autorId;
    private OffsetDateTime creadoEn = OffsetDateTime.now();

    protected EmpresaNota() {}

    public EmpresaNota(UUID empresaId, String texto, UUID autorId) {
        this.id = UUID.randomUUID();
        this.empresaId = empresaId;
        this.texto = texto;
        this.autorId = autorId;
    }

    public UUID getId() { return id; }
    public UUID getEmpresaId() { return empresaId; }
    public String getTexto() { return texto; }
    public UUID getAutorId() { return autorId; }
    public OffsetDateTime getCreadoEn() { return creadoEn; }
}
