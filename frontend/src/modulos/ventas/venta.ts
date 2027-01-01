/**
 * Venta a medias. Se guarda en la pestaña para no perderla al recargar. Con un cobro enviado y sin respuesta queda
 * congelada: repetir la clave con otros productos devolvería la venta anterior.
 */
export interface Linea { productoId: string; nombre: string; decimales: boolean; cantidad: number }
export interface ClienteElegido { id: string; nombre: string }
export interface Intento { clave: string; cuerpo: unknown }
export interface Hecha { numero: number; total: number; vuelto: number | null; aviso?: string; comprobante?: string
  /** Pidió boleta o factura y todavía no tiene número. */
  sinEmitir?: string }
/** `hecha`: la última registrada, hasta que se empieza otra. Se guarda para verla aunque la persona haya cambiado de página. */
export interface Venta { lineas: Linea[]; cliente: ClienteElegido | null; intento: Intento | null; hecha: Hecha | null }

export const VACIA: Venta = { lineas: [], cliente: null, intento: null, hecha: null }

/** Códigos de SUNAT de peso, volumen y longitud. Lo demás se cuenta entero. */
const POR_MEDIDA = new Set(['KGM', 'GRM', 'TNE', 'LBR', 'ONZ', 'LTR', 'MLT', 'GLL', 'MTR', 'CMT', 'MMT', 'MTK', 'MTQ'])
export const seMide = (codigoSunat: unknown) => POR_MEDIDA.has(String(codigoSunat ?? '').toUpperCase())

/** Cantidad válida, o null. */
export function leerCantidad(escrita: string, decimales: boolean): number | null {
  const t = escrita.trim().replace(',', '.')
  if (!(decimales ? /^\d{1,6}(\.\d{1,3})?$/ : /^\d{1,6}$/).test(t)) return null
  return Number(t) > 0 ? Number(t) : null
}

const redondear = (n: number) => Math.round(n * 1000) / 1000
const libre = (v: Venta, cambio: () => Venta) => (v.intento ? v : cambio())

export const agregar = (v: Venta, p: Omit<Linea, 'cantidad'>, cantidad = 1) => libre(v, () => {
  const esta = v.lineas.some((l) => l.productoId === p.productoId)
  return { ...v, lineas: esta
    ? v.lineas.map((l) => (l.productoId === p.productoId ? { ...l, cantidad: redondear(l.cantidad + cantidad) } : l))
    : [...v.lineas, { productoId: p.productoId, nombre: p.nombre, decimales: p.decimales, cantidad }] }
})

/** Con 0 o menos, quita la línea. */
export const ponerCantidad = (v: Venta, productoId: string, cantidad: number) => libre(v, () => ({ ...v,
  lineas: v.lineas.flatMap((l) => (l.productoId !== productoId ? [l] : cantidad > 0 ? [{ ...l, cantidad }] : [])) }))

export const elegirCliente = (v: Venta, cliente: ClienteElegido | null) => libre(v, () => ({ ...v, cliente }))

/** Antes de enviar. Con un intento sin respuesta, se repite ese mismo. */
export const intentar = (v: Venta, cuerpo: unknown, clave: string): Venta =>
  (v.intento ? v : { ...v, intento: { clave, cuerpo } })

/** El backend respondió que no la registró: se puede corregir, y el siguiente intento lleva otra clave. */
export const rechazada = (v: Venta): Venta => ({ ...v, intento: null })

/**
 * Un 4xx dice que no se registró. Sin conexión o con un error del sistema no se sabe, y `CONFLICTO` es el mismo cobro
 * que todavía se está procesando.
 */
export const seSabeQueNo = (estado: number, codigo: string) => estado >= 400 && estado < 500 && codigo !== 'CONFLICTO'

/**
 * Al comprobar un cobro anterior, el rechazo habla de la repetición: sin permiso, con la empresa suspendida o con la caja
 * ocupada, la primera pudo quedar registrada. Solo un rechazo del contenido permite suponer que no.
 */
export const parecePendiente = (estado: number, codigo: string) =>
  ![400, 409, 422].includes(estado) || codigo === 'CONFLICTO' || codigo === 'OPERACION_OCUPADA'

/** `randomUUID` no existe en un sitio sin HTTPS, como el de una tienda en su propia red. */
export const claveNueva = () =>
  [...crypto.getRandomValues(new Uint8Array(16))].map((b) => b.toString(16).padStart(2, '0')).join('')

const PREFIJO = 'serviapp.venta/'
export const llaveVenta = (personaId: string, empresaId: string, sedeId: string) =>
  `${PREFIJO}${personaId}/${empresaId}/${sedeId}`

export function leerVenta(almacen: Pick<Storage, 'getItem'>, llave: string): Venta {
  try {
    const v = JSON.parse(almacen.getItem(llave) ?? '') as Venta
    return Array.isArray(v.lineas) ? { ...VACIA, ...v } : VACIA
  } catch {
    return VACIA
  }
}

export function guardarVenta(almacen: Pick<Storage, 'setItem' | 'removeItem'>, llave: string, v: Venta) {
  if (!v.lineas.length && !v.cliente && !v.intento && !v.hecha) almacen.removeItem(llave)
  else almacen.setItem(llave, JSON.stringify(v))
}

/**
 * Al salir se borran las ventas a medias, salvo la que espera respuesta: sin su clave se podría cobrar dos veces. Al
 * entrar quedan solo las de esa persona.
 */
export function borrarVentas(almacen: Storage, menosDe?: string) {
  for (const k of Object.keys(almacen)) {
    if (!k.startsWith(PREFIJO)) continue
    const queda = menosDe ? k.startsWith(`${PREFIJO}${menosDe}/`) : leerVenta(almacen, k).intento !== null
    if (!queda) almacen.removeItem(k)
  }
}

/** Hay un cobro enviado cuyo resultado no se conoce. */
export const hayPendiente = (almacen: Storage) =>
  Object.keys(almacen).some((k) => k.startsWith(PREFIJO) && leerVenta(almacen, k).intento !== null)
