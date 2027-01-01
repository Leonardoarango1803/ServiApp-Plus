import { api, datos } from '../../api/cliente'

/** Un producto suelto o un modelo con todas sus variantes. */
export interface Tarjeta {
  id: string; tipo: 'PRODUCTO' | 'MODELO'; codigo: string; nombre: string; unidad: string; categoriaId?: string; activo: boolean
  precio?: number; sinPrecio: boolean; fotoId?: string; fotoProductoId?: string
  stockTienda: number; stockSede: number; stockMinimo: number; porReponer: boolean; variantes?: number
  creadoPor?: { id?: string; nombre?: string }; creadoEn?: string
}
export interface Hoja { contenido: Tarjeta[]; total: number; pagina: number; exacto: boolean; almacenTiendaId?: string }
export interface Filtro { q?: string; categoriaId?: string; estado?: 'ACTIVOS' | 'INACTIVOS'; porReponer?: boolean; sinPrecio?: boolean; pagina?: number }

export const pedirExistencias = async (sedeId: string, filtro: Filtro) =>
  (await datos(api.GET('/api/v1/inventario/existencias', { params: { query: { ...filtro, q: filtro.q || undefined,
    categoriaId: filtro.categoriaId || undefined, sedeId, tamano: 24 } } }))) as Hoja

/** Su tarjeta en esta sede: el precio y el stock de aquí. */
export const pedirTarjeta = async (sedeId: string, x: { id?: string; codigo?: string; activo?: boolean }) =>
  (await pedirExistencias(sedeId, { q: x.codigo, estado: x.activo ? 'ACTIVOS' : 'INACTIVOS' })).contenido.find((t) => t.id === x.id)

export const enlace = (t: Pick<Tarjeta, 'id' | 'tipo'>) => `/inventario/${t.tipo === 'MODELO' ? 'modelos' : 'productos'}/${t.id}`
