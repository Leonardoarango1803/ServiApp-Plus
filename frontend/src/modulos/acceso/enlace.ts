/** Token del enlace del correo. Vive solo en la memoria de esta página: no se guarda ni queda en la dirección. */
let token: string | null = null

const PAGINA = /^\/contrasena\/?$/

/** El token puede venir tras `#`, que no viaja al servidor web, o como un dato normal de la dirección. */
export function tokenDe(direccion: Pick<Location, 'pathname' | 'search' | 'hash'>): string | null {
  if (!PAGINA.test(direccion.pathname)) return null
  return new URLSearchParams(direccion.hash.replace(/^#\??/, '')).get('token')
    || new URLSearchParams(direccion.search).get('token')
    || null
}

/** Guarda el token en memoria y lo quita de la dirección y del historial. Va antes de cualquier llamada. */
export function tomarEnlace(): boolean {
  const nuevo = tokenDe(location)
  if (!nuevo) return false
  token = nuevo
  history.replaceState(history.state, '', location.pathname)
  return true
}

export const tokenDelEnlace = () => token
export const olvidarEnlace = () => { token = null }
