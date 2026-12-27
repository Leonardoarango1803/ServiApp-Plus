package pe.gestion.facturacion.servicio;

import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import pe.gestion.compartido.api.Parametros;
import pe.gestion.compartido.api.SedeConsulta;
import pe.gestion.compartido.auditoria.Accion;
import pe.gestion.compartido.auditoria.Cambios;
import pe.gestion.compartido.auditoria.RegistroAuditoria;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.persistencia.EsperaBloqueos;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.seguridad.UsuarioActual;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.facturacion.datos.Comprobante;
import pe.gestion.facturacion.datos.ComprobanteEvento;
import pe.gestion.facturacion.datos.ComunicacionBaja;
import pe.gestion.facturacion.datos.RepositoriosComprobantes.ComprobanteEventoRepositorio;
import pe.gestion.facturacion.datos.RepositoriosComprobantes.ComprobanteRepositorio;
import pe.gestion.facturacion.datos.RepositoriosResumenesBajas.ComprobantesResumenRepositorio;
import pe.gestion.facturacion.datos.RepositoriosResumenesBajas.ComunicacionBajaRepositorio;
import pe.gestion.facturacion.datos.VentaPorEmitir;
import pe.gestion.facturacion.proveedores.CredencialesRechazadas;
import pe.gestion.facturacion.proveedores.ProveedorFacturacion;
import pe.gestion.facturacion.proveedores.ProveedorFacturacion.Documento;
import pe.gestion.facturacion.proveedores.ProveedorFacturacion.Resultado;
import pe.gestion.facturacion.proveedores.ProveedorNoDisponible;

/**
 * Baja de comprobantes aceptados ({@code FACTURACION:EMITIR}).
 * <p>
 * Solo se da de baja un comprobante ACEPTADO o ACEPTADO_CON_OBSERVACIONES, sin notas de crédito aceptadas ni en curso
 * y dentro de los días del parámetro global {@code PLAZO_BAJA_COMPROBANTES_DIAS} (7 por defecto) desde su fecha de
 * emisión; si no, 422 {@code BAJA_NO_PERMITIDA} y el comprobante se corrige con una nota de crédito. Una baja en curso
 * o aceptada por comprobante (409 {@code BAJA_EN_CURSO}).
 * <ul>
 *   <li>Una boleta (o nota de boleta) con un proveedor que espera el resumen de la plataforma queda PENDIENTE y viaja
 *   en el siguiente resumen diario con la condición ANULAR ({@link ResumenDiarioServicio}).</li>
 *   <li>Lo demás se da de baja por comunicación de baja RA-AAAAMMDD-n: {@link #enviar} (con ticket) y
 *   {@link #consultar} desde el proceso programado.</li>
 * </ul>
 * Baja aceptada: el comprobante queda ANULADO, sus notas pendientes también, y su venta (que sigue vigente: la baja
 * nunca anula la venta) vuelve a las ventas por emitir con el motivo BAJA para emitirle otro comprobante. Baja
 * rechazada: el comprobante sigue aceptado y se puede pedir otra baja.
 */
@Service
public class BajasComprobantesServicio {

    public static final int PLAZO_BAJA_DEFECTO = 7;

    /** Baja con su comprobante. */
    public record BajaVista(UUID id, UUID comprobanteId, String numero, String tipo, String comprobanteEstado,
                            String motivo, String identificador, boolean porResumen, String estado,
                            String codigoRespuesta, String mensajeRespuesta, OffsetDateTime creadoEn,
                            OffsetDateTime actualizadoEn) {}

    private final ComunicacionBajaRepositorio bajas;
    private final ComprobanteRepositorio comprobantes;
    private final ComprobantesResumenRepositorio consultas;
    private final ComprobanteEventoRepositorio eventos;
    private final CuentasDeEnvio envios;
    private final LlamadasProveedor llamadas;
    private final EnvioComprobantes envio;
    private final EmisionComprobantes emision;
    private final NotasCredito notas;
    private final Parametros parametros;
    private final SedeConsulta sedes;
    private final RegistroAuditoria auditoria;

    @PersistenceContext
    private EntityManager em;

