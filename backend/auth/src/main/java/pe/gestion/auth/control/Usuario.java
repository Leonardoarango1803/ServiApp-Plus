package pe.gestion.auth.control;

import java.time.OffsetDateTime;
import java.util.UUID;

import org.hibernate.annotations.DynamicUpdate;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Guarda solo las columnas que cambian: así una lectura vieja no restaura las demás. */
@Entity
@DynamicUpdate
@Table(name = "usuario", schema = "auth")
public class Usuario {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private String correo;
    private String nombre;
    private String hashClave;
    private boolean activo = true;
    private boolean operador;
    private String rolOperador;
    private boolean correoVerificado;
    private int intentosFallidos;
    private OffsetDateTime bloqueadoHasta;
    private OffsetDateTime creadoEn = OffsetDateTime.now();

    protected Usuario() {}

    public Usuario(String correo, String nombre, String hashClave) {
        this.correo = correo.trim().toLowerCase();
        this.nombre = nombre;
        this.hashClave = hashClave;
    }

    public boolean bloqueado(OffsetDateTime ahora) {
        return bloqueadoHasta != null && bloqueadoHasta.isAfter(ahora);
    }

    public void registrarFallo(int maxIntentos, OffsetDateTime hasta) {
        intentosFallidos++;
        if (intentosFallidos >= maxIntentos) {
            bloqueadoHasta = hasta;
            intentosFallidos = 0;
        }
    }

    public void registrarExito() {
        intentosFallidos = 0;
        bloqueadoHasta = null;
    }

    public UUID getId() { return id; }
    public String getCorreo() { return correo; }
    public String getNombre() { return nombre; }
    public String getHashClave() { return hashClave; }
    public boolean isActivo() { return activo; }
    public boolean isOperador() { return operador; }
    public void setOperador(boolean operador) { this.operador = operador; }
    public String getRolOperador() { return rolOperador; }
    public void setRolOperador(String rolOperador) { this.rolOperador = rolOperador; }
    public void setNombre(String nombre) { this.nombre = nombre; }
    public int getIntentosFallidos() { return intentosFallidos; }
    public OffsetDateTime getBloqueadoHasta() { return bloqueadoHasta; }
    public boolean isCorreoVerificado() { return correoVerificado; }

    /** Clave elegida por el dueño del correo al aceptar una invitación: verifica el correo y quita el bloqueo. */
    public void establecerClaveVerificada(String hashClave) {
        this.hashClave = hashClave;
        this.correoVerificado = true;
        registrarExito();
    }
}
