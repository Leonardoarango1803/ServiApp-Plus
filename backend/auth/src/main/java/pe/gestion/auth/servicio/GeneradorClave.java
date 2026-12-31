package pe.gestion.auth.servicio;

import java.security.SecureRandom;

/** Claves temporales al azar, fáciles de dictar: {@code xxxx-xxxx-xxxx}, sin caracteres que se confundan. */
public final class GeneradorClave {

    /** 31 letras y números, sin i, l, o, 0 ni 1: unos 59 bits en 12 caracteres. */
    static final String CARACTERES = "abcdefghjkmnpqrstuvwxyz23456789";
    private static final SecureRandom ALEATORIO = new SecureRandom();

    private GeneradorClave() {}

    public static String nueva() {
        StringBuilder clave = new StringBuilder(14);
        for (int i = 0; i < 12; i++) {
            if (i > 0 && i % 4 == 0) {
                clave.append('-');
            }
            clave.append(CARACTERES.charAt(ALEATORIO.nextInt(CARACTERES.length())));
        }
        return clave.toString();
    }
}
