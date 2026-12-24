package pe.gestion.plataforma.parametros;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Set;

import com.fasterxml.jackson.databind.ObjectMapper;

import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.numeros.NumeroFueraDeLimite;
import pe.gestion.compartido.numeros.NumerosAcotados;

/** Tipos de dato de parámetros y su validación. */
final class TiposDato {

    static final Set<String> TIPOS = Set.of("TEXTO", "ENTERO", "DECIMAL", "BOOLEANO", "FECHA", "JSON");
    private static final ObjectMapper JSON = new ObjectMapper();

    private TiposDato() {}

    static void validarTipo(String tipo) {
        if (tipo == null || !TIPOS.contains(tipo)) {
            throw ErrorNegocio.validacion("tipoDato", "Tipo de dato no válido; use uno de " + TIPOS);
        }
    }

    static void validar(String codigo, String tipo, String valor) {
        if (valor == null) {
            throw ErrorNegocio.validacion("valor", "El valor es obligatorio");
        }
        try {
            switch (tipo) {
                case "ENTERO" -> Long.parseLong(valor.trim());
                case "DECIMAL" -> NumerosAcotados.leer(valor);
                case "BOOLEANO" -> {
                    if (!valor.equals("true") && !valor.equals("false")) throw new IllegalArgumentException();
                }
                case "FECHA" -> LocalDate.parse(valor.trim());
                case "JSON" -> JSON.readTree(valor);
                default -> { }
            }
        } catch (NumeroFueraDeLimite e) {
            // Sin repetir el valor: puede ser largo.
            throw ErrorNegocio.validacion("valor", NumeroFueraDeLimite.MENSAJE);
        } catch (Exception e) {
            throw ErrorNegocio.validacion("valor",
                    "El valor '" + valor + "' no es válido para el parámetro " + codigo + " de tipo " + tipo);
        }
    }

    /**
     * Valida el tipo y, si el parámetro es numérico (ENTERO o DECIMAL), que el valor quede entre {@code minimo} y
     * {@code maximo}, ambos incluidos y opcionales.
     */
    static void validar(String codigo, String tipo, String valor, BigDecimal minimo, BigDecimal maximo) {
        validar(codigo, tipo, valor);
        if ((minimo == null && maximo == null) || !("ENTERO".equals(tipo) || "DECIMAL".equals(tipo))) {
            return;
        }
        BigDecimal v;
        try {
            v = NumerosAcotados.leer(valor);
        } catch (NumeroFueraDeLimite e) {
            // Un ENTERO que Long admite pero que pasa el tope común queda, de todos modos, fuera del rango.
            throw ErrorNegocio.validacion("valor", "El valor del parámetro " + codigo + " debe estar "
                    + rango(minimo, maximo));
        }
        if ((minimo != null && v.compareTo(minimo) < 0) || (maximo != null && v.compareTo(maximo) > 0)) {
            throw ErrorNegocio.validacion("valor", "El valor del parámetro " + codigo + " debe estar "
                    + rango(minimo, maximo));
        }
    }

    private static String rango(BigDecimal minimo, BigDecimal maximo) {
        if (minimo != null && maximo != null) {
            return "entre " + minimo.toPlainString() + " y " + maximo.toPlainString();
        }
        return minimo != null ? "en " + minimo.toPlainString() + " o más" : "en " + maximo.toPlainString() + " o menos";
    }
}
