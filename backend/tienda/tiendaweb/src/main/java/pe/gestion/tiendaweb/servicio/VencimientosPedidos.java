package pe.gestion.tiendaweb.servicio;

import java.time.OffsetDateTime;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.compartido.api.CobrosEnLinea;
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

    private static final int LOTE = 200;

    private final PedidoRepositorio pedidos;
    private final RechazoRepositorio rechazos;
    private final InventarioApi inventario;
    private final CalculoServicio calculo;
    private final Ciclo ciclo;
    private final PagosTienda pagosTienda;
    private final PagosPedidos pagosPedidos;

    VencimientosPedidos(PedidoRepositorio pedidos, RechazoRepositorio rechazos, InventarioApi inventario,
                        CalculoServicio calculo, Ciclo ciclo, PagosTienda pagosTienda, PagosPedidos pagosPedidos) {
        this.pagosTienda = pagosTienda;
        this.pagosPedidos = pagosPedidos;
        this.pedidos = pedidos;
        this.rechazos = rechazos;
        this.inventario = inventario;
        this.calculo = calculo;
        this.ciclo = ciclo;
    }

    /** Devuelve cuántos pedidos cambió. */
    @Transactional
    public int procesar(OffsetDateTime ahora) {
        int n = 0;
        OffsetDateTime limite = ahora.minusHours(calculo.tienda().horasConfirmar);
        for (UUID id : pedidos.pendientesAntesDe(limite).stream().limit(LOTE).toList()) {
            PedidoWeb p = ciclo.bloquear(id);
            if (p.estado() != Estado.PENDIENTE) continue;
            ciclo.liberar(p);
            p.estado = Estado.VENCIDO.name();
            p.vencidoEn = ahora;
            ciclo.evento(p, Ciclo.EV_VENCIDO, "No se confirmó a tiempo");
            n++;
        }
        for (UUID id : pedidos.conReservaVencida(ahora).stream().limit(LOTE).toList()) {
            PedidoWeb p = ciclo.bloquear(id);
            if (p.reservaVencida || !p.conReserva) continue;
            inventario.liberarReserva(Ciclo.referencia(p));
            ciclo.liberarCupo(p);
            p.conReserva = false;
            p.reservaVencida = true;
            ciclo.evento(p, Ciclo.EV_RESERVA_VENCIDA, "La reserva venció y se liberaron el stock y el cupo de las ofertas");
            n++;
        }
        // Respaldo del pago en línea: un pedido que sigue esperando el pago 10 minutos después de vencer su cobro
        // toma el estado del cobro; sin cobro (módulo retirado) expira.
        for (UUID id : pedidos.esperandoPagoAntesDe(ahora.minusMinutes(10)).stream().limit(LOTE).toList()) {
            PedidoWeb p = ciclo.bloquear(id);
            if (p.estado() != Estado.ESPERANDO_PAGO) continue;
            String estadoCobro = pagosTienda.opcional().flatMap(c -> c.cobro(Ciclo.referencia(p)))
                    .map(CobrosEnLinea.CobroInfo::estado).orElse(CobrosEnLinea.EXPIRADO);
            if (pagosPedidos.aplicar(p, estadoCobro, ahora)) n++;
        }
        inventario.borrarReservasVencidas();
        return n;
    }

    @Transactional
    public int limpiarRechazos(OffsetDateTime ahora) {
        return rechazos.borrarAntesDe(ahora.minusDays(30));
    }
}
