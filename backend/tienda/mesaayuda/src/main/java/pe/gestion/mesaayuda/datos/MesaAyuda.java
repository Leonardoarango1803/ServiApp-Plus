package pe.gestion.mesaayuda.datos;

import java.io.Serializable;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import org.hibernate.annotations.Generated;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/** Canales, contactos, conversaciones con mensajes y adjuntos, configuración y tickets de la mesa de ayuda. */
public final class MesaAyuda {

    private MesaAyuda() {}

    // ---------- Constantes ----------

    public static final String WHATSAPP = "WHATSAPP";
    public static final String CHAT_WEB = "CHAT_WEB";

    public static final String ABIERTA = "ABIERTA";
    public static final String PENDIENTE = "PENDIENTE";
    public static final String RESUELTA = "RESUELTA";

    public static final String ENTRANTE = "ENTRANTE";
    public static final String SALIENTE = "SALIENTE";
    public static final String NOTA = "NOTA";

    /** Estados de un mensaje saliente, en su orden de avance (FALLIDO aparte). */
    public static final String M_PENDIENTE = "PENDIENTE";
    public static final String M_ENVIADO = "ENVIADO";
    public static final String M_ENTREGADO = "ENTREGADO";
    public static final String M_LEIDO = "LEIDO";
    public static final String M_FALLIDO = "FALLIDO";

    public static final String TEXTO = "TEXTO";
    public static final String IMAGEN = "IMAGEN";
    public static final String AUDIO = "AUDIO";
    public static final String DOCUMENTO = "DOCUMENTO";
    public static final String UBICACION = "UBICACION";
    public static final String CONTACTO = "CONTACTO";
    public static final String PLANTILLA = "PLANTILLA";
    public static final String OTRO = "OTRO";

    public static final String A_PENDIENTE = "PENDIENTE";
    public static final String A_DESCARGADO = "DESCARGADO";
    public static final String A_FALLIDO = "FALLIDO";
    public static final String A_BORRADO = "BORRADO";

    /** Orden de avance de un estado de mensaje saliente; FALLIDO gana sobre PENDIENTE y ENVIADO. */
    public static int orden(String estado) {
        if (estado == null) return -1;
        return switch (estado) {
            case M_PENDIENTE -> 0;
            case M_ENVIADO -> 1;
            case M_FALLIDO -> 2;
            case M_ENTREGADO -> 3;
            case M_LEIDO -> 4;
            default -> -1;
        };
    }

    // ---------- Canales y contactos ----------

    @Entity(name = "MACanal")
    @Table(name = "canal_atencion")
    public static class Canal {
        @Id
        public UUID id = UUID.randomUUID();
        public String tipo;
        public String nombre;
        public String credenciales;
        @JdbcTypeCode(SqlTypes.JSON)
        public Map<String, String> mascara = new LinkedHashMap<>();
        public String token;
        public String tokenVerificacion;
        public boolean activo;
        public OffsetDateTime verificadoEn;
        public String verificacionError;
        public boolean eliminado;
        public UUID creadoPor;
        public OffsetDateTime creadoEn = OffsetDateTime.now();
        public OffsetDateTime modificadoEn;
        @Version
        public long version;
    }

    @Entity(name = "MAContacto")
    @Table(name = "contacto_atencion")
    public static class Contacto {
        @Id
        public UUID id = UUID.randomUUID();
        public String nombre;
        public String telefono;
        /** Teléfono que escribió un visitante del chat web: sin verificar, no identifica al contacto. */
        public String telefonoDeclarado;
        public UUID clienteId;
        public boolean anonimizado;
        public OffsetDateTime creadoEn = OffsetDateTime.now();
        public OffsetDateTime actualizadoEn = OffsetDateTime.now();
        @Version
        public long version;
    }

    // ---------- Conversaciones ----------

    @Entity(name = "MAConversacion")
    @Table(name = "conversacion")
    public static class Conversacion {
        @Id
        public UUID id = UUID.randomUUID();
        public UUID contactoId;
        public UUID canalId;
        public String estado = ABIERTA;
        @Column(name = "asignado_a")
        public UUID asignadoA;
        public OffsetDateTime ventanaHasta;
        public OffsetDateTime primerMensajeEn;
        public OffsetDateTime ultimoEntranteEn;
        public OffsetDateTime primeraRespuestaEn;
        public UUID primeraRespuestaPor;
        public OffsetDateTime pendienteDesde;
        public OffsetDateTime resueltaEn;
        public UUID resueltaPor;
        public boolean cierreAutomatico;
        public boolean fueraDeHorario;
        public OffsetDateTime fueraHorarioEnviadoEn;
        public String pedidoRef;
        public String tokenChatHash;
        public String idempotencia;
        public String ipHash;
        /** Hash de la IP, el nombre, el teléfono y el primer mensaje de quien inició el chat web. */
        public String huellaInicio;
        public OffsetDateTime ultimaActividad = OffsetDateTime.now();
        public OffsetDateTime creadoEn = OffsetDateTime.now();
        public OffsetDateTime actualizadoEn = OffsetDateTime.now();
        @Version
        public long version;
    }

