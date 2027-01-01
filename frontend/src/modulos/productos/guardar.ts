import { api, datos } from '../../api/cliente'
import { cambios, enPalabras, type Ficha } from './cambios'
import { pedirModelo, pedirProducto, type Modelo, type Producto } from './catalogo'

/** Otra persona cambió la ficha mientras estaba abierta. Lleva la ficha de ahora. */
export class Cambiada<T> extends Error {
  readonly ahora: T
  constructor(ahora: T, campos: string) {
    super(`Otra persona cambió ${campos} mientras editabas. Revisa cómo quedó antes de guardar.`)
    this.ahora = ahora
  }
}

/** La ficha de ahora, si nadie la cambió desde que se abrió. */
export async function comprobar(abierto: Producto): Promise<Producto> {
  const ahora = await pedirProducto(abierto.id!)
  const campos = cambios(abierto as Ficha, ahora as Ficha)
  if (campos.length) throw new Cambiada(ahora, enPalabras(campos))
  return ahora
}

/** Guardar reemplaza todos los datos: primero se comprueba que nadie los haya cambiado. */
export async function guardarProducto(abierto: Producto, cambio: Partial<Producto>): Promise<Producto> {
  const ahora = await comprobar(abierto)
  const { nombre, descripcion, categoriaId, unidad, stockMinimo, rubro, codigosBarras } = { ...ahora, ...cambio }
  // El costo y el precio solo van si se cambian: enviarlos pide otro permiso.
  return datos(api.PUT('/api/v1/productos/{id}', { params: { path: { id: abierto.id! } }, body: { codigo: ahora.codigo!, nombre: nombre!,
    descripcion, categoriaId, unidad: unidad!, stockMinimo, rubro, codigosBarras,
    ...('costo' in cambio ? { costo: cambio.costo } : {}), ...('precio' in cambio ? { precio: cambio.precio } : {}) } }))
}

export async function guardarModelo(abierto: Modelo, cambio: Partial<Modelo>): Promise<Modelo> {
  const ahora = await pedirModelo(abierto.id!)
  const campos = cambios(abierto as Ficha, ahora as Ficha)
  if (campos.length) throw new Cambiada(ahora, enPalabras(campos))
  const { nombre, descripcion, categoriaId, unidad } = { ...ahora, ...cambio }
  return datos(api.PUT('/api/v1/modelos-producto/{modeloId}', { params: { path: { modeloId: abierto.id! } }, body: { nombre: nombre!,
    descripcion, categoriaId, unidad: unidad!,
    ...('costo' in cambio ? { costo: cambio.costo } : {}), ...('precio' in cambio ? { precio: cambio.precio } : {}) } }))
}

export const vender = (p: Producto, activo: boolean) =>
  datos(api.PATCH('/api/v1/productos/{id}/estado', { params: { path: { id: p.id! } }, body: { activo } }))

/** Al dejar de vender un modelo, el backend apaga sus variantes. Al volver, se encienden una por una las elegidas. */
export async function venderModelo(m: Modelo, activo: boolean, cuales: readonly string[]) {
  const params = { path: { modeloId: m.id! } }
  await datos(api.PATCH('/api/v1/modelos-producto/{modeloId}/estado', { params, body: { activo } }))
  if (activo) for (const v of m.variantes ?? []) if (cuales.includes(v.id!)) await vender(v, true)
}
