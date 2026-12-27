package pe.gestion.pagos.servicio;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Map;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;
import pe.gestion.compartido.api.CatalogoPasarelas;
import pe.gestion.compartido.api.CobrosEnLinea;
import pe.gestion.compartido.api.CobrosEnLinea.CobroCambiado;
import pe.gestion.compartido.api.CobrosEnLinea.Reembolsado;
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
import pe.gestion.pagos.pasarelas.PasarelaPago.ResultadoReembolso;

/**
 * Reembolsos de cobros aprobados ({@code PAGOS_EN_LINEA:REEMBOLSAR}), totales o parciales, con motivo. Van por la
 * pasarela si los admite (y, si es parcial, si admite parciales); si no, se registran como reembolso manual con la
 * referencia de la devolución. Un rechazo de la pasarela queda registrado y no cambia el cobro.
 */
@Service
public class ReembolsosServicio {

    private final CuentaRepositorio cuentas;
    private final ReembolsoRepositorio reembolsos;
    private final CobroEventoRepositorio eventos;
    private final CuentasPasarelaServicio cuentasServicio;
    private final CatalogoPasarelas catalogo;
    private final Credenciales credenciales;
    private final LlamadasPasarela llamadas;
    private final ApplicationEventPublisher publicador;
    private final TransactionTemplate nueva;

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
        this.nueva = new TransactionTemplate(tm);
        this.nueva.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @Transactional
    public Reembolsado reembolsar(UUID cobroId, BigDecimal monto, String motivo, String referenciaDevolucion) {
        if (motivo == null || motivo.isBlank()) {
            throw ErrorNegocio.validacion("motivo", "Indique el motivo del reembolso");
        }
        if (motivo.length() > 200) {
            throw ErrorNegocio.validacion("motivo", "El motivo tiene a lo sumo 200 caracteres");
        }
        // Sin bloquear todavía: un rechazo de la pasarela se guarda en una transacción aparte que necesita el cobro.
        Cobro c = em.find(Cobro.class, cobroId);
        if (c == null) {
            throw ErrorNegocio.noEncontrado("No existe el cobro " + cobroId);
        }
        em.refresh(c);
        BigDecimal m = validar(c, monto);
        CuentaPasarela cuenta = cuentas.findById(c.cuentaId).orElse(null);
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
        if (porPasarela) {
            Map<String, String> cred = credenciales.descifrar(cuenta.credenciales);
            ResultadoReembolso res;
            // Si la pasarela devuelve el dinero, el registro no se corta por esperar: se repetiría la devolución.
            EsperaBloqueos.sinLimite(em);
            try {
                res = llamadas.ejecutar(() -> impl.reembolsar(cred, c.idExterno, m));
            } catch (PasarelaNoDisponible e) {
                throw LlamadasPasarela.noDisponible(e, cred);
            }
            r.tipo = Reembolso.PASARELA;
            r.referencia = res.referencia();
            if (!res.exitoso()) {
                r.resultado = Reembolso.RECHAZADO;
                r.error = Credenciales.limpiar(res.error(), cred);
                nueva.executeWithoutResult(s -> reembolsos.save(r));
                throw new ErrorNegocio(HttpStatus.BAD_GATEWAY, "REEMBOLSO_RECHAZADO",
                        "La pasarela rechazó el reembolso: " + r.error);
            }
        } else {
            if (referenciaDevolucion == null || referenciaDevolucion.isBlank()) {
                throw ErrorNegocio.validacion("referencia", "La pasarela no hace este reembolso: devuelva el dinero "
                        + "por otro medio e indique la referencia de la devolución");
            }
            r.tipo = Reembolso.MANUAL;
            r.referencia = referenciaDevolucion.trim();
        }
        em.refresh(c, LockModeType.PESSIMISTIC_WRITE);
        validar(c, m);
        r.resultado = Reembolso.EXITOSO;
        reembolsos.save(r);
        String anterior = c.estado;
        c.reembolsado = c.reembolsado.add(m);
        c.neto = c.monto.subtract(c.reembolsado);
        c.estado = c.reembolsado.compareTo(c.monto) >= 0 ? CobrosEnLinea.REEMBOLSADO : CobrosEnLinea.REEMBOLSADO_PARCIAL;
        c.actualizadoEn = java.time.OffsetDateTime.now();
        em.merge(c);
        eventos.save(new CobroEvento(c.id, "REEMBOLSO", c.estado, anterior, c.idExterno,
                "Reembolso " + r.tipo.toLowerCase() + " de " + m.toPlainString() + ": " + r.motivo));
        if (!c.estado.equals(anterior)) {
            publicador.publishEvent(new CobroCambiado(c.id, c.pedidoRef, c.estado, anterior));
        }
        return new Reembolsado(r.id, r.tipo, m, c.estado);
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
