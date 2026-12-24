package pe.gestion.plataforma.parametros;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.compartido.api.ListasValores;
import pe.gestion.compartido.api.ValidadorLista;
import pe.gestion.compartido.api.VerificadorUsoLista;
import pe.gestion.compartido.auditoria.Accion;
import pe.gestion.compartido.auditoria.Cambios;
import pe.gestion.compartido.auditoria.RegistroAuditoria;
import pe.gestion.compartido.error.ErrorNegocio;
import pe.gestion.compartido.seguridad.Modulos;
import pe.gestion.plataforma.datos.ListaValorItem;
import pe.gestion.plataforma.datos.RepositoriosEmpresa.ListaValorItemRepositorio;

/** Listas de valores reutilizables de la empresa: ítems globales copiados y propios. */
@Service
public class ListasServicio implements ListasValores {

    public record ItemVista(String lista, String codigo, String nombre, int orden, boolean activo,
                            Map<String, Object> atributos, String origen) {
        static ItemVista de(ListaValorItem i) {
            return new ItemVista(i.getLista(), i.getCodigo(), i.getNombre(), i.getOrden(), i.isActivo(),
                    i.getAtributos(), i.getOrigen());
        }
    }

    /** Ítem global a copiar en una empresa nueva. */
    public record ItemGlobal(String lista, String codigo, String nombre, int orden, Map<String, Object> atributos) {}

    private final ListaValorItemRepositorio items;
    private final ObjectProvider<VerificadorUsoLista> verificadores;
    private final ObjectProvider<ValidadorLista> validadores;
    private final RegistroAuditoria auditoria;

    ListasServicio(ListaValorItemRepositorio items, ObjectProvider<VerificadorUsoLista> verificadores,
                   ObjectProvider<ValidadorLista> validadores, RegistroAuditoria auditoria) {
        this.items = items;
        this.verificadores = verificadores;
        this.validadores = validadores;
        this.auditoria = auditoria;
    }

    /** Acción sobre un elemento de una lista de valores; el recurso es {@code LISTA/CODIGO}. */
    private void auditar(String codigo, String lista, String elemento, Cambios cambios) {
        auditoria.accion(Accion.de(Modulos.CONFIGURACION, codigo, "LISTA_VALOR", lista + "/" + elemento)
                .cambios(cambios).detalle("lista", lista));
    }

    private static Map<String, Object> copia(Map<String, Object> atributos) {
        return atributos == null ? null : new java.util.LinkedHashMap<>(atributos);
    }

    /** Atributo de las unidades de medida con su código de unidad SUNAT (catálogo 03). */
    public static final String CODIGO_SUNAT = "codigoSunat";
    /** Código SUNAT de una unidad sin código indicado: unidad de bienes. */
    public static final String CODIGO_SUNAT_DEFECTO = "NIU";
    private static final java.util.regex.Pattern FORMATO_SUNAT = java.util.regex.Pattern.compile("^[A-Z0-9]{2,3}$");

    /**
     * Atributos de una unidad de medida con su {@code codigoSunat}: el indicado (2 o 3 letras o dígitos en
     * mayúsculas, si no 400), el que ya tenía el ítem o, si no, {@code NIU}. Otras listas no cambian.
     */
    static Map<String, Object> conCodigoSunat(String lista, Map<String, Object> atributos,
                                               Map<String, Object> anteriores) {
        if (!UNIDAD_MEDIDA.equals(lista)) {
            return atributos;
        }
        Map<String, Object> r = atributos == null ? new java.util.LinkedHashMap<>()
                : new java.util.LinkedHashMap<>(atributos);
        Object dado = r.get(CODIGO_SUNAT);
        if (dado == null || (dado instanceof String t && t.isBlank())) {
            Object previo = anteriores == null ? null : anteriores.get(CODIGO_SUNAT);
            r.put(CODIGO_SUNAT, previo instanceof String p && !p.isBlank() ? p : CODIGO_SUNAT_DEFECTO);
            return r;
        }
        if (!(dado instanceof String texto) || !FORMATO_SUNAT.matcher(texto.trim()).matches()) {
            throw ErrorNegocio.validacion(CODIGO_SUNAT,
                    "El código SUNAT de la unidad tiene 2 o 3 letras o dígitos en mayúsculas (por ejemplo NIU o KGM)");
        }
        r.put(CODIGO_SUNAT, texto.trim());
        return r;
    }

    private void validar(String lista, String codigo, Map<String, Object> anteriores, Map<String, Object> nuevos) {
        validadores.orderedStream().filter(v -> v.aplica(lista)).forEach(v -> v.validar(lista, codigo, anteriores, nuevos));
    }

