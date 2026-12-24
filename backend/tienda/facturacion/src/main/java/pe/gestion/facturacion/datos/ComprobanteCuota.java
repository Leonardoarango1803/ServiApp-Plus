package pe.gestion.facturacion.datos;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Cuota de una factura al crédito: número (desde 1), monto y vencimiento. */
@Entity(name = "ComprobanteCuota")
@Table(name = "comprobante_cuota")
public class ComprobanteCuota {

    @Id
    public UUID id = UUID.randomUUID();
    public UUID comprobanteId;
    public int numero;
    public BigDecimal monto;
    public LocalDate vencimiento;
}
