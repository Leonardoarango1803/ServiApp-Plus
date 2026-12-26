package pe.gestion.inventario.servicio;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import pe.gestion.almacenes.AlmacenesApi;
import pe.gestion.almacenes.AlmacenesApi.AlmacenInfo;
import pe.gestion.catalogo.CatalogoApi;
import pe.gestion.catalogo.CatalogoApi.ProductoInfo;
import pe.gestion.compartido.api.SedeConsulta;
import pe.gestion.compartido.auditoria.Accion;
import pe.gestion.compartido.auditoria.Cambios;
import pe.gestion.compartido.auditoria.RegistroAuditoria;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.seguridad.Costos;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.UsuarioActual;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.inventario.datos.Movimiento;
import pe.gestion.inventario.datos.RepositoriosInventario.MovimientoRepositorio;
import pe.gestion.inventario.datos.RepositoriosInventario.SolicitudTrasladoLineaRepositorio;
import pe.gestion.inventario.datos.RepositoriosInventario.SolicitudTrasladoRepositorio;
import pe.gestion.inventario.datos.RepositoriosInventario.TrasladoLineaRepositorio;
import pe.gestion.inventario.datos.RepositoriosInventario.TrasladoRepositorio;
import pe.gestion.inventario.datos.Traslados;
import pe.gestion.inventario.datos.Traslados.Linea;
import pe.gestion.inventario.datos.Traslados.Solicitud;
import pe.gestion.inventario.datos.Traslados.SolicitudLinea;
import pe.gestion.inventario.datos.Traslados.Traslado;

/**
 * Traslados de mercadería entre sedes. El despacho saca el stock del almacén de origen; mientras el traslado está
 * EN_TRANSITO la mercadería no está en ningún almacén; la recepción la ingresa en la sede de destino y lo que no llega
 * queda como diferencia en la línea. Los ingresos usan el costo guardado al despachar y no recalculan el promedio.
 */
@Service
public class TrasladosServicio {

    public static final Set<String> MOTIVOS_DIFERENCIA = Set.of("FALTANTE", "DANADO", "OTRO");
    static final UUID SIN_SEDE = new UUID(0, 0);
    private static final int MAX_LINEAS = 500;

    public record LineaPedido(UUID productoId, BigDecimal cantidad) {}

    public record Despacho(UUID almacenOrigenId, UUID ubicacionOrigenId, UUID sedeDestinoId, LocalDate fecha,
                           String observacion, UUID solicitudId, List<LineaPedido> lineas) {}

    public record LineaRecibida(UUID lineaId, BigDecimal cantidadRecibida, String motivoDiferencia) {}

    public record Recepcion(UUID almacenDestinoId, LocalDate fecha, List<LineaRecibida> lineas) {}

    public record Pedido(UUID sedeSolicitanteId, UUID sedeOrigenId, String observacion, List<LineaPedido> lineas) {}

    public record LineaVista(UUID id, UUID productoId, String productoCodigo, String productoNombre,
                             BigDecimal cantidadEnviada, BigDecimal cantidadRecibida, BigDecimal diferencia,
                             BigDecimal costoUnitario, BigDecimal costoDiferencia, String motivoDiferencia) {}

    public record TrasladoVista(UUID id, String numero, String estado, UUID sedeOrigenId, String sedeOrigen,
                                UUID almacenOrigenId, UUID sedeDestinoId, String sedeDestino, UUID almacenDestinoId,
                                String observacion, String motivoAnulacion, UUID solicitudId, LocalDate fechaDespacho,
                                UUID despachadoPor, OffsetDateTime despachadoEn, LocalDate fechaRecepcion,
                                UUID recibidoPor, OffsetDateTime recibidoEn, UUID anuladoPor,
                                OffsetDateTime anuladoEn, List<LineaVista> lineas) {}

    public record SolicitudLineaVista(UUID productoId, String productoCodigo, String productoNombre,
                                      BigDecimal cantidad) {}

    public record SolicitudVista(UUID id, String estado, UUID sedeSolicitanteId, String sedeSolicitante,
                                 UUID sedeOrigenId, String sedeOrigen, String observacion, String motivoRechazo,
                                 UUID trasladoId, UUID creadoPor, OffsetDateTime creadoEn, UUID resueltoPor,
                                 OffsetDateTime resueltoEn, List<SolicitudLineaVista> lineas) {}

