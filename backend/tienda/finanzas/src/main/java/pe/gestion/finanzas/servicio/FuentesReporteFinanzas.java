package pe.gestion.finanzas.servicio;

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

/** Fuente de reportes de gastos fijos (vista de {@code V1_31__rpt_gastos.sql}). */
@Configuration
class FuentesReporteFinanzas {

    @Bean
    FuenteReporte fuenteGastos() {
        return new FuenteReporte.Simple("GASTOS", "Gastos fijos", "Gastos y cobranzas", Modulos.FINANZAS,
                "FINANZAS:VER", "rpt_gastos", "vencimiento", "sede_id", List.of(
                new Campo("gasto", "Gasto", TEXTO, "gasto"),
                new Campo("categoria", "Categoría", TEXTO, "categoria"),
                new Campo("sede", "Sede", TEXTO, "sede"),
                new Campo("periodoInicio", "Inicio del período", FECHA, "periodo_inicio"),
                new Campo("periodoFin", "Fin del período", FECHA, "periodo_fin"),
                new Campo("vencimiento", "Vencimiento", FECHA, "vencimiento"),
                new Campo("monto", "Monto", DINERO, "monto"),
                new Campo("estimado", "Monto estimado", BOOLEANO, "estimado"),
                new Campo("pagado", "Pagado", DINERO, "pagado"),
                new Campo("saldo", "Saldo", DINERO, "saldo"),
                new Campo("estado", "Estado", TEXTO, "estado", List.of("PENDIENTE", "PAGADA", "VENCIDA", "OMITIDA"))));
    }
}
