package pe.gestion.plataforma.tributos;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.compartido.api.CronogramaTributario;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.persistencia.ConfiguracionPersistencia;
import pe.gestion.compartido.seguridad.UsuarioActual;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.plataforma.control.CambioCronograma;
import pe.gestion.plataforma.control.RepositoriosCronograma.CambioCronogramaRepositorio;
import pe.gestion.plataforma.control.RepositoriosCronograma.VencimientoTributarioRepositorio;
import pe.gestion.plataforma.control.VencimientoTributario;

/**
 * Cronograma de vencimientos de SUNAT que carga el operador de la plataforma: por tipo (MENSUAL o ANUAL), período y
 * grupo (último dígito del RUC 0 a 9, o BC para buenos contribuyentes). Lo leen todas las empresas.
 */
@Service
public class CronogramaServicio implements CronogramaTributario {

    public static final List<String> GRUPOS = List.of("0", "1", "2", "3", "4", "5", "6", "7", "8", "9",
            BUEN_CONTRIBUYENTE);
    private static final Pattern MES = Pattern.compile("^\\d{4}-\\d{2}$");
    private static final Pattern ANIO = Pattern.compile("^\\d{4}$");

    public record PeriodoDatos(Map<String, LocalDate> fechas) {}

    public record CambioVista(String grupo, LocalDate anterior, LocalDate nuevo, UUID registradoPor,
                              OffsetDateTime registradoEn) {}

    public record PeriodoVista(String tipo, String periodo, Map<String, LocalDate> fechas, UUID registradoPor,
                               OffsetDateTime registradoEn, List<CambioVista> cambios) {}

    public record Pendiente(String tipo, String periodo) {}

    public record ErrorFila(int fila, String mensaje) {}

    public record Importacion(int periodos, List<PeriodoVista> registrados) {}

    private final VencimientoTributarioRepositorio vencimientos;
    private final CambioCronogramaRepositorio cambios;

    CronogramaServicio(VencimientoTributarioRepositorio vencimientos, CambioCronogramaRepositorio cambios) {
        this.vencimientos = vencimientos;
        this.cambios = cambios;
    }

    // ---------- Registro ----------

    @Transactional(transactionManager = ConfiguracionPersistencia.TX_CONTROL)
    public PeriodoVista registrar(String tipo, String periodo, PeriodoDatos d) {
        Map<String, LocalDate> fechas = d == null || d.fechas() == null ? Map.of() : d.fechas();
        String t = tipo(tipo);
        validarPeriodo(t, periodo);
        String error = validarFechas(t, periodo, fechas);
        if (error != null) {
            throw ErrorNegocio.validacion("fechas", error);
        }
        guardar(t, periodo, fechas);
        return vista(t, periodo);
    }

    private static String tipo(String tipo) {
        String t = tipo == null ? "" : tipo.trim().toUpperCase();
        if (!MENSUAL.equals(t) && !ANUAL.equals(t)) {
            throw ErrorNegocio.validacion("tipo", "El tipo debe ser MENSUAL o ANUAL");
        }
        return t;
    }

    private static void validarPeriodo(String tipo, String periodo) {
        String error = errorPeriodo(tipo, periodo);
        if (error != null) {
            throw ErrorNegocio.validacion("periodo", error);
        }
    }

    private static String errorPeriodo(String tipo, String periodo) {
        if (periodo == null) {
            return "Indique el período";
        }
        if (MENSUAL.equals(tipo)) {
            if (!MES.matcher(periodo).matches()) return "El período MENSUAL es YYYY-MM";
            try {
                YearMonth.parse(periodo);
            } catch (DateTimeParseException e) {
                return "Período inválido: " + periodo;
            }
            return null;
        }
        return ANIO.matcher(periodo).matches() ? null : "El ejercicio ANUAL es YYYY";
    }

    /** Último día del período: fin de mes en MENSUAL, 31 de diciembre en ANUAL. */
    static LocalDate cierre(String tipo, String periodo) {
        return MENSUAL.equals(tipo) ? YearMonth.parse(periodo).atEndOfMonth()
                : LocalDate.of(Integer.parseInt(periodo), 12, 31);
    }

