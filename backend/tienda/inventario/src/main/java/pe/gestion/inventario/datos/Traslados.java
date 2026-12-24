package pe.gestion.inventario.datos;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Entidades de traslados entre sedes y de solicitudes de mercadería; campos públicos, sin lógica. */
public final class Traslados {

    private Traslados() {}

    public static final String EN_TRANSITO = "EN_TRANSITO";
    public static final String RECIBIDO = "RECIBIDO";
    public static final String RECIBIDO_CON_DIFERENCIAS = "RECIBIDO_CON_DIFERENCIAS";
    public static final String ANULADO = "ANULADO";

    public static final String PENDIENTE = "PENDIENTE";
    public static final String ATENDIDA = "ATENDIDA";
    public static final String RECHAZADA = "RECHAZADA";
    public static final String CANCELADA = "CANCELADA";

    /** Motivos de los movimientos de un traslado. */
    public static final String MOTIVO_ENVIO = "TRASLADO_ENVIO";
    public static final String MOTIVO_RECEPCION = "TRASLADO_RECEPCION";
    public static final String MOTIVO_ANULACION = "TRASLADO_ANULACION";

    @Entity(name = "Traslado")
    @Table(name = "traslado")
    public static class Traslado {
        @Id
        public UUID id = UUID.randomUUID();
        public String numero;
        public UUID sedeOrigenId;
        public UUID almacenOrigenId;
        public UUID ubicacionOrigenId;
        public UUID sedeDestinoId;
        public UUID almacenDestinoId;
        public String estado = EN_TRANSITO;
        public String observacion;
        public String motivoAnulacion;
        public UUID solicitudId;
        public UUID movimientoEnvioId;
        public UUID movimientoRecepcionId;
        public UUID movimientoAnulacionId;
        public LocalDate fechaDespacho;
        public UUID despachadoPor;
        public OffsetDateTime despachadoEn = OffsetDateTime.now();
        public LocalDate fechaRecepcion;
        public UUID recibidoPor;
        public OffsetDateTime recibidoEn;
        public UUID anuladoPor;
        public OffsetDateTime anuladoEn;

        public boolean enTransito() { return EN_TRANSITO.equals(estado); }
    }

    @Entity(name = "TrasladoLinea")
    @Table(name = "traslado_linea")
    public static class Linea {
        @Id
        public UUID id = UUID.randomUUID();
        public UUID trasladoId;
        public int orden;
        public UUID productoId;
        public BigDecimal cantidadEnviada;
        public BigDecimal cantidadRecibida;
        public BigDecimal costoUnitario;
        public String motivoDiferencia;

        /** Lo que no llegó; cero si aún no se recibe. */
        public BigDecimal diferencia() {
            return cantidadRecibida == null ? BigDecimal.ZERO : cantidadEnviada.subtract(cantidadRecibida);
        }
    }

    @Entity(name = "SolicitudTraslado")
    @Table(name = "solicitud_traslado")
    public static class Solicitud {
        @Id
        public UUID id = UUID.randomUUID();
        public UUID sedeSolicitanteId;
        public UUID sedeOrigenId;
        public String estado = PENDIENTE;
        public String observacion;
        public String motivoRechazo;
        public UUID trasladoId;
        public UUID creadoPor;
        public OffsetDateTime creadoEn = OffsetDateTime.now();
        public UUID resueltoPor;
        public OffsetDateTime resueltoEn;
    }

    @Entity(name = "SolicitudTrasladoLinea")
    @Table(name = "solicitud_traslado_linea")
    public static class SolicitudLinea {
        @Id
        public UUID id = UUID.randomUUID();
        public UUID solicitudId;
        public int orden;
        public UUID productoId;
        public BigDecimal cantidad;
    }
}
