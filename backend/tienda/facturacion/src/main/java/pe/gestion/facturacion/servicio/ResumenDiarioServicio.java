package pe.gestion.facturacion.servicio;

import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import pe.gestion.compartido.api.Pagina;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.persistencia.EsperaBloqueos;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.facturacion.datos.Comprobante;
import pe.gestion.facturacion.datos.ComprobanteEvento;
import pe.gestion.facturacion.datos.ComunicacionBaja;
import pe.gestion.facturacion.datos.RepositoriosComprobantes.ComprobanteEventoRepositorio;
import pe.gestion.facturacion.datos.RepositoriosComprobantes.ComprobanteRepositorio;
import pe.gestion.facturacion.datos.RepositoriosResumenesBajas.ComprobantesResumenRepositorio;
import pe.gestion.facturacion.datos.RepositoriosResumenesBajas.ComunicacionBajaRepositorio;
import pe.gestion.facturacion.datos.RepositoriosResumenesBajas.ResumenDiarioRepositorio;
import pe.gestion.facturacion.datos.RepositoriosResumenesBajas.ResumenItemRepositorio;
import pe.gestion.facturacion.datos.ResumenDiario;
import pe.gestion.facturacion.datos.ResumenItem;
import pe.gestion.facturacion.proveedores.CredencialesRechazadas;
import pe.gestion.facturacion.proveedores.ProveedorFacturacion;
import pe.gestion.facturacion.proveedores.ProveedorFacturacion.ItemResumen;
import pe.gestion.facturacion.proveedores.ProveedorFacturacion.Resultado;
import pe.gestion.facturacion.proveedores.ProveedorNoDisponible;

/**
 * Resumen diario de boletas (D4, D5), para los proveedores que esperan que la plataforma lo arme
 * ({@code resumen_por_plataforma}):
 * <ul>
 *   <li>{@link #armar}: reúne, por fecha de emisión y cuenta, las boletas y notas de crédito de boleta PENDIENTE que no
 *   están en un resumen en curso (condición ADICIONAR; una nota, solo con su boleta ya aceptada: si no, va en un
 *   resumen posterior) y las boletas con una baja pendiente (condición ANULAR), con el identificador RC-AAAAMMDD-n
 *   (fecha del armado y correlativo de ese día).</li>
 *   <li>{@link #enviar}: lo envía al proveedor. EN_PROCESO deja el resumen ENVIADO con su ticket y sus comprobantes
 *   ENVIADO; un rechazo inmediato lo deja RECHAZADO y sus comprobantes siguen PENDIENTE para el siguiente; sin
 *   respuesta sigue PENDIENTE y se reintenta con espera creciente (1, 2, 4… minutos, hasta 60).</li>
 *   <li>{@link #consultar}: consulta el ticket. ACEPTADO deja ACEPTADO sus comprobantes ADICIONAR y ANULADO los ANULAR
 *   (con su baja ACEPTADO); RECHAZADO devuelve sus comprobantes y bajas a PENDIENTE.</li>
 * </ul>
 * Cada paso corre en su propia transacción y bloquea el resumen ({@code FOR UPDATE SKIP LOCKED}); el armado se
 * serializa en la empresa con un bloqueo consultivo. Lo orquesta {@link ProcesamientoComprobantes}.
 */
@Service
public class ResumenDiarioServicio {

    /** Resumen con la cantidad de comprobantes informados y de boletas dadas de baja. */
    public record ResumenVista(UUID id, LocalDate fechaReferencia, String identificador, String estado,
                               boolean prueba, String ticket, int intentos, OffsetDateTime proximoIntento,
                               String codigoRespuesta, String mensajeRespuesta, long comprobantes, long anulaciones,
                               OffsetDateTime creadoEn, OffsetDateTime actualizadoEn) {}

    private static final LocalDate DESDE_SIEMPRE = LocalDate.of(2000, 1, 1);
    private static final LocalDate HASTA_SIEMPRE = LocalDate.of(9999, 12, 31);

