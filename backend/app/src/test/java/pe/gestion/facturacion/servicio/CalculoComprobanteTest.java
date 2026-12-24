package pe.gestion.facturacion.servicio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import pe.gestion.facturacion.servicio.CalculoComprobante.Entrada;
import pe.gestion.facturacion.servicio.CalculoComprobante.FormaPago;
import pe.gestion.facturacion.servicio.CalculoComprobante.Linea;
import pe.gestion.facturacion.servicio.CalculoComprobante.Resultado;

/**
 * Cambio facturacion-electronica-sunat, tarea 4.3 (D2): importes por afectación y tasa, totales, forma de pago y
 * espera entre reintentos, sin base de datos.
 */
class CalculoComprobanteTest {

    private static final BigDecimal TASA = new BigDecimal("0.18");

    private static Entrada linea(String importe, String cantidad, String afectacion) {
        return new Entrada(null, null, "P", "Producto", "NIU", new BigDecimal(cantidad), new BigDecimal(importe),
                afectacion);
    }

    @Test
    void ventaConGravadoYExonerado() {
        Resultado r = CalculoComprobante.calcular(List.of(linea("5.90", "1", "GRAVADO"),
                linea("4.20", "1", "EXONERADO")), TASA);
        assertThat(r.gravadas()).isEqualByComparingTo("5.00");
        assertThat(r.igv()).isEqualByComparingTo("0.90");
        assertThat(r.exoneradas()).isEqualByComparingTo("4.20");
        assertThat(r.inafectas()).isEqualByComparingTo("0");
        assertThat(r.total()).isEqualByComparingTo("10.10");
        Linea gaseosa = r.lineas().get(0);
        assertThat(gaseosa.codigoAfectacion()).isEqualTo("10");
        assertThat(gaseosa.valorVenta()).isEqualByComparingTo("5.00");
        assertThat(gaseosa.igv()).isEqualByComparingTo("0.90");
        assertThat(gaseosa.precioUnitario()).isEqualByComparingTo("5.90");
        assertThat(gaseosa.valorUnitario()).isEqualByComparingTo("5.00");
        Linea arroz = r.lineas().get(1);
        assertThat(arroz.codigoAfectacion()).isEqualTo("20");
        assertThat(arroz.valorVenta()).isEqualByComparingTo("4.20");
        assertThat(arroz.igv()).isEqualByComparingTo("0");
        assertThat(arroz.orden()).isEqualTo(2);
    }

    @Test
    void inafectoYAfectacionPorDefecto() {
        Resultado r = CalculoComprobante.calcular(List.of(linea("10.00", "2", "INAFECTO"), linea("11.80", "1", null)),
                TASA);
        assertThat(r.inafectas()).isEqualByComparingTo("10.00");
        assertThat(r.lineas().get(0).codigoAfectacion()).isEqualTo("30");
        assertThat(r.lineas().get(0).precioUnitario()).isEqualByComparingTo("5.000000");
        assertThat(r.lineas().get(1).afectacion()).isEqualTo("GRAVADO");
        assertThat(r.gravadas()).isEqualByComparingTo("10.00");
        assertThat(r.igv()).isEqualByComparingTo("1.80");
        assertThat(r.total()).isEqualByComparingTo("21.80");
        assertThatThrownBy(() -> CalculoComprobante.calcular(List.of(linea("1", "1", "OTRA")), TASA))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> CalculoComprobante.calcular(List.of(linea("1", "0", "GRAVADO")), TASA))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void redondeo() {
        Resultado r = CalculoComprobante.calcular(List.of(linea("3.33", "1", "GRAVADO"), linea("3.33", "1", "GRAVADO"),
                linea("3.33", "1", "GRAVADO")), TASA);
        assertThat(r.total()).isEqualByComparingTo("9.99");
        assertThat(r.gravadas().add(r.igv())).isEqualByComparingTo("9.99");
        // Cada línea: valor round2(3.33 / 1.18) = 2.82 e IGV la diferencia, 0.51.
        assertThat(r.lineas()).allSatisfy(l -> {
            assertThat(l.valorVenta()).isEqualByComparingTo("2.82");
            assertThat(l.igv()).isEqualByComparingTo("0.51");
            assertThat(l.valorVenta().add(l.igv())).isEqualByComparingTo(l.importe());
        });
    }

