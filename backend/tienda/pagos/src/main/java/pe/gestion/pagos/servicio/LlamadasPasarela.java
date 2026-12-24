package pe.gestion.pagos.servicio;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.pagos.pasarelas.PasarelaPago.PasarelaNoDisponible;

/** Ejecuta las llamadas a una pasarela con tiempo límite (10 s por defecto). */
@Component
public class LlamadasPasarela {

    private final ExecutorService ejecutor = Executors.newVirtualThreadPerTaskExecutor();
    private final long segundos;

    LlamadasPasarela(@Value("${app.pagos.tiempo-espera-segundos:10}") long segundos) {
        this.segundos = segundos;
    }

    /** El resultado de la llamada; si falla o tarda, {@link PasarelaNoDisponible}. */
    public <T> T ejecutar(Supplier<T> llamada) {
        CompletableFuture<T> f = CompletableFuture.supplyAsync(llamada, ejecutor);
        try {
            return f.get(segundos, TimeUnit.SECONDS);
        } catch (TimeoutException e) {
            f.cancel(true);
            throw new PasarelaNoDisponible("La pasarela no respondió en " + segundos + " segundos");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new PasarelaNoDisponible("Se interrumpió la llamada a la pasarela");
        } catch (ExecutionException e) {
            Throwable causa = e.getCause();
            if (causa instanceof PasarelaNoDisponible p) throw p;
            if (causa instanceof ErrorNegocio n) throw n;
            throw new PasarelaNoDisponible("La pasarela falló: " + (causa == null ? "error desconocido"
                    : causa.getClass().getSimpleName()), causa);
        }
    }

    /** 503 {@code PASARELA_NO_DISPONIBLE} con el motivo, sin credenciales. */
    public static ErrorNegocio noDisponible(PasarelaNoDisponible e, java.util.Map<String, String> credenciales) {
        return new ErrorNegocio(HttpStatus.SERVICE_UNAVAILABLE, "PASARELA_NO_DISPONIBLE",
                "La pasarela de pago no está disponible: " + Credenciales.limpiar(e.getMessage(), credenciales));
    }
}
