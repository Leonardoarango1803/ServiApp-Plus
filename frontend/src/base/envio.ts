/**
 * Envíos que no se pueden registrar dos veces. Cada uno lleva una clave y queda guardado en la pestaña antes de salir:
 * si se corta, se repite el mismo con la misma clave.
 */
export interface Intento { clave: string; cuerpo: unknown }

/**
 * Un 4xx dice que no se registró. Sin conexión o con un error del sistema no se sabe, y `CONFLICTO` es el mismo envío
 * que todavía se está procesando.
 */
export const seSabeQueNo = (estado: number, codigo: string) => estado >= 400 && estado < 500 && codigo !== 'CONFLICTO'

/**
 * Al comprobar un envío anterior, el rechazo habla de la repetición: sin permiso, con la empresa suspendida o con los
 * datos ocupados, el primero pudo quedar registrado. Solo un rechazo del contenido permite suponer que no.
 */
export const parecePendiente = (estado: number, codigo: string) =>
  ![400, 409, 422].includes(estado) || codigo === 'CONFLICTO' || codigo === 'OPERACION_OCUPADA'

/** `randomUUID` no existe en un sitio sin HTTPS, como el de una tienda en su propia red. */
export const claveNueva = () =>
  [...crypto.getRandomValues(new Uint8Array(16))].map((b) => b.toString(16).padStart(2, '0')).join('')

const ESPERA_OTRA_MS = 3000

/**
 * Repite un envío del que no llegó la respuesta. Si se rechaza, el primero pudo estar registrándose todavía: se pregunta
 * otra vez antes de darlo por no registrado.
 */
export async function repetir<T>(enviar: () => Promise<T>, pendiente: (e: unknown) => boolean, espera = ESPERA_OTRA_MS): Promise<T> {
  try {
    return await enviar()
  } catch (e) {
    if (pendiente(e)) throw e
    await new Promise((r) => setTimeout(r, espera))
    return enviar()
  }
}

export const PREFIJO_VENTA = 'serviapp.venta/'
export const PREFIJO_MERCADERIA = 'serviapp.mercaderia/'
export const PREFIJO_COMBINACIONES = 'serviapp.combinaciones/'
/** Cobros de deudas y devoluciones. */
export const PREFIJO_DINERO = 'serviapp.dinero/'
const PREFIJOS = [PREFIJO_DINERO, PREFIJO_VENTA, PREFIJO_MERCADERIA, PREFIJO_COMBINACIONES]

function espera(almacen: Storage, llave: string): boolean {
  try {
    return !!(JSON.parse(almacen.getItem(llave) ?? '') as { intento?: Intento }).intento
  } catch {
    return false
  }
}

/**
 * Al salir se borra lo que estaba a medias, y al entrar lo de otras personas. Lo que espera respuesta se conserva siempre:
 * sin su clave se podría registrar dos veces. Cada llave lleva a su persona, así que nadie más lo ve en la aplicación.
 */
export function borrarMedias(almacen: Storage, menosDe?: string) {
  for (const k of Object.keys(almacen)) {
    const prefijo = PREFIJOS.find((p) => k.startsWith(p))
    if (!prefijo) continue
    const queda = (menosDe && k.startsWith(`${prefijo}${menosDe}/`)) || espera(almacen, k)
    if (!queda) almacen.removeItem(k)
  }
}

/** Esa persona tiene un envío cuyo resultado no se conoce. */
export const hayPendiente = (almacen: Storage, personaId: string) =>
  Object.keys(almacen).some((k) => PREFIJOS.some((p) => k.startsWith(`${p}${personaId}/`)) && espera(almacen, k))
