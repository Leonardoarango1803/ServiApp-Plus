package pe.gestion.plataforma.pagos;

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

import pe.gestion.compartido.api.CatalogoPasarelas;
import pe.gestion.compartido.error.ErrorNegocio;

/** Catálogo de pasarelas en la base de control, con caché de 30 s que se invalida al activar o desactivar. */
@Service
public class CatalogoPasarelasServicio implements CatalogoPasarelas {

    private static final TypeReference<List<String>> LISTA = new TypeReference<>() {};

    private final NamedParameterJdbcTemplate jdbc;
    private final ObjectMapper mapper;
    private final Cache<String, List<Pasarela>> cache = Caffeine.newBuilder()
            .expireAfterWrite(Duration.ofSeconds(30)).build();

    CatalogoPasarelasServicio(NamedParameterJdbcTemplate jdbc, ObjectMapper mapper) {
        this.jdbc = jdbc;
        this.mapper = mapper;
    }

    @Override
    public List<Pasarela> listar() {
        return cache.get("todas", k -> jdbc.query("SELECT codigo, nombre, medios::text, modelos::text, "
                + "modos::text, reembolso_parcial, activa FROM plataforma.pasarela ORDER BY codigo", Map.of(), (rs, i) ->
                new Pasarela(rs.getString(1), rs.getString(2), lista(rs.getString(3)), lista(rs.getString(4)),
                        lista(rs.getString(5)), rs.getBoolean(6), rs.getBoolean(7))));
    }

    @Override
    public Optional<Pasarela> pasarela(String codigo) {
        return listar().stream().filter(p -> p.codigo().equals(codigo)).findFirst();
    }

    /** Activa o desactiva una pasarela (operador ADMIN). Los cobros en curso siguen consultándose. */
    public Pasarela cambiarEstado(String codigo, boolean activa) {
        int n = jdbc.update("UPDATE plataforma.pasarela SET activa = :activa, actualizado_en = now() WHERE codigo = :codigo",
                Map.of("activa", activa, "codigo", codigo));
        if (n == 0) {
            throw ErrorNegocio.noEncontrado("No existe la pasarela " + codigo);
        }
        cache.invalidateAll();
        return pasarela(codigo).orElseThrow();
    }

    private List<String> lista(String json) {
        try {
            return List.copyOf(mapper.readValue(json, LISTA));
        } catch (Exception e) {
            throw new IllegalStateException("Lista de la pasarela mal formada: " + json, e);
        }
    }
}
