package pe.gestion.compras.servicio;

import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.catalogo.CatalogoApi;
import pe.gestion.catalogo.CatalogoApi.ProductoInfo;
import pe.gestion.compartido.api.ListasValores;
import pe.gestion.compartido.api.Pagina;
import pe.gestion.compartido.api.Parametros;
import pe.gestion.compartido.api.SedeConsulta;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.seguridad.UsuarioActual;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.compras.datos.CompraLinea;
import pe.gestion.compras.datos.PedidoCompra;
import pe.gestion.compras.datos.PedidoLinea;
import pe.gestion.compras.datos.Proveedor;
import pe.gestion.compras.datos.RepositoriosCompras.CompraLineaRepositorio;
import pe.gestion.compras.datos.RepositoriosCompras.CompraRepositorio;
import pe.gestion.compras.datos.RepositoriosCompras.PedidoLineaRepositorio;
import pe.gestion.compras.datos.RepositoriosCompras.PedidoRepositorio;
import pe.gestion.inventario.InventarioApi;

/**
 * Lista de faltantes por sede y pedidos: anotación durante la semana, sugerencias por stock mínimo, envío al dueño o
 * a un proveedor con su mensaje de WhatsApp, seguimiento por línea, cierre con traslado o desistimiento, anulación y
 * trazabilidad. La lista abierta es un pedido en estado ABIERTA; se bloquea su fila al anotar y al enviar.
 */
@Service
public class PedidosServicio {

    public record LineaDatos(String descripcion, BigDecimal cantidad, List<String> tallas, List<String> colores,
                             BigDecimal precioReferencia, UUID productoId, UUID proveedorSugeridoId, String nota) {}

    public record LineaVista(UUID id, UUID pedidoId, int orden, String descripcion, BigDecimal cantidad,
                             List<String> tallas, List<String> colores, BigDecimal precioReferencia, UUID productoId,
                             String productoCodigo, UUID proveedorSugeridoId, String proveedorSugerido, String nota,
                             String estado, BigDecimal cantidadComprada, BigDecimal pendiente,
                             BigDecimal costoUnitario, String motivoNoCompra, String decision,
                             String motivoDecision, UUID origenLineaId, UUID recepcionId, long vecesEnPedidos,
                             List<UUID> compras,
                             UUID anotadoPor, OffsetDateTime anotadoEn, UUID marcadoPor, OffsetDateTime marcadoEn) {}

    public record Avance(long comprados, long parciales, long noComprados, long pendientes, long desistidos) {}

    public record PedidoVista(UUID id, UUID sedeId, String numero, String estado, String destino, UUID proveedorId,
                              String proveedor, LocalDate fecha, UUID enviadoPor, OffsetDateTime enviadoEn,
                              OffsetDateTime cerradoEn, String motivoAnulacion, Avance avance,
                              List<LineaVista> lineas, List<AdjuntosServicio.AdjuntoVista> adjuntos) {}

    public record EnvioDatos(String destino, UUID proveedorId) {}

    public record Mensaje(String texto, String numero, String enlace) {}

    public record MarcaDatos(String estado, BigDecimal cantidad, BigDecimal costoUnitario, String motivo) {}

    public record Decision(UUID lineaId, String decision, String motivo) {}

    public record Paso(UUID lineaId, UUID pedidoId, String pedido, String estadoPedido, LocalDate fecha,
                       String estado, BigDecimal cantidad, BigDecimal cantidadComprada, String motivoNoCompra,
                       String decision, String motivoDecision, OffsetDateTime anotadoEn) {}

    public record Trazabilidad(UUID raizLineaId, String descripcion, long vecesEnPedidos, String resultado,
                               List<Paso> recorrido) {}

    public record Desistido(UUID lineaId, UUID pedidoId, String pedido, String descripcion, BigDecimal cantidad,
                            String motivo, UUID decididoPor, OffsetDateTime decididoEn) {}

    private static final DateTimeFormatter DIA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    @PersistenceContext
    private EntityManager em;

    private final PedidoRepositorio pedidos;
    private final PedidoLineaRepositorio lineas;
    private final CompraLineaRepositorio lineasCompra;
    private final CompraRepositorio compras;
    private final SoporteCompras soporte;
    private final SedeConsulta sedes;
    private final Parametros parametros;
    private final CatalogoApi catalogo;
    private final InventarioApi inventario;
    private final AdjuntosServicio adjuntos;

    PedidosServicio(PedidoRepositorio pedidos, PedidoLineaRepositorio lineas, CompraLineaRepositorio lineasCompra,
                    CompraRepositorio compras, SoporteCompras soporte, SedeConsulta sedes, Parametros parametros,
                    CatalogoApi catalogo, InventarioApi inventario, AdjuntosServicio adjuntos) {
        this.pedidos = pedidos;
        this.lineas = lineas;
        this.lineasCompra = lineasCompra;
        this.compras = compras;
        this.soporte = soporte;
        this.sedes = sedes;
        this.parametros = parametros;
        this.catalogo = catalogo;
        this.inventario = inventario;
        this.adjuntos = adjuntos;
    }

    // ---------- Lista abierta ----------

