package pe.gestion.compartido.api;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/** Préstamos que financiaron una compra, para mostrarlos en su detalle. Lo implementa el módulo de finanzas. */
public interface FinanciamientoCompras {

    record Financiamiento(UUID prestamoId, String numero, String contraparte, BigDecimal monto) {}

    List<Financiamiento> prestamosDe(UUID compraId);
}
