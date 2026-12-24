package pe.gestion.facturacion.servicio;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import pe.gestion.facturacion.datos.Comprobante;
import pe.gestion.facturacion.datos.ComprobanteLinea;

/**
 * Importes de un comprobante (D2), sin dependencias: los precios incluyen el IGV y cada línea llega con su importe
 * final (descuentos ya aplicados). Por línea:
 * <ul>
 *   <li>gravada: {@code valor = round2(importe / (1 + tasa))} e {@code igv = importe − valor} (código 10);</li>
 *   <li>exonerada (20) o inafecta (30): {@code valor = importe} e IGV cero;</li>
 *   <li>precio unitario con IGV {@code = importe / cantidad} y valor unitario {@code = valor / cantidad}, con 6
 *   decimales.</li>
 * </ul>
 * Los totales por afectación, el IGV y el total son sumas de las líneas: el total es la suma de los importes, y las
 * operaciones más el IGV dan el total por construcción.
 */
public final class CalculoComprobante {

    private static final int DECIMALES_UNITARIOS = 6;

    private CalculoComprobante() {}

    /**
     * Línea de entrada: unidad en código SUNAT, cantidad, importe con IGV (2 decimales) y afectación (GRAVADO,
     * EXONERADO o INAFECTO; nula es GRAVADO).
     */
    public record Entrada(UUID ventaLineaId, UUID productoId, String codigo, String descripcion, String unidadSunat,
                          BigDecimal cantidad, BigDecimal importe, String afectacion) {}

    public record Linea(int orden, Entrada entrada, String afectacion, String codigoAfectacion,
                        BigDecimal precioUnitario, BigDecimal valorUnitario, BigDecimal valorVenta, BigDecimal igv,
                        BigDecimal importe) {}

    public record Resultado(BigDecimal tasa, List<Linea> lineas, BigDecimal gravadas, BigDecimal exoneradas,
                            BigDecimal inafectas, BigDecimal igv, BigDecimal total) {}

    public record Cuota(int numero, BigDecimal monto, LocalDate vencimiento) {}

    /** Forma de pago CONTADO o CREDITO, con el monto pendiente y las cuotas de una factura al crédito. */
    public record FormaPago(String forma, BigDecimal montoPendiente, List<Cuota> cuotas) {}

    public static BigDecimal dinero(BigDecimal v) {
        return v.setScale(2, RoundingMode.HALF_UP);
    }

    /** Afectación normalizada: nula es GRAVADO; otra que no sea de las tres es un error de programación. */
    public static String afectacion(String afectacion) {
        if (afectacion == null || afectacion.isBlank()) {
            return ComprobanteLinea.GRAVADO;
        }
        return switch (afectacion) {
            case ComprobanteLinea.GRAVADO, ComprobanteLinea.EXONERADO, ComprobanteLinea.INAFECTO -> afectacion;
            default -> throw new IllegalArgumentException("Afectación desconocida: " + afectacion);
        };
    }

    /** Código del catálogo 07 de SUNAT: 10 gravado, 20 exonerado, 30 inafecto. */
    public static String codigoAfectacion(String afectacion) {
        return switch (afectacion(afectacion)) {
            case ComprobanteLinea.EXONERADO -> "20";
            case ComprobanteLinea.INAFECTO -> "30";
            default -> "10";
        };
    }

    public static Resultado calcular(List<Entrada> entradas, BigDecimal tasa) {
        if (tasa == null || tasa.signum() < 0) {
            throw new IllegalArgumentException("Tasa de IGV no válida: " + tasa);
        }
        BigDecimal divisor = BigDecimal.ONE.add(tasa);
        List<Linea> lineas = new ArrayList<>();
        BigDecimal gravadas = BigDecimal.ZERO;
        BigDecimal exoneradas = BigDecimal.ZERO;
        BigDecimal inafectas = BigDecimal.ZERO;
        BigDecimal igvTotal = BigDecimal.ZERO;
        BigDecimal total = BigDecimal.ZERO;
        int orden = 1;
        for (Entrada e : entradas) {
            if (e.cantidad() == null || e.cantidad().signum() <= 0) {
                throw new IllegalArgumentException("La cantidad de una línea debe ser mayor que cero");
            }
            if (e.importe() == null || e.importe().signum() < 0) {
                throw new IllegalArgumentException("El importe de una línea no puede ser negativo");
            }
            String afectacion = afectacion(e.afectacion());
            BigDecimal importe = dinero(e.importe());
            BigDecimal valor = ComprobanteLinea.GRAVADO.equals(afectacion)
                    ? importe.divide(divisor, 2, RoundingMode.HALF_UP) : importe;
            BigDecimal igv = importe.subtract(valor);
            BigDecimal precioUnitario = importe.divide(e.cantidad(), DECIMALES_UNITARIOS, RoundingMode.HALF_UP);
            BigDecimal valorUnitario = valor.divide(e.cantidad(), DECIMALES_UNITARIOS, RoundingMode.HALF_UP);
            lineas.add(new Linea(orden++, e, afectacion, codigoAfectacion(afectacion), precioUnitario, valorUnitario,
                    valor, igv, importe));
            switch (afectacion) {
                case ComprobanteLinea.EXONERADO -> exoneradas = exoneradas.add(valor);
                case ComprobanteLinea.INAFECTO -> inafectas = inafectas.add(valor);
                default -> gravadas = gravadas.add(valor);
            }
            igvTotal = igvTotal.add(igv);
            total = total.add(importe);
        }
        return new Resultado(tasa, List.copyOf(lineas), dinero(gravadas), dinero(exoneradas), dinero(inafectas),
                dinero(igvTotal), dinero(total));
    }

    /**
     * Forma de pago: una factura con parte a cuenta sale al CREDITO por lo pendiente (a lo sumo el total), con una
     * cuota que vence en la fecha del documento por cobrar (o, si no la tiene, al día siguiente de la emisión). Todo
     * lo demás, y siempre las boletas, es CONTADO.
     */
    public static FormaPago formaPago(String tipo, BigDecimal total, BigDecimal aCuenta, LocalDate vencimiento,
                                      LocalDate fechaEmision) {
        if (!Comprobante.FACTURA.equals(tipo) || aCuenta == null || aCuenta.signum() <= 0) {
            return new FormaPago(Comprobante.CONTADO, null, List.of());
        }
        BigDecimal pendiente = dinero(aCuenta.min(total));
        if (pendiente.signum() <= 0) {
            return new FormaPago(Comprobante.CONTADO, null, List.of());
        }
        LocalDate vence = vencimiento != null ? vencimiento : fechaEmision.plusDays(1);
        return new FormaPago(Comprobante.CREDITO, pendiente, List.of(new Cuota(1, pendiente, vence)));
    }
}
