package pe.gestion.facturacion.servicio;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.compartido.api.FuenteAgenda;
import pe.gestion.compartido.api.FuenteTareas;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.facturacion.datos.Comprobante;
import pe.gestion.facturacion.datos.RepositoriosComprobantes.ComprobanteRepositorio;
import pe.gestion.facturacion.datos.RepositoriosComprobantes.VentaPorEmitirRepositorio;
import pe.gestion.facturacion.datos.VentaPorEmitir;

/** Facturación en el inicio: la tarea de resolver comprobantes y los comprobantes por enviar de la agenda. */
final class FuentesInicioFacturacion {

    private FuentesInicioFacturacion() {}

    private static final Set<String> EMITIR = Set.of("FACTURACION:EMITIR");

    /** Resolver los mismos comprobantes que avisa la bandeja, por sede. */
    @Component
    static class Tareas implements FuenteTareas {

        private final FuenteComprobantes bandeja;

        Tareas(FuenteComprobantes bandeja) {
            this.bandeja = bandeja;
        }

        @Override public String modulo() { return Modulos.FACTURACION; }

        @Override
        public Map<String, Set<String>> codigos() {
            return Map.of(RESOLVER_COMPROBANTES, EMITIR);
        }

        @Override
        public List<Tarea> tareas(Consulta c) {
            Map<UUID, Long> porSede = new HashMap<>();
            bandeja.pendientes(c.hoy().plusYears(1)).stream().filter(v -> c.incluye(v.sedeId()))
                    .forEach(v -> porSede.merge(v.sedeId(), 1L, Long::sum));
            return FuenteTareas.juntar(RESOLVER_COMPROBANTES, porSede, Map.of());
        }
    }

    /**
     * Comprobantes sin aceptar y ventas por emitir en el último día de su plazo de envío, aunque la bandeja todavía no
     * avise de ellos. Los rechazados no entran: se resuelven como tarea, no se planean.
     */
    @Component
    static class Agenda implements FuenteAgenda {

        private final ComprobanteRepositorio comprobantes;
        private final VentaPorEmitirRepositorio porEmitir;
        private final EmisionComprobantes emision;

        Agenda(ComprobanteRepositorio comprobantes, VentaPorEmitirRepositorio porEmitir,
               EmisionComprobantes emision) {
            this.comprobantes = comprobantes;
            this.porEmitir = porEmitir;
            this.emision = emision;
        }

        @Override public String fuente() { return COMPROBANTE; }
        @Override public String modulo() { return Modulos.FACTURACION; }
        @Override public Set<String> permisos() { return EMITIR; }

        @Override
        @Transactional(readOnly = true)
        public List<Evento> eventos(FuenteTareas.Consulta c, LocalDate desde, LocalDate hasta) {
            int plazo = emision.plazoEnvio();
            List<Evento> r = new ArrayList<>();
            for (Comprobante k : comprobantes.sinAceptarEmitidosHasta(hasta.minusDays(plazo))) {
                LocalDate vence = k.fechaEmision.plusDays(plazo);
                if (vence.isBefore(desde) || !c.incluye(k.sedeId)) continue;
                r.add(new Evento(COMPROBANTE, vence, k.sedeId, k.id, k.tipoLegible() + " " + k.numeroCompleto()
                        + ": último día para enviarla", k.clienteNombre, k.total));
            }
            for (VentaPorEmitir v : porEmitir.findAllByOrderByFechaVentaAscCreadoEnAsc()) {
                if (VentaPorEmitir.RECHAZADO.equals(v.motivo)) continue;
                LocalDate vence = v.fechaVenta.plusDays(plazo);
                if (vence.isBefore(desde) || vence.isAfter(hasta) || !c.incluye(v.sedeId)) continue;
                r.add(new Evento(COMPROBANTE, vence, v.sedeId, v.ventaId, "Venta "
                        + (v.ventaNumero == null ? "" : v.ventaNumero + " ") + "por emitir: último día", v.clienteNombre,
                        v.total));
            }
            return r;
        }
    }
}
