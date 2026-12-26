package pe.gestion.compartido.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

/** Datos de una compra para otros módulos (préstamos que la financiaron). Lo implementa el módulo de compras. */
public interface ComprasConsulta {

    record Compra(UUID id, UUID sedeId, LocalDate fecha, BigDecimal total, String proveedor, boolean anulada) {}

    Optional<Compra> compra(UUID id);
}
