import { api, datos, gestor } from '../../api/cliente'
import { PREFIJO_COMBINACIONES } from '../../base/envio'
import { bloques } from './combinaciones'

const MOTIVOS: Record<string, string> = {
  LIMITE_PLAN: 'tu plan no permite más productos', CODIGO_EXISTENTE: 'otro producto ya usa su código', CODIGO_LARGO: 'su código sale muy largo',
}

/**
 * Crea solo esas combinaciones. Repetirlo es seguro: el backend no vuelve a crear las que ya existen. Devuelve las que no
 * se pudieron crear, en palabras.
 */
export async function generar(modeloId: string, atributos: readonly string[], combos: readonly string[][]): Promise<string> {
  const omitidas: string[] = []
  for (const b of bloques(combos)) {
    const r = await datos(api.POST('/api/v1/modelos-producto/{modeloId}/variantes/generacion', { params: { path: { modeloId } },
      body: { valores: Object.fromEntries(atributos.map((a, i) => [a, b[i]!])) } }))
    for (const o of r.omitidas ?? []) omitidas.push(`${o.codigo}: ${MOTIVOS[o.motivo ?? ''] ?? 'no se pudo crear'}`)
  }
  return omitidas.length ? `No se crearon ${omitidas.length}. ${omitidas.slice(0, 5).join('; ')}.` : ''
}

/** Lo que falta crear si se corta a la mitad. Dura lo que dure la pestaña; después se completa desde la ficha. */
const llave = (modeloId: string) => `${PREFIJO_COMBINACIONES}${gestor.sesion()?.personaId}/${modeloId}`
export const anotar = (modeloId: string, combos: readonly string[][]) => sessionStorage.setItem(llave(modeloId), JSON.stringify(combos))
export const olvidar = (modeloId: string) => sessionStorage.removeItem(llave(modeloId))
export function pendientes(modeloId: string): string[][] {
  try {
    return JSON.parse(sessionStorage.getItem(llave(modeloId)) ?? '[]') as string[][]
  } catch {
    return []
  }
}