    @Entity(name = "MAMensaje")
    @Table(name = "mensaje_atencion")
    public static class Mensaje {
        @Id
        public UUID id = UUID.randomUUID();
        @Generated
        @Column(insertable = false, updatable = false)
        public Long secuencia;
        public UUID conversacionId;
        public UUID canalId;
        public String direccion;
        public String tipo = TEXTO;
        public String texto;
        public String plantilla;
        @JdbcTypeCode(SqlTypes.JSON)
        public List<String> parametros;
        public String idExterno;
        public String estado;
        public String error;
        public UUID usuarioId;
        public boolean automatico;
        public int intentos;
        public OffsetDateTime creadoEn = OffsetDateTime.now();
        public OffsetDateTime actualizadoEn = OffsetDateTime.now();
    }

    @Entity(name = "MAAdjunto")
    @Table(name = "adjunto_atencion")
    public static class Adjunto {
        @Id
        public UUID id = UUID.randomUUID();
        public UUID mensajeId;
        public String mediaId;
        public String ruta;
        public String tipo;
        public String nombre;
        public Long tamano;
        public String sha256;
        public String estado;
        public int intentos;
        public String error;
        public OffsetDateTime creadoEn = OffsetDateTime.now();
    }

    @Entity(name = "MAEtiqueta")
    @Table(name = "etiqueta_atencion")
    public static class Etiqueta {
        @Id
        public UUID id = UUID.randomUUID();
        public String nombre;
        public String color;
        public boolean activa = true;
        public OffsetDateTime creadoEn = OffsetDateTime.now();
    }

    public static class ConversacionEtiquetaId implements Serializable {
        public UUID conversacionId;
        public UUID etiquetaId;

        public ConversacionEtiquetaId() {}

        public ConversacionEtiquetaId(UUID conversacionId, UUID etiquetaId) {
            this.conversacionId = conversacionId;
            this.etiquetaId = etiquetaId;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof ConversacionEtiquetaId x && Objects.equals(conversacionId, x.conversacionId)
                    && Objects.equals(etiquetaId, x.etiquetaId);
        }

        @Override
        public int hashCode() {
            return Objects.hash(conversacionId, etiquetaId);
        }
    }

    @Entity(name = "MAConversacionEtiqueta")
    @Table(name = "conversacion_etiqueta")
    @IdClass(ConversacionEtiquetaId.class)
    public static class ConversacionEtiqueta {
        @Id
        public UUID conversacionId;
        @Id
        public UUID etiquetaId;

        public ConversacionEtiqueta() {}

        public ConversacionEtiqueta(UUID conversacionId, UUID etiquetaId) {
            this.conversacionId = conversacionId;
            this.etiquetaId = etiquetaId;
        }
    }

    @Entity(name = "MAConversacionEvento")
    @Table(name = "conversacion_evento")
    public static class ConversacionEvento {
        @Id
        public UUID id = UUID.randomUUID();
        public UUID conversacionId;
        public String tipo;
        public String detalle;
        public UUID usuarioId;
        public OffsetDateTime creadoEn = OffsetDateTime.now();

        public ConversacionEvento() {}

        public ConversacionEvento(UUID conversacionId, String tipo, String detalle, UUID usuarioId) {
            this.conversacionId = conversacionId;
            this.tipo = tipo;
            this.detalle = detalle == null || detalle.length() <= 300 ? detalle : detalle.substring(0, 300);
            this.usuarioId = usuarioId;
        }
    }

    // ---------- Configuración ----------

    @Entity(name = "MARespuestaRapida")
    @Table(name = "respuesta_rapida")
    public static class RespuestaRapida {
        @Id
        public UUID id = UUID.randomUUID();
        public String atajo;
        public String texto;
        public boolean activa = true;
        public OffsetDateTime creadoEn = OffsetDateTime.now();
    }

    @Entity(name = "MAPlantilla")
    @Table(name = "plantilla_whatsapp")
    public static class Plantilla {
        @Id
        public UUID id = UUID.randomUUID();
        public String nombre;
        public String idioma;
        public int parametros;
        public String descripcion;
        public boolean activa = true;
        public OffsetDateTime creadoEn = OffsetDateTime.now();
    }

