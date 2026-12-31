package pe.gestion.mesaayuda.servicio;

import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZonedDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.mesaayuda.datos.MesaAyuda.Config;
import pe.gestion.mesaayuda.datos.MesaAyuda.Etiqueta;
import pe.gestion.mesaayuda.datos.MesaAyuda.Horario;
import pe.gestion.mesaayuda.datos.MesaAyuda.Plantilla;
import pe.gestion.mesaayuda.datos.MesaAyuda.Plazo;
import pe.gestion.mesaayuda.datos.MesaAyuda.RespuestaRapida;
import pe.gestion.mesaayuda.datos.RepositoriosMesaAyuda.ConfigRepositorio;
import pe.gestion.mesaayuda.datos.RepositoriosMesaAyuda.EtiquetaRepositorio;
import pe.gestion.mesaayuda.datos.RepositoriosMesaAyuda.HorarioRepositorio;
import pe.gestion.mesaayuda.datos.RepositoriosMesaAyuda.PlantillaRepositorio;
import pe.gestion.mesaayuda.datos.RepositoriosMesaAyuda.RespuestaRapidaRepositorio;

/**
 * Configuración de la mesa de ayuda ({@code MESA_AYUDA:CONFIGURAR}): horario en hora de Lima con uno o dos tramos por
 * día, mensajes automáticos, días para el cierre automático, chat web, plazos de los tickets por prioridad, etiquetas,
 * respuestas rápidas y plantillas de WhatsApp.
 */
@Service
public class ConfiguracionAtencion {

    public static final List<String> PRIORIDADES = List.of("URGENTE", "ALTA", "MEDIA", "BAJA");
    static final Set<String> VARIABLES = Set.of("nombre", "tienda", "pedido");
    static final Pattern VARIABLE = Pattern.compile("\\{([a-zA-Z]+)}");
    private static final Pattern COLOR = Pattern.compile("#[0-9a-fA-F]{6}");

    public record Tramo(int dia, String desde, String hasta) {}

    public record Datos(String mensajeBienvenida, String mensajeFuera, Integer diasCierre, Boolean chatHabilitado,
                        String chatSaludo, Map<String, Plazo> sla, Integer minutosEspera) {}

    public record ConfigVista(String mensajeBienvenida, String mensajeFuera, int diasCierre, boolean chatHabilitado,
                              String chatSaludo, Map<String, Plazo> sla, List<Tramo> horario, int minutosEspera) {}

    public record EtiquetaDatos(String nombre, String color, Boolean activa) {}

    public record EtiquetaVista(UUID id, String nombre, String color, boolean activa) {}

    public record RespuestaDatos(String atajo, String texto, Boolean activa) {}

    public record RespuestaVista(UUID id, String atajo, String texto, boolean activa) {}

    public record PlantillaDatos(String nombre, String idioma, Integer parametros, String descripcion, Boolean activa) {}

    public record PlantillaVista(UUID id, String nombre, String idioma, int parametros, String descripcion,
                                 boolean activa) {}

    private final ConfigRepositorio config;
    private final HorarioRepositorio horarios;
    private final EtiquetaRepositorio etiquetas;
    private final RespuestaRapidaRepositorio respuestas;
    private final PlantillaRepositorio plantillas;

    ConfiguracionAtencion(ConfigRepositorio config, HorarioRepositorio horarios, EtiquetaRepositorio etiquetas,
                          RespuestaRapidaRepositorio respuestas, PlantillaRepositorio plantillas) {
        this.config = config;
        this.horarios = horarios;
        this.etiquetas = etiquetas;
        this.respuestas = respuestas;
        this.plantillas = plantillas;
    }

    // ---------- Configuración y horario ----------

    @Transactional(readOnly = true)
    public ConfigVista consultar() {
        return vista(config.actual());
    }

