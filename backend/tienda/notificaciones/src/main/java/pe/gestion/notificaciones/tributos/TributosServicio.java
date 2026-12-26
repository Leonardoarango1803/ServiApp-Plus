package pe.gestion.notificaciones.tributos;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.compartido.api.CronogramaTributario;
import pe.gestion.compartido.api.EmpresaActual;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.seguridad.UsuarioActual;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.notificaciones.datos.Declaracion;
import pe.gestion.notificaciones.datos.PerfilTributario;
import pe.gestion.notificaciones.datos.RegimenTributario;
import pe.gestion.notificaciones.datos.RepositoriosNotificaciones.DeclaracionRepositorio;
import pe.gestion.notificaciones.datos.RepositoriosNotificaciones.PerfilRepositorio;
import pe.gestion.notificaciones.datos.RepositoriosNotificaciones.RegimenRepositorio;
import pe.gestion.notificaciones.tributos.CalendarioTributario.Entrada;
import pe.gestion.notificaciones.tributos.CalendarioTributario.Marca;
import pe.gestion.notificaciones.tributos.CalendarioTributario.Obligacion;

/** Perfil tributario de la empresa, calendario de obligaciones calculado y marcas de declaraciones presentadas. */
@Service
public class TributosServicio {

    public static final Set<String> REGIMENES = Set.of("NRUS", "RER", "RMT", "GENERAL");
    private static final String VIGENTE = "VIGENTE";

    public record PerfilDatos(String regimen, String desde, String nota, Boolean buenContribuyente, Boolean plame) {}

    public record RegimenVista(String desde, String regimen, String nota, String estado, UUID usuarioId,
                               OffsetDateTime registradoEn) {}

    public record PerfilVista(boolean configurado, String ruc, String grupo, String regimenActual,
                              boolean buenContribuyente, boolean plame, List<RegimenVista> regimenes,
                              List<RegimenVista> historial) {}

    public record HistorialMarca(LocalDate presentadaEn, String numeroOrden, String motivo, UUID deshechaPor,
                                 OffsetDateTime deshechaEn) {}

    public record ObligacionVista(String obligacion, String nombre, String periodo, String regimen,
                                  LocalDate vencimiento, String estado, UUID declaracionId, LocalDate presentadaEn,
                                  String numeroOrden, String nota, boolean fueraDePlazo,
                                  List<HistorialMarca> historial) {}

    public record Calendario(String grupo, String regimenActual, LocalDate hoy, List<ObligacionVista> obligaciones) {}

    public record DeclaracionDatos(String obligacion, String periodo, LocalDate fecha, String numeroOrden,
                                   String nota) {}

    public record Anulacion(String motivo) {}

    private final RegimenRepositorio regimenes;
    private final PerfilRepositorio perfiles;
    private final DeclaracionRepositorio declaraciones;
    private final CronogramaTributario cronograma;
    private final EmpresaActual empresa;

    TributosServicio(RegimenRepositorio regimenes, PerfilRepositorio perfiles, DeclaracionRepositorio declaraciones,
                     CronogramaTributario cronograma, EmpresaActual empresa) {
        this.regimenes = regimenes;
        this.perfiles = perfiles;
        this.declaraciones = declaraciones;
        this.cronograma = cronograma;
        this.empresa = empresa;
    }

    // ---------- Perfil ----------

    @Transactional(readOnly = true)
    public PerfilVista perfil() {
        return vistaPerfil();
    }

    @Transactional
    public PerfilVista actualizarPerfil(PerfilDatos d) {
        if (d == null) throw ErrorNegocio.validacion("perfil", "Indique los datos del perfil");
        UUID usuario = UsuarioActual.id().orElse(null);
        boolean hayRegimen = !regimenes.findByEstadoOrderByDesdeAsc(VIGENTE).isEmpty();
        if (d.regimen() != null || d.desde() != null) {
            registrarRegimen(d, usuario);
        } else if (!hayRegimen) {
            throw ErrorNegocio.validacion("regimen", "Indique el régimen y el período desde el que rige");
        }
        PerfilTributario p = perfiles.findById((short) 1).orElseGet(PerfilTributario::new);
        if (d.buenContribuyente() != null) p.setBuenContribuyente(d.buenContribuyente());
        if (d.plame() != null) p.setPlame(d.plame());
        p.setUsuarioId(usuario);
        p.setActualizadoEn(OffsetDateTime.now());
        perfiles.save(p);
        return vistaPerfil();
    }

