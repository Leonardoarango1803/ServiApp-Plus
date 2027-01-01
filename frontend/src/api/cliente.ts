import createClient from 'openapi-fetch'
import { errorDe, sinConexion } from './errores'
import type { paths } from './esquema'
import { enGestion } from './gestion'
import { borrarVentas } from '../modulos/ventas/venta'
import { GestorSesion, MARCA, type Motivo } from './sesion'

function dejarPagina(motivo: Motivo) {
  if (motivo === 'salida' || motivo === 'clave') borrarVentas(sessionStorage)
  // Gestión de empresas no depende de la empresa elegida: se recarga donde estaba, con la sesión nueva.
  if (motivo === 'cambio') return location.replace(enGestion(location.pathname) ? location.pathname : '/?aviso=cambio')
  const p = new URLSearchParams({ motivo })
  if (motivo === 'terminada' && !location.pathname.startsWith('/entrar')) p.set('volver', location.pathname)
  location.replace(`/entrar?${p}`)
}

export const gestor = new GestorSesion({
  fetch: (...a) => fetch(...a),
  almacen: localStorage,
  // Sin candados (navegador antiguo o sitio sin HTTPS) solo se pierde el turno entre pestañas.
  turno: <T>(tarea: () => Promise<T>) =>
    navigator.locks ? navigator.locks.request('serviapp.sesion', tarea) as Promise<T> : tarea(),
  dejarPagina,
  ahora: () => Date.now(),
})

addEventListener('storage', (e) => {
  if (e.key !== MARCA && e.key !== null) return
  // Quien abrió un enlace del correo no lo pierde por lo que haga otra pestaña.
  if (/^\/(contrasena|invitacion)\b/.test(location.pathname)) gestor.soltar()
  else gestor.alCambiarMarca()
})
// Al retroceder, el navegador puede mostrar la página tal como estaba: se comprueba que siga valiendo.
addEventListener('pageshow', (e) => {
  if (e.persisted) location.reload()
})

/** Cliente con los tipos del backend. Su `fetch` lleva la sesión y la renueva. */
export const api = createClient<paths>({ baseUrl: location.origin, fetch: gestor.pedir })

/** Cliente para lo que se pide sin haber entrado: no lleva la sesión, aunque haya una abierta. */
export const publico = createClient<paths>({
  baseUrl: location.origin,
  fetch: (r) => fetch(r, { signal: AbortSignal.timeout(25_000) }).catch(() => { throw sinConexion() }),
})

/** Devuelve los datos de la respuesta, o lanza un error con un texto que la persona entiende. */
export async function datos<T>(llamada: Promise<{ data?: T; error?: unknown; response: Response }>): Promise<T> {
  const r = await llamada
  if (r.error !== undefined || !r.response.ok) throw errorDe(r.response, r.error)
  return r.data as T
}
