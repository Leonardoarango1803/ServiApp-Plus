package pe.gestion.auth.control;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Query;

public interface UsuarioRepositorio extends JpaRepository<Usuario, UUID> {

    @Query("select u from Usuario u where lower(u.correo) = lower(?1)")
    Optional<Usuario> buscarPorCorreo(String correo);

    @Query("select u from Usuario u where u.rolOperador is not null order by lower(u.correo)")
    List<Usuario> operadores();

    /**
     * Bloquea a los administradores activos para validar que siempre quede uno. En orden y antes del turno de quien
     * cambia: dos administradores que se cambian entre sí no se esperan mutuamente.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from Usuario u where u.operador = true and u.rolOperador = 'ADMIN' order by u.id")
    List<Usuario> administradoresActivos();

    /**
     * Cuenta un intento fallido en una sola sentencia, sin perder intentos hechos en paralelo: al llegar a
     * {@code maxIntentos} bloquea la cuenta hasta {@code hasta} y reinicia el contador. Las expresiones leen los valores
     * anteriores de la fila, y PostgreSQL serializa las actualizaciones de una misma fila.
     */
    @Modifying
    @Query(value = """
            UPDATE auth.usuario SET
                bloqueado_hasta = CASE WHEN intentos_fallidos + 1 >= ?2 THEN ?3 ELSE bloqueado_hasta END,
                intentos_fallidos = CASE WHEN intentos_fallidos + 1 >= ?2 THEN 0 ELSE intentos_fallidos + 1 END
            WHERE id = ?1
            """, nativeQuery = true)
    int registrarFallo(UUID id, int maxIntentos, OffsetDateTime hasta);

    /** Reinicia el contador de intentos sin tocar otra columna. */
    @Modifying
    @Query(value = """
            UPDATE auth.usuario SET bloqueado_hasta = NULL, intentos_fallidos = 0
            WHERE id = ?1 AND (intentos_fallidos <> 0 OR bloqueado_hasta IS NOT NULL)
            """, nativeQuery = true)
    int reiniciarIntentos(UUID id);
}
