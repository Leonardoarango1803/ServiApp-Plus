package pe.gestion.compras.servicio;

import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.compartido.api.ComprasConsulta;
import pe.gestion.compras.datos.Compra;
import pe.gestion.compras.datos.RepositoriosCompras.CompraRepositorio;

/** Datos de una compra para los préstamos que la financiaron. */
@Service
class ComprasConsultaServicio implements ComprasConsulta {

    private final CompraRepositorio compras;
    private final SoporteCompras soporte;

    ComprasConsultaServicio(CompraRepositorio compras, SoporteCompras soporte) {
        this.compras = compras;
        this.soporte = soporte;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ComprasConsulta.Compra> compra(UUID id) {
        return compras.findById(id).map(c -> new ComprasConsulta.Compra(c.getId(), c.getSedeId(), c.getFecha(),
                c.getTotal(), soporte.nombreProveedor(c.getProveedorId()), !c.vigente()));
    }
}
