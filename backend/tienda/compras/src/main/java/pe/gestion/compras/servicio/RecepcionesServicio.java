package pe.gestion.compras.servicio;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import com.fasterxml.jackson.annotation.JsonInclude;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.almacenes.AlmacenesApi;
import pe.gestion.almacenes.AlmacenesApi.AlmacenInfo;
import pe.gestion.catalogo.CatalogoApi;
import pe.gestion.catalogo.CatalogoApi.ProductoInfo;
import pe.gestion.compartido.api.CargosPersonal;
import pe.gestion.compartido.api.ListasValores;
import pe.gestion.compartido.api.OperacionesCompraCaja;
import pe.gestion.compartido.api.Pagina;
import pe.gestion.compartido.api.Parametros;
import pe.gestion.compartido.api.SedeConsulta;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.seguridad.UsuarioActual;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.compras.datos.Compra;
import pe.gestion.compras.datos.CompraLinea;
import pe.gestion.compras.datos.PedidoCompra;
import pe.gestion.compras.datos.PedidoLinea;
import pe.gestion.compras.datos.Recepcion;
import pe.gestion.compras.datos.RecepcionEvento;
import pe.gestion.compras.datos.RecepcionGasto;
import pe.gestion.compras.datos.RecepcionLinea;
import pe.gestion.compras.datos.RepositoriosCompras.CompraLineaRepositorio;
import pe.gestion.compras.datos.RepositoriosCompras.CompraRepositorio;
import pe.gestion.compras.datos.RepositoriosCompras.PedidoLineaRepositorio;
import pe.gestion.compras.datos.RepositoriosCompras.PedidoRepositorio;
import pe.gestion.compras.datos.RepositoriosCompras.RecepcionEventoRepositorio;
import pe.gestion.compras.datos.RepositoriosCompras.RecepcionGastoRepositorio;
import pe.gestion.compras.datos.RepositoriosCompras.RecepcionLineaRepositorio;
import pe.gestion.compras.datos.RepositoriosCompras.RecepcionRepositorio;
import pe.gestion.compras.servicio.SoporteCompras.PagoDatos;
import pe.gestion.compras.servicio.SoporteCompras.Registro;
import pe.gestion.inventario.InventarioApi;

/**
 * Recepción de mercadería: registro de la encomienda o entrega directa, contenido esperado, llegada al terminal y a
 * la tienda, gastos de recepción, conteo por partes (a ciegas para quien solo recibe), comparación, visto bueno del
 * dueño, ingreso al stock y anulación. Cada operación bloquea la fila de la recepción.
 */
@Service
public class RecepcionesServicio {

    public record LineaManual(String descripcion, UUID productoId, BigDecimal cantidad, List<String> tallas,
                              List<String> colores) {}

    public record RecepcionDatos(UUID sedeId, UUID almacenId, String origen, UUID proveedorId, String agencia,
                                 String lugarEntrega, String guia, Integer bultos, BigDecimal fletePorPagar,
                                 LocalDate fecha, String nota, List<UUID> compras, UUID pedidoId,
                                 List<LineaManual> lineas, LocalDate llegadaEsperada) {

        public RecepcionDatos(UUID sedeId, UUID almacenId, String origen, UUID proveedorId, String agencia,
                              String lugarEntrega, String guia, Integer bultos, BigDecimal fletePorPagar,
                              LocalDate fecha, String nota, List<UUID> compras, UUID pedidoId,
                              List<LineaManual> lineas) {
            this(sedeId, almacenId, origen, proveedorId, agencia, lugarEntrega, guia, bultos, fletePorPagar, fecha,
                    nota, compras, pedidoId, lineas, null);
        }
    }

    public record ContenidoDatos(List<UUID> compras, UUID pedidoId, List<LineaManual> lineas) {}

    public record LlegadaDatos(String recibidoPor, Integer bultosRecibidos, String nota) {}

    public record GastoDatos(String categoria, BigDecimal monto, String origen, String medio, String referencia,
                             UUID cajaId, UUID empleadoId, String nota) {}

    public record ConteoLinea(UUID lineaId, String partes) {}

    public record NoEsperada(String descripcion, UUID productoId, String partes, List<String> tallas,
                             List<String> colores) {}

    public record ConteoDatos(List<ConteoLinea> lineas, List<NoEsperada> noEsperadas, List<UUID> quitar) {}

    public record Vinculo(UUID lineaId, UUID productoId) {}

    public record AprobacionDatos(List<UUID> faltantesALista, List<Vinculo> vinculos) {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record LineaVista(UUID id, int orden, boolean esperada, String descripcion, UUID productoId,
                             String productoCodigo, BigDecimal cantidadEsperada, BigDecimal costoUnitario,
                             BigDecimal cantidadContada, String partes, BigDecimal diferencia, String comparacion,
                             List<String> tallas, List<String> colores, UUID compraLineaId, UUID pedidoLineaId) {}

    public record GastoVista(UUID id, String categoria, String categoriaNombre, BigDecimal monto, String origen,
                             String medio, String referencia, UUID empleadoId, String nota, UUID sesionId,
                             UUID movimientoId, String estado, String motivoAnulacion, OffsetDateTime registradoEn) {}

