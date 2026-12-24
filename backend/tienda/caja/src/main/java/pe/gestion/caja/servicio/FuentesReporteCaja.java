package pe.gestion.caja.servicio;

import static pe.gestion.compartido.api.FuenteReporte.BOOLEANO;
import static pe.gestion.compartido.api.FuenteReporte.DINERO;
import static pe.gestion.compartido.api.FuenteReporte.FECHA;
import static pe.gestion.compartido.api.FuenteReporte.TEXTO;

import java.util.List;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import pe.gestion.compartido.api.FuenteReporte;
import pe.gestion.compartido.api.FuenteReporte.Campo;
import pe.gestion.compartido.seguridad.Modulos;

/** Fuentes de reportes del módulo de caja (vistas de {@code V1_30__rpt_caja.sql}). */
@Configuration
class FuentesReporteCaja {

    static final String GRUPO = "Caja";
    static final String VER = "CAJA:VER";

    @Bean
    FuenteReporte fuenteCajaMovimientos() {
        return new FuenteReporte.Simple("CAJA_MOVIMIENTOS", "Movimientos de caja", GRUPO, Modulos.CAJA, VER,
                "rpt_caja_movimientos", "fecha", "sede_id", List.of(
                new Campo("fecha", "Fecha", FECHA, "fecha"),
                new Campo("hora", "Hora", TEXTO, "hora"),
                new Campo("sede", "Sede", TEXTO, "sede"),
                new Campo("caja", "Caja", TEXTO, "caja"),
                new Campo("tipo", "Tipo", TEXTO, "tipo", List.of("INGRESO", "EGRESO")),
                new Campo("origen", "Origen", TEXTO, "origen"),
                new Campo("categoria", "Categoría", TEXTO, "categoria"),
                new Campo("naturaleza", "Naturaleza", TEXTO, "naturaleza",
                        List.of("GASTO", "COMPRA_MERCADERIA", "PAGO_PERSONAL", "FINANCIAMIENTO", "TRASLADO")),
                new Campo("medioPago", "Medio de pago", TEXTO, "medio_pago"),
                new Campo("efectivo", "Efectivo", BOOLEANO, "efectivo"),
                new Campo("monto", "Monto", DINERO, "monto"),
                new Campo("reversion", "Reversión", BOOLEANO, "reversion"),
                new Campo("proveedor", "Proveedor", TEXTO, "proveedor"),
                new Campo("motivo", "Motivo", TEXTO, "motivo")));
    }

    @Bean
    FuenteReporte fuenteCierresCaja() {
        return new FuenteReporte.Simple("CIERRES_CAJA", "Cierres de caja", GRUPO, Modulos.CAJA, VER,
                "rpt_cierres_caja", "fecha", "sede_id", List.of(
                new Campo("fecha", "Fecha", FECHA, "fecha"),
                new Campo("sede", "Sede", TEXTO, "sede"),
                new Campo("caja", "Caja", TEXTO, "caja"),
                new Campo("estado", "Estado", TEXTO, "estado", List.of("ABIERTA", "CERRADA")),
                new Campo("fondoInicial", "Fondo inicial", DINERO, "fondo_inicial"),
                new Campo("esperado", "Esperado", DINERO, "esperado"),
                new Campo("contado", "Contado", DINERO, "contado"),
                new Campo("diferencia", "Diferencia", DINERO, "diferencia"),
                new Campo("ventaSinRegistro", "Venta sin registro", DINERO, "venta_sin_registro"),
                new Campo("guardado", "Guardado", DINERO, "guardado"),
                new Campo("queda", "Queda", DINERO, "queda"),
                new Campo("observaciones", "Observaciones", TEXTO, "observaciones")));
    }
}