    /**
     * Lista abierta de la sede, creada si no existe, con su fila bloqueada. Si otra transacción la envió mientras se
     * esperaba el bloqueo, se toma la lista abierta nueva: una línea anotada en paralelo al envío no cae en el pedido
     * ya enviado.
     */
    PedidoCompra listaBloqueada(UUID sede) {
        for (int intento = 0; intento < 5; intento++) {
            PedidoCompra lista = pedidos.findBySedeIdAndEstado(sede, PedidoCompra.ABIERTA).orElseGet(() -> {
                try {
                    PedidoCompra p = new PedidoCompra();
                    p.setSedeId(sede);
                    p.setEstado(PedidoCompra.ABIERTA);
                    return pedidos.saveAndFlush(p);
                } catch (DataIntegrityViolationException e) {
                    return pedidos.findBySedeIdAndEstado(sede, PedidoCompra.ABIERTA).orElseThrow();
                }
            });
            em.refresh(lista, LockModeType.PESSIMISTIC_WRITE);
            if (lista.abierta()) {
                return lista;
            }
            em.detach(lista);
        }
        throw ErrorNegocio.conflicto("La lista de faltantes está cambiando; intente de nuevo");
    }

    @Transactional
    public PedidoVista lista(UUID sedeId) {
        UUID sede = sedes.resolver(sedeId);
        return vista(listaBloqueada(sede));
    }

    private static boolean activa(PedidoLinea l) {
        return !PedidoLinea.DESISTIDO.equals(l.getEstado());
    }

    private PedidoLinea nuevaLinea(PedidoCompra lista, LineaDatos d) {
        PedidoLinea l = new PedidoLinea();
        l.setPedidoId(lista.getId());
        l.setOrden(lineas.ultimoOrden(lista.getId()) + 1);
        aplicar(l, d);
        l.setAnotadoPor(UsuarioActual.id().orElse(null));
        l.setAnotadoEn(OffsetDateTime.now());
        return l;
    }

    private void aplicar(PedidoLinea l, LineaDatos d) {
        if (d == null) {
            throw ErrorNegocio.validacion("descripcion", "Indique la línea");
        }
        ProductoInfo producto = d.productoId() == null ? null : catalogo.activoRequerido(d.productoId(), "productoId");
        String descripcion = SoporteCompras.texto(d.descripcion());
        if (descripcion == null && producto != null) {
            descripcion = producto.nombre();
        }
        if (descripcion == null) {
            throw ErrorNegocio.validacion("descripcion", "Describa lo que falta o vincule un producto");
        }
        if (d.cantidad() != null && d.cantidad().signum() <= 0) {
            throw ErrorNegocio.validacion("cantidad", "La cantidad debe ser mayor que cero");
        }
        if (d.precioReferencia() != null && d.precioReferencia().signum() < 0) {
            throw ErrorNegocio.validacion("precioReferencia", "El precio de referencia no puede ser negativo");
        }
        if (d.proveedorSugeridoId() != null) {
            soporte.proveedorActivo(d.proveedorSugeridoId(), "proveedorSugeridoId");
        }
        l.setDescripcion(SoporteCompras.largo(descripcion, 300, "descripcion"));
        l.setCantidad(d.cantidad());
        l.setTallas(soporte.codigos(ListasValores.TALLA, d.tallas(), "tallas"));
        l.setColores(soporte.codigos(ListasValores.COLOR, d.colores(), "colores"));
        l.setPrecioReferencia(d.precioReferencia() == null ? null : SoporteCompras.dinero(d.precioReferencia()));
        l.setProductoId(producto == null ? null : producto.id());
        l.setProveedorSugeridoId(d.proveedorSugeridoId());
        l.setNota(SoporteCompras.largo(SoporteCompras.texto(d.nota()), 300, "nota"));
    }

    private PedidoLinea guardarNueva(PedidoLinea l, UUID raiz) {
        PedidoLinea g = lineas.saveAndFlush(l);
        g.setRaizLineaId(raiz == null ? g.getId() : raiz);
        return g;
    }

    @Transactional
    public LineaVista anotar(UUID sedeId, LineaDatos d) {
        UUID sede = sedes.resolverParaEscribir(sedeId);
        PedidoCompra lista = listaBloqueada(sede);
        PedidoLinea l = guardarNueva(nuevaLinea(lista, d), null);
        return vista(l, Map.of());
    }

    private PedidoLinea lineaDeListaAbierta(UUID lineaId) {
        PedidoLinea l = lineas.findById(lineaId).orElseThrow(() -> ErrorNegocio.noEncontrado("Línea no encontrada"));
        PedidoCompra p = bloqueado(l.getPedidoId());
        if (!p.abierta()) {
            throw ErrorNegocio.regla("PEDIDO_ENVIADO", "La línea pertenece al pedido " + p.getNumero()
                    + ", que ya se envió; márquela desde el seguimiento");
        }
        em.refresh(l);
        if (!activa(l)) {
            throw ErrorNegocio.conflicto("La línea ya fue desistida");
        }
        return l;
    }

    @Transactional
    public LineaVista editarLinea(UUID lineaId, LineaDatos d) {
        PedidoLinea l = lineaDeListaAbierta(lineaId);
        aplicar(l, d);
        return vista(l, Map.of());
    }

    /** Borra una línea nueva; una línea que viene de un pedido o de una recepción se desiste con motivo. */
    @Transactional
    public void quitarLinea(UUID lineaId, String motivo) {
        PedidoLinea l = lineaDeListaAbierta(lineaId);
        if (l.getOrigenLineaId() == null && l.getRecepcionId() == null) {
            lineas.delete(l);
            return;
        }
        String m = SoporteCompras.obligatorio(motivo, "motivo",
                "La línea viene de un pedido anterior; indique el motivo para desistir de ella");
        desistir(l, m);
    }

