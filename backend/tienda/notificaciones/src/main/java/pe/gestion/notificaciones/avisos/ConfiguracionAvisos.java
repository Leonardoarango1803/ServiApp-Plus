package pe.gestion.notificaciones.avisos;

import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import pe.gestion.compartido.api.FuenteVencimientos;
import pe.gestion.compartido.api.Parametros;
import pe.gestion.compartido.error.ErrorNegocio;

/** Hora del resumen diario y días de anticipación por fuente de la empresa, guardados como parámetros. */
@Service
public class ConfiguracionAvisos {

    public static final List<String> FUENTES = List.of(FuenteVencimientos.GASTO_FIJO, FuenteVencimientos.ALQUILER,
            FuenteVencimientos.PRESTAMO, FuenteVencimientos.CUENTA_POR_PAGAR, FuenteVencimientos.CUENTA_POR_COBRAR,
            FuenteVencimientos.TRIBUTO, FuenteVencimientos.SUSCRIPCION);
    public static final int MAXIMO = 30;
    static final LocalTime HORA_DEFECTO = LocalTime.of(7, 0);

    public record Configuracion(String horaResumen, Map<String, Integer> anticipacion) {}

    private static final ObjectMapper JSON = new ObjectMapper();

    private final Parametros parametros;

    ConfiguracionAvisos(Parametros parametros) {
        this.parametros = parametros;
    }

    public static int defecto(String fuente) {
        // La fuente de fechas especiales aplica su propia anticipación (DIAS_AVISO_FECHA_ESPECIAL).
        if (FuenteVencimientos.FECHA_ESPECIAL.equals(fuente)) return MAXIMO;
        // La baja automática próxima se avisa desde 30 días antes.
        if (FuenteVencimientos.BAJA_EMPRESA.equals(fuente)) return MAXIMO;
        // Facturación ya elige qué avisar (rechazos y plazos por vencer): se muestra todo lo que entrega.
        if (FuenteVencimientos.COMPROBANTE.equals(fuente)) return MAXIMO;
        if (FuenteVencimientos.SUSCRIPCION.equals(fuente)) return 7;
        // Un ticket se avisa desde el día en que vence su plazo de resolución.
        if (FuenteVencimientos.TICKET_ATENCION.equals(fuente)) return 0;
        return FuenteVencimientos.TRIBUTO.equals(fuente) ? 5 : 3;
    }

    /** Días de anticipación por fuente: lo configurado sobre los valores por defecto. */
    public Map<String, Integer> anticipacion() {
        Map<String, Integer> r = new LinkedHashMap<>();
        FUENTES.forEach(f -> r.put(f, defecto(f)));
        parametros.valor(Parametros.AVISOS_ANTICIPACION, null).ifPresent(v -> {
            try {
                Map<String, Integer> leido = JSON.readValue(v, new TypeReference<Map<String, Integer>>() {});
                leido.forEach((f, d) -> {
                    if (r.containsKey(f) && d != null && d >= 0 && d <= MAXIMO) r.put(f, d);
                });
            } catch (JsonProcessingException e) {
                // Un valor ilegible deja los valores por defecto.
            }
        });
        return r;
    }

    public LocalTime horaResumen() {
        return parametros.valor(Parametros.AVISOS_HORA_RESUMEN, null).map(v -> {
            try {
                return LocalTime.parse(v.trim());
            } catch (DateTimeParseException e) {
                return HORA_DEFECTO;
            }
        }).orElse(HORA_DEFECTO);
    }

    public Configuracion consultar() {
        return new Configuracion(horaResumen().toString(), anticipacion());
    }

    @Transactional
    public Configuracion actualizar(Configuracion c) {
        if (c == null) throw ErrorNegocio.validacion("configuracion", "Indique la configuración");
        if (c.horaResumen() != null) {
            String hora = c.horaResumen().trim();
            if (!hora.matches("^([01]\\d|2[0-3]):[0-5]\\d$")) {
                throw ErrorNegocio.validacion("horaResumen", "La hora del resumen es HH:mm (00:00 a 23:59)");
            }
            parametros.establecer(Parametros.AVISOS_HORA_RESUMEN, hora, null);
        }
        if (c.anticipacion() != null) {
            Map<String, Integer> nueva = anticipacion();
            for (Map.Entry<String, Integer> e : c.anticipacion().entrySet()) {
                String fuente = e.getKey() == null ? "" : e.getKey().trim().toUpperCase();
                if (!FUENTES.contains(fuente)) {
                    throw ErrorNegocio.validacion("anticipacion", "Fuente desconocida: " + e.getKey());
                }
                Integer d = e.getValue();
                if (d == null || d < 0 || d > MAXIMO) {
                    throw ErrorNegocio.validacion("anticipacion",
                            "La anticipación de " + fuente + " debe estar entre 0 y " + MAXIMO + " días");
                }
                nueva.put(fuente, d);
            }
            try {
                parametros.establecer(Parametros.AVISOS_ANTICIPACION, JSON.writeValueAsString(nueva), null);
            } catch (JsonProcessingException e) {
                throw new IllegalStateException(e);
            }
        }
        return consultar();
    }
}
