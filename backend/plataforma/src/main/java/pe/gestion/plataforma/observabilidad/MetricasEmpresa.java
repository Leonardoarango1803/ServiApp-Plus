package pe.gestion.plataforma.observabilidad;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;

import org.springframework.stereotype.Component;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.config.MeterFilter;

/**
 * Métricas por empresa, alimentadas por {@code FiltroAuditoria} en cada solicitud con empresa (lecturas y rutas
 * públicas incluidas):
 * <ul>
 *   <li>{@value #SOLICITUDES}: contador con las etiquetas {@code empresa} (su id) y {@code resultado} ({@code ok},
 *   {@code cliente} para 4xx, {@code servidor} para 5xx);</li>
 *   <li>{@value #LATENCIA}: temporizador con la etiqueta {@code empresa}, sin histograma.</li>
 * </ul>
 * Guarda además en memoria, por empresa y desde el arranque de esta instancia, los contadores y el último error 5xx
 * para el estado técnico. La cantidad de empresas en las métricas tiene el tope de {@link #tope(int)}; en memoria no,
 * porque no llega a Prometheus.
 */
@Component
public class MetricasEmpresa {

    public static final String PREFIJO = "gestion.empresa";
    public static final String SOLICITUDES = "gestion.empresa.solicitudes";
    public static final String LATENCIA = "gestion.empresa.latencia";
    static final String ETIQUETA_EMPRESA = "empresa";

    /** Último error 5xx de una empresa: cuándo, en qué ruta y con qué id de solicitud. */
    public record UltimoError(OffsetDateTime fecha, String ruta, String idSolicitud) {}

    /** Contadores de una empresa en esta instancia desde su arranque. */
    public record Contadores(long solicitudes, long ok, long cliente, long servidor, UltimoError ultimoError) {}

    private static final class Acumulado {
        final LongAdder ok = new LongAdder();
        final LongAdder cliente = new LongAdder();
        final LongAdder servidor = new LongAdder();
        volatile UltimoError ultimoError;
    }

    private final MeterRegistry registro;
    private final Map<UUID, Acumulado> porEmpresa = new ConcurrentHashMap<>();
    private final OffsetDateTime arranque = OffsetDateTime.now();

    public MetricasEmpresa(MeterRegistry registro) {
        this.registro = registro;
    }

    /**
     * Tope de empresas distintas en las métricas {@value #PREFIJO}: pasado el tope, las empresas nuevas no agregan
     * series (sus medidores quedan sin efecto) y las demás métricas siguen igual.
     */
    public static MeterFilter tope(int maximo) {
        return MeterFilter.maximumAllowableTags(PREFIJO, ETIQUETA_EMPRESA, maximo, MeterFilter.deny());
    }

    static String resultado(int estado) {
        if (estado >= 500) return "servidor";
        if (estado >= 400) return "cliente";
        return "ok";
    }

    /** Registra una solicitud terminada de la empresa. */
    public void registrar(UUID empresa, int estado, Duration duracion, String ruta, String idSolicitud) {
        String id = empresa.toString();
        String resultado = resultado(estado);
        registro.counter(SOLICITUDES, ETIQUETA_EMPRESA, id, "resultado", resultado).increment();
        registro.timer(LATENCIA, ETIQUETA_EMPRESA, id).record(duracion);
        Acumulado a = porEmpresa.computeIfAbsent(empresa, k -> new Acumulado());
        switch (resultado) {
            case "servidor" -> {
                a.servidor.increment();
                a.ultimoError = new UltimoError(OffsetDateTime.now(), ruta, idSolicitud);
            }
            case "cliente" -> a.cliente.increment();
            default -> a.ok.increment();
        }
    }

    /** Contadores de la empresa en esta instancia; vacío si no tuvo solicitudes desde el arranque. */
    public Optional<Contadores> de(UUID empresa) {
        Acumulado a = porEmpresa.get(empresa);
        if (a == null) return Optional.empty();
        long ok = a.ok.sum();
        long cliente = a.cliente.sum();
        long servidor = a.servidor.sum();
        return Optional.of(new Contadores(ok + cliente + servidor, ok, cliente, servidor, a.ultimoError));
    }

    /** Arranque de esta instancia: desde cuándo cuentan los contadores en memoria. */
    public OffsetDateTime arranque() {
        return arranque;
    }
}
