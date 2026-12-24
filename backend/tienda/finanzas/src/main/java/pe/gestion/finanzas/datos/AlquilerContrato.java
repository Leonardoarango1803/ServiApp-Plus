package pe.gestion.finanzas.datos;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import pe.gestion.compartido.persistencia.EntidadAuditada;

/** Contrato de alquiler COBRADO (la tienda alquila un espacio) o PAGADO (la tienda alquila un local). */
@Entity
@Table(name = "alquiler_contrato")
public class AlquilerContrato extends EntidadAuditada {
    public static final String COBRADO = "COBRADO";
    public static final String PAGADO = "PAGADO";
    public static final String VIGENTE = "VIGENTE";
    public static final String FINALIZADO = "FINALIZADO";
    public static final String ANULADO = "ANULADO";
    public static final String SIN_GARANTIA = "SIN_GARANTIA";
    public static final String PENDIENTE = "PENDIENTE";
    public static final String RECIBIDA = "RECIBIDA";
    public static final String ENTREGADA = "ENTREGADA";
    public static final String LIQUIDADA = "LIQUIDADA";
    public static final String MORA_FIJA = "FIJA";
    public static final String MORA_POR_DIA = "POR_DIA";

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private String numero;
    private String direccion;
    private String contraparte;
    private String documento;
    private String telefono;
    private String espacio;
    private UUID sedeId;
    private LocalDate inicio;
    private LocalDate fin;
    private int diaPago;
    private BigDecimal renta;
    private UUID contratoLocalId;
    private BigDecimal garantia;
    private String garantiaEstado = SIN_GARANTIA;
    private String moraTipo;
    private BigDecimal moraMonto;
    private int moraGracia;
    private String estado;
    private String nota;
    private String motivoAnulacion;
    private String idempotencia;

    public AlquilerContrato() {}

    public boolean cobrado() { return COBRADO.equals(direccion); }
    public boolean vigente() { return VIGENTE.equals(estado); }
    public boolean anulado() { return ANULADO.equals(estado); }
    /** La garantía está en poder de una de las partes y falta liquidarla. */
    public boolean garantiaVigente() { return RECIBIDA.equals(garantiaEstado) || ENTREGADA.equals(garantiaEstado); }

    public UUID getId() { return id; }
    public String getNumero() { return numero; }
    public void setNumero(String numero) { this.numero = numero; }
    public String getDireccion() { return direccion; }
    public void setDireccion(String direccion) { this.direccion = direccion; }
    public String getContraparte() { return contraparte; }
    public void setContraparte(String contraparte) { this.contraparte = contraparte; }
    public String getDocumento() { return documento; }
    public void setDocumento(String documento) { this.documento = documento; }
    public String getTelefono() { return telefono; }
    public void setTelefono(String telefono) { this.telefono = telefono; }
    public String getEspacio() { return espacio; }
    public void setEspacio(String espacio) { this.espacio = espacio; }
    public UUID getSedeId() { return sedeId; }
    public void setSedeId(UUID sedeId) { this.sedeId = sedeId; }
    public LocalDate getInicio() { return inicio; }
    public void setInicio(LocalDate inicio) { this.inicio = inicio; }
    public LocalDate getFin() { return fin; }
    public void setFin(LocalDate fin) { this.fin = fin; }
    public int getDiaPago() { return diaPago; }
    public void setDiaPago(int diaPago) { this.diaPago = diaPago; }
    public BigDecimal getRenta() { return renta; }
    public void setRenta(BigDecimal renta) { this.renta = renta; }
    public UUID getContratoLocalId() { return contratoLocalId; }
    public void setContratoLocalId(UUID contratoLocalId) { this.contratoLocalId = contratoLocalId; }
    public BigDecimal getGarantia() { return garantia; }
    public void setGarantia(BigDecimal garantia) { this.garantia = garantia; }
    public String getGarantiaEstado() { return garantiaEstado; }
    public void setGarantiaEstado(String garantiaEstado) { this.garantiaEstado = garantiaEstado; }
    public String getMoraTipo() { return moraTipo; }
    public void setMoraTipo(String moraTipo) { this.moraTipo = moraTipo; }
    public BigDecimal getMoraMonto() { return moraMonto; }
    public void setMoraMonto(BigDecimal moraMonto) { this.moraMonto = moraMonto; }
    public int getMoraGracia() { return moraGracia; }
    public void setMoraGracia(int moraGracia) { this.moraGracia = moraGracia; }
    public String getEstado() { return estado; }
    public void setEstado(String estado) { this.estado = estado; }
    public String getNota() { return nota; }
    public void setNota(String nota) { this.nota = nota; }
    public String getMotivoAnulacion() { return motivoAnulacion; }
    public void setMotivoAnulacion(String motivoAnulacion) { this.motivoAnulacion = motivoAnulacion; }
    public String getIdempotencia() { return idempotencia; }
    public void setIdempotencia(String idempotencia) { this.idempotencia = idempotencia; }
}
