package pe.gestion.auth.seguridad;

import java.util.Collection;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

/** Acceso de las pruebas al convertidor de autoridades, que es interno del paquete. */
public final class ConvertidorPrueba {

    private ConvertidorPrueba() {}

    public static Collection<GrantedAuthority> autoridades(Jwt jwt) {
        return ConfiguracionSeguridad.convertidor().convert(jwt).getAuthorities();
    }
}
