package pe.gestion.tiendaweb.servicio;

import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Ticker;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import pe.gestion.compartido.api.CobrosEnLinea;
import pe.gestion.compartido.api.Parametros;
import pe.gestion.compartido.api.PromocionesVenta;
import pe.gestion.compartido.contexto.ContextoEmpresa;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.inventario.InventarioApi;
import pe.gestion.inventario.InventarioApi.LineaSalida;
import pe.gestion.tiendaweb.datos.Pedidos;
import pe.gestion.tiendaweb.datos.Pedidos.Estado;
import pe.gestion.tiendaweb.datos.Pedidos.Linea;
import pe.gestion.tiendaweb.datos.Pedidos.PedidoWeb;
import pe.gestion.tiendaweb.datos.RepositoriosTienda.LineaRepositorio;
import pe.gestion.tiendaweb.datos.RepositoriosTienda.PedidoRepositorio;
import pe.gestion.tiendaweb.datos.RepositoriosTienda.TelefonoBloqueadoRepositorio;
import pe.gestion.tiendaweb.datos.Tienda;
import pe.gestion.tiendaweb.datos.Tienda.TiendaWeb;
import pe.gestion.tiendaweb.proteccion.Huellas;
import pe.gestion.tiendaweb.proteccion.LimitadorPublico;
import pe.gestion.tiendaweb.proteccion.Rechazos;
import pe.gestion.compartido.api.VerificadorCaptcha;
import pe.gestion.tiendaweb.servicio.CalculoServicio.Calculo;
import pe.gestion.tiendaweb.servicio.CalculoServicio.Entrega;
import pe.gestion.tiendaweb.servicio.CalculoServicio.FormaEntrega;
import pe.gestion.tiendaweb.servicio.CalculoServicio.LineaCalculada;
import pe.gestion.tiendaweb.servicio.CalculoServicio.LineaEntrada;
import pe.gestion.tiendaweb.servicio.Ciclo.PedidoPublico;

/**
 * Parte pública de los pedidos: cálculo del carrito, registro con sus controles antiabuso, seguimiento y cancelación
 * por el cliente. Los controles del registro van de lo más barato a lo más caro (D8). La repetición con la misma
 * clave de idempotencia se resuelve antes de los topes, para que un doble clic no choque con ellos.
 */
@Service
public class PedidosPublicosServicio {

    private static final Pattern TELEFONO = ConfiguracionServicio.WHATSAPP;
    private static final int MAX_LINEAS_MENSAJE = 20;
    static final String CAPTCHA_OBLIGATORIO = "CAPTCHA_OBLIGATORIO";
    /** Espera mínima entre dos consultas a la pasarela por el retorno del cliente, por cobro. */
    static final Duration ESPERA_PASARELA = Duration.ofSeconds(30);

    public record Registro(String canal, List<LineaEntrada> lineas, Entrega entrega, String direccion,
                           String referencia, String medioPago, String nombre, String telefono, String nota,
                           String cupon, BigDecimal totalVisto, String captcha, String sitioWeb) {}

    /** Pago en línea del pedido: la dirección de la pasarela a la que va el cliente y hasta cuándo puede pagar. */
    public record PagoRespuesta(String urlPago, OffsetDateTime venceEn, boolean prueba) {}

    public record Respuesta(String numero, String codigo, String seguimiento, String enlaceWhatsapp,
                            String enlaceConsulta, PedidoPublico pedido, PagoRespuesta pago) {}

    /** Evento para avisar a la tienda después del commit. */
    public record PedidoRegistrado(UUID empresaId, UUID pedidoId) {}

    @PersistenceContext
    private EntityManager em;