    private void desistir(PedidoLinea l, String motivo) {
        if (l.getCantidadComprada() == null || PedidoLinea.NO_COMPRADO.equals(l.getEstado())
                || PedidoLinea.PENDIENTE.equals(l.getEstado())) {
            l.setEstado(PedidoLinea.DESISTIDO);
        }
        l.setDecision(PedidoLinea.DESISTIR);
        l.setMotivoDecision(SoporteCompras.largo(motivo, 300, "motivo"));
        l.setDecididoPor(UsuarioActual.id().orElse(null));
        l.setDecididoEn(OffsetDateTime.now());
    }

    // ---------- Sugerencias ----------

    public record Sugerencia(UUID productoId, String codigo, String nombre, BigDecimal stockMinimo, BigDecimal stock,
                             BigDecimal falta) {}

    private Set<UUID> productosEnLista(PedidoCompra lista) {
        return lineas.findByPedidoIdOrderByOrdenAsc(lista.getId()).stream().filter(PedidosServicio::activa)
                .map(PedidoLinea::getProductoId).filter(Objects::nonNull).collect(Collectors.toSet());
    }

    @Transactional(readOnly = true)
    public List<Sugerencia> sugerencias(UUID sedeId) {
        UUID sede = sedes.resolver(sedeId);
        Set<UUID> anotados = pedidos.findBySedeIdAndEstado(sede, PedidoCompra.ABIERTA).map(this::productosEnLista)
                .orElse(Set.of());
        return inventario.bajoMinimoEnSede(sede).stream().filter(f -> !anotados.contains(f.productoId()))
                .map(f -> new Sugerencia(f.productoId(), f.codigo(), f.nombre(), f.stockMinimo(), f.stock(), f.falta()))
                .toList();
    }

    /** Agrega a la lista abierta las sugerencias indicadas, o todas si no se indican. */
    @Transactional
    public PedidoVista agregarSugerencias(UUID sedeId, List<UUID> productos) {
        UUID sede = sedes.resolverParaEscribir(sedeId);
        PedidoCompra lista = listaBloqueada(sede);
        Set<UUID> anotados = productosEnLista(lista);
        Set<UUID> elegidos = productos == null || productos.isEmpty() ? null : new HashSet<>(productos);
        for (InventarioApi.Faltante f : inventario.bajoMinimoEnSede(sede)) {
            if (anotados.contains(f.productoId()) || elegidos != null && !elegidos.contains(f.productoId())) continue;
            guardarNueva(nuevaLinea(lista, new LineaDatos(f.nombre(), f.falta(), null, null, null, f.productoId(),
                    null, null)), null);
        }
        return vista(lista);
    }

    // ---------- Envío ----------

    @Transactional
    public PedidoVista enviar(UUID sedeId, EnvioDatos d) {
        UUID sede = sedes.resolverParaEscribir(sedeId);
        PedidoCompra lista = listaBloqueada(sede);
        String destino = d == null || d.destino() == null ? PedidoCompra.DUENO : d.destino().toUpperCase(Locale.ROOT);
        if (!PedidoCompra.DUENO.equals(destino) && !PedidoCompra.PROVEEDOR.equals(destino)) {
            throw ErrorNegocio.validacion("destino", "El destino debe ser DUENO o PROVEEDOR");
        }
        UUID proveedor = null;
        if (PedidoCompra.PROVEEDOR.equals(destino)) {
            if (d.proveedorId() == null) {
                throw ErrorNegocio.validacion("proveedorId", "Indique el proveedor al que se envía el pedido");
            }
            proveedor = soporte.proveedorActivo(d.proveedorId(), "proveedorId").getId();
        }
        long activas = lineas.findByPedidoIdOrderByOrdenAsc(lista.getId()).stream().filter(PedidosServicio::activa)
                .count();
        if (activas == 0) {
            throw ErrorNegocio.regla("LISTA_VACIA", "La lista de faltantes no tiene líneas para enviar");
        }
        lista.setNumero(soporte.siguienteNumero(sede, SoporteCompras.PEDIDO));
        lista.setEstado(PedidoCompra.ENVIADO);
        lista.setDestino(destino);
        lista.setProveedorId(proveedor);
        lista.setFecha(Fechas.hoy());
        lista.setEnviadoPor(UsuarioActual.id().orElse(null));
        lista.setEnviadoEn(OffsetDateTime.now());
        pedidos.saveAndFlush(lista);
        PedidoCompra nueva = new PedidoCompra();
        nueva.setSedeId(sede);
        nueva.setEstado(PedidoCompra.ABIERTA);
        pedidos.saveAndFlush(nueva);
        return vista(lista);
    }

    // ---------- Mensajes de WhatsApp ----------

    /** Número de WhatsApp en dígitos; un celular peruano de 9 dígitos que empieza con 9 recibe el prefijo 51. */
    static String normalizarNumero(String numero) {
        if (numero == null) return null;
        String d = numero.replaceAll("\\D", "");
        if (d.isEmpty()) return null;
        if (d.length() == 9 && d.startsWith("9")) return "51" + d;
        return d;
    }

    static String enlace(String numero, String texto) {
        String t = URLEncoder.encode(texto, StandardCharsets.UTF_8).replace("+", "%20");
        return "https://wa.me/" + (numero == null ? "" : numero) + "?text=" + t;
    }

    private static String cantidad(BigDecimal c) {
        return c == null ? null : c.stripTrailingZeros().toPlainString();
    }

