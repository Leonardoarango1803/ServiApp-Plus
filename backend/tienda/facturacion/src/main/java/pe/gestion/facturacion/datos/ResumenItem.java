package pe.gestion.facturacion.datos;

import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;

/**
 * Comprobante de un resumen diario con su condición: {@value #ADICIONAR} (boleta o nota de boleta que se informa) o
 * {@value #ANULAR} (boleta dada de baja).
 */
@Entity(name = "ResumenItem")
@Table(name = "resumen_item")
@IdClass(ResumenItem.Clave.class)
public class ResumenItem {

    public static final String ADICIONAR = "ADICIONAR";
    public static final String ANULAR = "ANULAR";

    @Id
    public UUID resumenId;
    @Id
    public UUID comprobanteId;
    public String condicion;

    public static ResumenItem de(UUID resumenId, UUID comprobanteId, String condicion) {
        ResumenItem i = new ResumenItem();
        i.resumenId = resumenId;
        i.comprobanteId = comprobanteId;
        i.condicion = condicion;
        return i;
    }

    /** Clave compuesta (resumen, comprobante). */
    public static class Clave implements Serializable {
        public UUID resumenId;
        public UUID comprobanteId;

        public Clave() {}

        public Clave(UUID resumenId, UUID comprobanteId) {
            this.resumenId = resumenId;
            this.comprobanteId = comprobanteId;
        }

        @Override
        public boolean equals(Object o) {
            return o instanceof Clave c && Objects.equals(resumenId, c.resumenId)
                    && Objects.equals(comprobanteId, c.comprobanteId);
        }

        @Override
        public int hashCode() {
            return Objects.hash(resumenId, comprobanteId);
        }
    }
}
