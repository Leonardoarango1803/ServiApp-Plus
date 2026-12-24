package pe.gestion.reportes.consulta;

import java.math.BigDecimal;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.Function;

/**
 * Fórmulas de las columnas calculadas: números, códigos de columna, {@code + - * /}, signo negativo y paréntesis.
 * Se analizan con descenso recursivo y se traducen a SQL con las expresiones de las columnas referidas; cada división
 * se protege con {@code NULLIF} y los números salen tal como el analizador los aceptó (solo dígitos y punto).
 */
public final class Formula {

    public sealed interface Nodo permits Numero, Referencia, Binario, Negativo {}

    public record Numero(BigDecimal valor) implements Nodo {}

    public record Referencia(String codigo, int posicion) implements Nodo {}

    public record Binario(char operador, Nodo izquierda, Nodo derecha) implements Nodo {}

    public record Negativo(Nodo nodo) implements Nodo {}

    /** Error de sintaxis, con la posición (desde 1) donde se detectó. */
    public static final class ErrorFormula extends RuntimeException {

        private final int posicion;

        ErrorFormula(String mensaje, int posicion) {
            super(mensaje + " (posición " + posicion + ")");
            this.posicion = posicion;
        }

        public int posicion() { return posicion; }
    }

    private final String texto;
    private int i;

    private Formula(String texto) {
        this.texto = texto;
    }

    public static Nodo analizar(String texto) {
        Formula f = new Formula(texto == null ? "" : texto);
        f.espacios();
        if (f.fin()) throw new ErrorFormula("La fórmula está vacía", 1);
        Nodo n = f.expresion();
        f.espacios();
        if (!f.fin()) throw new ErrorFormula("Sobra '" + f.actual() + "'", f.i + 1);
        return n;
    }

    /** Códigos de columna que usa la fórmula, en orden de aparición. */
    public static Set<Referencia> referencias(Nodo n) {
        Set<Referencia> r = new LinkedHashSet<>();
        recorrer(n, r);
        return r;
    }

    private static void recorrer(Nodo n, Set<Referencia> r) {
        switch (n) {
            case Referencia ref -> r.add(ref);
            case Binario b -> {
                recorrer(b.izquierda(), r);
                recorrer(b.derecha(), r);
            }
            case Negativo neg -> recorrer(neg.nodo(), r);
            case Numero num -> { }
        }
    }

    /** SQL de la fórmula; {@code expresion} da la expresión SQL de cada código referido. */
    public static String sql(Nodo n, Function<String, String> expresion) {
        return switch (n) {
            case Numero num -> num.valor().toPlainString() + "::numeric";
            case Referencia ref -> "(" + expresion.apply(ref.codigo()) + ")::numeric";
            case Negativo neg -> "(-" + sql(neg.nodo(), expresion) + ")";
            case Binario b -> b.operador() == '/'
                    ? "(" + sql(b.izquierda(), expresion) + " / NULLIF(" + sql(b.derecha(), expresion) + ", 0))"
                    : "(" + sql(b.izquierda(), expresion) + " " + b.operador() + " " + sql(b.derecha(), expresion) + ")";
        };
    }

    // ---------- Analizador ----------

    private boolean fin() {
        return i >= texto.length();
    }

    private char actual() {
        return texto.charAt(i);
    }

    private void espacios() {
        while (!fin() && Character.isWhitespace(actual())) i++;
    }

    private Nodo expresion() {
        Nodo n = termino();
        while (true) {
            espacios();
            if (fin() || (actual() != '+' && actual() != '-')) return n;
            char op = actual();
            i++;
            n = new Binario(op, n, termino());
        }
    }

    private Nodo termino() {
        Nodo n = factor();
        while (true) {
            espacios();
            if (fin() || (actual() != '*' && actual() != '/')) return n;
            char op = actual();
            i++;
            n = new Binario(op, n, factor());
        }
    }

    private Nodo factor() {
        espacios();
        if (fin()) throw new ErrorFormula("Falta un número, una columna o '(' al final", i + 1);
        char c = actual();
        int inicio = i;
        if (c == '-') {
            i++;
            return new Negativo(factor());
        }
        if (c == '(') {
            i++;
            Nodo n = expresion();
            espacios();
            if (fin() || actual() != ')') throw new ErrorFormula("Falta ')'", i + 1);
            i++;
            return n;
        }
        if (Character.isDigit(c)) {
            while (!fin() && Character.isDigit(actual())) i++;
            if (!fin() && actual() == '.') {
                i++;
                if (fin() || !Character.isDigit(actual())) throw new ErrorFormula("Número incompleto", i + 1);
                while (!fin() && Character.isDigit(actual())) i++;
            }
            return new Numero(new BigDecimal(texto.substring(inicio, i)));
        }
        if (Character.isLetter(c) || c == '_') {
            while (!fin() && (Character.isLetterOrDigit(actual()) || actual() == '_')) i++;
            return new Referencia(texto.substring(inicio, i), inicio + 1);
        }
        throw new ErrorFormula("Carácter no válido '" + c + "'", i + 1);
    }
}
