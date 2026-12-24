package pe.gestion.compras.servicio;

import java.util.List;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.compartido.api.ListasValores;
import pe.gestion.compartido.api.VerificadorUsoLista;

/**
 * Informa si una talla, un color, una agencia, un motivo de no compra o un tipo de comprobante está en uso en
 * compras, para que no se borre un ítem que ya tiene historia (solo se desactiva).
 */
@Component
public class VerificadorListasCompras implements VerificadorUsoLista {

    @PersistenceContext
    private EntityManager em;

    private boolean existe(String sql, Object valor) {
        List<?> r = em.createNativeQuery("SELECT 1 WHERE EXISTS (" + sql + ")").setParameter("v", valor)
                .getResultList();
        return !r.isEmpty();
    }

    private boolean enJson(String columna, String codigo) {
        String v = "[\"" + codigo.replace("\\", "\\\\").replace("\"", "\\\"") + "\"]";
        return existe("SELECT 1 FROM pedido_linea WHERE " + columna + " @> CAST(:v AS jsonb)", v)
                || existe("SELECT 1 FROM compra_linea WHERE " + columna + " @> CAST(:v AS jsonb)", v)
                || existe("SELECT 1 FROM recepcion_linea WHERE " + columna + " @> CAST(:v AS jsonb)", v);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean enUso(String lista, String codigo) {
        if (lista == null || codigo == null) return false;
        return switch (lista) {
            case ListasValores.TALLA -> enJson("tallas", codigo);
            case ListasValores.COLOR -> enJson("colores", codigo);
            case ListasValores.AGENCIA_ENCOMIENDA -> existe("SELECT 1 FROM recepcion WHERE agencia = :v", codigo);
            case ListasValores.MOTIVO_NO_COMPRA ->
                    existe("SELECT 1 FROM pedido_linea WHERE motivo_no_compra = :v", codigo);
            case ListasValores.TIPO_COMPROBANTE_COMPRA ->
                    existe("SELECT 1 FROM compra WHERE tipo_comprobante = :v", codigo);
            default -> false;
        };
    }
}
