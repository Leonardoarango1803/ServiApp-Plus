package pe.gestion.finanzas.datos;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;

/** Tablas de detalle de los préstamos: aplicaciones de pagos, interés pactado, historial y compras financiadas. */
public final class PrestamoDetalle {

    private PrestamoDetalle() {}

    /** Parte de un pago aplicada a una cuota o período. */
    @Entity
    @Table(name = "prestamo_pago_aplicacion")
    public static class Aplicacion {
        @Id
        @GeneratedValue(strategy = GenerationType.UUID)
        private UUID id;
        private UUID pagoId;
        private UUID cuotaId;
        private BigDecimal cargos;
        private BigDecimal interes;
        private BigDecimal capital;
        private boolean fijo;

        protected Aplicacion() {}

        public Aplicacion(UUID pagoId, UUID cuotaId, BigDecimal cargos, BigDecimal interes, BigDecimal capital,
                          boolean fijo) {
            this.pagoId = pagoId;
            this.cuotaId = cuotaId;
            this.cargos = cargos;
            this.interes = interes;
            this.capital = capital;
            this.fijo = fijo;
        }

        public UUID getId() { return id; }
        public UUID getPagoId() { return pagoId; }
        public UUID getCuotaId() { return cuotaId; }
        public BigDecimal getCargos() { return cargos; }
        public BigDecimal getInteres() { return interes; }
        public BigDecimal getCapital() { return capital; }
        public boolean isFijo() { return fijo; }
    }

    /** Interés pactado de un préstamo INTERES_MENSUAL vigente desde el inicio de un período. */
    @Entity
    @Table(name = "prestamo_interes")
    public static class Interes {
        public static final String MONTO = "MONTO";
        public static final String PORCENTAJE = "PORCENTAJE";

        @Id
        @GeneratedValue(strategy = GenerationType.UUID)
        private UUID id;
        private UUID prestamoId;
        private LocalDate desde;
        private String tipo;
        private BigDecimal valor;
        private UUID usuarioId;
        private OffsetDateTime registradoEn = OffsetDateTime.now();

        protected Interes() {}

        public Interes(UUID prestamoId, LocalDate desde, String tipo, BigDecimal valor, UUID usuarioId) {
            this.prestamoId = prestamoId;
            this.desde = desde;
            this.tipo = tipo;
            this.valor = valor;
            this.usuarioId = usuarioId;
        }

        public boolean porcentaje() { return PORCENTAJE.equals(tipo); }

        public UUID getId() { return id; }
        public UUID getPrestamoId() { return prestamoId; }
        public LocalDate getDesde() { return desde; }
        public String getTipo() { return tipo; }
        public BigDecimal getValor() { return valor; }
        public UUID getUsuarioId() { return usuarioId; }
        public OffsetDateTime getRegistradoEn() { return registradoEn; }
    }

    /** Hecho del historial: condonación, reprogramación, cambio de interés o anulación. */
    @Entity
    @Table(name = "prestamo_evento")
    public static class Evento {
        @Id
        @GeneratedValue(strategy = GenerationType.UUID)
        private UUID id;
        private UUID prestamoId;
        private String tipo;
        private UUID cuotaId;
        private BigDecimal monto;
        private String detalle;
        private UUID usuarioId;
        private OffsetDateTime registradoEn = OffsetDateTime.now();

        protected Evento() {}

        public Evento(UUID prestamoId, String tipo, UUID cuotaId, BigDecimal monto, String detalle, UUID usuarioId) {
            this.prestamoId = prestamoId;
            this.tipo = tipo;
            this.cuotaId = cuotaId;
            this.monto = monto;
            this.detalle = detalle;
            this.usuarioId = usuarioId;
        }

        public UUID getId() { return id; }
        public UUID getPrestamoId() { return prestamoId; }
        public String getTipo() { return tipo; }
        public UUID getCuotaId() { return cuotaId; }
        public BigDecimal getMonto() { return monto; }
        public String getDetalle() { return detalle; }
        public UUID getUsuarioId() { return usuarioId; }
        public OffsetDateTime getRegistradoEn() { return registradoEn; }
    }

    public static class CompraClave implements java.io.Serializable {
        private UUID prestamoId;
        private UUID compraId;

        public CompraClave() {}

        public CompraClave(UUID prestamoId, UUID compraId) {
            this.prestamoId = prestamoId;
            this.compraId = compraId;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof CompraClave k && java.util.Objects.equals(prestamoId, k.prestamoId) && java.util.Objects.equals(compraId, k.compraId);
        }

        @Override
        public int hashCode() {
            return java.util.Objects.hash(prestamoId, compraId);
        }
    }

    /** Compra financiada con un préstamo recibido. */
    @Entity
    @Table(name = "prestamo_compra")
    @IdClass(CompraClave.class)
    public static class Compra {
        @Id
        private UUID prestamoId;
        @Id
        private UUID compraId;
        private BigDecimal monto;

        protected Compra() {}

        public Compra(UUID prestamoId, UUID compraId, BigDecimal monto) {
            this.prestamoId = prestamoId;
            this.compraId = compraId;
            this.monto = monto;
        }

        public UUID getPrestamoId() { return prestamoId; }
        public UUID getCompraId() { return compraId; }
        public BigDecimal getMonto() { return monto; }
        public void setMonto(BigDecimal monto) { this.monto = monto; }
    }

    public static class AporteClave implements java.io.Serializable {
        private UUID reporteId;
        private String medioPago;

        public AporteClave() {}

        public AporteClave(UUID reporteId, String medioPago) {
            this.reporteId = reporteId;
            this.medioPago = medioPago;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof AporteClave k && java.util.Objects.equals(reporteId, k.reporteId) && java.util.Objects.equals(medioPago, k.medioPago);
        }

        @Override
        public int hashCode() {
            return java.util.Objects.hash(reporteId, medioPago);
        }
    }

    /** Lo que un reporte diario ya aportó a una cuenta por un medio de pago. */
    @Entity
    @Table(name = "aporte_reporte")
    @IdClass(AporteClave.class)
    public static class Aporte {
        @Id
        private UUID reporteId;
        @Id
        private String medioPago;
        private UUID cuentaId;
        private BigDecimal monto;

        protected Aporte() {}

        public Aporte(UUID reporteId, String medioPago, UUID cuentaId, BigDecimal monto) {
            this.reporteId = reporteId;
            this.medioPago = medioPago;
            this.cuentaId = cuentaId;
            this.monto = monto;
        }

        public UUID getReporteId() { return reporteId; }
        public String getMedioPago() { return medioPago; }
        public UUID getCuentaId() { return cuentaId; }
        public void setCuentaId(UUID cuentaId) { this.cuentaId = cuentaId; }
        public BigDecimal getMonto() { return monto; }
        public void setMonto(BigDecimal monto) { this.monto = monto; }
    }
}