    private final ObjectProvider<PromocionesVenta> promociones;
    private final CalculoServicio calculo;
    private final Vitrina vitrina;
    private final PedidoRepositorio pedidos;
    private final LineaRepositorio lineas;
    private final TelefonoBloqueadoRepositorio bloqueados;
    private final InventarioApi inventario;
    private final Ciclo ciclo;
    private final LimitadorPublico limitador;
    private final VerificadorCaptcha captcha;
    private final Rechazos rechazos;
    private final Huellas huellas;
    private final Parametros parametros;
    private final ApplicationEventPublisher eventos;
    private final ObjectMapper mapper;
    private final TransactionTemplate tx;
    private final PagosTienda pagos;
    private final PagosPedidos pagosPedidos;
    private final String urlPublica;
    private final Cache<UUID, Semaphore> semaforos = Caffeine.newBuilder()
            .expireAfterAccess(Duration.ofHours(1)).maximumSize(50_000).build();
    /** Reloj de la espera del retorno del pago. Las pruebas lo reemplazan para simular el paso del tiempo. */
    private volatile Ticker reloj = Ticker.systemTicker();
    /**
     * Cobros consultados a la pasarela por el retorno del cliente en los últimos 30 segundos. Solo la primera
     * solicitud de la ventana gana el {@code putIfAbsent} y consulta; las demás responden el estado que ya se conoce.
     */
    private final Cache<UUID, Boolean> consultasPasarela = Caffeine.newBuilder()
            .expireAfterWrite(ESPERA_PASARELA).ticker(() -> reloj.read()).maximumSize(100_000).build();

    PedidosPublicosServicio(CalculoServicio calculo, Vitrina vitrina, PedidoRepositorio pedidos, LineaRepositorio lineas,
                    TelefonoBloqueadoRepositorio bloqueados, InventarioApi inventario, Ciclo ciclo,
                    LimitadorPublico limitador, VerificadorCaptcha captcha, Rechazos rechazos, Huellas huellas,
                    Parametros parametros, ApplicationEventPublisher eventos, ObjectMapper mapper,
                    PlatformTransactionManager transacciones, ObjectProvider<PromocionesVenta> promociones,
                    PagosTienda pagos, PagosPedidos pagosPedidos,
                    @Value("${app.tienda-web.url-publica:}") String urlPublica) {
        this.pagos = pagos;
        this.pagosPedidos = pagosPedidos;
        this.promociones = promociones;
        this.calculo = calculo;
        this.vitrina = vitrina;
        this.pedidos = pedidos;
        this.lineas = lineas;
        this.bloqueados = bloqueados;
        this.inventario = inventario;
        this.ciclo = ciclo;
        this.limitador = limitador;
        this.captcha = captcha;
        this.rechazos = rechazos;
        this.huellas = huellas;
        this.parametros = parametros;
        this.eventos = eventos;
        this.mapper = mapper;
        this.tx = new TransactionTemplate(transacciones);
        this.urlPublica = urlPublica == null ? "" : urlPublica.replaceAll("/+$", "");
    }

    // ---------- Carrito ----------

    /** {@code canal}: WHATSAPP o WEB; sin canal (o uno no habilitado), el primero habilitado en la tienda. */
    public record Carrito(List<LineaEntrada> lineas, Entrega entrega, String cupon, String canal) {

        public Carrito(List<LineaEntrada> lineas, Entrega entrega, String cupon) {
            this(lineas, entrega, cupon, null);
        }
    }

    @Transactional(readOnly = true)
    public Calculo calcularCarrito(Carrito c) {
        TiendaWeb t = calculo.tienda();
        List<FormaEntrega> formas = calculo.formas();
        FormaEntrega forma = c.entrega() == null || c.entrega().tipo() == null ? null
                : CalculoServicio.forma(c.entrega(), formas);
        return calculo.calcular(t, vitrina.contenido(), c.lineas(), forma, formas, c.cupon(), OffsetDateTime.now(),
                c.canal());
    }

    // ---------- Registro ----------

    private ErrorNegocio rechazar(String motivo, String telefono, ErrorNegocio error) {
        rechazos.registrar(motivo, telefono);
        return error;
    }

