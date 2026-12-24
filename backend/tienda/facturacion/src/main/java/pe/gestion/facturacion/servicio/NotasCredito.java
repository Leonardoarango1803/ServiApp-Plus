package pe.gestion.facturacion.servicio;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.compartido.api.VentasComprobante;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.seguridad.UsuarioActual;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.facturacion.datos.Comprobante;
import pe.gestion.facturacion.datos.ComprobanteEvento;
import pe.gestion.facturacion.datos.ComprobanteLinea;
import pe.gestion.facturacion.datos.RepositoriosComprobantes.ComprobanteEventoRepositorio;
import pe.gestion.facturacion.datos.RepositoriosComprobantes.ComprobanteLineaRepositorio;
import pe.gestion.facturacion.datos.RepositoriosComprobantes.ComprobanteRepositorio;
import pe.gestion.facturacion.datos.RepositoriosComprobantes.VentaPorEmitirRepositorio;
import pe.gestion.facturacion.datos.RepositoriosResumenesBajas.ComprobantesResumenRepositorio;
import pe.gestion.facturacion.datos.SerieComprobante;

/**
 * Notas de crédito (tipo 07) de las boletas y facturas de las ventas, en la transacción de ventas:
 * <ul>
 *   <li>por anulación de la operación (catálogo 09, código 01) al anular la venta, por todo lo que el comprobante
 *   todavía no tiene cubierto por otras notas (si hubo devoluciones, lo que queda);</li>
 *   <li>por devolución por ítem (código 07) al registrar una devolución parcial, con las líneas y cantidades devueltas,
 *   y sus importes calculados como en el comprobante (su afectación y su tasa de IGV).</li>
 * </ul>
 * La nota usa la serie activa de notas de crédito de la sede del comprobante para su tipo (NOTA_CREDITO_BOLETA o
 * NOTA_CREDITO_FACTURA); sin ella responde 422 {@code SIN_SERIE_NOTA_CREDITO}, y la anulación o la devolución se
 * revierte: una venta con comprobante no se anula ni se devuelve sin su nota. La suma de las notas vigentes de un
 * comprobante no puede superar su total (422 {@code NOTA_EXCEDE_COMPROBANTE}).
 * <p>
 * La nota queda PENDIENTE, con la cuenta y el modo del comprobante, y se envía recién cuando este queda aceptado
 * ({@link EnvioComprobantes} y el resumen diario la esperan). Si el comprobante queda RECHAZADO o ANULADO, sus notas
 * pendientes quedan ANULADO ({@link #referenciaSinValidez}).
 */
@Service
public class NotasCredito {

    public static final String MOTIVO_ANULACION = "01";
    public static final String MOTIVO_DEVOLUCION = "07";
    public static final String TEXTO_ANULACION = "Anulación de la operación";
    public static final String TEXTO_DEVOLUCION = "Devolución por ítem";
    private static final String VENTA_ANULADA = "ANULADA";

    private final ComprobanteRepositorio comprobantes;
    private final ComprobanteLineaRepositorio lineas;
    private final ComprobanteEventoRepositorio eventos;
    private final ComprobantesResumenRepositorio consultas;
    private final VentaPorEmitirRepositorio porEmitir;
    private final SeriesFacturacionServicio series;
    private final EmisionComprobantes emision;
    private final VentasComprobante ventas;

    NotasCredito(ComprobanteRepositorio comprobantes, ComprobanteLineaRepositorio lineas,
                 ComprobanteEventoRepositorio eventos, ComprobantesResumenRepositorio consultas,
                 VentaPorEmitirRepositorio porEmitir, SeriesFacturacionServicio series, EmisionComprobantes emision,
                 VentasComprobante ventas) {
        this.comprobantes = comprobantes;
        this.lineas = lineas;
        this.eventos = eventos;
        this.consultas = consultas;
        this.porEmitir = porEmitir;
        this.series = series;
        this.emision = emision;
        this.ventas = ventas;
    }

