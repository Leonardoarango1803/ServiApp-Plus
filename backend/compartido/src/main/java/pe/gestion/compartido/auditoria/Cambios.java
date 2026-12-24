package pe.gestion.compartido.auditoria;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

/**
 * Arma la lista de campos que cambiaron en una acción. Solo agrega un campo si su valor cambió: los importes se
 * comparan por valor (10.0 y 10.00 son iguales) y las colecciones sin importar el orden.
 */
public final class Cambios {

    private final List<Cambio> lista = new ArrayList<>();

    private Cambios() {
    }

    public static Cambios nuevos() {
        return new Cambios();
    }

    /** Agrega el campo con su valor anterior y nuevo si cambió. */
    public Cambios de(String campo, Object antes, Object despues) {
        if (!iguales(antes, despues)) {
            lista.add(Cambio.de(campo, normalizar(antes), normalizar(despues)));
        }
        return this;
    }

    /** Agrega el campo como cambiado, sin sus valores, si {@code cambio}. Para claves, tokens y credenciales. */
    public Cambios secreto(String campo, boolean cambio) {
        if (cambio) {
            lista.add(Cambio.secreto(campo));
        }
        return this;
    }

    public boolean vacio() {
        return lista.isEmpty();
    }

    public List<Cambio> lista() {
        return List.copyOf(lista);
    }

    static boolean iguales(Object a, Object b) {
        if (a instanceof BigDecimal x && b instanceof BigDecimal y) {
            return x.compareTo(y) == 0;
        }
        if (a instanceof Collection<?> x && b instanceof Collection<?> y) {
            return Objects.equals(ordenada(x), ordenada(y));
        }
        return Objects.equals(a, b);
    }

    /** Colecciones ordenadas por texto, para que el registro no dependa del orden en que llegaron. */
    private static Object normalizar(Object valor) {
        if (valor instanceof Collection<?> c) {
            return List.copyOf(ordenada(c));
        }
        return valor;
    }

    private static Set<String> ordenada(Collection<?> c) {
        Set<String> r = new TreeSet<>();
        c.forEach(e -> r.add(String.valueOf(e)));
        return r;
    }
}
