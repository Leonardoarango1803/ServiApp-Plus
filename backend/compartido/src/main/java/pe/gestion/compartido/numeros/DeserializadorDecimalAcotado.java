package pe.gestion.compartido.numeros;

import java.io.IOException;
import java.math.BigDecimal;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.deser.std.NumberDeserializers;
import com.fasterxml.jackson.databind.deser.std.StdScalarDeserializer;
import com.fasterxml.jackson.databind.exc.InvalidFormatException;

/**
 * Lee un {@link BigDecimal} con el deserializador estándar de Jackson (número, texto, vacío o nulo) y lo rechaza si no
 * cabe en {@link NumerosAcotados}. El error es una {@link InvalidFormatException}, para que Jackson le agregue la ruta
 * del campo, con causa {@link NumeroFueraDeLimite}, que {@code ManejadorErrores} traduce a 400 {@code VALIDACION}.
 */
public class DeserializadorDecimalAcotado extends StdScalarDeserializer<BigDecimal> {

    private static final NumberDeserializers.BigDecimalDeserializer ESTANDAR =
            NumberDeserializers.BigDecimalDeserializer.instance;

    public DeserializadorDecimalAcotado() {
        super(BigDecimal.class);
    }

    @Override
    public BigDecimal deserialize(JsonParser p, DeserializationContext ctxt) throws IOException {
        return acotado(p, ESTANDAR.deserialize(p, ctxt));
    }

    @Override
    public Object getEmptyValue(DeserializationContext ctxt) {
        return ESTANDAR.getEmptyValue(ctxt);
    }

    private static BigDecimal acotado(JsonParser p, BigDecimal v) throws InvalidFormatException {
        if (NumerosAcotados.admite(v)) {
            return v;
        }
        // Sin el valor: ni en el mensaje ni como valor del error, para que nunca llegue a un log o una respuesta.
        InvalidFormatException e = new InvalidFormatException(p, NumeroFueraDeLimite.MENSAJE, null, BigDecimal.class);
        e.initCause(new NumeroFueraDeLimite());
        throw e;
    }
}
