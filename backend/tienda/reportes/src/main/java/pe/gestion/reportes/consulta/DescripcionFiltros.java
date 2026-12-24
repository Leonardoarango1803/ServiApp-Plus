package pe.gestion.reportes.consulta;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import pe.gestion.compartido.api.FuenteReporte;
import pe.gestion.compartido.api.FuenteReporte.Campo;
import pe.gestion.reportes.consulta.Definicion.Filtro;

/** Descripción legible de los filtros aplicados, con las fechas relativas ya resueltas (para el PDF). */
public final class DescripcionFiltros {

    private DescripcionFiltros() {}

    public static List<String> describir(FuenteReporte fuente, List<Filtro> filtros, LocalDate hoy) {
        List<String> lineas = new ArrayList<>();
        for (Filtro f : filtros) {
            Campo campo = fuente.campo(f.campo());
            String etiqueta = campo == null ? f.campo() : campo.etiqueta();
            lineas.add(etiqueta + ": " + condicion(f, hoy));
        }
        return lineas;
    }

    private static String condicion(Filtro f, LocalDate hoy) {
        return switch (f.operador()) {
            case ValidadorDefinicion.IGUAL -> String.valueOf(f.valor());
            case ValidadorDefinicion.DISTINTO -> "distinto de " + f.valor();
            case ValidadorDefinicion.EN_LISTA -> f.valores().stream().map(String::valueOf)
                    .collect(Collectors.joining(", "));
            case ValidadorDefinicion.VACIO -> "vacío";
            case ValidadorDefinicion.NO_VACIO -> "no vacío";
            case ValidadorDefinicion.CONTIENE -> "contiene \"" + f.valor() + "\"";
            case ValidadorDefinicion.EMPIEZA -> "empieza con \"" + f.valor() + "\"";
            case ValidadorDefinicion.MAYOR -> "mayor que " + f.valor();
            case ValidadorDefinicion.MAYOR_IGUAL -> "desde " + f.valor();
            case ValidadorDefinicion.MENOR -> "menor que " + f.valor();
            case ValidadorDefinicion.MENOR_IGUAL -> "hasta " + f.valor();
            case ValidadorDefinicion.ENTRE -> "del " + f.valores().get(0) + " al " + f.valores().get(1);
            case ValidadorDefinicion.RELATIVO -> {
                FechasRelativas.Rango r = FechasRelativas.resolver(f.relativo(), f.dias(), hoy);
                yield "del " + r.desde() + " al " + r.hasta() + " (" + nombre(f.relativo(), f.dias()) + ")";
            }
            default -> f.operador();
        };
    }

    private static String nombre(String relativo, Integer dias) {
        return switch (relativo) {
            case FechasRelativas.HOY -> "hoy";
            case FechasRelativas.AYER -> "ayer";
            case FechasRelativas.ULTIMOS_N_DIAS -> "últimos " + dias + " días";
            case FechasRelativas.SEMANA_ACTUAL -> "semana actual";
            case FechasRelativas.SEMANA_ANTERIOR -> "semana anterior";
            case FechasRelativas.MES_ACTUAL -> "mes actual";
            case FechasRelativas.MES_ANTERIOR -> "mes anterior";
            default -> "año actual";
        };
    }
}
