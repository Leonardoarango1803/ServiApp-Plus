package pe.gestion.facturacion.servicio;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.compartido.api.SedeConsulta;
import pe.gestion.compartido.api.VentasComprobante;
import pe.gestion.compartido.auditoria.Accion;
import pe.gestion.compartido.auditoria.Cambios;
import pe.gestion.compartido.auditoria.RegistroAuditoria;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.facturacion.datos.Comprobante;
import pe.gestion.facturacion.datos.RepositoriosComprobantes.ComprobanteRepositorio;
import pe.gestion.facturacion.servicio.EmisionComprobantes.Cliente;
import pe.gestion.facturacion.servicio.EmisionComprobantes.Emision;

/**
 * Comprobante de una venta armado con los datos que da ventas ({@link VentasComprobante}): la solicitud de emisión
 * que usan la confirmación ({@link ComprobantesVentaServicio#alConfirmar}) y la emisión posterior desde la venta.
 * Separado de {@link ComprobantesVentaServicio} para que el controlador no dependa del bean que ventas llama (y que
 * sus pruebas reemplazan).
 */
@Service
public class EmisionDeVentas {

    private static final String ANULADA = "ANULADA";

    private final VentasComprobante ventas;
    private final EmisionComprobantes emision;
    private final ComprobanteRepositorio comprobantes;
    private final SedeConsulta sedes;
    private final RegistroAuditoria auditoria;

    EmisionDeVentas(VentasComprobante ventas, EmisionComprobantes emision, ComprobanteRepositorio comprobantes,
                    SedeConsulta sedes, RegistroAuditoria auditoria) {
        this.ventas = ventas;
        this.emision = emision;
        this.comprobantes = comprobantes;
        this.sedes = sedes;
        this.auditoria = auditoria;
    }

    /**
     * Emite después el comprobante de una venta sin comprobante vigente: por emitir (sin cuenta o serie al
     * confirmarse, o sin pedirlo en A_PEDIDO), o con su comprobante rechazado o dado de baja. Exige estar dentro del
     * plazo de envío contado desde la fecha de la venta (422 {@code FUERA_DE_PLAZO}) y las mismas reglas; la fecha de
     * emisión es la de la venta. 404 si la venta no existe o es de una sede sin acceso; 409
     * {@code COMPROBANTE_VIGENTE} si ya tiene uno válido y 409 {@code VENTA_ANULADA} si se anuló. Sin cuenta o serie
     * responde 422 {@code SIN_CUENTA} o {@code SIN_SERIE}.
     */
    @Transactional
    public Comprobante emitirDespues(UUID ventaId, String tipoTexto) {
        String tipo = tipoPedido(tipoTexto);
        VentasComprobante.Venta v = ventas.venta(ventaId).filter(x -> sedes.tieneAcceso(x.sedeId()))
                .orElseThrow(() -> ErrorNegocio.noEncontrado("No existe la venta " + ventaId));
        if (ANULADA.equals(v.estado())) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "VENTA_ANULADA", "La venta está anulada: no lleva comprobante");
        }
        comprobantes.vigenteDeVenta(v.id()).ifPresent(c -> {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "COMPROBANTE_VIGENTE", "La venta ya tiene el comprobante "
                    + c.numeroCompleto() + " vigente").con("comprobanteId", c.id).con("numero", c.numeroCompleto());
        });
        LocalDate fecha = fecha(v);
        if (!emision.dentroDelPlazo(fecha)) {
            throw fueraDePlazo(emision.vencimientoEnvio(fecha));
        }
        Emision e = emision.emitir(solicitud(v, tipo));
        if (!e.emitido()) {
            throw faltante(e.faltante());
        }
        Comprobante c = e.comprobante();
        auditoria.accion(Accion.de(Modulos.FACTURACION, "FACTURACION.COMPROBANTE_EMITIDO", "COMPROBANTE", c.id)
                .sede(c.sedeId)
                .cambios(Cambios.nuevos().de("estado", null, c.estado))
                .detalle("numero", c.numeroCompleto()).detalle("tipo", c.tipo).detalle("origen", c.origen)
                .detalle("ventaId", c.ventaId).detalle("total", c.total));
        return c;
    }

    // ---------- Internos ----------

    static String tipoPedido(String tipo) {
        String t = tipo == null ? "" : tipo.trim().toUpperCase(Locale.ROOT);
        if (!Comprobante.BOLETA.equals(t) && !Comprobante.FACTURA.equals(t)) {
            throw ErrorNegocio.validacion("tipo", "El comprobante es BOLETA o FACTURA");
        }
        return t;
    }

    static ErrorNegocio fueraDePlazo(LocalDate vencimiento) {
        return ErrorNegocio.regla("FUERA_DE_PLAZO", "El plazo de envío del comprobante venció el " + vencimiento)
                .con("vencimiento", vencimiento.toString());
    }

    static ErrorNegocio faltante(String motivo) {
        return "SIN_CUENTA".equals(motivo)
                ? ErrorNegocio.regla("SIN_CUENTA", "La empresa no tiene una cuenta activa del proveedor de facturación")
                : ErrorNegocio.regla("SIN_SERIE", "La sede no tiene una serie activa para ese comprobante o su código "
                        + "de establecimiento");
    }

    static LocalDate fecha(VentasComprobante.Venta v) {
        return v.fechaHora().atZoneSameInstant(Fechas.ZONA).toLocalDate();
    }

    private static Cliente cliente(VentasComprobante.Venta v) {
        VentasComprobante.Cliente c = v.cliente();
        if (c == null) {
            return Cliente.varios();
        }
        String tipo = EmisionComprobantes.tipoDocumentoSunat(c.tipoDocumento());
        String numero = c.numeroDocumento() == null ? null : c.numeroDocumento().trim();
        if (numero == null || numero.isBlank()) {
            tipo = Comprobante.SIN_DOCUMENTO;
        }
        return new Cliente(c.id(), tipo, numero, c.nombre());
    }

    EmisionComprobantes.Solicitud solicitud(VentasComprobante.Venta v, String tipo) {
        List<CalculoComprobante.Entrada> lineas = v.lineas().stream().map(l -> new CalculoComprobante.Entrada(
                l.ventaLineaId(), l.productoId(), l.codigo(), l.descripcion(),
                l.servicio() ? EmisionComprobantes.UNIDAD_SERVICIO
                        : emision.unidadSunat(l.unidad()).orElse(EmisionComprobantes.UNIDAD_BIENES),
                l.cantidad(), l.importe(), l.afectacion())).toList();
        BigDecimal aCuenta = v.aCuenta() == null ? BigDecimal.ZERO : v.aCuenta();
        return new EmisionComprobantes.Solicitud(v.sedeId(), tipo, Comprobante.VENTA, v.id(), fecha(v), cliente(v),
                lineas, v.total(), aCuenta, v.vencimientoCuenta());
    }
}
