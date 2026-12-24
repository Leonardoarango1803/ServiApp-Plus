package pe.gestion.reportes.consulta;

import pe.gestion.compartido.api.FuenteReporte;
import pe.gestion.compartido.api.FuenteReporte.Campo;
import pe.gestion.reportes.consulta.Definicion.Columna;

/** Tipo del valor que produce cada columna del reporte. */
public final class Tipos {

    private Tipos() {}

    public static boolean numerico(String tipo) {
        return FuenteReporte.ENTERO.equals(tipo) || FuenteReporte.DECIMAL.equals(tipo)
                || FuenteReporte.DINERO.equals(tipo);
    }

    /** Tipo del resultado de una columna ya validada. */
    public static String resultado(FuenteReporte fuente, Columna c) {
        if (c.formula() != null) return FuenteReporte.DECIMAL;
        if (c.periodo() != null) return FuenteReporte.TEXTO;
        Campo campo = fuente.campo(c.codigo());
        String tipo = campo == null ? FuenteReporte.TEXTO : campo.tipo();
        if (c.agregado() == null) return tipo;
        return agregado(c.agregado(), tipo);
    }

    /** Tipo del resultado de un agregado (también de un total) sobre un valor del tipo dado. */
    public static String agregado(String agregado, String tipo) {
        return switch (agregado) {
            case "CONTEO" -> FuenteReporte.ENTERO;
            case "PROMEDIO" -> FuenteReporte.DINERO.equals(tipo) ? FuenteReporte.DINERO : FuenteReporte.DECIMAL;
            default -> tipo;
        };
    }
}