    private final ResumenDiarioRepositorio resumenes;
    private final ResumenItemRepositorio items;
    private final ComunicacionBajaRepositorio bajas;
    private final ComprobantesResumenRepositorio consultas;
    private final ComprobanteRepositorio comprobantes;
    private final ComprobanteEventoRepositorio eventos;
    private final CuentasDeEnvio envios;
    private final LlamadasProveedor llamadas;
    private final EnvioComprobantes envio;
    private final BajasComprobantesServicio bajasServicio;

    @PersistenceContext
    private EntityManager em;

    ResumenDiarioServicio(ResumenDiarioRepositorio resumenes, ResumenItemRepositorio items,
                          ComunicacionBajaRepositorio bajas, ComprobantesResumenRepositorio consultas,
                          ComprobanteRepositorio comprobantes, ComprobanteEventoRepositorio eventos,
                          CuentasDeEnvio envios, LlamadasProveedor llamadas, EnvioComprobantes envio,
                          BajasComprobantesServicio bajasServicio) {
        this.resumenes = resumenes;
        this.items = items;
        this.bajas = bajas;
        this.consultas = consultas;
        this.comprobantes = comprobantes;
        this.eventos = eventos;
        this.envios = envios;
        this.llamadas = llamadas;
        this.envio = envio;
        this.bajasServicio = bajasServicio;
    }

    // ---------- Armado ----------

    /**
     * Si toca el resumen automático: hay boletas o notas emitidas hasta {@code hasta}, o bajas de boletas pedidas antes
     * del día de {@code ahora}, que no estuvieron en un resumen armado ese día (un resumen rechazado no se repite el
     * mismo día: va en el del día siguiente).
     */
    @Transactional(readOnly = true)
    public boolean tocaResumen(LocalDate hasta, OffsetDateTime ahora) {
        OffsetDateTime inicioHoy = ahora.atZoneSameInstant(Fechas.ZONA).toLocalDate().atStartOfDay(Fechas.ZONA)
                .toOffsetDateTime();
        return consultas.esperanResumen(envios.conResumen(), hasta, inicioHoy) > 0;
    }

