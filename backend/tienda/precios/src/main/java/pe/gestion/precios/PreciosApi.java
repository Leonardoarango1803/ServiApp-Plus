package pe.gestion.precios;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** API pública de precios y promociones para otros módulos (simuladores). */
public interface PreciosApi {

    record EscalaDatos(BigDecimal desde, BigDecimal precio) {}

    /**
     * Datos de una promoción, como los recibe la API de promociones. {@code dias}: LUNES … DOMINGO. {@code modelos}:
     * modelos de producto, que abarcan todas sus variantes. {@code canales}: MOSTRADOR, WHATSAPP o WEB (vacío =
     * todos). {@code precioOferta} solo en PRECIO_OFERTA. Horario en hora de Lima; {@code cupo} y
     * {@code maxPorPedido} en unidades.
     */
    record PromocionDatos(String nombre, String tipo, BigDecimal porcentaje, BigDecimal monto, Integer lleva,
                          Integer paga, LocalDate desde, LocalDate hasta, List<String> dias,
                          List<UUID> productos, List<UUID> categorias, List<UUID> sedes,
                          List<EscalaDatos> escalas, List<UUID> modelos, List<String> canales,
                          BigDecimal precioOferta, LocalTime horaDesde, LocalTime horaHasta, BigDecimal cupo,
                          BigDecimal maxPorPedido) {

        public PromocionDatos(String nombre, String tipo, BigDecimal porcentaje, BigDecimal monto, Integer lleva,
                              Integer paga, LocalDate desde, LocalDate hasta, List<String> dias,
                              List<UUID> productos, List<UUID> categorias, List<UUID> sedes,
                              List<EscalaDatos> escalas, List<UUID> modelos) {
            this(nombre, tipo, porcentaje, monto, lleva, paga, desde, hasta, dias, productos, categorias, sedes,
                    escalas, modelos, null, null, null, null, null, null);
        }

        public PromocionDatos(String nombre, String tipo, BigDecimal porcentaje, BigDecimal monto, Integer lleva,
                              Integer paga, LocalDate desde, LocalDate hasta, List<String> dias,
                              List<UUID> productos, List<UUID> categorias, List<UUID> sedes,
                              List<EscalaDatos> escalas) {
            this(nombre, tipo, porcentaje, monto, lleva, paga, desde, hasta, dias, productos, categorias, sedes,
                    escalas, null);
        }
    }

    /**
     * Una promoción validada. {@code dias} vacío = todos los días; {@code sedes} y {@code canales} vacíos = todos;
     * horario, cupo y máximo por pedido nulos = sin límite.
     */
    record PromocionSimulada(String nombre, String tipo, BigDecimal porcentaje, BigDecimal monto, Integer lleva,
                             Integer paga, LocalDate desde, LocalDate hasta, Set<DayOfWeek> dias,
                             Set<UUID> productos, Set<UUID> categorias, Set<UUID> sedes, List<EscalaDatos> escalas,
                             Set<UUID> modelos, Set<String> canales, BigDecimal precioOferta, LocalTime horaDesde,
                             LocalTime horaHasta, BigDecimal cupo, BigDecimal maxPorPedido) {

        public PromocionSimulada {
            modelos = modelos == null ? Set.of() : modelos;
            canales = canales == null ? Set.of() : canales;
        }

        public PromocionSimulada(String nombre, String tipo, BigDecimal porcentaje, BigDecimal monto, Integer lleva,
                                 Integer paga, LocalDate desde, LocalDate hasta, Set<DayOfWeek> dias,
                                 Set<UUID> productos, Set<UUID> categorias, Set<UUID> sedes,
                                 List<EscalaDatos> escalas, Set<UUID> modelos) {
            this(nombre, tipo, porcentaje, monto, lleva, paga, desde, hasta, dias, productos, categorias, sedes,
                    escalas, modelos, Set.of(), null, null, null, null, null);
        }

        public PromocionSimulada(String nombre, String tipo, BigDecimal porcentaje, BigDecimal monto, Integer lleva,
                                 Integer paga, LocalDate desde, LocalDate hasta, Set<DayOfWeek> dias,
                                 Set<UUID> productos, Set<UUID> categorias, Set<UUID> sedes,
                                 List<EscalaDatos> escalas) {
            this(nombre, tipo, porcentaje, monto, lleva, paga, desde, hasta, dias, productos, categorias, sedes,
                    escalas, Set.of());
        }

        public boolean rigeEl(LocalDate fecha) {
            return !fecha.isBefore(desde) && !fecha.isAfter(hasta) && (dias.isEmpty() || dias.contains(fecha.getDayOfWeek()));
        }
    }

    /** Una promoción registrada, con su regla. */
    record PromocionInfo(UUID id, String estado, OffsetDateTime creadoEn, PromocionSimulada regla) {}

    /** Todas las promociones de la empresa, activas o pausadas. */
    List<PromocionInfo> promociones();

    /**
     * Una campaña para simularla: vigencia, canales (vacío = todos), productos destacados (con las variantes de sus
     * modelos) y sus promociones.
     */
    record CampanaInfo(UUID id, String codigo, String nombre, LocalDate desde, LocalDate hasta, Set<String> canales,
                       Set<UUID> productos, List<PromocionInfo> promociones) {}

    java.util.Optional<CampanaInfo> campana(UUID campanaId);

    /** Valida los datos con las mismas reglas que el registro de promociones, sin guardar nada. */
    PromocionSimulada validarPromocion(PromocionDatos datos);

    /** Descuento de la promoción sobre una línea de {@code cantidad} unidades a {@code precio}, a céntimos. */
    BigDecimal descuento(PromocionSimulada promocion, BigDecimal cantidad, BigDecimal precio);

    /**
     * Productos activos que alcanza la promoción: los indicados, las variantes de sus modelos y los de sus categorías
     * y subcategorías. Si
     * {@code productoIds} no es nulo, se limita a esos.
     */
    Set<UUID> productosAlcanzados(PromocionSimulada promocion, Collection<UUID> productoIds);

    /**
     * Costo base de cada producto según la configuración de precios: promedio o último costo de compra. Los
     * productos sin costo (nulo o 0) no aparecen.
     */
    Map<UUID, BigDecimal> costosBase(Collection<UUID> productoIds);

    /** Registra la promoción con las mismas validaciones que la API y devuelve su id. */
    UUID crearPromocion(PromocionDatos datos);
}
