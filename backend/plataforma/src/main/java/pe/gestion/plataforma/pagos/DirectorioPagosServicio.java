package pe.gestion.plataforma.pagos;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;

import pe.gestion.compartido.api.DirectorioPagos;

/** Tokens de notificación de las cuentas de pasarela en la base de control, con caché de 5 minutos. */
@Service
class DirectorioPagosServicio implements DirectorioPagos {

    private final NamedParameterJdbcTemplate jdbc;
    private final Cache<String, Optional<Destino>> cache = Caffeine.newBuilder()
            .expireAfterWrite(Duration.ofMinutes(5)).maximumSize(50_000).build();

    DirectorioPagosServicio(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void registrar(String token, UUID empresaId, UUID cuentaId) {
        jdbc.update("INSERT INTO plataforma.cuenta_pasarela_directorio (token, empresa_id, cuenta_id) "
                + "VALUES (:token, :empresa, :cuenta)", Map.of("token", token, "empresa", empresaId, "cuenta", cuentaId));
        cache.invalidate(token);
    }

    @Override
    public void eliminar(String token) {
        jdbc.update("DELETE FROM plataforma.cuenta_pasarela_directorio WHERE token = :token", Map.of("token", token));
        cache.invalidate(token);
    }

    @Override
    public Optional<Destino> resolver(String token) {
        if (token == null || token.length() > 64) {
            return Optional.empty();
        }
        return cache.get(token, t -> {
            List<Destino> filas = jdbc.query("SELECT empresa_id, cuenta_id FROM plataforma.cuenta_pasarela_directorio "
                    + "WHERE token = :token", Map.of("token", t), (rs, i) ->
                    new Destino(rs.getObject(1, UUID.class), rs.getObject(2, UUID.class)));
            return filas.stream().findFirst();
        });
    }
}
