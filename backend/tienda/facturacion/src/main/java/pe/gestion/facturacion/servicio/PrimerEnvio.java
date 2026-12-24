package pe.gestion.facturacion.servicio;

import java.time.OffsetDateTime;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import pe.gestion.compartido.contexto.ContextoEmpresa;
import pe.gestion.facturacion.datos.ComprobanteEvento;

/**
 * Primer envío de un comprobante recién emitido (D4): después del commit de la venta o de la emisión, en otro hilo,
 * para que la venta no espere al proveedor ni falle por él. Con {@code app.facturacion.procesamiento-sincrono=true}
 * (pruebas) corre en el mismo hilo, después del commit. Un fallo solo se registra: el proceso programado reintenta.
 */
@Component
class PrimerEnvio {

    private static final Logger LOG = LoggerFactory.getLogger(PrimerEnvio.class);

    private final EnvioComprobantes envio;
    private final Executor ejecutor;

    PrimerEnvio(EnvioComprobantes envio,
                @Value("${app.facturacion.procesamiento-sincrono:false}") boolean sincrono) {
        this.envio = envio;
        this.ejecutor = sincrono ? Runnable::run : Executors.newVirtualThreadPerTaskExecutor();
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    void alEmitir(ComprobanteEmitido e) {
        ejecutor.execute(() -> {
            try {
                ContextoEmpresa.ejecutarComo(e.empresaId(),
                        () -> envio.enviar(e.comprobanteId(), OffsetDateTime.now(), ComprobanteEvento.ENVIO));
            } catch (RuntimeException ex) {
                LOG.warn("No se pudo enviar el comprobante {}: {}", e.comprobanteId(), ex.getMessage());
            }
        });
    }
}
