package pe.gestion.facturacion.servicio;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.facturacion.proveedores.CredencialesRechazadas;
import pe.gestion.facturacion.proveedores.ProveedorNoDisponible;

/**
 * Ejecuta las llamadas a un proveedor de facturación con tiempo límite ({@code app.facturacion.tiempo-espera-segundos},
 * 20 s por defecto). Un fallo o una demora se convierten en {@link ProveedorNoDisponible}; un rechazo de credenciales
 * ({@link CredencialesRechazadas}) o un {@link ErrorNegocio} pasan tal cual.
 */
@Component
public class LlamadasProveedor {

    private final ExecutorService ejecutor = Executors.newVirtualThreadPerTaskExecutor();
    private final long segundos;

    LlamadasProveedor(@Value("${app.facturacion.tiempo-espera-segundos:20}") long segundos) {
        this.segundos = segundos;
    }

    public <T> T ejecutar(Supplier<T> llamada) {
        CompletableFuture<T> f = CompletableFuture.supplyAsync(llamada, ejecutor);
        try {
            return f.get(segundos, TimeUnit.SECONDS);
        } catch (TimeoutException e) {
            f.cancel(true);
            throw new ProveedorNoDisponible("El proveedor no respondió en " + segundos + " segundos");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ProveedorNoDisponible("Se interrumpió la llamada al proveedor");
        } catch (ExecutionException e) {
            Throwable causa = e.getCause();
            if (causa instanceof ProveedorNoDisponible p) throw p;
            if (causa instanceof CredencialesRechazadas c) throw c;
            if (causa instanceof ErrorNegocio n) throw n;
            throw new ProveedorNoDisponible("El proveedor falló: " + (causa == null ? "error desconocido"
                    : causa.getClass().getSimpleName()));
        }
    }

    public void ejecutar(Runnable llamada) {
        ejecutar(() -> {
            llamada.run();
            return null;
        });
    }
}
