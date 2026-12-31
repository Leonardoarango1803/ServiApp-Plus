package pe.gestion.pagos.datos;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/** Cuentas de pasarela del negocio, cobros en línea con su historial y reembolsos. */
public final class Pagos {

    private Pagos() {}

    public static final String PRUEBA = "PRUEBA";
    public static final String PRODUCCION = "PRODUCCION";

    @Entity(name = "PGCuentaPasarela")
    @Table(name = "cuenta_pasarela")
    public static class CuentaPasarela {
        @Id
        public UUID id = UUID.randomUUID();
        public String pasarela;
        public String modelo;
        public String modo;
        /** JSON de las credenciales cifrado; nulo al eliminar la cuenta. */
        public String credenciales;
        @JdbcTypeCode(SqlTypes.JSON)
        public Map<String, String> mascara = new LinkedHashMap<>();
        @JdbcTypeCode(SqlTypes.JSON)
        public List<String> medios = new ArrayList<>();
        public boolean activa;
        public OffsetDateTime verificadaEn;
        public OffsetDateTime pruebaVerificadaEn;
        public String verificacionError;
        public String token;
        public boolean eliminada;
        public UUID creadoPor;
        public OffsetDateTime creadoEn = OffsetDateTime.now();
        public OffsetDateTime modificadoEn;
        @Version
        public long version;
    }

    @Entity(name = "PGCobro")
    @Table(name = "cobro_en_linea")
    public static class Cobro {
        @Id
        public UUID id = UUID.randomUUID();
        public String pedidoRef;
        public String descripcion;
        public UUID cuentaId;
        public String pasarela;
        public String modo;
        public BigDecimal monto;
        public String moneda = "PEN";
        public String estado;
        public String idExterno;
        public String urlPago;
        public OffsetDateTime venceEn;
        public BigDecimal comision;
        public BigDecimal neto;
        public String medio;
        public BigDecimal reembolsado = BigDecimal.ZERO;
        public BigDecimal montoInformado;
        public String monedaInformada;
        public OffsetDateTime aprobadoEn;
        public OffsetDateTime creadoEn = OffsetDateTime.now();
        public OffsetDateTime actualizadoEn = OffsetDateTime.now();
        @Version
        public long version;
    }

    @Entity(name = "PGCobroEvento")
    @Table(name = "cobro_en_linea_evento")
    public static class CobroEvento {
        @Id
        public UUID id = UUID.randomUUID();
        public UUID cobroId;
        public String origen;
        public String estado;
        public String anterior;
        public String idExterno;
        public String detalle;
        public OffsetDateTime recibidoEn = OffsetDateTime.now();

        public CobroEvento() {}

        public CobroEvento(UUID cobroId, String origen, String estado, String anterior, String idExterno,
                           String detalle) {
            this.cobroId = cobroId;
            this.origen = origen;
            this.estado = estado;
            this.anterior = anterior;
            this.idExterno = idExterno;
            this.detalle = detalle == null || detalle.length() <= 300 ? detalle : detalle.substring(0, 300);
        }
    }

    @Entity(name = "PGReembolso")
    @Table(name = "reembolso_en_linea")
    public static class Reembolso {
        public static final String PASARELA = "PASARELA";
        public static final String MANUAL = "MANUAL";
        public static final String PENDIENTE = "PENDIENTE";
        public static final String EXITOSO = "EXITOSO";
        public static final String RECHAZADO = "RECHAZADO";

        @Id
        public UUID id = UUID.randomUUID();
        public UUID cobroId;
        public BigDecimal monto;
        public String motivo;
        public String tipo;
        public String referencia;
        public String resultado;
        public String error;
        public UUID usuarioId;
        public OffsetDateTime registradoEn = OffsetDateTime.now();
        public OffsetDateTime resueltoEn;
        /** Quién lo cerró a mano; nulo si lo cerró la respuesta de la pasarela. */
        public UUID resueltoPor;
    }
}
