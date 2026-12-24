package pe.gestion.compartido.api;

/** Correo saliente de la plataforma (no de una empresa): invitaciones y avisos de cuentas. */
public interface CorreoPlataforma {

    /** Si hay servidor de correo y remitente configurados. */
    boolean configurado();

    /** Envía un mensaje con su versión de texto y HTML; falla con una excepción si no se pudo enviar. */
    void enviar(String para, String asunto, String texto, String html);
}
