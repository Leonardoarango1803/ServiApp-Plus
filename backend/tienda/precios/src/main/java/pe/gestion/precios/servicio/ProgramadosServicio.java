package pe.gestion.precios.servicio;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.catalogo.CatalogoApi;
import pe.gestion.compartido.auditoria.RegistroAuditoria;
import pe.gestion.precios.datos.PrecioProgramado;
import pe.gestion.precios.datos.RepositoriosPrecios.PrecioProgramadoRepositorio;

/**
 * Aplica los cambios de precio programados cuya fecha ya llegó, en orden de fecha. Cada precio que cambia queda en la
 * auditoría como {@code PRECIOS.PRECIO_CAMBIADO} con actor {@code SISTEMA}.
 */
@Service
public class ProgramadosServicio {

    private final PrecioProgramadoRepositorio programados;
    private final CatalogoApi catalogo;
    private final PreciosSedeServicio preciosSede;
    private final RegistroAuditoria auditoria;

    ProgramadosServicio(PrecioProgramadoRepositorio programados, CatalogoApi catalogo,
                        PreciosSedeServicio preciosSede, RegistroAuditoria auditoria) {
        this.programados = programados;
        this.catalogo = catalogo;
        this.preciosSede = preciosSede;
        this.auditoria = auditoria;
    }

    /** Aplica los PENDIENTES con fecha hasta {@code hoy}; devuelve cuántos aplicó. */
    @Transactional
    public int aplicarVencidos(LocalDate hoy) {
        List<PrecioProgramado> vencidos = programados.vencidos(hoy);
        if (vencidos.isEmpty()) {
            return 0;
        }
        // Precio base de cada producto, leído una vez y seguido en memoria: es el "antes" de la auditoría.
        Map<UUID, BigDecimal> base = new HashMap<>();
        catalogo.productos(vencidos.stream().map(PrecioProgramado::getProductoId).distinct().toList())
                .forEach((id, p) -> base.put(id, p.precioPuesto()));
        for (PrecioProgramado p : vencidos) {
            String origen = p.getLoteId() == null ? CatalogoApi.ORIGEN_PROGRAMADO : CatalogoApi.ORIGEN_LOTE;
            BigDecimal antes;
            boolean cambio;
            if (p.getSedeId() != null) {
                PreciosSedeServicio.Aplicado a = preciosSede.aplicar(p.getProductoId(), p.getSedeId(), p.getPrecio(),
                        origen, p.getMotivo());
                cambio = a.cambio();
                antes = a.vigenteAntes(base.get(p.getProductoId()));
            } else {
                antes = base.get(p.getProductoId());
                cambio = catalogo.cambiarPrecio(p.getProductoId(), p.getPrecio(), origen, p.getMotivo());
                if (cambio) {
                    base.put(p.getProductoId(), p.getPrecio());
                }
            }
            p.aplicar();
            if (cambio) {
                auditoria.sistema(PreciosServicio.precioCambiado(p.getProductoId(), p.getSedeId(), antes, p.getPrecio(),
                        origen, p.getMotivo()).detalle("programadoId", p.getId()).detalle("loteId", p.getLoteId()));
            }
        }
        return vencidos.size();
    }
}