    private static String texto(String s, int min, int max, String campo, boolean obligatorio) {
        String t = s == null ? null : s.trim();
        if (t == null || t.isEmpty()) {
            if (obligatorio) throw ErrorNegocio.validacion(campo, "Es obligatorio");
            return null;
        }
        if (t.length() < min || t.length() > max) {
            throw ErrorNegocio.validacion(campo, "Debe tener de " + min + " a " + max + " caracteres");
        }
        return t;
    }

    /**
     * El nombre y la dirección van en avisos de WhatsApp y comprobantes: una sola línea, sin caracteres de control, sin
     * separadores de línea o de párrafo Unicode y sin controles de dirección del texto.
     */
    private static void unaLinea(String s, String campo) {
        if (s != null && s.codePoints().anyMatch(PedidosPublicosServicio::rompeLinea)) {
            throw ErrorNegocio.validacion(campo, "Escriba el dato en una sola línea, sin saltos de línea ni tabulaciones");
        }
    }

    private static boolean rompeLinea(int c) {
        int tipo = Character.getType(c);
        return Character.isISOControl(c) || tipo == Character.LINE_SEPARATOR || tipo == Character.PARAGRAPH_SEPARATOR
                || (c >= 0x202A && c <= 0x202E) || (c >= 0x2066 && c <= 0x2069);
    }

