package pe.gestion.ventas.servicio;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.compartido.api.SedeConsulta;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.ventas.datos.ReporteDiario;
import pe.gestion.ventas.datos.RepositoriosVentas.PagoVentaRepositorio;
import pe.gestion.ventas.datos.RepositoriosVentas.ReporteDiarioRepositorio;
import pe.gestion.ventas.datos.RepositoriosVentas.VentaRepositorio;
import pe.gestion.ventas.datos.RepositoriosVentas.VentaSinRegistroRepositorio;
import pe.gestion.ventas.datos.VentaSinRegistro;
import pe.gestion.ventas.datos.Venta;
import pe.gestion.ventas.datos.VentaDetalle;
import pe.gestion.ventas.datos.VentaDevolucion;
import pe.gestion.ventas.datos.RepositoriosVentas.DevolucionRepositorio;

/**
 * Resumen por rango de fechas y sede. Cuando una sede tiene reporte diario y ventas detalladas
 * el mismo día, el reporte diario es el total del día y se informa la diferencia con lo detallado.
 * Las ventas detalladas se agrupan además por canal; filtrar por un canal deja solo esas ventas, sin reportes
 * diarios ni ventas sin registro, que no tienen canal. Las devoluciones parciales restan en la fecha de la devolución
 * (del total detallado, de su canal y de sus medios: lo que bajó el documento por cobrar del medio a cuenta, lo
 * reembolsado del efectivo y lo pendiente del pago en línea); una venta DEVUELTA sigue contando en su fecha.
 * Las ventas detalladas y las devoluciones se suman también por su hora de Lima; lo que no tiene hora (reportes diarios
 * y ventas sin registro) queda en {@code sinHora}, así que las horas y {@code sinHora} dan siempre el total.
 */
@Service
public class ResumenVentas {

    public static final String FUENTE_REPORTE = "REPORTE_DIARIO";
    public static final String FUENTE_DETALLADO = "DETALLADO";

    public record Dia(LocalDate fecha, UUID sedeId, String fuente, BigDecimal total, Map<String, BigDecimal> porMedioPago,
                      BigDecimal totalDetallado, BigDecimal diferencia, int ventasDetalladas,
                      BigDecimal ventasSinRegistro, BigDecimal descuentos, Map<String, BigDecimal> porCanal,
                      BigDecimal devoluciones) {}

    public record Resumen(LocalDate desde, LocalDate hasta, UUID sedeId, BigDecimal total,
                          Map<String, BigDecimal> porMedioPago, List<Dia> dias, BigDecimal descuentos, String canal,
                          Map<String, BigDecimal> porCanal, List<Hora> porHora, BigDecimal sinHora) {}

    /** Lo vendido en una hora de Lima (0 a 23), sumando todos los días del rango; {@code total} es neto. */
    public record Hora(int hora, BigDecimal total, int ventas, BigDecimal devoluciones) {

        private Hora mas(Hora o) {
            return new Hora(hora, total.add(o.total), ventas + o.ventas, devoluciones.add(o.devoluciones));
        }
    }

    private final ReporteDiarioRepositorio reportes;
    private final VentaRepositorio ventas;
    private final PagoVentaRepositorio pagos;
    private final VentaSinRegistroRepositorio sinRegistro;
    private final SedeConsulta sedes;
    private final DevolucionRepositorio devoluciones;
    private final ModoVentas modo;

    ResumenVentas(ReporteDiarioRepositorio reportes, VentaRepositorio ventas, PagoVentaRepositorio pagos,
                  VentaSinRegistroRepositorio sinRegistro, SedeConsulta sedes, DevolucionRepositorio devoluciones,
                  ModoVentas modo) {
        this.devoluciones = devoluciones;
        this.modo = modo;
        this.sedes = sedes;
        this.reportes = reportes;
        this.ventas = ventas;
        this.pagos = pagos;
        this.sinRegistro = sinRegistro;
    }

