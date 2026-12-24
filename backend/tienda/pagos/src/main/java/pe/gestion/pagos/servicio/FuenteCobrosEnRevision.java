package pe.gestion.pagos.servicio;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.compartido.api.CobrosEnLinea;
import pe.gestion.compartido.api.FuenteVencimientos;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.pagos.datos.RepositoriosPagos.CobroRepositorio;

/** Cobros en línea en revisión (la pasarela informó otro monto o moneda) en la bandeja de pendientes. */
@Component
@Order(85)
class FuenteCobrosEnRevision implements FuenteVencimientos {

    private final CobroRepositorio cobros;

    FuenteCobrosEnRevision(CobroRepositorio cobros) {
        this.cobros = cobros;
    }

    @Override public String fuente() { return COBRO_EN_LINEA; }
    @Override public String modulo() { return Modulos.PAGOS_EN_LINEA; }
    @Override public Set<String> permisos() { return Set.of("PAGOS_EN_LINEA:VER"); }

    @Override
    @Transactional(readOnly = true)
    public List<Vencimiento> pendientes(LocalDate hasta) {
        return cobros.findByEstado(CobrosEnLinea.EN_REVISION).stream()
                .map(c -> new Vencimiento(c.id, "Cobro en línea en revisión: "
                        + (c.descripcion == null ? c.pedidoRef : c.descripcion), null, c.monto,
                        c.actualizadoEn.atZoneSameInstant(Fechas.ZONA).toLocalDate()))
                .toList();
    }
}
