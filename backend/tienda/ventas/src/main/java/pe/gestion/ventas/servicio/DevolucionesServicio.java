package pe.gestion.ventas.servicio;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.almacenes.AlmacenesApi;
import pe.gestion.almacenes.AlmacenesApi.AlmacenInfo;
import pe.gestion.compartido.api.ComprobantesVenta;
import pe.gestion.compartido.api.RegistroCaja;
import pe.gestion.compartido.api.SedeConsulta;
import pe.gestion.compartido.auditoria.Accion;
import pe.gestion.compartido.auditoria.Cambios;
import pe.gestion.compartido.auditoria.RegistroAuditoria;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.UsuarioActual;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.inventario.InventarioApi;
import pe.gestion.ventas.datos.RepositoriosVentas.DevolucionLineaRepositorio;
import pe.gestion.ventas.datos.RepositoriosVentas.DevolucionRepositorio;
import pe.gestion.ventas.datos.RepositoriosVentas.LineaVentaRepositorio;
import pe.gestion.ventas.datos.RepositoriosVentas.PagoVentaRepositorio;
import pe.gestion.ventas.datos.RepositoriosVentas.VentaRepositorio;
import pe.gestion.ventas.datos.Venta;
import pe.gestion.ventas.datos.VentaDetalle;
import pe.gestion.ventas.datos.VentaDevolucion;

/**
 * Devolución parcial de una venta detallada: valida las cantidades contra lo vendido y lo ya devuelto con la venta
 * bloqueada, devuelve el stock con un ingreso DEVOLUCION_VENTA y reembolsa el monto: primero baja el documento por
 * cobrar de la venta y el resto sale de caja en efectivo. Devolver todo lo que queda deja la venta DEVUELTA. Una venta
 * pagada en línea no se reembolsa en caja: se avisa que el reembolso va aparte.
 */
@Service
public class DevolucionesServicio {

    public static final String ORIGEN = "DEVOLUCION_VENTA";

    public record LineaSolicitud(UUID lineaId, BigDecimal cantidad) {}

    public record Solicitud(List<LineaSolicitud> lineas, String motivo, UUID almacenId, UUID cajaId) {}

    public record LineaDevueltaVista(UUID id, UUID ventaLineaId, UUID productoId, BigDecimal cantidad,
                                     BigDecimal importe) {}

    /**
     * Devolución registrada: {@code aCuenta} es lo que bajó el documento por cobrar, {@code efectivo} lo que salió de
     * caja y {@code aviso} el aviso de reembolso pendiente si la venta se pagó en línea.
     */
    public record DevolucionVista(UUID id, UUID ventaId, long ventaNumero, OffsetDateTime fechaHora, String motivo,
                                  UUID almacenId, BigDecimal total, BigDecimal aCuenta, BigDecimal efectivo,
                                  UUID cajaSesionId, UUID movimientoId, UUID usuarioId,
                                  List<LineaDevueltaVista> lineas, String estadoVenta, String aviso) {}

    /** Lo devuelto de una línea de venta: cantidad e importe acumulados. */
    record Devuelto(BigDecimal cantidad, BigDecimal importe) {
        static final Devuelto NADA = new Devuelto(BigDecimal.ZERO, BigDecimal.ZERO.setScale(2));

        Devuelto mas(BigDecimal c, BigDecimal i) {
            return new Devuelto(cantidad.add(c), importe.add(i));
        }
    }

    private final VentaRepositorio ventas;
    private final LineaVentaRepositorio lineas;
    private final PagoVentaRepositorio pagos;
    private final DevolucionRepositorio devoluciones;
    private final DevolucionLineaRepositorio lineasDevueltas;
    private final ModoVentas modo;
    private final SedeConsulta sedes;
    private final AlmacenesApi almacenes;
    private final InventarioApi inventario;
    private final CuentasCobrarServicio cuentasCobrar;
    private final ObjectProvider<RegistroCaja> caja;
    private final ObjectProvider<ComprobantesVenta> comprobantes;
    private final RegistroAuditoria auditoria;

