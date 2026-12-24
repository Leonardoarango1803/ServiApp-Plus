package pe.gestion.pagos.servicio;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import pe.gestion.compartido.api.DirectorioPagos;
import pe.gestion.compartido.contexto.ContextoEmpresa;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.pagos.datos.Pagos.CuentaPasarela;
import pe.gestion.pagos.datos.RepositoriosPagos.CobroRepositorio;
import pe.gestion.pagos.datos.RepositoriosPagos.CuentaRepositorio;
import pe.gestion.pagos.pasarelas.PasarelaPago;

/**
 * Notificaciones de las pasarelas. Verifica la firma con las credenciales de la cuenta del token (401 si no es
 * válida), responde enseguida y aplica el estado después del commit, en un hilo aparte, consultando a la pasarela. Una
 * notificación de un cobro que aún no existe se ignora: la consulta periódica lo recupera. Con
 * {@code app.pagos.procesamiento-sincrono=true} (pruebas) se aplica en el mismo hilo, después del commit.
 */
@Service
public class NotificacionesServicio {

    private static final Logger LOG = LoggerFactory.getLogger(NotificacionesServicio.class);

    /** Una notificación válida de un cobro, por aplicar. */
    record NotificacionRecibida(UUID empresaId, UUID cobroId) {}

    private final DirectorioPagos directorio;
    private final CuentaRepositorio cuentas;
    private final CobroRepositorio cobros;
    private final CuentasPasarelaServicio cuentasServicio;
    private final Credenciales credenciales;
    private final CobrosServicio cobrosServicio;
    private final ApplicationEventPublisher publicador;
    private final Executor ejecutor;

    NotificacionesServicio(DirectorioPagos directorio, CuentaRepositorio cuentas, CobroRepositorio cobros,
                           CuentasPasarelaServicio cuentasServicio, Credenciales credenciales, CobrosServicio cobrosServicio,
                           ApplicationEventPublisher publicador,
                           @Value("${app.pagos.procesamiento-sincrono:false}") boolean sincrono) {
        this.directorio = directorio;
        this.cuentas = cuentas;
        this.cobros = cobros;
        this.cuentasServicio = cuentasServicio;
        this.credenciales = credenciales;
        this.cobrosServicio = cobrosServicio;
        this.publicador = publicador;
        this.ejecutor = sincrono ? Runnable::run : Executors.newVirtualThreadPerTaskExecutor();
    }

    /** Verifica la notificación y agenda su aplicación. 401 {@code FIRMA_INVALIDA} si la firma no es válida. */
    @Transactional(readOnly = true)
    public void recibir(String token, Map<String, String> cabeceras, String cuerpo) {
        UUID cuentaId = directorio.resolver(token).map(DirectorioPagos.Destino::cuentaId).orElse(null);
        CuentaPasarela cuenta = cuentaId == null ? null : cuentas.findById(cuentaId).orElse(null);
        if (cuenta == null || cuenta.credenciales == null || !credenciales.configurado()) {
            throw firmaInvalida();
        }
        Map<String, String> cred = credenciales.descifrar(cuenta.credenciales);
        PasarelaPago impl = cuentasServicio.implementacion(cuenta.pasarela);
        Optional<String> idExterno = impl.verificarNotificacion(cred, cabeceras, cuerpo);
        if (idExterno.isEmpty()) {
            LOG.warn("Notificación con firma inválida para la cuenta {}", cuenta.id);
            throw firmaInvalida();
        }
        cobros.findByPasarelaAndIdExterno(cuenta.pasarela, idExterno.get()).ifPresentOrElse(
                c -> publicador.publishEvent(new NotificacionRecibida(ContextoEmpresa.requerida(), c.id)),
                () -> LOG.info("Notificación de un cobro desconocido {} en la cuenta {}", idExterno.get(), cuenta.id));
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    void alRecibir(NotificacionRecibida n) {
        ejecutor.execute(() -> {
            try {
                ContextoEmpresa.ejecutarComo(n.empresaId(),
                        () -> cobrosServicio.aplicar(n.cobroId(), CobrosServicio.NOTIFICACION, OffsetDateTime.now()));
            } catch (RuntimeException e) {
                LOG.warn("No se pudo aplicar la notificación del cobro {}: {}", n.cobroId(), e.getMessage());
            }
        });
    }

    private static ErrorNegocio firmaInvalida() {
        return new ErrorNegocio(org.springframework.http.HttpStatus.UNAUTHORIZED, "FIRMA_INVALIDA",
                "La firma de la notificación no es válida");
    }
}
