package pe.gestion.plataforma.tiendas;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;

import pe.gestion.compartido.api.DirectorioTiendas;
import pe.gestion.compartido.error.ErrorNegocio;

/** Direcciones públicas de las tiendas web en la base de control, con caché de 30 s que se invalida al cambiar. */
@Service
class DirectorioTiendasServicio implements DirectorioTiendas {

    private static final Pattern FORMATO = Pattern.compile("^[a-z0-9](?:[a-z0-9-]{1,38})[a-z0-9]$");

    /** Direcciones que no puede usar ninguna tienda. */
    static final Set<String> RESERVADAS = Set.of("api", "admin", "www", "app", "tienda", "tiendas", "publico",
            "plataforma", "soporte", "ayuda", "login", "registro", "static", "assets", "cdn", "mail", "correo",
            "blog", "status", "docs", "swagger", "seguimiento", "pedidos", "pagos");

    private final NamedParameterJdbcTemplate jdbc;
    private final Cache<String, Optional<Direccion>> porSlug = Caffeine.newBuilder()
            .expireAfterWrite(Duration.ofSeconds(30)).maximumSize(50_000).build();

    DirectorioTiendasServicio(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Valida el formato y que no sea reservada; error 400 en el campo {@code slug}. */
    static String validar(String slug) {
        if (slug == null || !FORMATO.matcher(slug).matches() || slug.contains("--")) {
            throw ErrorNegocio.validacion("slug",
                    "La dirección tiene de 3 a 40 caracteres en minúsculas, dígitos y guiones, sin guion al inicio o al final");
        }
        if (RESERVADAS.contains(slug)) {
            throw ErrorNegocio.validacion("slug", "La dirección " + slug + " está reservada");
        }
        return slug;
    }

    @Override
    public void reservar(UUID empresaId, String slug) {
        validar(slug);
        Optional<Direccion> actual = deEmpresa(empresaId);
        if (actual.isPresent() && actual.get().slug().equals(slug)) {
            return;
        }
        Optional<Direccion> ocupada = cargar(slug);
        if (ocupada.isPresent() && !ocupada.get().empresaId().equals(empresaId)) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "DIRECCION_EN_USO", "La dirección " + slug + " ya está en uso");
        }
        try {
            if (actual.isPresent()) {
                jdbc.update("UPDATE plataforma.tienda_direccion SET slug = :slug, actualizado_en = now() "
                        + "WHERE empresa_id = :empresa", Map.of("slug", slug, "empresa", empresaId));
                porSlug.invalidate(actual.get().slug());
            } else {
                jdbc.update("INSERT INTO plataforma.tienda_direccion (slug, empresa_id) VALUES (:slug, :empresa)",
                        Map.of("slug", slug, "empresa", empresaId));
            }
        } catch (DuplicateKeyException e) {
            throw new ErrorNegocio(HttpStatus.CONFLICT, "DIRECCION_EN_USO", "La dirección " + slug + " ya está en uso");
        }
        porSlug.invalidate(slug);
    }

    @Override
    public void publicar(UUID empresaId, boolean publicada) {
        jdbc.update("UPDATE plataforma.tienda_direccion SET publicada = :publicada, actualizado_en = now() "
                + "WHERE empresa_id = :empresa", Map.of("publicada", publicada, "empresa", empresaId));
        deEmpresa(empresaId).ifPresent(d -> porSlug.invalidate(d.slug()));
    }

    @Override
    public Optional<Direccion> deEmpresa(UUID empresaId) {
        List<Direccion> filas = jdbc.query("SELECT slug, empresa_id, publicada FROM plataforma.tienda_direccion "
                + "WHERE empresa_id = :empresa", Map.of("empresa", empresaId), (rs, i) ->
                new Direccion(rs.getString(1), rs.getObject(2, UUID.class), rs.getBoolean(3)));
        return filas.stream().findFirst();
    }

    @Override
    public Optional<Direccion> resolver(String slug) {
        if (slug == null || slug.length() > 40) {
            return Optional.empty();
        }
        return porSlug.get(slug, this::cargar);
    }

    private Optional<Direccion> cargar(String slug) {
        List<Direccion> filas = jdbc.query("SELECT slug, empresa_id, publicada FROM plataforma.tienda_direccion "
                + "WHERE slug = :slug", Map.of("slug", slug), (rs, i) ->
                new Direccion(rs.getString(1), rs.getObject(2, UUID.class), rs.getBoolean(3)));
        return filas.stream().findFirst();
    }
}
