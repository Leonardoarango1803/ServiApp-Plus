package pe.gestion.plataforma.control;

import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Una solicitud hecha con un token de soporte. */
@Entity
@Table(name = "acceso_soporte_registro", schema = "plataforma")
public class AccesoSoporteRegistro {

    @Id
    private UUID id;
    private UUID accesoId;
    private String metodo;
    private String ruta;
    private int estadoHttp;
    private OffsetDateTime fecha = OffsetDateTime.now();

    protected AccesoSoporteRegistro() {}

    public AccesoSoporteRegistro(UUID accesoId, String metodo, String ruta, int estadoHttp) {
        this.id = UUID.randomUUID();
        this.accesoId = accesoId;
        this.metodo = metodo;
        this.ruta = ruta.length() > 300 ? ruta.substring(0, 300) : ruta;
        this.estadoHttp = estadoHttp;
    }

    public UUID getAccesoId() { return accesoId; }
    public String getMetodo() { return metodo; }
    public String getRuta() { return ruta; }
    public int getEstadoHttp() { return estadoHttp; }
    public OffsetDateTime getFecha() { return fecha; }
}
