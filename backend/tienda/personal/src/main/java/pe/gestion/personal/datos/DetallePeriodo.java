package pe.gestion.personal.datos;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Filas hijas de un periodo de pago: días, conceptos manuales, pagos a cuenta y descuentos de cargos. */
public final class DetallePeriodo {

    private DetallePeriodo() {}

    /** Foto de un día del periodo al calcularlo. */
    @Entity(name = "PeriodoDia")
    @Table(name = "periodo_dia")
    public static class Dia {
        @Id
        @GeneratedValue(strategy = GenerationType.UUID)
        private UUID id;
        private UUID periodoId;
        private LocalDate fecha;
        private String marca;
        private BigDecimal horasExtra;
        private BigDecimal tarifa;
        private BigDecimal importe;

        protected Dia() {}

        public Dia(UUID periodoId, LocalDate fecha, String marca, BigDecimal horasExtra, BigDecimal tarifa,
                   BigDecimal importe) {
            this.periodoId = periodoId;
            this.fecha = fecha;
            this.marca = marca;
            this.horasExtra = horasExtra;
            this.tarifa = tarifa;
            this.importe = importe;
        }

        public UUID getPeriodoId() { return periodoId; }
        public LocalDate getFecha() { return fecha; }
        public String getMarca() { return marca; }
        public BigDecimal getHorasExtra() { return horasExtra; }
        public BigDecimal getTarifa() { return tarifa; }
        public BigDecimal getImporte() { return importe; }
    }

    /** Bono o descuento manual. */
    @Entity(name = "PeriodoConcepto")
    @Table(name = "periodo_concepto")
    public static class Concepto {
        public static final String BONO = "BONO";
        public static final String DESCUENTO = "DESCUENTO";

        @Id
        @GeneratedValue(strategy = GenerationType.UUID)
        private UUID id;
        private UUID periodoId;
        private String tipo;
        private String descripcion;
        private BigDecimal monto;

        protected Concepto() {}

        public Concepto(UUID periodoId, String tipo, String descripcion, BigDecimal monto) {
            this.periodoId = periodoId;
            editar(tipo, descripcion, monto);
        }

        public void editar(String tipo, String descripcion, BigDecimal monto) {
            this.tipo = tipo;
            this.descripcion = descripcion;
            this.monto = monto;
        }

        public UUID getId() { return id; }
        public UUID getPeriodoId() { return periodoId; }
        public String getTipo() { return tipo; }
        public String getDescripcion() { return descripcion; }
        public BigDecimal getMonto() { return monto; }
    }

    /** Egreso PAGO_PERSONAL de la caja que el periodo descuenta (o excluye) como pago a cuenta. */
    @Entity(name = "PeriodoPagoCuenta")
    @Table(name = "periodo_pago_cuenta")
    public static class PagoCuenta {
        @Id
        @GeneratedValue(strategy = GenerationType.UUID)
        private UUID id;
        private UUID periodoId;
        private UUID movimientoCajaId;
        private LocalDate fecha;
        private BigDecimal monto;
        private boolean excluido;
        private boolean vigente = true;

        protected PagoCuenta() {}

        public PagoCuenta(UUID periodoId, UUID movimientoCajaId, LocalDate fecha, BigDecimal monto, boolean excluido) {
            this.periodoId = periodoId;
            this.movimientoCajaId = movimientoCajaId;
            this.fecha = fecha;
            this.monto = monto;
            this.excluido = excluido;
        }

        public UUID getId() { return id; }
        public UUID getPeriodoId() { return periodoId; }
        public UUID getMovimientoCajaId() { return movimientoCajaId; }
        public LocalDate getFecha() { return fecha; }
        public BigDecimal getMonto() { return monto; }
        public boolean isExcluido() { return excluido; }
        public void setExcluido(boolean excluido) { this.excluido = excluido; }
        public boolean isVigente() { return vigente; }
        public void setVigente(boolean vigente) { this.vigente = vigente; }
    }

    /** Parte de un cargo descontada por el periodo al confirmarlo. */
    @Entity(name = "PeriodoDescuentoCargo")
    @Table(name = "periodo_descuento_cargo")
    public static class DescuentoCargo {
        @Id
        @GeneratedValue(strategy = GenerationType.UUID)
        private UUID id;
        private UUID periodoId;
        private UUID cargoId;
        private BigDecimal monto;
        private boolean vigente = true;
        private OffsetDateTime creadoEn = OffsetDateTime.now();

        protected DescuentoCargo() {}

        public DescuentoCargo(UUID periodoId, UUID cargoId, BigDecimal monto) {
            this.periodoId = periodoId;
            this.cargoId = cargoId;
            this.monto = monto;
        }

        public UUID getPeriodoId() { return periodoId; }
        public UUID getCargoId() { return cargoId; }
        public BigDecimal getMonto() { return monto; }
        public boolean isVigente() { return vigente; }
        public void setVigente(boolean vigente) { this.vigente = vigente; }
    }
}
