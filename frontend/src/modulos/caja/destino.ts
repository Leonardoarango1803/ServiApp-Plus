import type { Caja, Cajas } from './caja'

/** A qué caja va el efectivo de esta persona. Solo adelanta la regla: decide el backend. */
export type Destino =
  | { tipo: 'caja'; cajaId?: string }
  | { tipo: 'elegir'; cajas: Caja[] }
  | { tipo: 'ninguna' }
  | { tipo: 'aparte' }

export function destino(c: Pick<Cajas, 'cajas' | 'compartida' | 'obligatoria'>, yo: string, elegida: string | null): Destino {
  const abiertas = c.cajas.filter((x) => x.sesionAbiertaId)
  if (abiertas.some((x) => x.usuarioSesion === yo)) return { tipo: 'caja' }
  if (c.compartida && abiertas.length === 1) return { tipo: 'caja' }
  if (c.compartida && abiertas.length > 1) {
    return abiertas.some((x) => x.id === elegida) ? { tipo: 'caja', cajaId: elegida! } : { tipo: 'elegir', cajas: abiertas }
  }
  return { tipo: c.obligatoria ? 'ninguna' : 'aparte' }
}
