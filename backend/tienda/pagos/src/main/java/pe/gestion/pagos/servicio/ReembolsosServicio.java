package pe.gestion.pagos.servicio;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;
import pe.gestion.compartido.api.CatalogoPasarelas;
import pe.gestion.compartido.api.CobrosEnLinea;
import pe.gestion.compartido.api.CobrosEnLinea.CobroCambiado;
import pe.gestion.compartido.api.CobrosEnLinea.Reembolsado;
import pe.gestion.compartido.api.CobrosEnLinea.RespuestaReembolso;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.persistencia.EsperaBloqueos;
import pe.gestion.compartido.seguridad.UsuarioActual;
import pe.gestion.pagos.datos.Pagos.Cobro;
import pe.gestion.pagos.datos.Pagos.CobroEvento;
import pe.gestion.pagos.datos.Pagos.CuentaPasarela;
import pe.gestion.pagos.datos.Pagos.Reembolso;
import pe.gestion.pagos.datos.RepositoriosPagos.CobroEventoRepositorio;
import pe.gestion.pagos.datos.RepositoriosPagos.CuentaRepositorio;
import pe.gestion.pagos.datos.RepositoriosPagos.ReembolsoRepositorio;
import pe.gestion.pagos.pasarelas.PasarelaPago;
import pe.gestion.pagos.pasarelas.PasarelaPago.PasarelaNoDisponible;
import pe.gestion.pagos.pasarelas.PasarelaPago.ReembolsoExterno;
import pe.gestion.pagos.pasarelas.PasarelaPago.ResultadoReembolso;

/**
 * Reembolsos de cobros aprobados ({@code PAGOS_EN_LINEA:REEMBOLSAR}), totales o parciales, con motivo. Van por la
 * pasarela si los admite (y, si es parcial, si admite parciales); si no, se registran como reembolso manual con la
 * referencia de la devolución.
 *
 * <p>Por la pasarela son tres pasos, para no pedir dos veces la misma devolución: {@link #iniciar} lo anota
 * {@code PENDIENTE}, {@link #pedir} llama a la pasarela sin transacción y {@link #cerrar} guarda su respuesta. Sin
 * respuesta queda pendiente: {@link #revisarPendientes} pregunta qué pasó, sin volver a pedirlo, y a los
 * {@value #MINUTOS_A_MANO} minutos una persona puede cerrarlo con {@link #resolver}.
 */
@Service
public class ReembolsosServicio {

    private static final Logger LOG = LoggerFactory.getLogger(ReembolsosServicio.class);

    /** Desde cuándo se cierra a mano, se avisa, y se cree a la pasarela que dice no tener el reembolso. */
    static final int MINUTOS_A_MANO = 10;
    private static final int MAXIMO_SIN_RESPUESTA = 3;

    private final CuentaRepositorio cuentas;
    private final ReembolsoRepositorio reembolsos;
    private final CobroEventoRepositorio eventos;
    private final CuentasPasarelaServicio cuentasServicio;
    private final CatalogoPasarelas catalogo;
    private final Credenciales credenciales;
    private final LlamadasPasarela llamadas;
    private final ApplicationEventPublisher publicador;
    private final TransactionTemplate tx;

    @PersistenceContext
    private EntityManager em;

    ReembolsosServicio(CuentaRepositorio cuentas, ReembolsoRepositorio reembolsos, CobroEventoRepositorio eventos,
                       CuentasPasarelaServicio cuentasServicio, CatalogoPasarelas catalogo, Credenciales credenciales,
                       LlamadasPasarela llamadas, ApplicationEventPublisher publicador, PlatformTransactionManager tm) {
        this.cuentas = cuentas;
        this.reembolsos = reembolsos;
        this.eventos = eventos;
        this.cuentasServicio = cuentasServicio;
        this.catalogo = catalogo;
        this.credenciales = credenciales;
        this.llamadas = llamadas;
        this.publicador = publicador;
        this.tx = new TransactionTemplate(tm);
    }

    public Reembolsado reembolsar(UUID cobroId, BigDecimal monto, String motivo, String referenciaDevolucion) {
        Reembolsado inicio = tx.execute(s -> iniciar(cobroId, monto, motivo, referenciaDevolucion));
        if (!inicio.pendiente()) {
            return inicio;
        }
        RespuestaReembolso r = pedir(inicio.reembolsoId());
        return tx.execute(s -> cerrar(inicio.reembolsoId(), r));
    }

