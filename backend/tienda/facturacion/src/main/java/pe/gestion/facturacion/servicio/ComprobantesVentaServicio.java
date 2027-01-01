package pe.gestion.facturacion.servicio;

import java.util.Collection;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.compartido.api.AccesoModulo;
import pe.gestion.compartido.api.ComprobantesVenta;
import pe.gestion.compartido.api.Parametros;
import pe.gestion.compartido.api.VentasComprobante;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.facturacion.datos.Comprobante;
import pe.gestion.facturacion.datos.RepositoriosComprobantes.ComprobanteRepositorio;
import pe.gestion.facturacion.datos.RepositoriosConfiguracionFacturacion.CuentaFacturacionRepositorio;
import pe.gestion.facturacion.servicio.EmisionComprobantes.Emision;

/**
 * Comprobante de las ventas detalladas (D1): ventas llama a {@link #alConfirmar} al final de la confirmación, en su
 * transacción, y un {@link ErrorNegocio} revierte la venta entera. Con el módulo FACTURACION sin acceso efectivo en la
 * empresa no hace nada: la venta se registra sin comprobante. Tampoco hace nada mientras la empresa no haya conectado
 * nunca una cuenta del proveedor (ni reglas, ni ventas por emitir): el módulo viene en los planes y una tienda que no
 * factura electrónicamente vende como antes. Desde la primera cuenta conectada, aunque después se elimine, rige todo.
 * <p>
 * Forma de emisión ({@code EMISION_COMPROBANTES} de la sede de la venta): en {@code CADA_VENTA} (por defecto) una venta
 * sin comprobante pedido lleva BOLETA y pedir NINGUNO responde 422 {@code COMPROBANTE_REQUERIDO}; en {@code A_PEDIDO}
 * sin pedido o con NINGUNO la venta queda sin comprobante, y puede pedirlo después
 * ({@link EmisionDeVentas#emitirDespues}).
 * Si falta la cuenta del proveedor o la serie de la sede, la venta se registra sin comprobante y queda en las ventas por
 * emitir.
 */
@Service
public class ComprobantesVentaServicio implements ComprobantesVenta {

    public static final String CADA_VENTA = "CADA_VENTA";
    public static final String A_PEDIDO = "A_PEDIDO";

    private final AccesoModulo acceso;
    private final VentasComprobante ventas;
    private final Parametros parametros;
    private final EmisionComprobantes emision;
    private final EmisionDeVentas deVentas;
    private final CuentaFacturacionRepositorio cuentas;
    private final NotasCredito notas;
    private final ComprobanteRepositorio comprobantes;

    ComprobantesVentaServicio(AccesoModulo acceso, VentasComprobante ventas, Parametros parametros,
                              EmisionComprobantes emision, EmisionDeVentas deVentas,
                              CuentaFacturacionRepositorio cuentas, NotasCredito notas,
                              ComprobanteRepositorio comprobantes) {
        this.comprobantes = comprobantes;
        this.cuentas = cuentas;
        this.notas = notas;
        this.acceso = acceso;
        this.ventas = ventas;
        this.parametros = parametros;
        this.emision = emision;
        this.deVentas = deVentas;
    }

    @Override
    @Transactional
    public void alConfirmar(UUID ventaId, String tipoPedido) {
        if (!acceso.activo(Modulos.FACTURACION) || cuentas.count() == 0) {
            return;
        }
        VentasComprobante.Venta v = ventas.venta(ventaId)
                .orElseThrow(() -> new IllegalStateException("No se encontró la venta confirmada " + ventaId));
        String tipo = tipoAlConfirmar(v.sedeId(), tipoPedido);
        if (tipo == null) {
            return;
        }
        Emision e = emision.emitir(deVentas.solicitud(v, tipo));
        if (!e.emitido()) {
            emision.porEmitir(v.id(), v.sedeId(), v.numero(), tipo, e.faltante(), EmisionDeVentas.fecha(v), v.total(),
                    v.cliente() == null ? null : v.cliente().nombre());
        }
    }

    /**
     * La venta se anuló: sale de las ventas por emitir y, si tiene una boleta o factura vigente, se emite su nota de
     * crédito por anulación ({@link NotasCredito#alAnular}). Sin serie de notas de crédito en la sede responde 422
     * {@code SIN_SERIE_NOTA_CREDITO} y la anulación se revierte.
     */
    @Override
    @Transactional
    public void alAnular(UUID ventaId) {
        if (!acceso.activo(Modulos.FACTURACION) || cuentas.count() == 0) {
            return;
        }
        notas.alAnular(ventaId);
    }

    /**
     * Se registró una devolución parcial: con una boleta o factura vigente, se emite su nota de crédito por devolución
     * ({@link NotasCredito#alDevolver}); 422 {@code SIN_SERIE_NOTA_CREDITO} o {@code NOTA_EXCEDE_COMPROBANTE} revierten
     * la devolución.
     */
    @Override
    @Transactional
    public void alDevolver(UUID ventaId, UUID devolucionId) {
        if (!acceso.activo(Modulos.FACTURACION) || cuentas.count() == 0) {
            return;
        }
        notas.alDevolver(ventaId, devolucionId);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, String> numeros(Collection<UUID> ventaIds) {
        if (ventaIds.isEmpty() || !acceso.activo(Modulos.FACTURACION)) {
            return Map.of();
        }
        Map<UUID, String> numeros = new HashMap<>();
        comprobantes.numerosDeVentas(ventaIds).forEach(f -> numeros.put((UUID) f[0], f[1] + "-" + f[2]));
        return numeros;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<UUID> ventaDe(String serie, long numero) {
        return acceso.activo(Modulos.FACTURACION)
                ? comprobantes.findBySerieAndNumero(serie, numero).map(c -> c.ventaId) : Optional.empty();
    }

    // ---------- Internos ----------

    /** Tipo a emitir al confirmar, o nulo si la venta queda sin comprobante (A_PEDIDO sin pedirlo). */
    private String tipoAlConfirmar(UUID sedeId, String tipoPedido) {
        boolean aPedido = A_PEDIDO.equals(parametros.valor(Parametros.EMISION_COMPROBANTES, sedeId)
                .map(x -> x.trim().toUpperCase(Locale.ROOT)).orElse(CADA_VENTA));
        if (tipoPedido == null) {
            return aPedido ? null : Comprobante.BOLETA;
        }
        if (NINGUNO.equals(tipoPedido)) {
            if (aPedido) {
                return null;
            }
            throw ErrorNegocio.regla("COMPROBANTE_REQUERIDO",
                    "La empresa emite un comprobante por cada venta: pida BOLETA o FACTURA");
        }
        return tipoPedido;
    }
}
