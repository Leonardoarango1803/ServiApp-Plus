-- Corrección de seguridad (hallazgos bajos 20, 21 y 23).

-- Versión de la membresía: sube al desactivarla, reactivarla o cambiar los permisos del usuario. El token de empresa
-- lleva la versión con la que se emitió y deja de valer cuando ya no coincide.
ALTER TABLE auth.membresia ADD COLUMN version INTEGER NOT NULL DEFAULT 0;

-- Nombre que escribió quien invita. Mientras la invitación está pendiente, la empresa ve este nombre y no el que la
-- persona guardó en su cuenta.
ALTER TABLE auth.invitacion ADD COLUMN nombre VARCHAR(200);
