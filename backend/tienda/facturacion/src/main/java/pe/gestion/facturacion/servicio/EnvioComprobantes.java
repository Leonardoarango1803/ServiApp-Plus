package pe.gestion.facturacion.servicio;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import pe.gestion.compartido.api.EmpresaActual;
import pe.gestion.compartido.api.SedeConsulta;
import pe.gestion.compartido.archivos.AlmacenArchivos;
import pe.gestion.compartido.contexto.ContextoEmpresa;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.persistencia.EsperaBloqueos;
import pe.gestion.facturacion.datos.Comprobante;
import pe.gestion.facturacion.datos.ComprobanteEvento;
import pe.gestion.facturacion.datos.RepositoriosComprobantes.ComprobanteCuotaRepositorio;
import pe.gestion.facturacion.datos.RepositoriosComprobantes.ComprobanteEventoRepositorio;
import pe.gestion.facturacion.datos.RepositoriosComprobantes.ComprobanteLineaRepositorio;
import pe.gestion.facturacion.datos.RepositoriosComprobantes.ComprobanteRepositorio;
import pe.gestion.facturacion.datos.VentaPorEmitir;
import pe.gestion.facturacion.proveedores.CredencialesRechazadas;
import pe.gestion.facturacion.proveedores.ProveedorFacturacion;
import pe.gestion.facturacion.proveedores.ProveedorFacturacion.Archivos;
import pe.gestion.facturacion.proveedores.ProveedorFacturacion.Documento;
import pe.gestion.facturacion.proveedores.ProveedorFacturacion.Resultado;
import pe.gestion.facturacion.proveedores.ProveedorNoDisponible;
import pe.gestion.facturacion.proveedores.RegistroProveedores;
import pe.gestion.facturacion.servicio.CuentasFacturacionServicio.CuentaActiva;

/**
 * Envío de un comprobante al proveedor (D4, D10), en su propia transacción y con su fila bloqueada
 * ({@code FOR UPDATE SKIP LOCKED}): si otro proceso lo está enviando, este no hace nada.
 * <ul>
 *   <li>Cuenta: la del comprobante mientras exista y su proveedor esté disponible; si no, la cuenta para emitir en ese
 *   momento, solo si es del mismo modo (un comprobante de prueba no pasa a producción). Sin cuenta, sigue PENDIENTE con
 *   el motivo en {@code ultimo_error}.</li>
 *   <li>Boletas y notas de crédito de boleta no se envían una por una si el proveedor espera el resumen diario de la
 *   plataforma; con un proveedor sin resumen se envían como las facturas. Una nota de crédito espera a que su
 *   comprobante quede aceptado.</li>
 *   <li>Resultado: ACEPTADO o ACEPTADO_CON_OBSERVACIONES (observaciones, hash, archivos y {@code aceptado_en});
 *   RECHAZADO (código y mensaje; final, y su venta vuelve a las ventas por emitir); EN_PROCESO queda ENVIADO con su
 *   ticket. Si el proveedor no responde ({@link ProveedorNoDisponible}) sigue PENDIENTE, suma el intento y espera
 *   1, 2, 4… minutos, hasta 60, para el siguiente.</li>
 *   <li>Cada cambio de estado, y cada intento fallido, queda en el historial ({@code comprobante_evento}). Los
 *   archivos (XML, constancia y PDF) se guardan con {@link AlmacenArchivos} en la carpeta privada de la empresa.</li>
 * </ul>
 */
@Service
public class EnvioComprobantes {

    private static final Logger LOG = LoggerFactory.getLogger(EnvioComprobantes.class);
    public static final long ESPERA_MAXIMA_MINUTOS = 60;
    /** Minutos hasta la primera consulta del ticket de un comprobante ENVIADO. */
    public static final long CONSULTA_TICKET_MINUTOS = 1;
    private static final Set<String> RESULTADOS = Set.of(ProveedorFacturacion.ACEPTADO,
            ProveedorFacturacion.ACEPTADO_CON_OBSERVACIONES, ProveedorFacturacion.RECHAZADO,
            ProveedorFacturacion.EN_PROCESO);

    private final ComprobanteRepositorio comprobantes;
    private final ComprobanteLineaRepositorio lineas;
    private final ComprobanteCuotaRepositorio cuotas;
    private final ComprobanteEventoRepositorio eventos;
    private final CuentasFacturacionServicio cuentas;
    private final RegistroProveedores registro;
    private final LlamadasProveedor llamadas;
    private final EmpresaActual empresa;
    private final SedeConsulta sedes;
    private final SeriesFacturacionServicio series;
    private final AlmacenArchivos almacen;
    private final EmisionComprobantes emision;
    // Agente D: las notas pendientes de un comprobante rechazado quedan ANULADO.
    private final NotasCredito notas;

