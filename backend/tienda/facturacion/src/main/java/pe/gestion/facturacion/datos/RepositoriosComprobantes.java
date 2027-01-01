package pe.gestion.facturacion.datos;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

/** Repositorios de los comprobantes, sus líneas, cuotas e historial, y de las ventas por emitir. */
public final class RepositoriosComprobantes {

    private RepositoriosComprobantes() {}

    public interface ComprobanteRepositorio extends JpaRepository<Comprobante, UUID> {

        /** Comprobantes de una venta (boletas, facturas y notas), del más antiguo al más reciente. */
        List<Comprobante> findByVentaIdOrderByCreadoEnAsc(UUID ventaId);

        /** Boletas y facturas no rechazadas de varias ventas, de la más antigua a la más reciente: (ventaId, serie, numero). */
        @Query("select c.ventaId, c.serie, c.numero from Comprobante c where c.ventaId in ?1 "
                + "and c.tipo in ('BOLETA', 'FACTURA') and c.estado <> 'RECHAZADO' order by c.creadoEn")
        List<Object[]> numerosDeVentas(Collection<UUID> ventas);

        Optional<Comprobante> findBySerieAndNumero(String serie, long numero);

        /** La boleta o factura vigente de la venta (no rechazada ni dada de baja); a lo sumo una. */
        @Query("select c from Comprobante c where c.ventaId = ?1 and c.tipo in ('BOLETA', 'FACTURA') "
                + "and c.estado not in ('RECHAZADO', 'ANULADO')")
        Optional<Comprobante> vigenteDeVenta(UUID ventaId);

        /**
         * El comprobante, si sigue PENDIENTE, con su fila bloqueada hasta el fin de la transacción; vacío si otro
         * proceso ya lo tiene bloqueado ({@code FOR UPDATE SKIP LOCKED}): dos envíos a la vez no lo mandan dos veces.
         */
        @Query(nativeQuery = true, value = "SELECT * FROM comprobante WHERE id = ?1 AND estado = 'PENDIENTE' "
                + "FOR UPDATE SKIP LOCKED")
        Optional<Comprobante> pendienteBloqueado(UUID id);

        /**
         * Marca fuera de plazo los comprobantes sin aceptar (PENDIENTE o ENVIADO) emitidos hasta {@code emitidosHasta}
         * (el día de emisión más el plazo de envío ya pasó). Devuelve cuántos marcó.
         */
        @Modifying
        @Transactional
        @Query(nativeQuery = true, value = "UPDATE comprobante SET fuera_de_plazo = TRUE, actualizado_en = ?2 "
                + "WHERE estado IN ('PENDIENTE', 'ENVIADO') AND NOT fuera_de_plazo AND fecha_emision <= ?1")
        int marcarFueraDePlazo(LocalDate emitidosHasta, OffsetDateTime ahora);

        /** Un comprobante PENDIENTE queda para reintentarse ya. Devuelve 0 si ya no estaba PENDIENTE. */
        @Modifying
        @Transactional
        @Query(nativeQuery = true, value = "UPDATE comprobante SET proximo_intento = ?2, actualizado_en = ?2 "
                + "WHERE id = ?1 AND estado = 'PENDIENTE'")
        int reintentarYa(UUID id, OffsetDateTime ahora);

        /**
         * Comprobantes PENDIENTE que toca enviar ({@code proximo_intento} nulo o ya pasado), del más antiguo al más
         * reciente y hasta {@code limite}. Deja fuera las boletas y notas de boleta de los proveedores que esperan el
         * resumen diario ({@code proveedoresConResumen}, con al menos un elemento) y las notas de crédito cuyo
         * comprobante no está aceptado.
         */
        @Query(nativeQuery = true, value = "SELECT c.id FROM comprobante c LEFT JOIN comprobante r ON r.id = "
                + "c.referencia_id WHERE c.estado = 'PENDIENTE' AND (c.proximo_intento IS NULL OR c.proximo_intento "
                + "<= ?1) AND NOT ((c.tipo = 'BOLETA' OR (c.tipo = 'NOTA_CREDITO' AND c.serie LIKE 'B%')) "
                + "AND COALESCE(c.proveedor, '') IN (?2)) AND NOT (c.tipo = 'NOTA_CREDITO' AND (r.estado IS NULL "
                + "OR r.estado NOT IN ('ACEPTADO', 'ACEPTADO_CON_OBSERVACIONES'))) "
                + "ORDER BY c.fecha_emision, c.emitido_en LIMIT ?3")
        List<UUID> porEnviar(OffsetDateTime ahora, Collection<String> proveedoresConResumen, int limite);

        /** Rechazados cuya venta (si tiene) no tiene otro comprobante vigente. */
        @Query("select c from Comprobante c where c.estado = 'RECHAZADO' and (c.ventaId is null or not exists "
                + "(select 1 from Comprobante o where o.ventaId = c.ventaId and o.tipo in ('BOLETA', 'FACTURA') "
                + "and o.estado not in ('RECHAZADO', 'ANULADO'))) order by c.fechaEmision, c.serie, c.numero")
        List<Comprobante> rechazadosSinReemplazo();

        /** Sin aceptar (PENDIENTE o ENVIADO) y emitidos hasta la fecha indicada. */
        @Query("select c from Comprobante c where c.estado in ('PENDIENTE', 'ENVIADO') and c.fechaEmision <= ?1 "
                + "order by c.fechaEmision, c.serie, c.numero")
        List<Comprobante> sinAceptarEmitidosHasta(LocalDate fecha);
    }

    public interface ComprobanteLineaRepositorio extends JpaRepository<ComprobanteLinea, UUID> {
        List<ComprobanteLinea> findByComprobanteIdOrderByOrdenAsc(UUID comprobanteId);
    }

    public interface ComprobanteCuotaRepositorio extends JpaRepository<ComprobanteCuota, UUID> {
        List<ComprobanteCuota> findByComprobanteIdOrderByNumeroAsc(UUID comprobanteId);
    }

    public interface ComprobanteEventoRepositorio extends JpaRepository<ComprobanteEvento, UUID> {
        List<ComprobanteEvento> findByComprobanteIdOrderByRegistradoEnAsc(UUID comprobanteId);
    }

    public interface VentaPorEmitirRepositorio extends JpaRepository<VentaPorEmitir, UUID> {
        List<VentaPorEmitir> findAllByOrderByFechaVentaAscCreadoEnAsc();
    }
}
