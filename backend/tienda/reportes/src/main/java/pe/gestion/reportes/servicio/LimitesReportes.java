package pe.gestion.reportes.servicio;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Límites de la ejecución de reportes. Configurables; las pruebas los bajan para ejercitarlos. */
@Component
public class LimitesReportes {

    private volatile int maxGrupos;
    private volatile int tiempoMaximoMs;
    private volatile int maxFilasExportacion;

    LimitesReportes(@Value("${reportes.max-grupos:5000}") int maxGrupos,
                    @Value("${reportes.tiempo-maximo-ms:30000}") int tiempoMaximoMs,
                    @Value("${reportes.max-filas-exportacion:50000}") int maxFilasExportacion) {
        this.maxGrupos = maxGrupos;
        this.tiempoMaximoMs = tiempoMaximoMs;
        this.maxFilasExportacion = maxFilasExportacion;
    }

    public int maxGrupos() { return maxGrupos; }
    public int tiempoMaximoMs() { return tiempoMaximoMs; }
    public int maxFilasExportacion() { return maxFilasExportacion; }

    public void cambiar(int maxGrupos, int tiempoMaximoMs, int maxFilasExportacion) {
        this.maxGrupos = maxGrupos;
        this.tiempoMaximoMs = tiempoMaximoMs;
        this.maxFilasExportacion = maxFilasExportacion;
    }
}
