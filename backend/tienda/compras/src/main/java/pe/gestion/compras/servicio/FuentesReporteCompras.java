package pe.gestion.compras.servicio;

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

/** Fuentes de reportes del módulo de compras (vistas de {@code V1_29__rpt_compras.sql}). */
@Configuration
class FuentesReporteCompras {

    static final String GRUPO = "Compras";
    static final String VER = "COMPRAS:VER";

    @Bean
    FuenteReporte fuenteComprasLineas() {
        return new FuenteReporte.Simple("COMPRAS_LINEAS", "Líneas compradas", GRUPO, Modulos.COMPRAS, VER,
                "rpt_compras_lineas", "fecha", "sede_id", List.of(
                new Campo("fecha", "Fecha", FECHA, "fecha"),
                new Campo("sede", "Sede", TEXTO, "sede"),
                new Campo("proveedor", "Proveedor", TEXTO, "proveedor"),
                new Campo("proveedorDocumento", "Documento del proveedor", TEXTO, "proveedor_documento"),
                new Campo("tipoComprobante", "Tipo de comprobante", TEXTO, "tipo_comprobante"),
                new Campo("comprobante", "Comprobante", TEXTO, "comprobante"),
                new Campo("estado", "Estado", TEXTO, "estado"),
                new Campo("productoCodigo", "Código", TEXTO, "producto_codigo"),
                new Campo("producto", "Producto", TEXTO, "producto"),
                new Campo("descripcion", "Descripción", TEXTO, "descripcion"),
                new Campo("categoria", "Categoría", TEXTO, "categoria"),
                new Campo("cantidad", "Cantidad", DECIMAL, "cantidad"),
                new Campo("costoUnitario", "Costo unitario", DINERO, "costo_unitario"),
                new Campo("importe", "Importe", DINERO, "importe")));
    }

    @Bean
    FuenteReporte fuenteCuentasPagar() {
        return new FuenteReporte.Simple("CUENTAS_POR_PAGAR", "Cuentas por pagar", GRUPO, Modulos.COMPRAS, VER,
                "rpt_cuentas_pagar", "vencimiento", "sede_id", List.of(
                new Campo("proveedor", "Proveedor", TEXTO, "proveedor"),
                new Campo("proveedorDocumento", "Documento del proveedor", TEXTO, "proveedor_documento"),
                new Campo("sede", "Sede", TEXTO, "sede"),
                new Campo("comprobante", "Comprobante", TEXTO, "comprobante"),
                new Campo("emision", "Emisión", FECHA, "emision"),
                new Campo("vencimiento", "Vencimiento", FECHA, "vencimiento"),
                new Campo("monto", "Monto", DINERO, "monto"),
                new Campo("saldo", "Saldo", DINERO, "saldo"),
                new Campo("estado", "Estado", TEXTO, "estado", List.of("PENDIENTE", "PAGADO", "ANULADO")),
                new Campo("diasAtraso", "Días de atraso", ENTERO, "dias_atraso")));
    }
}