    public record Perdida(UUID trasladoId, String numero, LocalDate fechaDespacho, LocalDate fechaRecepcion,
                          UUID sedeOrigenId, String sedeOrigen, UUID sedeDestinoId, String sedeDestino,
                          UUID productoId, String productoCodigo, BigDecimal cantidad, BigDecimal costoUnitario,
                          BigDecimal costoTotal, String motivo) {}

    /** Stock en tránsito de un producto hacia una sede. */
    public record Transito(UUID trasladoId, String numero, UUID sedeOrigenId, UUID sedeDestinoId, String sedeDestino,
                           BigDecimal cantidad) {}

    @PersistenceContext
    private EntityManager em;

    private final TrasladoRepositorio traslados;
    private final TrasladoLineaRepositorio lineas;
    private final SolicitudTrasladoRepositorio solicitudes;
    private final SolicitudTrasladoLineaRepositorio lineasSolicitud;
    private final MovimientoRepositorio movimientos;
    private final MotorInventario motor;
    private final CatalogoApi catalogo;
    private final AlmacenesApi almacenes;
    private final SedeConsulta sedes;
    private final RegistroAuditoria auditoria;

    TrasladosServicio(TrasladoRepositorio traslados, TrasladoLineaRepositorio lineas,
                      SolicitudTrasladoRepositorio solicitudes, SolicitudTrasladoLineaRepositorio lineasSolicitud,
                      MovimientoRepositorio movimientos, MotorInventario motor, CatalogoApi catalogo,
                      AlmacenesApi almacenes, SedeConsulta sedes, RegistroAuditoria auditoria) {
        this.auditoria = auditoria;
        this.traslados = traslados;
        this.lineas = lineas;
        this.solicitudes = solicitudes;
        this.lineasSolicitud = lineasSolicitud;
        this.movimientos = movimientos;
        this.motor = motor;
        this.catalogo = catalogo;
        this.almacenes = almacenes;
        this.sedes = sedes;
    }

    // ---------- Despacho ----------

