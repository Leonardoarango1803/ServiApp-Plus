package pe.gestion.auth.servicio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anySet;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;

import pe.gestion.auth.EmpresaDirectorio;
import pe.gestion.auth.EmpresaDirectorio.EmpresaResumen;
import pe.gestion.auth.RolesApi;
import pe.gestion.auth.control.Membresia;
import pe.gestion.auth.control.MembresiaRepositorio;
import pe.gestion.auth.control.TokenRenovacion;
import pe.gestion.auth.control.TokenRenovacionRepositorio;
import pe.gestion.auth.control.Usuario;
import pe.gestion.auth.control.UsuarioRepositorio;
import pe.gestion.auth.seguridad.PropiedadesSeguridad;
import pe.gestion.compartido.auditoria.Accion;
import pe.gestion.compartido.auditoria.RegistroAuditoria;

/**
 * Cambio proteger-usuarios-y-roles: la auditoría del ingreso pide una conexión de la empresa, así que se guarda cuando
 * la de control ya se soltó. Hacerlo en el commit las pediría en el orden contrario al de la gestión de usuarios.
 */
class AuditoriaIngresoTest {

    private final List<String> pasos = new ArrayList<>();

    @Test
    void laAuditoriaDelIngresoEsperaAQueSeSuelteLaConexionDeControl() {
        UUID usuarioId = UUID.randomUUID();
        UUID empresaId = UUID.randomUUID();
        Usuario usuario = mock(Usuario.class);
        when(usuario.getId()).thenReturn(usuarioId);
        when(usuario.isActivo()).thenReturn(true);
        Membresia membresia = mock(Membresia.class);
        when(membresia.isActivo()).thenReturn(true);
        UsuarioRepositorio usuarios = mock(UsuarioRepositorio.class);
        when(usuarios.findById(usuarioId)).thenReturn(Optional.of(usuario));
        MembresiaRepositorio membresias = mock(MembresiaRepositorio.class);
        when(membresias.findById(any())).thenReturn(Optional.of(membresia));
        EmpresaDirectorio directorio = mock(EmpresaDirectorio.class);
        when(directorio.buscar(empresaId))
                .thenReturn(Optional.of(new EmpresaResumen(empresaId, "Tienda", "ACTIVA", true)));
        RolesApi roles = mock(RolesApi.class);
        when(roles.permisosDe(usuarioId)).thenReturn(Set.of("VENTAS:VER"));
        EmisorTokens emisor = mock(EmisorTokens.class);
        when(emisor.acceso(any(), any(), anySet(), anyInt())).thenReturn("token");
        when(emisor.expiracionRenovacion()).thenReturn(Instant.now());
        StaticListableBeanFactory fabrica = new StaticListableBeanFactory();
        fabrica.addBean("auditoria", new Auditoria());

        TokenRenovacion token = new TokenRenovacion(usuarioId, null, EmisorTokens.hash("cookie"), UUID.randomUUID(),
                OffsetDateTime.now().plusDays(1));
        TokenRenovacionRepositorio tokens = mock(TokenRenovacionRepositorio.class);
        when(tokens.usuarioDe(EmisorTokens.hash("cookie"))).thenReturn(Optional.of(usuarioId));
        when(tokens.familiaDe(EmisorTokens.hash("cookie"))).thenReturn(Optional.of(token.getFamilia()));
        when(tokens.findByHash(EmisorTokens.hash("cookie"))).thenReturn(Optional.of(token));

        new AutenticacionServicio(usuarios, membresias, tokens, directorio, roles,
                emisor, mock(PasswordEncoder.class),
                new PropiedadesSeguridad.Auth(5, Duration.ofMinutes(15), 30), mock(RegistroIntentos.class),
                fabrica.getBeanProvider(RegistroAuditoria.class), mock(SesionesPersona.class), new Control())
                .seleccionarEmpresa(usuarioId, empresaId, "cookie");

        assertThat(pasos).containsExactly("toma", "suelta", "toma", "suelta", "auditoria");
    }

    private class Auditoria implements RegistroAuditoria {
        @Override public void accion(Accion accion) {}

        @Override public void sistema(Accion accion) {}

        @Override public void sesionIniciada(UUID empresaId, UUID usuarioId) {
            pasos.add("auditoria");
        }
    }

    /** Transacciones de control que anotan cuándo toman y sueltan su conexión. */
    private class Control extends AbstractPlatformTransactionManager {
        @Override protected Object doGetTransaction() {
            return new Object();
        }

        @Override protected void doBegin(Object transaccion, TransactionDefinition definicion) {
            pasos.add("toma");
        }

        @Override protected void doCommit(DefaultTransactionStatus estado) {}

        @Override protected void doRollback(DefaultTransactionStatus estado) {}

        @Override protected void doCleanupAfterCompletion(Object transaccion) {
            pasos.add("suelta");
        }
    }
}
