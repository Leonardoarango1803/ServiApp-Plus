package pe.gestion.reportes.servicio;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Límites de la ejecución de reportes. Configurables; las pruebas los bajan para ejercitarlos. */
@Component
public class LimitesReportes {

    private volatile int maxGrupos;
    private volatile int tiempoMaximoMs;
    private volatile int maxFilasExportacion;
    private final int maxEjecucionesUsuario;
    private final int maxEjecucionesEmpresa;

    LimitesReportes(@Value("${reportes.max-grupos:5000}") int maxGrupos,
                    @Value("${reportes.tiempo-maximo-ms:30000}") int tiempoMaximoMs,
                    @Value("${reportes.max-filas-exportacion:50000}") int maxFilasExportacion,
                    @Value("${reportes.max-ejecuciones-usuario:2}") int maxEjecucionesUsuario,
                    @Value("${reportes.max-ejecuciones-empresa:4}") int maxEjecucionesEmpresa) {
        this.maxGrupos = maxGrupos;
        this.tiempoMaximoMs = tiempoMaximoMs;
        this.maxFilasExportacion = maxFilasExportacion;
        this.maxEjecucionesUsuario = maxEjecucionesUsuario;
        this.maxEjecucionesEmpresa = maxEjecucionesEmpresa;
    }

    public int maxGrupos() { return maxGrupos; }
    public int tiempoMaximoMs() { return tiempoMaximoMs; }
    public int maxFilasExportacion() { return maxFilasExportacion; }
    /** Reportes que un usuario puede tener corriendo a la vez (ejecución, vista previa o exportación). */
    public int maxEjecucionesUsuario() { return maxEjecucionesUsuario; }
    /** Reportes que una empresa puede tener corriendo a la vez. */
    public int maxEjecucionesEmpresa() { return maxEjecucionesEmpresa; }

    public void cambiar(int maxGrupos, int tiempoMaximoMs, int maxFilasExportacion) {
        this.maxGrupos = maxGrupos;
        this.tiempoMaximoMs = tiempoMaximoMs;
        this.maxFilasExportacion = maxFilasExportacion;
    }
}
