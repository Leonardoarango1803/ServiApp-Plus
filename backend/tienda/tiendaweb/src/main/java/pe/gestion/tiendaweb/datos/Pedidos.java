package pe.gestion.tiendaweb.datos;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import pe.gestion.compartido.error.ErrorNegocio;

/** Pedidos web, sus líneas e historial, teléfonos bloqueados y rechazos por abuso. */
public final class Pedidos {

    private Pedidos() {}

    public static final String RECOJO = "RECOJO";
    public static final String DELIVERY = "DELIVERY";

    public static final String AVISO_PENDIENTE = "PENDIENTE";
    public static final String AVISO_ENVIADO = "ENVIADO";
    public static final String AVISO_FALLIDO = "FALLIDO";
    public static final String AVISO_NO_CONFIGURADO = "NO_CONFIGURADO";

    /** Estados del pedido y las transiciones permitidas. */
    /**
     * Estados del pedido y las transiciones permitidas. Con pago en línea el pedido espera el pago
     * ({@code ESPERANDO_PAGO}) y pasa a {@code PAGADO} o {@code EXPIRADO}; un pago aprobado tarde sin stock lo deja
     * {@code PAGADO_SIN_STOCK}. Un pedido pagado sigue el ciclo de uno confirmado.
     */
    public enum Estado {
        PENDIENTE, CONFIRMADO, LISTO, ENTREGADO, CANCELADO, VENCIDO, ESPERANDO_PAGO, PAGADO, EXPIRADO,
        PAGADO_SIN_STOCK;

        private static final Map<Estado, Set<Estado>> SIGUIENTES = Map.ofEntries(
                Map.entry(PENDIENTE, Set.of(CONFIRMADO, CANCELADO, VENCIDO)),
                Map.entry(CONFIRMADO, Set.of(LISTO, ENTREGADO, CANCELADO)),
                Map.entry(LISTO, Set.of(ENTREGADO, CANCELADO)),
                Map.entry(ENTREGADO, Set.of()),
                Map.entry(CANCELADO, Set.of()),
                Map.entry(VENCIDO, Set.of()),
                Map.entry(ESPERANDO_PAGO, Set.of(PAGADO, EXPIRADO, PAGADO_SIN_STOCK)),
                Map.entry(PAGADO, Set.of(LISTO, ENTREGADO, CANCELADO)),
                Map.entry(EXPIRADO, Set.of(PAGADO, PAGADO_SIN_STOCK)),
                Map.entry(PAGADO_SIN_STOCK, Set.of(LISTO, ENTREGADO, CANCELADO)));

        /** Confirmado o pagado, todavía sin entregar: se puede marcar listo, entregar o cancelar. */
        public boolean enCurso() {
            return this == CONFIRMADO || this == LISTO || this == PAGADO || this == PAGADO_SIN_STOCK;
        }

        public boolean puedePasarA(Estado otro) {
            return SIGUIENTES.get(this).contains(otro);
        }

        /** 409 si la transición no está permitida; {@code codigo} es el error que ve el cliente. */
        public void exigirPasoA(Estado otro, String codigo) {
            if (!puedePasarA(otro)) {
                throw new ErrorNegocio(org.springframework.http.HttpStatus.CONFLICT, codigo,
                        "El pedido está " + this + " y no puede pasar a " + otro);
            }
        }
    }

    @Entity(name = "TWPedidoWeb")
    @Table(name = "pedido_web")
    public static class PedidoWeb {
        @Id
        public UUID id = UUID.randomUUID();
        public long numero;
        public String canal;
        public String codigoHash;
        public String estado = Estado.PENDIENTE.name();
        public String modoReserva;
        public boolean conReserva;
        public OffsetDateTime reservaVenceEn;
        public boolean reservaVencida;
        public String clienteNombre;
        public String clienteTelefono;
        public String entregaTipo;
        public UUID sedeId;
        public UUID almacenId;
        public UUID zonaId;
        public String zonaNombre;
        public String direccion;
        public String referencia;
        public String medioPago;
        /** Pagado (o por pagar) en línea: el cobro tiene la referencia del pedido. */
        public boolean pagoEnLinea;
        public UUID cobroId;
        public OffsetDateTime pagadoEn;
        public String nota;
        public BigDecimal subtotal;
        public BigDecimal descuento;
        public UUID cuponId;
        public String cupon;
        public BigDecimal descuentoCupon = BigDecimal.ZERO;
        public boolean cuponReservado;
        public BigDecimal costoEnvio = BigDecimal.ZERO;
        public BigDecimal total;
        public String idempotencia;
        public String contenidoHash;
        public String ipHash;
        public String aviso = AVISO_PENDIENTE;
        public String avisoError;
        public UUID ventaId;
        public String motivoCancelacion;
        public OffsetDateTime registradoEn = OffsetDateTime.now();
        public OffsetDateTime confirmadoEn;
        public OffsetDateTime listoEn;
        public OffsetDateTime entregadoEn;
        public OffsetDateTime canceladoEn;
        public OffsetDateTime vencidoEn;

        public Estado estado() {
            return Estado.valueOf(estado);
        }

        /** {@code WEB-000042}. */
        public String numeroTexto() {
            return texto(numero);
        }
    }

    public static String texto(long numero) {
        return String.format("WEB-%06d", numero);
    }

    /** Número de {@code WEB-000042}, o -1 si no tiene ese formato. */
    public static long numero(String texto) {
        if (texto == null || !texto.matches("(?i)WEB-\\d{1,12}")) return -1;
        return Long.parseLong(texto.substring(4));
    }

    @Entity(name = "TWLinea")
    @Table(name = "pedido_web_linea")
    public static class Linea {
        @Id
        public UUID id = UUID.randomUUID();
        public UUID pedidoId;
        public int orden;
        public UUID productoId;
        public String codigo;
        public String nombre;
        public BigDecimal cantidad;
        public BigDecimal precioBase;
        public BigDecimal precioUnitario;
        public BigDecimal descuento;
        public BigDecimal subtotal;
        public String origen;
        public UUID promocionId;
        public String promocion;
    }

    @Entity(name = "TWEvento")
    @Table(name = "pedido_web_evento")
    public static class Evento {
        @Id
        public UUID id = UUID.randomUUID();
        public UUID pedidoId;
        public String tipo;
        public String detalle;
        public UUID usuarioId;
        public OffsetDateTime fecha = OffsetDateTime.now();

        protected Evento() {}

        public Evento(UUID pedidoId, String tipo, String detalle, UUID usuarioId) {
            this.pedidoId = pedidoId;
            this.tipo = tipo;
            this.detalle = detalle;
            this.usuarioId = usuarioId;
        }
    }

    @Entity(name = "TWTelefonoBloqueado")
    @Table(name = "telefono_bloqueado")
    public static class TelefonoBloqueado {
        @Id
        public String telefono;
        public String motivo;
        public UUID creadoPor;
        public OffsetDateTime creadoEn = OffsetDateTime.now();
    }

    @Entity(name = "TWRechazo")
    @Table(name = "tienda_web_rechazo")
    public static class Rechazo {
        @Id
        public UUID id = UUID.randomUUID();
        public String motivo;
        public String telefono;
        public OffsetDateTime fecha = OffsetDateTime.now();

        protected Rechazo() {}

        public Rechazo(String motivo, String telefono) {
            this.motivo = motivo;
            this.telefono = telefono;
        }
    }
}
