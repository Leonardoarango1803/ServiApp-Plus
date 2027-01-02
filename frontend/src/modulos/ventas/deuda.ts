import type { components } from '../../api/esquema'
import { aCentimos, type Centimos } from '../../base/dinero'

type E = components['schemas']
type Tramos = E['pe.gestion.ventas.servicio.CuentasCobrarServicio.Tramos']
export type Documento = E['pe.gestion.ventas.servicio.CuentasCobrarServicio.DocumentoVista']
export type CobroHecho = E['pe.gestion.ventas.servicio.CuentasCobrarServicio.CobroVista']

export const vencido = (t?: Tramos): Centimos =>
  [t?.de1a30, t?.de31a60, t?.de61a90, t?.masDe90].reduce<number>((s, n) => s + aCentimos(n ?? 0), 0)

/** Cuándo vence una deuda, en palabras. Las fechas son `AAAA-MM-DD`. */
export function vence(vencimiento: string, hoy: string): string {
  const dias = Math.round((Date.parse(vencimiento) - Date.parse(hoy)) / 86_400_000)
  if (dias === 0) return 'Vence hoy'
  const cuantos = `${Math.abs(dias)} ${Math.abs(dias) === 1 ? 'día' : 'días'}`
  return dias > 0 ? `Vence en ${cuantos}` : `Venció hace ${cuantos}`
}