    DevolucionesServicio(VentaRepositorio ventas, LineaVentaRepositorio lineas, PagoVentaRepositorio pagos,
                         DevolucionRepositorio devoluciones, DevolucionLineaRepositorio lineasDevueltas,
                         ModoVentas modo, SedeConsulta sedes, AlmacenesApi almacenes, InventarioApi inventario,
                         CuentasCobrarServicio cuentasCobrar, ObjectProvider<RegistroCaja> caja,
                         ObjectProvider<ComprobantesVenta> comprobantes, RegistroAuditoria auditoria) {
        this.ventas = ventas;
        this.lineas = lineas;
        this.pagos = pagos;
        this.devoluciones = devoluciones;
        this.lineasDevueltas = lineasDevueltas;
        this.modo = modo;
        this.sedes = sedes;
        this.almacenes = almacenes;
        this.inventario = inventario;
        this.cuentasCobrar = cuentasCobrar;
        this.caja = caja;
        this.comprobantes = comprobantes;
        this.auditoria = auditoria;
    }

    @Transactional
    public DevolucionVista devolver(UUID ventaId, Solicitud s) {
        String motivo = s == null || s.motivo() == null ? "" : s.motivo().trim();
        if (motivo.isEmpty()) {
            throw ErrorNegocio.validacion("motivo", "El motivo de la devolución es obligatorio");
        }
        if (motivo.length() > 300) {
            throw ErrorNegocio.validacion("motivo", "El motivo admite hasta 300 caracteres");
        }
        if (s.lineas() == null || s.lineas().isEmpty()) {
            throw ErrorNegocio.validacion("lineas", "Indique al menos una línea a devolver");
        }
        Venta v = ventas.bloquear(ventaId).orElseThrow(() -> ErrorNegocio.noEncontrado("Venta no encontrada"));
        sedes.resolverParaEscribir(v.getSedeId());
        if (Venta.ANULADA.equals(v.getEstado())) {
            throw ErrorNegocio.conflicto("La venta está anulada");
        }
        if (Venta.DEVUELTA.equals(v.getEstado())) {
            throw ErrorNegocio.conflicto("La venta ya se devolvió por completo");
        }
        // Un consumo del personal cargado por planilla no se devuelve en parte: el cargo es de toda la venta.
        if (v.getCargoId() != null) {
            throw ErrorNegocio.regla("DEVOLUCION_NO_PERMITIDA",
                    "La venta se cargó al empleado por planilla: no admite devoluciones parciales; anúlela");
        }

        List<VentaDetalle.Linea> ls = lineas.findByVentaIdOrderByIdAsc(v.getId());
        List<BigDecimal> netos = ImportesNetos.deLineas(v, ls);
        Map<UUID, Integer> indice = new HashMap<>();
        for (int i = 0; i < ls.size(); i++) indice.put(ls.get(i).getId(), i);
        Map<UUID, Devuelto> previo = devueltoPorLinea(ls);

        Map<UUID, BigDecimal> pedidas = new LinkedHashMap<>();
        for (int i = 0; i < s.lineas().size(); i++) {
            LineaSolicitud l = s.lineas().get(i);
            String campo = "lineas[" + i + "]";
            if (l == null || l.lineaId() == null) {
                throw ErrorNegocio.validacion(campo + ".lineaId", "Indique la línea de la venta");
            }
            if (!indice.containsKey(l.lineaId())) {
                throw ErrorNegocio.validacion(campo + ".lineaId", "La línea no pertenece a la venta");
            }
            if (l.cantidad() == null || l.cantidad().signum() <= 0) {
                throw ErrorNegocio.validacion(campo + ".cantidad", "La cantidad debe ser mayor que cero");
            }
            pedidas.merge(l.lineaId(), l.cantidad(), BigDecimal::add);
        }
        for (Map.Entry<UUID, BigDecimal> p : pedidas.entrySet()) {
            VentaDetalle.Linea l = ls.get(indice.get(p.getKey()));
            BigDecimal disponible = l.getCantidad().subtract(previo.getOrDefault(l.getId(), Devuelto.NADA).cantidad());
            if (p.getValue().compareTo(disponible) > 0) {
                throw ErrorNegocio.regla("CANTIDAD_EXCEDE_VENDIDO", "Se pide devolver "
                                + p.getValue().stripTrailingZeros().toPlainString() + " y quedan "
                                + disponible.stripTrailingZeros().toPlainString() + " por devolver de la línea")
                        .con("lineaId", l.getId())
                        .con("disponible", disponible);
            }
        }
        AlmacenInfo almacen = almacenes.activoRequerido(s.almacenId() != null ? s.almacenId() : v.getAlmacenId(),
                "almacenId");
        // El stock vuelve a un almacén de la sede de la venta: llevarlo a otra sede es un traslado.
        if (!v.getSedeId().equals(almacen.sedeId())) {
            throw ErrorNegocio.validacion("almacenId", "El almacén no pertenece a la sede de la venta");
        }

        // Importes: el neto unitario de la línea por la cantidad devuelta; la línea completa suma su neto exacto.
        BigDecimal total = BigDecimal.ZERO.setScale(2);
        Map<UUID, BigDecimal> importes = new LinkedHashMap<>();
        for (Map.Entry<UUID, BigDecimal> p : pedidas.entrySet()) {
            int i = indice.get(p.getKey());
            VentaDetalle.Linea l = ls.get(i);
            Devuelto d = previo.getOrDefault(l.getId(), Devuelto.NADA);
            BigDecimal importe = ImportesNetos.devuelto(netos.get(i), l.getCantidad(), d.cantidad(), d.importe(),
                    p.getValue());
            importes.put(l.getId(), importe);
            total = total.add(importe);
        }

        VentaDevolucion dev = devoluciones.saveAndFlush(new VentaDevolucion(v.getId(), v.getSedeId(), motivo,
                almacen.id(), total, UsuarioActual.id().orElse(null)));
        List<VentaDevolucion.Linea> guardadas = new ArrayList<>();
        List<InventarioApi.LineaIngreso> ingreso = new ArrayList<>();
        Map<UUID, BigDecimal> costos = costosUnitarios(v, ls);
        for (Map.Entry<UUID, BigDecimal> p : pedidas.entrySet()) {
            VentaDetalle.Linea l = ls.get(indice.get(p.getKey()));
            guardadas.add(lineasDevueltas.save(new VentaDevolucion.Linea(dev.getId(), l.getId(), l.getProductoId(),
                    p.getValue(), importes.get(l.getId()))));
            ingreso.add(new InventarioApi.LineaIngreso(l.getProductoId(), p.getValue(), costos.get(l.getProductoId())));
        }

        // Reembolso: primero el documento por cobrar; el resto en efectivo, salvo un pago en línea.
        boolean enLinea = pagos.findByVentaId(v.getId()).stream().anyMatch(p -> modo.esEnLinea(p.getMedioPago()));
        BigDecimal aCuenta = cuentasCobrar.reducir(v, total);
        BigDecimal resto = total.subtract(aCuenta);
        BigDecimal efectivo = BigDecimal.ZERO.setScale(2);
        UUID sesion = null;
        String aviso = null;
        if (resto.signum() > 0) {
            if (enLinea) {
                aviso = VentasServicio.AVISO_REEMBOLSO_PENDIENTE;
            } else {
                efectivo = resto;
                RegistroCaja registro = caja.getIfAvailable();
                if (registro != null) {
                    sesion = registro.registrar(new RegistroCaja.Operacion(v.getSedeId(), s.cajaId(),
                            RegistroCaja.EGRESO, ORIGEN, dev.getId(), "Devolución de la venta " + v.getNumero() + ": "
                            + motivo, List.of(new RegistroCaja.Pago(modo.medioEfectivo(), resto)))).orElse(null);
                }
            }
        }
        // El stock va al final, como en la venta (cliente, caja y productos), para que no se bloqueen entre sí.
        dev.setMovimientoId(inventario.registrarDevolucionVenta(almacen.id(), ingreso, Fechas.hoy(),
                "DEVOLUCION VENTA " + v.getNumero()));
        dev.reembolso(aCuenta, efectivo, sesion);
        devoluciones.saveAndFlush(dev);

        String estadoAntes = v.getEstado();
        boolean todo = true;
        for (VentaDetalle.Linea l : ls) {
            BigDecimal devuelta = previo.getOrDefault(l.getId(), Devuelto.NADA).cantidad()
                    .add(pedidas.getOrDefault(l.getId(), BigDecimal.ZERO));
            if (devuelta.compareTo(l.getCantidad()) < 0) {
                todo = false;
                break;
            }
        }
        if (todo) {
            v.devolver();
        }
        Venta guardada = ventas.saveAndFlush(v);

        List<Map<String, Object>> detalleLineas = new ArrayList<>();
        for (VentaDevolucion.Linea l : guardadas) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("lineaId", l.getVentaLineaId());
            m.put("productoId", l.getProductoId());
            m.put("cantidad", l.getCantidad());
            m.put("importe", l.getImporte());
            detalleLineas.add(m);
        }
        auditoria.accion(Accion.de(Modulos.VENTAS, "VENTAS.VENTA_DEVUELTA", "VENTA", guardada.getId())
                .sede(guardada.getSedeId())
                .cambios(Cambios.nuevos().de("estado", estadoAntes, guardada.getEstado()))
                .detalle("numero", guardada.getNumero())
                .detalle("devolucionId", dev.getId())
                .detalle("total", total)
                .detalle("lineas", detalleLineas)
                .detalle("motivo", motivo)
                .detalle("aCuenta", aCuenta)
                .detalle("efectivo", efectivo)
                .detalle("cajaId", s.cajaId()));

