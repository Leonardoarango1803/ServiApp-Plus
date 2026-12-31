package pe.gestion.tiendaweb.servicio;

import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.compartido.api.FuenteTareas;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.tiendaweb.datos.RepositoriosTienda.PedidoRepositorio;

/** Tarea de tienda web del inicio: atender los mismos pedidos que avisa la bandeja, por sede. */
@Component
class FuenteTareasTiendaWeb implements FuenteTareas {

    private final PedidoRepositorio pedidos;

    FuenteTareasTiendaWeb(PedidoRepositorio pedidos) {
        this.pedidos = pedidos;
    }

    @Override public String modulo() { return Modulos.TIENDA_WEB; }

    @Override
    public Map<String, Set<String>> codigos() {
        return Map.of(ATENDER_PEDIDOS_WEB, Set.of("TIENDA_WEB:PEDIDOS"));
    }

    @Override
    @Transactional(readOnly = true)
    public List<Tarea> tareas(Consulta c) {
        Map<UUID, Long> porSede = new HashMap<>();
        pedidos.porAtender(OffsetDateTime.now().minusDays(2)).stream().filter(p -> c.incluye(p.sedeId))
                .forEach(p -> porSede.merge(p.sedeId, 1L, Long::sum));
        return FuenteTareas.juntar(ATENDER_PEDIDOS_WEB, porSede, Map.of());
    }
}