    // ---------- Los tres pasos ----------

    /**
     * Valida y anota el reembolso en la transacción de quien llama, con el cobro bloqueado. El manual queda hecho; el
     * de la pasarela, pendiente: hay que confirmar la transacción antes de {@link #pedir}.
     */
    Reembolsado iniciar(UUID cobroId, BigDecimal monto, String motivo, String referenciaDevolucion) {
        if (motivo == null || motivo.isBlank()) {
            throw ErrorNegocio.validacion("motivo", "Indique el motivo del reembolso");
        }
        if (motivo.length() > 200) {
            throw ErrorNegocio.validacion("motivo", "El motivo tiene a lo sumo 200 caracteres");
        }
        Cobro c = bloquear(cobroId);
        exigirSinPendiente(cobroId);
        BigDecimal m = validar(c, monto);
        // Bloqueada: que no se eliminen ni cambien sus credenciales mientras se anota.
        CuentaPasarela cuenta = cuentas.paraActualizar(c.cuentaId).orElse(null);
        PasarelaPago impl = cuentasServicio.implementacion(c.pasarela);
        boolean parcial = m.compareTo(c.monto) < 0;
        boolean admiteParcial = catalogo.pasarela(c.pasarela).map(CatalogoPasarelas.Pasarela::reembolsoParcial)
                .orElse(false);
        boolean porPasarela = impl.admiteReembolsos() && (!parcial || admiteParcial) && cuenta != null
                && cuenta.credenciales != null && credenciales.configurado();
        Reembolso r = new Reembolso();
        r.cobroId = c.id;
        r.monto = m;
        r.motivo = motivo.trim();
        r.usuarioId = UsuarioActual.id().orElse(null);
        r.resultado = Reembolso.PENDIENTE;
        if (porPasarela) {
            r.tipo = Reembolso.PASARELA;
            reembolsos.save(r);
            return new Reembolsado(r.id, r.tipo, m, c.estado, true);
        }
        if (referenciaDevolucion == null || referenciaDevolucion.isBlank()) {
            throw ErrorNegocio.validacion("referencia", "La pasarela no hace este reembolso: devuelva el dinero "
                    + "por otro medio e indique la referencia de la devolución");
        }
        r.tipo = Reembolso.MANUAL;
        return aprobar(c, r, referenciaDevolucion.trim());
    }

    /**
     * Pide a la pasarela un reembolso ya anotado, fuera de toda transacción. Si no responde, 409
     * {@code REEMBOLSO_PENDIENTE}: pudo haberlo hecho. Un rechazo queda guardado y responde 502.
     */
    RespuestaReembolso pedir(UUID reembolsoId) {
        Datos d = tx.execute(s -> datos(reembolsoId));
        ResultadoReembolso res;
        try {
            Map<String, String> cred = credenciales.descifrar(d.credencialesCifradas());
            PasarelaPago impl = cuentasServicio.implementacion(d.pasarela());
            res = llamadas.ejecutar(() -> impl.reembolsar(cred, d.idExterno(), d.monto(), reembolsoId.toString()));
        } catch (RuntimeException e) {
            LOG.warn("Reembolso {} sin respuesta de la pasarela: queda pendiente ({})", reembolsoId, motivo(e, d));
            throw pendiente(reembolsoId, "La pasarela todavía no confirma la devolución. No la pida otra vez: el "
                    + "sistema lo revisa cada minuto");
        }
        if (!res.exitoso()) {
            String error = limpiar(res.error(), d);
            tx.executeWithoutResult(s -> {
                EsperaBloqueos.sinLimite(em);
                Cobro c = bloquear(d.cobroId());
                rechazar(c, reembolso(reembolsoId), error, null);
            });
            throw new ErrorNegocio(HttpStatus.BAD_GATEWAY, "REEMBOLSO_RECHAZADO",
                    "La pasarela rechazó el reembolso: " + error);
        }
        return new RespuestaReembolso(res.referencia());
    }

    /**
     * Guarda en la transacción de quien llama que la pasarela devolvió el dinero, sin límite de espera. Si otro lo
     * cerró antes, devuelve cómo quedó. Si no se llega a guardar, sigue pendiente y se resuelve preguntando.
     */
    Reembolsado cerrar(UUID reembolsoId, RespuestaReembolso respuesta) {
        EsperaBloqueos.sinLimite(em);
        return confirmar(reembolsoId, respuesta.referencia());
    }

