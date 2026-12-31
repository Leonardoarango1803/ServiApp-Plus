package pe.gestion.inventario.servicio;

import static pe.gestion.compartido.api.FuenteReporte.DECIMAL;
import static pe.gestion.compartido.api.FuenteReporte.DINERO;
import static pe.gestion.compartido.api.FuenteReporte.FECHA;
import static pe.gestion.compartido.api.FuenteReporte.TEXTO;

import java.util.List;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import pe.gestion.compartido.api.FuenteReporte;
import pe.gestion.compartido.api.FuenteReporte.Campo;
import pe.gestion.compartido.seguridad.Modulos;

/** Fuentes de reportes del módulo de inventario (vistas de {@code V1_28__rpt_inventario.sql}). */
@Configuration
class FuentesReporteInventario {

    static final String GRUPO = "Inventario";
    static final String VER = "INVENTARIO:VER";

    @Bean
    FuenteReporte fuenteStock() {
        return new FuenteReporte.Simple("STOCK", "Stock valorizado", GRUPO, Modulos.INVENTARIO, VER, "rpt_stock",
                null, "sede_id", List.of(
                new Campo("productoCodigo", "Código", TEXTO, "producto_codigo"),
                new Campo("producto", "Producto", TEXTO, "producto"),
                new Campo("categoria", "Categoría", TEXTO, "categoria"),
                new Campo("unidad", "Unidad", TEXTO, "unidad"),
                new Campo("sede", "Sede", TEXTO, "sede"),
                new Campo("almacen", "Almacén", TEXTO, "almacen"),
                new Campo("tipoAlmacen", "Tipo de almacén", TEXTO, "tipo_almacen"),
                new Campo("ubicacion", "Ubicación", TEXTO, "ubicacion"),
                new Campo("cantidad", "Cantidad", DECIMAL, "cantidad"),
                new Campo("stockMinimo", "Stock mínimo", DECIMAL, "stock_minimo"),
                new Campo("costoPromedio", "Costo promedio", DINERO, "costo_promedio").deCosto(),
                new Campo("valorCosto", "Valor al costo", DINERO, "valor_costo").deCosto(),
                new Campo("precio", "Precio", DINERO, "precio"),
                new Campo("valorPrecio", "Valor al precio", DINERO, "valor_precio")));
    }

    @Bean
    FuenteReporte fuenteKardex() {
        return new FuenteReporte.Simple("KARDEX", "Kárdex", GRUPO, Modulos.INVENTARIO, VER, "rpt_kardex", "fecha",
                "sede_id",
                List.of(new Campo("fecha", "Fecha", FECHA, "fecha"),
                        new Campo("tipo", "Tipo", TEXTO, "tipo",
                                List.of("INGRESO", "SALIDA", "TRANSFERENCIA", "AJUSTE", "REVERSION")),
                        new Campo("motivo", "Motivo", TEXTO, "motivo"),
                        new Campo("documento", "Documento", TEXTO, "documento"),
                        new Campo("productoCodigo", "Código", TEXTO, "producto_codigo"),
                        new Campo("producto", "Producto", TEXTO, "producto"),
                        new Campo("categoria", "Categoría", TEXTO, "categoria"),
                        new Campo("almacen", "Almacén", TEXTO, "almacen"),
                        new Campo("ubicacion", "Ubicación", TEXTO, "ubicacion"),
                        new Campo("entrada", "Entrada", DECIMAL, "entrada"),
                        new Campo("salida", "Salida", DECIMAL, "salida"),
                        new Campo("costoUnitario", "Costo unitario", DINERO, "costo_unitario").deCosto(),
                        // Cantidad por costo: también revela el costo.
                        new Campo("importe", "Importe", DINERO, "importe").deCosto(),
                        new Campo("saldo", "Saldo", DECIMAL, "saldo"),
                        new Campo("costoPromedio", "Costo promedio", DINERO, "costo_promedio").deCosto()));
    }
}
