package pe.gestion.mesaayuda.servicio;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.mesaayuda.datos.MesaAyuda;

/**
 * Indicadores de atención por período (fechas de Lima):
 * <ul>
 *   <li>conversaciones por {@code primer_mensaje_en}: recibidas, resueltas, primera respuesta y resolución en minutos
 *   (promedio y mediana con {@code percentile_cont}), y porcentaje fuera de horario;</li>
 *   <li>mensajes entrantes y salientes por su fecha; los automáticos se informan aparte y nunca cuentan como
 *   respuesta;</li>
 *   <li>tickets por {@code creado_en}: creados, resueltos, abiertos al final del período y porcentaje de
 *   cumplimiento;</li>
 *   <li>mensajes entrantes por día de la semana (1 = lunes) y hora de Lima.</li>
 * </ul>
 */
@Service
public class MetricasServicio {

    static final int MAX_DIAS = 366;

    public record Filtro(LocalDate desde, LocalDate hasta, String canal, UUID usuarioId, String categoria,
                         String prioridad, UUID responsableId) {}

    public record Tiempo(BigDecimal promedioMinutos, BigDecimal medianaMinutos, long cantidad) {}

    public record Conversaciones(long recibidas, long resueltas, long cierresAutomaticos, Tiempo primeraRespuesta,
                                 Tiempo resolucion, BigDecimal porcentajeFueraDeHorario) {}

    public record MensajesMetrica(long entrantes, long salientes, long automaticos) {}

    public record Tickets(long creados, long resueltos, long abiertosAlFinal,
                          BigDecimal cumplimientoPrimeraRespuesta, BigDecimal cumplimientoResolucion) {}

    public record Celda(int dia, int hora, long mensajes) {}

    public record Volumen(List<Celda> porDiaYHora, List<Long> porHora) {}

    public record Metricas(LocalDate desde, LocalDate hasta, String canal, UUID usuarioId,
                           Conversaciones conversaciones, MensajesMetrica mensajes, Tickets tickets, Volumen volumen) {}

    @PersistenceContext
    private EntityManager em;

