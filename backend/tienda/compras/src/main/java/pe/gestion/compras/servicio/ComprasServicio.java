package pe.gestion.compras.servicio;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.catalogo.CatalogoApi;
import pe.gestion.catalogo.CatalogoApi.ProductoInfo;
import pe.gestion.compartido.api.FinanciamientoCompras;
import pe.gestion.compartido.api.ListasValores;
import pe.gestion.compartido.api.OperacionesCompraCaja;
import pe.gestion.compartido.api.Pagina;
import pe.gestion.compartido.api.SedeConsulta;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.seguridad.UsuarioActual;
import pe.gestion.compras.datos.Compra;
import pe.gestion.compras.datos.CompraLinea;
import pe.gestion.compras.datos.CompraPago;
import pe.gestion.compras.datos.PedidoCompra;
import pe.gestion.compras.datos.Proveedor;
import pe.gestion.compras.datos.Recepcion;
import pe.gestion.compras.datos.RepositoriosCompras.CompraLineaRepositorio;
import pe.gestion.compras.datos.RepositoriosCompras.CompraPagoRepositorio;
import pe.gestion.compras.datos.RepositoriosCompras.CompraRepositorio;
import pe.gestion.compras.datos.RepositoriosCompras.PedidoRepositorio;
import pe.gestion.compras.datos.RepositoriosCompras.RecepcionLineaRepositorio;
import pe.gestion.compras.datos.RepositoriosCompras.RecepcionRepositorio;
import pe.gestion.compras.servicio.SoporteCompras.PagoDatos;
import pe.gestion.compras.servicio.SoporteCompras.Registro;

/**
 * Compras de mercadería: registro con líneas, comprobante y pagos al contado, a crédito o mixtos; vínculo con el
 * pedido de origen; corrección del comprobante; anulación con reversión del dinero y de la deuda; consultas.
 */
@Service
public class ComprasServicio {

    /** Relleno del parámetro de sedes cuando la consulta no filtra por sede (la lista no puede ir vacía). */
    static final UUID SIN_SEDE = new UUID(0, 0);

    public record LineaDatos(String descripcion, UUID productoId, BigDecimal cantidad, BigDecimal costoUnitario,
                             List<String> tallas, List<String> colores, UUID pedidoLineaId) {}

    public record CompraDatos(UUID sedeId, UUID proveedorId, LocalDate fecha, String tipoComprobante, String serie,
                              String numero, UUID pedidoId, String nota, List<LineaDatos> lineas,
                              List<PagoDatos> pagos) {}

    public record ComprobanteDatos(String tipoComprobante, String serie, String numero, String nota) {}

    public record LineaVista(UUID id, int orden, String descripcion, UUID productoId, String productoCodigo,
                             BigDecimal cantidad, BigDecimal costoUnitario, BigDecimal importe, List<String> tallas,
                             List<String> colores, UUID pedidoLineaId) {}

    public record PagoVista(UUID id, String origen, BigDecimal monto, String medio, String referencia,
                            UUID sesionId, UUID apartadoId, UUID movimientoId, UUID cuentaId, boolean revertido) {}

    public record CompraVista(UUID id, UUID sedeId, UUID proveedorId, String proveedor, LocalDate fecha,
                              String tipoComprobante, String serie, String numero, UUID pedidoId, String pedido,
                              String nota, BigDecimal total, BigDecimal pagado, BigDecimal credito, String estado,
                              UUID recepcionId, String recepcion, String estadoRecepcion, String motivoAnulacion,
                              OffsetDateTime anuladoEn, OffsetDateTime registradoEn, UUID registradoPor,
                              UUID modificadoPor, OffsetDateTime modificadoEn,
                              List<LineaVista> lineas, List<PagoVista> pagos,
                              CuentasPagarServicio.DocumentoVista documento,
                              List<AdjuntosServicio.AdjuntoVista> adjuntos,
                              List<FinanciamientoCompras.Financiamiento> prestamos) {}

    public record ResultadoCompra(CompraVista compra, boolean repetida) {}

    public record ConsultaCompras(BigDecimal total, BigDecimal pagado, BigDecimal credito, long cantidad, int pagina,
                                  int tamano, List<CompraVista> compras) {}

    @PersistenceContext
    private EntityManager em;