    /** 409 {@code REEMBOLSO_PENDIENTE} si el cobro tiene uno; el cobro queda bloqueado para que no empiece otro. */
    void exigirSinPendienteBloqueando(UUID cobroId) {
        bloquear(cobroId);
        exigirSinPendiente(cobroId);
    }

    private void exigirSinPendiente(UUID cobroId) {
        reembolsos.findByCobroIdAndResultado(cobroId, Reembolso.PENDIENTE).ifPresent(r -> {
            throw pendiente(r.id, "Este cobro tiene una devolución de " + r.monto.toPlainString()
                    + " que la pasarela todavía no confirma. No la pida otra vez");
        });
    }

    // ---------- Reembolsos pendientes ----------

    /**
     * Pregunta a la pasarela por los reembolsos pendientes de más de un minuto y cierra los que ya tienen respuesta.
     * Nunca los vuelve a pedir. Deja de consultar a una pasarela caída, para no demorar a las otras empresas.
     */
    public void revisarPendientes(OffsetDateTime ahora) {
        Map<String, Integer> sinRespuesta = new HashMap<>();
        for (UUID id : reembolsos.pendientesAntesDe(ahora.minusMinutes(1))) {
            String pasarela = null;
            try {
                Datos d = tx.execute(s -> datos(id));
                pasarela = d.pasarela();
                if (sinRespuesta.getOrDefault(pasarela, 0) >= MAXIMO_SIN_RESPUESTA) continue;
                ReembolsoExterno x = consultar(id, d);
                tx.executeWithoutResult(s -> aplicar(id, x, ahora));
            } catch (PasarelaNoDisponible e) {
                LOG.warn("No se pudo consultar el reembolso {}: la pasarela no responde", id);
                sinRespuesta.merge(pasarela, 1, Integer::sum);
            } catch (RuntimeException e) {
                LOG.warn("No se pudo revisar el reembolso {}: {}", id, e.getClass().getSimpleName());
            }
        }
    }

    /**
     * Cierra a mano un reembolso que sigue pendiente a los {@value #MINUTOS_A_MANO} minutos: devuelto con su
     * referencia, o no devuelto con el motivo. Antes pregunta a la pasarela y, si tiene la respuesta, vale esa. Si
     * permite preguntar pero no responde, no se cierra como no devuelto: habría que confiar en que nunca lo hizo.
     */
    public Reembolsado resolver(UUID cobroId, UUID reembolsoId, Boolean devuelto, String referencia, String motivo) {
        if (devuelto == null) {
            throw ErrorNegocio.validacion("devuelto", "Indique si el dinero se devolvió");
        }
        String texto = devuelto ? referencia : motivo;
        String campo = devuelto ? "referencia" : "motivo";
        if (texto == null || texto.isBlank()) {
            throw ErrorNegocio.validacion(campo, devuelto ? "Indique el número de la operación con que se devolvió"
                    : "Indique cómo se comprobó que no se devolvió");
        }
        int maximo = devuelto ? 120 : 200;
        if (texto.length() > maximo) {
            throw ErrorNegocio.validacion(campo, "Tiene a lo sumo " + maximo + " caracteres");
        }
        tx.executeWithoutResult(s -> exigirResoluble(cobroId, reembolso(reembolsoId)));
        ReembolsoExterno x = ReembolsoExterno.sinDefinir();
        try {
            x = consultar(reembolsoId, tx.execute(s -> datos(reembolsoId)));
        } catch (PasarelaNoDisponible e) {
            if (!devuelto) {
                throw ErrorNegocio.noDisponible("PASARELA_NO_DISPONIBLE", "La pasarela no responde y no se puede "
                        + "comprobar que no lo devolvió: vuelva a intentarlo cuando responda");
            }
            LOG.warn("Se cierra a mano el reembolso {} con la pasarela sin responder", reembolsoId);
        } catch (RuntimeException e) {
            LOG.warn("Se cierra a mano el reembolso {} sin poder consultar a la pasarela", reembolsoId);
        }
        ReembolsoExterno externo = x;
        Reembolsado cerrado = tx.execute(s -> {
            Cobro c = bloquear(cobroId);
            Reembolso r = reembolso(reembolsoId);
            exigirResoluble(cobroId, r);
            if (externo.estado() == PasarelaPago.EstadoReembolso.DEVUELTO) {
                return aprobar(c, r, externo.referencia());
            }
            if (externo.estado() == PasarelaPago.EstadoReembolso.RECHAZADO) {
                rechazar(c, r, externo.error() == null ? "La pasarela lo rechazó" : externo.error(), null);
                return null;
            }
            UUID quien = UsuarioActual.id().orElse(null);
            r.resueltoPor = quien;
            if (devuelto) {
                return aprobar(c, r, texto.trim());
            }
            rechazar(c, r, "Cerrado a mano: " + texto.trim(), quien);
            return new Reembolsado(r.id, r.tipo, r.monto, c.estado, false);
        });
        if (cerrado == null) {
            throw new ErrorNegocio(HttpStatus.BAD_GATEWAY, "REEMBOLSO_RECHAZADO",
                    "La pasarela informa que rechazó esta devolución: quedó cerrada y se puede pedir otra");
        }
        return cerrado;
    }

