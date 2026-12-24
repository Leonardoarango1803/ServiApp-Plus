package pe.gestion.plataforma.control;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Fecha de vencimiento del cronograma de SUNAT para un tipo, período y grupo (último dígito del RUC o BC). */
@Entity
@Table(name = "cronograma_tributario", schema = "plataforma")
public class VencimientoTributario {

    @Id
    private UUID id = UUID.randomUUID();
    private String tipo;
    private String periodo;
    private String grupo;
    private LocalDate vencimiento;
    private UUID registradoPor;
    private OffsetDateTime registradoEn = OffsetDateTime.now();

    protected VencimientoTributario() {}

    public VencimientoTributario(String tipo, String periodo, String grupo, LocalDate vencimiento, UUID registradoPor) {
        this.tipo = tipo;
        this.periodo = periodo;
        this.grupo = grupo;
        this.vencimiento = vencimiento;
        this.registradoPor = registradoPor;
    }

    public void cambiar(LocalDate nuevo, UUID usuario) {
        this.vencimiento = nuevo;
        this.registradoPor = usuario;
        this.registradoEn = OffsetDateTime.now();
    }

    public UUID getId() { return id; }
    public String getTipo() { return tipo; }
    public String getPeriodo() { return periodo; }
    public String getGrupo() { return grupo; }
    public LocalDate getVencimiento() { return vencimiento; }
    public UUID getRegistradoPor() { return registradoPor; }
    public OffsetDateTime getRegistradoEn() { return registradoEn; }
}