    public record EventoVista(String tipo, String nota, UUID usuarioId, OffsetDateTime registradoEn) {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Costo(BigDecimal mercaderia, BigDecimal gastos, BigDecimal total, BigDecimal unidadesContadas,
                        BigDecimal gastoPorUnidad) {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Comparacion(BigDecimal unidadesEsperadas, BigDecimal unidadesContadas, long faltantes,
                              long sobrantes, long noEsperadas, boolean completa) {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record RecepcionVista(UUID id, UUID sedeId, String numero, UUID almacenId, String almacen, String origen,
                                 UUID proveedorId, String proveedor, String agencia, String agenciaNombre,
                                 String lugarEntrega, String guia, Integer bultosEnviados, Integer bultosRecibidos,
                                 Integer bultosFaltantes, BigDecimal fletePorPagar, LocalDate fecha,
                                 LocalDate llegadaEsperada, String estado,
                                 OffsetDateTime llegadaTerminalEn, OffsetDateTime llegadaTiendaEn, String recibidoPor,
                                 OffsetDateTime conteoTerminadoEn, UUID aprobadoPor, OffsetDateTime aprobadoEn,
                                 UUID movimientoInventarioId, String nota, String motivoAnulacion,
                                 boolean conteoACiegas, List<UUID> compras, List<LineaVista> lineas,
                                 List<LineaVista> sinProducto, Comparacion comparacion, List<GastoVista> gastos,
                                 Costo costo, List<EventoVista> historial,
                                 List<AdjuntosServicio.AdjuntoVista> adjuntos) {}

    private static final Pattern PARTES = Pattern.compile("^\\d+(\\.\\d{1,3})?(\\+\\d+(\\.\\d{1,3})?)*$");

    @PersistenceContext
    private EntityManager em;

    private final RecepcionRepositorio recepciones;
    private final RecepcionLineaRepositorio lineas;
    private final RecepcionGastoRepositorio gastos;
    private final RecepcionEventoRepositorio eventos;
    private final CompraRepositorio compras;
    private final CompraLineaRepositorio lineasCompra;
    private final PedidoRepositorio pedidosRepo;
    private final PedidoLineaRepositorio lineasPedido;
    private final PedidosServicio pedidos;
    private final SoporteCompras soporte;
    private final SedeConsulta sedes;
    private final Parametros parametros;
    private final AlmacenesApi almacenes;
    private final CatalogoApi catalogo;
    private final InventarioApi inventario;
    private final AdjuntosServicio adjuntos;
    private final ObjectProvider<CargosPersonal> personal;

    RecepcionesServicio(RecepcionRepositorio recepciones, RecepcionLineaRepositorio lineas,
                        RecepcionGastoRepositorio gastos, RecepcionEventoRepositorio eventos,
                        CompraRepositorio compras, CompraLineaRepositorio lineasCompra, PedidoRepositorio pedidosRepo,
                        PedidoLineaRepositorio lineasPedido, PedidosServicio pedidos, SoporteCompras soporte,
                        SedeConsulta sedes, Parametros parametros, AlmacenesApi almacenes, CatalogoApi catalogo,
                        InventarioApi inventario, AdjuntosServicio adjuntos,
                        ObjectProvider<CargosPersonal> personal) {
        this.personal = personal;
        this.recepciones = recepciones;
        this.lineas = lineas;
        this.gastos = gastos;
        this.eventos = eventos;
        this.compras = compras;
        this.lineasCompra = lineasCompra;
        this.pedidosRepo = pedidosRepo;
        this.lineasPedido = lineasPedido;
        this.pedidos = pedidos;
        this.soporte = soporte;
        this.sedes = sedes;
        this.parametros = parametros;
        this.almacenes = almacenes;
        this.catalogo = catalogo;
        this.inventario = inventario;
        this.adjuntos = adjuntos;
    }

    private void evento(Recepcion r, String tipo, String nota) {
        RecepcionEvento e = new RecepcionEvento();
        e.setRecepcionId(r.getId());
        e.setTipo(tipo);
        e.setNota(nota);
        e.setUsuarioId(UsuarioActual.id().orElse(null));
        e.setRegistradoEn(OffsetDateTime.now());
        eventos.save(e);
    }

    /** La recepción bloqueada, si es de una sede del usuario; antes de mirar su estado. */
    private Recepcion bloqueada(UUID id) {
        Recepcion r = recepciones.bloquear(id).orElseThrow(() -> ErrorNegocio.noEncontrado("Recepción no encontrada"));
        sedes.resolver(r.getSedeId());
        return r;
    }

    private static void exigirEstado(Recepcion r, String accion, String... estados) {
        for (String e : estados) {
            if (e.equals(r.getEstado())) return;
        }
        throw ErrorNegocio.regla("ESTADO_RECEPCION", "No se puede " + accion + ": la recepción " + r.getNumero()
                + " está " + r.getEstado()).con("estado", r.getEstado());
    }

    // ---------- Registro y contenido ----------

    @Transactional
    public RecepcionVista registrar(RecepcionDatos d) {
        UUID sede = sedes.resolverParaEscribir(d.sedeId());
        // La sede del almacén antes que su estado, sin distinguir uno ajeno de uno que no existe.
        if (d.almacenId() != null && !almacenes.almacen(d.almacenId()).map(AlmacenInfo::sedeId).filter(sede::equals)
                .isPresent()) {
            throw ErrorNegocio.validacion("almacenId", "El almacén no pertenece a la sede");
        }
        AlmacenInfo almacen = d.almacenId() == null
                ? almacenes.tiendaDeSede(sede).orElseThrow(() -> ErrorNegocio.validacion("almacenId",
                        "La sede no tiene almacén de tienda; indique el almacén"))
                : almacenes.activoRequerido(d.almacenId(), "almacenId");
        String origen = d.origen() == null ? Recepcion.ENCOMIENDA : d.origen().toUpperCase(Locale.ROOT);
        Recepcion r = new Recepcion();
        r.setSedeId(sede);
        r.setAlmacenId(almacen.id());
        r.setProveedorId(d.proveedorId() == null ? null : soporte.proveedorActivo(d.proveedorId(), "proveedorId").getId());
        r.setFecha(SoporteCompras.fechaNoFutura(d.fecha(), "fecha"));
        r.setGuia(SoporteCompras.largo(SoporteCompras.texto(d.guia()), 60, "guia"));
        if (d.bultos() != null && d.bultos() <= 0) {
            throw ErrorNegocio.validacion("bultos", "Los bultos deben ser mayores que cero");
        }
        r.setBultosEnviados(d.bultos());
        if (d.fletePorPagar() != null && d.fletePorPagar().signum() < 0) {
            throw ErrorNegocio.validacion("fletePorPagar", "El flete no puede ser negativo");
        }
        r.setFletePorPagar(d.fletePorPagar() == null ? null : SoporteCompras.dinero(d.fletePorPagar()));
        r.setNota(SoporteCompras.largo(SoporteCompras.texto(d.nota()), 500, "nota"));
        switch (origen) {
            case Recepcion.ENCOMIENDA -> {
                r.setAgencia(soporte.itemActivo(ListasValores.AGENCIA_ENCOMIENDA, d.agencia(), "agencia"));
                String lugar = d.lugarEntrega() == null ? null : d.lugarEntrega().toUpperCase(Locale.ROOT);
                if (!Recepcion.TIENDA.equals(lugar) && !Recepcion.TERMINAL.equals(lugar)) {
                    throw ErrorNegocio.validacion("lugarEntrega", "Indique si la encomienda llega a la TIENDA o al TERMINAL");
                }
                r.setLugarEntrega(lugar);
                r.setEstado(Recepcion.EN_CAMINO);
                r.setLlegadaEsperada(llegadaEsperada(d.llegadaEsperada(), r.getFecha()));
            }
            case Recepcion.ENTREGA_DIRECTA -> {
                if (d.llegadaEsperada() != null) {
                    throw ErrorNegocio.validacion("llegadaEsperada",
                            "Una entrega directa ya llegó: no lleva fecha esperada");
                }
                r.setLugarEntrega(Recepcion.TIENDA);
                r.setEstado(Recepcion.RECIBIDA);
                r.setLlegadaTiendaEn(OffsetDateTime.now());
                r.setBultosRecibidos(d.bultos());
            }
            default -> throw ErrorNegocio.validacion("origen", "El origen debe ser ENCOMIENDA o ENTREGA_DIRECTA");
        }
        r.setOrigen(origen);
        r.setNumero(soporte.siguienteNumero(sede, SoporteCompras.RECEPCION));
        r = recepciones.saveAndFlush(r);
        evento(r, r.getEstado(), null);
        agregar(r, d.compras(), d.pedidoId(), d.lineas());
        return vista(r);
    }

    /** Cambia o quita (nula) la fecha esperada de llegada mientras la recepción está en camino o en el terminal. */
    @Transactional
    public RecepcionVista cambiarLlegadaEsperada(UUID id, LocalDate llegadaEsperada) {
        Recepcion r = bloqueada(id);
        // 409, como pide la spec: la recepción ya llegó y la fecha esperada dejó de tener sentido.
        if (!Recepcion.EN_CAMINO.equals(r.getEstado()) && !Recepcion.EN_TERMINAL.equals(r.getEstado())) {
            throw ErrorNegocio.conflicto("La recepción " + r.getNumero() + " está " + r.getEstado()
                    + ": su llegada esperada ya no se cambia");
        }
        r.setLlegadaEsperada(llegadaEsperada(llegadaEsperada, r.getFecha()));
        evento(r, LLEGADA_ESPERADA, llegadaEsperada == null ? "Sin fecha esperada" : "Se espera el " + llegadaEsperada);
        return vista(r);
    }

    /** Evento del historial cuando cambia la fecha esperada. */
    public static final String LLEGADA_ESPERADA = "LLEGADA_ESPERADA";

    private static LocalDate llegadaEsperada(LocalDate llegada, LocalDate fecha) {
        if (llegada != null && fecha != null && llegada.isBefore(fecha)) {
            throw ErrorNegocio.validacion("llegadaEsperada",
                    "La llegada esperada no puede ser anterior a la fecha de la recepción");
        }
        return llegada;
    }

    @Transactional
    public RecepcionVista agregarContenido(UUID id, ContenidoDatos d) {
        Recepcion r = bloqueada(id);
        exigirEstado(r, "agregar contenido", Recepcion.EN_CAMINO, Recepcion.EN_TERMINAL, Recepcion.RECIBIDA);
        agregar(r, d.compras(), d.pedidoId(), d.lineas());
        return vista(r);
    }

    private RecepcionLinea nueva(Recepcion r, boolean esperada, String descripcion, UUID productoId,
                                 BigDecimal cantidad, BigDecimal costo, List<String> tallas, List<String> colores) {
        RecepcionLinea l = new RecepcionLinea();
        l.setRecepcionId(r.getId());
        l.setOrden(lineas.ultimoOrden(r.getId()) + 1);
        l.setEsperada(esperada);
        l.setDescripcion(descripcion);
        l.setProductoId(productoId);
        l.setCantidadEsperada(esperada ? cantidad : null);
        l.setCostoUnitario(costo);
        l.setTallas(tallas);
        l.setColores(colores);
        return l;
    }

    private void agregar(Recepcion r, List<UUID> idsCompras, UUID pedidoId, List<LineaManual> manuales) {
        for (UUID cid : idsCompras == null ? List.<UUID>of() : new HashSet<>(idsCompras)) {
            Compra c = compras.bloquear(cid).filter(x -> x.getSedeId().equals(r.getSedeId()))
                    .orElseThrow(() -> ErrorNegocio.validacion("compras", "Compra no encontrada en la sede"));
            if (!c.vigente()) {
                throw ErrorNegocio.validacion("compras", "La compra " + cid + " no está vigente");
            }
            if (c.getRecepcionId() != null) {
                String otra = recepciones.findById(c.getRecepcionId()).map(Recepcion::getNumero).orElse("");
                throw ErrorNegocio.conflicto("La compra ya está en la recepción " + otra).con("recepcion", otra);
            }
            c.setRecepcionId(r.getId());
            for (CompraLinea cl : lineasCompra.findByCompraIdOrderByOrdenAsc(c.getId())) {
                RecepcionLinea l = nueva(r, true, cl.getDescripcion(), cl.getProductoId(), cl.getCantidad(),
                        cl.getCostoUnitario(), cl.getTallas(), cl.getColores());
                l.setCompraLineaId(cl.getId());
                l.setPedidoLineaId(cl.getPedidoLineaId());
                lineas.saveAndFlush(l);
            }
        }
        if (pedidoId != null) {
            PedidoCompra p = pedidosRepo.findById(pedidoId).filter(x -> x.getSedeId().equals(r.getSedeId()))
                    .orElseThrow(() -> ErrorNegocio.validacion("pedidoId", "Pedido no encontrado en la sede"));
            for (PedidoLinea pl : lineasPedido.findByPedidoIdOrderByOrdenAsc(p.getId())) {
                boolean comprada = PedidoLinea.COMPRADO.equals(pl.getEstado())
                        || PedidoLinea.COMPRADO_PARCIAL.equals(pl.getEstado());
                if (!comprada || !lineasCompra.findByPedidoLineaId(pl.getId()).isEmpty()) continue;
                BigDecimal cantidad = pl.getCantidadComprada() != null ? pl.getCantidadComprada() : pl.getCantidad();
                if (cantidad == null) {
                    throw ErrorNegocio.validacion("pedidoId", "La línea " + pl.getDescripcion()
                            + " se marcó comprada sin cantidad; agréguela a mano con su cantidad");
                }
                RecepcionLinea l = nueva(r, true, pl.getDescripcion(), pl.getProductoId(), cantidad,
                        pl.getCostoUnitario(), pl.getTallas(), pl.getColores());
                l.setPedidoLineaId(pl.getId());
                lineas.saveAndFlush(l);
            }
        }
        int i = 0;
        for (LineaManual m : manuales == null ? List.<LineaManual>of() : manuales) {
            String campo = "lineas[" + i++ + "]";
            ProductoInfo p = m.productoId() == null ? null : catalogo.activoRequerido(m.productoId(), campo + ".productoId");
            String descripcion = SoporteCompras.texto(m.descripcion());
            if (descripcion == null && p != null) descripcion = p.nombre();
            if (descripcion == null) {
                throw ErrorNegocio.validacion(campo + ".descripcion", "Describa la línea o vincule un producto");
            }
            if (m.cantidad() == null || m.cantidad().signum() <= 0) {
                throw ErrorNegocio.validacion(campo + ".cantidad", "La cantidad debe ser mayor que cero");
            }
            lineas.saveAndFlush(nueva(r, true, SoporteCompras.largo(descripcion, 300, campo + ".descripcion"),
                    p == null ? null : p.id(), m.cantidad(), null,
                    soporte.codigos(ListasValores.TALLA, m.tallas(), campo + ".tallas"),
                    soporte.codigos(ListasValores.COLOR, m.colores(), campo + ".colores")));
        }
    }

    // ---------- Llegada ----------

    @Transactional
    public RecepcionVista llegadaTerminal(UUID id, String nota) {
        Recepcion r = bloqueada(id);
        if (!Recepcion.TERMINAL.equals(r.getLugarEntrega())) {
            throw ErrorNegocio.regla("ENTREGA_EN_TIENDA", "La encomienda " + r.getNumero() + " se entrega en la tienda");
        }
        exigirEstado(r, "registrar la llegada al terminal", Recepcion.EN_CAMINO);
        r.setEstado(Recepcion.EN_TERMINAL);
        r.setLlegadaTerminalEn(OffsetDateTime.now());
        evento(r, Recepcion.EN_TERMINAL, SoporteCompras.largo(SoporteCompras.texto(nota), 500, "nota"));
        return vista(r);
    }

    @Transactional
    public RecepcionVista llegadaTienda(UUID id, LlegadaDatos d) {
        Recepcion r = bloqueada(id);
        if (Recepcion.TERMINAL.equals(r.getLugarEntrega()) && Recepcion.EN_CAMINO.equals(r.getEstado())) {
            throw ErrorNegocio.regla("LLEGADA_TERMINAL_PENDIENTE",
                    "Registre primero la llegada de la encomienda al terminal");
        }
        exigirEstado(r, "registrar la llegada a la tienda", Recepcion.EN_CAMINO, Recepcion.EN_TERMINAL);
        Integer recibidos = d == null || d.bultosRecibidos() == null ? r.getBultosEnviados() : d.bultosRecibidos();
        if (recibidos != null && recibidos < 0) {
            throw ErrorNegocio.validacion("bultosRecibidos", "Los bultos recibidos no pueden ser negativos");
        }
        r.setBultosRecibidos(recibidos);
        r.setRecibidoPor(SoporteCompras.largo(d == null ? null : SoporteCompras.texto(d.recibidoPor()), 120,
                "recibidoPor"));
        r.setLlegadaTiendaEn(OffsetDateTime.now());
        r.setEstado(Recepcion.RECIBIDA);
        evento(r, Recepcion.RECIBIDA, d == null ? null : SoporteCompras.largo(SoporteCompras.texto(d.nota()), 500, "nota"));
        if (r.getBultosEnviados() != null && recibidos != null && recibidos < r.getBultosEnviados()) {
            int falta = r.getBultosEnviados() - recibidos;
            evento(r, "DIFERENCIA_BULTOS", "Falta(n) " + falta + " bulto(s): se enviaron " + r.getBultosEnviados()
                    + " y llegaron " + recibidos);
        }
        return vista(r);
    }

    // ---------- Gastos ----------

    @Transactional
    public RecepcionVista registrarGasto(UUID id, GastoDatos d) {
        Recepcion r = bloqueada(id);
        if (!r.vigente()) {
            throw ErrorNegocio.regla("ESTADO_RECEPCION", "La recepción está anulada");
        }
        String categoria = SoporteCompras.obligatorio(d.categoria(), "categoria", "Indique la categoría del gasto")
                .toUpperCase(Locale.ROOT);
        String naturaleza = soporte.naturalezaEgreso(categoria, "categoria");
        if (!"GASTO".equals(naturaleza)) {
            throw ErrorNegocio.validacion("categoria", "La categoría " + categoria + " no es un gasto (naturaleza "
                    + naturaleza + ")");
        }
        String origen = d.origen() == null ? SoporteCompras.CAJA : d.origen().toUpperCase(Locale.ROOT);
        if (!SoporteCompras.CAJA.equals(origen) && !SoporteCompras.EXTERNO.equals(origen)) {
            throw ErrorNegocio.validacion("origen", "El gasto se paga desde la CAJA o por un medio EXTERNO");
        }
        PagoDatos pago = new PagoDatos(origen, d.monto(), d.medio(), d.referencia(), d.cajaId(), null, null);
        BigDecimal monto = soporte.validarPago(pago, "gasto");
        CargosPersonal cargos = personal.getIfAvailable();
        if (d.empleadoId() != null && cargos != null) {
            cargos.verificarActivoEnSede(d.empleadoId(), "empleadoId");
        }
        RecepcionGasto g = new RecepcionGasto();
        g.setRecepcionId(r.getId());
        g.setCategoria(categoria);
        g.setMonto(monto);
        g.setOrigen(origen);
        g.setMedio(SoporteCompras.EXTERNO.equals(origen) ? SoporteCompras.texto(d.medio()) : null);
        g.setReferencia(SoporteCompras.texto(d.referencia()));
        g.setEmpleadoId(d.empleadoId());
        g.setNota(SoporteCompras.largo(SoporteCompras.texto(d.nota()), 300, "nota"));
        Registro reg = soporte.salida(r.getSedeId(), pago, monto, categoria, null, null, d.empleadoId(),
                OperacionesCompraCaja.ORIGEN_GASTO_RECEPCION, r.getId(), Fechas.hoy(),
                "Recepción " + r.getNumero() + (g.getNota() == null ? "" : ": " + g.getNota()));
        g.setSesionId(reg.sesionId());
        g.setMovimientoId(reg.movimientoId());
        gastos.saveAndFlush(g);
        return vista(r);
    }

    @Transactional
    public RecepcionVista anularGasto(UUID gastoId, String motivo, UUID cajaId) {
        String m = SoporteCompras.largo(SoporteCompras.obligatorio(motivo, "motivo",
                "El motivo de anulación es obligatorio"), 300, "motivo");
        RecepcionGasto g = gastos.findById(gastoId).orElseThrow(() -> ErrorNegocio.noEncontrado("Gasto no encontrado"));
        Recepcion r = bloqueada(g.getRecepcionId());
        em.refresh(g);
        if (!g.vigente()) {
            throw ErrorNegocio.conflicto("El gasto ya está anulado");
        }
        soporte.revertir(r.getSedeId(), g.getOrigen(), cajaId, null, g.getMonto(), g.getCategoria(), null, null,
                OperacionesCompraCaja.ORIGEN_GASTO_RECEPCION, OperacionesCompraCaja.ORIGEN_ANULACION_GASTO, r.getId(), "Anulación de gasto de la recepción "
                        + r.getNumero() + ": " + m);
        g.setEstado(RecepcionGasto.ANULADO);
        g.setMotivoAnulacion(m);
        g.setAnuladoPor(UsuarioActual.id().orElse(null));
        g.setAnuladoEn(OffsetDateTime.now());
        return vista(r);
    }

    // ---------- Conteo ----------

    /** Suma de las partes de una cantidad contada ("12+14"), con el texto normalizado. */
    static BigDecimal sumar(String partes, String campo) {
        String t = partes == null ? "" : partes.replaceAll("\\s", "");
        if (!PARTES.matcher(t).matches()) {
            throw ErrorNegocio.validacion(campo, "Escriba la cantidad contada como números sumados, por ejemplo 12+14");
        }
        BigDecimal s = BigDecimal.ZERO;
        for (String p : t.split("\\+")) s = s.add(new BigDecimal(p));
        return s;
    }

    @Transactional
    public RecepcionVista guardarConteo(UUID id, ConteoDatos d) {
        Recepcion r = bloqueada(id);
        exigirEstado(r, "contar", Recepcion.RECIBIDA);
        Map<UUID, RecepcionLinea> propias = lineas.findByRecepcionIdOrderByOrdenAsc(r.getId()).stream()
                .collect(Collectors.toMap(RecepcionLinea::getId, x -> x));
        for (UUID q : d.quitar() == null ? List.<UUID>of() : d.quitar()) {
            RecepcionLinea l = propias.get(q);
            if (l == null || l.isEsperada()) {
                throw ErrorNegocio.validacion("quitar", "Solo se quitan líneas no esperadas de la recepción");
            }
            lineas.delete(l);
            propias.remove(q);
        }
        int i = 0;
        for (ConteoLinea c : d.lineas() == null ? List.<ConteoLinea>of() : d.lineas()) {
            String campo = "lineas[" + i++ + "]";
            RecepcionLinea l = propias.get(c.lineaId());
            if (l == null) {
                throw ErrorNegocio.validacion(campo + ".lineaId", "La línea no pertenece a la recepción");
            }
            String partes = SoporteCompras.texto(c.partes());
            if (partes == null) {
                l.setCantidadContada(null);
                l.setPartes(null);
                continue;
            }
            l.setCantidadContada(sumar(partes, campo + ".partes"));
            l.setPartes(SoporteCompras.largo(partes.replaceAll("\\s", ""), 200, campo + ".partes"));
        }
        i = 0;
        for (NoEsperada n : d.noEsperadas() == null ? List.<NoEsperada>of() : d.noEsperadas()) {
            String campo = "noEsperadas[" + i++ + "]";
            ProductoInfo p = n.productoId() == null ? null : catalogo.activoRequerido(n.productoId(), campo + ".productoId");
            String descripcion = SoporteCompras.texto(n.descripcion());
            if (descripcion == null && p != null) descripcion = p.nombre();
            if (descripcion == null) {
                throw ErrorNegocio.validacion(campo + ".descripcion", "Describa lo que llegó o vincule un producto");
            }
            BigDecimal cantidad = sumar(n.partes(), campo + ".partes");
            RecepcionLinea l = nueva(r, false, SoporteCompras.largo(descripcion, 300, campo + ".descripcion"),
                    p == null ? null : p.id(), null, null,
                    soporte.codigos(ListasValores.TALLA, n.tallas(), campo + ".tallas"),
                    soporte.codigos(ListasValores.COLOR, n.colores(), campo + ".colores"));
            l.setCantidadContada(cantidad);
            l.setPartes(n.partes().replaceAll("\\s", ""));
            lineas.saveAndFlush(l);
        }
        return vista(r);
    }

    @Transactional
    public RecepcionVista terminarConteo(UUID id) {
        Recepcion r = bloqueada(id);
        exigirEstado(r, "terminar el conteo", Recepcion.RECIBIDA);
        List<RecepcionLinea> ls = lineas.findByRecepcionIdOrderByOrdenAsc(r.getId());
        if (ls.isEmpty()) {
            throw ErrorNegocio.regla("RECEPCION_VACIA", "La recepción no tiene líneas para contar");
        }
        List<UUID> sinContar = ls.stream().filter(l -> l.getCantidadContada() == null).map(RecepcionLinea::getId)
                .toList();
        if (!sinContar.isEmpty()) {
            throw ErrorNegocio.regla("CONTEO_INCOMPLETO", "Falta contar " + sinContar.size()
                    + " línea(s); escriba 0 si no llegó nada").con("lineas", sinContar);
        }
        r.setEstado(Recepcion.POR_APROBAR);
        r.setConteoTerminadoPor(UsuarioActual.id().orElse(null));
        r.setConteoTerminadoEn(OffsetDateTime.now());
        evento(r, Recepcion.POR_APROBAR, null);
        if (!parametros.booleano(Parametros.APROBACION_RECEPCION, r.getSedeId(), true)) {
            aprobarBloqueada(r, null);
        }
        return vista(r);
    }

    // ---------- Visto bueno ----------

    @Transactional
    public RecepcionVista observar(UUID id, String nota) {
        String n = SoporteCompras.largo(SoporteCompras.obligatorio(nota, "nota",
                "Indique qué hay que revisar en el conteo"), 500, "nota");
        Recepcion r = bloqueada(id);
        exigirEstado(r, "observar", Recepcion.POR_APROBAR);
        r.setEstado(Recepcion.RECIBIDA);
        r.setConteoTerminadoEn(null);
        r.setConteoTerminadoPor(null);
        evento(r, "OBSERVADA", n);
        return vista(r);
    }

    @Transactional
    public RecepcionVista vincular(UUID id, List<Vinculo> vinculos) {
        Recepcion r = bloqueada(id);
        exigirEstado(r, "vincular productos", Recepcion.RECIBIDA, Recepcion.POR_APROBAR, Recepcion.EN_CAMINO,
                Recepcion.EN_TERMINAL);
        aplicarVinculos(r, vinculos);
        return vista(r);
    }

    private void aplicarVinculos(Recepcion r, List<Vinculo> vinculos) {
        for (Vinculo v : vinculos == null ? List.<Vinculo>of() : vinculos) {
            RecepcionLinea l = lineas.findById(v.lineaId()).filter(x -> x.getRecepcionId().equals(r.getId()))
                    .orElseThrow(() -> ErrorNegocio.validacion("vinculos", "La línea no pertenece a la recepción"));
            l.setProductoId(v.productoId() == null ? null : catalogo.activoRequerido(v.productoId(), "vinculos.productoId").id());
        }
    }

    @Transactional
    public RecepcionVista aprobar(UUID id, AprobacionDatos d) {
        Recepcion r = bloqueada(id);
        if (Recepcion.APROBADA.equals(r.getEstado())) {
            return vista(r);
        }
        exigirEstado(r, "aprobar", Recepcion.POR_APROBAR);
        if (d != null) aplicarVinculos(r, d.vinculos());
        aprobarBloqueada(r, d == null ? null : d.faltantesALista());
        return vista(r);
    }

    private void aprobarBloqueada(Recepcion r, List<UUID> faltantesALista) {
        AlmacenInfo almacen = almacenes.activoRequerido(r.getAlmacenId(), "almacenId");
        if (!r.getSedeId().equals(almacen.sedeId())) {
            throw ErrorNegocio.validacion("almacenId", "El almacén no pertenece a la sede");
        }
        em.flush();
        List<RecepcionLinea> ls = lineas.findByRecepcionIdOrderByOrdenAsc(r.getId());
        List<InventarioApi.LineaIngreso> ingreso = ls.stream()
                .filter(l -> l.getProductoId() != null && l.getCantidadContada() != null
                        && l.getCantidadContada().signum() > 0)
                .map(l -> new InventarioApi.LineaIngreso(l.getProductoId(), l.getCantidadContada(), l.getCostoUnitario()))
                .toList();
        if (!ingreso.isEmpty()) {
            r.setMovimientoInventarioId(inventario.ingresarCompra(r.getAlmacenId(), ingreso, Fechas.hoy(),
                    r.getNumero(), "recepcion:" + r.getId()));
        }
        Set<UUID> elegidos = faltantesALista == null ? Set.of() : new HashSet<>(faltantesALista);
        for (UUID f : elegidos) {
            RecepcionLinea l = ls.stream().filter(x -> x.getId().equals(f)).findFirst()
                    .orElseThrow(() -> ErrorNegocio.validacion("faltantesALista", "La línea no pertenece a la recepción"));
            BigDecimal dif = diferencia(l);
            if (dif == null || dif.signum() >= 0) {
                throw ErrorNegocio.validacion("faltantesALista", "La línea " + l.getDescripcion() + " no tiene faltante");
            }
            pedidos.agregarFaltanteRecepcion(r.getSedeId(), l.getDescripcion(), l.getProductoId(), dif.negate(),
                    l.getTallas(), l.getColores(), r.getId(), l.getPedidoLineaId());
        }
        r.setEstado(Recepcion.APROBADA);
        r.setAprobadoPor(UsuarioActual.id().orElse(null));
        r.setAprobadoEn(OffsetDateTime.now());
        evento(r, Recepcion.APROBADA, elegidos.isEmpty() ? null : elegidos.size() + " faltante(s) pasan a la lista");
    }

    // ---------- Anulación ----------

    @Transactional
    public RecepcionVista anular(UUID id, String motivo) {
        String m = SoporteCompras.largo(SoporteCompras.obligatorio(motivo, "motivo",
                "El motivo de anulación es obligatorio"), 300, "motivo");
        Recepcion r = bloqueada(id);
        if (Recepcion.APROBADA.equals(r.getEstado())) {
            throw ErrorNegocio.regla("RECEPCION_APROBADA", "La recepción " + r.getNumero()
                    + " ya está aprobada; corrija sus diferencias con un ajuste de inventario");
        }
        if (!r.vigente()) {
            throw ErrorNegocio.conflicto("La recepción ya está anulada");
        }
        for (Compra c : compras.findByRecepcionId(r.getId())) {
            c.setRecepcionId(null);
        }
        r.setEstado(Recepcion.ANULADA);
        r.setMotivoAnulacion(m);
        r.setAnuladoPor(UsuarioActual.id().orElse(null));
        r.setAnuladoEn(OffsetDateTime.now());
        evento(r, Recepcion.ANULADA, m);
        return vista(r);
    }

    // ---------- Consultas ----------

    @Transactional(readOnly = true)
    public RecepcionVista detalle(UUID id) {
        return vista(recepciones.findById(id).filter(r -> sedes.visible(r.getSedeId()))
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Recepción no encontrada")));
    }

    @Transactional(readOnly = true)
    public Pagina<RecepcionVista> consultar(UUID sedeId, String estado, boolean porLlegar, LocalDate desde,
                                            LocalDate hasta, int pagina, int tamano) {
        if (pagina < 0 || tamano < 1 || tamano > 200) {
            throw ErrorNegocio.validacion("tamano", "Página desde 0 y tamaño entre 1 y 200");
        }
        java.util.Optional<java.util.Set<UUID>> visibles = sedes.paraConsulta(sedeId);
        return Pagina.de(recepciones.consultar(visibles.isEmpty(),
                visibles.orElse(java.util.Set.of(ComprasServicio.SIN_SEDE)), estado == null ? null : estado.toUpperCase(Locale.ROOT), porLlegar,
                desde, hasta, PageRequest.of(pagina, tamano)), this::resumen);
    }

    private static BigDecimal diferencia(RecepcionLinea l) {
        if (!l.isEsperada() || l.getCantidadContada() == null || l.getCantidadEsperada() == null) return null;
        return l.getCantidadContada().subtract(l.getCantidadEsperada());
    }

    private static String comparacion(RecepcionLinea l) {
        if (!l.isEsperada()) return "NO_ESPERADA";
        BigDecimal d = diferencia(l);
        if (d == null) return null;
        return d.signum() == 0 ? "COMPLETA" : d.signum() < 0 ? "FALTANTE" : "SOBRANTE";
    }

    private boolean aCiegas(Recepcion r) {
        boolean contando = Recepcion.EN_CAMINO.equals(r.getEstado()) || Recepcion.EN_TERMINAL.equals(r.getEstado())
                || Recepcion.RECIBIDA.equals(r.getEstado());
        return contando && !SoporteCompras.tiene("COMPRAS:APROBAR", "COMPRAS:GESTIONAR");
    }

    private Costo costo(Recepcion r, List<RecepcionLinea> ls, List<RecepcionGasto> gs) {
        BigDecimal mercaderia = compras.findByRecepcionId(r.getId()).stream().filter(Compra::vigente)
                .map(Compra::getTotal).reduce(SoporteCompras.CERO, BigDecimal::add);
        BigDecimal gasto = gs.stream().filter(RecepcionGasto::vigente).map(RecepcionGasto::getMonto)
                .reduce(SoporteCompras.CERO, BigDecimal::add);
        BigDecimal unidades = ls.stream().map(RecepcionLinea::getCantidadContada).filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal porUnidad = unidades.signum() > 0 ? gasto.divide(unidades, 2, RoundingMode.HALF_UP) : null;
        return new Costo(mercaderia, gasto, mercaderia.add(gasto), unidades, porUnidad);
    }

    private RecepcionVista resumen(Recepcion r) {
        return armar(r, false);
    }

    private RecepcionVista vista(Recepcion r) {
        em.flush();
        return armar(r, true);
    }

    private RecepcionVista armar(Recepcion r, boolean completo) {
        boolean ciegas = aCiegas(r);
        List<RecepcionLinea> ls = lineas.findByRecepcionIdOrderByOrdenAsc(r.getId());
        List<RecepcionGasto> gs = gastos.findByRecepcionIdOrderByCreadoEnAsc(r.getId());
        Map<UUID, ProductoInfo> productos = catalogo.productos(ls.stream().map(RecepcionLinea::getProductoId)
                .filter(Objects::nonNull).collect(Collectors.toSet()));
        List<LineaVista> lv = ls.stream().map(l -> new LineaVista(l.getId(), l.getOrden(), l.isEsperada(),
                l.getDescripcion(), l.getProductoId(), l.getProductoId() == null || !productos.containsKey(l.getProductoId())
                ? null : productos.get(l.getProductoId()).codigo(), ciegas ? null : l.getCantidadEsperada(),
                ciegas ? null : l.getCostoUnitario(), l.getCantidadContada(), l.getPartes(),
                ciegas ? null : diferencia(l), ciegas ? null : comparacion(l), l.getTallas(), l.getColores(),
                l.getCompraLineaId(), l.getPedidoLineaId())).toList();
        Comparacion comp = null;
        if (!ciegas) {
            BigDecimal esperadas = ls.stream().map(RecepcionLinea::getCantidadEsperada).filter(Objects::nonNull)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal contadas = ls.stream().map(RecepcionLinea::getCantidadContada).filter(Objects::nonNull)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            long faltan = lv.stream().filter(x -> "FALTANTE".equals(x.comparacion())).count();
            long sobran = lv.stream().filter(x -> "SOBRANTE".equals(x.comparacion())).count();
            long noEsp = lv.stream().filter(x -> "NO_ESPERADA".equals(x.comparacion())).count();
            boolean contado = ls.stream().allMatch(x -> x.getCantidadContada() != null);
            comp = new Comparacion(esperadas, contadas, faltan, sobran, noEsp,
                    contado && !ls.isEmpty() && faltan == 0 && sobran == 0 && noEsp == 0);
        }
        Integer faltanBultos = r.getBultosEnviados() != null && r.getBultosRecibidos() != null
                && r.getBultosRecibidos() < r.getBultosEnviados() ? r.getBultosEnviados() - r.getBultosRecibidos() : null;
        String almacen = almacenes.almacen(r.getAlmacenId()).map(AlmacenInfo::nombre).orElse(null);
        return new RecepcionVista(r.getId(), r.getSedeId(), r.getNumero(), r.getAlmacenId(), almacen, r.getOrigen(),
                r.getProveedorId(), soporte.nombreProveedor(r.getProveedorId()), r.getAgencia(),
                soporte.nombreItem(ListasValores.AGENCIA_ENCOMIENDA, r.getAgencia()), r.getLugarEntrega(), r.getGuia(),
                r.getBultosEnviados(), r.getBultosRecibidos(), faltanBultos, r.getFletePorPagar(), r.getFecha(),
                r.getLlegadaEsperada(), r.getEstado(), r.getLlegadaTerminalEn(), r.getLlegadaTiendaEn(), r.getRecibidoPor(),
                r.getConteoTerminadoEn(), r.getAprobadoPor(), r.getAprobadoEn(), r.getMovimientoInventarioId(),
                r.getNota(), r.getMotivoAnulacion(), ciegas,
                compras.findByRecepcionId(r.getId()).stream().map(Compra::getId).toList(),
                completo ? lv : null,
                completo ? lv.stream().filter(x -> x.productoId() == null).toList() : null,
                comp,
                gs.stream().map(g -> new GastoVista(g.getId(), g.getCategoria(),
                        soporte.nombreItem(ListasValores.CATEGORIA_EGRESO_CAJA, g.getCategoria()), g.getMonto(),
                        g.getOrigen(), g.getMedio(), g.getReferencia(), g.getEmpleadoId(), g.getNota(), g.getSesionId(),
                        g.getMovimientoId(), g.getEstado(), g.getMotivoAnulacion(), g.getCreadoEn())).toList(),
                ciegas ? null : costo(r, ls, gs),
                completo ? eventos.findByRecepcionIdOrderByRegistradoEnAsc(r.getId()).stream()
                        .map(e -> new EventoVista(e.getTipo(), e.getNota(), e.getUsuarioId(), e.getRegistradoEn()))
                        .toList() : null,
                completo ? adjuntos.de(SoporteCompras.RECEPCION, r.getId()) : null);
    }

    List<UUID> comprasDe(UUID recepcionId) {
        return new ArrayList<>(compras.findByRecepcionId(recepcionId).stream().map(Compra::getId).toList());
    }
}