    @Transactional
    public ConfigVista actualizar(Datos d) {
        if (d == null) throw ErrorNegocio.validacion("configuracion", "Indique la configuración");
        Config c = config.actual();
        if (d.mensajeBienvenida() != null) c.mensajeBienvenida = texto(d.mensajeBienvenida(), 1000, "mensajeBienvenida");
        if (d.mensajeFuera() != null) c.mensajeFuera = texto(d.mensajeFuera(), 1000, "mensajeFuera");
        if (d.chatSaludo() != null) c.chatSaludo = texto(d.chatSaludo(), 300, "chatSaludo");
        if (d.chatHabilitado() != null) c.chatHabilitado = d.chatHabilitado();
        if (d.diasCierre() != null) {
            if (d.diasCierre() < 1 || d.diasCierre() > 30) {
                throw ErrorNegocio.validacion("diasCierre", "Los días para el cierre automático van de 1 a 30");
            }
            c.diasCierre = d.diasCierre();
        }
        if (d.minutosEspera() != null) {
            if (d.minutosEspera() < 1 || d.minutosEspera() > 1440) {
                throw ErrorNegocio.validacion("minutosEspera", "Los minutos de espera van de 1 a 1440");
            }
            c.minutosEspera = d.minutosEspera();
        }
        if (d.sla() != null) {
            Map<String, Map<String, Integer>> nuevo = new LinkedHashMap<>(c.sla);
            d.sla().forEach((prioridad, p) -> {
                if (!PRIORIDADES.contains(prioridad)) {
                    throw ErrorNegocio.validacion("sla", "La prioridad es URGENTE, ALTA, MEDIA o BAJA");
                }
                if (p == null || p.primeraRespuesta() < 1 || p.resolucion() < 1
                        || p.primeraRespuesta() > p.resolucion() || p.resolucion() > 8760) {
                    throw ErrorNegocio.validacion("sla", "Los plazos de " + prioridad + " son horas mayores que cero y "
                            + "la primera respuesta no puede pasar a la resolución");
                }
                nuevo.put(prioridad, new LinkedHashMap<>(Map.of("primeraRespuesta", p.primeraRespuesta(),
                        "resolucion", p.resolucion())));
            });
            c.sla = nuevo;
        }
        c.actualizadoEn = OffsetDateTime.now();
        return vista(config.save(c));
    }

    /** Reemplaza el horario: uno o dos tramos por día (1 = lunes … 7 = domingo), sin cruzarse. */
    @Transactional
    public ConfigVista horario(List<Tramo> tramos) {
        if (tramos == null) throw ErrorNegocio.validacion("horario", "Indique el horario");
        Map<Integer, List<LocalTime[]>> porDia = new HashMap<>();
        List<Horario> nuevos = new ArrayList<>();
        for (Tramo t : tramos) {
            if (t == null || t.dia() < 1 || t.dia() > 7) {
                throw ErrorNegocio.validacion("horario", "El día va de 1 (lunes) a 7 (domingo)");
            }
            LocalTime desde = hora(t.desde());
            LocalTime hasta = hora(t.hasta());
            if (!hasta.isAfter(desde)) {
                throw ErrorNegocio.validacion("horario", "Cada tramo termina después de empezar");
            }
            List<LocalTime[]> dia = porDia.computeIfAbsent(t.dia(), k -> new ArrayList<>());
            for (LocalTime[] otro : dia) {
                if (desde.isBefore(otro[1]) && otro[0].isBefore(hasta)) {
                    throw ErrorNegocio.validacion("horario", "Los tramos de un día no pueden cruzarse");
                }
            }
            dia.add(new LocalTime[] {desde, hasta});
            if (dia.size() > 2) {
                throw ErrorNegocio.validacion("horario", "Cada día tiene uno o dos tramos");
            }
        }
        porDia.forEach((dia, lista) -> {
            lista.sort((a, b) -> a[0].compareTo(b[0]));
            for (int i = 0; i < lista.size(); i++) {
                nuevos.add(new Horario(dia, i + 1, lista.get(i)[0], lista.get(i)[1]));
            }
        });
        horarios.deleteAllInBatch();
        horarios.saveAll(nuevos);
        return vista(config.actual());
    }

    /** Si el negocio atiende en ese momento (hora de Lima). Sin horario configurado se atiende siempre. */
    @Transactional(readOnly = true)
    public boolean abierto(OffsetDateTime momento) {
        List<Horario> todos = horarios.findAll();
        if (todos.isEmpty()) return true;
        ZonedDateTime lima = momento.atZoneSameInstant(Fechas.ZONA);
        int dia = lima.getDayOfWeek().getValue();
        LocalTime hora = lima.toLocalTime();
        return todos.stream().anyMatch(h -> h.dia == dia && !hora.isBefore(h.desde) && hora.isBefore(h.hasta));
    }

