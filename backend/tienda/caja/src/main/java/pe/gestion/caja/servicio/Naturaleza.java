package pe.gestion.caja.servicio;

import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;

/** Naturaleza fija de una categoría de movimiento; decide cómo se reporta el dinero. */
public enum Naturaleza {
    GASTO(true),
    GASTO_FINANCIERO(true),
    PAGO_PERSONAL(true),
    ADELANTO_PERSONAL(false),
    COMPRA_MERCADERIA(false),
    FINANCIAMIENTO(false),
    TRASLADO(false),
    RETIRO_DUENO(false),
    /** Intereses cobrados: ingreso que no es venta ni reduce el gasto del negocio. Solo para ingresos. */
    INGRESO_FINANCIERO(false),
    /** Otros ingresos que no son venta ni financieros, como un alquiler cobrado. Solo para ingresos. */
    OTRO_INGRESO(false);

    public static final Set<Naturaleza> DE_EGRESO = EnumSet.complementOf(EnumSet.of(INGRESO_FINANCIERO, OTRO_INGRESO));
    public static final Set<Naturaleza> DE_INGRESO = EnumSet.of(FINANCIAMIENTO, TRASLADO, INGRESO_FINANCIERO,
            OTRO_INGRESO);

    private final boolean gasto;

    Naturaleza(boolean gasto) {
        this.gasto = gasto;
    }

    /** Solo gasto, gasto financiero y pago a personal cuentan como gasto del negocio. */
    public boolean esGasto() {
        return gasto;
    }

    public static Optional<Naturaleza> de(Object valor) {
        if (valor == null) return Optional.empty();
        try {
            return Optional.of(valueOf(valor.toString()));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    public static boolean esGasto(String naturaleza) {
        return de(naturaleza).map(Naturaleza::esGasto).orElse(false);
    }
}
