import { gestor } from '../../api/cliente'
import { errorDe } from '../../api/errores'

/** Un producto suelto o un modelo con todas sus variantes. */
export interface Tarjeta {
  id: string; tipo: 'PRODUCTO' | 'MODELO'; codigo: string; nombre: string; unidad: string; categoriaId?: string; activo: boolean
  precio?: number; sinPrecio: boolean; fotoId?: string; fotoProductoId?: string
  stockTienda: number; stockSede: number; stockMinimo: number; porReponer: boolean; variantes?: number
  creadoPor?: { id?: string; nombre?: string }; creadoEn?: string
}
export interface Hoja { contenido: Tarjeta[]; total: number; pagina: number; exacto: boolean; almacenTiendaId?: string }
export interface Filtro { q?: string; categoriaId?: string; estado?: 'ACTIVOS' | 'INACTIVOS'; porReponer?: boolean; sinPrecio?: boolean; pagina?: number }

export async function pedirExistencias(sedeId: string, filtro: Filtro): Promise<Hoja> {
  const url = new URL('/api/v1/inventario/existencias', location.origin)
  for (const [k, v] of Object.entries({ sedeId, tamano: 24, ...filtro })) if (v) url.searchParams.set(k, String(v))
  const r = await gestor.pedir(new Request(url))
  const cuerpo: unknown = await r.json().catch(() => null)
  if (!r.ok) throw errorDe(r, cuerpo)
  return cuerpo as Hoja
}

export const enlace = (t: Pick<Tarjeta, 'id' | 'tipo'>) => `/inventario/${t.tipo === 'MODELO' ? 'modelos' : 'productos'}/${t.id}`
