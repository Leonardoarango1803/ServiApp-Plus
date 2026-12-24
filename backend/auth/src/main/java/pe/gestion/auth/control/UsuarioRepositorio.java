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

    /** Bloquea a los administradores activos para validar que siempre quede uno. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from Usuario u where u.operador = true and u.rolOperador = 'ADMIN'")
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
}