    private String textoLinea(PedidoLinea l) {
        StringBuilder sb = new StringBuilder();
        if (l.getCantidad() != null) sb.append(cantidad(l.getCantidad())).append(' ');
        sb.append(l.getDescripcion());
        if (l.getTallas() != null && !l.getTallas().isEmpty()) {
            sb.append(" · tallas: ").append(String.join(", ", soporte.nombres(ListasValores.TALLA, l.getTallas())));
        }
        if (l.getColores() != null && !l.getColores().isEmpty()) {
            sb.append(" · colores: ").append(soporte.nombres(ListasValores.COLOR, l.getColores()).stream()
                    .map(x -> x.toLowerCase(Locale.ROOT)).collect(Collectors.joining(", ")));
        }
        if (l.getPrecioReferencia() != null) {
            sb.append(" · ref. S/ ").append(l.getPrecioReferencia().setScale(2).toPlainString());
        }
        if (l.getNota() != null) sb.append(" (").append(l.getNota()).append(')');
        return sb.toString();
    }

    private String numeroDestino(PedidoCompra p) {
        if (PedidoCompra.PROVEEDOR.equals(p.getDestino())) {
            return soporte.proveedor(p.getProveedorId())
                    .map(x -> normalizarNumero(x.getWhatsapp() != null ? x.getWhatsapp() : x.getTelefono()))
                    .orElse(null);
        }
        return normalizarNumero(parametros.valor(Parametros.WHATSAPP_PEDIDOS, p.getSedeId()).orElse(null));
    }

    private String cabecera(PedidoCompra p) {
        String encabezado = parametros.valor(Parametros.ENCABEZADO_PEDIDO, p.getSedeId()).filter(x -> !x.isBlank())
                .orElse("Pedido de mercadería");
        String sede = sedes.nombre(p.getSedeId());
        return encabezado + "\n" + (sede == null ? "" : "Sede: " + sede + "\n") + "Pedido " + p.getNumero() + " del "
                + p.getFecha().format(DIA) + "\n";
    }

    private PedidoCompra enviado(UUID id) {
        PedidoCompra p = visible(id);
        if (p.abierta()) {
            throw ErrorNegocio.regla("PEDIDO_NO_ENVIADO", "La lista de faltantes todavía no se envía como pedido");
        }
        return p;
    }

    @Transactional(readOnly = true)
    public Mensaje mensaje(UUID pedidoId) {
        PedidoCompra p = enviado(pedidoId);
        StringBuilder sb = new StringBuilder(cabecera(p)).append('\n');
        for (PedidoLinea l : lineas.findByPedidoIdOrderByOrdenAsc(p.getId())) {
            if (activa(l)) sb.append("• ").append(textoLinea(l)).append('\n');
        }
        String texto = sb.toString().stripTrailing();
        String numero = numeroDestino(p);
        return new Mensaje(texto, numero, enlace(numero, texto));
    }

    @Transactional(readOnly = true)
    public Mensaje mensajeSeguimiento(UUID pedidoId) {
        PedidoCompra p = enviado(pedidoId);
        Map<String, List<String>> grupos = new LinkedHashMap<>();
        grupos.put("Comprado", new ArrayList<>());
        grupos.put("Comprado en parte", new ArrayList<>());
        grupos.put("No comprado", new ArrayList<>());
        grupos.put("Pendiente", new ArrayList<>());
        for (PedidoLinea l : lineas.findByPedidoIdOrderByOrdenAsc(p.getId())) {
            switch (l.getEstado()) {
                case PedidoLinea.COMPRADO -> grupos.get("Comprado").add((l.getCantidadComprada() == null ? ""
                        : cantidad(l.getCantidadComprada()) + " ") + l.getDescripcion());
                case PedidoLinea.COMPRADO_PARCIAL -> grupos.get("Comprado en parte").add(l.getDescripcion() + ": "
                        + cantidad(l.getCantidadComprada()) + " de " + cantidad(l.getCantidad()) + ", faltan "
                        + cantidad(l.getCantidad().subtract(l.getCantidadComprada())));
                case PedidoLinea.NO_COMPRADO -> grupos.get("No comprado").add(l.getDescripcion() + " ("
                        + soporte.nombreItem(ListasValores.MOTIVO_NO_COMPRA, l.getMotivoNoCompra()) + ")");
                case PedidoLinea.PENDIENTE -> grupos.get("Pendiente").add(textoLinea(l));
                default -> { }
            }
        }
        StringBuilder sb = new StringBuilder("Avance del pedido " + p.getNumero() + " del " + p.getFecha().format(DIA))
                .append('\n');
        grupos.forEach((titulo, ls) -> {
            if (ls.isEmpty()) return;
            sb.append('\n').append(titulo).append(" (").append(ls.size()).append("):\n");
            ls.forEach(x -> sb.append("• ").append(x).append('\n'));
        });
        String texto = sb.toString().stripTrailing();
        String numero = normalizarNumero(parametros.valor(Parametros.WHATSAPP_PEDIDOS, p.getSedeId()).orElse(null));
        return new Mensaje(texto, numero, enlace(numero, texto));
    }

    // ---------- Seguimiento ----------

    /** El pedido o la lista bloqueados, si son de una sede del usuario; antes de mirar su estado. */
    private PedidoCompra bloqueado(UUID id) {
        PedidoCompra p = pedidos.bloquear(id).orElseThrow(() -> ErrorNegocio.noEncontrado("Pedido no encontrado"));
        sedes.resolver(p.getSedeId());
        return p;
    }