    private void registrarRegimen(PerfilDatos d, UUID usuario) {
        String regimen = d.regimen() == null ? "" : d.regimen().trim().toUpperCase();
        if (!REGIMENES.contains(regimen)) {
            throw ErrorNegocio.validacion("regimen", "El régimen debe ser NRUS, RER, RMT o GENERAL");
        }
        YearMonth desde = mes(d.desde(), "desde");
        // Acotado para que el calendario no recorra siglos (cambio limitar-rangos-y-ejecuciones).
        YearMonth maximo = YearMonth.from(Fechas.hoy()).plusMonths(12);
        if (desde.isBefore(CalendarioTributario.PRIMER_MES) || desde.isAfter(maximo)) {
            throw ErrorNegocio.validacion("desde", "El régimen rige desde un mes entre "
                    + CalendarioTributario.PRIMER_MES + " y " + maximo);
        }
        String ruc = empresa.datos().ruc();
        if ("NRUS".equals(regimen) && ruc != null && ruc.startsWith("20")) {
            throw ErrorNegocio.validacion("regimen", "Una empresa con RUC 20 no puede estar en el NRUS");
        }
        declaraciones.ultimoPeriodoMensual().ifPresent(ultimo -> {
            if (!desde.isAfter(YearMonth.parse(ultimo))) {
                throw ErrorNegocio.conflicto("Ya hay declaraciones presentadas hasta el período " + ultimo
                        + "; el cambio de régimen debe empezar después").con("periodo", ultimo);
            }
        });
        LocalDate fecha = desde.atDay(1);
        for (RegimenTributario r : regimenes.findByEstadoOrderByDesdeAsc(VIGENTE)) {
            if (r.getDesde().equals(fecha)) {
                r.setEstado("REEMPLAZADO");
                regimenes.saveAndFlush(r);
            }
        }
        RegimenTributario nuevo = new RegimenTributario();
        nuevo.setDesde(fecha);
        nuevo.setRegimen(regimen);
        nuevo.setNota(d.nota());
        nuevo.setUsuarioId(usuario);
        regimenes.save(nuevo);
    }

    private static YearMonth mes(String valor, String campo) {
        if (valor == null || !valor.matches("^\\d{4}-\\d{2}$")) {
            throw ErrorNegocio.validacion(campo, "El período es YYYY-MM");
        }
        try {
            return YearMonth.parse(valor);
        } catch (DateTimeParseException e) {
            throw ErrorNegocio.validacion(campo, "Período inválido: " + valor);
        }
    }

    private PerfilVista vistaPerfil() {
        List<RegimenTributario> vigentes = regimenes.findByEstadoOrderByDesdeAsc(VIGENTE);
        PerfilTributario p = perfiles.findById((short) 1).orElse(null);
        String ruc = empresa.datos().ruc();
        boolean bc = p != null && p.isBuenContribuyente();
        NavigableMap<YearMonth, String> mapa = mapa(vigentes);
        String actual = vigentes.isEmpty() ? null
                : CalendarioTributario.regimenEn(mapa, YearMonth.from(Fechas.hoy()));
        return new PerfilVista(!vigentes.isEmpty(), ruc, grupo(ruc, bc), actual, bc, p != null && p.isPlame(),
                vigentes.stream().map(TributosServicio::vista).toList(),
                regimenes.findAllByOrderByRegistradoEnAsc().stream().map(TributosServicio::vista).toList());
    }

    private static RegimenVista vista(RegimenTributario r) {
        return new RegimenVista(YearMonth.from(r.getDesde()).toString(), r.getRegimen(), r.getNota(), r.getEstado(),
                r.getUsuarioId(), r.getRegistradoEn());
    }

    private static NavigableMap<YearMonth, String> mapa(List<RegimenTributario> vigentes) {
        NavigableMap<YearMonth, String> m = new TreeMap<>();
        vigentes.forEach(r -> m.put(YearMonth.from(r.getDesde()), r.getRegimen()));
        return m;
    }

    public static String grupo(String ruc, boolean buenContribuyente) {
        if (buenContribuyente) return CronogramaTributario.BUEN_CONTRIBUYENTE;
        return ruc == null || ruc.isEmpty() ? "0" : ruc.substring(ruc.length() - 1);
    }

    // ---------- Calendario ----------

    /** Obligaciones calculadas en la fecha indicada; vacío si la empresa no tiene perfil. */
    @Transactional(readOnly = true)
    public List<Obligacion> obligaciones(LocalDate hoy) {
        List<RegimenTributario> vigentes = regimenes.findByEstadoOrderByDesdeAsc(VIGENTE);
        if (vigentes.isEmpty()) return List.of();
        return CalendarioTributario.calcular(entrada(vigentes), hoy);
    }

    private Entrada entrada(List<RegimenTributario> vigentes) {
        PerfilTributario p = perfiles.findById((short) 1).orElse(null);
        boolean bc = p != null && p.isBuenContribuyente();
        String g = grupo(empresa.datos().ruc(), bc);
        NavigableMap<YearMonth, String> mapa = mapa(vigentes);
        YearMonth primero = mapa.firstKey();
        Map<String, LocalDate> mensual = cronograma.vencimientos(CronogramaTributario.MENSUAL, g,
                primero.toString(), "9999-12");
        Map<String, LocalDate> anual = cronograma.vencimientos(CronogramaTributario.ANUAL, g,
                String.valueOf(primero.getYear()), "9999");
        Map<String, Marca> marcas = new HashMap<>();
        for (Declaracion d : declaraciones.findByEstado(VIGENTE)) {
            marcas.put(CalendarioTributario.clave(d.getObligacion(), d.getPeriodo()),
                    new Marca(d.getId(), d.getPresentadaEn(), d.getNumeroOrden(), d.getNota()));
        }
        return new Entrada(mapa, p != null && p.isPlame(), mensual, anual, marcas);
    }

