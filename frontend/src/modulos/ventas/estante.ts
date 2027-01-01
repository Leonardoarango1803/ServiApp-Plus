import { api, datos } from '../../api/cliente'
import type { components } from '../../api/esquema'

type E = components['schemas']
export type Producto = E['pe.gestion.ventas.servicio.ProductosParaVender.ProductoVenta']
export type Modelo = E['pe.gestion.ventas.servicio.ProductosParaVender.ModeloVenta']
export type Tarjeta = E['pe.gestion.ventas.servicio.ProductosParaVender.TarjetaVenta']

export const buscar = (sedeId: string, q: string, categoriaId: string, pagina = 0) =>
  datos(api.GET('/api/v1/ventas/productos', { params: { query: { sedeId, pagina, tamano: 20,
    ...(q ? { q } : {}), ...(categoriaId ? { categoriaId } : {}) } } }))

export const variantes = async (sedeId: string, modeloId: string) =>
  (await datos(api.GET('/api/v1/ventas/productos', { params: { query: { sedeId, modeloId } } }))).contenido?.[0]?.productos ?? []
