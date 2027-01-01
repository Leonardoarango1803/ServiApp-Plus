import { redondear } from '../../base/cantidad'
import { PREFIJO_MERCADERIA, type Intento } from '../../base/envio'

/**
 * Mercadería que se está ingresando, pasando o contando. Se guarda en la pestaña para no perder una lista larga. Con un
 * envío sin respuesta queda congelada: repetir la clave con otras cantidades devolvería el registro anterior.
 */
export type Tarea = 'ingresar' | 'pasar' | 'contar'
export interface Renglon {
  productoId: string; codigo: string; nombre: string; decimales: boolean
  /** Al contar, nulo hasta que la persona escribe lo que ve. */
  cantidad: number | null
  /** Por unidad, tal como se escribió. */
  costo?: string
  /** Al contar, lo que decía el sistema en la comparación. */
  sistema?: number
}
/** Los lugares son `almacén` o `almacén/estante`. */
export interface Lista {
  renglones: Renglon[]; desde: string; hacia: string; motivo: string; guia: string; intento: Intento | null
}
export const VACIA: Lista = { renglones: [], desde: '', hacia: '', motivo: '', guia: '', intento: null }
/** Más que esto suele ser un código leído en el campo de la cantidad. */
export const MUCHO = 10_000

const libre = (l: Lista, cambio: () => Lista) => (l.intento ? l : cambio())
const enUno = (l: Lista, id: string, f: (r: Renglon) => Renglon): Lista =>
  ({ ...l, renglones: l.renglones.map((r) => (r.productoId === id ? f(r) : r)) })

/** Suma a lo que ya hay. Sin cantidad, solo lo pone en la lista. El último tocado queda primero. */
export const sumar = (l: Lista, p: Omit<Renglon, 'cantidad'>, cantidad: number | null) => libre(l, () => {
  const ya = l.renglones.find((r) => r.productoId === p.productoId)
  const total = cantidad === null ? ya?.cantidad ?? null : redondear((ya?.cantidad ?? 0) + cantidad)
  const { sistema: _, ...resto } = { ...ya, ...p } as Renglon
  return { ...l, renglones: [{ ...resto, cantidad: total }, ...l.renglones.filter((r) => r !== ya)] }
})

/** Cambiar lo contado borra la comparación: si no, se vería la diferencia mientras se corrige. */
export const ponerCantidad = (l: Lista, id: string, cantidad: number | null) => libre(l, () =>
  enUno(l, id, ({ sistema: _, ...r }) => ({ ...r, cantidad })))

export const ponerCosto = (l: Lista, id: string, costo: string) => libre(l, () => enUno(l, id, (r) => ({ ...r, costo })))
export const quitar = (l: Lista, id: string) => libre(l, () => ({ ...l, renglones: l.renglones.filter((r) => r.productoId !== id) }))

/** Cambiar de lugar también borra la comparación. */
export const ponerDato = (l: Lista, datos: Partial<Pick<Lista, 'desde' | 'hacia' | 'motivo' | 'guia'>>) => libre(l, () => ({ ...l, ...datos,
  renglones: datos.desde === undefined ? l.renglones : l.renglones.map(({ sistema: _, ...r }) => r) }))

export const intentar = (l: Lista, intento: Intento): Lista => (l.intento ? l : { ...l, intento })
export const rechazada = (l: Lista): Lista => ({ ...l, intento: null })

/** Costo por unidad, con hasta cuatro decimales. Nulo si está mal escrito, o si «1,500» puede ser mil quinientos. */
export function leerCosto(escrito: string): number | null {
  if (/^[1-9]\d*,\d{3}$/.test(escrito.trim())) return null
  const t = escrito.trim().replace(',', '.')
  return /^\d{1,9}(\.\d{1,4})?$/.test(t) ? Number(t) : null
}

export const diferencia = (r: Renglon) => redondear((r.cantidad ?? 0) - (r.sistema ?? 0))
export const comparada = (l: Lista) => l.renglones.length > 0 && l.renglones.every((r) => r.sistema !== undefined && r.cantidad !== null)

/** Con lo que dice ahora el sistema. Lo que cambió desde la comparación se vuelve a contar. */
export function revisar(l: Lista, ahora: ReadonlyMap<string, number>): { lista: Lista; cambiaron: string[] } {
  const cambiaron = l.renglones.filter((r) => (ahora.get(r.productoId) ?? 0) !== r.sistema)
  return { cambiaron: cambiaron.map((r) => r.nombre), lista: { ...l, renglones: l.renglones.map((r) => {
    if (!cambiaron.includes(r)) return r
    const { sistema: _, ...resto } = r
    return { ...resto, cantidad: null }
  }) } }
}

/**
 * Un conteo sin respuesta solo se repite si el stock sigue como al comparar o como se contó. Si no, hubo movimiento, y
 * repetirlo lo borraría. Contar otra vez es seguro aunque el primero se haya registrado.
 */
export function revisarConteo(l: Lista, ahora: ReadonlyMap<string, number>): { lista: Lista; cambiaron: string[] } {
  const cambiaron = l.renglones.filter((r) => ![r.sistema, r.cantidad].includes(ahora.get(r.productoId) ?? 0))
  return { cambiaron: cambiaron.map((r) => r.nombre), lista: { ...l, intento: null, motivo: '',
    renglones: l.renglones.map(({ sistema: _, ...r }) => (cambiaron.some((x) => x.productoId === r.productoId) ? { ...r, cantidad: null } : r)) } }
}

export const lugar = (almacenId: string, ubicacionId?: string) => (ubicacionId ? `${almacenId}/${ubicacionId}` : almacenId)
export function partes(clave: string) {
  const [almacenId = '', ubicacionId] = clave.split('/')
  return { almacenId, ...(ubicacionId ? { ubicacionId } : {}) }
}

export const llaveLista = (personaId: string, empresaId: string, sedeId: string, tarea: Tarea) =>
  `${PREFIJO_MERCADERIA}${personaId}/${empresaId}/${sedeId}/${tarea}`

export function leerLista(almacen: Pick<Storage, 'getItem'>, llave: string): Lista {
  try {
    const l = JSON.parse(almacen.getItem(llave) ?? '') as Lista
    return Array.isArray(l.renglones) ? { ...VACIA, ...l } : VACIA
  } catch {
    return VACIA
  }
}

export function guardarLista(almacen: Pick<Storage, 'setItem' | 'removeItem'>, llave: string, l: Lista) {
  if (!l.renglones.length && !l.intento) almacen.removeItem(llave)
  else almacen.setItem(llave, JSON.stringify(l))
}