    @Transactional
    public TrasladoVista despachar(Despacho d) {
        if (d.almacenOrigenId() == null) {
            throw ErrorNegocio.validacion("almacenOrigenId", "Indique el almacén de origen");
        }
        // La sede antes que el estado, para no decir nada de un almacén ajeno.
        almacenes.almacen(d.almacenOrigenId()).ifPresent(a -> sedes.resolverParaEscribir(a.sedeId()));
        AlmacenInfo origen = almacenes.activoRequerido(d.almacenOrigenId(), "almacenOrigenId");
        UUID sedeOrigen = sedes.resolverParaEscribir(origen.sedeId());
        UUID ubicacion = d.ubicacionOrigenId() == null ? null
                : almacenes.ubicacionRequerida(origen.id(), d.ubicacionOrigenId(), "ubicacionOrigenId").id();

        Solicitud solicitud = null;
        UUID sedeDestino = d.sedeDestinoId();
        if (d.solicitudId() != null) {
            solicitud = solicitudes.bloquear(d.solicitudId())
                    .orElseThrow(() -> ErrorNegocio.noEncontrado("Solicitud no encontrada"));
            if (!solicitud.sedeOrigenId.equals(sedeOrigen)) {
                throw ErrorNegocio.validacion("almacenOrigenId",
                        "La solicitud se atiende desde un almacén de la sede a la que se pidió");
            }
            if (!Traslados.PENDIENTE.equals(solicitud.estado)) {
                throw ErrorNegocio.conflicto("La solicitud ya no está pendiente: " + solicitud.estado);
            }
            if (sedeDestino == null) {
                sedeDestino = solicitud.sedeSolicitanteId;
            } else if (!sedeDestino.equals(solicitud.sedeSolicitanteId)) {
                throw ErrorNegocio.validacion("sedeDestinoId", "El destino debe ser la sede que pidió la mercadería");
            }
        }
        sedeDestino = destino(sedeDestino, sedeOrigen);

        Map<UUID, ProductoInfo> productos = validarLineas(d.lineas(), true);
        LocalDate fecha = fecha(d.fecha());
        motor.bloquear(productos.keySet(), List.of(origen));
        if (!motor.permiteNegativo(origen)) {
            Map<UUID, BigDecimal> pedido = d.lineas().stream().collect(Collectors.toMap(LineaPedido::productoId,
                    LineaPedido::cantidad, BigDecimal::add, LinkedHashMap::new));
            List<Map<String, Object>> faltantes = new ArrayList<>();
            pedido.forEach((productoId, cantidad) -> {
                BigDecimal disponible = motor.saldo(productoId, origen.id(), ubicacion);
                if (disponible.compareTo(cantidad) < 0) {
                    ProductoInfo p = productos.get(productoId);
                    faltantes.add(Map.of("productoId", productoId, "codigo", p.codigo(),
                            "disponible", disponible, "solicitado", cantidad));
                }
            });
            if (!faltantes.isEmpty()) {
                throw new ErrorNegocio(HttpStatus.CONFLICT, "STOCK_INSUFICIENTE",
                        "No hay stock suficiente en " + origen.codigo() + " para " + faltantes.stream()
                                .map(f -> (String) f.get("codigo")).collect(Collectors.joining(", ")))
                        .con("faltantes", faltantes);
            }
        }

        Traslado t = new Traslado();
        t.numero = numero(sedeOrigen);
        t.sedeOrigenId = sedeOrigen;
        t.almacenOrigenId = origen.id();
        t.ubicacionOrigenId = ubicacion;
        t.sedeDestinoId = sedeDestino;
        t.observacion = texto(d.observacion(), 500, "observacion");
        t.fechaDespacho = fecha;
        t.despachadoPor = UsuarioActual.id().orElse(null);
        Movimiento mov = movimientos.saveAndFlush(new Movimiento(Movimiento.SALIDA, Traslados.MOTIVO_ENVIO, fecha,
                t.numero, t.observacion, null));
        t.movimientoEnvioId = mov.getId();
        if (solicitud != null) {
            t.solicitudId = solicitud.id;
        }
        traslados.saveAndFlush(t);
        int orden = 0;
        List<Map<String, Object>> enviadas = new ArrayList<>();
        for (LineaPedido l : d.lineas()) {
            ProductoInfo p = productos.get(l.productoId());
            Linea linea = new Linea();
            linea.trasladoId = t.id;
            linea.orden = ++orden;
            linea.productoId = p.id();
            linea.cantidadEnviada = l.cantidad();
            linea.costoUnitario = catalogo.producto(p.id()).map(ProductoInfo::costo).orElse(BigDecimal.ZERO);
            lineas.save(linea);
            motor.aplicar(mov, p, origen, ubicacion, l.cantidad().negate(), null, null, null);
            enviadas.add(Map.of("productoId", p.id(), "producto", p.codigo(), "cantidad", l.cantidad()));
        }
        auditoria.accion(Accion.de(Modulos.INVENTARIO, "INVENTARIO.TRASLADO_ENVIADO", "TRASLADO", t.id)
                .sede(sedeOrigen)
                .cambios(Cambios.nuevos().de("estado", null, t.estado))
                .detalle("numero", t.numero)
                .detalle("almacenOrigenId", origen.id())
                .detalle("almacenOrigen", origen.codigo())
                .detalle("sedeDestinoId", sedeDestino)
                .detalle("solicitudId", t.solicitudId)
                .detalle("lineas", enviadas));
        if (solicitud != null) {
            solicitud.estado = Traslados.ATENDIDA;
            solicitud.trasladoId = t.id;
            solicitud.resueltoPor = t.despachadoPor;
            solicitud.resueltoEn = OffsetDateTime.now();
        }
        return vista(t);
    }

