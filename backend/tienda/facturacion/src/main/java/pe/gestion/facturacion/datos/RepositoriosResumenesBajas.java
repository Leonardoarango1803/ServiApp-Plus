package pe.gestion.facturacion.datos;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * Repositorios del resumen diario, sus ítems y las comunicaciones de baja, y las consultas de comprobantes que usan
 * el resumen, la baja y las notas de crédito.
 */
public final class RepositoriosResumenesBajas {

    private RepositoriosResumenesBajas() {}

    /** Condiciones de un comprobante que puede ir en un resumen (boleta o nota de boleta PENDIENTE). */
    private static final String ADICIONABLE = "FROM comprobante c LEFT JOIN comprobante r ON r.id = c.referencia_id "
            + "WHERE c.estado = 'PENDIENTE' AND (c.tipo = 'BOLETA' OR (c.tipo = 'NOTA_CREDITO' AND c.serie LIKE 'B%')) "
            + "AND COALESCE(c.proveedor, '') IN (:conResumen) "
            + "AND (c.tipo <> 'NOTA_CREDITO' OR r.estado IN ('ACEPTADO', 'ACEPTADO_CON_OBSERVACIONES')) "
            + "AND NOT EXISTS (SELECT 1 FROM resumen_item i JOIN resumen_diario d ON d.id = i.resumen_id "
            + "WHERE i.comprobante_id = c.id AND d.estado IN ('PENDIENTE', 'ENVIADO')) ";

    /** Baja PENDIENTE de una boleta que viaja en el resumen y no está en un resumen en curso. */
    private static final String BAJA_DE_RESUMEN = "FROM comunicacion_baja b JOIN comprobante c ON c.id = "
            + "b.comprobante_id WHERE b.estado = 'PENDIENTE' AND b.identificador IS NULL "
            + "AND c.estado IN ('ACEPTADO', 'ACEPTADO_CON_OBSERVACIONES') "
            + "AND NOT EXISTS (SELECT 1 FROM resumen_item i JOIN resumen_diario d ON d.id = i.resumen_id "
            + "WHERE i.comprobante_id = c.id AND i.condicion = 'ANULAR' AND d.estado IN ('PENDIENTE', 'ENVIADO')) ";

    public interface ResumenDiarioRepositorio extends JpaRepository<ResumenDiario, UUID> {

        /** El resumen en ese estado, bloqueado; vacío si otro proceso lo tiene ({@code FOR UPDATE SKIP LOCKED}). */
        @Query(nativeQuery = true, value = "SELECT * FROM resumen_diario WHERE id = ?1 AND estado = ?2 "
                + "FOR UPDATE SKIP LOCKED")
        Optional<ResumenDiario> bloqueado(UUID id, String estado);

        /** Resúmenes en ese estado cuyo próximo intento (envío o consulta del ticket) ya llegó. */
        @Query("select r.id from ResumenDiario r where r.estado = ?1 and (r.proximoIntento is null "
                + "or r.proximoIntento <= ?2) order by r.creadoEn")
        List<UUID> porProcesar(String estado, OffsetDateTime ahora);

        @Query(nativeQuery = true, value = "SELECT count(*) FROM resumen_diario WHERE identificador LIKE ?1")
        long contarIdentificadores(String patron);

        @Query("select r from ResumenDiario r where r.fechaReferencia between ?1 and ?2 "
                + "order by r.creadoEn desc, r.identificador desc")
        Page<ResumenDiario> listar(LocalDate desde, LocalDate hasta, Pageable pagina);
    }

    public interface ResumenItemRepositorio extends JpaRepository<ResumenItem, ResumenItem.Clave> {

        List<ResumenItem> findByResumenId(UUID resumenId);

        long countByResumenIdAndCondicion(UUID resumenId, String condicion);
    }

    public interface ComunicacionBajaRepositorio extends JpaRepository<ComunicacionBaja, UUID> {

        /** La baja no rechazada (en curso o aceptada) del comprobante; a lo sumo una. */
        @Query("select b from ComunicacionBaja b where b.comprobanteId = ?1 and b.estado <> 'RECHAZADO'")
        Optional<ComunicacionBaja> vigente(UUID comprobanteId);

        /** Una comunicación de baja propia (con identificador) en ese estado, bloqueada ({@code SKIP LOCKED}). */
        @Query(nativeQuery = true, value = "SELECT * FROM comunicacion_baja WHERE id = ?1 AND estado = ?2 "
                + "AND identificador IS NOT NULL FOR UPDATE SKIP LOCKED")
        Optional<ComunicacionBaja> bloqueada(UUID id, String estado);

