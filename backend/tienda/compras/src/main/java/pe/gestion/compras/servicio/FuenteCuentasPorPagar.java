package pe.gestion.compras.servicio;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Set;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.compartido.api.FuenteVencimientos;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compras.datos.Compra;
import pe.gestion.compras.datos.DocumentoPagar;
import pe.gestion.compras.datos.RepositoriosCompras.CompraRepositorio;
import pe.gestion.compras.datos.RepositoriosCompras.DocumentoPagarRepositorio;

/** Fuente de la bandeja de avisos: documentos por pagar a proveedores con saldo, de todas las sedes. */
@Component
@Order(40)
class FuenteCuentasPorPagar implements FuenteVencimientos {

    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final DocumentoPagarRepositorio documentos;
    private final CompraRepositorio compras;
    private final SoporteCompras soporte;

    FuenteCuentasPorPagar(DocumentoPagarRepositorio documentos, CompraRepositorio compras, SoporteCompras soporte) {
        this.documentos = documentos;
        this.compras = compras;
        this.soporte = soporte;
    }

    @Override public String fuente() { return CUENTA_POR_PAGAR; }
    @Override public String modulo() { return Modulos.COMPRAS; }
    @Override public Set<String> permisos() { return Set.of("COMPRAS:VER", "COMPRAS:PAGAR"); }

    @Override
    @Transactional(readOnly = true)
    public List<Vencimiento> pendientes(LocalDate hasta) {
        return documentos.findByEstadoAndVencimientoLessThanEqualOrderByVencimientoAsc(DocumentoPagar.PENDIENTE, hasta)
                .stream().filter(d -> d.getSaldo().signum() > 0)
                .map(d -> new Vencimiento(d.getId(), titulo(d), soporte.nombreProveedor(d.getProveedorId()),
                        d.getSaldo(), d.getVencimiento(), d.getSedeId()))
                .toList();
    }

    private String titulo(DocumentoPagar d) {
        Compra c = d.getCompraId() == null ? null : compras.findById(d.getCompraId()).orElse(null);
        if (c != null && c.getNumero() != null) {
            String serie = c.getSerie() == null ? "" : c.getSerie() + "-";
            return "Pago de " + (c.getTipoComprobante() == null ? "compra" : c.getTipoComprobante().toLowerCase())
                    + " " + serie + c.getNumero();
        }
        return "Pago de deuda del " + d.getEmision().format(FECHA);
    }
}