    private record Clave(LocalDate fecha, UUID sede) implements Comparable<Clave> {
        public int compareTo(Clave o) {
            int c = fecha.compareTo(o.fecha);
            return c != 0 ? c : sede.toString().compareTo(o.sede.toString());
        }
    }

    @Transactional(readOnly = true)
    public Resumen resumen(LocalDate desde, LocalDate hasta, UUID sedeId) {
        return resumen(desde, hasta, sedeId, null);
    }

    @Transactional(readOnly = true)
    public Resumen resumen(LocalDate desde, LocalDate hasta, UUID sedeId, String canal) {
        if (canal != null && !List.of(Venta.MOSTRADOR, "WHATSAPP", Venta.WEB).contains(canal)) {
            throw ErrorNegocio.validacion("canal", "El canal es MOSTRADOR, WHATSAPP o WEB");
        }
        LocalDate d = desde == null ? Fechas.hoy() : desde;
        LocalDate h = hasta == null ? d : hasta;
        if (h.isBefore(d)) {
            throw ErrorNegocio.validacion("hasta", "El rango de fechas no es válido");
        }
        if (d.plusDays(366).isBefore(h)) {
            throw ErrorNegocio.validacion("hasta", "El rango máximo es de un año");
        }
        // Sin sedeId, las sedes del usuario; con él, solo esa si tiene acceso.
        java.util.function.Predicate<UUID> enSedes = sedes.paraConsulta(sedeId)
                .<java.util.function.Predicate<UUID>>map(s -> s::contains).orElse(x -> true);
        Map<Clave, ReporteDiario> porReporte = new TreeMap<>();
        reportes.findByFechaBetweenOrderByFechaAsc(d, h).stream()
                .filter(r -> canal == null)
                .filter(r -> enSedes.test(r.getSedeId()))
                .forEach(r -> porReporte.put(new Clave(r.getFecha(), r.getSedeId()), r));

        // Una venta DEVUELTA cuenta en su fecha: sus devoluciones restan en las suyas.
        List<Venta> confirmadas = ventas.entre(d.atStartOfDay(Fechas.ZONA).toOffsetDateTime(),
                        h.plusDays(1).atStartOfDay(Fechas.ZONA).toOffsetDateTime()).stream()
                .filter(v -> !Venta.ANULADA.equals(v.getEstado()))
                .filter(v -> enSedes.test(v.getSedeId()))
                .filter(v -> canal == null || canal.equals(v.getCanal()))
                .toList();
        Map<UUID, List<VentaDetalle.Pago>> pagosPorVenta = confirmadas.isEmpty() ? Map.of()
                : pagos.findByVentaIdIn(confirmadas.stream().map(Venta::getId).toList()).stream()
                        .collect(Collectors.groupingBy(VentaDetalle.Pago::getVentaId));
        Map<Clave, List<Venta>> porVentas = confirmadas.stream().collect(Collectors.groupingBy(
                v -> new Clave(v.getFechaHora().atZoneSameInstant(Fechas.ZONA).toLocalDate(), v.getSedeId()),
                TreeMap::new, Collectors.toList()));

        // Devoluciones del rango, de ventas no anuladas (anular ya quita la venta entera), con el canal de su venta.
        List<VentaDevolucion> devueltas = devoluciones.entre(d.atStartOfDay(Fechas.ZONA).toOffsetDateTime(),
                h.plusDays(1).atStartOfDay(Fechas.ZONA).toOffsetDateTime()).stream()
                .filter(x -> enSedes.test(x.getSedeId())).toList();
        Map<UUID, Venta> ventasDevueltas = devueltas.isEmpty() ? Map.of()
                : ventas.findAllById(devueltas.stream().map(VentaDevolucion::getVentaId).distinct().toList()).stream()
                        .collect(Collectors.toMap(Venta::getId, v -> v));
        devueltas = devueltas.stream().filter(x -> {
            Venta v = ventasDevueltas.get(x.getVentaId());
            return v != null && !Venta.ANULADA.equals(v.getEstado()) && (canal == null || canal.equals(v.getCanal()));
        }).toList();
        Map<UUID, List<VentaDetalle.Pago>> pagosDevueltas = devueltas.isEmpty() ? Map.of()
                : pagos.findByVentaIdIn(ventasDevueltas.keySet()).stream()
                        .collect(Collectors.groupingBy(VentaDetalle.Pago::getVentaId));
        Map<Clave, List<VentaDevolucion>> porDevolucion = devueltas.stream().collect(Collectors.groupingBy(
                x -> new Clave(x.getFechaHora().atZoneSameInstant(Fechas.ZONA).toLocalDate(), x.getSedeId()),
                TreeMap::new, Collectors.toList()));

        Map<Clave, List<VentaSinRegistro>> porSinRegistro = sinRegistro.findByFechaBetween(d, h).stream()
                .filter(x -> canal == null)
                .filter(x -> enSedes.test(x.getSedeId()))
                .collect(Collectors.groupingBy(x -> new Clave(x.getFecha(), x.getSedeId()), TreeMap::new,
                        Collectors.toList()));

        TreeMap<Clave, Boolean> claves = new TreeMap<>();
        porSinRegistro.keySet().forEach(k -> claves.put(k, true));
        porReporte.keySet().forEach(k -> claves.put(k, true));
        porVentas.keySet().forEach(k -> claves.put(k, true));
        porDevolucion.keySet().forEach(k -> claves.put(k, true));

        List<Dia> dias = new ArrayList<>();
        BigDecimal total = BigDecimal.ZERO;
        BigDecimal descuentos = BigDecimal.ZERO;
        Map<String, BigDecimal> medios = new TreeMap<>();
        Map<String, BigDecimal> canales = new TreeMap<>();
        for (Clave k : claves.keySet()) {
            List<Venta> vs = porVentas.getOrDefault(k, List.of());
            Map<String, BigDecimal> porCanal = new TreeMap<>();
            vs.forEach(v -> porCanal.merge(v.getCanal(), v.getTotal(), BigDecimal::add));
            List<VentaDevolucion> ds = porDevolucion.getOrDefault(k, List.of());
            ds.forEach(x -> porCanal.merge(ventasDevueltas.get(x.getVentaId()).getCanal(), x.getTotal().negate(),
                    BigDecimal::add));
            porCanal.forEach((c, monto) -> canales.merge(c, monto, BigDecimal::add));
            BigDecimal totalDevuelto = ds.stream().map(VentaDevolucion::getTotal).reduce(BigDecimal.ZERO,
                    BigDecimal::add);
            BigDecimal totalDetallado = vs.stream().map(Venta::getTotal).reduce(BigDecimal.ZERO, BigDecimal::add)
                    .subtract(totalDevuelto);
            BigDecimal descuentosDetallado = vs.stream().map(v -> v.getDescuento().add(v.getDescuentoCupon()))
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            Map<String, BigDecimal> mediosDetallado = new TreeMap<>();
            vs.forEach(v -> pagosPorVenta.getOrDefault(v.getId(), List.of())
                    .forEach(p -> mediosDetallado.merge(p.getMedioPago(), p.getMonto(), BigDecimal::add)));
            ds.forEach(x -> mediosDevolucion(x, pagosDevueltas.getOrDefault(x.getVentaId(), List.of()))
                    .forEach((m, monto) -> mediosDetallado.merge(m, monto.negate(), BigDecimal::add)));
            boolean conDetalle = !vs.isEmpty() || !ds.isEmpty();
            List<VentaSinRegistro> sr = porSinRegistro.getOrDefault(k, List.of());
            BigDecimal totalSinRegistro = sr.stream().map(VentaSinRegistro::getMonto).reduce(BigDecimal.ZERO, BigDecimal::add);
            ReporteDiario r = porReporte.get(k);
            Dia dia;
            if (r != null) {
                // El reporte diario es el total del día; las ventas sin registro se informan sin sumarse.
                dia = new Dia(k.fecha(), k.sede(), FUENTE_REPORTE, r.getTotal(), new TreeMap<>(r.getPagos()),
                        conDetalle ? totalDetallado : null, conDetalle ? r.getTotal().subtract(totalDetallado) : null,
                        vs.size(), totalSinRegistro, r.getDescuentos(), porCanal, totalDevuelto);
            } else {
                Map<String, BigDecimal> mediosDia = new TreeMap<>(mediosDetallado);
                sr.forEach(x -> mediosDia.merge(x.getMedioPago(), x.getMonto(), BigDecimal::add));
                dia = new Dia(k.fecha(), k.sede(), FUENTE_DETALLADO, totalDetallado.add(totalSinRegistro), mediosDia,
                        totalDetallado, null, vs.size(), totalSinRegistro, descuentosDetallado, porCanal,
                        totalDevuelto);
            }
            dias.add(dia);
            total = total.add(dia.total());
            descuentos = descuentos.add(dia.descuentos());
            dia.porMedioPago().forEach((m, monto) -> medios.merge(m, monto, BigDecimal::add));
        }
        List<Hora> horas = porHora(confirmadas, devueltas);
        BigDecimal sinHora = total.subtract(horas.stream().map(Hora::total).reduce(BigDecimal.ZERO, BigDecimal::add));
        return new Resumen(d, h, sedeId, total, medios, dias, descuentos, canal, canales, horas, sinHora);
    }

