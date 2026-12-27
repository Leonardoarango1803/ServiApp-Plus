package pe.gestion.caja.servicio;

import java.util.Map;
import java.util.Objects;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import pe.gestion.caja.datos.CajaMovimiento;
import pe.gestion.caja.datos.FondoMovimiento;
import pe.gestion.caja.datos.RepositoriosCaja.FondoMovimientoRepositorio;
import pe.gestion.caja.datos.RepositoriosCaja.MovimientoRepositorio;
import pe.gestion.compartido.api.ListasValores;
import pe.gestion.compartido.api.ListasValores.Item;
import pe.gestion.compartido.api.ValidadorLista;
import pe.gestion.compartido.api.VerificadorUsoLista;
import pe.gestion.compartido.error.ErrorNegocio;

/**
 * Categorías de egresos e ingresos de caja: cada una tiene una naturaleza fija (atributo {@code naturaleza}) que
 * no cambia si ya tiene movimientos. También informa el uso de medios de pago en la caja.
 */
@Component
public class CategoriasCaja implements ValidadorLista, VerificadorUsoLista {

    public static final String GUARDADO = "GUARDADO";
    /** Ingreso en la caja del dinero que viene del fondo de guardado; se escribe aunque la lista lo tenga apagado. */
    public static final String REPOSICION_FONDO = "REPOSICION_FONDO";
    public static final String PAGO_PLANILLA = "PAGO_PLANILLA";

    /** Categoría elegida con su naturaleza resuelta. */
    public record Categoria(String codigo, String nombre, Naturaleza naturaleza, Item item) {
        public boolean deposito() { return item.atributoVerdadero("deposito"); }
        public boolean sistema() { return item.atributoVerdadero("sistema"); }
    }

    private final ListasValores listas;
    private final MovimientoRepositorio movimientos;
    private final FondoMovimientoRepositorio movimientosFondo;

    CategoriasCaja(ListasValores listas, MovimientoRepositorio movimientos, FondoMovimientoRepositorio movimientosFondo) {
        this.listas = listas;
        this.movimientos = movimientos;
        this.movimientosFondo = movimientosFondo;
    }

    private static Set<Naturaleza> permitidas(String lista) {
        return ListasValores.CATEGORIA_INGRESO_CAJA.equals(lista) ? Naturaleza.DE_INGRESO : Naturaleza.DE_EGRESO;
    }

    @Override
    public boolean aplica(String lista) {
        return ListasValores.CATEGORIA_EGRESO_CAJA.equals(lista) || ListasValores.CATEGORIA_INGRESO_CAJA.equals(lista);
    }

    @Override
    public void validar(String lista, String codigo, Map<String, Object> anteriores, Map<String, Object> nuevos) {
        Object valor = nuevos == null ? null : nuevos.get("naturaleza");
        Naturaleza n = Naturaleza.de(valor).filter(permitidas(lista)::contains)
                .orElseThrow(() -> ErrorNegocio.validacion("atributos.naturaleza",
                        "Indique una naturaleza permitida para " + lista + ": " + permitidas(lista)));
        if (anteriores != null) {
            Object previa = anteriores.get("naturaleza");
            if (!Objects.equals(previa == null ? null : previa.toString(), n.name()) && enUso(lista, codigo)) {
                throw new ErrorNegocio(HttpStatus.CONFLICT, "ELEMENTO_EN_USO",
                        "La categoría " + codigo + " ya tiene movimientos; su naturaleza no puede cambiar")
                        .con("naturaleza", previa);
            }
        }
    }

    @Override
    public boolean enUso(String lista, String codigo) {
        if (ListasValores.MEDIO_PAGO.equals(lista)) {
            return movimientos.existsByMedioPago(codigo);
        }
        if (ListasValores.CATEGORIA_EGRESO_CAJA.equals(lista)) {
            return movimientos.existsByCategoriaAndTipo(codigo, CajaMovimiento.EGRESO)
                    || movimientosFondo.existsByCategoriaAndTipo(codigo, FondoMovimiento.SALIDA);
        }
        if (ListasValores.CATEGORIA_INGRESO_CAJA.equals(lista)) {
            return movimientos.existsByCategoriaAndTipo(codigo, CajaMovimiento.INGRESO)
                    || movimientosFondo.existsByCategoriaAndTipo(codigo, FondoMovimiento.ENTRADA);
        }
        return false;
    }

    /** Categoría activa de la lista con su naturaleza, o error de validación sobre {@code campo}. */
    public Categoria requerida(String lista, String codigo, String campo) {
        if (codigo == null || codigo.isBlank()) {
            throw ErrorNegocio.validacion(campo, "La categoría es obligatoria");
        }
        Item i = listas.activoRequerido(lista, codigo, campo);
        Naturaleza n = Naturaleza.de(i.atributos() == null ? null : i.atributos().get("naturaleza"))
                .filter(permitidas(lista)::contains)
                .orElseThrow(() -> ErrorNegocio.validacion(campo, "La categoría " + codigo + " no tiene una naturaleza válida"));
        return new Categoria(i.codigo(), i.nombre(), n, i);
    }

    /** Código del medio de pago en efectivo (el primero marcado con el atributo {@code efectivo}). */
    public String medioEfectivo() {
        return listas.items(ListasValores.MEDIO_PAGO).stream().filter(i -> i.activo() && i.atributoVerdadero("efectivo"))
                .map(Item::codigo).findFirst()
                .orElseThrow(() -> ErrorNegocio.regla("SIN_MEDIO_EFECTIVO",
                        "Ningún medio de pago activo está marcado como efectivo"));
    }

    public void medioActivo(String medio) {
        listas.activoRequerido(ListasValores.MEDIO_PAGO, medio, "declarados");
    }

    public boolean esEfectivo(String medio) {
        return listas.item(ListasValores.MEDIO_PAGO, medio).map(i -> i.atributoVerdadero("efectivo")).orElse(false);
    }
}
