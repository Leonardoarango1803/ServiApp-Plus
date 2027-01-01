package pe.gestion.compras.datos;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import pe.gestion.compartido.persistencia.EntidadAuditada;

/** Recepción de mercadería: encomienda o entrega directa, desde el envío hasta el visto bueno. */
@Entity
@Table(name = "recepcion")
public class Recepcion extends EntidadAuditada {
    public static final String ENCOMIENDA = "ENCOMIENDA";
    public static final String ENTREGA_DIRECTA = "ENTREGA_DIRECTA";
    public static final String TIENDA = "TIENDA";
    public static final String TERMINAL = "TERMINAL";
    public static final String EN_CAMINO = "EN_CAMINO";
    public static final String EN_TERMINAL = "EN_TERMINAL";
    public static final String RECIBIDA = "RECIBIDA";
    public static final String POR_APROBAR = "POR_APROBAR";
    public static final String APROBADA = "APROBADA";
    public static final String ANULADA = "ANULADA";

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID sedeId;
    private String numero;
    private UUID almacenId;
    private String origen;
    private UUID proveedorId;
    private String agencia;
    private String lugarEntrega;
    private String guia;
    private Integer bultosEnviados;
    private Integer bultosRecibidos;
    private BigDecimal fletePorPagar;
    private LocalDate fecha;

    @Column(name = "llegada_esperada")
    private LocalDate llegadaEsperada;
    private String estado;
    private OffsetDateTime llegadaTerminalEn;
    private OffsetDateTime llegadaTiendaEn;
    private String recibidoPor;
    private UUID conteoTerminadoPor;
    private OffsetDateTime conteoTerminadoEn;
    private UUID aprobadoPor;
    private OffsetDateTime aprobadoEn;
    private UUID movimientoInventarioId;
    private String nota;
    private String motivoAnulacion;
    private UUID anuladoPor;
    private OffsetDateTime anuladoEn;

    public Recepcion() {}

    public boolean vigente() { return !ANULADA.equals(estado); }
    public boolean porLlegar() { return EN_CAMINO.equals(estado) || EN_TERMINAL.equals(estado); }

    public UUID getId() { return id; }
    public UUID getSedeId() { return sedeId; }
    public void setSedeId(UUID sedeId) { this.sedeId = sedeId; }
    public String getNumero() { return numero; }
    public void setNumero(String numero) { this.numero = numero; }
    public UUID getAlmacenId() { return almacenId; }
    public void setAlmacenId(UUID almacenId) { this.almacenId = almacenId; }
    public String getOrigen() { return origen; }
    public void setOrigen(String origen) { this.origen = origen; }
    public UUID getProveedorId() { return proveedorId; }
    public void setProveedorId(UUID proveedorId) { this.proveedorId = proveedorId; }
    public String getAgencia() { return agencia; }
    public void setAgencia(String agencia) { this.agencia = agencia; }
    public String getLugarEntrega() { return lugarEntrega; }
    public void setLugarEntrega(String lugarEntrega) { this.lugarEntrega = lugarEntrega; }
    public String getGuia() { return guia; }
    public void setGuia(String guia) { this.guia = guia; }
    public Integer getBultosEnviados() { return bultosEnviados; }
    public void setBultosEnviados(Integer bultosEnviados) { this.bultosEnviados = bultosEnviados; }
    public Integer getBultosRecibidos() { return bultosRecibidos; }
    public void setBultosRecibidos(Integer bultosRecibidos) { this.bultosRecibidos = bultosRecibidos; }
    public BigDecimal getFletePorPagar() { return fletePorPagar; }
    public void setFletePorPagar(BigDecimal fletePorPagar) { this.fletePorPagar = fletePorPagar; }
    public LocalDate getFecha() { return fecha; }
    public void setFecha(LocalDate fecha) { this.fecha = fecha; }
    public LocalDate getLlegadaEsperada() { return llegadaEsperada; }
    public void setLlegadaEsperada(LocalDate llegadaEsperada) { this.llegadaEsperada = llegadaEsperada; }
    public String getEstado() { return estado; }
    public void setEstado(String estado) { this.estado = estado; }
    public OffsetDateTime getLlegadaTerminalEn() { return llegadaTerminalEn; }
    public void setLlegadaTerminalEn(OffsetDateTime llegadaTerminalEn) { this.llegadaTerminalEn = llegadaTerminalEn; }
    public OffsetDateTime getLlegadaTiendaEn() { return llegadaTiendaEn; }
    public void setLlegadaTiendaEn(OffsetDateTime llegadaTiendaEn) { this.llegadaTiendaEn = llegadaTiendaEn; }
    public String getRecibidoPor() { return recibidoPor; }
    public void setRecibidoPor(String recibidoPor) { this.recibidoPor = recibidoPor; }
    public UUID getConteoTerminadoPor() { return conteoTerminadoPor; }
    public void setConteoTerminadoPor(UUID conteoTerminadoPor) { this.conteoTerminadoPor = conteoTerminadoPor; }
    public OffsetDateTime getConteoTerminadoEn() { return conteoTerminadoEn; }
    public void setConteoTerminadoEn(OffsetDateTime conteoTerminadoEn) { this.conteoTerminadoEn = conteoTerminadoEn; }
    public UUID getAprobadoPor() { return aprobadoPor; }
    public void setAprobadoPor(UUID aprobadoPor) { this.aprobadoPor = aprobadoPor; }
    public OffsetDateTime getAprobadoEn() { return aprobadoEn; }
    public void setAprobadoEn(OffsetDateTime aprobadoEn) { this.aprobadoEn = aprobadoEn; }
    public UUID getMovimientoInventarioId() { return movimientoInventarioId; }
    public void setMovimientoInventarioId(UUID movimientoInventarioId) { this.movimientoInventarioId = movimientoInventarioId; }
    public String getNota() { return nota; }
    public void setNota(String nota) { this.nota = nota; }
    public String getMotivoAnulacion() { return motivoAnulacion; }
    public void setMotivoAnulacion(String motivoAnulacion) { this.motivoAnulacion = motivoAnulacion; }
    public UUID getAnuladoPor() { return anuladoPor; }
    public void setAnuladoPor(UUID anuladoPor) { this.anuladoPor = anuladoPor; }
    public OffsetDateTime getAnuladoEn() { return anuladoEn; }
    public void setAnuladoEn(OffsetDateTime anuladoEn) { this.anuladoEn = anuladoEn; }
}