    private void exigirResoluble(UUID cobroId, Reembolso r) {
        if (!r.cobroId.equals(cobroId)) {
            throw ErrorNegocio.noEncontrado("No existe ese reembolso del cobro");
        }
        if (!Reembolso.PENDIENTE.equals(r.resultado)) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "REEMBOLSO_CERRADO", "El reembolso ya está " + r.resultado);
        }
        if (r.registradoEn.isAfter(OffsetDateTime.now().minusMinutes(MINUTOS_A_MANO))) {
            throw pendiente(r.id, "Todavía puede confirmarlo la pasarela: se cierra a mano después de "
                    + MINUTOS_A_MANO + " minutos");
        }
    }

    private void aplicar(UUID id, ReembolsoExterno x, OffsetDateTime ahora) {
        switch (x.estado()) {
            case DEVUELTO -> confirmar(id, x.referencia());
            case RECHAZADO -> rechazarSiPendiente(id, x.error() == null ? "La pasarela lo rechazó" : x.error());
            case NO_EXISTE -> {
                // La solicitud pudo quedar en camino: recién se le cree pasado un tiempo.
                Reembolso r = reembolso(id);
                if (r.registradoEn.isBefore(ahora.minusMinutes(MINUTOS_A_MANO))) {
                    rechazarSiPendiente(id, "La pasarela no recibió la solicitud");
                }
            }
            case SIN_DEFINIR -> { }
        }
    }

    private ReembolsoExterno consultar(UUID reembolsoId, Datos d) {
        if (d.credencialesCifradas() == null || !credenciales.configurado()) {
            return ReembolsoExterno.sinDefinir();
        }
        Map<String, String> cred = credenciales.descifrar(d.credencialesCifradas());
        PasarelaPago impl = cuentasServicio.implementacion(d.pasarela());
        ReembolsoExterno x = llamadas.ejecutar(() -> impl.consultarReembolso(cred, d.idExterno(),
                reembolsoId.toString()));
        return x == null ? ReembolsoExterno.sinDefinir()
                : new ReembolsoExterno(x.estado(), x.referencia(), Credenciales.limpiar(x.error(), cred));
    }

    // ---------- Internos ----------

    /** Lo que hace falta para hablar con la pasarela sin una transacción abierta. */
    private record Datos(UUID cobroId, String pasarela, String idExterno, String credencialesCifradas,
                         BigDecimal monto) {}

    private Datos datos(UUID reembolsoId) {
        Reembolso r = reembolsos.findById(reembolsoId)
                .orElseThrow(() -> ErrorNegocio.noEncontrado("No existe el reembolso " + reembolsoId));
        Cobro c = em.find(Cobro.class, r.cobroId);
        return new Datos(c.id, c.pasarela, c.idExterno,
                cuentas.findById(c.cuentaId).map(x -> x.credenciales).orElse(null), r.monto);
    }

    private Cobro bloquear(UUID cobroId) {
        Cobro c = em.find(Cobro.class, cobroId);
        if (c == null) {
            throw ErrorNegocio.noEncontrado("No existe el cobro " + cobroId);
        }
        em.refresh(c, LockModeType.PESSIMISTIC_WRITE);
        return c;
    }

    /** El reembolso como está ahora en la base; todo cambio suyo va con el cobro bloqueado. */
    private Reembolso reembolso(UUID id) {
        Reembolso r = em.find(Reembolso.class, id);
        if (r == null) {
            throw ErrorNegocio.noEncontrado("No existe el reembolso " + id);
        }
        em.refresh(r);
        return r;
    }

    private Reembolsado confirmar(UUID id, String referencia) {
        Cobro c = bloquear(reembolso(id).cobroId);
        Reembolso r = reembolso(id);
        // Alguien lo cerró a mano como no devuelto mientras la pasarela respondía: vale lo que dice la pasarela.
        boolean corrige = Reembolso.RECHAZADO.equals(r.resultado) && r.resueltoPor != null;
        if (Reembolso.PENDIENTE.equals(r.resultado) || corrige) {
            r.resueltoPor = null;
            return aprobar(c, r, referencia);
        }
        if (Reembolso.RECHAZADO.equals(r.resultado)) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "REEMBOLSO_CERRADO", "El reembolso ya está " + r.resultado);
        }
        return new Reembolsado(r.id, r.tipo, r.monto, c.estado, false);
    }

    private Reembolsado aprobar(Cobro c, Reembolso r, String referencia) {
        BigDecimal m = validar(c, r.monto);
        r.referencia = referencia != null && referencia.length() > 120 ? referencia.substring(0, 120) : referencia;
        r.resultado = Reembolso.EXITOSO;
        r.error = null;
        r.resueltoEn = OffsetDateTime.now();
        reembolsos.save(r);
        String anterior = c.estado;
        c.reembolsado = c.reembolsado.add(m);
        c.neto = c.monto.subtract(c.reembolsado);
        c.estado = c.reembolsado.compareTo(c.monto) >= 0 ? CobrosEnLinea.REEMBOLSADO : CobrosEnLinea.REEMBOLSADO_PARCIAL;
        c.actualizadoEn = r.resueltoEn;
        eventos.save(new CobroEvento(c.id, "REEMBOLSO", c.estado, anterior, c.idExterno,
                "Reembolso " + r.tipo.toLowerCase() + " de " + m.toPlainString()
                        + (r.resueltoPor == null ? "" : " confirmado a mano") + ": " + r.motivo));
        if (!c.estado.equals(anterior)) {
            publicador.publishEvent(new CobroCambiado(c.id, c.pedidoRef, c.estado, anterior));
        }
        return new Reembolsado(r.id, r.tipo, m, c.estado, false);
    }

    private void rechazarSiPendiente(UUID id, String error) {
        Cobro c = bloquear(reembolso(id).cobroId);
        rechazar(c, reembolso(id), error, null);
    }

    private void rechazar(Cobro bloqueado, Reembolso r, String error, UUID quien) {
        if (!r.cobroId.equals(bloqueado.id) || !Reembolso.PENDIENTE.equals(r.resultado)) {
            return;
        }
        r.resultado = Reembolso.RECHAZADO;
        r.error = error != null && error.length() > 300 ? error.substring(0, 300) : error;
        r.resueltoEn = OffsetDateTime.now();
        r.resueltoPor = quien;
        reembolsos.save(r);
    }

    private String limpiar(String texto, Datos d) {
        return Credenciales.limpiar(texto, credenciales.descifrar(d.credencialesCifradas()));
    }

    private String motivo(RuntimeException e, Datos d) {
        return e instanceof PasarelaNoDisponible ? limpiar(e.getMessage(), d) : e.getClass().getSimpleName();
    }

    private static ErrorNegocio pendiente(UUID reembolsoId, String mensaje) {
        return new ErrorNegocio(HttpStatus.CONFLICT, "REEMBOLSO_PENDIENTE", mensaje).con("reembolsoId", reembolsoId);
    }

    /** El monto a reembolsar (lo que queda si es nulo); 422 si el cobro no está aprobado o el monto lo excede. */
    private static BigDecimal validar(Cobro c, BigDecimal monto) {
        if (!CobrosEnLinea.APROBADO.equals(c.estado) && !CobrosEnLinea.REEMBOLSADO_PARCIAL.equals(c.estado)) {
            throw ErrorNegocio.regla("COBRO_NO_REEMBOLSABLE", "Solo se reembolsa un cobro aprobado; este está "
                    + c.estado);
        }
        BigDecimal disponible = c.monto.subtract(c.reembolsado);
        BigDecimal m = monto == null ? disponible : monto.setScale(2, RoundingMode.HALF_UP);
        if (m.signum() <= 0) {
            throw ErrorNegocio.validacion("monto", "El monto del reembolso debe ser mayor que cero");
        }
        if (m.compareTo(disponible) > 0) {
            throw ErrorNegocio.regla("REEMBOLSO_EXCEDIDO", "El reembolso de " + m.toPlainString()
                    + " supera lo que queda por reembolsar: " + disponible.toPlainString()).con("disponible", disponible);
        }
        return m;
    }
}