    private UUID destino(UUID sedeDestino, UUID sedeOrigen) {
        if (sedeDestino == null) {
            throw ErrorNegocio.validacion("sedeDestinoId", "Indique la sede de destino");
        }
        if (sedeDestino.equals(sedeOrigen)) {
            throw ErrorNegocio.validacion("sedeDestinoId",
                    "El destino es la misma sede: use una transferencia entre almacenes");
        }
        if (sedes.nombre(sedeDestino) == null) {
            throw ErrorNegocio.validacion("sedeDestinoId", "La sede de destino no existe");
        }
        if (!sedes.activa(sedeDestino)) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "SEDE_INACTIVA", "La sede de destino está inactiva");
        }
        return sedeDestino;
    }

    private String numero(UUID sedeId) {
        Number n = (Number) em.createNativeQuery("""
                        insert into secuencia_traslado (sede_id, ultimo) values (:sede, 1)
                        on conflict (sede_id) do update set ultimo = secuencia_traslado.ultimo + 1
                        returning ultimo""")
                .setParameter("sede", sedeId)
                .getSingleResult();
        String codigo = Optional.ofNullable(sedes.codigo(sedeId)).orElse("SEDE");
        return "TR-" + codigo + "-" + String.format("%06d", n.intValue());
    }

    // ---------- Recepción ----------

    @Transactional
    public TrasladoVista recibir(UUID trasladoId, Recepcion r) {
        Traslado t = traslados.bloquear(trasladoId)
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Traslado no encontrado"));
        sedes.resolverParaEscribir(t.sedeDestinoId);
        if (!t.enTransito()) {
            throw ErrorNegocio.conflicto("El traslado " + t.numero + " ya no está en tránsito: " + t.estado);
        }
        AlmacenInfo destino;
        if (r == null || r.almacenDestinoId() == null) {
            destino = almacenes.tiendaDeSede(t.sedeDestinoId).filter(AlmacenInfo::activo)
                    .orElseThrow(() -> ErrorNegocio.validacion("almacenDestinoId",
                            "La sede de destino no tiene almacén TIENDA activo; indique el almacén"));
        } else {
            destino = almacenes.activoRequerido(r.almacenDestinoId(), "almacenDestinoId");
            if (!t.sedeDestinoId.equals(destino.sedeId())) {
                throw ErrorNegocio.validacion("almacenDestinoId", "El almacén no es de la sede de destino");
            }
        }
        List<Linea> propias = lineas.findByTrasladoIdOrderByOrdenAsc(t.id);
        Map<UUID, Linea> porId = propias.stream().collect(Collectors.toMap(l -> l.id, Function.identity()));
        Map<UUID, LineaRecibida> recibidas = new HashMap<>();
        List<Map<String, Object>> errores = new ArrayList<>();
        List<LineaRecibida> indicadas = r == null || r.lineas() == null ? List.of() : r.lineas();
        for (int i = 0; i < indicadas.size(); i++) {
            LineaRecibida x = indicadas.get(i);
            if (x.lineaId() == null || !porId.containsKey(x.lineaId())) {
                errores.add(error(i + 1, "lineaId", "La línea no es de este traslado"));
            } else if (recibidas.put(x.lineaId(), x) != null) {
                errores.add(error(i + 1, "lineaId", "Línea repetida"));
            }
        }
        for (Linea l : propias) {
            LineaRecibida x = recibidas.get(l.id);
            BigDecimal cantidad = x == null || x.cantidadRecibida() == null ? l.cantidadEnviada : x.cantidadRecibida();
            String motivo = x == null ? null : x.motivoDiferencia();
            if (cantidad.signum() < 0) {
                errores.add(error(l.orden, "cantidadRecibida", "La cantidad recibida no puede ser negativa"));
            } else if (DecimalesInventario.sobran(cantidad, DecimalesInventario.CANTIDAD)) {
                errores.add(error(l.orden, "cantidadRecibida", DecimalesInventario.maximo(DecimalesInventario.CANTIDAD)));
            } else if (cantidad.compareTo(l.cantidadEnviada) > 0) {
                errores.add(error(l.orden, "cantidadRecibida", "Se recibe más de lo despachado ("
                        + MotorInventario.texto(l.cantidadEnviada) + ")"));
            } else if (cantidad.compareTo(l.cantidadEnviada) < 0) {
                if (motivo == null || motivo.isBlank()) {
                    errores.add(error(l.orden, "motivoDiferencia", "Indique el motivo de la diferencia"));
                } else if (!MOTIVOS_DIFERENCIA.contains(motivo)) {
                    errores.add(error(l.orden, "motivoDiferencia", "Motivo no válido; use uno de "
                            + MOTIVOS_DIFERENCIA));
                }
            }
            l.cantidadRecibida = cantidad;
            l.motivoDiferencia = cantidad.compareTo(l.cantidadEnviada) < 0 ? motivo : null;
        }
        if (!errores.isEmpty()) {
            throw ErrorNegocio.validacion("lineas", "La recepción tiene " + errores.size() + " línea(s) con errores")
                    .con("errores", errores);
        }
        LocalDate fecha = fecha(r == null ? null : r.fecha());
        if (fecha.isBefore(t.fechaDespacho)) {
            throw ErrorNegocio.validacion("fecha", "La recepción no puede ser anterior al despacho");
        }
        Map<UUID, ProductoInfo> productos = catalogo.productos(propias.stream().map(l -> l.productoId).toList());
        motor.bloquear(productos.keySet(), List.of(destino));
        Movimiento mov = movimientos.saveAndFlush(new Movimiento(Movimiento.INGRESO, Traslados.MOTIVO_RECEPCION, fecha,
                t.numero, null, null));
        boolean diferencias = false;
        for (Linea l : propias) {
            if (l.cantidadRecibida.signum() > 0) {
                motor.ingresarSinRecalculo(mov, productos.get(l.productoId), destino, null, l.cantidadRecibida,
                        l.costoUnitario);
            }
            diferencias |= l.diferencia().signum() > 0;
        }
        t.almacenDestinoId = destino.id();
        String estadoAntes = t.estado;
        t.estado = diferencias ? Traslados.RECIBIDO_CON_DIFERENCIAS : Traslados.RECIBIDO;
        List<Map<String, Object>> conDiferencia = propias.stream().filter(l -> l.diferencia().signum() > 0)
                .map(l -> Map.<String, Object>of("productoId", l.productoId, "enviada", l.cantidadEnviada,
                        "recibida", l.cantidadRecibida, "motivo", l.motivoDiferencia))
                .toList();
        auditoria.accion(Accion.de(Modulos.INVENTARIO, "INVENTARIO.TRASLADO_RECIBIDO", "TRASLADO", t.id)
                .sede(t.sedeDestinoId)
                .cambios(Cambios.nuevos().de("estado", estadoAntes, t.estado))
                .detalle("numero", t.numero)
                .detalle("sedeOrigenId", t.sedeOrigenId)
                .detalle("almacenDestinoId", destino.id())
                .detalle("almacenDestino", destino.codigo())
                .detalle("diferencias", conDiferencia.isEmpty() ? null : conDiferencia));
        t.movimientoRecepcionId = mov.getId();
        t.fechaRecepcion = fecha;
        t.recibidoPor = UsuarioActual.id().orElse(null);
        t.recibidoEn = OffsetDateTime.now();
        return vista(t);
    }

    // ---------- Anulación ----------

    @Transactional
    public TrasladoVista anular(UUID trasladoId, String motivo) {
        if (motivo == null || motivo.isBlank()) {
            throw ErrorNegocio.validacion("motivo", "Indique el motivo de la anulación");
        }
        Traslado t = traslados.bloquear(trasladoId)
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Traslado no encontrado"));
        sedes.resolver(t.sedeOrigenId);
        if (!t.enTransito()) {
            throw ErrorNegocio.conflicto("Solo se anula un traslado en tránsito; " + t.numero + " está " + t.estado
                    + ". Corríjalo con otro traslado");
        }
        AlmacenInfo origen = almacenes.almacen(t.almacenOrigenId)
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Almacén de origen no encontrado"));
        List<Linea> propias = lineas.findByTrasladoIdOrderByOrdenAsc(t.id);
        Map<UUID, ProductoInfo> productos = catalogo.productos(propias.stream().map(l -> l.productoId).toList());
        motor.bloquear(productos.keySet(), List.of(origen));
        Movimiento mov = movimientos.saveAndFlush(new Movimiento(Movimiento.INGRESO, Traslados.MOTIVO_ANULACION,
                Fechas.hoy(), t.numero, texto(motivo, 300, "motivo"), null));
        for (Linea l : propias) {
            motor.ingresarSinRecalculo(mov, productos.get(l.productoId), origen, t.ubicacionOrigenId,
                    l.cantidadEnviada, l.costoUnitario);
        }
        String estadoAntes = t.estado;
        t.estado = Traslados.ANULADO;
        t.motivoAnulacion = texto(motivo, 300, "motivo");
        auditoria.accion(Accion.de(Modulos.INVENTARIO, "INVENTARIO.TRASLADO_ANULADO", "TRASLADO", t.id)
                .sede(t.sedeOrigenId)
                .cambios(Cambios.nuevos().de("estado", estadoAntes, t.estado))
                .detalle("numero", t.numero)
                .detalle("sedeDestinoId", t.sedeDestinoId)
                .detalle("almacenOrigenId", t.almacenOrigenId)
                .detalle("motivo", t.motivoAnulacion));
        t.movimientoAnulacionId = mov.getId();
        t.anuladoPor = UsuarioActual.id().orElse(null);
        t.anuladoEn = OffsetDateTime.now();
        return vista(t);
    }

    // ---------- Solicitudes ----------

    @Transactional
    public SolicitudVista pedir(Pedido p) {
        UUID solicitante = sedes.resolverParaEscribir(p.sedeSolicitanteId());
        UUID origen = p.sedeOrigenId();
        if (origen == null) {
            throw ErrorNegocio.validacion("sedeOrigenId", "Indique la sede a la que pide la mercadería");
        }
        if (origen.equals(solicitante)) {
            throw ErrorNegocio.validacion("sedeOrigenId", "La sede no puede pedirse mercadería a sí misma");
        }
        if (sedes.nombre(origen) == null) {
            throw ErrorNegocio.validacion("sedeOrigenId", "La sede no existe");
        }
        if (!sedes.activa(origen)) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "SEDE_INACTIVA", "La sede a la que pide está inactiva");
        }
        Map<UUID, ProductoInfo> productos = validarLineas(p.lineas(), true);
        Solicitud s = new Solicitud();
        s.sedeSolicitanteId = solicitante;
        s.sedeOrigenId = origen;
        s.observacion = texto(p.observacion(), 500, "observacion");
        s.creadoPor = UsuarioActual.id().orElse(null);
        solicitudes.saveAndFlush(s);
        int orden = 0;
        for (LineaPedido l : p.lineas()) {
            SolicitudLinea linea = new SolicitudLinea();
            linea.solicitudId = s.id;
            linea.orden = ++orden;
            linea.productoId = productos.get(l.productoId()).id();
            linea.cantidad = l.cantidad();
            lineasSolicitud.save(linea);
        }
        return vista(s);
    }

    @Transactional
    public SolicitudVista rechazar(UUID solicitudId, String motivo) {
        if (motivo == null || motivo.isBlank()) {
            throw ErrorNegocio.validacion("motivo", "Indique el motivo del rechazo");
        }
        Solicitud s = pendiente(solicitudId);
        sedes.resolver(s.sedeOrigenId);
        s.estado = Traslados.RECHAZADA;
        s.motivoRechazo = texto(motivo, 300, "motivo");
        s.resueltoPor = UsuarioActual.id().orElse(null);
        s.resueltoEn = OffsetDateTime.now();
        return vista(s);
    }

    @Transactional
    public SolicitudVista cancelar(UUID solicitudId) {
        Solicitud s = pendiente(solicitudId);
        sedes.resolver(s.sedeSolicitanteId);
        s.estado = Traslados.CANCELADA;
        s.resueltoPor = UsuarioActual.id().orElse(null);
        s.resueltoEn = OffsetDateTime.now();
        return vista(s);
    }

    private Solicitud pendiente(UUID solicitudId) {
        Solicitud s = solicitudes.bloquear(solicitudId)
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Solicitud no encontrada"));
        if (!sedes.tieneAcceso(s.sedeOrigenId) && !sedes.tieneAcceso(s.sedeSolicitanteId)) {
            sedes.resolver(s.sedeOrigenId);
        }
        if (!Traslados.PENDIENTE.equals(s.estado)) {
            throw ErrorNegocio.conflicto("La solicitud ya no está pendiente: " + s.estado);
        }
        return s;
    }

    // ---------- Consultas ----------

    @Transactional(readOnly = true)
    public List<TrasladoVista> listar(String estado, UUID sedeId, LocalDate desde, LocalDate hasta) {
        Optional<Set<UUID>> visibles = sedes.paraConsulta(sedeId);
        List<Traslado> encontrados = traslados.buscar(visibles.isEmpty(), visibles.orElse(Set.of(SIN_SEDE)),
                estado == null || estado.isBlank() ? null : estado, desde, hasta);
        Map<UUID, List<Linea>> porTraslado = lineas.findByTrasladoIdIn(encontrados.stream().map(t -> t.id).toList())
                .stream().collect(Collectors.groupingBy(l -> l.trasladoId));
        Map<UUID, ProductoInfo> productos = catalogo.productos(porTraslado.values().stream().flatMap(List::stream)
                .map(l -> l.productoId).collect(Collectors.toSet()));
        return encontrados.stream().map(t -> vista(t, porTraslado.getOrDefault(t.id, List.of()).stream()
                .sorted(java.util.Comparator.comparingInt(l -> l.orden)).toList(), productos)).toList();
    }

    @Transactional(readOnly = true)
    public TrasladoVista detalle(UUID trasladoId) {
        // Uno que no sale de las sedes del usuario ni va hacia ellas da 404, igual que uno inexistente (cambio
        // cuadrar-stock-al-revertir-y-mudar, D5).
        Traslado t = traslados.findById(trasladoId)
                .filter(x -> sedes.tieneAcceso(x.sedeOrigenId) || sedes.tieneAcceso(x.sedeDestinoId))
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Traslado no encontrado"));
        return vista(t);
    }

    @Transactional(readOnly = true)
    public List<SolicitudVista> solicitudes(String estado, UUID sedeId) {
        Optional<Set<UUID>> visibles = sedes.paraConsulta(sedeId);
        return solicitudes.buscar(visibles.isEmpty(), visibles.orElse(Set.of(SIN_SEDE)),
                estado == null || estado.isBlank() ? null : estado).stream().map(this::vista).toList();
    }

    /** Pérdidas de traslado (lo despachado que no llegó) por fecha de recepción y sedes. */
    @Transactional(readOnly = true)
    public List<Perdida> perdidas(LocalDate desde, LocalDate hasta, UUID sedeOrigenId, UUID sedeDestinoId) {
        LocalDate fin = hasta == null ? Fechas.hoy() : hasta;
        LocalDate inicio = desde == null ? fin.withDayOfMonth(1) : desde;
        if (inicio.isAfter(fin)) {
            throw ErrorNegocio.validacion("desde", "El rango de fechas no es válido");
        }
        if (sedeOrigenId != null) sedes.resolver(sedeOrigenId);
        if (sedeDestinoId != null) sedes.resolver(sedeDestinoId);
        List<Object[]> filas = lineas.diferencias(inicio, fin).stream()
                .filter(f -> {
                    Traslado t = (Traslado) f[0];
                    return (sedeOrigenId == null || sedeOrigenId.equals(t.sedeOrigenId))
                            && (sedeDestinoId == null || sedeDestinoId.equals(t.sedeDestinoId))
                            && (sedes.tieneAcceso(t.sedeOrigenId) || sedes.tieneAcceso(t.sedeDestinoId));
                }).toList();
        Map<UUID, ProductoInfo> productos = catalogo.productos(filas.stream().map(f -> ((Linea) f[1]).productoId)
                .collect(Collectors.toSet()));
        boolean conCosto = Costos.visibles();
        return filas.stream().map(f -> {
            Traslado t = (Traslado) f[0];
            Linea l = (Linea) f[1];
            BigDecimal cantidad = l.diferencia();
            return new Perdida(t.id, t.numero, t.fechaDespacho, t.fechaRecepcion, t.sedeOrigenId,
                    sedes.nombre(t.sedeOrigenId), t.sedeDestinoId, sedes.nombre(t.sedeDestinoId), l.productoId,
                    Optional.ofNullable(productos.get(l.productoId)).map(ProductoInfo::codigo).orElse(null), cantidad,
                    conCosto ? l.costoUnitario : null, conCosto ? alCosto(cantidad, l) : null,
                    l.motivoDiferencia);
        }).toList();
    }

    /** Lo que está en tránsito de un producto, por traslado. */
    @Transactional(readOnly = true)
    public List<Transito> enTransito(UUID productoId) {
        return lineas.enTransito(List.of(productoId)).stream().map(f -> {
            Traslado t = (Traslado) f[0];
            Linea l = (Linea) f[1];
            return new Transito(t.id, t.numero, t.sedeOrigenId, t.sedeDestinoId, sedes.nombre(t.sedeDestinoId),
                    l.cantidadEnviada);
        }).toList();
    }

    @Transactional(readOnly = true)
    public long pendientesDeSede(UUID sedeId) {
        return traslados.pendientesDeSede(sedeId);
    }

    // ---------- Comunes ----------

    private Map<UUID, ProductoInfo> validarLineas(List<LineaPedido> pedidas, boolean exigirActivo) {
        if (pedidas == null || pedidas.isEmpty()) {
            throw ErrorNegocio.validacion("lineas", "Indique al menos una línea");
        }
        if (pedidas.size() > MAX_LINEAS) {
            throw ErrorNegocio.validacion("lineas", "Máximo " + MAX_LINEAS + " líneas");
        }
        Map<UUID, ProductoInfo> productos = catalogo.productos(pedidas.stream().map(LineaPedido::productoId)
                .filter(Objects::nonNull).collect(Collectors.toSet()));
        List<Map<String, Object>> errores = new ArrayList<>();
        for (int i = 0; i < pedidas.size(); i++) {
            LineaPedido l = pedidas.get(i);
            ProductoInfo p = l.productoId() == null ? null : productos.get(l.productoId());
            if (p == null) {
                errores.add(error(i + 1, "productoId", "Producto no encontrado"));
            } else if (exigirActivo && !p.activo()) {
                errores.add(error(i + 1, "productoId", "El producto " + p.codigo() + " está inactivo"));
            }
            if (l.cantidad() == null || l.cantidad().signum() <= 0) {
                errores.add(error(i + 1, "cantidad", "La cantidad debe ser mayor que cero"));
            } else if (DecimalesInventario.sobran(l.cantidad(), DecimalesInventario.CANTIDAD)) {
                errores.add(error(i + 1, "cantidad", DecimalesInventario.maximo(DecimalesInventario.CANTIDAD)));
            }
        }
        if (!errores.isEmpty()) {
            throw ErrorNegocio.validacion("lineas", errores.size() + " línea(s) con errores").con("errores", errores);
        }
        return productos;
    }

    private static Map<String, Object> error(int linea, String campo, String mensaje) {
        return Map.of("linea", linea, "campo", campo, "mensaje", mensaje);
    }

    private static LocalDate fecha(LocalDate fecha) {
        LocalDate f = fecha == null ? Fechas.hoy() : fecha;
        if (f.isAfter(Fechas.hoy())) {
            throw ErrorNegocio.validacion("fecha", "La fecha no puede ser futura");
        }
        return f;
    }

    private static String texto(String valor, int max, String campo) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        String t = valor.strip();
        if (t.length() > max) {
            throw ErrorNegocio.validacion(campo, "Máximo " + max + " caracteres");
        }
        return t;
    }

    private static BigDecimal alCosto(BigDecimal cantidad, Linea l) {
        return cantidad.multiply(l.costoUnitario).setScale(2, java.math.RoundingMode.HALF_UP);
    }

    private TrasladoVista vista(Traslado t) {
        List<Linea> propias = lineas.findByTrasladoIdOrderByOrdenAsc(t.id);
        return vista(t, propias, catalogo.productos(propias.stream().map(l -> l.productoId).toList()));
    }

    private TrasladoVista vista(Traslado t, List<Linea> propias, Map<UUID, ProductoInfo> productos) {
        boolean conCosto = Costos.visibles();
        List<LineaVista> ls = propias.stream().map(l -> {
            ProductoInfo p = productos.get(l.productoId);
            BigDecimal dif = l.diferencia();
            return new LineaVista(l.id, l.productoId, p == null ? null : p.codigo(), p == null ? null : p.nombre(),
                    l.cantidadEnviada, l.cantidadRecibida, dif, conCosto ? l.costoUnitario : null,
                    conCosto ? alCosto(dif, l) : null, l.motivoDiferencia);
        }).toList();
        return new TrasladoVista(t.id, t.numero, t.estado, t.sedeOrigenId, sedes.nombre(t.sedeOrigenId),
                t.almacenOrigenId, t.sedeDestinoId, sedes.nombre(t.sedeDestinoId), t.almacenDestinoId, t.observacion,
                t.motivoAnulacion, t.solicitudId, t.fechaDespacho, t.despachadoPor, t.despachadoEn, t.fechaRecepcion,
                t.recibidoPor, t.recibidoEn, t.anuladoPor, t.anuladoEn, ls);
    }

    private SolicitudVista vista(Solicitud s) {
        List<SolicitudLinea> propias = lineasSolicitud.findBySolicitudIdOrderByOrdenAsc(s.id);
        Map<UUID, ProductoInfo> productos = catalogo.productos(propias.stream().map(l -> l.productoId).toList());
        return new SolicitudVista(s.id, s.estado, s.sedeSolicitanteId, sedes.nombre(s.sedeSolicitanteId),
                s.sedeOrigenId, sedes.nombre(s.sedeOrigenId), s.observacion, s.motivoRechazo, s.trasladoId,
                s.creadoPor, s.creadoEn, s.resueltoPor, s.resueltoEn, propias.stream().map(l -> {
                    ProductoInfo p = productos.get(l.productoId);
                    return new SolicitudLineaVista(l.productoId, p == null ? null : p.codigo(),
                            p == null ? null : p.nombre(), l.cantidad);
                }).toList());
    }
}
