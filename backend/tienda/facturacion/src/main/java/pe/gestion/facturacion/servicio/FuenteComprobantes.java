package pe.gestion.facturacion.servicio;

import java.sql.Date;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import pe.gestion.compartido.api.FuenteVencimientos;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.compartido.tiempo.Fechas;
import pe.gestion.facturacion.datos.Comprobante;
import pe.gestion.facturacion.datos.RepositoriosComprobantes.ComprobanteRepositorio;
import pe.gestion.facturacion.datos.RepositoriosComprobantes.VentaPorEmitirRepositorio;
import pe.gestion.facturacion.datos.VentaPorEmitir;

/**
 * Avisos de comprobantes electrónicos para la bandeja (fuente COMPROBANTE, módulo FACTURACION, permiso
 * {@code FACTURACION:EMITIR}). Cada aviso vence al terminar el plazo de envío y lleva la sede del comprobante o de la
 * venta:
 * <ul>
 *   <li>comprobantes rechazados, salvo los de una venta que ya tiene otro comprobante vigente;</li>
 *   <li>comprobantes sin aceptar (PENDIENTE o ENVIADO) a los que les queda un día o menos del plazo, o que ya lo
 *   pasaron;</li>
 *   <li>resúmenes diarios rechazados que todavía tienen comprobantes sin aceptar (de toda la empresa, sin sede);</li>
 *   <li>ventas por emitir (sin cuenta, sin serie o dado de baja; las de un comprobante rechazado ya tienen su aviso).</li>
 * </ul>
 */
@Component
@Order(90)
class FuenteComprobantes implements FuenteVencimientos {

    private final ComprobanteRepositorio comprobantes;
    private final VentaPorEmitirRepositorio porEmitir;
    private final EmisionComprobantes emision;

    @PersistenceContext
    private EntityManager em;

    FuenteComprobantes(ComprobanteRepositorio comprobantes, VentaPorEmitirRepositorio porEmitir,
                       EmisionComprobantes emision) {
        this.comprobantes = comprobantes;
        this.porEmitir = porEmitir;
        this.emision = emision;
    }

    @Override public String fuente() { return COMPROBANTE; }
    @Override public String modulo() { return Modulos.FACTURACION; }
    @Override public Set<String> permisos() { return Set.of("FACTURACION:EMITIR"); }

    @Override
    @Transactional(readOnly = true)
    public List<Vencimiento> pendientes(LocalDate hasta) {
        int plazo = emision.plazoEnvio();
        LocalDate hoy = Fechas.hoy();
        List<Vencimiento> r = new ArrayList<>();
        for (Comprobante c : comprobantes.rechazadosSinReemplazo()) {
            r.add(new Vencimiento(c.id, c.tipoLegible() + " " + c.numeroCompleto() + " rechazada"
                    + (c.codigoRespuesta == null ? "" : " (" + c.codigoRespuesta + ")"), c.clienteNombre, c.total,
                    c.fechaEmision.plusDays(plazo), c.sedeId));
        }
        // Les queda un día o menos: fecha de emisión + plazo <= mañana.
        for (Comprobante c : comprobantes.sinAceptarEmitidosHasta(hoy.plusDays(1).minusDays(plazo))) {
            LocalDate vence = c.fechaEmision.plusDays(plazo);
            r.add(new Vencimiento(c.id, c.tipoLegible() + " " + c.numeroCompleto()
                    + (vence.isBefore(hoy) ? " fuera de su plazo de envío" : " por vencer su plazo de envío"),
                    c.clienteNombre, c.total, vence, c.sedeId));
        }
        for (Object[] f : resumenesRechazados()) {
            LocalDate referencia = f[1] instanceof LocalDate d ? d : ((Date) f[1]).toLocalDate();
            r.add(new Vencimiento((UUID) f[0], "Resumen diario " + f[2] + " rechazado", null, null,
                    referencia.plusDays(plazo), null));
        }
        for (VentaPorEmitir v : porEmitir.findAllByOrderByFechaVentaAscCreadoEnAsc()) {
            if (VentaPorEmitir.RECHAZADO.equals(v.motivo)) {
                continue;
            }
            r.add(new Vencimiento(v.ventaId, "Venta " + (v.ventaNumero == null ? "" : v.ventaNumero + " ")
                    + "por emitir" + motivo(v.motivo), v.clienteNombre, v.total, v.fechaVenta.plusDays(plazo),
                    v.sedeId));
        }
        return r.stream().filter(v -> !v.vencimiento().isAfter(hasta)).toList();
    }

    private static String motivo(String motivo) {
        return switch (motivo) {
            case VentaPorEmitir.SIN_CUENTA -> ": sin cuenta del proveedor";
            case VentaPorEmitir.SIN_SERIE -> ": sin serie en la sede";
            case VentaPorEmitir.BAJA -> ": comprobante dado de baja";
            default -> "";
        };
    }

    /** Resúmenes rechazados con algún comprobante sin aceptar ni anular (la tabla es del resumen diario). */
    @SuppressWarnings("unchecked")
    private List<Object[]> resumenesRechazados() {
        return em.createNativeQuery("SELECT r.id, r.fecha_referencia, r.identificador FROM resumen_diario r "
                + "WHERE r.estado = 'RECHAZADO' AND EXISTS (SELECT 1 FROM resumen_item i JOIN comprobante c "
                + "ON c.id = i.comprobante_id WHERE i.resumen_id = r.id AND c.estado NOT IN ('ACEPTADO', "
                + "'ACEPTADO_CON_OBSERVACIONES', 'ANULADO')) ORDER BY r.fecha_referencia").getResultList();
    }
}
