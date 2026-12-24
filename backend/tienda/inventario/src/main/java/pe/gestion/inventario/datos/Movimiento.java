package pe.gestion.inventario.datos;

import java.time.LocalDate;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import pe.gestion.compartido.persistencia.EntidadAuditada;

@Entity
@Table(name = "movimiento")
public class Movimiento extends EntidadAuditada {

    public static final String INGRESO = "INGRESO";
    public static final String SALIDA = "SALIDA";
    public static final String TRANSFERENCIA = "TRANSFERENCIA";
    public static final String AJUSTE = "AJUSTE";
    public static final String REVERSION = "REVERSION";

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private String tipo;
    private String motivo;
    private LocalDate fecha;
    private String documentoRef;
    private String observacion;
    @Column(name = "revierte_a")
    private UUID revierteA;
    private boolean revertido;
    private String idempotencia;

    protected Movimiento() {}

    public Movimiento(String tipo, String motivo, LocalDate fecha, String documentoRef, String observacion,
                      String idempotencia) {
        this.tipo = tipo;
        this.motivo = motivo;
        this.fecha = fecha;
        this.documentoRef = documentoRef;
        this.observacion = observacion;
        this.idempotencia = idempotencia;
    }

    public UUID getId() { return id; }
    public String getTipo() { return tipo; }
    public String getMotivo() { return motivo; }
    public LocalDate getFecha() { return fecha; }
    public String getDocumentoRef() { return documentoRef; }
    public String getObservacion() { return observacion; }
    public UUID getRevierteA() { return revierteA; }
    public void setRevierteA(UUID revierteA) { this.revierteA = revierteA; }
    public boolean isRevertido() { return revertido; }
    public void marcarRevertido() { this.revertido = true; }
    public String getIdempotencia() { return idempotencia; }
}