    BajasComprobantesServicio(ComunicacionBajaRepositorio bajas, ComprobanteRepositorio comprobantes,
                  ComprobantesResumenRepositorio consultas, ComprobanteEventoRepositorio eventos,
                  CuentasDeEnvio envios, LlamadasProveedor llamadas, EnvioComprobantes envio,
                  EmisionComprobantes emision, NotasCredito notas, Parametros parametros, SedeConsulta sedes,
                  RegistroAuditoria auditoria) {
        this.bajas = bajas;
        this.comprobantes = comprobantes;
        this.consultas = consultas;
        this.eventos = eventos;
        this.envios = envios;
        this.llamadas = llamadas;
        this.envio = envio;
        this.emision = emision;
        this.notas = notas;
        this.parametros = parametros;
        this.sedes = sedes;
        this.auditoria = auditoria;
    }

    /** Días del plazo para dar de baja (parámetro global {@code PLAZO_BAJA_COMPROBANTES_DIAS}, 7 por defecto). */
    public int plazoBaja() {
        return parametros.entero(Parametros.PLAZO_BAJA_COMPROBANTES_DIAS, null, PLAZO_BAJA_DEFECTO);
    }

    /**
     * Registra la baja del comprobante con su motivo (400 {@code VALIDACION} sin motivo; 404 si no existe o es de una
     * sede sin acceso), la audita ({@code FACTURACION.BAJA_SOLICITADA}) y deja el evento en su historial. Queda
     * PENDIENTE: la comunicación de baja se envía con {@link #enviar}; la de una boleta del resumen, en el resumen.
     */
    @Transactional
    public ComunicacionBaja registrar(UUID comprobanteId, String motivoTexto) {
        String motivo = motivoTexto == null ? "" : motivoTexto.trim();
        if (motivo.isEmpty()) {
            throw ErrorNegocio.validacion("motivo", "Indique el motivo de la baja");
        }
        if (motivo.length() > 250) {
            throw ErrorNegocio.validacion("motivo", "El motivo tiene hasta 250 caracteres");
        }
        consultas.bloqueado(comprobanteId);
        Comprobante c = comprobantes.findById(comprobanteId).filter(x -> sedes.tieneAcceso(x.sedeId))
                .orElseThrow(() -> ErrorNegocio.noEncontrado("No existe el comprobante " + comprobanteId));
        bajas.vigente(c.id).ifPresent(b -> {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "BAJA_EN_CURSO", "El comprobante " + c.numeroCompleto()
                    + " ya tiene una baja " + b.estado).con("bajaId", b.id).con("estado", b.estado);
        });
        if (!c.aceptado()) {
            throw bajaNoPermitida("Solo se da de baja un comprobante aceptado; " + c.numeroCompleto() + " está "
                    + c.estado + ". Si ya se envió, corríjalo con una nota de crédito");
        }
        boolean conNotas = consultas.notasDe(c.id).stream()
                .anyMatch(n -> n.aceptado() || Comprobante.EN_CURSO.contains(n.estado));
        if (conNotas) {
            throw bajaNoPermitida("El comprobante " + c.numeroCompleto() + " tiene notas de crédito: corríjalo con "
                    + "otra nota de crédito");
        }
        LocalDate vence = c.fechaEmision.plusDays(plazoBaja());
        if (Fechas.hoy().isAfter(vence)) {
            throw bajaNoPermitida("El plazo para dar de baja " + c.numeroCompleto() + " venció el " + vence
                    + " (" + plazoBaja() + " días desde su emisión): corríjalo con una nota de crédito")
                    .con("vencimiento", vence.toString());
        }
        UUID usuario = UsuarioActual.id().orElse(null);
        OffsetDateTime ahora = OffsetDateTime.now();
        ComunicacionBaja b = new ComunicacionBaja();
        b.comprobanteId = c.id;
        b.motivo = motivo;
        b.cuentaId = c.cuentaId;
        b.usuarioId = usuario;
        if (!(c.deResumen() && envios.resumenPorPlataforma(c.proveedor))) {
            consultas.bloquear("comunicacion_baja");
            String prefijo = CuentasDeEnvio.prefijo(ComunicacionBaja.PREFIJO, ahora);
            b.identificador = prefijo + (bajas.contarIdentificadores(prefijo + "%") + 1);
        }
        bajas.saveAndFlush(b);
        eventos.save(ComprobanteEvento.de(c, ComprobanteEvento.BAJA, c.estado, null, "Baja solicitada: " + motivo
                + (b.porResumen() ? " (va en el siguiente resumen diario)" : " (comunicación " + b.identificador
                + ")"), usuario));
        auditoria.accion(Accion.de(Modulos.FACTURACION, "FACTURACION.BAJA_SOLICITADA", "COMPROBANTE", c.id)
                .sede(c.sedeId)
                .cambios(Cambios.nuevos().de("baja", null, b.estado))
                .detalle("numero", c.numeroCompleto()).detalle("tipo", c.tipo).detalle("motivo", motivo)
                .detalle("bajaId", b.id).detalle("identificador", b.identificador));
        return b;
    }

    @Transactional(readOnly = true)
    public BajaVista vista(UUID bajaId) {
        ComunicacionBaja b = bajas.findById(bajaId).orElseThrow(() -> ErrorNegocio.noEncontrado("No existe la baja"));
        Comprobante c = comprobantes.findById(b.comprobanteId).orElseThrow();
        return new BajaVista(b.id, c.id, c.numeroCompleto(), c.tipo, c.estado, b.motivo, b.identificador,
                b.porResumen(), b.estado, b.codigoRespuesta, b.mensajeRespuesta, b.creadoEn, b.actualizadoEn);
    }

    // ---------- Comunicación de baja ----------

    /**
     * Envía la comunicación de baja si sigue PENDIENTE y nadie más la tiene ({@code SKIP LOCKED}), en su propia
     * transacción: EN_PROCESO queda ENVIADO con su ticket; un resultado final se aplica; sin respuesta del proveedor
     * sigue PENDIENTE y se reintenta con espera creciente. Las bajas que viajan en el resumen no se envían aquí.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void enviar(UUID bajaId, OffsetDateTime ahora) {
        Optional<ComunicacionBaja> bloqueada = bajas.bloqueada(bajaId, ComunicacionBaja.PENDIENTE);
        if (bloqueada.isEmpty()) {
            return;
        }
        ComunicacionBaja b = bloqueada.get();
        Comprobante c = comprobantes.findById(b.comprobanteId).orElseThrow();
        Optional<CuentasDeEnvio.Envio> envioCuenta = envios.paraEnviar(b.cuentaId, c.prueba);
        if (envioCuenta.isEmpty()) {
            b.mensajeRespuesta = "No hay una cuenta activa del proveedor para enviar la baja";
            b.actualizadoEn = ahora;
            bajas.save(b);
            return;
        }
        CuentasDeEnvio.Envio e = envioCuenta.get();
        b.cuentaId = e.cuenta().id();
        Map<String, String> credenciales = e.cuenta().credenciales();
        Documento documento = envio.documento(c);
        // La respuesta del proveedor se guarda aunque haya que esperar a otra operación.
        EsperaBloqueos.sinLimite(em);
        try {
            Resultado r = llamadas.ejecutar(() -> e.proveedor().enviarBaja(credenciales, e.cuenta().modo(),
                    b.identificador, documento.emisor(), documento, b.motivo));
            aplicar(b, c, r, ahora, credenciales);
        } catch (ProveedorNoDisponible | CredencialesRechazadas | ErrorNegocio ex) {
            fallo(b, ahora, ex.getMessage(), credenciales);
        }
    }

    /** Consulta el ticket de una comunicación de baja ENVIADO y aplica su resultado, en su propia transacción. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void consultar(UUID bajaId, OffsetDateTime ahora) {
        Optional<ComunicacionBaja> bloqueada = bajas.bloqueada(bajaId, ComunicacionBaja.ENVIADO);
        if (bloqueada.isEmpty()) {
            return;
        }
        ComunicacionBaja b = bloqueada.get();
        Comprobante c = comprobantes.findById(b.comprobanteId).orElseThrow();
        Optional<CuentasDeEnvio.Envio> cuenta = envios.paraConsultar(b.cuentaId, c.prueba);
        if (cuenta.isEmpty()) {
            return;
        }
        Map<String, String> credenciales = cuenta.get().cuenta().credenciales();
        try {
            Resultado r = llamadas.ejecutar(() -> cuenta.get().proveedor().consultarTicket(credenciales,
                    cuenta.get().cuenta().modo(), b.ticket));
            aplicar(b, c, r, ahora, credenciales);
        } catch (ProveedorNoDisponible | CredencialesRechazadas | ErrorNegocio ex) {
            fallo(b, ahora, ex.getMessage(), credenciales);
        }
    }

    private void aplicar(ComunicacionBaja b, Comprobante c, Resultado r, OffsetDateTime ahora,
                         Map<String, String> credenciales) {
        String estado = r == null ? null : r.estado();
        String mensaje = EmisionComprobantes.recortar(CredencialesFacturacion.limpiar(r == null ? null : r.mensaje(),
                credenciales), 500);
        if (ProveedorFacturacion.EN_PROCESO.equals(estado)) {
            boolean primero = ComunicacionBaja.PENDIENTE.equals(b.estado);
            b.intentos++;
            b.estado = ComunicacionBaja.ENVIADO;
            if (r.ticket() != null) {
                b.ticket = EmisionComprobantes.recortar(r.ticket(), 100);
            }
            b.mensajeRespuesta = mensaje;
            b.proximoIntento = ahora.plus(primero ? Duration.ofMinutes(EnvioComprobantes
                    .CONSULTA_TICKET_MINUTOS) : EnvioComprobantes.espera(b.intentos));
            b.actualizadoEn = ahora;
            bajas.save(b);
            if (primero) {
                eventos.save(ComprobanteEvento.de(c, ComprobanteEvento.BAJA, c.estado, null, "Comunicación de baja "
                        + b.identificador + " recibida por el proveedor, ticket " + b.ticket, null));
            }
        } else if (ProveedorFacturacion.ACEPTADO.equals(estado)
                || ProveedorFacturacion.ACEPTADO_CON_OBSERVACIONES.equals(estado)) {
            b.intentos++;
            aceptada(b, c, EmisionComprobantes.recortar(r.codigo(), 10), mensaje, ahora);
        } else if (ProveedorFacturacion.RECHAZADO.equals(estado)) {
            b.intentos++;
            rechazada(b, c, EmisionComprobantes.recortar(r.codigo(), 10), mensaje, ahora);
        } else {
            fallo(b, ahora, "Respuesta desconocida del proveedor: " + estado, credenciales);
        }
    }

    private void fallo(ComunicacionBaja b, OffsetDateTime ahora, String motivo, Map<String, String> credenciales) {
        b.intentos++;
        b.proximoIntento = ahora.plus(EnvioComprobantes.espera(b.intentos));
        b.mensajeRespuesta = EmisionComprobantes.recortar(CredencialesFacturacion.limpiar(
                "El proveedor no respondió: " + motivo, credenciales), 500);
        b.actualizadoEn = ahora;
        bajas.save(b);
    }

    // ---------- Resultado (también desde el resumen diario) ----------

    /**
     * Baja aceptada: el comprobante queda ANULADO (con su evento), sus notas pendientes también, y su venta, que sigue
     * vigente, vuelve a las ventas por emitir con el motivo BAJA (salvo que la venta esté anulada).
     */
    @Transactional
    public void aceptada(ComunicacionBaja b, Comprobante c, String codigo, String mensaje, OffsetDateTime ahora) {
        b.estado = ComunicacionBaja.ACEPTADO;
        b.codigoRespuesta = codigo;
        b.mensajeRespuesta = mensaje;
        b.proximoIntento = null;
        b.actualizadoEn = ahora;
        bajas.save(b);
        String anterior = c.estado;
        c.estado = Comprobante.ANULADO;
        c.actualizadoEn = ahora;
        comprobantes.save(c);
        eventos.save(ComprobanteEvento.de(c, ComprobanteEvento.BAJA, anterior, codigo, "Dado de baja"
                + (b.identificador == null ? "" : " por la comunicación " + b.identificador) + ": " + b.motivo
                + (mensaje == null || mensaje.isBlank() ? "" : ". " + mensaje), null));
        emision.ventaSinComprobante(c, VentaPorEmitir.BAJA);
        notas.referenciaSinValidez(c);
    }

    /** Baja rechazada: el comprobante sigue aceptado (con un evento) y se puede pedir otra baja. */
    @Transactional
    public void rechazada(ComunicacionBaja b, Comprobante c, String codigo, String mensaje, OffsetDateTime ahora) {
        b.estado = ComunicacionBaja.RECHAZADO;
        b.codigoRespuesta = codigo;
        b.mensajeRespuesta = mensaje;
        b.proximoIntento = null;
        b.actualizadoEn = ahora;
        bajas.save(b);
        eventos.save(ComprobanteEvento.de(c, ComprobanteEvento.BAJA, c.estado, codigo, "Baja rechazada"
                + (mensaje == null || mensaje.isBlank() ? "" : ": " + mensaje), null));
    }

    private static ErrorNegocio bajaNoPermitida(String mensaje) {
        return ErrorNegocio.regla("BAJA_NO_PERMITIDA", mensaje);
    }
}