    @PersistenceContext
    private EntityManager em;

    EnvioComprobantes(ComprobanteRepositorio comprobantes, ComprobanteLineaRepositorio lineas,
                      ComprobanteCuotaRepositorio cuotas, ComprobanteEventoRepositorio eventos,
                      CuentasFacturacionServicio cuentas, RegistroProveedores registro, LlamadasProveedor llamadas,
                      EmpresaActual empresa, SedeConsulta sedes, SeriesFacturacionServicio series,
                      AlmacenArchivos almacen, EmisionComprobantes emision, NotasCredito notas) {
        this.comprobantes = comprobantes;
        this.lineas = lineas;
        this.cuotas = cuotas;
        this.eventos = eventos;
        this.cuentas = cuentas;
        this.registro = registro;
        this.llamadas = llamadas;
        this.empresa = empresa;
        this.sedes = sedes;
        this.series = series;
        this.almacen = almacen;
        this.emision = emision;
        this.notas = notas;
    }

    /** Espera antes del siguiente intento tras {@code intentos} fallidos: 2^(intentos−1) minutos, hasta 60. */
    public static Duration espera(int intentos) {
        int n = Math.max(1, intentos);
        long minutos = n > 7 ? ESPERA_MAXIMA_MINUTOS : Math.min(1L << (n - 1), ESPERA_MAXIMA_MINUTOS);
        return Duration.ofMinutes(minutos);
    }

    /**
     * Envía el comprobante si sigue PENDIENTE y nadie más lo tiene bloqueado. {@code origen} es ENVIO (el primero o el
     * programado) o REENVIO (pedido por un usuario). Devuelve el estado en que quedó, o vacío si no se envió (otro
     * proceso lo tenía, ya no estaba PENDIENTE, espera el resumen diario o, si es nota, a su comprobante).
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Optional<String> enviar(UUID id, OffsetDateTime ahora, String origen) {
        Optional<Comprobante> bloqueado = comprobantes.pendienteBloqueado(id);
        if (bloqueado.isEmpty()) {
            return Optional.empty();
        }
        Comprobante c = bloqueado.get();
        if (esperaSuReferencia(c)) {
            return Optional.empty();
        }
        Optional<CuentaActiva> cuenta;
        try {
            cuenta = cuentaPara(c);
        } catch (ErrorNegocio e) {
            return Optional.of(sinCuenta(c, ahora, e.getMessage()));
        }
        if (cuenta.isEmpty()) {
            return Optional.of(sinCuenta(c, ahora, "No hay una cuenta activa del proveedor para enviar el comprobante"));
        }
        CuentaActiva cta = cuenta.get();
        ProveedorFacturacion impl = registro.disponible(cta.proveedor()).map(RegistroProveedores.Disponible::implementacion)
                .orElse(null);
        if (impl == null) {
            return Optional.of(sinCuenta(c, ahora, "El proveedor " + cta.proveedor() + " no está disponible"));
        }
        if (c.deResumen() && resumenPorPlataforma(cta.proveedor(), impl)) {
            return Optional.empty();
        }
        if (!cta.id().equals(c.cuentaId)) {
            c.cuentaId = cta.id();
            c.proveedor = cta.proveedor();
        }
        Map<String, String> credenciales = cta.credenciales();
        Documento documento = documento(c);
        // La respuesta del proveedor se guarda aunque haya que esperar a otra operación.
        EsperaBloqueos.sinLimite(em);
        try {
            Resultado r = llamadas.ejecutar(() -> impl.enviar(credenciales, cta.modo(), documento));
            aplicarResultado(c, r, origen, ahora, credenciales);
        } catch (ProveedorNoDisponible e) {
            fallo(c, ahora, origen, "El proveedor no respondió: " + e.getMessage(), credenciales);
        } catch (CredencialesRechazadas e) {
            fallo(c, ahora, origen, "El proveedor rechazó las credenciales de la cuenta: " + e.getMessage(),
                    credenciales);
        } catch (ErrorNegocio e) {
            fallo(c, ahora, origen, e.getMessage(), credenciales);
        }
        return Optional.of(c.estado);
    }

    /**
     * Aplica la respuesta del proveedor a un envío o a la consulta de un ticket ({@code origen} ENVIO, REENVIO o
     * CONSULTA): cambia el estado, guarda la respuesta y los archivos y registra el evento. Un rechazo devuelve la
     * venta a las ventas por emitir. Un resultado desconocido se trata como falta de respuesta.
     */
    @Transactional
    public void aplicarResultado(Comprobante c, Resultado r, String origen, OffsetDateTime ahora,
                                 Map<String, String> credenciales) {
        String anterior = c.estado;
        String estado = r == null ? null : r.estado();
        if (estado == null || !RESULTADOS.contains(estado)) {
            fallo(c, ahora, origen, "Respuesta desconocida del proveedor: " + estado, credenciales);
            return;
        }
        String mensaje = recortar(CredencialesFacturacion.limpiar(r.mensaje(), credenciales), 500);
        c.intentos++;
        c.ultimoError = null;
        c.actualizadoEn = ahora;
        switch (estado) {
            case ProveedorFacturacion.ACEPTADO, ProveedorFacturacion.ACEPTADO_CON_OBSERVACIONES -> {
                c.estado = estado;
                c.codigoRespuesta = recortar(r.codigo(), 10);
                c.mensajeRespuesta = mensaje;
                c.observaciones = r.observaciones() == null ? new ArrayList<>() : new ArrayList<>(r.observaciones());
                if (r.hash() != null) {
                    c.hash = recortar(r.hash(), 100);
                }
                c.aceptadoEn = ahora;
                c.ticket = null;
                c.proximoIntento = null;
                guardarArchivos(c, r.archivos());
            }
            case ProveedorFacturacion.RECHAZADO -> {
                c.estado = Comprobante.RECHAZADO;
                c.codigoRespuesta = recortar(r.codigo(), 10);
                c.mensajeRespuesta = mensaje;
                if (r.hash() != null) {
                    c.hash = recortar(r.hash(), 100);
                }
                c.ticket = null;
                c.proximoIntento = null;
                guardarArchivos(c, r.archivos());
                emision.ventaSinComprobante(c, VentaPorEmitir.RECHAZADO);
                notas.referenciaSinValidez(c);
            }
            case ProveedorFacturacion.EN_PROCESO -> {
                c.estado = Comprobante.ENVIADO;
                c.ticket = recortar(r.ticket(), 100);
                c.mensajeRespuesta = mensaje;
                c.proximoIntento = ahora.plusMinutes(CONSULTA_TICKET_MINUTOS);
            }
            default -> throw new IllegalStateException(estado);
        }
        comprobantes.save(c);
        eventos.save(ComprobanteEvento.de(c, origen, anterior, c.codigoRespuesta, detalle(c, mensaje), null));
    }