    @Test
    void cuponRepartido() {
        // Ventas entrega las líneas netas: 60.00 y 40.00 con un cupón de 10.00 quedan en 54.00 y 36.00.
        Resultado r = CalculoComprobante.calcular(List.of(linea("54.00", "1", "GRAVADO"),
                linea("36.00", "1", "GRAVADO")), TASA);
        assertThat(r.total()).isEqualByComparingTo("90.00");
        assertThat(r.gravadas().add(r.igv())).isEqualByComparingTo("90.00");
    }

    @Test
    void ventaPorKilos() {
        Resultado r = CalculoComprobante.calcular(List.of(new Entrada(null, null, "ARROZ", "Arroz", "KGM",
                new BigDecimal("1.5"), new BigDecimal("6.30"), "EXONERADO")), TASA);
        Linea l = r.lineas().get(0);
        assertThat(l.entrada().unidadSunat()).isEqualTo("KGM");
        assertThat(l.precioUnitario()).isEqualByComparingTo("4.200000");
        assertThat(l.valorUnitario()).isEqualByComparingTo("4.200000");
    }

    @Test
    void facturaConParteACuenta() {
        LocalDate hoy = LocalDate.of(2027, 1, 15);
        FormaPago credito = CalculoComprobante.formaPago("FACTURA", new BigDecimal("500.00"), new BigDecimal("300.00"),
                LocalDate.of(2027, 2, 15), hoy);
        assertThat(credito.forma()).isEqualTo("CREDITO");
        assertThat(credito.montoPendiente()).isEqualByComparingTo("300.00");
        assertThat(credito.cuotas()).hasSize(1);
        assertThat(credito.cuotas().get(0).numero()).isEqualTo(1);
        assertThat(credito.cuotas().get(0).monto()).isEqualByComparingTo("300.00");
        assertThat(credito.cuotas().get(0).vencimiento()).isEqualTo(LocalDate.of(2027, 2, 15));
        // Todo pagado en el acto, o una boleta: contado.
        assertThat(CalculoComprobante.formaPago("FACTURA", new BigDecimal("500.00"), BigDecimal.ZERO, null, hoy)
                .forma()).isEqualTo("CONTADO");
        FormaPago boleta = CalculoComprobante.formaPago("BOLETA", new BigDecimal("500.00"), new BigDecimal("300.00"),
                LocalDate.of(2027, 2, 15), hoy);
        assertThat(boleta.forma()).isEqualTo("CONTADO");
        assertThat(boleta.cuotas()).isEmpty();
        assertThat(boleta.montoPendiente()).isNull();
    }

    @Test
    void esperaCrecienteEntreReintentos() {
        assertThat(EnvioComprobantes.espera(1)).isEqualTo(Duration.ofMinutes(1));
        assertThat(EnvioComprobantes.espera(2)).isEqualTo(Duration.ofMinutes(2));
        assertThat(EnvioComprobantes.espera(3)).isEqualTo(Duration.ofMinutes(4));
        assertThat(EnvioComprobantes.espera(7)).isEqualTo(Duration.ofMinutes(60));
        assertThat(EnvioComprobantes.espera(40)).isEqualTo(Duration.ofMinutes(60));
    }

    @Test
    void tipoDeDocumentoSunat() {
        assertThat(EmisionComprobantes.tipoDocumentoSunat("RUC")).isEqualTo("6");
        assertThat(EmisionComprobantes.tipoDocumentoSunat("DNI")).isEqualTo("1");
        assertThat(EmisionComprobantes.tipoDocumentoSunat("CE")).isEqualTo("4");
        assertThat(EmisionComprobantes.tipoDocumentoSunat("PASAPORTE")).isEqualTo("7");
        assertThat(EmisionComprobantes.tipoDocumentoSunat(null)).isEqualTo("0");
        assertThat(EmisionComprobantes.tipoDocumentoSunat("OTRO")).isEqualTo("0");
    }
}