    private String huellaContenido(Registro r) {
        try {
            Registro sinCaptcha = new Registro(r.canal(), r.lineas(), r.entrega(), r.direccion(), r.referencia(),
                    r.medioPago(), r.nombre(), r.telefono(), r.nota(), r.cupon(), r.totalVisto(), null, null);
            return Huellas.hash(mapper.writeValueAsString(sinCaptcha));
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    public Respuesta registrar(Registro r, String clave, String ip) {
        UUID empresa = ContextoEmpresa.requerida();
        try {
            limitador.pedido(empresa, ip);
        } catch (ErrorNegocio e) {
            throw rechazar("LIMITE_IP", r.telefono(), e);
        }
        if (r.sitioWeb() != null && !r.sitioWeb().isBlank()) {
            throw rechazar("CAMPO_TRAMPA", r.telefono(),
                    new ErrorNegocio(HttpStatus.BAD_REQUEST, "SOLICITUD_INVALIDA", "La solicitud no es válida"));
        }
        TiendaWeb t = calculo.tienda();
        // Formato
        if (r.canal() == null || !Tienda.WHATSAPP.equals(r.canal()) && !Tienda.WEB.equals(r.canal())) {
            throw ErrorNegocio.validacion("canal", "El canal es WHATSAPP o WEB");
        }
        unaLinea(texto(r.nombre(), 2, 80, "nombre", true), "nombre");
        if (r.telefono() == null || !TELEFONO.matcher(r.telefono().trim()).matches()) {
            throw ErrorNegocio.validacion("telefono", "El teléfono es +51 seguido de 9 dígitos que empieza con 9");
        }
        texto(r.nota(), 1, 300, "nota", false);
        if (r.entrega() == null || !ConfiguracionServicio.esEntrega(r.entrega().tipo())) {
            throw ErrorNegocio.validacion("entrega", "La forma de entrega es RECOJO o DELIVERY");
        }
        if (Pedidos.DELIVERY.equals(r.entrega().tipo())) {
            unaLinea(texto(r.direccion(), 5, 200, "direccion", true), "direccion");
            unaLinea(texto(r.referencia(), 1, 200, "referencia", false), "referencia");
        }
        if (r.medioPago() == null || r.medioPago().isBlank()) {
            throw ErrorNegocio.validacion("medioPago", "Indica el medio de pago");
        }
        if (r.totalVisto() == null) throw ErrorNegocio.validacion("totalVisto", "Indica el total que viste");
        if (clave == null || clave.isBlank() || clave.length() > 100) {
            throw ErrorNegocio.validacion("Idempotency-Key", "La cabecera Idempotency-Key es obligatoria (hasta 100 caracteres)");
        }
        String telefono = r.telefono().trim();
        String contenido = huellaContenido(r);

        // Idempotencia: la misma clave devuelve el mismo pedido
        Optional<PedidoWeb> previo = pedidos.findByIdempotencia(clave);
        if (previo.isPresent()) {
            PedidoWeb p = previo.get();
            if (!contenido.equals(p.contenidoHash) || p.registradoEn.isBefore(OffsetDateTime.now().minusHours(24))) {
                throw new ErrorNegocio(HttpStatus.CONFLICT, "CLAVE_REUTILIZADA",
                        "La clave de idempotencia ya se usó con otro pedido");
            }
            return tx.execute(s -> respuesta(t, pedidos.findById(p.id).orElseThrow()));
        }

        if (bloqueados.existsById(telefono)) {
            throw rechazar("TELEFONO_BLOQUEADO", telefono, ErrorNegocio.accesoDenegado("TELEFONO_BLOQUEADO",
                    "Este teléfono no puede registrar pedidos en la tienda"));
        }
        OffsetDateTime inicioDia = Fechas.hoy().atStartOfDay(Fechas.ZONA).toOffsetDateTime();
        if (pedidos.countByClienteTelefonoAndRegistradoEnAfter(telefono, inicioDia) >= t.pedidosTelefonoDia) {
            throw rechazar("LIMITE_TELEFONO", telefono, new ErrorNegocio(HttpStatus.TOO_MANY_REQUESTS,
                    "DEMASIADAS_SOLICITUDES", "Este teléfono ya hizo el máximo de pedidos del día en la tienda")
                    .con(ErrorNegocio.REINTENTAR_EN, 3600));
        }
        if (pedidos.countByClienteTelefonoAndEstado(telefono, Estado.PENDIENTE.name()) >= t.pendientesTelefono) {
            throw rechazar("PEDIDOS_PENDIENTES", telefono, new ErrorNegocio(HttpStatus.CONFLICT, "PEDIDOS_PENDIENTES",
                    "Tienes pedidos sin atender; espera a que la tienda los atienda antes de hacer otro"));
        }
        if (pedidos.countByEstado(Estado.PENDIENTE.name()) >= t.maxPendientes) {
            throw rechazar("TIENDA_SATURADA", telefono, saturada());
        }
        switch (captcha.verificar(r.captcha(), ip)) {
            case VALIDO -> { }
            case INVALIDO -> throw rechazar("CAPTCHA_INVALIDO", telefono, new ErrorNegocio(HttpStatus.BAD_REQUEST,
                    "CAPTCHA_INVALIDO", "La verificación de seguridad no es válida; vuelve a intentarlo"));
            case NO_DISPONIBLE -> throw rechazar("CAPTCHA_NO_DISPONIBLE", telefono,
                    ErrorNegocio.noDisponible("CAPTCHA_NO_DISPONIBLE",
                            "No se pudo verificar la seguridad del pedido; intenta en unos minutos"));
            case NO_CONFIGURADO -> {
                if (parametros.booleano(CAPTCHA_OBLIGATORIO, null, true)) {
                    throw ErrorNegocio.noDisponible("CAPTCHA_NO_CONFIGURADO",
                            "La plataforma no tiene configurada la verificación de seguridad");
                }
            }
        }
        Semaphore semaforo = semaforos.get(empresa, k -> new Semaphore(4));
        boolean tomado;
        try {
            tomado = semaforo.tryAcquire(2, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            tomado = false;
        }
        if (!tomado) throw rechazar("TIENDA_SATURADA", telefono, saturada());
        try {
            return tx.execute(s -> guardar(t, r, telefono, clave, contenido, ip, empresa));
        } catch (org.springframework.dao.DataIntegrityViolationException e) {
            // Otra solicitud con la misma clave ganó la carrera.
            throw new ErrorNegocio(HttpStatus.CONFLICT, "CLAVE_REUTILIZADA", "El pedido ya se está registrando");
        } finally {
            semaforo.release();
        }
    }

    private static ErrorNegocio saturada() {
        return ErrorNegocio.noDisponible("TIENDA_SATURADA",
                "La tienda está recibiendo muchos pedidos; intenta de nuevo en unos minutos")
                .con(ErrorNegocio.REINTENTAR_EN, 120);
    }

    private long siguienteNumero() {
        Object v = em.createNativeQuery("UPDATE pedido_web_correlativo SET ultimo = ultimo + 1 WHERE id = 1 RETURNING ultimo")
                .getSingleResult();
        return ((Number) v).longValue();
    }

    private Respuesta guardar(TiendaWeb t, Registro r, String telefono, String clave, String contenido, String ip,
                              UUID empresa) {
        if (!ConfiguracionServicio.esCanal(t, r.canal())) {
            throw ErrorNegocio.regla("CANAL_NO_HABILITADO", "La tienda no recibe pedidos por " + r.canal());
        }
        boolean enLinea = PagosTienda.PAGO_EN_LINEA.equals(r.medioPago());
        if (enLinea) {
            if (!Tienda.WEB.equals(r.canal())) {
                throw ErrorNegocio.regla("PAGO_EN_LINEA_SOLO_WEB", "El pago en línea es solo para los pedidos por la página");
            }
            if (pagos.disponibilidad(t).isEmpty()) {
                throw ErrorNegocio.regla("PAGO_EN_LINEA_NO_DISPONIBLE", "La tienda no tiene el pago en línea disponible");
            }
        } else if (!t.mediosPago.contains(r.medioPago())) {
            throw ErrorNegocio.validacion("medioPago", "La tienda no acepta el medio " + r.medioPago());
        }
        List<FormaEntrega> formas = calculo.formas();
        FormaEntrega forma = CalculoServicio.forma(r.entrega(), formas);
        OffsetDateTime ahora = OffsetDateTime.now();
        Calculo c = calculo.calcular(t, vitrina.contenido(), r.lineas(), forma, formas, r.cupon(), ahora, r.canal());

        List<LineaCalculada> invalidas = c.lineas().stream().filter(l -> !l.valida()).toList();
        if (!invalidas.isEmpty()) {
            throw ErrorNegocio.regla("PRODUCTO_NO_DISPONIBLE", "Hay productos que la tienda ya no ofrece")
                    .con("lineas", invalidas);
        }
        if (c.lineas().stream().anyMatch(l -> "CANTIDAD_MAXIMA".equals(l.advertencia()))) {
            throw ErrorNegocio.regla("CANTIDAD_MAXIMA", "Puedes pedir hasta " + t.cantidadMaxima + " de cada producto")
                    .con("maximo", t.cantidadMaxima);
        }
        // El cupón que no aplica cambia el total: se informa el motivo concreto antes que el total distinto.
        if (c.cupon() != null && !c.cupon().aplicado()) {
            throw ErrorNegocio.regla("CUPON_NO_VALIDO", "El cupón " + c.cupon().codigo() + " no es válido: "
                    + c.cupon().motivo()).con("cupon", c.cupon().codigo()).con("motivo", c.cupon().motivo());
        }
        if (c.total().compareTo(r.totalVisto().setScale(2, java.math.RoundingMode.HALF_UP)) != 0) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "PRECIOS_CAMBIARON",
                    "Los precios cambiaron: el total ahora es " + c.total().toPlainString()).con("calculo", c);
        }
        List<LineaCalculada> sinStock = c.lineas().stream().filter(l -> "SIN_STOCK".equals(l.advertencia())).toList();
        if (!sinStock.isEmpty()) {
            throw ErrorNegocio.regla("SIN_STOCK", "No hay stock suficiente de algunos productos").con("lineas", sinStock);
        }
        if (!c.minimoAlcanzado()) {
            throw ErrorNegocio.regla("PEDIDO_MINIMO", "El pedido mínimo de la zona no se alcanza; faltan "
                    + c.faltaMinimo().toPlainString()).con("falta", c.faltaMinimo());
        }

        PedidoWeb p = new PedidoWeb();
        p.numero = siguienteNumero();
        p.canal = r.canal();
        p.codigoHash = Huellas.hash(huellas.codigo(p.id));
        p.modoReserva = t.modoReserva;
        p.clienteNombre = r.nombre().trim();
        p.clienteTelefono = telefono;
        p.entregaTipo = forma.tipo();
        p.sedeId = forma.sedeId();
        p.almacenId = forma.almacenId();
        p.zonaId = forma.zonaId();
        p.zonaNombre = forma.zona();
        if (Pedidos.DELIVERY.equals(forma.tipo())) {
            p.direccion = r.direccion().trim();
            p.referencia = r.referencia() == null || r.referencia().isBlank() ? null : r.referencia().trim();
        }
        p.medioPago = r.medioPago();
        if (enLinea) {
            p.pagoEnLinea = true;
            p.estado = Estado.ESPERANDO_PAGO.name();
        }
        p.nota = r.nota() == null || r.nota().isBlank() ? null : r.nota().trim();
        p.subtotal = c.subtotal();
        p.descuento = c.descuento();
        if (c.cupon() != null) {
            p.cuponId = c.cupon().cuponId();
            p.cupon = c.cupon().codigo();
            p.descuentoCupon = c.descuentoCupon();
        }
        p.costoEnvio = c.costoEnvio();
        p.total = c.total();
        p.idempotencia = clave;
        p.contenidoHash = contenido;
        p.ipHash = huellas.ip(ip);
        p.registradoEn = ahora;
        // El id viene asignado: save hace merge y devuelve la instancia administrada, que es la que se sigue cambiando.
        p = pedidos.saveAndFlush(p);
        int orden = 0;
        List<LineaSalida> salida = new ArrayList<>();
        for (LineaCalculada lc : c.lineas()) {
            Linea l = new Linea();
            l.pedidoId = p.id;
            l.orden = ++orden;
            l.productoId = lc.productoId();
            l.codigo = lc.codigo();
            l.nombre = lc.nombre();
            l.cantidad = lc.cantidad();
            l.precioBase = lc.precioBase();
            l.precioUnitario = lc.precioUnitario();
            l.descuento = lc.descuento();
            l.subtotal = lc.subtotal();
            l.origen = lc.origen();
            l.promocionId = lc.promocionId();
            l.promocion = lc.promocion();
            lineas.save(l);
            salida.add(new LineaSalida(l.productoId, l.cantidad));
        }
        // El pedido consume el cupo de sus ofertas con el precio que guardó; si otro se adelantó, cambió el precio.
        PromocionesVenta motor = promociones.getIfAvailable();
        if (motor != null && motor.disponible()
                && !motor.consumirCupo(Ciclo.referencia(p), PromocionesVenta.CUPO_PEDIDO, Ciclo.resultado(c.lineas()))) {
            Calculo nuevo = calculo.calcular(t, vitrina.contenido(), r.lineas(), forma, formas, r.cupon(), ahora,
                    r.canal());
            throw new ErrorNegocio(HttpStatus.CONFLICT, "PRECIOS_CAMBIARON",
                    "Los precios cambiaron: el total ahora es " + nuevo.total().toPlainString()).con("calculo", nuevo);
        }
        ciclo.evento(p, Ciclo.EV_REGISTRADO, "Pedido " + p.numeroTexto() + " por " + p.canal);
        if (enLinea) {
            // La reserva vence con el cobro, sea cual sea el modo de reserva; el cupón se aparta como al confirmar.
            // Si la pasarela no responde, todo se revierte (503 PASARELA_NO_DISPONIBLE).
            p.reservaVenceEn = ahora.plusMinutes(t.minutosPago);
            inventario.reservar(Ciclo.referencia(p), p.almacenId, salida, p.reservaVenceEn);
            p.conReserva = true;
            if (p.cuponId != null && motor != null && motor.disponible()) {
                motor.reservarUso(Ciclo.referencia(p), new PromocionesVenta.CuponResultado(p.cuponId, p.cupon, true,
                        null, null, p.descuentoCupon), p.sedeId, ahora);
                p.cuponReservado = true;
            }
            String descripcion = "Pedido " + p.numeroTexto() + (t.nombre == null ? "" : " de " + t.nombre);
            p.cobroId = pagos.cobros().crearCobro(Ciclo.referencia(p), descripcion, p.total, p.reservaVenceEn,
                    retornoPago(t, p.numeroTexto(), huellas.codigo(p.id))).cobroId();
            return respuesta(t, p);
        }
        if (Tienda.AL_PEDIR.equals(t.modoReserva)) {
            p.reservaVenceEn = ahora.plusHours(t.horasConfirmar);
            inventario.reservar(Ciclo.referencia(p), p.almacenId, salida, p.reservaVenceEn);
            p.conReserva = true;
        }
        eventos.publishEvent(new PedidoRegistrado(empresa, p.id));
        return respuesta(t, p);
    }

    private String seguimiento(TiendaWeb t, String numero, String codigo) {
        String base = urlPublica.isEmpty() ? "/api/v1/publico/tiendas" : urlPublica;
        return base + "/" + t.slug + "/pedidos/" + numero + "?codigo=" + codigo;
    }

    /** Dirección a la que la pasarela devuelve al cliente después de pagar. */
    private String retornoPago(TiendaWeb t, String numero, String codigo) {
        String base = urlPublica.isEmpty() ? "/api/v1/publico/tiendas" : urlPublica;
        return base + "/" + t.slug + "/pedidos/" + numero + "/pago?codigo=" + codigo;
    }

    private static String soles(BigDecimal v) {
        return "S/ " + v.setScale(2, java.math.RoundingMode.HALF_UP).toPlainString();
    }

    static String waMe(String whatsapp, String texto) {
        return "https://wa.me/" + whatsapp.replace("+", "") + "?text="
                + URLEncoder.encode(texto, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private Respuesta respuesta(TiendaWeb t, PedidoWeb p) {
        String codigo = huellas.codigo(p.id);
        String numero = p.numeroTexto();
        String url = seguimiento(t, numero, codigo);
        PedidoPublico pub = ciclo.publico(p);
        String enlace = null;
        String consulta = null;
        if (t.whatsapp != null && Tienda.WHATSAPP.equals(p.canal)) {
            StringBuilder m = new StringBuilder("Hola, quiero hacer el pedido ").append(numero).append('\n')
                    .append("Cliente: ").append(p.clienteNombre).append('\n');
            List<Ciclo.LineaPublica> ls = pub.lineas();
            for (int i = 0; i < Math.min(MAX_LINEAS_MENSAJE, ls.size()); i++) {
                Ciclo.LineaPublica l = ls.get(i);
                m.append(l.cantidad().toPlainString()).append(" x ").append(l.nombre()).append(" = ")
                        .append(soles(l.subtotal())).append('\n');
            }
            if (ls.size() > MAX_LINEAS_MENSAJE) {
                m.append("y ").append(ls.size() - MAX_LINEAS_MENSAJE).append(" productos más\n");
            }
            if (p.descuentoCupon.signum() > 0) m.append("Cupón ").append(p.cupon).append(": -")
                    .append(soles(p.descuentoCupon)).append('\n');
            if (p.costoEnvio.signum() > 0) m.append("Envío: ").append(soles(p.costoEnvio)).append('\n');
            m.append("Total: ").append(soles(p.total)).append('\n');
            m.append("Entrega: ").append(Pedidos.RECOJO.equals(p.entregaTipo) ? "Recojo en " + pub.sede()
                    : "Delivery a " + p.zonaNombre + ", " + p.direccion).append('\n');
            m.append("Pago: ").append(pub.medioPago()).append('\n');
            if (p.nota != null) m.append("Nota: ").append(p.nota).append('\n');
            m.append("Seguimiento: ").append(url);
            enlace = waMe(t.whatsapp, m.toString());
        } else if (t.whatsapp != null) {
            consulta = waMe(t.whatsapp, "Hola, tengo una consulta sobre mi pedido " + numero);
        }
        PagoRespuesta pago = !p.pagoEnLinea ? null : pagos.opcional()
                .flatMap(c -> c.cobro(Ciclo.referencia(p)))
                .map(c -> new PagoRespuesta(c.urlPago(), c.venceEn(), c.prueba())).orElse(null);
        return new Respuesta(numero, codigo, url, enlace, consulta, pub, pago);
    }

    // ---------- Seguimiento y cancelación por el cliente ----------

    private PedidoWeb verificado(String numero, String codigo, String ip, boolean bloquear) {
        // El intento se descuenta antes de comparar, para que las consultas en paralelo no pasen del límite, y se
        // devuelve si el código es correcto.
        limitador.intentoSeguimiento(ip);
        long n = Pedidos.numero(numero);
        Optional<PedidoWeb> p = n < 0 ? Optional.empty() : pedidos.findByNumero(n);
        boolean coincide = Huellas.coincide(codigo, p.map(x -> x.codigoHash).orElse(""));
        if (p.isEmpty() || !coincide) {
            throw ErrorNegocio.noEncontrado("Pedido no encontrado");
        }
        limitador.devolverIntento(ip);
        return bloquear ? ciclo.bloquear(p.get().id) : p.get();
    }

    @Transactional(readOnly = true)
    public PedidoPublico seguimiento(String numero, String codigo, String ip) {
        return ciclo.publico(verificado(numero, codigo, ip, false));
    }

    /**
     * Retorno del cliente desde la pasarela: consulta el cobro a la pasarela y aplica su estado antes de mostrar el
     * pedido. Sin transacción propia: el cobro y el pedido cambian en la transacción del cobro. Consulta a la pasarela
     * a lo sumo una vez cada 30 segundos por cobro; dentro de la espera responde el estado del cobro que ya se conoce.
     * El proceso periódico y las notificaciones no pasan por esta espera.
     */
    public PedidoPublico retornoPago(String numero, String codigo, String ip) {
        PedidoWeb p = verificado(numero, codigo, ip, false);
        if (!p.pagoEnLinea) {
            return tx.execute(s -> ciclo.publico(pedidos.findById(p.id).orElseThrow()));
        }
        String referencia = Ciclo.referencia(p);
        String estadoCobro = pagos.opcional()
                .flatMap(c -> consultarPasarela(p) ? c.actualizar(referencia) : c.cobro(referencia))
                .map(CobrosEnLinea.CobroInfo::estado).orElse(null);
        return tx.execute(s -> {
            PedidoWeb x = pedidos.findById(p.id).orElseThrow();
            // Respaldo: si el cobro ya estaba resuelto, el pedido toma su estado ahora.
            if (x.estado() == Estado.ESPERANDO_PAGO && (CobrosEnLinea.APROBADO.equals(estadoCobro)
                    || CobrosEnLinea.EXPIRADO.equals(estadoCobro))) {
                x = ciclo.bloquear(p.id);
                pagosPedidos.aplicar(x, estadoCobro, OffsetDateTime.now());
            }
            return ciclo.publico(x);
        });
    }

    /** Si toca consultar a la pasarela: true solo para la primera solicitud por cobro en cada ventana de 30 s. */
    private boolean consultarPasarela(PedidoWeb p) {
        UUID clave = p.cobroId != null ? p.cobroId : p.id;
        return consultasPasarela.asMap().putIfAbsent(clave, Boolean.TRUE) == null;
    }

    @Transactional
    public PedidoPublico cancelarPorCliente(String numero, String codigo, String ip) {
        PedidoWeb p = verificado(numero, codigo, ip, true);
        if (p.estado() != Estado.PENDIENTE) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "PEDIDO_NO_CANCELABLE",
                    "El pedido ya fue atendido por la tienda; comunícate con ella para cancelarlo");
        }
        ciclo.cancelar(p, "Cancelado por el cliente");
        return ciclo.publico(p);
    }
}