    private static String validarFechas(String tipo, String periodo, Map<String, LocalDate> fechas) {
        for (String g : fechas.keySet()) {
            if (!GRUPOS.contains(g)) return "Grupo desconocido: " + g + " (use 0 a 9 y BC)";
        }
        LocalDate cierre = cierre(tipo, periodo);
        for (String g : GRUPOS) {
            LocalDate f = fechas.get(g);
            String nombre = BUEN_CONTRIBUYENTE.equals(g) ? "buenos contribuyentes" : "el dígito " + g;
            if (f == null) return "Falta la fecha de " + nombre;
            if (!f.isAfter(cierre)) {
                return "La fecha de " + nombre + " (" + f + ") debe ser posterior al cierre del período (" + cierre + ")";
            }
            if (f.isAfter(cierre.plusYears(1))) {
                return "La fecha de " + nombre + " (" + f + ") está a más de un año del cierre del período";
            }
        }
        return null;
    }

    private void guardar(String tipo, String periodo, Map<String, LocalDate> fechas) {
        UUID usuario = UsuarioActual.id().orElse(null);
        Map<String, VencimientoTributario> actuales = vencimientos.findByTipoAndPeriodo(tipo, periodo).stream()
                .collect(Collectors.toMap(VencimientoTributario::getGrupo, v -> v));
        for (String g : GRUPOS) {
            LocalDate f = fechas.get(g);
            VencimientoTributario v = actuales.get(g);
            if (v == null) {
                vencimientos.save(new VencimientoTributario(tipo, periodo, g, f, usuario));
            } else if (!v.getVencimiento().equals(f)) {
                cambios.save(new CambioCronograma(v, f, usuario));
                v.cambiar(f, usuario);
            }
        }
        vencimientos.flush();
    }

    // ---------- Importación ----------

    /** Importa un CSV con columnas tipo,periodo,d0..d9,bc: valida todas las filas y registra todo o nada. */
    @Transactional(transactionManager = ConfiguracionPersistencia.TX_CONTROL)
    public Importacion importar(String csv) {
        if (csv == null || csv.isBlank()) {
            throw ErrorNegocio.validacion("archivo", "El archivo está vacío");
        }
        String[] lineas = csv.replace("\r", "").split("\n");
        List<ErrorFila> errores = new ArrayList<>();
        Map<String, Object[]> filas = new LinkedHashMap<>();
        for (int i = 0; i < lineas.length; i++) {
            int fila = i + 1;
            String linea = lineas[i].trim();
            if (linea.isEmpty() || (i == 0 && linea.toLowerCase().startsWith("tipo"))) continue;
            String[] c = linea.split("[,;]", -1);
            if (c.length != 13) {
                errores.add(new ErrorFila(fila, "Se esperaban 13 columnas (tipo, periodo, d0 a d9, bc) y hay " + c.length));
                continue;
            }
            String t = c[0].trim().toUpperCase();
            String periodo = c[1].trim();
            if (!MENSUAL.equals(t) && !ANUAL.equals(t)) {
                errores.add(new ErrorFila(fila, "El tipo debe ser MENSUAL o ANUAL"));
                continue;
            }
            String ep = errorPeriodo(t, periodo);
            if (ep != null) {
                errores.add(new ErrorFila(fila, ep));
                continue;
            }
            Map<String, LocalDate> fechas = new HashMap<>();
            String ef = null;
            for (int g = 0; g < GRUPOS.size(); g++) {
                String valor = c[g + 2].trim();
                try {
                    fechas.put(GRUPOS.get(g), LocalDate.parse(valor));
                } catch (DateTimeParseException e) {
                    ef = "Fecha inválida \"" + valor + "\" en la columna " + (g < 10 ? "d" + g : "bc");
                    break;
                }
            }
            if (ef == null) ef = validarFechas(t, periodo, fechas);
            if (ef != null) {
                errores.add(new ErrorFila(fila, ef));
                continue;
            }
            if (filas.put(t + "|" + periodo, new Object[] {t, periodo, fechas}) != null) {
                errores.add(new ErrorFila(fila, "El período " + t + " " + periodo + " está repetido en el archivo"));
            }
        }
        if (!errores.isEmpty()) {
            throw ErrorNegocio.validacion("archivo", "El archivo tiene " + errores.size()
                    + " fila(s) con error; no se registró nada").con("errores", errores);
        }
        if (filas.isEmpty()) {
            throw ErrorNegocio.validacion("archivo", "El archivo no tiene períodos");
        }
        List<PeriodoVista> r = new ArrayList<>();
        for (Object[] f : filas.values()) {
            @SuppressWarnings("unchecked")
            Map<String, LocalDate> fechas = (Map<String, LocalDate>) f[2];
            guardar((String) f[0], (String) f[1], fechas);
            r.add(vista((String) f[0], (String) f[1]));
        }
        return new Importacion(r.size(), r);
    }

