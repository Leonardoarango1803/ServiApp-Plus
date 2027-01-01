import { api, datos } from '../../api/cliente'
import type { components } from '../../api/esquema'

type E = components['schemas']
export type Caja = E['pe.gestion.caja.servicio.CajasServicio.CajaVista']
export type SesionCaja = E['pe.gestion.caja.servicio.SesionesServicio.SesionVista']
export type Item = E['pe.gestion.plataforma.parametros.ListasServicio.ItemVista']

export const pedirCajas = async (sedeId: string) => {
  const [cajas, configuracion] = await Promise.all([
    datos(api.GET('/api/v1/cajas', { params: { query: { sedeId } } })),
    datos(api.GET('/api/v1/cajas/configuracion', { params: { query: { sedeId } } })),
  ])
  return { cajas: cajas.filter((c) => c.activo || c.sesionAbiertaId), compartida: configuracion.modoCaja === 'COMPARTIDA',
    obligatoria: configuracion.cajaObligatoria ?? false, tolerancia: configuracion.toleranciaCaja ?? 0 }
}
export type Cajas = Awaited<ReturnType<typeof pedirCajas>>

export const pedirLista = async (lista: string) =>
  (await datos(api.GET('/api/v1/listas/{lista}', { params: { path: { lista } } }))).filter((i) => i.activo)

export const atributo = (i: Item, nombre: string) => String(i.atributos?.[nombre] ?? '') === 'true'
