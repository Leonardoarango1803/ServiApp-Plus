package pe.gestion.pagos.servicio;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;
import pe.gestion.compartido.api.AccesoModulo;
import pe.gestion.compartido.api.CobrosEnLinea;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.persistencia.EsperaBloqueos;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.pagos.datos.Pagos;
import pe.gestion.pagos.datos.Pagos.Cobro;
import pe.gestion.pagos.datos.Pagos.CobroEvento;
import pe.gestion.pagos.datos.Pagos.CuentaPasarela;
import pe.gestion.pagos.datos.RepositoriosPagos.CobroEventoRepositorio;
import pe.gestion.pagos.datos.RepositoriosPagos.CobroRepositorio;
import pe.gestion.pagos.datos.RepositoriosPagos.CuentaRepositorio;
import pe.gestion.pagos.pasarelas.PasarelaPago;
import pe.gestion.pagos.pasarelas.PasarelaPago.EstadoExterno;
import pe.gestion.pagos.pasarelas.PasarelaPago.PasarelaNoDisponible;

/**
 * Cobros en línea de la empresa actual. Crea el cobro en la cuenta activa y aplica los estados que informa la
 * pasarela, siempre consultándola: nunca confía en el contenido de una notificación. Cada cambio queda en el historial
 * con su origen y se publica como {@link CobroCambiado} dentro de la transacción que lo hace.
 */
@Service
public class CobrosServicio implements CobrosEnLinea {

    private static final Logger LOG = LoggerFactory.getLogger(CobrosServicio.class);

    public static final String CREACION = "CREACION";
    public static final String NOTIFICACION = "NOTIFICACION";
    public static final String CONSULTA = "CONSULTA";
    public static final String RETORNO = "RETORNO";
    public static final String PROCESO = "PROCESO";

    /** Cobros que la pasarela todavía puede resolver. */
    static final Set<String> ABIERTOS = Set.of(CREADO, PENDIENTE, RECHAZADO);

    private final CobroRepositorio cobros;
    private final CuentaRepositorio cuentas;
    private final CobroEventoRepositorio eventos;
    private final CuentasPasarelaServicio cuentasServicio;
    private final Credenciales credenciales;
    private final LlamadasPasarela llamadas;
    private final ApplicationEventPublisher publicador;
    private final AccesoModulo modulos;
    private final TransactionTemplate tx;
    private final ReembolsosServicio reembolsos;

    @PersistenceContext
    private EntityManager em;

