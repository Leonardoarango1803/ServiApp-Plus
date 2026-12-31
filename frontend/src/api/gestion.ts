/** Gestión de empresas: el sitio de trabajo del equipo de ServiApp Plus. */
export const GESTION = '/gestion'

export const enGestion = (ruta: string) => ruta === GESTION || ruta.startsWith(`${GESTION}/`)

const ROLES = ['ADMIN', 'VENTAS', 'SOPORTE'] as const
export type RolEquipo = (typeof ROLES)[number]

/** Rol en el equipo según el token. Solo ordena la pantalla: quien decide es el backend. */
export const rolDe = (token: { plataforma?: unknown; rolOperador?: unknown }): RolEquipo | null =>
  token.plataforma === true ? ROLES.find((r) => r === token.rolOperador) ?? null : null
