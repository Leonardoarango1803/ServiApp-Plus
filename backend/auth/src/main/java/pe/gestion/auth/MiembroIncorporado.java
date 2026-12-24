package pe.gestion.auth;

import java.util.UUID;

/** Un usuario quedó como miembro de una empresa al ser invitado o agregado. */
public record MiembroIncorporado(UUID empresaId, UUID usuarioId) {}
