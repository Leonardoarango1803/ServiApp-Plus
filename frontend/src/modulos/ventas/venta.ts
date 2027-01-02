import { redondear } from '../../base/cantidad'
import { aSoles } from '../../base/dinero'
import { PREFIJO_VENTA, type Intento } from '../../base/envio'

export { borrarMedias as borrarVentas, hayPendiente, parecePendiente, seSabeQueNo } from '../../base/envio'
export { leerCantidad, seMide } from '../../base/cantidad'

/**
 * Venta a medias. Se guarda en la pestaña para no perderla al recargar. Con un cobro enviado y sin respuesta queda
 * congelada: repetir la clave con otros productos devolvería la venta anterior.
 */
export interface Linea { productoId: string; nombre: string; decimales: boolean; cantidad: number
  /** Lo que se descuenta a mano de toda la línea, en céntimos. Vale para esa cantidad. */
  rebaja?: number }
export interface EmpleadoElegido { id: string; nombre: string; soyYo: boolean
  /** Porcentaje de la sede, y si se usa en esta venta. */
  descuento: number; aplica: boolean }
/** Lo que la empresa tiene contratado y cambia esta pantalla. */
export interface Reglas { comprobantes: boolean; cupones: boolean }
export interface ClienteElegido { id: string; nombre: string }
export interface Hecha { numero: number; total: number; vuelto: number | null; aviso?: string; comprobante?: string
  /** Pidió boleta o factura y todavía no tiene número. */
  sinEmitir?: string }
/** `hecha`: la última registrada, hasta que se empieza otra. Se guarda para verla aunque la persona haya cambiado de página. */
export interface Venta { lineas: Linea[]; cliente: ClienteElegido | null; empleado: EmpleadoElegido | null; intento: Intento | null; hecha: Hecha | null; cupon: string }

export const VACIA: Venta = { lineas: [], cliente: null, empleado: null, intento: null, hecha: null, cupon: '' }

const libre = (v: Venta, cambio: () => Venta) => (v.intento ? v : cambio())

/** Con otra cantidad, la rebaja ya no corresponde al importe. */
const sinRebaja = ({ rebaja: _, ...l }: Linea): Linea => l

export const agregar = (v: Venta, p: Omit<Linea, 'cantidad' | 'rebaja'>, cantidad = 1) => libre(v, () => {
  const esta = v.lineas.some((l) => l.productoId === p.productoId)
  return { ...v, lineas: esta
    ? v.lineas.map((l) => (l.productoId === p.productoId ? { ...sinRebaja(l), cantidad: redondear(l.cantidad + cantidad) } : l))
    : [...v.lineas, { productoId: p.productoId, nombre: p.nombre, decimales: p.decimales, cantidad }] }
})

/** Con 0 o menos, quita la línea. */
export const ponerCantidad = (v: Venta, productoId: string, cantidad: number) => libre(v, () => ({ ...v,
  lineas: v.lineas.flatMap((l) => (l.productoId !== productoId ? [l] : cantidad > 0 ? [cantidad === l.cantidad ? l : { ...sinRebaja(l), cantidad }] : [])) }))

/** Sin monto, la quita. */
export const rebajar = (v: Venta, productoId: string, rebaja?: number) => libre(v, () => ({ ...v,
  lineas: v.lineas.map((l) => (l.productoId !== productoId ? l : rebaja ? { ...l, rebaja } : sinRebaja(l))) }))

export const ponerCupon = (v: Venta, cupon: string) => libre(v, () => ({ ...v, cupon }))

/** Lo que decide el total. Igual para calcular que para registrar. */
export const paraCalcular = (v: Pick<Venta, 'lineas' | 'cupon' | 'empleado'>) => ({
  lineas: v.lineas.map((l) => ({ productoId: l.productoId, cantidad: l.cantidad, ...(l.rebaja ? { descuento: aSoles(l.rebaja) } : {}) })),
  ...(v.cupon ? { cupon: v.cupon } : {}),
  ...(v.empleado ? { empleadoId: v.empleado.id, aplicarDescuentoPersonal: v.empleado.aplica && v.empleado.descuento > 0 } : {}),
})

export const elegirCliente = (v: Venta, cliente: ClienteElegido | null) => libre(v, () => ({ ...v, cliente, empleado: null }))
/** Compra un cliente o alguien del equipo, no los dos. */
export const elegirEmpleado = (v: Venta, empleado: EmpleadoElegido) => libre(v, () => ({ ...v, empleado, cliente: null }))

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
  if (!v.lineas.length && !v.cliente && !v.empleado && !v.cupon && !v.intento && !v.hecha) almacen.removeItem(llave)
  else almacen.setItem(llave, JSON.stringify(v))
}
