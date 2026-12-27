package pe.gestion.pagos.servicio;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.compartido.api.CobrosEnLinea;
import pe.gestion.compartido.api.FuenteVencimientos;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.pagos.datos.Pagos.Reembolso;
import pe.gestion.pagos.datos.RepositoriosPagos.CobroRepositorio;
import pe.gestion.pagos.datos.RepositoriosPagos.ReembolsoRepositorio;

/** Cobros en línea en revisión (la pasarela informó otro monto o moneda) en la bandeja de pendientes. */
@Component
@Order(85)
class FuenteCobrosEnRevision implements FuenteVencimientos {

    private final CobroRepositorio cobros;
    private final ReembolsoRepositorio reembolsos;

    FuenteCobrosEnRevision(CobroRepositorio cobros, ReembolsoRepositorio reembolsos) {
        this.reembolsos = reembolsos;
        this.cobros = cobros;
    }

    @Override public String fuente() { return COBRO_EN_LINEA; }
    @Override public String modulo() { return Modulos.PAGOS_EN_LINEA; }
    @Override public Set<String> permisos() { return Set.of("PAGOS_EN_LINEA:VER"); }

    @Override
    @Transactional(readOnly = true)
    public List<Vencimiento> pendientes(LocalDate hasta) {
        Stream<Vencimiento> enRevision = cobros.findByEstado(CobrosEnLinea.EN_REVISION).stream()
                .map(c -> new Vencimiento(c.id, "Cobro en línea en revisión: "
                        + (c.descripcion == null ? c.pedidoRef : c.descripcion), null, c.monto,
                        c.actualizadoEn.atZoneSameInstant(Fechas.ZONA).toLocalDate()));
        OffsetDateTime limite = OffsetDateTime.now().minusMinutes(ReembolsosServicio.MINUTOS_A_MANO);
        Stream<Vencimiento> sinConfirmar = reembolsos
                .findByResultadoAndRegistradoEnBefore(Reembolso.PENDIENTE, limite).stream()
                .map(r -> new Vencimiento(r.cobroId, "Devolución sin confirmar por la pasarela: " + r.motivo, null, r.monto,
                        r.registradoEn.atZoneSameInstant(Fechas.ZONA).toLocalDate()));
        return Stream.concat(enRevision, sinConfirmar).toList();
    }
}
