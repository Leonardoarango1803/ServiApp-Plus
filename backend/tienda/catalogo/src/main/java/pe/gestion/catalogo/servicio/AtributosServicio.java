package pe.gestion.catalogo.servicio;

import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.catalogo.CatalogoApi.AtributoInfo;
import pe.gestion.catalogo.CatalogoApi.ValorInfo;
import pe.gestion.catalogo.datos.Atributo;
import pe.gestion.catalogo.datos.AtributoValor;
import pe.gestion.catalogo.datos.RepositoriosCatalogo.AtributoRepositorio;
import pe.gestion.catalogo.datos.RepositoriosCatalogo.AtributoValorRepositorio;
import pe.gestion.catalogo.datos.RepositoriosCatalogo.ProductoRepositorio;
import pe.gestion.compartido.error.ErrorNegocio;

/** Atributos de variantes (talla, color…) y sus valores ordenados. */
@Service
public class AtributosServicio {

    public static final String VALOR_EN_USO = "VALOR_EN_USO";
    public static final String DEMASIADOS_VALORES = "DEMASIADOS_VALORES";
    /** Valores de un atributo, activos o inactivos; también es el máximo de códigos por atributo al generar. */
    public static final int MAX_VALORES_ATRIBUTO = 100;
    private static final Pattern CODIGO_ATRIBUTO = Pattern.compile("[A-Z][A-Z0-9_]{0,29}");
    private static final Pattern CODIGO_VALOR = Pattern.compile("[A-Z0-9][A-Z0-9_.]{0,19}");

    private final AtributoRepositorio atributos;
    private final AtributoValorRepositorio valores;
    private final ProductoRepositorio productos;
    private final ModelosServicio modelos;

    AtributosServicio(AtributoRepositorio atributos, AtributoValorRepositorio valores, ProductoRepositorio productos,
                      ModelosServicio modelos) {
        this.atributos = atributos;
        this.valores = valores;
        this.productos = productos;
        this.modelos = modelos;
    }

    private AtributoInfo vista(Atributo a) {
        return new AtributoInfo(a.getId(), a.getCodigo(), a.getNombre(),
                valores.findByAtributoIdOrderByOrdenAscNombreAsc(a.getId()).stream().map(AtributosServicio::vista)
                        .toList());
    }

    private static ValorInfo vista(AtributoValor v) {
        return new ValorInfo(v.getId(), v.getCodigo(), v.getNombre(), v.getOrden(), v.isActivo());
    }

    private Atributo atributo(UUID id) {
        return atributos.findById(id).orElseThrow(() -> ErrorNegocio.noEncontrado("Atributo no encontrado"));
    }

    private AtributoValor valor(UUID atributoId, UUID valorId) {
        return valores.findById(valorId).filter(v -> v.getAtributoId().equals(atributoId))
                .orElseThrow(() -> ErrorNegocio.noEncontrado("Valor no encontrado"));
    }

    private static String nombre(String nombre) {
        if (nombre == null || nombre.isBlank() || nombre.trim().length() > 60) {
            throw ErrorNegocio.validacion("nombre", "El nombre es obligatorio y tiene hasta 60 caracteres");
        }
        return nombre.trim();
    }

    @Transactional(readOnly = true)
    public List<AtributoInfo> listar() {
        return atributos.findAllByOrderByOrdenAscNombreAsc().stream().map(this::vista).toList();
    }

    @Transactional
    public AtributoInfo crear(String codigo, String nombre) {
        String c = codigo == null ? "" : codigo.trim().toUpperCase();
        if (!CODIGO_ATRIBUTO.matcher(c).matches()) {
            throw ErrorNegocio.validacion("codigo", "El código tiene hasta 30 letras, dígitos o guiones bajos");
        }
        if (atributos.existsByCodigo(c)) {
            throw ErrorNegocio.conflicto("Ya existe el atributo " + c);
        }
        int orden = atributos.findAll().stream().mapToInt(Atributo::getOrden).max().orElse(0) + 1;
        return vista(atributos.saveAndFlush(new Atributo(c, nombre(nombre), orden)));
    }

    @Transactional
    public AtributoInfo actualizar(UUID id, String nombre, Integer orden) {
        Atributo a = atributo(id);
        a.setNombre(nombre(nombre));
        if (orden != null) a.setOrden(orden);
        return vista(a);
    }

    @Transactional
    public ValorInfo agregarValor(UUID atributoId, String codigo, String nombre, Integer orden) {
        atributo(atributoId);
        if (valores.countByAtributoId(atributoId) >= MAX_VALORES_ATRIBUTO) {
            throw ErrorNegocio.regla(DEMASIADOS_VALORES, "Un atributo puede tener hasta " + MAX_VALORES_ATRIBUTO
                    + " valores").con("maximo", MAX_VALORES_ATRIBUTO);
        }
        String c = codigo == null ? "" : codigo.trim().toUpperCase();
        if (!CODIGO_VALOR.matcher(c).matches()) {
            throw ErrorNegocio.validacion("codigo", "El código tiene hasta 20 letras, dígitos, puntos o guiones bajos");
        }
        if (valores.existsByAtributoIdAndCodigo(atributoId, c)) {
            throw ErrorNegocio.conflicto("El atributo ya tiene el valor " + c);
        }
        int o = orden == null ? valores.ultimoOrden(atributoId) + 1 : orden;
        return vista(valores.saveAndFlush(new AtributoValor(atributoId, c, nombre(nombre), o)));
    }

    @Transactional
    public ValorInfo actualizarValor(UUID atributoId, UUID valorId, String nombre, Integer orden, Boolean activo) {
        AtributoValor v = valor(atributoId, valorId);
        String n = nombre(nombre);
        boolean renombrado = !n.equals(v.getNombre());
        v.setNombre(n);
        if (orden != null) v.setOrden(orden);
        if (activo != null) v.setActivo(activo);
        valores.flush();
        if (renombrado) {
            modelos.renombrarVariantesConValor(valorId);
        }
        return vista(v);
    }

    @Transactional
    public void eliminarValor(UUID atributoId, UUID valorId) {
        AtributoValor v = valor(atributoId, valorId);
        if (productos.valorEnUso(valorId)) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, VALOR_EN_USO,
                    "El valor " + v.getNombre() + " lo usan variantes: desactívelo en lugar de eliminarlo")
                    .con("valorId", valorId);
        }
        valores.delete(v);
    }
}