    private static Item aItem(ListaValorItem i) {
        return new Item(i.getLista(), i.getCodigo(), i.getNombre(), i.isActivo(), i.getAtributos());
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Item> item(String lista, String codigo) {
        return items.findByListaAndCodigo(lista, codigo).map(ListasServicio::aItem);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Item> items(String lista) {
        return items.findByListaOrderByOrdenAscNombreAsc(lista).stream().map(ListasServicio::aItem).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Item activoRequerido(String lista, String codigo, String campo) {
        return item(lista, codigo).filter(Item::activo)
                .orElseThrow(() -> ErrorNegocio.validacion(campo,
                        "Valor no válido o inactivo en " + lista + ": " + codigo));
    }

    @Transactional(readOnly = true)
    public List<ItemVista> listar(String lista, boolean incluirInactivos) {
        return items.findByListaOrderByOrdenAscNombreAsc(lista).stream()
                .filter(i -> incluirInactivos || i.isActivo())
                .map(ItemVista::de).toList();
    }

    @Transactional
    public ItemVista agregar(String lista, String codigo, String nombre, Integer orden, Map<String, Object> atributos) {
        if (lista == null || !lista.matches("^[A-Z][A-Z0-9_]{1,59}$")) {
            throw ErrorNegocio.validacion("lista", "El nombre de la lista debe estar en mayúsculas");
        }
        if (codigo == null || !codigo.matches("^[A-Z0-9][A-Z0-9_]{0,59}$")) {
            throw ErrorNegocio.validacion("codigo", "El código debe estar en mayúsculas (A-Z, 0-9 y _)");
        }
        if (items.findByListaAndCodigo(lista, codigo).isPresent()) {
            throw ErrorNegocio.conflicto("Ya existe " + codigo + " en la lista " + lista);
        }
        atributos = conCodigoSunat(lista, atributos, null);
        validar(lista, codigo, null, atributos);
        ListaValorItem i = items.save(new ListaValorItem(lista, codigo, nombre, orden == null ? 100 : orden, atributos,
                ListaValorItem.EMPRESA));
        auditar("CONFIGURACION.LISTA_ELEMENTO_AGREGADO", lista, codigo, Cambios.nuevos()
                .de("nombre", null, i.getNombre()).de("orden", null, i.getOrden())
                .de("atributos", null, copia(i.getAtributos())));
        return ItemVista.de(i);
    }

    /** Edita nombre, orden y atributos de un ítem propio de la empresa; el módulo dueño valida los atributos. */
    @Transactional
    public ItemVista editar(String lista, String codigo, String nombre, Integer orden, Map<String, Object> atributos) {
        ListaValorItem i = items.findByListaAndCodigo(lista, codigo)
                .orElseThrow(() -> ErrorNegocio.noEncontrado("No existe " + codigo + " en la lista " + lista));
        if (ListaValorItem.GLOBAL.equals(i.getOrigen())) {
            throw ErrorNegocio.conflicto("Los elementos de la plataforma solo pueden activarse o desactivarse");
        }
        String nombreAntes = i.getNombre();
        int ordenAntes = i.getOrden();
        Map<String, Object> atributosAntes = copia(i.getAtributos());
        if (nombre != null && !nombre.isBlank()) {
            i.setNombre(nombre);
        }
        if (orden != null) {
            i.setOrden(orden);
        }
        if (atributos != null) {
            atributos = conCodigoSunat(lista, atributos, i.getAtributos());
            validar(lista, codigo, i.getAtributos(), atributos);
            i.setAtributos(atributos);
        }
        auditar("CONFIGURACION.LISTA_ELEMENTO_EDITADO", lista, codigo, Cambios.nuevos()
                .de("nombre", nombreAntes, i.getNombre()).de("orden", ordenAntes, i.getOrden())
                .de("atributos", atributosAntes, copia(i.getAtributos())));
        return ItemVista.de(i);
    }

    @Transactional
    public ItemVista cambiarEstado(String lista, String codigo, boolean activo) {
        ListaValorItem i = items.findByListaAndCodigo(lista, codigo)
                .orElseThrow(() -> ErrorNegocio.noEncontrado("No existe " + codigo + " en la lista " + lista));
        boolean antes = i.isActivo();
        i.setActivo(activo);
        auditar(activo ? "CONFIGURACION.LISTA_ELEMENTO_ACTIVADO" : "CONFIGURACION.LISTA_ELEMENTO_DESACTIVADO", lista,
                codigo, Cambios.nuevos().de("activo", antes, activo));
        return ItemVista.de(i);
    }

    @Transactional
    public void eliminar(String lista, String codigo) {
        ListaValorItem i = items.findByListaAndCodigo(lista, codigo)
                .orElseThrow(() -> ErrorNegocio.noEncontrado("No existe " + codigo + " en la lista " + lista));
        if (ListaValorItem.GLOBAL.equals(i.getOrigen())) {
            throw ErrorNegocio.conflicto("Los elementos de la plataforma solo pueden desactivarse");
        }
        boolean enUso = verificadores.orderedStream().anyMatch(v -> v.enUso(lista, codigo));
        if (enUso) {
            throw new ErrorNegocio(org.springframework.http.HttpStatus.CONFLICT, "ELEMENTO_EN_USO",
                    "El elemento está en uso por registros existentes; solo puede desactivarse");
        }
        items.delete(i);
        auditar("CONFIGURACION.LISTA_ELEMENTO_ELIMINADO", lista, codigo,
                Cambios.nuevos().de("nombre", i.getNombre(), null));
    }

    /** Copia los ítems globales que la empresa aún no tiene. Idempotente. */
    @Transactional
    public void copiarGlobales(List<ItemGlobal> globales) {
        for (ItemGlobal g : globales) {
            if (items.findByListaAndCodigo(g.lista(), g.codigo()).isEmpty()) {
                items.save(new ListaValorItem(g.lista(), g.codigo(), g.nombre(), g.orden(), g.atributos(),
                        ListaValorItem.GLOBAL));
            }
        }
    }
}