    private PedidoCompra visible(UUID id) {
        return pedidos.findById(id).filter(p -> sedes.visible(p.getSedeId()))
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Pedido no encontrado"));
    }

    private PedidoCompra enCursoBloqueado(UUID pedidoId) {
        PedidoCompra p = bloqueado(pedidoId);
        if (!p.enCurso()) {
            throw ErrorNegocio.regla("PEDIDO_NO_EN_CURSO", "El pedido está " + p.getEstado());
        }
        return p;
    }

    private BigDecimal compradoPorCompras(PedidoLinea l) {
        return lineasCompra.findByPedidoLineaId(l.getId()).stream()
                .filter(cl -> compras.findById(cl.getCompraId()).map(c -> c.vigente()).orElse(false))
                .map(CompraLinea::getCantidad).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** Recalcula lo comprado y el estado de la línea según sus compras vigentes o la marca manual (design D4). */
    void recalcular(PedidoLinea l) {
        BigDecimal porCompras = compradoPorCompras(l);
        BigDecimal comprada;
        boolean comprado;
        if (porCompras.signum() > 0) {
            comprada = porCompras;
            comprado = true;
        } else if (l.getCompradaManual() != null) {
            comprada = l.getCompradaManual().signum() == 0 ? null : l.getCompradaManual();
            comprado = true;
        } else {
            comprada = null;
            comprado = false;
        }
        l.setCantidadComprada(comprada);
        if (comprado) {
            boolean completo = l.getCantidad() == null || comprada == null || comprada.compareTo(l.getCantidad()) >= 0;
            if (!PedidoLinea.DESISTIDO.equals(l.getEstado())) {
                l.setEstado(completo ? PedidoLinea.COMPRADO : PedidoLinea.COMPRADO_PARCIAL);
            }
            l.setMotivoNoCompra(null);
        } else if (PedidoLinea.COMPRADO.equals(l.getEstado()) || PedidoLinea.COMPRADO_PARCIAL.equals(l.getEstado())) {
            l.setEstado(PedidoLinea.PENDIENTE);
        }
    }

    private List<UUID> comprasVigentes(PedidoLinea l) {
        return lineasCompra.findByPedidoLineaId(l.getId()).stream().map(CompraLinea::getCompraId).distinct()
                .filter(id -> compras.findById(id).map(c -> c.vigente()).orElse(false)).toList();
    }

    private void iniciarCompra(PedidoCompra p) {
        if (PedidoCompra.ENVIADO.equals(p.getEstado())) {
            p.setEstado(PedidoCompra.EN_COMPRA);
        }
    }

    @Transactional
    public LineaVista marcar(UUID lineaId, MarcaDatos d) {
        PedidoLinea l = lineas.findById(lineaId).orElseThrow(() -> ErrorNegocio.noEncontrado("Línea no encontrada"));
        PedidoCompra p = enCursoBloqueado(l.getPedidoId());
        em.refresh(l);
        if (!activa(l)) {
            throw ErrorNegocio.conflicto("La línea ya fue desistida");
        }
        String estado = d == null || d.estado() == null ? null : d.estado().toUpperCase(Locale.ROOT);
        boolean conCompras = compradoPorCompras(l).signum() > 0;
        switch (estado == null ? "" : estado) {
            case PedidoLinea.COMPRADO -> {
                if (d.cantidad() != null && d.cantidad().signum() <= 0) {
                    throw ErrorNegocio.validacion("cantidad", "La cantidad comprada debe ser mayor que cero");
                }
                if (d.costoUnitario() != null && d.costoUnitario().signum() < 0) {
                    throw ErrorNegocio.validacion("costoUnitario", "El costo no puede ser negativo");
                }
                l.setCompradaManual(d.cantidad() != null ? d.cantidad()
                        : l.getCantidad() != null ? l.getCantidad() : BigDecimal.ZERO);
                if (d.costoUnitario() != null) l.setCostoUnitario(d.costoUnitario());
                l.setMotivoNoCompra(null);
            }
            case PedidoLinea.NO_COMPRADO -> {
                if (conCompras) {
                    throw ErrorNegocio.conflicto("La línea tiene compras registradas; anúlelas antes de marcarla como no comprada");
                }
                String motivo = soporte.itemActivo(ListasValores.MOTIVO_NO_COMPRA, d.motivo(), "motivo");
                l.setCompradaManual(null);
                l.setEstado(PedidoLinea.NO_COMPRADO);
                l.setMotivoNoCompra(motivo);
            }
            case PedidoLinea.PENDIENTE -> {
                if (conCompras) {
                    throw ErrorNegocio.conflicto("La línea tiene compras registradas; anúlelas antes de devolverla a pendiente");
                }
                l.setCompradaManual(null);
                l.setEstado(PedidoLinea.PENDIENTE);
                l.setMotivoNoCompra(null);
            }
            default -> throw ErrorNegocio.validacion("estado", "El estado debe ser COMPRADO, NO_COMPRADO o PENDIENTE");
        }
        recalcular(l);
        l.setMarcadoPor(UsuarioActual.id().orElse(null));
        l.setMarcadoEn(OffsetDateTime.now());
        iniciarCompra(p);
        return vista(l, Map.of());
    }

    /** Línea de un pedido en curso, para ligarla a una compra. */
    PedidoLinea lineaParaCompra(UUID pedidoId, UUID lineaId, String campo) {
        PedidoLinea l = lineas.findById(lineaId).filter(x -> x.getPedidoId().equals(pedidoId))
                .orElseThrow(() -> ErrorNegocio.validacion(campo, "La línea no pertenece al pedido de origen"));
        if (!activa(l)) {
            throw ErrorNegocio.validacion(campo, "La línea del pedido fue desistida");
        }
        return l;
    }

    /** Pedido de origen de una compra, que debe estar en curso; queda bloqueado. */
    PedidoCompra pedidoParaCompra(UUID pedidoId, UUID sede) {
        PedidoCompra p = pedidos.bloquear(pedidoId).filter(x -> x.getSedeId().equals(sede))
                .orElseThrow(() -> ErrorNegocio.validacion("pedidoId", "Pedido no encontrado en la sede"));
        if (!p.enCurso()) {
            throw ErrorNegocio.regla("PEDIDO_NO_EN_CURSO", "El pedido " + (p.getNumero() == null ? "" : p.getNumero())
                    + " está " + p.getEstado() + "; no se le pueden ligar compras");
        }
        return p;
    }

    /** Recalcula las líneas de pedido ligadas a una compra que se registra o se anula. */
    void actualizarPorCompra(Collection<UUID> lineasPedido, boolean registro) {
        Set<UUID> pedidosTocados = new HashSet<>();
        for (UUID id : new HashSet<>(lineasPedido)) {
            PedidoLinea l = lineas.findById(id).orElseThrow();
            recalcular(l);
            pedidosTocados.add(l.getPedidoId());
        }
        if (registro) {
            pedidosTocados.forEach(id -> pedidos.findById(id).ifPresent(this::iniciarCompra));
        }
    }

    // ---------- Cierre y anulación ----------

    private static boolean requiereDecision(PedidoLinea l) {
        return activa(l) && !PedidoLinea.COMPRADO.equals(l.getEstado());
    }

    private BigDecimal restante(PedidoLinea l) {
        if (l.getCantidad() == null) return null;
        if (l.getCantidadComprada() == null) return l.getCantidad();
        return l.getCantidad().subtract(l.getCantidadComprada()).max(BigDecimal.ZERO);
    }

    private void trasladar(PedidoLinea origen, UUID sede, BigDecimal cantidad, UUID recepcionId) {
        PedidoCompra lista = listaBloqueada(sede);
        PedidoLinea n = new PedidoLinea();
        n.setPedidoId(lista.getId());
        n.setOrden(lineas.ultimoOrden(lista.getId()) + 1);
        n.setDescripcion(origen.getDescripcion());
        n.setCantidad(cantidad == null || cantidad.signum() <= 0 ? null : cantidad);
        n.setTallas(origen.getTallas());
        n.setColores(origen.getColores());
        n.setPrecioReferencia(origen.getPrecioReferencia());
        n.setProductoId(origen.getProductoId());
        n.setProveedorSugeridoId(origen.getProveedorSugeridoId());
        n.setNota(origen.getNota());
        n.setOrigenLineaId(origen.getId());
        n.setRecepcionId(recepcionId);
        n.setAnotadoPor(UsuarioActual.id().orElse(null));
        n.setAnotadoEn(OffsetDateTime.now());
        guardarNueva(n, origen.getRaizLineaId());
    }

    @Transactional
    public PedidoVista cerrar(UUID pedidoId, List<Decision> decisiones) {
        PedidoCompra p = enCursoBloqueado(pedidoId);
        Map<UUID, Decision> porLinea = new LinkedHashMap<>();
        for (Decision d : decisiones == null ? List.<Decision>of() : decisiones) {
            if (d.lineaId() != null) porLinea.put(d.lineaId(), d);
        }
        List<PedidoLinea> ls = lineas.findByPedidoIdOrderByOrdenAsc(p.getId());
        Map<UUID, PedidoLinea> delPedido = ls.stream().collect(Collectors.toMap(PedidoLinea::getId, Function.identity()));
        for (UUID id : porLinea.keySet()) {
            if (!delPedido.containsKey(id)) {
                throw ErrorNegocio.validacion("decisiones", "La línea " + id + " no pertenece al pedido");
            }
        }
        List<UUID> faltan = new ArrayList<>();
        for (PedidoLinea l : ls) {
            if (!requiereDecision(l)) continue;
            Decision d = porLinea.get(l.getId());
            String dec = d == null || d.decision() == null ? null : d.decision().toUpperCase(Locale.ROOT);
            if (!PedidoLinea.TRASLADAR.equals(dec) && !PedidoLinea.DESISTIR.equals(dec)) {
                faltan.add(l.getId());
            } else if (PedidoLinea.DESISTIR.equals(dec) && SoporteCompras.texto(d.motivo()) == null) {
                throw ErrorNegocio.validacion("decisiones.motivo", "Indique el motivo para desistir de "
                        + l.getDescripcion());
            }
        }
        if (!faltan.isEmpty()) {
            throw ErrorNegocio.regla("DECISION_FALTANTE", "Decida si trasladar o desistir " + faltan.size()
                    + " línea(s) no compradas antes de cerrar el pedido").con("lineas", faltan);
        }
        for (PedidoLinea l : ls) {
            if (!requiereDecision(l)) continue;
            Decision d = porLinea.get(l.getId());
            if (PedidoLinea.TRASLADAR.equals(d.decision().toUpperCase(Locale.ROOT))) {
                trasladar(l, p.getSedeId(), restante(l), null);
                l.setDecision(PedidoLinea.TRASLADAR);
                l.setMotivoDecision(SoporteCompras.largo(SoporteCompras.texto(d.motivo()), 300, "motivo"));
                l.setDecididoPor(UsuarioActual.id().orElse(null));
                l.setDecididoEn(OffsetDateTime.now());
            } else {
                desistir(l, d.motivo().trim());
            }
        }
        p.setEstado(PedidoCompra.CERRADO);
        p.setCerradoPor(UsuarioActual.id().orElse(null));
        p.setCerradoEn(OffsetDateTime.now());
        return vista(p);
    }

    @Transactional
    public PedidoVista anular(UUID pedidoId, String motivo) {
        String m = SoporteCompras.obligatorio(motivo, "motivo", "El motivo de anulación es obligatorio");
        PedidoCompra p = bloqueado(pedidoId);
        List<PedidoLinea> ls = lineas.findByPedidoIdOrderByOrdenAsc(p.getId());
        boolean conSeguimiento = ls.stream().anyMatch(l -> l.getMarcadoEn() != null
                || !PedidoLinea.PENDIENTE.equals(l.getEstado()) && activa(l));
        if (!PedidoCompra.ENVIADO.equals(p.getEstado()) || conSeguimiento) {
            throw ErrorNegocio.regla("PEDIDO_CON_SEGUIMIENTO", "Solo se anula un pedido enviado que no tiene líneas "
                    + "marcadas; el pedido está " + p.getEstado());
        }
        for (PedidoLinea l : ls) {
            if (activa(l)) trasladar(l, p.getSedeId(), l.getCantidad(), null);
        }
        p.setEstado(PedidoCompra.ANULADO);
        p.setMotivoAnulacion(SoporteCompras.largo(m, 300, "motivo"));
        p.setAnuladoPor(UsuarioActual.id().orElse(null));
        p.setAnuladoEn(OffsetDateTime.now());
        return vista(p);
    }

    /** Agrega a la lista abierta un faltante de una recepción aprobada. */
    void agregarFaltanteRecepcion(UUID sede, String descripcion, UUID productoId, BigDecimal cantidad,
                                  List<String> tallas, List<String> colores, UUID recepcionId, UUID pedidoLineaId) {
        PedidoCompra lista = listaBloqueada(sede);
        PedidoLinea n = new PedidoLinea();
        n.setPedidoId(lista.getId());
        n.setOrden(lineas.ultimoOrden(lista.getId()) + 1);
        n.setDescripcion(descripcion);
        n.setCantidad(cantidad);
        n.setTallas(tallas);
        n.setColores(colores);
        n.setProductoId(productoId);
        n.setRecepcionId(recepcionId);
        UUID raiz = null;
        if (pedidoLineaId != null) {
            n.setOrigenLineaId(pedidoLineaId);
            raiz = lineas.findById(pedidoLineaId).map(PedidoLinea::getRaizLineaId).orElse(null);
        }
        n.setAnotadoPor(UsuarioActual.id().orElse(null));
        n.setAnotadoEn(OffsetDateTime.now());
        guardarNueva(n, raiz);
    }

    // ---------- Consultas ----------

    @Transactional(readOnly = true)
    public PedidoVista detalle(UUID pedidoId) {
        return vista(visible(pedidoId));
    }

    @Transactional(readOnly = true)
    public Pagina<PedidoVista> consultar(UUID sedeId, String estado, LocalDate desde, LocalDate hasta, int pagina,
                                         int tamano) {
        if (pagina < 0 || tamano < 1 || tamano > 200) {
            throw ErrorNegocio.validacion("tamano", "Página desde 0 y tamaño entre 1 y 200");
        }
        UUID sede = sedes.resolver(sedeId);
        var page = pedidos.consultar(sede, estado == null ? null : estado.toUpperCase(Locale.ROOT), desde, hasta,
                PageRequest.of(pagina, tamano));
        Map<UUID, List<PedidoLinea>> porPedido = lineas.findByPedidoIdInOrderByOrdenAsc(
                        page.getContent().stream().map(PedidoCompra::getId).toList()).stream()
                .collect(Collectors.groupingBy(PedidoLinea::getPedidoId));
        return Pagina.de(page, p -> vista(p, porPedido.getOrDefault(p.getId(), List.of()), false));
    }

    @Transactional(readOnly = true)
    public Trazabilidad trazabilidad(UUID lineaId) {
        PedidoLinea l = lineas.findById(lineaId)
                .filter(x -> pedidos.findById(x.getPedidoId()).filter(p -> sedes.visible(p.getSedeId())).isPresent())
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Línea no encontrada"));
        UUID raiz = l.getRaizLineaId() == null ? l.getId() : l.getRaizLineaId();
        List<PedidoLinea> cadena = lineas.findByRaizLineaIdOrderByAnotadoEnAsc(raiz);
        Map<UUID, PedidoCompra> ps = pedidos.findAllById(cadena.stream().map(PedidoLinea::getPedidoId).toList())
                .stream().collect(Collectors.toMap(PedidoCompra::getId, Function.identity()));
        List<Paso> pasos = cadena.stream().map(x -> {
            PedidoCompra p = ps.get(x.getPedidoId());
            return new Paso(x.getId(), p.getId(), p.abierta() ? "Lista abierta" : p.getNumero(), p.getEstado(),
                    p.getFecha(), x.getEstado(), x.getCantidad(), x.getCantidadComprada(), x.getMotivoNoCompra(),
                    x.getDecision(), x.getMotivoDecision(), x.getAnotadoEn());
        }).toList();
        PedidoLinea ultima = cadena.isEmpty() ? l : cadena.get(cadena.size() - 1);
        String resultado = PedidoLinea.DESISTIR.equals(ultima.getDecision()) ? "DESISTIDO"
                : PedidoLinea.COMPRADO.equals(ultima.getEstado()) ? "COMPRADO" : "EN_CURSO";
        return new Trazabilidad(raiz, l.getDescripcion(), lineas.vecesEnPedidos(raiz), resultado, pasos);
    }

    /** Líneas de la lista abierta que ya estuvieron en dos o más pedidos. */
    @Transactional(readOnly = true)
    public List<LineaVista> recurrentes(UUID sedeId) {
        UUID sede = sedes.resolver(sedeId);
        return pedidos.findBySedeIdAndEstado(sede, PedidoCompra.ABIERTA)
                .map(p -> lineas.findByPedidoIdOrderByOrdenAsc(p.getId())).orElse(List.of()).stream()
                .filter(PedidosServicio::activa).map(l -> vista(l, Map.of()))
                .filter(v -> v.vecesEnPedidos() >= 2).toList();
    }

    @Transactional(readOnly = true)
    public List<Desistido> desistidos(UUID sedeId, LocalDate desde, LocalDate hasta) {
        UUID sede = sedes.resolver(sedeId);
        LocalDate d = desde == null ? Fechas.hoy().withDayOfMonth(1) : desde;
        LocalDate h = hasta == null ? Fechas.hoy() : hasta;
        List<PedidoLinea> ls = lineas.desistidos(sede, d.atStartOfDay(Fechas.ZONA).toOffsetDateTime(),
                h.plusDays(1).atStartOfDay(Fechas.ZONA).toOffsetDateTime());
        Map<UUID, PedidoCompra> ps = pedidos.findAllById(ls.stream().map(PedidoLinea::getPedidoId).toList()).stream()
                .collect(Collectors.toMap(PedidoCompra::getId, Function.identity()));
        return ls.stream().map(l -> {
            PedidoCompra p = ps.get(l.getPedidoId());
            return new Desistido(l.getId(), p.getId(), p.abierta() ? "Lista abierta" : p.getNumero(),
                    l.getDescripcion(), l.getCantidad(), l.getMotivoDecision(), l.getDecididoPor(), l.getDecididoEn());
        }).toList();
    }

    // ---------- Vistas ----------

    private PedidoVista vista(PedidoCompra p) {
        return vista(p, lineas.findByPedidoIdOrderByOrdenAsc(p.getId()), true);
    }

    private PedidoVista vista(PedidoCompra p, List<PedidoLinea> ls, boolean conLineas) {
        Map<UUID, ProductoInfo> productos = catalogo.productos(ls.stream().map(PedidoLinea::getProductoId)
                .filter(Objects::nonNull).collect(Collectors.toSet()));
        long[] c = new long[5];
        for (PedidoLinea l : ls) {
            switch (l.getEstado()) {
                case PedidoLinea.COMPRADO -> c[0]++;
                case PedidoLinea.COMPRADO_PARCIAL -> c[1]++;
                case PedidoLinea.NO_COMPRADO -> c[2]++;
                case PedidoLinea.PENDIENTE -> c[3]++;
                default -> c[4]++;
            }
        }
        return new PedidoVista(p.getId(), p.getSedeId(), p.getNumero(), p.getEstado(), p.getDestino(),
                p.getProveedorId(), soporte.nombreProveedor(p.getProveedorId()), p.getFecha(), p.getEnviadoPor(),
                p.getEnviadoEn(), p.getCerradoEn(), p.getMotivoAnulacion(), new Avance(c[0], c[1], c[2], c[3], c[4]),
                conLineas ? ls.stream().map(l -> vista(l, productos)).toList() : null,
                conLineas ? adjuntos.de(SoporteCompras.PEDIDO, p.getId()) : null);
    }

    LineaVista vista(PedidoLinea l, Map<UUID, ProductoInfo> productos) {
        ProductoInfo prod = l.getProductoId() == null ? null
                : productos.containsKey(l.getProductoId()) ? productos.get(l.getProductoId())
                : catalogo.producto(l.getProductoId()).orElse(null);
        UUID raiz = l.getRaizLineaId() == null ? l.getId() : l.getRaizLineaId();
        BigDecimal pendiente = activa(l) && !PedidoLinea.COMPRADO.equals(l.getEstado()) ? restante(l) : null;
        return new LineaVista(l.getId(), l.getPedidoId(), l.getOrden(), l.getDescripcion(), l.getCantidad(),
                l.getTallas(), l.getColores(), l.getPrecioReferencia(), l.getProductoId(),
                prod == null ? null : prod.codigo(), l.getProveedorSugeridoId(),
                soporte.nombreProveedor(l.getProveedorSugeridoId()), l.getNota(), l.getEstado(),
                l.getCantidadComprada(), pendiente, l.getCostoUnitario(), l.getMotivoNoCompra(), l.getDecision(),
                l.getMotivoDecision(), l.getOrigenLineaId(), l.getRecepcionId(), lineas.vecesEnPedidos(raiz),
                comprasVigentes(l),
                l.getAnotadoPor(), l.getAnotadoEn(), l.getMarcadoPor(), l.getMarcadoEn());
    }

    Proveedor proveedorDe(PedidoCompra p) {
        return soporte.proveedor(p.getProveedorId()).orElse(null);
    }
}
