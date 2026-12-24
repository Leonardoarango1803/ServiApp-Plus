package pe.gestion.tiendaweb.datos;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Configuración de la tienda web de la empresa y lo que publica. Entidades simples de datos. */
public final class Tienda {

    private Tienda() {}

    public static final String WHATSAPP = "WHATSAPP";
    public static final String WEB = "WEB";

    public static final String SIN_RESERVA = "SIN_RESERVA";
    public static final String AL_CONFIRMAR = "AL_CONFIRMAR";
    public static final String AL_PEDIR = "AL_PEDIR";

    public static final String SOLO_ESTADO = "SOLO_ESTADO";
    public static final String POCAS_UNIDADES = "POCAS_UNIDADES";
    public static final String CANTIDAD = "CANTIDAD";

    /** Fila única con los datos, canales, apariencia, reservas y topes. */
    @Entity(name = "TWTiendaWeb")
    @Table(name = "tienda_web")
    public static class TiendaWeb {
        @Id
        public short id = 1;
        public String slug;
        public String nombre;
        public String descripcion;
        public String whatsapp;
        public String horario;
        public String bienvenida;
        @JdbcTypeCode(SqlTypes.JSON)
        public List<String> mediosPago = new ArrayList<>();
        @JdbcTypeCode(SqlTypes.JSON)
        public List<String> canales = new ArrayList<>(List.of(WHATSAPP));
        public String color;
        public String logoRuta;
        public String logoTipo;
        public String logoSha256;
        public String modoReserva = AL_CONFIRMAR;
        public int horasConfirmar = 24;
        public int horasReserva = 48;
        public String modoDisponibilidad = POCAS_UNIDADES;
        public int umbral = 3;
        public int cantidadMaxima = 10;
        public int maxPendientes = 50;
        public int pedidosTelefonoDia = 5;
        public int pendientesTelefono = 2;
        public boolean publicada;
        /** Mostrar en la tienda pública las unidades restantes del cupo de las ofertas. */
        public boolean mostrarCupo;
        /** Ofrece el pago en línea en el canal WEB, con el tiempo para pagar en minutos (10 a 60). */
        public boolean pagoEnLinea;
        public int minutosPago = 30;
        public UUID modificadoPor;
        public OffsetDateTime modificadoEn;
    }

    @Entity(name = "TWBanner")
    @Table(name = "tienda_web_banner")
    public static class Banner {
        @Id
        public UUID id = UUID.randomUUID();
        public String imagenRuta;
        public String imagenTipo;
        public String sha256;
        public String titulo;
        public UUID categoriaId;
        public UUID modeloId;
        public int orden;
        public LocalDate desde;
        public LocalDate hasta;

        public boolean vigente(LocalDate hoy) {
            return (desde == null || !hoy.isBefore(desde)) && (hasta == null || !hoy.isAfter(hasta));
        }
    }

    /** Sede habilitada para recojo y el almacén del que salen sus pedidos. */
    @Entity(name = "TWRecojo")
    @Table(name = "tienda_web_recojo")
    public static class Recojo {
        @Id
        public UUID sedeId;
        public UUID almacenId;

        protected Recojo() {}

        public Recojo(UUID sedeId, UUID almacenId) {
            this.sedeId = sedeId;
            this.almacenId = almacenId;
        }
    }

    @Entity(name = "TWZona")
    @Table(name = "tienda_web_zona")
    public static class Zona {
        @Id
        public UUID id = UUID.randomUUID();
        public String nombre;
        public BigDecimal costoEnvio;
        public BigDecimal minimo;
        public UUID sedeId;
        public UUID almacenId;
        public boolean activo = true;
    }

    /** Producto suelto publicado, o variante excluida de un modelo publicado ({@code excluido}). */
    @Entity(name = "TWProductoPublicado")
    @Table(name = "tienda_web_producto")
    public static class ProductoPublicado {
        @Id
        public UUID productoId;
        public String descripcion;
        public int orden;
        public boolean destacado;
        public boolean excluido;

        protected ProductoPublicado() {}

        public ProductoPublicado(UUID productoId) {
            this.productoId = productoId;
        }
    }

    /** Modelo publicado: publica sus variantes activas, incluidas las que se generen después. */
    @Entity(name = "TWModeloPublicado")
    @Table(name = "tienda_web_modelo")
    public static class ModeloPublicado {
        @Id
        public UUID modeloId;
        public String descripcion;
        public int orden;
        public boolean destacado;

        protected ModeloPublicado() {}

        public ModeloPublicado(UUID modeloId) {
            this.modeloId = modeloId;
        }
    }
}
