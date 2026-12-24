package pe.gestion.plataforma.facturacion;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;

import pe.gestion.compartido.api.CatalogoProveedoresFacturacion;
import pe.gestion.compartido.error.ErrorNegocio;

/**
 * Catálogo de proveedores de facturación en la base de control, con caché de 30 s que se invalida al activar o
 * desactivar (como el de pasarelas).
 */
@Service
public class CatalogoProveedoresFacturacionServicio implements CatalogoProveedoresFacturacion {

    private static final TypeReference<List<String>> LISTA = new TypeReference<>() {};

    private final NamedParameterJdbcTemplate jdbc;
    private final ObjectMapper mapper;
    private final Cache<String, List<Proveedor>> cache = Caffeine.newBuilder()
            .expireAfterWrite(Duration.ofSeconds(30)).build();

    CatalogoProveedoresFacturacionServicio(NamedParameterJdbcTemplate jdbc, ObjectMapper mapper) {
        this.jdbc = jdbc;
        this.mapper = mapper;
    }

    @Override
    public List<Proveedor> listar() {
        return cache.get("todos", k -> jdbc.query("SELECT codigo, nombre, credenciales::text, modos::text, "
                + "resumen_por_plataforma, activo FROM plataforma.proveedor_facturacion ORDER BY codigo", Map.of(),
                (rs, i) -> new Proveedor(rs.getString(1), rs.getString(2), lista(rs.getString(3)),
                        lista(rs.getString(4)), rs.getBoolean(5), rs.getBoolean(6))));
    }

    @Override
    public Optional<Proveedor> proveedor(String codigo) {
        return listar().stream().filter(p -> p.codigo().equals(codigo)).findFirst();
    }

    /**
     * Activa o desactiva un proveedor (operador ADMIN). Desactivado, no acepta cuentas ni comprobantes nuevos; lo ya
     * enviado con él se sigue consultando hasta su estado final.
     */
    public Proveedor cambiarEstado(String codigo, boolean activo) {
        int n = jdbc.update("UPDATE plataforma.proveedor_facturacion SET activo = :activo, actualizado_en = now() "
                + "WHERE codigo = :codigo", Map.of("activo", activo, "codigo", codigo));
        if (n == 0) {
            throw ErrorNegocio.noEncontrado("No existe el proveedor de facturación " + codigo);
        }
        cache.invalidateAll();
        return proveedor(codigo).orElseThrow();
    }

    /** Descarta la caché (después de cambiar el catálogo por fuera de este servicio). */
    public void invalidar() {
        cache.invalidateAll();
    }

    private List<String> lista(String json) {
        try {
            return List.copyOf(mapper.readValue(json, LISTA));
        } catch (Exception e) {
            throw new IllegalStateException("Lista del proveedor de facturación mal formada: " + json, e);
        }
    }
}
