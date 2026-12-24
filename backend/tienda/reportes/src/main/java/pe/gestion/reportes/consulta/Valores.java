package pe.gestion.reportes.consulta;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;

import pe.gestion.compartido.api.FuenteReporte;
import pe.gestion.compartido.numeros.NumeroFueraDeLimite;
import pe.gestion.compartido.numeros.NumerosAcotados;

/** Conversión de los valores de los filtros al tipo del campo. */
public final class Valores {

    private Valores() {}

    /** El valor convertido, o {@code IllegalArgumentException} con el motivo. */
    public static Object convertir(String tipo, Object valor) {
        if (valor == null) throw new IllegalArgumentException("Falta el valor");
        String texto = valor.toString().trim();
        try {
            return switch (tipo) {
                case FuenteReporte.TEXTO -> valor.toString();
                case FuenteReporte.ENTERO -> {
                    BigDecimal d = NumerosAcotados.leer(texto);
                    if (d.stripTrailingZeros().scale() > 0) throw new IllegalArgumentException("no es un entero");
                    yield d.longValueExact();
                }
                case FuenteReporte.DECIMAL, FuenteReporte.DINERO -> NumerosAcotados.leer(texto);
                case FuenteReporte.FECHA -> LocalDate.parse(texto);
                case FuenteReporte.BOOLEANO -> {
                    if (valor instanceof Boolean b) yield b;
                    if (texto.equalsIgnoreCase("true")) yield true;
                    if (texto.equalsIgnoreCase("false")) yield false;
                    throw new IllegalArgumentException("no es true ni false");
                }
                default -> throw new IllegalArgumentException("tipo desconocido");
            };
        } catch (NumeroFueraDeLimite e) {
            throw new IllegalArgumentException(NumeroFueraDeLimite.MENSAJE);
        } catch (NumberFormatException | ArithmeticException e) {
            throw new IllegalArgumentException("'" + texto + "' no es un número válido");
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("'" + texto + "' no es una fecha AAAA-MM-DD");
        }
    }

    /** Tipo de arreglo de PostgreSQL para {@code = ANY(?)}. */
    public static String tipoSql(String tipo) {
        return switch (tipo) {
            case FuenteReporte.ENTERO -> "int8";
            case FuenteReporte.DECIMAL, FuenteReporte.DINERO -> "numeric";
            case FuenteReporte.FECHA -> "date";
            case FuenteReporte.BOOLEANO -> "bool";
            default -> "text";
        };
    }
}
