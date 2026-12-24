package pe.gestion.plataforma.mesaayuda;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;

import pe.gestion.compartido.api.DirectorioCanales;

/** Tokens de los webhooks de los canales de atención en la base de control, con caché de 5 minutos. */
@Service
class DirectorioCanalesServicio implements DirectorioCanales {

    private final NamedParameterJdbcTemplate jdbc;
    private final Cache<String, Optional<Destino>> cache = Caffeine.newBuilder()
            .expireAfterWrite(Duration.ofMinutes(5)).maximumSize(50_000).build();

    DirectorioCanalesServicio(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void registrar(String token, UUID empresaId, UUID canalId) {
        jdbc.update("INSERT INTO plataforma.canal_atencion_directorio (token, empresa_id, canal_id) "
                + "VALUES (:token, :empresa, :canal)", Map.of("token", token, "empresa", empresaId, "canal", canalId));
        cache.invalidate(token);
    }

    @Override
    public void eliminar(String token) {
        jdbc.update("DELETE FROM plataforma.canal_atencion_directorio WHERE token = :token", Map.of("token", token));
        cache.invalidate(token);
    }

    @Override
    public Optional<Destino> resolver(String token) {
        if (token == null || token.length() > 64) {
            return Optional.empty();
        }
        return cache.get(token, t -> {
            List<Destino> filas = jdbc.query("SELECT empresa_id, canal_id FROM plataforma.canal_atencion_directorio "
                    + "WHERE token = :token", Map.of("token", t), (rs, i) ->
                    new Destino(rs.getObject(1, UUID.class), rs.getObject(2, UUID.class)));
            return filas.stream().findFirst();
        });
    }
}
