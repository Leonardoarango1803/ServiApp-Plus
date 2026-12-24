package pe.gestion.plataforma.respaldos;

import org.springframework.stereotype.Component;

import pe.gestion.plataforma.control.Repositorios.ParametroGlobalRepositorio;

/** Parámetros globales de respaldos, restauración y baja, acotados a sus rangos. */
@Component
public class ParametrosRespaldo {

    public static final String RESPALDOS_RETENCION_DIAS = "RESPALDOS_RETENCION_DIAS";
    public static final String RESTAURACION_RETENCION_DIAS = "RESTAURACION_RETENCION_DIAS";
    public static final String DIAS_RETIRO_DATOS = "DIAS_RETIRO_DATOS";
    public static final String DIAS_VENCIDA_PARA_BAJA = "DIAS_VENCIDA_PARA_BAJA";

    private final ParametroGlobalRepositorio globales;

    ParametrosRespaldo(ParametroGlobalRepositorio globales) {
        this.globales = globales;
    }

    private int entero(String codigo, int defecto, int minimo, int maximo) {
        return globales.findById(codigo).map(g -> {
            try {
                return Math.max(minimo, Math.min(maximo, Integer.parseInt(g.getValor().trim())));
            } catch (NumberFormatException e) {
                return defecto;
            }
        }).orElse(defecto);
    }

    public int retencionRespaldos() { return entero(RESPALDOS_RETENCION_DIAS, 14, 3, 365); }

    public int retencionRestauracion() { return entero(RESTAURACION_RETENCION_DIAS, 7, 1, 30); }

    public int diasRetiro() { return entero(DIAS_RETIRO_DATOS, 30, 7, 90); }

    public int diasVencidaParaBaja() { return entero(DIAS_VENCIDA_PARA_BAJA, 180, 0, 730); }
}
