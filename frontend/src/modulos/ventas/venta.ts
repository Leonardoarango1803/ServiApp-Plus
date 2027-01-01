import { redondear } from '../../base/cantidad'
import { PREFIJO_VENTA, type Intento } from '../../base/envio'

export { borrarMedias as borrarVentas, hayPendiente, parecePendiente, seSabeQueNo } from '../../base/envio'
export { leerCantidad, seMide } from '../../base/cantidad'

/**
 * Venta a medias. Se guarda en la pestaña para no perderla al recargar. Con un cobro enviado y sin respuesta queda
 * congelada: repetir la clave con otros productos devolvería la venta anterior.
 */
export interface Linea { productoId: string; nombre: string; decimales: boolean; cantidad: number }
export interface ClienteElegido { id: string; nombre: string }
export interface Hecha { numero: number; total: number; vuelto: number | null; aviso?: string; comprobante?: string
  /** Pidió boleta o factura y todavía no tiene número. */
  sinEmitir?: string }
/** `hecha`: la última registrada, hasta que se empieza otra. Se guarda para verla aunque la persona haya cambiado de página. */
export interface Venta { lineas: Linea[]; cliente: ClienteElegido | null; intento: Intento | null; hecha: Hecha | null }

export const VACIA: Venta = { lineas: [], cliente: null, intento: null, hecha: null }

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

export const llaveVenta = (personaId: string, empresaId: string, sedeId: string) =>
  `${PREFIJO_VENTA}${personaId}/${empresaId}/${sedeId}`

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