    public static class HorarioId implements Serializable {
        public short dia;
        public short tramo;

        public HorarioId() {}

        @Override
        public boolean equals(Object o) {
            return o instanceof HorarioId x && dia == x.dia && tramo == x.tramo;
        }

        @Override
        public int hashCode() {
            return Objects.hash(dia, tramo);
        }
    }

    @Entity(name = "MAHorario")
    @Table(name = "horario_atencion")
    @IdClass(HorarioId.class)
    public static class Horario {
        @Id
        public short dia;
        @Id
        public short tramo;
        // Hora de reloj de Lima: sin la conversión a UTC que Hibernate aplica a TIME (hibernate.jdbc.time_zone).
        @org.hibernate.annotations.JdbcType(org.hibernate.type.descriptor.jdbc.LocalTimeJdbcType.class)
        public LocalTime desde;
        @org.hibernate.annotations.JdbcType(org.hibernate.type.descriptor.jdbc.LocalTimeJdbcType.class)
        public LocalTime hasta;

        public Horario() {}

        public Horario(int dia, int tramo, LocalTime desde, LocalTime hasta) {
            this.dia = (short) dia;
            this.tramo = (short) tramo;
            this.desde = desde;
            this.hasta = hasta;
        }
    }

    /** Plazos de una prioridad, en horas corridas. */
    public record Plazo(int primeraRespuesta, int resolucion) {}

    @Entity(name = "MAConfig")
    @Table(name = "config_atencion")
    public static class Config {
        @Id
        public short id = 1;
        public String mensajeBienvenida;
        public String mensajeFuera;
        public int diasCierre = 3;
        public boolean chatHabilitado;
        public String chatSaludo;
        /** Minutos sin respuesta desde los que la pantalla destaca una conversación. */
        public int minutosEspera = 30;
        /** Por prioridad: {@code primeraRespuesta} y {@code resolucion} en horas. */
        @JdbcTypeCode(SqlTypes.JSON)
        public Map<String, Map<String, Integer>> sla = new LinkedHashMap<>();
        public OffsetDateTime actualizadoEn = OffsetDateTime.now();

        public Plazo plazo(String prioridad) {
            Map<String, Integer> p = sla.get(prioridad);
            if (p == null) return new Plazo(24, 72);
            return new Plazo(((Number) p.get("primeraRespuesta")).intValue(), ((Number) p.get("resolucion")).intValue());
        }
    }

    // ---------- Tickets ----------

    @Entity(name = "MATicket")
    @Table(name = "ticket_atencion")
    public static class Ticket {
        @Id
        public UUID id = UUID.randomUUID();
        public long numero;
        public String asunto;
        public String descripcion;
        public UUID contactoId;
        public UUID conversacionId;
        public String categoria;
        public String prioridad;
        public String estado = "NUEVO";
        public UUID responsableId;
        public String pedidoRef;
        public UUID ventaId;
        public String solucion;
        public UUID creadoPor;
        public OffsetDateTime creadoEn;
        public OffsetDateTime vencePrimeraRespuesta;
        public OffsetDateTime venceResolucion;
        public long pausaAcumuladaSeg;
        public OffsetDateTime pausadoDesde;
        public OffsetDateTime primeraRespuestaEn;
        public Boolean cumplePrimeraRespuesta;
        public Boolean cumpleResolucion;
        public OffsetDateTime resueltoEn;
        public OffsetDateTime cerradoEn;
        public OffsetDateTime actualizadoEn = OffsetDateTime.now();
        @Version
        public long version;
    }

    @Entity(name = "MATicketEvento")
    @Table(name = "ticket_evento")
    public static class TicketEvento {
        @Id
        public UUID id = UUID.randomUUID();
        public UUID ticketId;
        public String tipo;
        public String anterior;
        public String nuevo;
        public String detalle;
        public UUID usuarioId;
        public OffsetDateTime creadoEn = OffsetDateTime.now();

        public TicketEvento() {}

        public TicketEvento(UUID ticketId, String tipo, String anterior, String nuevo, String detalle, UUID usuarioId) {
            this.ticketId = ticketId;
            this.tipo = tipo;
            this.anterior = anterior;
            this.nuevo = nuevo;
            this.detalle = detalle;
            this.usuarioId = usuarioId;
        }
    }

    /** Lista mutable vacía (para JSON). */
    public static <T> List<T> lista() {
        return new ArrayList<>();
    }
}