    CobrosServicio(CobroRepositorio cobros, CuentaRepositorio cuentas, CobroEventoRepositorio eventos,
                   CuentasPasarelaServicio cuentasServicio, Credenciales credenciales, LlamadasPasarela llamadas,
                   ApplicationEventPublisher publicador, AccesoModulo modulos, PlatformTransactionManager tm,
                   ReembolsosServicio reembolsos) {
        this.reembolsos = reembolsos;
        this.cobros = cobros;
        this.cuentas = cuentas;
        this.eventos = eventos;
        this.cuentasServicio = cuentasServicio;
        this.credenciales = credenciales;
        this.llamadas = llamadas;
        this.publicador = publicador;
        this.modulos = modulos;
        // REQUIRES_NEW: se aplica también después del commit de otra transacción (notificaciones), cuando sus
        // recursos pueden seguir ligados al hilo. Quien escucha CobroCambiado lo hace dentro de esta transacción.
        this.tx = new TransactionTemplate(tm);
        this.tx.setPropagationBehavior(org.springframework.transaction.TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @Override
    public Disponibilidad disponibilidad() {
        if (!modulos.activo(Modulos.PAGOS_EN_LINEA)) {
            return Disponibilidad.no();
        }
        return cuentasServicio.paraCobrar()
                .map(c -> new Disponibilidad(true, Pagos.PRUEBA.equals(c.modo), c.pasarela))
                .orElse(Disponibilidad.no());
    }

    @Override
    @Transactional
    public CobroCreado crearCobro(String referencia, String descripcion, BigDecimal monto, OffsetDateTime venceEn,
                                  String urlRetorno) {
        if (monto == null || monto.signum() <= 0) {
            throw ErrorNegocio.validacion("monto", "El monto del cobro debe ser mayor que cero");
        }
        if (!modulos.activo(Modulos.PAGOS_EN_LINEA)) {
            throw noDisponible("Los pagos en línea no están habilitados");
        }
        CuentaPasarela cuenta = cuentasServicio.paraCobrar()
                .orElseThrow(() -> noDisponible("No hay una cuenta de pasarela activa"));
        if (cobros.findByPedidoRef(referencia).isPresent()) {
            throw ErrorNegocio.conflicto("Ya hay un cobro para " + referencia);
        }
        Map<String, String> cred = credenciales.descifrar(cuenta.credenciales);
        PasarelaPago impl = cuentasServicio.implementacion(cuenta.pasarela);
        Cobro c = new Cobro();
        c.pedidoRef = referencia;
        c.descripcion = descripcion;
        c.cuentaId = cuenta.id;
        c.pasarela = cuenta.pasarela;
        c.modo = cuenta.modo;
        c.monto = monto.setScale(2, java.math.RoundingMode.HALF_UP);
        c.neto = BigDecimal.ZERO;
        c.venceEn = venceEn;
        PasarelaPago.SolicitudCobro s = new PasarelaPago.SolicitudCobro(c.id, descripcion, c.monto, c.moneda, venceEn,
                cuenta.medios, cuentasServicio.urlNotificacion(cuenta), urlRetorno);
        PasarelaPago.CobroCreado creado;
        try {
            creado = llamadas.ejecutar(() -> impl.crearCobro(cred, s));
        } catch (PasarelaNoDisponible e) {
            throw LlamadasPasarela.noDisponible(e, cred);
        }
        c.estado = CREADO;
        c.idExterno = creado.idExterno();
        c.urlPago = creado.urlPago();
        cobros.save(c);
        eventos.save(new CobroEvento(c.id, CREACION, CREADO, null, c.idExterno, null));
        return new CobroCreado(c.id, c.urlPago, c.venceEn);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<CobroInfo> cobro(String referencia) {
        return cobros.findByPedidoRef(referencia).map(CobrosServicio::info);
    }

    @Override
    public Optional<CobroInfo> actualizar(String referencia) {
        Optional<UUID> id = tx.execute(s -> cobros.findByPedidoRef(referencia).map(c -> c.id));
        if (id == null || id.isEmpty()) {
            return Optional.empty();
        }
        return aplicar(id.get(), RETORNO, OffsetDateTime.now());
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Reembolsado iniciarReembolso(String referencia, BigDecimal monto, String motivo,
                                        String referenciaDevolucion) {
        UUID id = cobros.findByPedidoRef(referencia).map(c -> c.id)
                .orElseThrow(() -> ErrorNegocio.noEncontrado("No hay un cobro en línea para " + referencia));
        return reembolsos.iniciar(id, monto, motivo, referenciaDevolucion);
    }

    @Override
    @Transactional(propagation = Propagation.NEVER)
    public RespuestaReembolso pedirReembolso(UUID reembolsoId) {
        return reembolsos.pedir(reembolsoId);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Reembolsado cerrarReembolso(UUID reembolsoId, RespuestaReembolso respuesta) {
        return reembolsos.cerrar(reembolsoId, respuesta);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void exigirSinReembolsoPendiente(String referencia) {
        cobros.findByPedidoRef(referencia).ifPresent(c -> reembolsos.exigirSinPendienteBloqueando(c.id));
    }

    /**
     * Consulta el cobro a la pasarela y aplica su estado. Un aprobado con otro monto o moneda deja el cobro
     * {@code EN_REVISION}. Al vencer sin pago aprobado lo expira, pero solo si la pasarela respondió (o pasaron 24 horas
     * del vencimiento), para no expirar un pago aprobado sin notificar. Un estado que no cambia no deja rastro.
     */
    public Optional<CobroInfo> aplicar(UUID cobroId, String origen, OffsetDateTime ahora) {
        record Lectura(String estado, String pasarela, String idExterno, String credencialesCifradas) {}
        Lectura l = tx.execute(s -> cobros.findById(cobroId).map(c -> new Lectura(c.estado, c.pasarela, c.idExterno,
                cuentas.findById(c.cuentaId).map(x -> x.credenciales).orElse(null))).orElse(null));
        if (l == null) {
            return Optional.empty();
        }
        boolean consultable = ABIERTOS.contains(l.estado())
                || (EXPIRADO.equals(l.estado()) && !PROCESO.equals(origen));
        EstadoExterno externo = null;
        if (consultable && l.idExterno() != null && l.credencialesCifradas() != null && credenciales.configurado()) {
            Map<String, String> cred = credenciales.descifrar(l.credencialesCifradas());
            try {
                PasarelaPago impl = cuentasServicio.implementacion(l.pasarela());
                externo = llamadas.ejecutar(() -> impl.consultar(cred, l.idExterno()));
            } catch (PasarelaNoDisponible | ErrorNegocio e) {
                LOG.warn("No se pudo consultar el cobro {}: {}", cobroId, Credenciales.limpiar(e.getMessage(), cred));
            }
        }
        EstadoExterno ext = externo;
        return Optional.ofNullable(tx.execute(s -> transicion(cobroId, ext, origen, ahora)));
    }

    private CobroInfo transicion(UUID cobroId, EstadoExterno ext, String origen, OffsetDateTime ahora) {
        // Un pago aprobado después de vencer solo llega por notificación: cortarlo por esperar lo perdería. Lo demás se
        // vuelve a consultar, y sin límite detendría el proceso que atiende a todas las empresas.
        if (NOTIFICACION.equals(origen) && ext != null && APROBADO.equals(ext.estado())) {
            EsperaBloqueos.sinLimite(em);
        }
        Cobro c = em.find(Cobro.class, cobroId);
        if (c == null) {
            return null;
        }
        em.refresh(c, LockModeType.PESSIMISTIC_WRITE);
        String anterior = c.estado;
        String nuevo = null;
        String detalle = null;
        if (ext != null) {
            switch (ext.estado()) {
                case APROBADO -> {
                    if (ABIERTOS.contains(anterior) || EXPIRADO.equals(anterior)) {
                        boolean coincide = ext.monto() != null && ext.monto().compareTo(c.monto) == 0
                                && c.moneda.equals(ext.moneda());
                        if (coincide) {
                            nuevo = APROBADO;
                            c.comision = ext.comision();
                            c.medio = ext.medio();
                            c.aprobadoEn = ahora;
                            c.neto = c.monto.subtract(c.reembolsado);
                            detalle = EXPIRADO.equals(anterior) ? "Pago aprobado después del vencimiento" : null;
                        } else {
                            nuevo = EN_REVISION;
                            c.montoInformado = ext.monto();
                            c.monedaInformada = ext.moneda();
                            detalle = "La pasarela informó un pago aprobado de " + ext.moneda() + " "
                                    + (ext.monto() == null ? "?" : ext.monto().toPlainString()) + " para un cobro de "
                                    + c.moneda + " " + c.monto.toPlainString();
                        }
                    }
                }
                case PENDIENTE -> {
                    if (CREADO.equals(anterior) || RECHAZADO.equals(anterior)) nuevo = PENDIENTE;
                }
                case RECHAZADO -> {
                    if (CREADO.equals(anterior) || PENDIENTE.equals(anterior)) nuevo = RECHAZADO;
                }
                case EXPIRADO -> {
                    if (ABIERTOS.contains(anterior)) nuevo = EXPIRADO;
                }
                default -> { }
            }
        }
        String vigente = nuevo != null ? nuevo : anterior;
        boolean vencido = c.venceEn.isBefore(ahora);
        boolean sinRespuestaLarga = ext == null && c.venceEn.plusHours(24).isBefore(ahora);
        if (ABIERTOS.contains(vigente) && vencido && (ext != null || sinRespuestaLarga)) {
            nuevo = EXPIRADO;
            detalle = sinRespuestaLarga ? "Vencido sin respuesta de la pasarela" : "Vencido sin pago aprobado";
        }
        c.actualizadoEn = ahora;
        if (nuevo != null && !nuevo.equals(anterior)) {
            c.estado = nuevo;
            eventos.save(new CobroEvento(c.id, origen, nuevo, anterior, c.idExterno, detalle));
            publicador.publishEvent(new CobroCambiado(c.id, c.pedidoRef, nuevo, anterior));
        }
        cobros.save(c);
        return info(c);
    }

    static CobroInfo info(Cobro c) {
        return new CobroInfo(c.id, c.estado, c.monto, c.reembolsado, c.urlPago, c.venceEn, Pagos.PRUEBA.equals(c.modo));
    }

    static ErrorNegocio noDisponible(String mensaje) {
        return new ErrorNegocio(HttpStatus.SERVICE_UNAVAILABLE, "PASARELA_NO_DISPONIBLE", mensaje);
    }
}
