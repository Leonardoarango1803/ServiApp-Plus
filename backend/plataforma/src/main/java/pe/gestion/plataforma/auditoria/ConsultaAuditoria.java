package pe.gestion.plataforma.auditoria;

import java.io.IOException;
import java.io.OutputStream;
import java.io.Writer;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.persistence.criteria.Predicate;
import pe.gestion.auth.CuentasApi;
import pe.gestion.compartido.api.Pagina;
import pe.gestion.compartido.api.SedeConsulta;
import pe.gestion.compartido.auditoria.Accion;
import pe.gestion.compartido.auditoria.RegistroAuditoria;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.exportacion.Csv;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.plataforma.datos.RegistroAuditoriaFila;
import pe.gestion.plataforma.datos.RegistroAuditoriaRepositorio;

/**
 * Consulta y descarga del registro de auditoría de la empresa en curso. Un usuario sin acceso a todas las sedes ve solo
 * los registros de sus sedes; los registros sin sede quedan fuera de su vista.
 */
@Service
public class ConsultaAuditoria {

    /** Rango máximo de una consulta, en días. */
    public static final int DIAS_MAXIMOS = 92;
    /** Rango por defecto, en días, cuando no se indican fechas. */
    public static final int DIAS_POR_DEFECTO = 7;
    public static final int TAMANO_MAXIMO = 200;
    public static final int FILAS_MAXIMAS_ARCHIVO = 50_000;
    public static final String DESCARGADA = "AUDITORIA.DESCARGADA";

    private static final int LOTE_ARCHIVO = 1_000;
    private static final Sort ORDEN = Sort.by(Sort.Order.desc("fecha"), Sort.Order.desc("id"));
    private static final DateTimeFormatter FECHA_HORA = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final List<String> COLUMNAS = List.of("Fecha", "Actor", "Usuario", "Operador",
            "Acceso de soporte", "Tipo", "Módulo", "Acción", "Recurso", "Id del recurso", "Sede", "Método", "Ruta",
            "Código HTTP", "IP", "Id de solicitud", "Cambios", "Id del registro");