        /** Comunicaciones de baja propias en ese estado cuyo próximo intento ya llegó. */
        @Query("select b.id from ComunicacionBaja b where b.estado = ?1 and b.identificador is not null "
                + "and (b.proximoIntento is null or b.proximoIntento <= ?2) order by b.creadoEn")
        List<UUID> porProcesar(String estado, OffsetDateTime ahora);

        @Query(nativeQuery = true, value = "SELECT count(*) FROM comunicacion_baja WHERE identificador LIKE ?1")
        long contarIdentificadores(String patron);

        /** Bajas de boletas que esperan el resumen diario (condición ANULAR), de la más antigua a la más reciente. */
        @Query(nativeQuery = true, value = "SELECT b.* " + BAJA_DE_RESUMEN + "ORDER BY b.creado_en")
        List<ComunicacionBaja> paraResumen();
    }

    /** Consultas de comprobantes para el resumen diario, las notas de crédito y los tickets. */
    public interface ComprobantesResumenRepositorio extends Repository<Comprobante, UUID> {

        /**
         * Boletas y notas de boleta PENDIENTE de los proveedores que esperan el resumen ({@code conResumen}, con al
         * menos un elemento), emitidas entre las fechas y que no están en un resumen en curso; las notas, solo con su
         * boleta aceptada.
         */
        @Query(nativeQuery = true, value = "SELECT c.* " + ADICIONABLE + "AND c.fecha_emision BETWEEN :desde AND "
                + ":hasta ORDER BY c.fecha_emision, c.serie, c.numero")
        List<Comprobante> paraResumen(@Param("conResumen") Collection<String> conResumen,
                                      @Param("desde") LocalDate desde, @Param("hasta") LocalDate hasta);

        /**
         * Cuántos comprobantes y bajas esperan el resumen automático: boletas y notas (como {@link #paraResumen})
         * emitidas hasta {@code hasta}, y bajas de boletas pedidas antes de {@code inicioHoy}, que no estuvieron en
         * un resumen armado desde {@code inicioHoy} (un resumen rechazado no se repite el mismo día).
         */
        @Query(nativeQuery = true, value = "SELECT (SELECT count(*) " + ADICIONABLE + "AND c.fecha_emision <= :hasta "
                + "AND NOT EXISTS (SELECT 1 FROM resumen_item i JOIN resumen_diario d ON d.id = i.resumen_id "
                + "WHERE i.comprobante_id = c.id AND d.creado_en >= :inicioHoy)) + (SELECT count(*) "
                + BAJA_DE_RESUMEN + "AND b.creado_en < :inicioHoy AND NOT EXISTS (SELECT 1 FROM resumen_item i "
                + "JOIN resumen_diario d ON d.id = i.resumen_id WHERE i.comprobante_id = c.id "
                + "AND i.condicion = 'ANULAR' AND d.creado_en >= :inicioHoy))")
        long esperanResumen(@Param("conResumen") Collection<String> conResumen, @Param("hasta") LocalDate hasta,
                            @Param("inicioHoy") OffsetDateTime inicioHoy);

        /** Comprobantes ENVIADO con ticket propio (no los de un resumen) cuya consulta ya toca. */
        @Query(nativeQuery = true, value = "SELECT id FROM comprobante WHERE estado = 'ENVIADO' AND ticket IS NOT NULL "
                + "AND (proximo_intento IS NULL OR proximo_intento <= ?1) ORDER BY emitido_en")
        List<UUID> conTicketPorConsultar(OffsetDateTime ahora);

        /** El comprobante ENVIADO con ticket, bloqueado ({@code FOR UPDATE SKIP LOCKED}). */
        @Query(nativeQuery = true, value = "SELECT * FROM comprobante WHERE id = ?1 AND estado = 'ENVIADO' "
                + "AND ticket IS NOT NULL FOR UPDATE SKIP LOCKED")
        Optional<Comprobante> enviadoBloqueado(UUID id);

        /** Notas de crédito que se refieren al comprobante, de la más antigua a la más reciente. */
        @Query("select c from Comprobante c where c.referenciaId = ?1 and c.tipo = 'NOTA_CREDITO' "
                + "order by c.emitidoEn, c.numero")
        List<Comprobante> notasDe(UUID referenciaId);

        /** El comprobante con su fila bloqueada hasta el fin de la transacción. */
        @Query(nativeQuery = true, value = "SELECT * FROM comprobante WHERE id = ?1 FOR UPDATE")
        Optional<Comprobante> bloqueado(UUID id);

        /** Serializa el armado de resúmenes y la numeración de bajas de la empresa hasta el fin de la transacción. */
        @Query(nativeQuery = true, value = "SELECT 1 FROM (SELECT pg_advisory_xact_lock(hashtext(?1))) x")
        Integer bloquear(String clave);
    }
}