    /**
     * Arma los resúmenes PENDIENTE con lo que espera resumen: boletas y notas emitidas entre {@code desde} y
     * {@code hasta}, y bajas de boletas emitidas en esas fechas; uno por fecha de emisión y cuenta. Devuelve sus ids.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public List<UUID> armar(LocalDate desde, LocalDate hasta, OffsetDateTime ahora) {
        consultas.bloquear("resumen_diario");
        record Grupo(LocalDate fecha, UUID cuentaId, boolean prueba) {}
        Map<Grupo, List<ResumenItem>> grupos = new LinkedHashMap<>();
        for (Comprobante c : consultas.paraResumen(envios.conResumen(), desde, hasta)) {
            grupos.computeIfAbsent(new Grupo(c.fechaEmision, c.cuentaId, c.prueba), g -> new ArrayList<>())
                    .add(ResumenItem.de(null, c.id, ResumenItem.ADICIONAR));
        }
        for (ComunicacionBaja b : bajas.paraResumen()) {
            Comprobante c = comprobantes.findById(b.comprobanteId).orElseThrow();
            if (c.fechaEmision.isBefore(desde) || c.fechaEmision.isAfter(hasta)) {
                continue;
            }
            List<ResumenItem> lista = grupos.computeIfAbsent(new Grupo(c.fechaEmision, b.cuentaId, c.prueba),
                    g -> new ArrayList<>());
            if (lista.stream().noneMatch(i -> i.comprobanteId.equals(c.id))) {
                lista.add(ResumenItem.de(null, c.id, ResumenItem.ANULAR));
            }
        }
        String prefijo = CuentasDeEnvio.prefijo(ResumenDiario.PREFIJO, ahora);
        long n = resumenes.contarIdentificadores(prefijo + "%");
        List<UUID> creados = new ArrayList<>();
        List<Grupo> orden = new ArrayList<>(grupos.keySet());
        orden.sort((a, b) -> a.fecha().compareTo(b.fecha()));
        for (Grupo g : orden) {
            ResumenDiario r = new ResumenDiario();
            r.fechaReferencia = g.fecha();
            r.identificador = prefijo + (++n);
            r.cuentaId = g.cuentaId();
            r.prueba = g.prueba();
            r.creadoEn = ahora;
            r.actualizadoEn = ahora;
            resumenes.saveAndFlush(r);
            for (ResumenItem i : grupos.get(g)) {
                i.resumenId = r.id;
                items.save(i);
            }
            creados.add(r.id);
        }
        return creados;
    }

    // ---------- Envío y ticket ----------

    /** Envía el resumen si sigue PENDIENTE y nadie más lo tiene, en su propia transacción. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void enviar(UUID resumenId, OffsetDateTime ahora) {
        Optional<ResumenDiario> bloqueado = resumenes.bloqueado(resumenId, ResumenDiario.PENDIENTE);
        if (bloqueado.isEmpty()) {
            return;
        }
        ResumenDiario r = bloqueado.get();
        Optional<CuentasDeEnvio.Envio> cuenta = envios.paraEnviar(r.cuentaId, r.prueba);
        if (cuenta.isEmpty()) {
            r.mensajeRespuesta = "No hay una cuenta activa del proveedor para enviar el resumen";
            r.actualizadoEn = ahora;
            resumenes.save(r);
            return;
        }
        CuentasDeEnvio.Envio e = cuenta.get();
        r.cuentaId = e.cuenta().id();
        Map<String, String> credenciales = e.cuenta().credenciales();
        List<ResumenItem> lista = items.findByResumenId(r.id);
        List<ItemResumen> enviados = new ArrayList<>();
        ProveedorFacturacion.Emisor emisor = null;
        for (ResumenItem i : lista) {
            ProveedorFacturacion.Documento d = envio.documento(comprobantes.findById(i.comprobanteId).orElseThrow());
            emisor = emisor == null ? d.emisor() : emisor;
            enviados.add(new ItemResumen(d, i.condicion));
        }
        ProveedorFacturacion.Emisor emisorResumen = emisor;
        // La respuesta del proveedor se guarda aunque haya que esperar a otra operación.
        EsperaBloqueos.sinLimite(em);
        try {
            Resultado res = llamadas.ejecutar(() -> e.proveedor().enviarResumen(credenciales, e.cuenta().modo(),
                    r.identificador, r.fechaReferencia, emisorResumen, enviados));
            aplicar(r, lista, res, ahora, credenciales);
        } catch (ProveedorNoDisponible | CredencialesRechazadas | ErrorNegocio ex) {
            fallo(r, ahora, ex.getMessage(), credenciales);
        }
    }

    /** Consulta el ticket de un resumen ENVIADO y aplica su resultado, en su propia transacción. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void consultar(UUID resumenId, OffsetDateTime ahora) {
        Optional<ResumenDiario> bloqueado = resumenes.bloqueado(resumenId, ResumenDiario.ENVIADO);
        if (bloqueado.isEmpty()) {
            return;
        }
        ResumenDiario r = bloqueado.get();
        Optional<CuentasDeEnvio.Envio> cuenta = envios.paraConsultar(r.cuentaId, r.prueba);
        if (cuenta.isEmpty()) {
            return;
        }
        Map<String, String> credenciales = cuenta.get().cuenta().credenciales();
        try {
            Resultado res = llamadas.ejecutar(() -> cuenta.get().proveedor().consultarTicket(credenciales,
                    cuenta.get().cuenta().modo(), r.ticket));
            aplicar(r, items.findByResumenId(r.id), res, ahora, credenciales);
        } catch (ProveedorNoDisponible | CredencialesRechazadas | ErrorNegocio ex) {
            fallo(r, ahora, ex.getMessage(), credenciales);
        }
    }

    private void aplicar(ResumenDiario r, List<ResumenItem> lista, Resultado res, OffsetDateTime ahora,
                         Map<String, String> credenciales) {
        String estado = res == null ? null : res.estado();
        String mensaje = EmisionComprobantes.recortar(CredencialesFacturacion.limpiar(
                res == null ? null : res.mensaje(), credenciales), 500);
        String codigo = res == null ? null : EmisionComprobantes.recortar(res.codigo(), 10);
        boolean primero = ResumenDiario.PENDIENTE.equals(r.estado);
        r.intentos++;
        r.actualizadoEn = ahora;
        if (ProveedorFacturacion.EN_PROCESO.equals(estado)) {
            r.estado = ResumenDiario.ENVIADO;
            if (res.ticket() != null) {
                r.ticket = EmisionComprobantes.recortar(res.ticket(), 100);
            }
            r.mensajeRespuesta = mensaje;
            r.proximoIntento = ahora.plus(primero ? Duration.ofMinutes(EnvioComprobantes.CONSULTA_TICKET_MINUTOS)
                    : EnvioComprobantes.espera(r.intentos));
            resumenes.save(r);
            if (primero) {
                for (ResumenItem i : lista) {
                    enviado(r, i, ahora);
                }
            }
        } else if (ProveedorFacturacion.ACEPTADO.equals(estado)
                || ProveedorFacturacion.ACEPTADO_CON_OBSERVACIONES.equals(estado)) {
            r.estado = ResumenDiario.ACEPTADO;
            r.codigoRespuesta = codigo;
            r.mensajeRespuesta = mensaje;
            r.proximoIntento = null;
            resumenes.save(r);
            for (ResumenItem i : lista) {
                aceptado(r, i, codigo, mensaje, ahora);
            }
        } else if (ProveedorFacturacion.RECHAZADO.equals(estado)) {
            r.estado = ResumenDiario.RECHAZADO;
            r.codigoRespuesta = codigo;
            r.mensajeRespuesta = mensaje;
            r.proximoIntento = null;
            resumenes.save(r);
            for (ResumenItem i : lista) {
                rechazado(r, i, codigo, mensaje, ahora);
            }
        } else {
            r.intentos--;
            fallo(r, ahora, "Respuesta desconocida del proveedor: " + estado, credenciales);
        }
    }

    /** El proveedor recibió el resumen: sus comprobantes ADICIONAR y sus bajas quedan ENVIADO. */
    private void enviado(ResumenDiario r, ResumenItem i, OffsetDateTime ahora) {
        Comprobante c = comprobantes.findById(i.comprobanteId).orElseThrow();
        if (ResumenItem.ANULAR.equals(i.condicion)) {
            bajaDe(c).filter(b -> ComunicacionBaja.PENDIENTE.equals(b.estado)).ifPresent(b -> {
                b.estado = ComunicacionBaja.ENVIADO;
                b.actualizadoEn = ahora;
                bajas.save(b);
                eventos.save(ComprobanteEvento.de(c, ComprobanteEvento.BAJA, c.estado, null, "Baja enviada en el "
                        + "resumen " + r.identificador + ", ticket " + r.ticket, null));
            });
            return;
        }
        if (!Comprobante.PENDIENTE.equals(c.estado)) {
            return;
        }
        String anterior = c.estado;
        c.estado = Comprobante.ENVIADO;
        c.ultimoError = null;
        c.actualizadoEn = ahora;
        comprobantes.save(c);
        eventos.save(ComprobanteEvento.de(c, ComprobanteEvento.RESUMEN, anterior, null, "Enviado en el resumen "
                + r.identificador + ", ticket " + r.ticket, null));
    }

