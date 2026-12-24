package pe.gestion.compras.datos;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import pe.gestion.compartido.persistencia.EntidadAuditada;

/** Lista de faltantes abierta de una sede (estado ABIERTA) o pedido enviado al dueño o a un proveedor. */
@Entity
@Table(name = "pedido_compra")
public class PedidoCompra extends EntidadAuditada {
    public static final String ABIERTA = "ABIERTA";
    public static final String ENVIADO = "ENVIADO";
    public static final String EN_COMPRA = "EN_COMPRA";
    public static final String CERRADO = "CERRADO";
    public static final String ANULADO = "ANULADO";
    public static final String DUENO = "DUENO";
    public static final String PROVEEDOR = "PROVEEDOR";

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID sedeId;
    private String numero;
    private String estado;
    private String destino;
    private UUID proveedorId;
    private LocalDate fecha;
    private UUID enviadoPor;
    private OffsetDateTime enviadoEn;
    private UUID cerradoPor;
    private OffsetDateTime cerradoEn;
    private String motivoAnulacion;
    private UUID anuladoPor;
    private OffsetDateTime anuladoEn;

    public PedidoCompra() {}

    public boolean abierta() { return ABIERTA.equals(estado); }
    public boolean enCurso() { return ENVIADO.equals(estado) || EN_COMPRA.equals(estado); }

    public UUID getId() { return id; }
    public UUID getSedeId() { return sedeId; }
    public void setSedeId(UUID sedeId) { this.sedeId = sedeId; }
    public String getNumero() { return numero; }
    public void setNumero(String numero) { this.numero = numero; }
    public String getEstado() { return estado; }
    public void setEstado(String estado) { this.estado = estado; }
    public String getDestino() { return destino; }
    public void setDestino(String destino) { this.destino = destino; }
    public UUID getProveedorId() { return proveedorId; }
    public void setProveedorId(UUID proveedorId) { this.proveedorId = proveedorId; }
    public LocalDate getFecha() { return fecha; }
    public void setFecha(LocalDate fecha) { this.fecha = fecha; }
    public UUID getEnviadoPor() { return enviadoPor; }
    public void setEnviadoPor(UUID enviadoPor) { this.enviadoPor = enviadoPor; }
    public OffsetDateTime getEnviadoEn() { return enviadoEn; }
    public void setEnviadoEn(OffsetDateTime enviadoEn) { this.enviadoEn = enviadoEn; }
    public UUID getCerradoPor() { return cerradoPor; }
    public void setCerradoPor(UUID cerradoPor) { this.cerradoPor = cerradoPor; }
    public OffsetDateTime getCerradoEn() { return cerradoEn; }
    public void setCerradoEn(OffsetDateTime cerradoEn) { this.cerradoEn = cerradoEn; }
    public String getMotivoAnulacion() { return motivoAnulacion; }
    public void setMotivoAnulacion(String motivoAnulacion) { this.motivoAnulacion = motivoAnulacion; }
    public UUID getAnuladoPor() { return anuladoPor; }
    public void setAnuladoPor(UUID anuladoPor) { this.anuladoPor = anuladoPor; }
    public OffsetDateTime getAnuladoEn() { return anuladoEn; }
    public void setAnuladoEn(OffsetDateTime anuladoEn) { this.anuladoEn = anuladoEn; }
}
