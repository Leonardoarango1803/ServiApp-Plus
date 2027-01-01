package pe.gestion.ventas.servicio;

import static pe.gestion.compartido.api.FuenteReporte.DECIMAL;
import static pe.gestion.compartido.api.FuenteReporte.DINERO;
import static pe.gestion.compartido.api.FuenteReporte.ENTERO;
import static pe.gestion.compartido.api.FuenteReporte.FECHA;
import static pe.gestion.compartido.api.FuenteReporte.TEXTO;

import java.util.List;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import pe.gestion.compartido.api.FuenteReporte;
import pe.gestion.compartido.api.FuenteReporte.Campo;
import pe.gestion.compartido.seguridad.Modulos;

/**
 * Fuentes de reportes del módulo de ventas (vistas de {@code V1_27__rpt_ventas.sql}, con canal y campaña en V1_44 y
 * devoluciones en V1_56): las líneas devueltas restan en la fecha de su devolución, con tipo DEVOLUCION. En
 * {@code VENTAS_LINEAS} (V1_85) una línea sin costo trae vacíos el costo y el margen, y su venta neta en
 * {@code ventaSinCosto}.
 */
@Configuration
class FuentesReporteVentas {

    static final String GRUPO = "Ventas";
    static final String GRUPO_COBRANZAS = "Gastos y cobranzas";
    static final String VER = "VENTAS:VER";
    static final List<String> CANALES = List.of("MOSTRADOR", "WHATSAPP", "WEB");

    @Bean
    FuenteReporte fuenteVentasLineas() {
        return new FuenteReporte.Simple("VENTAS_LINEAS", "Líneas vendidas", GRUPO, Modulos.VENTAS, VER,
                "rpt_ventas_lineas", "fecha", "sede_id", List.of(
                new Campo("fecha", "Fecha", FECHA, "fecha"),
                new Campo("hora", "Hora", TEXTO, "hora"),
                new Campo("sede", "Sede", TEXTO, "sede"),
                new Campo("numero", "Número", ENTERO, "numero"),
                new Campo("cliente", "Cliente", TEXTO, "cliente"),
                new Campo("clienteDocumento", "Documento del cliente", TEXTO, "cliente_documento"),
                new Campo("productoCodigo", "Código", TEXTO, "producto_codigo"),
                new Campo("producto", "Producto", TEXTO, "producto"),
                new Campo("categoria", "Categoría", TEXTO, "categoria"),
                new Campo("unidad", "Unidad", TEXTO, "unidad"),
                new Campo("cantidad", "Cantidad", DECIMAL, "cantidad"),
                new Campo("precioUnitario", "Precio unitario", DINERO, "precio_unitario"),
                new Campo("ventaBruta", "Venta bruta", DINERO, "venta_bruta"),
                new Campo("descuento", "Descuento", DINERO, "descuento"),
                new Campo("origenDescuento", "Origen del descuento", TEXTO, "origen_descuento",
                        List.of("PROMOCION", "PERSONAL", "MANUAL", "NINGUNO")),
                new Campo("promocion", "Promoción", TEXTO, "promocion"),
                new Campo("cupon", "Cupón", TEXTO, "cupon"),
                new Campo("cuponProrrateado", "Cupón prorrateado", DINERO, "cupon_prorrateado"),
                new Campo("ventaNeta", "Venta neta", DINERO, "venta_neta"),
                new Campo("costo", "Costo", DINERO, "costo").deCosto(),
                new Campo("margen", "Margen", DINERO, "margen").deCosto(),
                // Cambio margen-reportes-sin-costo: costo y margen vienen vacíos en las líneas sin costo. Solo sirve
                // para leer el margen, así que se reserva con él (D6).
                new Campo("ventaSinCosto", "Venta sin costo", DINERO, "venta_sin_costo").deCosto(),
                new Campo("canal", "Canal", TEXTO, "canal", CANALES),
                new Campo("campana", "Campaña", TEXTO, "campana"),
                new Campo("tipo", "Tipo", TEXTO, "tipo", List.of("VENTA", "DEVOLUCION"))));
    }

    @Bean
    FuenteReporte fuenteVentasDevoluciones() {
        return new FuenteReporte.Simple("VENTAS_DEVOLUCIONES", "Devoluciones de ventas", GRUPO, Modulos.VENTAS, VER,
                "rpt_ventas_devoluciones", "fecha", "sede_id", List.of(
                new Campo("fecha", "Fecha", FECHA, "fecha"),
                new Campo("hora", "Hora", TEXTO, "hora"),
                new Campo("sede", "Sede", TEXTO, "sede"),
                new Campo("numero", "Número de venta", ENTERO, "numero"),
                new Campo("fechaVenta", "Fecha de la venta", FECHA, "fecha_venta"),
                new Campo("estadoVenta", "Estado de la venta", TEXTO, "estado_venta",
                        List.of("CONFIRMADA", "DEVUELTA", "ANULADA")),
                new Campo("cliente", "Cliente", TEXTO, "cliente"),
                new Campo("clienteDocumento", "Documento del cliente", TEXTO, "cliente_documento"),
                new Campo("productoCodigo", "Código", TEXTO, "producto_codigo"),
                new Campo("producto", "Producto", TEXTO, "producto"),
                new Campo("categoria", "Categoría", TEXTO, "categoria"),
                new Campo("cantidad", "Cantidad", DECIMAL, "cantidad"),
                new Campo("importe", "Importe", DINERO, "importe"),
                new Campo("motivo", "Motivo", TEXTO, "motivo"),
                new Campo("canal", "Canal", TEXTO, "canal", CANALES)));
    }