    private final CompraRepositorio compras;
    private final CompraLineaRepositorio lineas;
    private final CompraPagoRepositorio pagos;
    private final PedidoRepositorio pedidosRepo;
    private final RecepcionRepositorio recepciones;
    private final RecepcionLineaRepositorio lineasRecepcion;
    private final PedidosServicio pedidos;
    private final CuentasPagarServicio cuentas;
    private final SoporteCompras soporte;
    private final SedeConsulta sedes;
    private final CatalogoApi catalogo;
    private final AdjuntosServicio adjuntos;
    private final ObjectProvider<FinanciamientoCompras> financiamiento;

    ComprasServicio(CompraRepositorio compras, CompraLineaRepositorio lineas, CompraPagoRepositorio pagos,
                    PedidoRepositorio pedidosRepo, RecepcionRepositorio recepciones,
                    RecepcionLineaRepositorio lineasRecepcion, PedidosServicio pedidos, CuentasPagarServicio cuentas,
                    SoporteCompras soporte, SedeConsulta sedes, CatalogoApi catalogo,
                    AdjuntosServicio adjuntos, ObjectProvider<FinanciamientoCompras> financiamiento) {
        this.financiamiento = financiamiento;
        this.compras = compras;
        this.lineas = lineas;
        this.pagos = pagos;
        this.pedidosRepo = pedidosRepo;
        this.recepciones = recepciones;
        this.lineasRecepcion = lineasRecepcion;
        this.pedidos = pedidos;
        this.cuentas = cuentas;
        this.soporte = soporte;
        this.sedes = sedes;
        this.catalogo = catalogo;
        this.adjuntos = adjuntos;
    }

    // ---------- Registro ----------

    private record Comprobante(String tipo, String serie, String numero) {}

    private Comprobante comprobante(String tipo, String serie, String numero, UUID proveedor, UUID compraId) {
        String t = SoporteCompras.texto(tipo) == null ? null
                : soporte.itemActivo(ListasValores.TIPO_COMPROBANTE_COMPRA, tipo, "tipoComprobante");
        String s = SoporteCompras.largo(SoporteCompras.texto(serie), 10, "serie");
        String n = SoporteCompras.largo(SoporteCompras.texto(numero), 20, "numero");
        if ((s != null || n != null) && t == null) {
            throw ErrorNegocio.validacion("tipoComprobante", "Indique el tipo de comprobante");
        }
        if (s != null && n == null) {
            throw ErrorNegocio.validacion("numero", "Indique el número del comprobante");
        }
        if (proveedor != null && n != null && compras.comprobanteEnUso(proveedor, t, s == null ? "" : s, n,
                compraId == null ? new UUID(0, 0) : compraId)) {
            throw ErrorNegocio.conflicto("El comprobante " + (s == null ? "" : s + "-") + n
                    + " del proveedor ya está registrado en otra compra vigente");
        }
        return new Comprobante(t, s, n);
    }