    /**
     * Filtros de la consulta. {@code desde} y {@code hasta} son días completos en la hora de Lima; sin ninguno, los
     * últimos {@value #DIAS_POR_DEFECTO} días.
     */
    public record Filtros(LocalDate desde, LocalDate hasta, UUID usuarioId, String modulo, String accion,
                          String recursoTipo, String recursoId, UUID sedeId) {

        /** Filtros con el rango completado y validado, y los textos normalizados. */
        Filtros normalizados() {
            LocalDate h = hasta;
            LocalDate d = desde;
            if (h == null) {
                h = d == null ? Fechas.hoy() : maximo(d);
            }
            if (d == null) {
                d = h.minusDays(DIAS_POR_DEFECTO - 1);
            }
            if (h.isBefore(d)) {
                throw ErrorNegocio.validacion("hasta", "La fecha final no puede ser anterior a la inicial");
            }
            if (ChronoUnit.DAYS.between(d, h) + 1 > DIAS_MAXIMOS) {
                throw ErrorNegocio.validacion("hasta", "El rango máximo de la auditoría es de " + DIAS_MAXIMOS
                        + " días");
            }
            return new Filtros(d, h, usuarioId, codigo(modulo), codigo(accion), texto(recursoTipo),
                    texto(recursoId), sedeId);
        }

        /** Sin fecha final, hasta hoy, sin pasar del rango máximo desde la inicial. */
        private static LocalDate maximo(LocalDate desde) {
            LocalDate tope = desde.plusDays(DIAS_MAXIMOS - 1);
            LocalDate hoy = Fechas.hoy();
            return hoy.isBefore(tope) && !hoy.isBefore(desde) ? hoy : tope;
        }

        private static String codigo(String valor) {
            String t = texto(valor);
            return t == null ? null : t.toUpperCase(Locale.ROOT);
        }

        private static String texto(String valor) {
            return valor == null || valor.isBlank() ? null : valor.trim();
        }

        /** Filtros aplicados, para el registro de la descarga. */
        Map<String, Object> comoDetalle() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("desde", desde.toString());
            m.put("hasta", hasta.toString());
            if (usuarioId != null) m.put("usuarioId", usuarioId.toString());
            if (modulo != null) m.put("modulo", modulo);
            if (accion != null) m.put("accion", accion);
            if (recursoTipo != null) m.put("recursoTipo", recursoTipo);
            if (recursoId != null) m.put("recursoId", recursoId);
            if (sedeId != null) m.put("sedeId", sedeId.toString());
            return m;
        }
    }

    /** Registro en el listado. */
    public record RegistroVista(UUID id, OffsetDateTime fecha, String actor, UUID usuarioId, String usuarioNombre,
                                UUID operadorId, String operadorNombre, UUID accesoSoporteId, String tipo,
                                String modulo, String accion, String recursoTipo, String recursoId, UUID sedeId,
                                String metodo, String ruta, Integer estadoHttp) {}

    /** Registro completo, con los campos que cambiaron y los datos extra. */
    public record RegistroDetalle(UUID id, OffsetDateTime fecha, String actor, UUID usuarioId, String usuarioNombre,
                                  UUID operadorId, String operadorNombre, UUID accesoSoporteId, String tipo,
                                  String modulo, String accion, String recursoTipo, String recursoId, UUID sedeId,
                                  String sedeNombre, String metodo, String ruta, Integer estadoHttp, String ip,
                                  String idSolicitud, List<Map<String, Object>> cambios, Map<String, Object> detalle) {}

    private final RegistroAuditoriaRepositorio registros;
    private final SedeConsulta sedes;
    private final CuentasApi cuentas;
    private final RegistroAuditoria auditoria;
    private final ObjectMapper mapper;

    ConsultaAuditoria(RegistroAuditoriaRepositorio registros, SedeConsulta sedes, CuentasApi cuentas,
                      RegistroAuditoria auditoria, ObjectMapper mapper) {
        this.registros = registros;
        this.sedes = sedes;
        this.cuentas = cuentas;
        this.auditoria = auditoria;
        this.mapper = mapper;
    }

    /** Registros del más reciente al más antiguo, paginados (hasta {@value #TAMANO_MAXIMO} por página). */
    @Transactional(readOnly = true)
    public Pagina<RegistroVista> listar(Filtros filtros, int pagina, int tamano) {
        Filtros f = filtros.normalizados();
        PageRequest p = PageRequest.of(Math.max(0, pagina), Math.min(Math.max(1, tamano), TAMANO_MAXIMO), ORDEN);
        var resultado = registros.findAll(condicion(f, sedes.accesibles()), p);
        Map<UUID, String> nombres = nombres(resultado.getContent());
        return Pagina.de(resultado, r -> vista(r, nombres));
    }

    /** Un registro con todos sus datos; 404 si no existe o si es de una sede fuera del alcance del usuario. */
    @Transactional(readOnly = true)
    public RegistroDetalle detalle(UUID id) {
        RegistroAuditoriaFila r = registros.findById(id)
                .filter(f -> visible(f.getSedeId(), sedes.accesibles()))
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Registro de auditoría no encontrado"));
        Map<UUID, String> nombres = nombres(List.of(r));
        return new RegistroDetalle(r.getId(), r.getFecha(), r.getActor(), r.getUsuarioId(),
                nombres.get(r.getUsuarioId()), r.getOperadorId(), nombres.get(r.getOperadorId()),
                r.getAccesoSoporteId(), r.getTipo(), r.getModulo(), r.getAccion(), r.getRecursoTipo(),
                r.getRecursoId(), r.getSedeId(), r.getSedeId() == null ? null : sedes.nombre(r.getSedeId()),
                r.getMetodo(), r.getRuta(), r.getEstadoHttp(), r.getIp(), r.getIdSolicitud(), r.getCambios(),
                r.getDetalle());
    }

    /**
     * Prepara la descarga: valida los filtros, cuenta las filas (más de {@value #FILAS_MAXIMAS_ARCHIVO} es 422
     * {@code AUDITORIA_DEMASIADAS_FILAS}) y anota la acción {@code AUDITORIA.DESCARGADA} con los filtros, que se
     * guarda al terminar la solicitud si responde con éxito.
     */
    public Descarga prepararDescarga(Filtros filtros) {
        Filtros f = filtros.normalizados();
        Optional<Set<UUID>> alcance = sedes.accesibles();
        long total = registros.count(condicion(f, alcance));
        if (total > FILAS_MAXIMAS_ARCHIVO) {
            throw new ErrorNegocio(HttpStatus.UNPROCESSABLE_ENTITY, "AUDITORIA_DEMASIADAS_FILAS",
                    "La descarga tendría " + total + " registros y el máximo es " + FILAS_MAXIMAS_ARCHIVO
                            + "; elija un rango de fechas menor o más filtros")
                    .con("filas", total).con("maximo", FILAS_MAXIMAS_ARCHIVO);
        }
        Accion accion = Accion.de(Modulos.CONFIGURACION, DESCARGADA, "AUDITORIA", null);
        for (Map.Entry<String, Object> e : f.comoDetalle().entrySet()) {
            accion = accion.detalle(e.getKey(), e.getValue());
        }
        auditoria.accion(accion.detalle("filas", total));
        return new Descarga(f, alcance, "auditoria-" + f.desde() + "-" + f.hasta() + ".csv");
    }

    /** Descarga ya validada: los filtros, el alcance de sedes del usuario y el nombre del archivo. */
    public record Descarga(Filtros filtros, Optional<Set<UUID>> alcance, String archivo) {}

    /** Escribe el CSV por flujo, en lotes y del más reciente al más antiguo. */
    public void escribir(Descarga d, OutputStream salida) throws IOException {
        Writer w = Csv.abrir(salida);
        Csv.fila(w, COLUMNAS);
        Specification<RegistroAuditoriaFila> base = condicion(d.filtros(), d.alcance());
        Map<UUID, String> nombres = new HashMap<>();
        Map<UUID, String> sedesNombres = new HashMap<>();
        RegistroAuditoriaFila ultimo = null;
        int escritas = 0;
        while (escritas < FILAS_MAXIMAS_ARCHIVO) {
            Specification<RegistroAuditoriaFila> spec = ultimo == null ? base : base.and(despuesDe(ultimo));
            int limite = Math.min(LOTE_ARCHIVO, FILAS_MAXIMAS_ARCHIVO - escritas);
            List<RegistroAuditoriaFila> lote = registros.findBy(spec, q -> q.sortBy(ORDEN).limit(limite).all());
            if (lote.isEmpty()) break;
            completarNombres(lote, nombres);
            for (RegistroAuditoriaFila r : lote) {
                Csv.fila(w, filaCsv(r, nombres, sedesNombres));
            }
            escritas += lote.size();
            ultimo = lote.get(lote.size() - 1);
            if (lote.size() < limite) break;
        }
        w.flush();
    }

    private List<Object> filaCsv(RegistroAuditoriaFila r, Map<UUID, String> nombres, Map<UUID, String> sedesNombres) {
        List<Object> v = new ArrayList<>();
        v.add(r.getFecha().atZoneSameInstant(Fechas.ZONA).format(FECHA_HORA));
        v.add(r.getActor());
        v.add(persona(r.getUsuarioId(), nombres));
        v.add(persona(r.getOperadorId(), nombres));
        v.add(r.getAccesoSoporteId() == null ? null : r.getAccesoSoporteId().toString());
        v.add(r.getTipo());
        v.add(r.getModulo());
        v.add(r.getAccion());
        v.add(r.getRecursoTipo());
        v.add(r.getRecursoId());
        v.add(r.getSedeId() == null ? null
                : sedesNombres.computeIfAbsent(r.getSedeId(), id -> Optional.ofNullable(sedes.nombre(id))
                        .orElse(id.toString())));
        v.add(r.getMetodo());
        v.add(r.getRuta());
        v.add(r.getEstadoHttp());
        v.add(r.getIp());
        v.add(r.getIdSolicitud());
        v.add(json(r.getCambios()));
        v.add(r.getId().toString());
        return v;
    }

    private static String persona(UUID id, Map<UUID, String> nombres) {
        if (id == null) return null;
        String nombre = nombres.get(id);
        return nombre == null ? id.toString() : nombre;
    }

    private String json(Object valor) {
        if (valor == null) return null;
        try {
            return mapper.writeValueAsString(valor);
        } catch (JsonProcessingException e) {
            return null;
        }
    }

    private RegistroVista vista(RegistroAuditoriaFila r, Map<UUID, String> nombres) {
        return new RegistroVista(r.getId(), r.getFecha(), r.getActor(), r.getUsuarioId(),
                nombres.get(r.getUsuarioId()), r.getOperadorId(), nombres.get(r.getOperadorId()),
                r.getAccesoSoporteId(), r.getTipo(), r.getModulo(), r.getAccion(), r.getRecursoTipo(),
                r.getRecursoId(), r.getSedeId(), r.getMetodo(), r.getRuta(), r.getEstadoHttp());
    }

    /** Nombres de los usuarios y operadores de los registros, una consulta por cuenta distinta. */
    private Map<UUID, String> nombres(List<RegistroAuditoriaFila> filas) {
        Map<UUID, String> nombres = new HashMap<>();
        completarNombres(filas, nombres);
        return nombres;
    }

    /** Agrega los nombres que faltan; una cuenta sin nombre queda con el valor nulo y no se vuelve a buscar. */
    private void completarNombres(List<RegistroAuditoriaFila> filas, Map<UUID, String> nombres) {
        Set<UUID> ids = new LinkedHashSet<>();
        for (RegistroAuditoriaFila f : filas) {
            if (f.getUsuarioId() != null) ids.add(f.getUsuarioId());
            if (f.getOperadorId() != null) ids.add(f.getOperadorId());
        }
        ids.removeAll(nombres.keySet());
        for (UUID id : ids) {
            nombres.put(id, cuentas.cuenta(id).map(CuentasApi.Cuenta::nombre).filter(n -> !n.isBlank()).orElse(null));
        }
    }

    private static boolean visible(UUID sedeId, Optional<Set<UUID>> alcance) {
        return alcance.isEmpty() || (sedeId != null && alcance.get().contains(sedeId));
    }

    /** Filtros y alcance de sedes como condición de la consulta. */
    private static Specification<RegistroAuditoriaFila> condicion(Filtros f, Optional<Set<UUID>> alcance) {
        OffsetDateTime inicio = f.desde().atStartOfDay(Fechas.ZONA).toOffsetDateTime();
        OffsetDateTime fin = f.hasta().plusDays(1).atStartOfDay(Fechas.ZONA).toOffsetDateTime();
        return (root, query, cb) -> {
            List<Predicate> p = new ArrayList<>();
            p.add(cb.greaterThanOrEqualTo(root.get("fecha"), inicio));
            p.add(cb.lessThan(root.get("fecha"), fin));
            if (f.usuarioId() != null) {
                p.add(cb.or(cb.equal(root.get("usuarioId"), f.usuarioId()),
                        cb.equal(root.get("operadorId"), f.usuarioId())));
            }
            if (f.modulo() != null) p.add(cb.equal(root.get("modulo"), f.modulo()));
            if (f.accion() != null) p.add(cb.equal(root.get("accion"), f.accion()));
            if (f.recursoTipo() != null) p.add(cb.equal(root.get("recursoTipo"), f.recursoTipo()));
            if (f.recursoId() != null) p.add(cb.equal(root.get("recursoId"), f.recursoId()));
            if (f.sedeId() != null) p.add(cb.equal(root.get("sedeId"), f.sedeId()));
            if (alcance.isPresent()) {
                // Limitado a sus sedes: los registros sin sede quedan fuera.
                p.add(alcance.get().isEmpty() ? cb.disjunction() : root.get("sedeId").in(alcance.get()));
            }
            return cb.and(p.toArray(Predicate[]::new));
        };
    }

    /** Registros posteriores a {@code ultimo} en el orden de la consulta (fecha e id descendentes). */
    private static Specification<RegistroAuditoriaFila> despuesDe(RegistroAuditoriaFila ultimo) {
        OffsetDateTime fecha = ultimo.getFecha();
        UUID id = ultimo.getId();
        return (root, query, cb) -> cb.or(cb.lessThan(root.get("fecha"), fecha),
                cb.and(cb.equal(root.get("fecha"), fecha), cb.lessThan(root.get("id"), id)));
    }
}