    @Transactional(readOnly = true)
    public Config actual() {
        return config.actual();
    }

    // ---------- Etiquetas ----------

    @Transactional(readOnly = true)
    public List<EtiquetaVista> etiquetas() {
        return etiquetas.findAllByOrderByNombreAsc().stream().map(ConfiguracionAtencion::vista).toList();
    }

    @Transactional
    public EtiquetaVista crearEtiqueta(EtiquetaDatos d) {
        Etiqueta e = new Etiqueta();
        aplicar(e, d, true);
        return vista(etiquetas.save(e));
    }

    @Transactional
    public EtiquetaVista actualizarEtiqueta(UUID id, EtiquetaDatos d) {
        Etiqueta e = etiquetas.findById(id).orElseThrow(() -> ErrorNegocio.noEncontrado("No existe la etiqueta " + id));
        aplicar(e, d, false);
        return vista(etiquetas.save(e));
    }

    private void aplicar(Etiqueta e, EtiquetaDatos d, boolean nueva) {
        if (d == null) throw ErrorNegocio.validacion("nombre", "Indique la etiqueta");
        if (nueva || d.nombre() != null) {
            String nombre = d.nombre() == null ? "" : d.nombre().trim();
            if (nombre.isEmpty() || nombre.length() > 40) {
                throw ErrorNegocio.validacion("nombre", "El nombre de la etiqueta tiene de 1 a 40 caracteres");
            }
            etiquetas.findByNombreIgnoreCase(nombre).filter(o -> !o.id.equals(e.id)).ifPresent(o -> {
                throw new ErrorNegocio(HttpStatus.CONFLICT, "ETIQUETA_EXISTENTE", "Ya existe la etiqueta " + nombre);
            });
            e.nombre = nombre;
        }
        if (d.color() != null) {
            if (!d.color().isBlank() && !COLOR.matcher(d.color()).matches()) {
                throw ErrorNegocio.validacion("color", "El color es #RRGGBB");
            }
            e.color = d.color().isBlank() ? null : d.color();
        }
        if (d.activa() != null) e.activa = d.activa();
    }

    // ---------- Respuestas rápidas ----------

    @Transactional(readOnly = true)
    public List<RespuestaVista> respuestas() {
        return respuestas.findAllByOrderByAtajoAsc().stream().map(ConfiguracionAtencion::vista).toList();
    }

    @Transactional
    public RespuestaVista crearRespuesta(RespuestaDatos d) {
        RespuestaRapida r = new RespuestaRapida();
        aplicar(r, d, true);
        return vista(respuestas.save(r));
    }

    @Transactional
    public RespuestaVista actualizarRespuesta(UUID id, RespuestaDatos d) {
        RespuestaRapida r = respuestas.findById(id)
                .orElseThrow(() -> ErrorNegocio.noEncontrado("No existe la respuesta rápida " + id));
        aplicar(r, d, false);
        return vista(respuestas.save(r));
    }

    @Transactional
    public void eliminarRespuesta(UUID id) {
        respuestas.delete(respuestas.findById(id)
                .orElseThrow(() -> ErrorNegocio.noEncontrado("No existe la respuesta rápida " + id)));
    }

    private void aplicar(RespuestaRapida r, RespuestaDatos d, boolean nueva) {
        if (d == null) throw ErrorNegocio.validacion("atajo", "Indique la respuesta rápida");
        if (nueva || d.atajo() != null) {
            String atajo = d.atajo() == null ? "" : d.atajo().trim();
            if (!atajo.matches("/?[\\p{L}0-9_-]{1,29}")) {
                throw ErrorNegocio.validacion("atajo", "El atajo tiene letras, números, - o _ (hasta 30, con / opcional)");
            }
            String conBarra = atajo.startsWith("/") ? atajo : "/" + atajo;
            respuestas.findByAtajoIgnoreCase(conBarra).filter(o -> !o.id.equals(r.id)).ifPresent(o -> {
                throw new ErrorNegocio(HttpStatus.CONFLICT, "ATAJO_EXISTENTE", "Ya existe el atajo " + conBarra);
            });
            r.atajo = conBarra;
        }
        if (nueva || d.texto() != null) {
            String texto = d.texto() == null ? "" : d.texto().trim();
            if (texto.isEmpty() || texto.length() > 4096) {
                throw ErrorNegocio.validacion("texto", "El texto tiene de 1 a 4096 caracteres");
            }
            Matcher m = VARIABLE.matcher(texto);
            while (m.find()) {
                if (!VARIABLES.contains(m.group(1))) {
                    throw ErrorNegocio.validacion("texto", "Variable desconocida {" + m.group(1)
                            + "}: use {nombre}, {tienda} o {pedido}");
                }
            }
            r.texto = texto;
        }
        if (d.activa() != null) r.activa = d.activa();
    }

