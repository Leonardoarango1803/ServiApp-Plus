package pe.gestion.compartido.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;

/** Indicadores de inventario por sede para el comparativo. Lo implementa el módulo de inventario. */
public interface InventarioResumen {

    /**
     * Traslados de una sede en el rango: enviados por fecha de despacho (sede de origen, sin los anulados), recibidos y
     * perdidos por fecha de recepción (sede de destino). Valores al costo guardado al despachar.
     */
    record TrasladosSede(BigDecimal unidadesEnviadas, BigDecimal valorEnviado, BigDecimal unidadesRecibidas,
                         BigDecimal valorRecibido, BigDecimal unidadesPerdidas, BigDecimal valorPerdido) {

        public static final TrasladosSede CERO = new TrasladosSede(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);

        public TrasladosSede mas(TrasladosSede o) {
            return new TrasladosSede(unidadesEnviadas.add(o.unidadesEnviadas), valorEnviado.add(o.valorEnviado),
                    unidadesRecibidas.add(o.unidadesRecibidas), valorRecibido.add(o.valorRecibido),
                    unidadesPerdidas.add(o.unidadesPerdidas), valorPerdido.add(o.valorPerdido));
        }

        /** Solo las unidades, para quien no puede ver costos. */
        public TrasladosSede sinValores() {
            return new TrasladosSede(unidadesEnviadas, null, unidadesRecibidas, null, unidadesPerdidas, null);
        }
    }

    /** Valor del stock actual de los almacenes de cada sede al costo promedio. */
    Map<UUID, BigDecimal> valorStock();

    Map<UUID, TrasladosSede> traslados(LocalDate desde, LocalDate hasta);

    /** Costo de lo que salió en cada movimiento (las ventas detalladas), para el margen bruto. */
    Map<UUID, BigDecimal> costoMovimientos(Collection<UUID> movimientoIds);
}