    /**
     * Comprobante en el modelo del proveedor: emisor (RUC y razón social de la empresa, dirección y código de
     * establecimiento de la sede), cliente, líneas, cuotas y, en una nota de crédito, su referencia.
     */
    @Transactional(readOnly = true)
    public Documento documento(Comprobante c) {
        EmpresaActual.Datos datos = empresa.datos();
        ProveedorFacturacion.Emisor emisor = new ProveedorFacturacion.Emisor(datos.ruc(), datos.razonSocial(),
                sedes.direccion(c.sedeId), series.codigoEstablecimiento(c.sedeId)
                        .orElse(SeriesFacturacionServicio.DOMICILIO_FISCAL));
        ProveedorFacturacion.Cliente cliente = new ProveedorFacturacion.Cliente(c.clienteTipoDocumento,
                c.clienteNumeroDocumento, c.clienteNombre, c.clienteDireccion);
        List<ProveedorFacturacion.Linea> ls = lineas.findByComprobanteIdOrderByOrdenAsc(c.id).stream()
                .map(l -> new ProveedorFacturacion.Linea(l.orden, l.codigo, l.descripcion, l.unidadSunat, l.cantidad,
                        l.precioUnitario, l.valorUnitario, l.codigoAfectacion, l.valorVenta, l.igv, l.importe))
                .toList();
        List<ProveedorFacturacion.Cuota> qs = cuotas.findByComprobanteIdOrderByNumeroAsc(c.id).stream()
                .map(q -> new ProveedorFacturacion.Cuota(q.numero, q.monto, q.vencimiento)).toList();
        ProveedorFacturacion.Referencia referencia = c.referenciaId == null ? null
                : comprobantes.findById(c.referenciaId).map(r -> new ProveedorFacturacion.Referencia(r.tipoSunat,
                        r.serie, r.numero, c.motivoNotaCodigo, c.motivoNota)).orElse(null);
        return new Documento(c.tipoSunat, c.serie, c.numero, c.fechaEmision, emisor, cliente, c.moneda, c.tasaIgv, ls,
                c.gravadas, c.exoneradas, c.inafectas, c.igv, c.total, c.formaPago, c.montoPendiente, qs, referencia);
    }

