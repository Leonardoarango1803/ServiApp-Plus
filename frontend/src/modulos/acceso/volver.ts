import { enGestion, GESTION } from '../../api/gestion'
import type { Sesion } from '../../api/sesion'

/** A dónde regresar después de entrar: solo a una dirección de esta misma aplicación. */
export function destino(volver: string | null): string {
  if (!volver?.startsWith('/')) return '/'
  const u = new URL(volver, 'http://aqui')
  return u.origin === 'http://aqui' && !/^\/+(entrar|empresa|recuperar|contrasena|invitacion)\b/.test(u.pathname)
    ? u.pathname.replace(/^\/+/, '/') : '/'
}

/** A dónde va directo quien es del equipo y no ha elegido empresa, o nulo si le toca elegir. */
export function directoAGestion({ equipo, empresas }: Pick<Sesion, 'equipo' | 'empresas'>, volver: string): string | null {
  if (!equipo) return null
  return enGestion(volver) ? volver : empresas.length ? null : GESTION
}
