import { api, datos } from '../../api/cliente'
import type { components } from '../../api/esquema'
import { seMide } from '../../base/cantidad'
import { pedirLista } from '../caja/caja'
import { enOrden } from './combinaciones'
import { lugar } from './mercaderia'

type E = components['schemas']
export type Producto = E['pe.gestion.catalogo.servicio.ProductosServicio.ProductoVista']
export type Modelo = E['pe.gestion.catalogo.servicio.ModelosServicio.ModeloVista']
export type Atributo = E['pe.gestion.catalogo.CatalogoApi.AtributoInfo']
export type Categoria = E['pe.gestion.catalogo.servicio.CategoriasServicio.CategoriaVista']

export const pedirProducto = (id: string) => datos(api.GET('/api/v1/productos/{id}', { params: { path: { id } } }))
export const pedirCategorias = () => datos(api.GET('/api/v1/categorias'))
export const pedirAtributos = () => datos(api.GET('/api/v1/atributos-variante'))

/** Con sus variantes en el orden de las opciones: S, M, L, y no por su código. */
export async function pedirModelo(modeloId: string): Promise<Modelo> {
  const [m, atributos] = await Promise.all([datos(api.GET('/api/v1/modelos-producto/{modeloId}', { params: { path: { modeloId } } })), pedirAtributos()])
  return { ...m, variantes: enOrden(m.variantes ?? [], atributos) }
}

export const pedirUnidades = async () => {
  const unidades = await pedirLista('UNIDAD_MEDIDA')
  return { unidades, medidas: new Set(unidades.filter((u) => seMide(u.atributos?.codigoSunat)).map((u) => u.codigo!)) }
}

/** Producto o modelo que ya usa ese código. */
export async function buscarCodigo(codigo: string, conVariantes: boolean): Promise<{ id: string; nombre: string } | null> {
  const lista = conVariantes
    ? await datos(api.GET('/api/v1/modelos-producto', { params: { query: { q: codigo } } }))
    : (await datos(api.GET('/api/v1/productos', { params: { query: { q: codigo, tamano: 200 } } }))).contenido ?? []
  const x = lista.find((p) => p.codigo === codigo)
  return x ? { id: x.id!, nombre: x.nombre ?? '' } : null
}

export const pedirAlmacenes = async (sedeId: string) =>
  (await datos(api.GET('/api/v1/almacenes', { params: { query: { sedeId } } }))).filter((a) => a.activo)
export type Almacen = Awaited<ReturnType<typeof pedirAlmacenes>>[number]
export const nombreAlmacen = (a: Almacen) => (a.tipo === 'TIENDA' ? 'Tienda' : a.nombre ?? 'Almacén')

export interface Lugar { clave: string; nombre: string; tienda: boolean; estante: boolean; cantidad: number }

/** Dónde está un producto en la sede. */
export async function pedirStock(productoId: string, sedeId: string): Promise<Lugar[]> {
  const stock = await datos(api.GET('/api/v1/inventario/productos/{productoId}/stock', { params: { path: { productoId }, query: { sedeId } } }))
  return (stock.detalle ?? []).map((d) => {
    const tienda = d.almacenTipo === 'TIENDA'
    const almacen = tienda ? 'Tienda' : d.almacenCodigo ?? 'Almacén'
    return { clave: lugar(d.almacenId!, d.ubicacionId), tienda, estante: !!d.ubicacionId, cantidad: d.cantidad ?? 0,
      nombre: d.ubicacion ? `${almacen}, ${d.ubicacion}` : almacen }
  })
}

/** Además, cuál es la tienda de la sede y qué hay en las demás. */
export async function pedirLugares(productoId: string, sedeId: string) {
  const [lugares, cerca] = await Promise.all([
    pedirStock(productoId, sedeId),
    datos(api.GET('/api/v1/inventario/productos/{productoId}/disponibilidad', { params: { path: { productoId }, query: { sedeId } } })),
  ])
  return { lugares, tiendaId: cerca.almacenTiendaId, otrasSedes: cerca.otrasSedes ?? [], enCamino: cerca.enTransito ?? [] }
}

/** El stock trae el código del almacén. Con permiso para verlos se usa su nombre. La tienda va primero. */
export const nombrar = (lugares: readonly Lugar[], almacenes: readonly Almacen[]): Lugar[] => lugares.map((l) => {
  const almacen = almacenes.find((a) => l.clave.startsWith(a.id!))
  const estante = l.nombre.split(', ').slice(1).join(', ')
  return almacen ? { ...l, nombre: estante && l.estante ? `${nombreAlmacen(almacen)}, ${estante}` : nombreAlmacen(almacen) } : l
}).sort((a, b) => Number(b.tienda) - Number(a.tienda) || Number(a.estante) - Number(b.estante))
