package pe.gestion.notificaciones.tributos;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;
import java.util.UUID;

/**
 * Calendario tributario calculado: obligaciones por período según el historial de regímenes, el perfil, el cronograma
 * de la plataforma y las declaraciones vigentes, evaluado en una fecha. No guarda nada.
 */
public final class CalendarioTributario {

    public static final String CUOTA_NRUS = "CUOTA_NRUS";
    /** Primer mes del calendario: un régimen guardado con un inicio anterior se calcula desde aquí. */
    public static final YearMonth PRIMER_MES = YearMonth.of(2000, 1);
    public static final String IGV_RENTA = "IGV_RENTA";
    public static final String PLAME = "PLAME";
    public static final String RENTA_ANUAL = "RENTA_ANUAL";

    public static final String PENDIENTE = "PENDIENTE";
    public static final String VENCIDA = "VENCIDA";
    public static final String PRESENTADA = "PRESENTADA";
    public static final String SIN_CRONOGRAMA = "SIN_CRONOGRAMA";

    /** Una marca de presentada vigente. */
    public record Marca(UUID id, LocalDate presentadaEn, String numeroOrden, String nota) {}

    /** Una obligación del calendario. La marca es nula si no está presentada. */
    public record Obligacion(String obligacion, String periodo, String regimen, LocalDate vencimiento, String estado,
                             Marca marca, boolean fueraDePlazo) {

        public String titulo() {
            return nombre(obligacion) + " " + periodo;
        }
    }

    /** Datos de entrada del cálculo. Los regímenes van por mes desde el que rigen. */
    public record Entrada(NavigableMap<YearMonth, String> regimenes, boolean plame,
                          Map<String, LocalDate> mensual, Map<String, LocalDate> anual,
                          Map<String, Marca> marcas) {}

    private CalendarioTributario() {}

    public static String nombre(String obligacion) {
        return switch (obligacion) {
            case CUOTA_NRUS -> "Cuota NRUS";
            case IGV_RENTA -> "IGV-Renta";
            case PLAME -> "PLAME";
            case RENTA_ANUAL -> "Renta anual";
            default -> obligacion;
        };
    }

    public static String clave(String obligacion, String periodo) {
        return obligacion + "|" + periodo;
    }

    /** Régimen que rige en un mes, o nulo si el mes es anterior al perfil. */
    public static String regimenEn(NavigableMap<YearMonth, String> regimenes, YearMonth mes) {
        Map.Entry<YearMonth, String> e = regimenes.floorEntry(mes);
        return e == null ? null : e.getValue();
    }

    /** Obligaciones que corresponden a un período mensual según su régimen. */
    public static List<String> obligacionesMensuales(String regimen, boolean plame) {
        List<String> r = new ArrayList<>();
        r.add("NRUS".equals(regimen) ? CUOTA_NRUS : IGV_RENTA);
        if (plame) r.add(PLAME);
        return r;
    }

    /** La renta anual corresponde si el régimen de diciembre del ejercicio es RMT o GENERAL. */
    public static boolean tieneRentaAnual(NavigableMap<YearMonth, String> regimenes, int anio) {
        String dic = regimenEn(regimenes, YearMonth.of(anio, 12));
        return "RMT".equals(dic) || "GENERAL".equals(dic);
    }

    /**
     * Calcula el calendario: desde el primer mes del perfil hasta el último período con cronograma (a lo más diciembre
     * del año siguiente, y el ejercicio del año en curso), más los períodos ya cerrados sin cronograma.
     */
    public static List<Obligacion> calcular(Entrada en, LocalDate hoy) {
        List<Obligacion> r = new ArrayList<>();
        if (en.regimenes().isEmpty()) return r;
        YearMonth primero = en.regimenes().firstKey().isBefore(PRIMER_MES) ? PRIMER_MES : en.regimenes().firstKey();
        YearMonth ultimoCerrado = YearMonth.from(hoy).minusMonths(1);
        YearMonth tope = YearMonth.of(hoy.getYear() + 1, 12);
        YearMonth ultimoCargado = en.mensual().keySet().stream().map(YearMonth::parse).filter(m -> !m.isAfter(tope))
                .max(Comparator.naturalOrder()).orElse(primero.minusMonths(1));
        YearMonth hasta = ultimoCargado.isAfter(ultimoCerrado) ? ultimoCargado : ultimoCerrado;
        for (YearMonth m = primero; !m.isAfter(hasta); m = m.plusMonths(1)) {
            String periodo = m.toString();
            LocalDate venc = en.mensual().get(periodo);
            if (venc == null && !m.isBefore(YearMonth.from(hoy))) continue;
            String regimen = regimenEn(en.regimenes(), m);
            for (String o : obligacionesMensuales(regimen, en.plame())) {
                r.add(obligacion(o, periodo, regimen, venc, en.marcas(), hoy));
            }
        }
        int ultimoAnio = en.anual().keySet().stream().mapToInt(Integer::parseInt).filter(a -> a <= hoy.getYear())
                .max().orElse(0);
        ultimoAnio = Math.max(ultimoAnio, hoy.getYear() - 1);
        for (int a = primero.getYear(); a <= ultimoAnio; a++) {
            if (!tieneRentaAnual(en.regimenes(), a)) continue;
            String periodo = String.valueOf(a);
            LocalDate venc = en.anual().get(periodo);
            if (venc == null && a >= hoy.getYear()) continue;
            r.add(obligacion(RENTA_ANUAL, periodo, regimenEn(en.regimenes(), YearMonth.of(a, 12)), venc,
                    en.marcas(), hoy));
        }
        r.sort(Comparator.comparing((Obligacion o) -> o.vencimiento() == null ? LocalDate.MAX : o.vencimiento())
                .thenComparing(Obligacion::periodo).thenComparing(Obligacion::obligacion));
        return r;
    }

    private static Obligacion obligacion(String o, String periodo, String regimen, LocalDate venc,
                                         Map<String, Marca> marcas, LocalDate hoy) {
        Marca marca = marcas.get(clave(o, periodo));
        String estado;
        if (marca != null) estado = PRESENTADA;
        else if (venc == null) estado = SIN_CRONOGRAMA;
        else if (hoy.isAfter(venc)) estado = VENCIDA;
        else estado = PENDIENTE;
        boolean fuera = marca != null && venc != null && marca.presentadaEn().isAfter(venc);
        return new Obligacion(o, periodo, regimen, venc, estado, marca, fuera);
    }

    public static NavigableMap<YearMonth, String> mapa(Map<YearMonth, String> regimenes) {
        return new TreeMap<>(regimenes);
    }
}
