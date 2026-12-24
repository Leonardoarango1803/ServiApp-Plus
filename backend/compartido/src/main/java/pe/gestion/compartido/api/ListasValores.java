package pe.gestion.compartido.api;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Listas de valores reutilizables de la empresa (medios de pago, unidades, etc.). */
public interface ListasValores {

    String MEDIO_PAGO = "MEDIO_PAGO";
    String UNIDAD_MEDIDA = "UNIDAD_MEDIDA";
    String TIPO_DOCUMENTO = "TIPO_DOCUMENTO";
    String CATEGORIA_EGRESO_CAJA = "CATEGORIA_EGRESO_CAJA";
    String CATEGORIA_INGRESO_CAJA = "CATEGORIA_INGRESO_CAJA";
    String TALLA = "TALLA";
    String COLOR = "COLOR";
    String TIPO_COMPROBANTE_COMPRA = "TIPO_COMPROBANTE_COMPRA";
    String AGENCIA_ENCOMIENDA = "AGENCIA_ENCOMIENDA";
    String MOTIVO_NO_COMPRA = "MOTIVO_NO_COMPRA";
    String ENTIDAD_FINANCIERA = "ENTIDAD_FINANCIERA";
    String CATEGORIA_TICKET = "CATEGORIA_TICKET";

    record Item(String lista, String codigo, String nombre, boolean activo, Map<String, Object> atributos) {
        public boolean atributoVerdadero(String clave) {
            return atributos != null && Boolean.TRUE.equals(atributos.get(clave));
        }

        public String atributoTexto(String clave) {
            Object v = atributos == null ? null : atributos.get(clave);
            return v == null ? null : v.toString();
        }
    }

    Optional<Item> item(String lista, String codigo);

    /** Ítems de la lista ordenados (activos e inactivos). */
    List<Item> items(String lista);

    /** Devuelve el ítem activo o lanza un error de validación sobre el campo indicado. */
    Item activoRequerido(String lista, String codigo, String campo);
}