    // ---------- Plantillas de WhatsApp ----------

    @Transactional(readOnly = true)
    public List<PlantillaVista> plantillas() {
        return plantillas.findAllByOrderByNombreAsc().stream().map(ConfiguracionAtencion::vista).toList();
    }

    @Transactional
    public PlantillaVista crearPlantilla(PlantillaDatos d) {
        if (d == null || d.nombre() == null || !d.nombre().trim().matches("[a-z0-9_]{1,120}")) {
            throw ErrorNegocio.validacion("nombre", "El nombre de la plantilla es el de Meta: minúsculas, números y _");
        }
        String idioma = d.idioma() == null || d.idioma().isBlank() ? "es" : d.idioma().trim();
        if (!idioma.matches("[a-z]{2}(_[A-Z]{2})?")) {
            throw ErrorNegocio.validacion("idioma", "El idioma es un código como es o es_PE");
        }
        if (d.parametros() == null || d.parametros() < 0 || d.parametros() > 20) {
            throw ErrorNegocio.validacion("parametros", "La cantidad de parámetros va de 0 a 20");
        }
        String nombre = d.nombre().trim();
        plantillas.findByNombreAndIdioma(nombre, idioma).ifPresent(o -> {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "PLANTILLA_EXISTENTE",
                    "Ya está registrada la plantilla " + nombre + " en " + idioma);
        });
        Plantilla p = new Plantilla();
        p.nombre = nombre;
        p.idioma = idioma;
        p.parametros = d.parametros();
        p.descripcion = d.descripcion() == null ? null : texto(d.descripcion(), 300, "descripcion");
        if (d.activa() != null) p.activa = d.activa();
        return vista(plantillas.save(p));
    }

    @Transactional
    public PlantillaVista cambiarPlantilla(UUID id, boolean activa) {
        Plantilla p = plantillas.findById(id)
                .orElseThrow(() -> ErrorNegocio.noEncontrado("No existe la plantilla " + id));
        p.activa = activa;
        return vista(plantillas.save(p));
    }

    // ---------- Internos ----------

    private static String texto(String valor, int max, String campo) {
        String t = valor.trim();
        if (t.length() > max) throw ErrorNegocio.validacion(campo, "Hasta " + max + " caracteres");
        return t.isEmpty() ? null : t;
    }

    private static LocalTime hora(String texto) {
        try {
            return LocalTime.parse(texto);
        } catch (DateTimeParseException | NullPointerException e) {
            throw ErrorNegocio.validacion("horario", "La hora es HH:mm");
        }
    }

    private ConfigVista vista(Config c) {
        Map<String, Plazo> sla = new LinkedHashMap<>();
        PRIORIDADES.forEach(p -> sla.put(p, c.plazo(p)));
        List<Tramo> tramos = horarios.findAllByOrderByDiaAscTramoAsc().stream()
                .map(h -> new Tramo(h.dia, h.desde.toString(), h.hasta.toString())).toList();
        return new ConfigVista(c.mensajeBienvenida, c.mensajeFuera, c.diasCierre, c.chatHabilitado, c.chatSaludo, sla,
                tramos, c.minutosEspera);
    }

    private static EtiquetaVista vista(Etiqueta e) {
        return new EtiquetaVista(e.id, e.nombre, e.color, e.activa);
    }

    private static RespuestaVista vista(RespuestaRapida r) {
        return new RespuestaVista(r.id, r.atajo, r.texto, r.activa);
    }

    private static PlantillaVista vista(Plantilla p) {
        return new PlantillaVista(p.id, p.nombre, p.idioma, p.parametros, p.descripcion, p.activa);
    }
}
