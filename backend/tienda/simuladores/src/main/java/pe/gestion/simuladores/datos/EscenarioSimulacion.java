package pe.gestion.simuladores.datos;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import pe.gestion.compartido.persistencia.EntidadAuditada;

/** Una simulación guardada: los datos de entrada y el resultado tal como se calcularon. */
@Entity
@Table(name = "escenario_simulacion")
public class EscenarioSimulacion extends EntidadAuditada {

    public static final String PROMOCION = "PROMOCION";
    public static final String PRECIO = "PRECIO";
    public static final String CAMPANA = "CAMPANA";

    @Id
    private UUID id;
    private String nombre;
    private String tipo;
    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, Object> datos;
    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, Object> resultado;
    private UUID promocionId;
    private LocalDate desdePrecio;
    private UUID campanaId;
    /** Sedes con cuyas ventas se calculó; nulo = todas las de la empresa. */
    @JdbcTypeCode(SqlTypes.JSON)
    private List<UUID> sedes;

    protected EscenarioSimulacion() {}

    public EscenarioSimulacion(String nombre, String tipo, Map<String, Object> datos, Map<String, Object> resultado,
                               LocalDate desdePrecio) {
        this.id = UUID.randomUUID();
        this.nombre = nombre;
        this.tipo = tipo;
        this.datos = datos;
        this.resultado = resultado;
        this.desdePrecio = desdePrecio;
    }

    public UUID getId() { return id; }
    public String getNombre() { return nombre; }
    public String getTipo() { return tipo; }
    public Map<String, Object> getDatos() { return datos; }
    public Map<String, Object> getResultado() { return resultado; }
    public UUID getPromocionId() { return promocionId; }
    public void setPromocionId(UUID promocionId) { this.promocionId = promocionId; }
    public UUID getCampanaId() { return campanaId; }
    public void setCampanaId(UUID campanaId) { this.campanaId = campanaId; }
    public List<UUID> getSedes() { return sedes; }
    public void setSedes(List<UUID> sedes) { this.sedes = sedes; }
    public LocalDate getDesdePrecio() { return desdePrecio; }
}