    // ---------- Internos ----------

    /** Una nota de crédito se envía solo con su comprobante aceptado. */
    private boolean esperaSuReferencia(Comprobante c) {
        if (!Comprobante.NOTA_CREDITO.equals(c.tipo)) {
            return false;
        }
        return c.referenciaId == null || comprobantes.findById(c.referenciaId).map(r -> !r.aceptado()).orElse(true);
    }

    private boolean resumenPorPlataforma(String proveedor, ProveedorFacturacion impl) {
        return registro.catalogo(proveedor).map(p -> p.resumenPorPlataforma()).orElse(impl.resumenPorPlataforma());
    }

    private Optional<CuentaActiva> cuentaPara(Comprobante c) {
        Optional<CuentaActiva> propia = cuentas.cuenta(c.cuentaId)
                .filter(x -> registro.disponible(x.proveedor()).isPresent());
        if (propia.isPresent()) {
            return propia;
        }
        return cuentas.cuentaParaEmitir().filter(x -> x.prueba() == c.prueba);
    }

    /** Sin cuenta o proveedor para enviar: sigue PENDIENTE con el motivo, sin contar un intento al proveedor. */
    private String sinCuenta(Comprobante c, OffsetDateTime ahora, String motivo) {
        c.ultimoError = recortar(motivo, 500);
        c.actualizadoEn = ahora;
        comprobantes.save(c);
        return c.estado;
    }

    /** El proveedor no respondió: sigue PENDIENTE, suma el intento y agenda el siguiente con espera creciente. */
    private void fallo(Comprobante c, OffsetDateTime ahora, String origen, String motivo,
                       Map<String, String> credenciales) {
        c.intentos++;
        c.proximoIntento = ahora.plus(espera(c.intentos));
        c.ultimoError = recortar(CredencialesFacturacion.limpiar(motivo, credenciales), 500);
        c.actualizadoEn = ahora;
        comprobantes.save(c);
        eventos.save(ComprobanteEvento.de(c, origen, c.estado, null, "Intento " + c.intentos + " sin respuesta: "
                + c.ultimoError, null));
    }

    private static String detalle(Comprobante c, String mensaje) {
        StringBuilder sb = new StringBuilder(switch (c.estado) {
            case Comprobante.ACEPTADO -> "Aceptado";
            case Comprobante.ACEPTADO_CON_OBSERVACIONES -> "Aceptado con observaciones";
            case Comprobante.RECHAZADO -> "Rechazado";
            case Comprobante.ENVIADO -> "Recibido por el proveedor, ticket " + c.ticket;
            default -> c.estado;
        });
        if (mensaje != null && !mensaje.isBlank()) {
            sb.append(": ").append(mensaje);
        }
        if (c.observaciones != null && !c.observaciones.isEmpty()) {
            sb.append(". Observaciones: ").append(String.join("; ", c.observaciones));
        }
        return sb.toString();
    }

    /** Guarda el XML, la constancia (CDR) y el PDF que entregó el proveedor; un fallo de disco no detiene el envío. */
    private void guardarArchivos(Comprobante c, Archivos archivos) {
        if (archivos == null) {
            return;
        }
        c.xmlRuta = guardar(c, "facturacion/xml", "xml", archivos.xml(), c.xmlRuta);
        c.cdrRuta = guardar(c, "facturacion/cdr", "xml", archivos.cdr(), c.cdrRuta);
        c.pdfRuta = guardar(c, "facturacion/pdf", "pdf", archivos.pdf(), c.pdfRuta);
    }

    private String guardar(Comprobante c, String carpeta, String extension, byte[] contenido, String anterior) {
        if (contenido == null || contenido.length == 0) {
            return anterior;
        }
        try {
            String ruta = almacen.guardar(ContextoEmpresa.requerida(), carpeta, extension, contenido);
            if (anterior != null) {
                almacen.eliminar(anterior);
            }
            return ruta;
        } catch (RuntimeException e) {
            LOG.warn("No se pudo guardar un archivo del comprobante {}: {}", c.numeroCompleto(), e.getMessage());
            return anterior;
        }
    }

    private static String recortar(String s, int max) {
        return EmisionComprobantes.recortar(s, max);
    }
}