    private void aceptado(ResumenDiario r, ResumenItem i, String codigo, String mensaje, OffsetDateTime ahora) {
        Comprobante c = comprobantes.findById(i.comprobanteId).orElseThrow();
        if (ResumenItem.ANULAR.equals(i.condicion)) {
            bajaDe(c).filter(b -> Comprobante.EN_CURSO.contains(b.estado))
                    .ifPresent(b -> bajasServicio.aceptada(b, c, codigo, "Resumen " + r.identificador + " aceptado",
                            ahora));
            return;
        }
        if (!Comprobante.EN_CURSO.contains(c.estado)) {
            return;
        }
        String anterior = c.estado;
        c.estado = Comprobante.ACEPTADO;
        c.codigoRespuesta = codigo;
        c.mensajeRespuesta = mensaje;
        c.aceptadoEn = ahora;
        c.proximoIntento = null;
        c.ultimoError = null;
        c.actualizadoEn = ahora;
        comprobantes.save(c);
        eventos.save(ComprobanteEvento.de(c, ComprobanteEvento.RESUMEN, anterior, codigo, "Aceptado en el resumen "
                + r.identificador + (mensaje == null || mensaje.isBlank() ? "" : ": " + mensaje), null));
    }

    private void rechazado(ResumenDiario r, ResumenItem i, String codigo, String mensaje, OffsetDateTime ahora) {
        Comprobante c = comprobantes.findById(i.comprobanteId).orElseThrow();
        if (ResumenItem.ANULAR.equals(i.condicion)) {
            bajaDe(c).filter(b -> Comprobante.EN_CURSO.contains(b.estado)).ifPresent(b -> {
                b.estado = ComunicacionBaja.PENDIENTE;
                b.actualizadoEn = ahora;
                bajas.save(b);
                eventos.save(ComprobanteEvento.de(c, ComprobanteEvento.BAJA, c.estado, codigo, "Resumen "
                        + r.identificador + " rechazado: la baja va en el siguiente resumen"
                        + (mensaje == null || mensaje.isBlank() ? "" : ". " + mensaje), null));
            });
            return;
        }
        if (!Comprobante.EN_CURSO.contains(c.estado)) {
            return;
        }
        String anterior = c.estado;
        c.estado = Comprobante.PENDIENTE;
        c.codigoRespuesta = codigo;
        c.mensajeRespuesta = mensaje;
        c.actualizadoEn = ahora;
        comprobantes.save(c);
        eventos.save(ComprobanteEvento.de(c, ComprobanteEvento.RESUMEN, anterior, codigo, "Resumen "
                + r.identificador + " rechazado: va en el siguiente resumen"
                + (mensaje == null || mensaje.isBlank() ? "" : ". " + mensaje), null));
    }