    // ---------- Consultas ----------

    @Transactional(transactionManager = ConfiguracionPersistencia.TX_CONTROL, readOnly = true)
    public List<PeriodoVista> anio(int anio) {
        Set<String> vistos = new HashSet<>();
        List<PeriodoVista> r = new ArrayList<>();
        for (VencimientoTributario v : vencimientos.porPeriodo(anio + "%")) {
            if (vistos.add(v.getTipo() + "|" + v.getPeriodo())) {
                r.add(vista(v.getTipo(), v.getPeriodo()));
            }
        }
        r.sort(Comparator.comparing(PeriodoVista::tipo).reversed().thenComparing(PeriodoVista::periodo));
        return r;
    }

    /**
     * Períodos sin cronograma: los MENSUALES desde enero del año de la fecha hasta dos meses después, y los ejercicios
     * ANUALES del año anterior y, si esos dos meses llegan al año siguiente, del año de la fecha.
     */
    @Transactional(transactionManager = ConfiguracionPersistencia.TX_CONTROL, readOnly = true)
    public List<Pendiente> pendientes(LocalDate fecha) {
        LocalDate f = fecha == null ? Fechas.hoy() : fecha;
        YearMonth hasta = YearMonth.from(f).plusMonths(2);
        List<String> meses = new ArrayList<>();
        for (YearMonth m = YearMonth.of(f.getYear(), 1); !m.isAfter(hasta); m = m.plusMonths(1)) {
            meses.add(m.toString());
        }
        List<String> anios = new ArrayList<>();
        for (int a = f.getYear() - 1; a < hasta.getYear(); a++) {
            anios.add(String.valueOf(a));
        }
        Set<String> cargadosMes = vencimientos.findByTipoAndPeriodoIn(MENSUAL, meses).stream()
                .map(VencimientoTributario::getPeriodo).collect(Collectors.toSet());
        Set<String> cargadosAnio = vencimientos.findByTipoAndPeriodoIn(ANUAL, anios).stream()
                .map(VencimientoTributario::getPeriodo).collect(Collectors.toSet());
        List<Pendiente> r = new ArrayList<>();
        meses.stream().filter(m -> !cargadosMes.contains(m)).forEach(m -> r.add(new Pendiente(MENSUAL, m)));
        anios.stream().filter(a -> !cargadosAnio.contains(a)).forEach(a -> r.add(new Pendiente(ANUAL, a)));
        return r;
    }

    private PeriodoVista vista(String tipo, String periodo) {
        List<VencimientoTributario> filas = vencimientos.findByTipoAndPeriodo(tipo, periodo);
        Map<String, LocalDate> fechas = new LinkedHashMap<>();
        for (String g : GRUPOS) {
            filas.stream().filter(v -> v.getGrupo().equals(g)).findFirst()
                    .ifPresent(v -> fechas.put(g, v.getVencimiento()));
        }
        VencimientoTributario ultimo = filas.stream().max(Comparator.comparing(VencimientoTributario::getRegistradoEn))
                .orElse(null);
        List<CambioVista> cs = cambios.findByTipoAndPeriodoOrderByRegistradoEnAsc(tipo, periodo).stream()
                .map(c -> new CambioVista(c.getGrupo(), c.getVencimientoAnterior(), c.getVencimientoNuevo(),
                        c.getRegistradoPor(), c.getRegistradoEn())).toList();
        return new PeriodoVista(tipo, periodo, fechas, ultimo == null ? null : ultimo.getRegistradoPor(),
                ultimo == null ? null : ultimo.getRegistradoEn(), cs);
    }

    // ---------- Contrato para las empresas ----------

    @Override
    @Transactional(transactionManager = ConfiguracionPersistencia.TX_CONTROL, readOnly = true)
    public Map<String, LocalDate> vencimientos(String tipo, String grupo, String desde, String hasta) {
        Map<String, LocalDate> r = new TreeMap<>();
        for (VencimientoTributario v : vencimientos.deGrupo(tipo, grupo, desde, hasta)) {
            r.put(v.getPeriodo(), v.getVencimiento());
        }
        return r;
    }
}
