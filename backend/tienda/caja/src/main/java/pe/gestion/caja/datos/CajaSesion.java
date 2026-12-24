package pe.gestion.caja.datos;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Turno de una caja: desde la apertura con su fondo hasta el cierre con arqueo. */
@Entity
@Table(name = "caja_sesion")
public class CajaSesion {

    public static final String ABIERTA = "ABIERTA";
    public static final String CERRADA = "CERRADA";

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;
    private UUID cajaId;
    private UUID sedeId;
    private UUID usuarioId;
    private String estado = ABIERTA;
    private LocalDate fecha;
    private OffsetDateTime abiertaEn;
    private OffsetDateTime cerradaEn;
    private UUID cerradaPor;
    private String modoVentas;
    private BigDecimal fondoPropuesto;
    private BigDecimal fondoInicial;
    private BigDecimal diferenciaApertura = BigDecimal.ZERO;
    private BigDecimal esperado;
    private BigDecimal contado;
    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, Integer> desglose;
    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, BigDecimal> declarados;
    private BigDecimal diferencia;
    private String justificacion;
    private BigDecimal ventaSinRegistro;
    private BigDecimal ventasEfectivoCalculadas;
    private BigDecimal guardado;
    private BigDecimal queda;
    private String observaciones;

    protected CajaSesion() {}

    public CajaSesion(UUID cajaId, UUID sedeId, UUID usuarioId, LocalDate fecha, BigDecimal fondoPropuesto,
                      BigDecimal fondoInicial) {
        this.cajaId = cajaId;
        this.sedeId = sedeId;
        this.usuarioId = usuarioId;
        this.fecha = fecha;
        this.abiertaEn = OffsetDateTime.now();
        this.fondoPropuesto = fondoPropuesto;
        this.fondoInicial = fondoInicial;
        this.diferenciaApertura = fondoPropuesto == null ? BigDecimal.ZERO : fondoInicial.subtract(fondoPropuesto);
    }

    public boolean abierta() { return ABIERTA.equals(estado); }

    /** Datos del cierre; los montos ya vienen validados. */
    public record Cierre(UUID usuarioId, String modoVentas, BigDecimal esperado, BigDecimal contado,
                         Map<String, Integer> desglose, Map<String, BigDecimal> declarados, BigDecimal diferencia,
                         String justificacion, BigDecimal ventaSinRegistro, BigDecimal ventasEfectivoCalculadas,
                         BigDecimal guardado, BigDecimal queda, String observaciones) {}

    public void cerrar(Cierre c) {
        this.estado = CERRADA;
        this.cerradaEn = OffsetDateTime.now();
        this.cerradaPor = c.usuarioId();
        this.modoVentas = c.modoVentas();
        this.esperado = c.esperado();
        this.contado = c.contado();
        this.desglose = c.desglose();
        this.declarados = c.declarados();
        this.diferencia = c.diferencia();
        this.justificacion = c.justificacion();
        this.ventaSinRegistro = c.ventaSinRegistro();
        this.ventasEfectivoCalculadas = c.ventasEfectivoCalculadas();
        this.guardado = c.guardado();
        this.queda = c.queda();
        this.observaciones = c.observaciones();
    }

    public UUID getId() { return id; }
    public UUID getCajaId() { return cajaId; }
    public UUID getSedeId() { return sedeId; }
    public UUID getUsuarioId() { return usuarioId; }
    public String getEstado() { return estado; }
    public LocalDate getFecha() { return fecha; }
    public OffsetDateTime getAbiertaEn() { return abiertaEn; }
    public OffsetDateTime getCerradaEn() { return cerradaEn; }
    public UUID getCerradaPor() { return cerradaPor; }
    public String getModoVentas() { return modoVentas; }
    public BigDecimal getFondoPropuesto() { return fondoPropuesto; }
    public BigDecimal getFondoInicial() { return fondoInicial; }
    public BigDecimal getDiferenciaApertura() { return diferenciaApertura; }
    public BigDecimal getEsperado() { return esperado; }
    public BigDecimal getContado() { return contado; }
    public Map<String, Integer> getDesglose() { return desglose; }
    public Map<String, BigDecimal> getDeclarados() { return declarados; }
    public BigDecimal getDiferencia() { return diferencia; }
    public String getJustificacion() { return justificacion; }
    public BigDecimal getVentaSinRegistro() { return ventaSinRegistro; }
    public BigDecimal getVentasEfectivoCalculadas() { return ventasEfectivoCalculadas; }
    public BigDecimal getGuardado() { return guardado; }
    public BigDecimal getQueda() { return queda; }
    public String getObservaciones() { return observaciones; }
}