    @Bean
    FuenteReporte fuenteVentas() {
        return new FuenteReporte.Simple("VENTAS", "Ventas", GRUPO, Modulos.VENTAS, VER, "rpt_ventas", "fecha", "sede_id",
                List.of(new Campo("fecha", "Fecha", FECHA, "fecha"),
                        new Campo("hora", "Hora", TEXTO, "hora"),
                        new Campo("sede", "Sede", TEXTO, "sede"),
                        new Campo("numero", "Número", ENTERO, "numero"),
                        new Campo("cliente", "Cliente", TEXTO, "cliente"),
                        new Campo("clienteDocumento", "Documento del cliente", TEXTO, "cliente_documento"),
                        new Campo("estado", "Estado", TEXTO, "estado", List.of("CONFIRMADA", "DEVUELTA", "ANULADA")),
                        new Campo("subtotal", "Subtotal", DINERO, "subtotal"),
                        new Campo("descuento", "Descuento", DINERO, "descuento"),
                        new Campo("cupon", "Cupón", TEXTO, "cupon"),
                        new Campo("descuentoCupon", "Descuento del cupón", DINERO, "descuento_cupon"),
                        new Campo("total", "Total", DINERO, "total"),
                        new Campo("motivoAnulacion", "Motivo de anulación", TEXTO, "motivo_anulacion"),
                        new Campo("cargoEnvio", "Cargo de envío", DINERO, "cargo_envio"),
                        new Campo("origen", "Origen", TEXTO, "origen", List.of("MOSTRADOR", "WEB")),
                        new Campo("canal", "Canal", TEXTO, "canal", CANALES),
                        new Campo("devuelto", "Devuelto", DINERO, "devuelto")));
    }

    @Bean
    FuenteReporte fuenteVentasPagos() {
        return new FuenteReporte.Simple("VENTAS_PAGOS", "Pagos de ventas", GRUPO, Modulos.VENTAS, VER,
                "rpt_ventas_pagos", "fecha", "sede_id", List.of(
                new Campo("fecha", "Fecha", FECHA, "fecha"),
                new Campo("sede", "Sede", TEXTO, "sede"),
                new Campo("origen", "Origen", TEXTO, "origen", List.of("DETALLADA", "REPORTE_DIARIO")),
                new Campo("numero", "Número de venta", ENTERO, "numero"),
                new Campo("medioPago", "Medio de pago", TEXTO, "medio_pago"),
                new Campo("monto", "Monto", DINERO, "monto")));
    }

    @Bean
    FuenteReporte fuenteCuentasCobrar() {
        return new FuenteReporte.Simple("CUENTAS_POR_COBRAR", "Cuentas por cobrar", GRUPO_COBRANZAS, Modulos.VENTAS,
                VER, "rpt_cuentas_cobrar", "emision", "sede_id", List.of(
                new Campo("cliente", "Cliente", TEXTO, "cliente"),
                new Campo("clienteDocumento", "Documento del cliente", TEXTO, "cliente_documento"),
                new Campo("ventaNumero", "Número de venta", ENTERO, "venta_numero"),
                new Campo("sede", "Sede", TEXTO, "sede"),
                new Campo("emision", "Emisión", FECHA, "emision"),
                new Campo("vencimiento", "Vencimiento", FECHA, "vencimiento"),
                new Campo("monto", "Monto", DINERO, "monto"),
                new Campo("saldo", "Saldo", DINERO, "saldo"),
                new Campo("estado", "Estado", TEXTO, "estado", List.of("PENDIENTE", "PAGADA", "ANULADA")),
                new Campo("diasAtraso", "Días de atraso", ENTERO, "dias_atraso")));
    }

    @Bean
    FuenteReporte fuenteCobros() {
        return new FuenteReporte.Simple("COBROS", "Cobros", GRUPO_COBRANZAS, Modulos.VENTAS, VER, "rpt_cobros",
                "fecha", "sede_id", List.of(
                new Campo("cliente", "Cliente", TEXTO, "cliente"),
                new Campo("clienteDocumento", "Documento del cliente", TEXTO, "cliente_documento"),
                new Campo("fecha", "Fecha", FECHA, "fecha"),
                new Campo("sede", "Sede", TEXTO, "sede"),
                new Campo("medioPago", "Medio de pago", TEXTO, "medio_pago"),
                new Campo("monto", "Monto", DINERO, "monto"),
                new Campo("estado", "Estado", TEXTO, "estado", List.of("VIGENTE", "ANULADO"))));
    }

}
