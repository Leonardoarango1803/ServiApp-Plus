export interface FalloClave { campo?: 'nueva' | 'repetida'; texto: string }

/** Lo mismo que comprueba el backend, dicho antes de enviar. */
export function revisarClave(nueva: string, repetida: string, temporal?: string): FalloClave | null {
  if (nueva.length < 8) return { campo: 'nueva', texto: 'Usa 8 caracteres o más' }
  if (new TextEncoder().encode(nueva).length > 72) return { campo: 'nueva', texto: 'Es muy larga: usa una más corta' }
  if (temporal !== undefined && nueva === temporal) {
    return { campo: 'nueva', texto: 'Elige una distinta de tu clave temporal' }
  }
  if (nueva !== repetida) return { campo: 'repetida', texto: 'Las contraseñas no son iguales' }
  return null
}