    @Transactional
    public ResultadoCompra registrar(CompraDatos d, String clave) {
        String idem = SoporteCompras.clave(clave);
        if (idem != null) {
            Optional<Compra> previa = compras.findByIdempotencia(idem);
            if (previa.isPresent()) {
                soporte.exigirClavePropia(previa.get().getSedeId());
                return new ResultadoCompra(vista(previa.get()), true);
            }
        }
        UUID sede = sedes.resolverParaEscribir(d.sedeId());
        LocalDate fecha = SoporteCompras.fechaNoFutura(d.fecha(), "fecha");
        Proveedor proveedor = d.proveedorId() == null ? null : soporte.proveedorActivo(d.proveedorId(), "proveedorId");
        Comprobante cp = comprobante(d.tipoComprobante(), d.serie(), d.numero(),
                proveedor == null ? null : proveedor.getId(), null);
        PedidoCompra pedido = d.pedidoId() == null ? null : pedidos.pedidoParaCompra(d.pedidoId(), sede);

        if (d.lineas() == null || d.lineas().isEmpty()) {
            throw ErrorNegocio.validacion("lineas", "Indique al menos una línea");
        }
        if (d.lineas().size() > 500) {
            throw ErrorNegocio.validacion("lineas", "Máximo 500 líneas por compra");
        }
        Map<UUID, ProductoInfo> productos = catalogo.productos(d.lineas().stream().map(LineaDatos::productoId)
                .filter(Objects::nonNull).collect(Collectors.toSet()));
        List<CompraLinea> nuevas = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;
        int orden = 0;
        for (LineaDatos l : d.lineas()) {
            String campo = "lineas[" + orden + "]";
            ProductoInfo p = null;
            if (l.productoId() != null) {
                p = productos.get(l.productoId());
                if (p == null || !p.activo()) {
                    throw ErrorNegocio.validacion(campo + ".productoId", "Producto no encontrado o desactivado");
                }
            }
            String descripcion = SoporteCompras.texto(l.descripcion());
            if (descripcion == null && p != null) descripcion = p.nombre();
            if (descripcion == null) {
                throw ErrorNegocio.validacion(campo + ".descripcion", "Describa la línea o vincule un producto");
            }
            if (l.cantidad() == null || l.cantidad().signum() <= 0) {
                throw ErrorNegocio.validacion(campo + ".cantidad", "La cantidad debe ser mayor que cero");
            }
            if (l.costoUnitario() == null || l.costoUnitario().signum() < 0) {
                throw ErrorNegocio.validacion(campo + ".costoUnitario", "Indique el costo unitario (cero o más)");
            }
            UUID lineaPedido = null;
            if (l.pedidoLineaId() != null) {
                if (pedido == null) {
                    throw ErrorNegocio.validacion(campo + ".pedidoLineaId", "Indique el pedido de origen de la compra");
                }
                lineaPedido = pedidos.lineaParaCompra(pedido.getId(), l.pedidoLineaId(), campo + ".pedidoLineaId")
                        .getId();
            }
            CompraLinea cl = new CompraLinea();
            cl.setOrden(++orden);
            cl.setDescripcion(SoporteCompras.largo(descripcion, 300, campo + ".descripcion"));
            cl.setProductoId(p == null ? null : p.id());
            cl.setCantidad(l.cantidad());
            cl.setCostoUnitario(l.costoUnitario());
            cl.setTallas(soporte.codigos(ListasValores.TALLA, l.tallas(), campo + ".tallas"));
            cl.setColores(soporte.codigos(ListasValores.COLOR, l.colores(), campo + ".colores"));
            cl.setPedidoLineaId(lineaPedido);
            nuevas.add(cl);
            total = total.add(l.cantidad().multiply(l.costoUnitario()));
        }
        total = total.setScale(2, RoundingMode.HALF_UP);

        List<PagoDatos> pedidosPago = d.pagos() == null ? List.of() : d.pagos();
        List<BigDecimal> montos = new ArrayList<>();
        BigDecimal pagado = BigDecimal.ZERO.setScale(2);
        for (int i = 0; i < pedidosPago.size(); i++) {
            BigDecimal m = soporte.validarPago(pedidosPago.get(i), "pagos[" + i + "]", true);
            montos.add(m);
            pagado = pagado.add(m);
        }
        if (pagado.compareTo(total) > 0) {
            throw ErrorNegocio.validacion("pagos", "Los pagos (" + pagado.toPlainString() + ") superan el total de la compra ("
                    + total.toPlainString() + ")");
        }
        BigDecimal credito = total.subtract(pagado);
        if (credito.signum() > 0 && proveedor == null) {
            throw ErrorNegocio.regla("CREDITO_SIN_PROVEEDOR", "Quedan " + credito.toPlainString()
                    + " a crédito: indique el proveedor o registre el pago completo").con("credito", credito);
        }

        Compra c = new Compra();
        c.setSedeId(sede);
        c.setProveedorId(proveedor == null ? null : proveedor.getId());
        c.setFecha(fecha);
        c.setTipoComprobante(cp.tipo());
        c.setSerie(cp.serie());
        c.setNumero(cp.numero());
        c.setPedidoId(pedido == null ? null : pedido.getId());
        c.setNota(SoporteCompras.largo(SoporteCompras.texto(d.nota()), 500, "nota"));
        c.setTotal(total);
        c.setPagado(pagado);
        c.setCredito(credito);
        c.setIdempotencia(idem);
        if (credito.signum() > 0) {
            // Antes que la caja o la cuenta que pagan, en el mismo orden que un abono: así no se esperan entre sí.
            cuentas.bloquearProveedor(proveedor.getId());
        }
        try {
            c = compras.saveAndFlush(c);
        } catch (DataIntegrityViolationException e) {
            throw ErrorNegocio.conflicto("Ya se está procesando una compra con la misma clave o el mismo comprobante");
        }
        for (CompraLinea cl : nuevas) {
            cl.setCompraId(c.getId());
            lineas.save(cl);
        }
        String nombreProv = proveedor == null ? null : proveedor.getNombre();
        String motivo = "Compra de mercadería" + (nombreProv == null ? "" : " a " + nombreProv);
        for (int i = 0; i < pedidosPago.size(); i++) {
            PagoDatos p = pedidosPago.get(i);
            Registro r = soporte.salida(sede, p, montos.get(i), OperacionesCompraCaja.CATEGORIA_COMPRA,
                    c.getProveedorId(), nombreProv, null, OperacionesCompraCaja.ORIGEN_COMPRA, c.getId(), fecha, motivo);
            CompraPago cpg = new CompraPago();
            cpg.setCompraId(c.getId());
            cpg.setOrigen(p.origen());
            cpg.setMonto(montos.get(i));
            cpg.setMedio(SoporteCompras.EXTERNO.equals(p.origen()) ? SoporteCompras.texto(p.medio()) : null);
            cpg.setReferencia(SoporteCompras.texto(p.referencia()));
            cpg.setSesionId(r.sesionId());
            cpg.setApartadoId(r.apartadoId());
            cpg.setMovimientoId(r.movimientoId());
            cpg.setCuentaId(SoporteCompras.CUENTA.equals(p.origen()) ? p.cuentaId() : null);
            pagos.save(cpg);
        }
        if (credito.signum() > 0) {
            cuentas.generarDeCompra(c, proveedor);
        }
        em.flush();
        pedidos.actualizarPorCompra(nuevas.stream().map(CompraLinea::getPedidoLineaId).filter(Objects::nonNull)
                .toList(), true);
        em.flush();
        return new ResultadoCompra(vista(c), false);
    }

