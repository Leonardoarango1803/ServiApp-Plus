package pe.gestion.tiendaweb.servicio;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import pe.gestion.compartido.api.CobrosEnLinea;
import pe.gestion.compartido.persistencia.EsperaBloqueos;
import pe.gestion.inventario.InventarioApi;
import pe.gestion.tiendaweb.datos.Pedidos.Estado;
import pe.gestion.tiendaweb.datos.Pedidos.PedidoWeb;
import pe.gestion.tiendaweb.datos.RepositoriosTienda.PedidoRepositorio;
import pe.gestion.tiendaweb.datos.RepositoriosTienda.RechazoRepositorio;

/**
 * Vencimientos de los pedidos de la empresa actual: los PENDIENTE que pasaron el plazo para confirmar pasan a
 * VENCIDO y liberan su reserva; los confirmados o pagados con la reserva vencida quedan marcados, sin cambiar de
 * estado. Los que esperan el pago en línea los mueve su cobro; aquí solo se recogen los que quedaron atrás.
 */
@Service
public class VencimientosPedidos {

    private static final Logger LOG = LoggerFactory.getLogger(VencimientosPedidos.class);
    private static final int LOTE = 200;
    private static final int MAXIMO_OCUPADOS = 3;

    private final PedidoRepositorio pedidos;
    private final RechazoRepositorio rechazos;
    private final InventarioApi inventario;
    private final CalculoServicio calculo;
    private final Ciclo ciclo;
    private final PagosTienda pagosTienda;
    private final PagosPedidos pagosPedidos;
    private final TransactionTemplate tx;

    VencimientosPedidos(PedidoRepositorio pedidos, RechazoRepositorio rechazos, InventarioApi inventario,
                        CalculoServicio calculo, Ciclo ciclo, PagosTienda pagosTienda, PagosPedidos pagosPedidos,
                        PlatformTransactionManager transacciones) {
        this.tx = new TransactionTemplate(transacciones);
        this.pagosTienda = pagosTienda;
        this.pagosPedidos = pagosPedidos;
        this.pedidos = pedidos;
        this.rechazos = rechazos;
        this.inventario = inventario;
        this.calculo = calculo;
        this.ciclo = ciclo;
    }

    /**
     * Devuelve cuántos pedidos cambió. Cada uno va en su transacción: uno ocupado por otra operación se deja para la
     * próxima vuelta sin deshacer los demás. Con varios ocupados se detiene, para no demorar a las otras empresas.
     */
    public int procesar(OffsetDateTime ahora) {
        int horas = tx.execute(s -> calculo.tienda().horasConfirmar);
        Vuelta v = new Vuelta();
        v.recorrer(pedidos.pendientesAntesDe(ahora.minusHours(horas)), id -> vencer(id, ahora));
        v.recorrer(pedidos.conReservaVencida(ahora), this::vencerReserva);
        // Respaldo del pago en línea: un pedido que sigue esperando el pago 10 minutos después de vencer su cobro
        // toma el estado del cobro; sin cobro (módulo retirado) expira.
        v.recorrer(pedidos.esperandoPagoAntesDe(ahora.minusMinutes(10)), id -> aplicarCobro(id, ahora));
        tx.executeWithoutResult(s -> inventario.borrarReservasVencidas());
        return v.cambiados;
    }

    private final class Vuelta {
        private int cambiados;
        private int ocupados;

        void recorrer(List<UUID> ids, Predicate<UUID> cambio) {
            for (UUID id : ids.stream().limit(LOTE).toList()) {
                if (ocupados >= MAXIMO_OCUPADOS) return;
                try {
                    if (Boolean.TRUE.equals(tx.execute(s -> cambio.test(id)))) cambiados++;
                } catch (RuntimeException e) {
                    if (!EsperaBloqueos.ocupado(e)) throw e;
                    ocupados++;
                    LOG.warn("Pedido {} ocupado: su vencimiento queda para la próxima vuelta", id);
                }
            }
        }
    }

    private boolean vencer(UUID id, OffsetDateTime ahora) {
        PedidoWeb p = ciclo.bloquear(id);
        if (p.estado() != Estado.PENDIENTE) return false;
        ciclo.liberar(p);
        p.estado = Estado.VENCIDO.name();
        p.vencidoEn = ahora;
        ciclo.evento(p, Ciclo.EV_VENCIDO, "No se confirmó a tiempo");
        return true;
    }

    private boolean vencerReserva(UUID id) {
        PedidoWeb p = ciclo.bloquear(id);
        if (p.reservaVencida || !p.conReserva) return false;
        inventario.liberarReserva(Ciclo.referencia(p));
        ciclo.liberarCupo(p);
        p.conReserva = false;
        p.reservaVencida = true;
        ciclo.evento(p, Ciclo.EV_RESERVA_VENCIDA, "La reserva venció y se liberaron el stock y el cupo de las ofertas");
        return true;
    }

    private boolean aplicarCobro(UUID id, OffsetDateTime ahora) {
        PedidoWeb p = ciclo.bloquear(id);
        if (p.estado() != Estado.ESPERANDO_PAGO) return false;
        String estadoCobro = pagosTienda.opcional().flatMap(c -> c.cobro(Ciclo.referencia(p)))
                .map(CobrosEnLinea.CobroInfo::estado).orElse(CobrosEnLinea.EXPIRADO);
        return pagosPedidos.aplicar(p, estadoCobro, ahora);
    }

    @Transactional
    public int limpiarRechazos(OffsetDateTime ahora) {
        return rechazos.borrarAntesDe(ahora.minusDays(30));
    }
}