    /** Horas con ventas o devoluciones, en orden: cada devolución resta en la hora en que se hizo. */
    private static List<Hora> porHora(List<Venta> confirmadas, List<VentaDevolucion> devueltas) {
        Map<Integer, Hora> horas = new TreeMap<>();
        confirmadas.forEach(v -> horas.merge(horaDeLima(v.getFechaHora()),
                new Hora(horaDeLima(v.getFechaHora()), v.getTotal(), 1, BigDecimal.ZERO), Hora::mas));
        devueltas.forEach(x -> horas.merge(horaDeLima(x.getFechaHora()),
                new Hora(horaDeLima(x.getFechaHora()), x.getTotal().negate(), 0, x.getTotal()), Hora::mas));
        return List.copyOf(horas.values());
    }

    private static int horaDeLima(OffsetDateTime momento) {
        return momento.atZoneSameInstant(Fechas.ZONA).getHour();
    }

    /**
     * Medios de los que sale una devolución: lo que bajó el documento por cobrar, del medio a cuenta de la venta; lo
     * reembolsado en caja, del efectivo; y lo que queda (el reembolso pendiente de un pago en línea), de ese medio.
     */
    private Map<String, BigDecimal> mediosDevolucion(VentaDevolucion x, List<VentaDetalle.Pago> pagosVenta) {
        Map<String, BigDecimal> r = new TreeMap<>();
        String aCuenta = pagosVenta.stream().map(VentaDetalle.Pago::getMedioPago).filter(modo::esACuenta).findFirst()
                .orElse(null);
        String enLinea = pagosVenta.stream().map(VentaDetalle.Pago::getMedioPago).filter(modo::esEnLinea).findFirst()
                .orElse(null);
        String efectivo = modo.medioEfectivo();
        if (x.getACuenta().signum() > 0) r.merge(aCuenta == null ? efectivo : aCuenta, x.getACuenta(), BigDecimal::add);
        if (x.getEfectivo().signum() > 0) r.merge(efectivo, x.getEfectivo(), BigDecimal::add);
        BigDecimal resto = x.getTotal().subtract(x.getACuenta()).subtract(x.getEfectivo());
        if (resto.signum() > 0) r.merge(enLinea == null ? efectivo : enLinea, resto, BigDecimal::add);
        return r;
    }
}
