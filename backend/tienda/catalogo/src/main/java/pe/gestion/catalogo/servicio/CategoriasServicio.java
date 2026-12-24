package pe.gestion.catalogo.servicio;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.gestion.catalogo.datos.Categoria;
import pe.gestion.catalogo.datos.RepositoriosCatalogo.CategoriaRepositorio;
import pe.gestion.compartido.error.ErrorNegocio;

/** Categorías jerárquicas de productos. */
@Service
public class CategoriasServicio {

    public record CategoriaVista(UUID id, String nombre, UUID padreId, boolean activo) {
        static CategoriaVista de(Categoria c) {
            return new CategoriaVista(c.getId(), c.getNombre(), c.getPadreId(), c.isActivo());
        }
    }

    private final CategoriaRepositorio categorias;

    CategoriasServicio(CategoriaRepositorio categorias) {
        this.categorias = categorias;
    }

    @Transactional(readOnly = true)
    public List<CategoriaVista> listar() {
        return categorias.findAll().stream().sorted(Comparator.comparing(Categoria::getNombre))
                .map(CategoriaVista::de).toList();
    }

    @Transactional
    public CategoriaVista crear(String nombre, UUID padreId) {
        if (padreId != null && !categorias.existsById(padreId)) {
            throw ErrorNegocio.validacion("padreId", "Categoría padre no válida");
        }
        return CategoriaVista.de(categorias.save(new Categoria(nombre, padreId)));
    }

    @Transactional
    public CategoriaVista actualizar(UUID id, String nombre, UUID padreId, Boolean activo) {
        Categoria c = categorias.findById(id).orElseThrow(() -> ErrorNegocio.noEncontrado("Categoría no encontrada"));
        if (padreId != null) {
            // Evita ciclos: el nuevo padre no puede ser la propia categoría ni una descendiente.
            UUID cursor = padreId;
            while (cursor != null) {
                if (cursor.equals(id)) {
                    throw ErrorNegocio.validacion("padreId", "La categoría no puede depender de sí misma");
                }
                cursor = categorias.findById(cursor)
                        .orElseThrow(() -> ErrorNegocio.validacion("padreId", "Categoría padre no válida"))
                        .getPadreId();
            }
        }
        if (nombre != null) c.setNombre(nombre);
        c.setPadreId(padreId);
        if (activo != null) c.setActivo(activo);
        return CategoriaVista.de(c);
    }
}
