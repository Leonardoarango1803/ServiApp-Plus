/** A dónde regresar después de entrar: solo a una dirección de esta misma aplicación. */
export function destino(volver: string | null): string {
  if (!volver?.startsWith('/')) return '/'
  const u = new URL(volver, 'http://aqui')
  return u.origin === 'http://aqui' && !/^\/+(entrar|empresa|recuperar|contrasena)\b/.test(u.pathname)
    ? u.pathname.replace(/^\/+/, '/') : '/'
}
