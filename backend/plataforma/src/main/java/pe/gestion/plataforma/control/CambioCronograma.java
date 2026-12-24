package pe.gestion.plataforma.control;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Historial de una fecha del cronograma tributario que se reemplazó (prórrogas y correcciones). */
@Entity
@Table(name = "cronograma_tributario_cambio", schema = "plataforma")
public class CambioCronograma {

    @Id
    private UUID id = UUID.randomUUID();
    private String tipo;
    private String periodo;
    private String grupo;
    private LocalDate vencimientoAnterior;
    private LocalDate vencimientoNuevo;
    private UUID registradoPor;
    private OffsetDateTime registradoEn = OffsetDateTime.now();

    protected CambioCronograma() {}

    public CambioCronograma(VencimientoTributario v, LocalDate nuevo, UUID usuario) {
        this.tipo = v.getTipo();
        this.periodo = v.getPeriodo();
        this.grupo = v.getGrupo();
        this.vencimientoAnterior = v.getVencimiento();
        this.vencimientoNuevo = nuevo;
        this.registradoPor = usuario;
    }

    public String getTipo() { return tipo; }
    public String getPeriodo() { return periodo; }
    public String getGrupo() { return grupo; }
    public LocalDate getVencimientoAnterior() { return vencimientoAnterior; }
    public LocalDate getVencimientoNuevo() { return vencimientoNuevo; }
    public UUID getRegistradoPor() { return registradoPor; }
    public OffsetDateTime getRegistradoEn() { return registradoEn; }
}