    /**
     * La venta se anuló: sale de las ventas por emitir y, si tiene una boleta o factura vigente (PENDIENTE, ENVIADO o
     * aceptada), se emite su nota de crédito por anulación. Con el comprobante rechazado o dado de baja no hay nota.
     * Devuelve la nota, si se emitió.
     */
    @Transactional
    public Optional<Comprobante> alAnular(UUID ventaId) {
        porEmitir.findById(ventaId).ifPresent(porEmitir::delete);
        Optional<Comprobante> vigente = comprobantes.vigenteDeVenta(ventaId);
        if (vigente.isEmpty()) {
            return Optional.empty();
        }
        Comprobante ref = vigente.get();
        // Lo que ya cubren otras notas (devoluciones) se descuenta, por línea de la venta.
        Map<UUID, BigDecimal[]> cubierto = new HashMap<>();
        for (Comprobante n : notasVigentes(ref.id)) {
            for (ComprobanteLinea l : lineas.findByComprobanteIdOrderByOrdenAsc(n.id)) {
                if (l.ventaLineaId != null) {
                    BigDecimal[] acum = cubierto.computeIfAbsent(l.ventaLineaId,
                            k -> new BigDecimal[] {BigDecimal.ZERO, BigDecimal.ZERO});
                    acum[0] = acum[0].add(l.cantidad);
                    acum[1] = acum[1].add(l.importe);
                }
            }
        }
        List<CalculoComprobante.Entrada> entradas = new ArrayList<>();
        for (ComprobanteLinea l : lineas.findByComprobanteIdOrderByOrdenAsc(ref.id)) {
            BigDecimal[] c = l.ventaLineaId == null ? null : cubierto.get(l.ventaLineaId);
            BigDecimal cantidad = c == null ? l.cantidad : l.cantidad.subtract(c[0]);
            BigDecimal importe = c == null ? l.importe : l.importe.subtract(c[1]);
            if (cantidad.signum() > 0 && importe.signum() >= 0) {
                entradas.add(entrada(l, cantidad, importe));
            }
        }
        if (entradas.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(emitir(ref, Comprobante.ANULACION, MOTIVO_ANULACION, TEXTO_ANULACION, null, entradas));
    }

    /**
     * Se registró una devolución parcial: si la venta tiene una boleta o factura vigente, se emite su nota de crédito
     * por devolución con las líneas devueltas. Sin comprobante vigente no hace nada. Devuelve la nota, si se emitió.
     */
    @Transactional
    public Optional<Comprobante> alDevolver(UUID ventaId, UUID devolucionId) {
        Optional<Comprobante> vigente = comprobantes.vigenteDeVenta(ventaId);
        if (vigente.isEmpty()) {
            return Optional.empty();
        }
        Comprobante ref = vigente.get();
        VentasComprobante.Devolucion d = ventas.devolucion(devolucionId)
                .orElseThrow(() -> new IllegalStateException("No se encontró la devolución " + devolucionId));
        Map<UUID, ComprobanteLinea> originales = new HashMap<>();
        for (ComprobanteLinea l : lineas.findByComprobanteIdOrderByOrdenAsc(ref.id)) {
            if (l.ventaLineaId != null) {
                originales.putIfAbsent(l.ventaLineaId, l);
            }
        }
        List<CalculoComprobante.Entrada> entradas = new ArrayList<>();
        for (VentasComprobante.Linea l : d.lineas()) {
            ComprobanteLinea o = l.ventaLineaId() == null ? null : originales.get(l.ventaLineaId());
            if (o != null) {
                entradas.add(entrada(o, l.cantidad(), l.importe()));
            } else {
                entradas.add(new CalculoComprobante.Entrada(l.ventaLineaId(), l.productoId(), l.codigo(),
                        l.descripcion(), l.servicio() ? EmisionComprobantes.UNIDAD_SERVICIO
                                : emision.unidadSunat(l.unidad()).orElse(EmisionComprobantes.UNIDAD_BIENES),
                        l.cantidad(), l.importe(), l.afectacion()));
            }
        }
        if (entradas.isEmpty()) {
            return Optional.empty();
        }
        String motivo = d.motivo() == null || d.motivo().isBlank() ? TEXTO_DEVOLUCION
                : TEXTO_DEVOLUCION + ": " + d.motivo().trim();
        return Optional.of(emitir(ref, Comprobante.DEVOLUCION, MOTIVO_DEVOLUCION, motivo, devolucionId, entradas));
    }

    /**
     * El comprobante dejó de ser válido (RECHAZADO o ANULADO): sus notas de crédito PENDIENTE no se enviarán y quedan
     * ANULADO, con un evento. Si su venta está anulada, la venta no vuelve a las ventas por emitir.
     */
    @Transactional
    public void referenciaSinValidez(Comprobante c) {
        if (Comprobante.NOTA_CREDITO.equals(c.tipo)) {
            return;
        }
        for (Comprobante n : consultas.notasDe(c.id)) {
            if (!Comprobante.PENDIENTE.equals(n.estado)) {
                continue;
            }
            String anterior = n.estado;
            n.estado = Comprobante.ANULADO;
            n.proximoIntento = null;
            n.actualizadoEn = OffsetDateTime.now();
            comprobantes.save(n);
            eventos.save(ComprobanteEvento.de(n, ComprobanteEvento.NOTA, anterior, null, "Anulada sin enviarse: "
                    + c.tipoLegible().toLowerCase(Locale.ROOT) + " " + c.numeroCompleto() + " quedó "
                    + c.estado, null));
        }
        if (c.ventaId != null && ventas.venta(c.ventaId).map(v -> VENTA_ANULADA.equals(v.estado())).orElse(false)) {
            porEmitir.findById(c.ventaId).ifPresent(porEmitir::delete);
        }
    }

    // ---------- Internos ----------

    /** Notas de crédito del comprobante que cuentan para su tope: todas salvo las rechazadas y las anuladas. */
    private List<Comprobante> notasVigentes(UUID referenciaId) {
        return consultas.notasDe(referenciaId).stream()
                .filter(n -> !Comprobante.RECHAZADO.equals(n.estado) && !Comprobante.ANULADO.equals(n.estado))
                .toList();
    }

    private static CalculoComprobante.Entrada entrada(ComprobanteLinea l, BigDecimal cantidad, BigDecimal importe) {
        return new CalculoComprobante.Entrada(l.ventaLineaId, l.productoId, l.codigo, l.descripcion, l.unidadSunat,
                cantidad, importe, l.afectacion);
    }

    private Comprobante emitir(Comprobante ref, String origen, String motivoCodigo, String motivo, UUID devolucionId,
                               List<CalculoComprobante.Entrada> entradas) {
        String tipoSerie = Comprobante.BOLETA.equals(ref.tipo) ? SerieComprobante.NOTA_CREDITO_BOLETA
                : SerieComprobante.NOTA_CREDITO_FACTURA;
        Optional<SerieComprobante> serie = series.serieActivaBloqueada(ref.sedeId, tipoSerie);
        if (serie.isEmpty()) {
            throw ErrorNegocio.regla("SIN_SERIE_NOTA_CREDITO", "La sede no tiene una serie activa de notas de crédito "
                    + "de " + (Comprobante.BOLETA.equals(ref.tipo) ? "boletas" : "facturas") + ": la venta tiene el "
                    + "comprobante " + ref.numeroCompleto() + " y necesita su nota de crédito")
                    .con("comprobanteId", ref.id).con("tipoSerie", tipoSerie);
        }
        CalculoComprobante.Resultado calculo = CalculoComprobante.calcular(entradas, ref.tasaIgv);
        BigDecimal notas = notasVigentes(ref.id).stream().map(n -> n.total).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal disponible = ref.total.subtract(notas);
        if (calculo.total().compareTo(disponible) > 0) {
            throw ErrorNegocio.regla("NOTA_EXCEDE_COMPROBANTE", "Las notas de crédito de " + ref.numeroCompleto()
                    + " sumarían " + CalculoComprobante.dinero(notas.add(calculo.total())) + ", más que su total "
                    + ref.total).con("comprobanteId", ref.id).con("disponible", CalculoComprobante.dinero(disponible));
        }
        long numero = series.tomarNumero(serie.get());
        UUID usuario = UsuarioActual.id().orElse(null);

        Comprobante c = new Comprobante();
        c.tipo = Comprobante.NOTA_CREDITO;
        c.tipoSunat = Comprobante.SUNAT_NOTA_CREDITO;
        c.serie = serie.get().serie;
        c.numero = numero;
        c.sedeId = ref.sedeId;
        c.origen = origen;
        c.ventaId = ref.ventaId;
        c.devolucionId = devolucionId;
        c.referenciaId = ref.id;
        c.motivoNotaCodigo = motivoCodigo;
        c.motivoNota = EmisionComprobantes.recortar(motivo, 250);
        c.fechaEmision = Fechas.hoy();
        c.clienteId = ref.clienteId;
        c.clienteTipoDocumento = ref.clienteTipoDocumento;
        c.clienteNumeroDocumento = ref.clienteNumeroDocumento;
        c.clienteNombre = ref.clienteNombre;
        c.clienteDireccion = ref.clienteDireccion;
        c.moneda = ref.moneda;
        c.tasaIgv = ref.tasaIgv;
        c.gravadas = calculo.gravadas();
        c.exoneradas = calculo.exoneradas();
        c.inafectas = calculo.inafectas();
        c.igv = calculo.igv();
        c.total = calculo.total();
        c.formaPago = Comprobante.CONTADO;
        c.estado = Comprobante.PENDIENTE;
        c.prueba = ref.prueba;
        c.cuentaId = ref.cuentaId;
        c.proveedor = ref.proveedor;
        c.creadoPor = usuario;
        comprobantes.saveAndFlush(c);
        emision.guardarLineas(c, calculo);
        eventos.save(ComprobanteEvento.de(c, ComprobanteEvento.EMISION, null, null, "Nota de crédito "
                + c.numeroCompleto() + " emitida por " + c.total + ", por " + (Comprobante.ANULACION.equals(origen)
                ? "anulación de la operación" : "devolución") + ", referida a " + ref.numeroCompleto()
                + (c.prueba ? " (de prueba)" : ""), usuario));
        emision.publicarEmitido(c.id);
        return c;
    }
}