    /** La compra bloqueada, si es de una sede del usuario; antes de mirar su estado. */
    private Compra bloqueada(UUID id) {
        Compra c = compras.bloquear(id).orElseThrow(() -> ErrorNegocio.noEncontrado("Compra no encontrada"));
        sedes.resolver(c.getSedeId());
        return c;
    }

    @Transactional
    public CompraVista corregirComprobante(UUID id, ComprobanteDatos d) {
        Compra c = bloqueada(id);
        if (!c.vigente()) {
            throw ErrorNegocio.conflicto("La compra está anulada");
        }
        Comprobante cp = comprobante(d.tipoComprobante(), d.serie(), d.numero(), c.getProveedorId(), c.getId());
        c.setTipoComprobante(cp.tipo());
        c.setSerie(cp.serie());
        c.setNumero(cp.numero());
        if (d.nota() != null) {
            c.setNota(SoporteCompras.largo(SoporteCompras.texto(d.nota()), 500, "nota"));
        }
        compras.saveAndFlush(c);
        return vista(c);
    }

    // ---------- Anulación ----------

    @Transactional
    public CompraVista anular(UUID id, String motivo, UUID cajaId) {
        String m = SoporteCompras.largo(SoporteCompras.obligatorio(motivo, "motivo",
                "El motivo de anulación es obligatorio"), 300, "motivo");
        Compra c = bloqueada(id);
        if (!c.vigente()) {
            throw ErrorNegocio.conflicto("La compra ya está anulada");
        }
        if (c.getRecepcionId() != null) {
            Recepcion r = recepciones.bloquear(c.getRecepcionId()).orElseThrow();
            if (Recepcion.APROBADA.equals(r.getEstado())) {
                throw ErrorNegocio.regla("COMPRA_INGRESADA", "La mercadería de la compra ya entró al stock con la "
                        + "recepción " + r.getNumero() + "; corrija con un ajuste de inventario");
            }
            if (r.vigente()) {
                lineasRecepcion.quitarCompra(r.getId(), c.getId());
            }
            c.setRecepcionId(null);
        }
        cuentas.anularDeCompra(c);
        String nombreProv = soporte.nombreProveedor(c.getProveedorId());
        for (CompraPago p : pagos.findByCompraId(c.getId())) {
            if (p.isRevertido()) continue;
            soporte.revertir(c.getSedeId(), p.getOrigen(), cajaId, p.getApartadoId(), p.getMonto(),
                    OperacionesCompraCaja.CATEGORIA_COMPRA, c.getProveedorId(), nombreProv,
                    OperacionesCompraCaja.ORIGEN_COMPRA, OperacionesCompraCaja.ORIGEN_ANULACION_COMPRA, c.getId(), "Anulación de compra: " + m);
            p.setRevertido(true);
        }
        c.setEstado(Compra.ANULADA);
        c.setMotivoAnulacion(m);
        c.setAnuladoPor(UsuarioActual.id().orElse(null));
        c.setAnuladoEn(OffsetDateTime.now());
        compras.saveAndFlush(c);
        pedidos.actualizarPorCompra(lineas.findByCompraIdOrderByOrdenAsc(c.getId()).stream()
                .map(CompraLinea::getPedidoLineaId).filter(Objects::nonNull).toList(), false);
        return vista(c);
    }

