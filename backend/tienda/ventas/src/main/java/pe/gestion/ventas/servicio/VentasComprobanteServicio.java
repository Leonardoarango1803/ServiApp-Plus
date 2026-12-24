package pe.gestion.ventas.servicio;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.catalogo.CatalogoApi;
import pe.gestion.catalogo.CatalogoApi.ProductoInfo;
import pe.gestion.compartido.api.VentasComprobante;
import pe.gestion.ventas.datos.RepositoriosVentas.ClienteRepositorio;
import pe.gestion.ventas.datos.RepositoriosVentas.LineaVentaRepositorio;
import pe.gestion.ventas.datos.RepositoriosVentas.PagoVentaRepositorio;
import pe.gestion.ventas.datos.RepositoriosVentas.VentaRepositorio;
import pe.gestion.ventas.datos.VentaDetalle;
import pe.gestion.ventas.datos.VentaDevolucion;

/**
 * Venta y devoluciones para el comprobante electrónico, con sus líneas netas: el descuento de cada línea aplicado y el
 * cupón o el descuento de la venta repartidos con {@link Prorrateo}; el cargo de envío va como una línea de servicio.
 * La suma de las líneas es el total de la venta. Facturación lo lee en la transacción de la venta.
 */
@Service
class VentasComprobanteServicio implements VentasComprobante {

    static final String ENVIO = "Envío";
    static final String GRAVADO = "GRAVADO";

    private final VentaRepositorio ventas;
    private final LineaVentaRepositorio lineas;
    private final PagoVentaRepositorio pagos;
    private final ClienteRepositorio clientes;
    private final CatalogoApi catalogo;
    private final ModoVentas modo;
    private final CuentasCobrarServicio cuentasCobrar;
    private final DevolucionesServicio devoluciones;

    VentasComprobanteServicio(VentaRepositorio ventas, LineaVentaRepositorio lineas, PagoVentaRepositorio pagos,
                              ClienteRepositorio clientes, CatalogoApi catalogo, ModoVentas modo,
                              CuentasCobrarServicio cuentasCobrar, DevolucionesServicio devoluciones) {
        this.ventas = ventas;
        this.lineas = lineas;
        this.pagos = pagos;
        this.clientes = clientes;
        this.catalogo = catalogo;
        this.modo = modo;
        this.cuentasCobrar = cuentasCobrar;
        this.devoluciones = devoluciones;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Venta> venta(UUID ventaId) {
        return ventas.findById(ventaId).map(this::venta);
    }

    private VentasComprobante.Venta venta(pe.gestion.ventas.datos.Venta v) {
        List<VentaDetalle.Linea> ls = lineas.findByVentaIdOrderByIdAsc(v.getId());
        List<BigDecimal> netos = ImportesNetos.deLineas(v, ls);
        Map<UUID, ProductoInfo> productos = catalogo.productos(ls.stream().map(VentaDetalle.Linea::getProductoId)
                .toList());
        List<Linea> resultado = new ArrayList<>();
        for (int i = 0; i < ls.size(); i++) {
            VentaDetalle.Linea l = ls.get(i);
            resultado.add(linea(l.getId(), productos.get(l.getProductoId()), l.getProductoId(), l.getCantidad(),
                    netos.get(i)));
        }
        BigDecimal envio = ImportesNetos.envio(v);
        if (envio.signum() > 0) {
            resultado.add(new Linea(null, null, null, ENVIO, null, BigDecimal.ONE, envio, GRAVADO, true));
        }
        BigDecimal aCuenta = pagos.findByVentaId(v.getId()).stream().filter(p -> modo.esACuenta(p.getMedioPago()))
                .map(VentaDetalle.Pago::getMonto).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new VentasComprobante.Venta(v.getId(), v.getSedeId(), v.getNumero(), v.getFechaHora(), v.getEstado(),
                cliente(v.getClienteId()), resultado, ImportesNetos.dinero(v.getTotal()), ImportesNetos.dinero(aCuenta),
                cuentasCobrar.vencimientoDeVenta(v.getId()).orElse(null));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Devolucion> devolucion(UUID devolucionId) {
        return devoluciones.devolucion(devolucionId).map(d -> {
            List<VentaDevolucion.Linea> devueltas = devoluciones.lineasDe(d.getId());
            // En el orden de las líneas de la venta.
            Map<UUID, Integer> orden = new java.util.HashMap<>();
            List<VentaDetalle.Linea> vendidas = lineas.findByVentaIdOrderByIdAsc(d.getVentaId());
            for (int i = 0; i < vendidas.size(); i++) orden.put(vendidas.get(i).getId(), i);
            Map<UUID, ProductoInfo> productos = catalogo.productos(devueltas.stream()
                    .map(VentaDevolucion.Linea::getProductoId).toList());
            List<Linea> resultado = devueltas.stream()
                    .sorted(java.util.Comparator.comparing(l -> orden.getOrDefault(l.getVentaLineaId(), 0)))
                    .map(l -> linea(l.getVentaLineaId(), productos.get(l.getProductoId()), l.getProductoId(),
                            l.getCantidad(), l.getImporte()))
                    .toList();
            return new Devolucion(d.getId(), d.getVentaId(), d.getFechaHora(), d.getMotivo(), resultado,
                    ImportesNetos.dinero(d.getTotal()));
        });
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Linea> producto(UUID productoId) {
        if (productoId == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(catalogo.productos(List.of(productoId)).get(productoId))
                .map(p -> linea(null, p, productoId, null, null));
    }

    private static Linea linea(UUID ventaLineaId, ProductoInfo p, UUID productoId, BigDecimal cantidad,
                               BigDecimal importe) {
        return new Linea(ventaLineaId, productoId, p == null ? null : p.codigo(), p == null ? null : p.nombre(),
                p == null ? null : p.unidad(), cantidad, importe,
                p == null || p.afectacionIgv() == null ? GRAVADO : p.afectacionIgv(), false);
    }

    private VentasComprobante.Cliente cliente(UUID clienteId) {
        if (clienteId == null) {
            return null;
        }
        return clientes.findById(clienteId).map(VentasComprobanteServicio::cliente).orElse(null);
    }

    private static VentasComprobante.Cliente cliente(pe.gestion.ventas.datos.Cliente c) {
        return new VentasComprobante.Cliente(c.getId(), c.getTipoDocumento(), c.getNumeroDocumento(), c.getNombre());
    }
}