        ComprobantesVenta cv = comprobantes.getIfAvailable();
        if (cv != null) {
            cv.alDevolver(guardada.getId(), dev.getId());
        }
        return vista(dev, guardada, guardadas, aviso);
    }

    /** Costo unitario de cada producto en la salida de la venta (el del kárdex), para que vuelva al mismo costo. */
    private Map<UUID, BigDecimal> costosUnitarios(Venta v, List<VentaDetalle.Linea> ls) {
        Map<UUID, BigDecimal> resultado = new HashMap<>();
        if (v.getMovimientoId() == null) {
            return resultado;
        }
        Map<UUID, BigDecimal> costos = inventario.costosDeSalida(List.of(v.getMovimientoId()))
                .getOrDefault(v.getMovimientoId(), Map.of());
        Map<UUID, BigDecimal> cantidades = new HashMap<>();
        ls.forEach(l -> cantidades.merge(l.getProductoId(), l.getCantidad(), BigDecimal::add));
        costos.forEach((producto, costo) -> {
            BigDecimal cantidad = cantidades.get(producto);
            if (costo != null && cantidad != null && cantidad.signum() > 0) {
                resultado.put(producto, costo.abs().divide(cantidad, 6, java.math.RoundingMode.HALF_UP));
            }
        });
        return resultado;
    }

    /** Lo devuelto hasta ahora de cada línea de la venta. */
    Map<UUID, Devuelto> devueltoPorLinea(List<VentaDetalle.Linea> ls) {
        Map<UUID, Devuelto> r = new HashMap<>();
        if (ls.isEmpty()) {
            return r;
        }
        for (VentaDevolucion.Linea d : lineasDevueltas.findByVentaLineaIdIn(ls.stream()
                .map(VentaDetalle.Linea::getId).toList())) {
            r.merge(d.getVentaLineaId(), Devuelto.NADA.mas(d.getCantidad(), d.getImporte()),
                    (a, b) -> a.mas(b.cantidad(), b.importe()));
        }
        return r;
    }

    /** Devoluciones de la venta, de la más antigua a la más reciente. */
    List<VentaDevolucion> deVenta(UUID ventaId) {
        return devoluciones.findByVentaIdOrderByFechaHoraAsc(ventaId);
    }

    /** Vistas de las devoluciones de una venta. */
    List<DevolucionVista> vistas(Venta v) {
        return deVenta(v.getId()).stream()
                .map(d -> vista(d, v, lineasDevueltas.findByDevolucionId(d.getId()), null)).toList();
    }

    Optional<VentaDevolucion> devolucion(UUID id) {
        return devoluciones.findById(id);
    }

    List<VentaDevolucion.Linea> lineasDe(UUID devolucionId) {
        return lineasDevueltas.findByDevolucionId(devolucionId);
    }

    private static DevolucionVista vista(VentaDevolucion d, Venta v, List<VentaDevolucion.Linea> ls, String aviso) {
        return new DevolucionVista(d.getId(), d.getVentaId(), v.getNumero(), d.getFechaHora(), d.getMotivo(),
                d.getAlmacenId(), d.getTotal(), d.getACuenta(), d.getEfectivo(), d.getCajaSesionId(),
                d.getMovimientoId(), d.getUsuarioId(),
                ls.stream().map(l -> new LineaDevueltaVista(l.getId(), l.getVentaLineaId(), l.getProductoId(),
                        l.getCantidad(), l.getImporte())).toList(),
                v.getEstado(), aviso);
    }
}
