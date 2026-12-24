package pe.gestion.compartido.api;

/** Verificación en el servidor del captcha de las rutas públicas (pedidos y chat de la tienda web, registro de empresas). */
public interface VerificadorCaptcha {

    enum Resultado { VALIDO, INVALIDO, NO_DISPONIBLE, NO_CONFIGURADO }

    /** Clave pública que usa la página; nula si no está configurada. */
    String clavePublica();

    Resultado verificar(String token, String ip);
}