    /** El proveedor no respondió: sigue en su estado, suma el intento y agenda el siguiente con espera creciente. */
    private void fallo(ResumenDiario r, OffsetDateTime ahora, String motivo, Map<String, String> credenciales) {
        r.intentos++;
        r.proximoIntento = ahora.plus(EnvioComprobantes.espera(r.intentos));
        r.mensajeRespuesta = EmisionComprobantes.recortar(CredencialesFacturacion.limpiar(
                "El proveedor no respondió: " + motivo, credenciales), 500);
        r.actualizadoEn = ahora;
        resumenes.save(r);
    }

    private Optional<ComunicacionBaja> bajaDe(Comprobante c) {
        return bajas.vigente(c.id);
    }

    // ---------- Consulta ----------

    /** Resúmenes de la empresa, del más reciente al más antiguo, filtrados por su fecha de referencia. */
    @Transactional(readOnly = true)
    public Pagina<ResumenVista> listar(LocalDate desde, LocalDate hasta, int pagina, int tamano) {
        int t = Math.min(Math.max(tamano, 1), 100);
        return Pagina.de(resumenes.listar(desde == null ? DESDE_SIEMPRE : desde, hasta == null ? HASTA_SIEMPRE : hasta,
                PageRequest.of(Math.max(pagina, 0), t)), this::vista);
    }

    @Transactional(readOnly = true)
    public List<ResumenVista> vistas(List<UUID> ids) {
        Map<UUID, ResumenDiario> porId = new HashMap<>();
        resumenes.findAllById(ids).forEach(r -> porId.put(r.id, r));
        return ids.stream().map(porId::get).filter(Objects::nonNull).map(this::vista).toList();
    }

    private ResumenVista vista(ResumenDiario r) {
        return new ResumenVista(r.id, r.fechaReferencia, r.identificador, r.estado, r.prueba, r.ticket, r.intentos,
                r.proximoIntento, r.codigoRespuesta, r.mensajeRespuesta,
                items.countByResumenIdAndCondicion(r.id, ResumenItem.ADICIONAR),
                items.countByResumenIdAndCondicion(r.id, ResumenItem.ANULAR), r.creadoEn, r.actualizadoEn);
    }
}
