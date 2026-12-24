package pe.gestion.facturacion.datos;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.repository.Repository;

/**
 * Repositorios de solo lectura de la consulta de comprobantes: lista con filtros y paginada, ventas por emitir y
 * registro de ventas del mes. Las escrituras siguen en {@link RepositoriosComprobantes}.
 */
public final class RepositoriosConsultaComprobantes {

    private RepositoriosConsultaComprobantes() {}

    public interface ComprobanteConsultaRepositorio extends Repository<Comprobante, UUID>,
            JpaSpecificationExecutor<Comprobante> {

        /** Comprobantes por id (referencias de las notas de crédito de una página o del registro). */
        List<Comprobante> findByIdIn(Collection<UUID> ids);

        /** Notas de crédito que se refieren al comprobante, de la más antigua a la más reciente. */
        List<Comprobante> findByReferenciaIdOrderByEmitidoEnAsc(UUID referenciaId);
    }

    public interface VentaPorEmitirConsultaRepositorio extends Repository<VentaPorEmitir, UUID>,
            JpaSpecificationExecutor<VentaPorEmitir> {
    }
}