    @Transactional(readOnly = true)
    public Calendario calendario(Integer anio, String obligacion, String estado) {
        List<RegimenTributario> vigentes = regimenes.findByEstadoOrderByDesdeAsc(VIGENTE);
        if (vigentes.isEmpty()) {
            throw ErrorNegocio.regla("PERFIL_TRIBUTARIO_FALTANTE",
                    "Registre el régimen tributario de la empresa para ver su calendario");
        }
        LocalDate hoy = Fechas.hoy();
        Entrada en = entrada(vigentes);
        Map<String, List<HistorialMarca>> historial = new HashMap<>();
        declaraciones.findByEstado("DESHECHA").stream()
                .sorted(Comparator.comparing(Declaracion::getRegistradoEn))
                .forEach(d -> historial.computeIfAbsent(CalendarioTributario.clave(d.getObligacion(), d.getPeriodo()),
                        k -> new ArrayList<>()).add(new HistorialMarca(d.getPresentadaEn(), d.getNumeroOrden(),
                        d.getMotivo(), d.getDeshechaPor(), d.getDeshechaEn())));
        List<ObligacionVista> r = new ArrayList<>();
        for (Obligacion o : CalendarioTributario.calcular(en, hoy)) {
            if (anio != null && !o.periodo().startsWith(String.valueOf(anio))) continue;
            if (obligacion != null && !obligacion.isBlank() && !o.obligacion().equalsIgnoreCase(obligacion)) continue;
            if (estado != null && !estado.isBlank() && !o.estado().equalsIgnoreCase(estado)) continue;
            Marca m = o.marca();
            r.add(new ObligacionVista(o.obligacion(), CalendarioTributario.nombre(o.obligacion()), o.periodo(),
                    o.regimen(), o.vencimiento(), o.estado(), m == null ? null : m.id(),
                    m == null ? null : m.presentadaEn(), m == null ? null : m.numeroOrden(),
                    m == null ? null : m.nota(), o.fueraDePlazo(),
                    historial.getOrDefault(CalendarioTributario.clave(o.obligacion(), o.periodo()), List.of())));
        }
        String g = grupo(empresa.datos().ruc(), perfiles.findById((short) 1).map(PerfilTributario::isBuenContribuyente)
                .orElse(false));
        return new Calendario(g, CalendarioTributario.regimenEn(en.regimenes(), YearMonth.from(hoy)), hoy, r);
    }

    // ---------- Declaraciones ----------

    @Transactional
    public ObligacionVista marcar(DeclaracionDatos d) {
        if (d == null || d.obligacion() == null || d.periodo() == null) {
            throw ErrorNegocio.validacion("obligacion", "Indique la obligación y el período");
        }
        LocalDate hoy = Fechas.hoy();
        if (d.fecha() == null) throw ErrorNegocio.validacion("fecha", "Indique la fecha de presentación");
        if (d.fecha().isAfter(hoy)) throw ErrorNegocio.validacion("fecha", "La fecha de presentación no puede ser futura");
        String obligacion = d.obligacion().trim().toUpperCase();
        Obligacion o = obligaciones(hoy).stream()
                .filter(x -> x.obligacion().equals(obligacion) && x.periodo().equals(d.periodo().trim()))
                .findFirst().orElseThrow(() -> ErrorNegocio.validacion("obligacion",
                        "La empresa no tiene la obligación " + obligacion + " en el período " + d.periodo()));
        if (o.marca() != null) {
            throw ErrorNegocio.conflicto("La obligación ya está marcada como presentada").con("declaracionId", o.marca().id());
        }
        Declaracion dec = new Declaracion();
        dec.setObligacion(obligacion);
        dec.setPeriodo(o.periodo());
        dec.setPresentadaEn(d.fecha());
        dec.setNumeroOrden(blanco(d.numeroOrden()));
        dec.setNota(blanco(d.nota()));
        dec.setUsuarioId(UsuarioActual.id().orElse(null));
        declaraciones.saveAndFlush(dec);
        return obligacionVista(obligacion, o.periodo());
    }

    @Transactional
    public ObligacionVista deshacer(UUID id, Anulacion a) {
        String motivo = a == null ? null : blanco(a.motivo());
        if (motivo == null) throw ErrorNegocio.validacion("motivo", "Indique el motivo");
        Declaracion d = declaraciones.findById(id)
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Declaración no encontrada"));
        if (!VIGENTE.equals(d.getEstado())) throw ErrorNegocio.conflicto("La marca ya fue deshecha");
        d.setEstado("DESHECHA");
        d.setMotivo(motivo);
        d.setDeshechaPor(UsuarioActual.id().orElse(null));
        d.setDeshechaEn(OffsetDateTime.now());
        declaraciones.saveAndFlush(d);
        return obligacionVista(d.getObligacion(), d.getPeriodo());
    }

    private ObligacionVista obligacionVista(String obligacion, String periodo) {
        return calendario(null, obligacion, null).obligaciones().stream()
                .filter(o -> o.periodo().equals(periodo)).findFirst().orElseThrow();
    }

    private static String blanco(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