    @Transactional(readOnly = true)
    public Metricas consultar(Filtro f) {
        LocalDate hoy = LocalDate.now(Fechas.ZONA);
        LocalDate hasta = f == null || f.hasta() == null ? hoy : f.hasta();
        LocalDate desde = f == null || f.desde() == null ? hasta.minusDays(29) : f.desde();
        if (desde.isAfter(hasta)) throw ErrorNegocio.validacion("desde", "La fecha inicial es posterior a la final");
        if (ChronoUnit.DAYS.between(desde, hasta) >= MAX_DIAS) {
            throw ErrorNegocio.validacion("hasta", "El período es de hasta " + MAX_DIAS + " días");
        }
        String canal = f == null ? null : f.canal();
        if (canal != null && !List.of(MesaAyuda.WHATSAPP, MesaAyuda.CHAT_WEB).contains(canal)) {
            throw ErrorNegocio.validacion("canal", "El canal es WHATSAPP o CHAT_WEB");
        }
        String prioridad = f == null ? null : f.prioridad();
        if (prioridad != null && !ConfiguracionAtencion.PRIORIDADES.contains(prioridad)) {
            throw ErrorNegocio.validacion("prioridad", "La prioridad es BAJA, MEDIA, ALTA o URGENTE");
        }
        UUID usuario = f == null ? null : f.usuarioId();
        OffsetDateTime ini = desde.atStartOfDay(Fechas.ZONA).toOffsetDateTime();
        OffsetDateTime fin = hasta.plusDays(1).atStartOfDay(Fechas.ZONA).toOffsetDateTime();

        Map<String, Object> p = new HashMap<>();
        p.put("ini", ini);
        p.put("fin", fin);
        StringBuilder filtroConv = new StringBuilder();
        if (canal != null) {
            filtroConv.append(" AND ca.tipo = :canal");
            p.put("canal", canal);
        }
        if (usuario != null) {
            filtroConv.append(" AND c.asignado_a = :usuario");
            p.put("usuario", usuario);
        }
        String base = " FROM conversacion c JOIN canal_atencion ca ON ca.id = c.canal_id "
                + "WHERE c.primer_mensaje_en >= :ini AND c.primer_mensaje_en < :fin" + filtroConv;
        Object[] conv = (Object[]) param(em.createNativeQuery("SELECT count(*), "
                + "count(*) FILTER (WHERE c.estado = 'RESUELTA'), "
                + "count(*) FILTER (WHERE c.estado = 'RESUELTA' AND c.cierre_automatico), "
                + "count(*) FILTER (WHERE c.fuera_de_horario), "
                + "avg(extract(epoch FROM c.primera_respuesta_en - c.primer_mensaje_en) / 60), "
                + "percentile_cont(0.5) WITHIN GROUP (ORDER BY extract(epoch FROM c.primera_respuesta_en - "
                + "c.primer_mensaje_en) / 60), count(c.primera_respuesta_en), "
                + "avg(extract(epoch FROM c.resuelta_en - c.primer_mensaje_en) / 60) FILTER (WHERE c.estado = "
                + "'RESUELTA'), percentile_cont(0.5) WITHIN GROUP (ORDER BY extract(epoch FROM c.resuelta_en - "
                + "c.primer_mensaje_en) / 60) FILTER (WHERE c.estado = 'RESUELTA')" + base), p).getSingleResult();
        long recibidas = n(conv[0]);
        Conversaciones conversaciones = new Conversaciones(recibidas, n(conv[1]), n(conv[2]),
                new Tiempo(d(conv[4]), d(conv[5]), n(conv[6])), new Tiempo(d(conv[7]), d(conv[8]), n(conv[1])),
                porcentaje(n(conv[3]), recibidas));

        StringBuilder filtroMsj = new StringBuilder();
        Map<String, Object> pm = new HashMap<>(p);
        if (canal != null) filtroMsj.append(" AND ca.tipo = :canal");
        if (usuario != null) filtroMsj.append(" AND c.asignado_a = :usuario");
        String baseMsj = " FROM mensaje_atencion m JOIN conversacion c ON c.id = m.conversacion_id "
                + "JOIN canal_atencion ca ON ca.id = m.canal_id WHERE m.creado_en >= :ini AND m.creado_en < :fin"
                + filtroMsj;
        Object[] msj = (Object[]) param(em.createNativeQuery("SELECT "
                + "count(*) FILTER (WHERE m.direccion = 'ENTRANTE'), "
                + "count(*) FILTER (WHERE m.direccion = 'SALIENTE' AND NOT m.automatico), "
                + "count(*) FILTER (WHERE m.direccion = 'SALIENTE' AND m.automatico)" + baseMsj), pm)
                .getSingleResult();
        MensajesMetrica mensajes = new MensajesMetrica(n(msj[0]), n(msj[1]), n(msj[2]));

        @SuppressWarnings("unchecked")
        List<Object[]> celdas = param(em.createNativeQuery("SELECT "
                + "CAST(extract(isodow FROM m.creado_en AT TIME ZONE 'America/Lima') AS int), "
                + "CAST(extract(hour FROM m.creado_en AT TIME ZONE 'America/Lima') AS int), count(*)" + baseMsj
                + " AND m.direccion = 'ENTRANTE' GROUP BY 1, 2 ORDER BY 1, 2"), pm).getResultList();
        List<Celda> porDiaYHora = new ArrayList<>();
        long[] horas = new long[24];
        for (Object[] c : celdas) {
            int hora = ((Number) c[1]).intValue();
            porDiaYHora.add(new Celda(((Number) c[0]).intValue(), hora, n(c[2])));
            horas[hora] += n(c[2]);
        }
        List<Long> porHora = new ArrayList<>();
        for (long h : horas) porHora.add(h);

        Map<String, Object> pt = new HashMap<>();
        pt.put("ini", ini);
        pt.put("fin", fin);
        StringBuilder filtroTk = new StringBuilder();
        if (f != null && f.categoria() != null) {
            filtroTk.append(" AND t.categoria = :categoria");
            pt.put("categoria", f.categoria());
        }
        if (prioridad != null) {
            filtroTk.append(" AND t.prioridad = :prioridad");
            pt.put("prioridad", prioridad);
        }
        UUID responsable = f == null ? null : (f.responsableId() != null ? f.responsableId() : f.usuarioId());
        if (responsable != null) {
            filtroTk.append(" AND t.responsable_id = :responsable");
            pt.put("responsable", responsable);
        }
        Object[] tk = (Object[]) param(em.createNativeQuery("SELECT "
                + "count(*) FILTER (WHERE t.creado_en >= :ini), "
                + "count(*) FILTER (WHERE t.creado_en >= :ini AND t.resuelto_en IS NOT NULL), "
                + "count(*) FILTER (WHERE (t.resuelto_en IS NULL OR t.resuelto_en >= :fin) "
                + "AND (t.cerrado_en IS NULL OR t.cerrado_en >= :fin)), "
                + "count(*) FILTER (WHERE t.creado_en >= :ini AND t.cumple_primera_respuesta), "
                + "count(t.cumple_primera_respuesta) FILTER (WHERE t.creado_en >= :ini), "
                + "count(*) FILTER (WHERE t.creado_en >= :ini AND t.cumple_resolucion), "
                + "count(t.cumple_resolucion) FILTER (WHERE t.creado_en >= :ini) "
                + "FROM ticket_atencion t WHERE t.creado_en < :fin" + filtroTk), pt).getSingleResult();
        Tickets tickets = new Tickets(n(tk[0]), n(tk[1]), n(tk[2]), porcentaje(n(tk[3]), n(tk[4])),
                porcentaje(n(tk[5]), n(tk[6])));
        return new Metricas(desde, hasta, canal, usuario, conversaciones, mensajes, tickets,
                new Volumen(porDiaYHora, porHora));
    }

    private static Query param(Query q, Map<String, Object> p) {
        p.forEach(q::setParameter);
        return q;
    }

    private static long n(Object o) {
        return o == null ? 0 : ((Number) o).longValue();
    }

    private static BigDecimal d(Object o) {
        if (o == null) return null;
        return new BigDecimal(o.toString()).setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal porcentaje(long parte, long total) {
        if (total == 0) return null;
        return BigDecimal.valueOf(parte * 100L).divide(BigDecimal.valueOf(total), 2, RoundingMode.HALF_UP);
    }
}
