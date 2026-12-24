package pe.gestion.compartido.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import pe.gestion.compartido.error.ErrorNegocio;

/**
 * Promociones y cupones aplicados a una venta detallada. Lo implementa el módulo de precios; ventas lo usa solo si
 * existe y {@link #disponible()} es verdadero, y si no calcula la venta como antes.
 */
public interface PromocionesVenta {

    String ORIGEN_PROMOCION = "PROMOCION";
    String ORIGEN_PERSONAL = "PERSONAL";
    String ORIGEN_MANUAL = "MANUAL";
    String ORIGEN_NINGUNO = "NINGUNO";

    String CUPON_NO_VALIDO = "CUPON_NO_VALIDO";
    String CUPONES_NO_DISPONIBLES = "CUPONES_NO_DISPONIBLES";

    /** Canales de una venta o pedido. */
    String MOSTRADOR = "MOSTRADOR";
    String WHATSAPP = "WHATSAPP";
    String WEB = "WEB";
    List<String> CANALES = List.of(MOSTRADOR, WHATSAPP, WEB);

    /** Tipos de consumo del cupo de una oferta. */
    String CUPO_VENTA = "VENTA";
    String CUPO_PEDIDO = "PEDIDO";

    /**
     * Línea de la venta. {@code precioUnitario} es el que pidió el usuario (nulo = precio base);
     * {@code descuentoManual} el que puso a mano (nulo = ninguno); {@code descuentoPersonal} el del personal
     * calculado por ventas (nulo = no se pidió).
     */
    record Linea(UUID productoId, BigDecimal cantidad, BigDecimal precioBase, BigDecimal precioUnitario,
                 BigDecimal descuentoManual, BigDecimal descuentoPersonal) {}

    /**
     * Descuento final de la línea y su origen; promoción solo si el origen es PROMOCION. {@code unidadesPromocion}
     * son las unidades que llevan la promoción (nulo = toda la línea): menos que la cantidad cuando el cupo o el
     * máximo por pedido no alcanzan, y entonces el resto va al precio normal (ver {@link #partir}).
     */
    record LineaResultado(BigDecimal descuento, UUID promocionId, String promocion, String origen,
                          BigDecimal unidadesPromocion) {

        public LineaResultado(BigDecimal descuento, UUID promocionId, String promocion, String origen) {
            this(descuento, promocionId, promocion, origen, null);
        }

        /** La promoción alcanza solo una parte de las unidades de la línea. */
        public boolean parcial(BigDecimal cantidad) {
            return unidadesPromocion != null && unidadesPromocion.compareTo(cantidad) < 0;
        }
    }

    /** Resultado del cupón; {@code falta} solo con motivo MONTO_MINIMO. */
    record CuponResultado(UUID cuponId, String codigo, boolean valido, String motivo, BigDecimal falta,
                          BigDecimal descuento) {}

    record Resultado(List<LineaResultado> lineas, CuponResultado cupon) {}

    /** Una parte de una línea: la línea original ({@code indice}) entera, o sus unidades con o sin la promoción. */
    record Parte(int indice, Linea linea, LineaResultado resultado) {}

    /**
     * Parte en dos las líneas cuya promoción alcanza solo algunas unidades: una con la promoción y su descuento, y
     * otra al precio normal sin descuento. Las demás quedan enteras. Así se guardan como dos líneas del mismo producto.
     */
    static List<Parte> partir(List<Linea> lineas, Resultado r) {
        List<Parte> partes = new ArrayList<>();
        for (int i = 0; i < lineas.size(); i++) {
            Linea l = lineas.get(i);
            LineaResultado lr = r.lineas().get(i);
            if (ORIGEN_PROMOCION.equals(lr.origen()) && lr.parcial(l.cantidad())) {
                BigDecimal u = lr.unidadesPromocion();
                partes.add(new Parte(i, new Linea(l.productoId(), u, l.precioBase(), l.precioUnitario(), null, null),
                        lr));
                partes.add(new Parte(i, new Linea(l.productoId(), l.cantidad().subtract(u), l.precioBase(),
                        l.precioUnitario(), null, null), new LineaResultado(BigDecimal.ZERO.setScale(2), null, null,
                        ORIGEN_NINGUNO, null)));
            } else {
                partes.add(new Parte(i, l, lr));
            }
        }
        return partes;
    }

    /** Resultado alineado con las partes. */
    static Resultado alineado(List<Parte> partes, CuponResultado cupon) {
        return new Resultado(partes.stream().map(Parte::resultado).toList(), cupon);
    }

