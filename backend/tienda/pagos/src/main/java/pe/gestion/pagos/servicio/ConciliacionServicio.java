package pe.gestion.pagos.servicio;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.compartido.api.CobrosEnLinea;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.pagos.datos.Pagos.Cobro;
import pe.gestion.pagos.datos.Pagos.CobroEvento;
import pe.gestion.pagos.datos.Pagos.Reembolso;
import pe.gestion.pagos.datos.RepositoriosPagos.CobroEventoRepositorio;
import pe.gestion.pagos.datos.RepositoriosPagos.CobroRepositorio;
import pe.gestion.pagos.datos.RepositoriosPagos.ReembolsoRepositorio;

/**
 * Consulta de cobros y conciliación del período ({@code PAGOS_EN_LINEA:VER}): cada cobro con su comisión, lo
 * reembolsado y el neto, y los totales cobrado, reembolsado, comisión y neto de los cobros aprobados.
 */
@Service
public class ConciliacionServicio {

    /** Estados en los que el dinero se cobró. */
    static final Set<String> COBRADOS = Set.of(CobrosEnLinea.APROBADO, CobrosEnLinea.REEMBOLSADO,
            CobrosEnLinea.REEMBOLSADO_PARCIAL);

    public record ReembolsoVista(UUID id, BigDecimal monto, String motivo, String tipo, String referencia,
                                 String resultado, String error, OffsetDateTime registradoEn,
                                 OffsetDateTime resueltoEn, UUID resueltoPor) {}

    public record EventoVista(String origen, String estado, String anterior, String detalle,
                              OffsetDateTime recibidoEn) {}

    /** {@code neto}: lo cobrado menos lo reembolsado. */
    public record CobroVista(UUID id, String referencia, String descripcion, String pasarela, String modo,
                             String estado, BigDecimal monto, String moneda, BigDecimal comision, BigDecimal reembolsado,
                             BigDecimal neto, String medio, String urlPago, OffsetDateTime venceEn,
                             BigDecimal montoInformado, String monedaInformada, OffsetDateTime aprobadoEn,
                             OffsetDateTime creadoEn, List<EventoVista> eventos, List<ReembolsoVista> reembolsos) {}

    /** {@code neto}: lo cobrado menos lo reembolsado y la comisión, lo que recibe el negocio. */
    public record FilaConciliacion(UUID cobroId, String referencia, String descripcion, OffsetDateTime fecha,
                                   String estado, String pasarela, String modo, String medio, BigDecimal monto,
                                   BigDecimal comision, BigDecimal reembolsado, BigDecimal neto,
                                   List<ReembolsoVista> reembolsos) {}

    public record Totales(BigDecimal cobrado, BigDecimal reembolsado, BigDecimal comision, BigDecimal neto) {}

    public record Conciliacion(LocalDate desde, LocalDate hasta, List<FilaConciliacion> cobros, Totales totales) {}

    private final CobroRepositorio cobros;
    private final CobroEventoRepositorio eventos;
    private final ReembolsoRepositorio reembolsos;

    ConciliacionServicio(CobroRepositorio cobros, CobroEventoRepositorio eventos, ReembolsoRepositorio reembolsos) {
        this.cobros = cobros;
        this.eventos = eventos;
        this.reembolsos = reembolsos;
    }

    @Transactional(readOnly = true)
    public CobroVista obtener(UUID id) {
        Cobro c = cobros.findById(id).orElseThrow(() -> ErrorNegocio.noEncontrado("No existe el cobro " + id));
        List<EventoVista> ev = eventos.findByCobroIdOrderByRecibidoEnAsc(id).stream()
                .map(ConciliacionServicio::evento).toList();
        List<ReembolsoVista> re = reembolsos.findByCobroIdOrderByRegistradoEnAsc(id).stream()
                .map(ConciliacionServicio::reembolso).toList();
        return new CobroVista(c.id, c.pedidoRef, c.descripcion, c.pasarela, c.modo, c.estado, c.monto, c.moneda,
                c.comision, c.reembolsado, c.monto.subtract(c.reembolsado), c.medio, c.urlPago, c.venceEn,
                c.montoInformado, c.monedaInformada, c.aprobadoEn, c.creadoEn, ev, re);
    }

    /** Cobros creados en el período (fechas de Lima), con filtros opcionales, y los totales de los cobrados. */
    @Transactional(readOnly = true)
    public Conciliacion conciliar(LocalDate desde, LocalDate hasta, String estado, String pasarela, String modo) {
        if (desde == null || hasta == null) {
            throw ErrorNegocio.validacion("desde", "Indique el período con desde y hasta");
        }
        if (hasta.isBefore(desde)) {
            throw ErrorNegocio.validacion("hasta", "La fecha final es anterior a la inicial");
        }
        OffsetDateTime inicio = desde.atStartOfDay(Fechas.ZONA).toOffsetDateTime();
        OffsetDateTime fin = hasta.plusDays(1).atStartOfDay(Fechas.ZONA).toOffsetDateTime();
        List<Cobro> lista = cobros.creadosEntre(inicio, fin).stream()
                .filter(c -> estado == null || estado.equals(c.estado))
                .filter(c -> pasarela == null || pasarela.equals(c.pasarela))
                .filter(c -> modo == null || modo.equals(c.modo))
                .toList();
        Map<UUID, List<ReembolsoVista>> porCobro = lista.isEmpty() ? Map.of()
                : reembolsos.findByCobroIdIn(lista.stream().map(c -> c.id).toList()).stream()
                        .collect(Collectors.groupingBy(r -> r.cobroId,
                                Collectors.mapping(ConciliacionServicio::reembolso, Collectors.toList())));
        BigDecimal cobrado = BigDecimal.ZERO;
        BigDecimal reembolsado = BigDecimal.ZERO;
        BigDecimal comision = BigDecimal.ZERO;
        List<FilaConciliacion> filas = new java.util.ArrayList<>();
        for (Cobro c : lista) {
            boolean cobradoOk = COBRADOS.contains(c.estado);
            BigDecimal com = c.comision == null ? BigDecimal.ZERO : c.comision;
            BigDecimal neto = cobradoOk ? c.monto.subtract(c.reembolsado).subtract(com) : BigDecimal.ZERO;
            filas.add(new FilaConciliacion(c.id, c.pedidoRef, c.descripcion, c.creadoEn, c.estado, c.pasarela, c.modo,
                    c.medio, c.monto, c.comision, c.reembolsado, neto, porCobro.getOrDefault(c.id, List.of())));
            if (cobradoOk) {
                cobrado = cobrado.add(c.monto);
                reembolsado = reembolsado.add(c.reembolsado);
                comision = comision.add(com);
            }
        }
        return new Conciliacion(desde, hasta, filas,
                new Totales(cobrado, reembolsado, comision, cobrado.subtract(reembolsado).subtract(comision)));
    }

    private static EventoVista evento(CobroEvento e) {
        return new EventoVista(e.origen, e.estado, e.anterior, e.detalle, e.recibidoEn);
    }

    private static ReembolsoVista reembolso(Reembolso r) {
        return new ReembolsoVista(r.id, r.monto, r.motivo, r.tipo, r.referencia, r.resultado, r.error,
                r.registradoEn, r.resueltoEn, r.resueltoPor);
    }
}
