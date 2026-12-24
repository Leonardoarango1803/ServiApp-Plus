package pe.gestion.notificaciones.datos;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Registro de un resumen diario por usuario, canal y día. */
@Entity
@Table(name = "envio_notificacion")
public class EnvioNotificacion {

    @Id
    private UUID id = UUID.randomUUID();
    private UUID usuarioId;
    private String canal;
    private LocalDate fecha;
    private String estado;
    private int intentos;
    private String motivo;
    private String destino;
    private int vencidos;
    private int porVencer;
    private OffsetDateTime registradoEn = OffsetDateTime.now();
    private OffsetDateTime actualizadoEn = OffsetDateTime.now();

    public UUID getId() { return id; }
    public UUID getUsuarioId() { return usuarioId; }
    public void setUsuarioId(UUID usuarioId) { this.usuarioId = usuarioId; }
    public String getCanal() { return canal; }
    public void setCanal(String canal) { this.canal = canal; }
    public LocalDate getFecha() { return fecha; }
    public void setFecha(LocalDate fecha) { this.fecha = fecha; }
    public String getEstado() { return estado; }
    public void setEstado(String estado) { this.estado = estado; }
    public int getIntentos() { return intentos; }
    public void setIntentos(int intentos) { this.intentos = intentos; }
    public String getMotivo() { return motivo; }
    public void setMotivo(String motivo) { this.motivo = motivo; }
    public String getDestino() { return destino; }
    public void setDestino(String destino) { this.destino = destino; }
    public int getVencidos() { return vencidos; }
    public void setVencidos(int vencidos) { this.vencidos = vencidos; }
    public int getPorVencer() { return porVencer; }
    public void setPorVencer(int porVencer) { this.porVencer = porVencer; }
    public OffsetDateTime getRegistradoEn() { return registradoEn; }
    public void setRegistradoEn(OffsetDateTime registradoEn) { this.registradoEn = registradoEn; }
    public OffsetDateTime getActualizadoEn() { return actualizadoEn; }
    public void setActualizadoEn(OffsetDateTime actualizadoEn) { this.actualizadoEn = actualizadoEn; }
}
