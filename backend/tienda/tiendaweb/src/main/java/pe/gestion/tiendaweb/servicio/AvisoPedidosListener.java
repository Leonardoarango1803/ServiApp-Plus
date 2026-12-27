package pe.gestion.tiendaweb.servicio;

import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import pe.gestion.compartido.api.AvisoPedidos;
import pe.gestion.compartido.contexto.ContextoEmpresa;
import pe.gestion.compartido.persistencia.EsperaBloqueos;
import pe.gestion.tiendaweb.datos.Pedidos;
import pe.gestion.tiendaweb.datos.Pedidos.PedidoWeb;
import pe.gestion.tiendaweb.datos.RepositoriosTienda.PedidoRepositorio;
import pe.gestion.tiendaweb.datos.RepositoriosTienda.TiendaRepositorio;

/**
 * Avisa a la tienda por WhatsApp después del commit del pedido, en un hilo aparte para no demorar la respuesta, y
 * guarda el resultado en el pedido. Un fallo del aviso nunca deshace el pedido. Con
 * {@code app.tienda-web.aviso-sincrono=true} (pruebas) se envía en el mismo hilo, después del commit.
 */
@Component
class AvisoPedidosListener {

    private static final Logger LOG = LoggerFactory.getLogger(AvisoPedidosListener.class);

    private final ObjectProvider<AvisoPedidos> avisos;
    private final PedidoRepositorio pedidos;
    private final TiendaRepositorio tiendas;
    private final Ciclo ciclo;
    private final TransactionTemplate tx;
    private final Executor ejecutor;

    @PersistenceContext
    private EntityManager em;

    AvisoPedidosListener(ObjectProvider<AvisoPedidos> avisos, PedidoRepositorio pedidos, TiendaRepositorio tiendas,
                         Ciclo ciclo, PlatformTransactionManager transacciones,
                         @Value("${app.tienda-web.aviso-sincrono:false}") boolean sincrono) {
        this.avisos = avisos;
        this.pedidos = pedidos;
        this.tiendas = tiendas;
        this.ciclo = ciclo;
        // REQUIRES_NEW: después del commit, los recursos de la transacción anterior pueden seguir ligados al hilo.
        this.tx = new TransactionTemplate(transacciones);
        this.tx.setPropagationBehavior(org.springframework.transaction.TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.ejecutor = sincrono ? Runnable::run : Executors.newVirtualThreadPerTaskExecutor();
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void alRegistrar(PedidosPublicosServicio.PedidoRegistrado e) {
        ejecutor.execute(() -> {
            try {
                ContextoEmpresa.ejecutarComo(e.empresaId(), () -> avisar(e.pedidoId()));
            } catch (RuntimeException ex) {
                LOG.warn("No se pudo guardar el aviso del pedido {}: {}", e.pedidoId(), ex.getMessage());
            }
        });
    }

    private void avisar(UUID pedidoId) {
        PedidoWeb p = tx.execute(s -> pedidos.findById(pedidoId).orElse(null));
        if (p == null) return;
        String whatsapp = tx.execute(s -> tiendas.findById((short) 1).map(t -> t.whatsapp).orElse(null));
        AvisoPedidos aviso = avisos.getIfAvailable();
        String estado;
        String error = null;
        if (aviso == null || !aviso.configurado() || whatsapp == null) {
            estado = Pedidos.AVISO_NO_CONFIGURADO;
        } else {
            try {
                aviso.avisarPedido(whatsapp, p.numeroTexto(), p.clienteNombre, p.total);
                estado = Pedidos.AVISO_ENVIADO;
            } catch (RuntimeException ex) {
                estado = Pedidos.AVISO_FALLIDO;
                error = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
                if (error.length() > 300) error = error.substring(0, 300);
            }
        }
        String est = estado;
        String err = error;
        tx.executeWithoutResult(s -> pedidos.findById(pedidoId).ifPresent(x -> {
            // El aviso ya salió: su resultado se guarda aunque haya que esperar.
            EsperaBloqueos.sinLimite(em);
            x.aviso = est;
            x.avisoError = err;
            pedidos.save(x);
            if (!Pedidos.AVISO_NO_CONFIGURADO.equals(est)) {
                ciclo.evento(x, Ciclo.EV_AVISO, err == null ? "Aviso enviado a la tienda" : "Aviso fallido: " + err);
            }
        }));
    }
}