    // ---------- Consultas ----------

    @Transactional(readOnly = true)
    public CompraVista detalle(UUID id) {
        return vista(compras.findById(id).filter(c -> sedes.visible(c.getSedeId()))
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Compra no encontrada")));
    }

    @Transactional(readOnly = true)
    public ConsultaCompras consultar(UUID sedeId, UUID proveedorId, String estado, LocalDate desde, LocalDate hasta,
                                     int pagina, int tamano) {
        if (pagina < 0 || tamano < 1 || tamano > 200) {
            throw ErrorNegocio.validacion("tamano", "Página desde 0 y tamaño entre 1 y 200");
        }
        // Sin sedeId, las compras de las sedes del usuario.
        java.util.Optional<java.util.Set<UUID>> visibles = sedes.paraConsulta(sedeId);
        List<Compra> todas = compras.consultar(visibles.isEmpty(), visibles.orElse(java.util.Set.of(SIN_SEDE)), proveedorId,
                estado == null ? null : estado.toUpperCase(Locale.ROOT), desde, hasta);
        List<Compra> vigentes = todas.stream().filter(Compra::vigente).toList();
        BigDecimal total = vigentes.stream().map(Compra::getTotal).reduce(SoporteCompras.CERO, BigDecimal::add);
        BigDecimal pagado = vigentes.stream().map(Compra::getPagado).reduce(SoporteCompras.CERO, BigDecimal::add);
        BigDecimal credito = vigentes.stream().map(Compra::getCredito).reduce(SoporteCompras.CERO, BigDecimal::add);
        List<CompraVista> pag = todas.stream().skip((long) pagina * tamano).limit(tamano).map(this::vista).toList();
        return new ConsultaCompras(total, pagado, credito, todas.size(), pagina, tamano, pag);
    }

    /** Líneas de una compra, para armar recepciones. */
    List<CompraLinea> lineasDe(UUID compraId) {
        return lineas.findByCompraIdOrderByOrdenAsc(compraId);
    }

    CompraVista vista(Compra c) {
        List<CompraLinea> ls = lineas.findByCompraIdOrderByOrdenAsc(c.getId());
        Map<UUID, ProductoInfo> productos = catalogo.productos(ls.stream().map(CompraLinea::getProductoId)
                .filter(Objects::nonNull).collect(Collectors.toSet()));
        List<LineaVista> lv = ls.stream().map(l -> new LineaVista(l.getId(), l.getOrden(), l.getDescripcion(),
                l.getProductoId(), l.getProductoId() == null || !productos.containsKey(l.getProductoId()) ? null
                : productos.get(l.getProductoId()).codigo(), l.getCantidad(), l.getCostoUnitario(),
                l.getCantidad().multiply(l.getCostoUnitario()).setScale(2, RoundingMode.HALF_UP), l.getTallas(),
                l.getColores(), l.getPedidoLineaId())).toList();
        List<PagoVista> pv = pagos.findByCompraId(c.getId()).stream().map(p -> new PagoVista(p.getId(), p.getOrigen(),
                p.getMonto(), p.getMedio(), p.getReferencia(), p.getSesionId(), p.getApartadoId(), p.getMovimientoId(),
                p.getCuentaId(), p.isRevertido())).toList();
        PedidoCompra pedido = c.getPedidoId() == null ? null : pedidosRepo.findById(c.getPedidoId()).orElse(null);
        Recepcion r = c.getRecepcionId() == null ? null : recepciones.findById(c.getRecepcionId()).orElse(null);
        return new CompraVista(c.getId(), c.getSedeId(), c.getProveedorId(), soporte.nombreProveedor(c.getProveedorId()),
                c.getFecha(), c.getTipoComprobante(), c.getSerie(), c.getNumero(), c.getPedidoId(),
                pedido == null ? null : pedido.getNumero(), c.getNota(), c.getTotal(), c.getPagado(), c.getCredito(),
                c.getEstado(), c.getRecepcionId(), r == null ? null : r.getNumero(), r == null ? null : r.getEstado(),
                c.getMotivoAnulacion(), c.getAnuladoEn(), c.getCreadoEn(), c.getCreadoPor(), c.getModificadoPor(),
                c.getModificadoEn(), lv, pv,
                cuentas.documentoDeCompra(c.getId()).orElse(null), adjuntos.de(AdjuntosServicio.COMPRA, c.getId()),
                Optional.ofNullable(financiamiento.getIfAvailable()).map(f -> f.prestamosDe(c.getId()))
                        .orElse(List.of()));
    }
}