    /**
     * Oferta con horario o cupo, para mostrarla: fin de la vigencia y del horario, cupo total y unidades restantes
     * (nulos si no tiene).
     */
    record Oferta(UUID promocionId, LocalDate hasta, LocalTime horaHasta, BigDecimal cupo, BigDecimal restante) {}

    /** El módulo de precios está activo en la empresa actual. */
    boolean disponible();

    /** Aplica los cambios de precio programados hasta {@code hoy}; se llama antes de leer los precios. */
    void aplicarPreciosProgramados(LocalDate hoy);

    /**
     * Resuelve el descuento de cada línea y el cupón (nulo o en blanco = sin cupón) en el canal de la venta o el
     * pedido, sin guardar nada. Las promociones con cupo usan las unidades restantes sin bloquear.
     */
    Resultado calcular(UUID sedeId, OffsetDateTime momento, List<Linea> lineas, String cupon, String canal);

    /** Como {@link #calcular(UUID, OffsetDateTime, List, String, String)} en el canal MOSTRADOR. */
    default Resultado calcular(UUID sedeId, OffsetDateTime momento, List<Linea> lineas, String cupon) {
        return calcular(sedeId, momento, lineas, cupon, MOSTRADOR);
    }

    /**
     * Bloquea hasta el fin de la transacción las promociones con cupo del resultado y dice si su cupo restante
     * todavía alcanza las unidades calculadas. Si no, el que llama vuelve a calcular: ya nadie más puede consumirlo.
     */
    default boolean cupoAlcanza(Resultado resultado) {
        return true;
    }

    /**
     * Consume el cupo de las promociones del resultado para la venta o el pedido ({@code tipo} VENTA o PEDIDO), con
     * bloqueo. Devuelve falso sin consumir nada si el cupo restante ya no alcanza.
     */
    default boolean consumirCupo(String referencia, String tipo, Resultado resultado) {
        return true;
    }

    /** Libera el cupo consumido por una venta anulada o un pedido cancelado o vencido. */
    default void liberarCupo(String referencia) {}

    /** El cupo consumido por el pedido pasa a la venta que lo entrega. */
    default void pasarCupoAVenta(String pedidoRef, UUID ventaId) {}

    /** Ofertas con horario o cupo entre las promociones indicadas. */
    default Map<UUID, Oferta> ofertas(Collection<UUID> promocionIds) {
        return Map.of();
    }

    /**
     * Registra los usos de la venta ya guardada, en la misma transacción. Bloquea el cupón y vuelve a contar sus
     * usos: si se agotó, lanza {@code CUPON_NO_VALIDO} con motivo AGOTADO. {@code lineaIds} va en el orden de las
     * líneas del resultado.
     */
    void registrarUso(UUID ventaId, List<UUID> lineaIds, UUID sedeId, OffsetDateTime momento, List<Linea> lineas,
                      Resultado resultado);

    /** Libera los usos de una venta anulada. */
    void liberar(UUID ventaId);

    /**
     * Reserva el uso del cupón para un pedido web al confirmarlo: bloquea el cupón y vuelve a contar (los pedidos
     * confirmados cuentan). Lanza {@code CUPON_NO_VALIDO} si no es válido o se agotó. Reemplaza la reserva anterior
     * del mismo pedido. Sin cupón no hace nada.
     */
    default void reservarUso(String pedidoRef, CuponResultado cupon, UUID sedeId, OffsetDateTime momento) {
        if (cupon != null) throw ErrorNegocio.regla(CUPONES_NO_DISPONIBLES, "Los cupones no están disponibles");
    }

    /** El uso reservado del pedido pasa a la venta que lo entrega, en la misma transacción. */
    default void pasarUsoAVenta(String pedidoRef, UUID ventaId, OffsetDateTime momento) {}

    /** Libera el uso reservado de un pedido cancelado o vencido. */
    default void liberarPedido(String pedidoRef) {}

    /** Error 422 CUPON_NO_VALIDO con el motivo (y lo que falta, si es MONTO_MINIMO). */
    static ErrorNegocio cuponNoValido(CuponResultado c) {
        ErrorNegocio e = ErrorNegocio.regla(CUPON_NO_VALIDO, "El cupón " + c.codigo() + " no es válido: " + c.motivo())
                .con("cupon", c.codigo()).con("motivo", c.motivo());
        if (c.falta() != null) e.con("falta", c.falta());
        return e;
    }
}
