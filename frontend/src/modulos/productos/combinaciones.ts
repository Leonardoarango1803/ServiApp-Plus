/** Opciones elegidas de cada característica, con el código del backend. */
export interface Eje { codigo: string; opciones: string[] }
/** Lo que se pide en una sola generación: se crean todas las combinaciones de sus opciones. */
export type Bloque = string[][]

export const MAXIMO = 200

export const todas = (ejes: readonly Eje[]): string[][] =>
  ejes.reduce<string[][]>((combos, e) => combos.flatMap((c) => e.opciones.map((o) => [...c, o])), ejes.length ? [[]] : [])
export const clave = (combo: readonly string[]) => combo.join('|')

/**
 * Las combinaciones elegidas, en los menos pedidos posibles. El backend cruza todas las opciones de un pedido, así que
 * cada bloque contiene solo combinaciones elegidas: nunca se crea una que no se vende.
 */
export function bloques(combos: readonly string[][]): Bloque[] {
  let lista: Bloque[] = combos.map((c) => c.map((o) => [o]))
  const largo = combos[0]?.length ?? 0
  for (let i = largo - 1; i >= 0; i--) {
    const juntos = new Map<string, Bloque>()
    for (const b of lista) {
      const resto = JSON.stringify(b.map((x, j) => (j === i ? null : x)))
      const ya = juntos.get(resto)
      if (ya) ya[i]!.push(...b[i]!)
      else juntos.set(resto, b.map((x) => [...x]))
    }
    lista = [...juntos.values()]
  }
  return lista
}

const sinTildes = (t: string) => t.normalize('NFD').replace(/\p{M}/gu, '').toUpperCase()

/** Código de una opción nueva, a partir de su nombre y sin repetir. */
export function codigoDe(nombre: string, usados: readonly string[], largo = 20): string {
  const base = sinTildes(nombre).replace(/[^A-Z0-9]+/g, '_').replace(/^_+|_+$/g, '').slice(0, largo) || 'X'
  let codigo = base
  for (let n = 2; usados.includes(codigo); n++) codigo = `${base.slice(0, largo - String(n).length - 1)}_${n}`
  return codigo
}

/** Código corto para un producto nuevo: «Gorra negra» da GOR-NEG. La persona lo puede cambiar. */
export const sugerirCodigo = (nombre: string) =>
  sinTildes(nombre).replace(/[^A-Z0-9]+/g, ' ').trim().split(' ').filter((p) => p.length > 2 || /\d/.test(p)).slice(0, 3)
    .map((p) => p.slice(0, 3)).join('-')

interface Variante { atributos?: { atributo?: string; codigo?: string }[] }
/** Variantes en el orden de las opciones de cada característica. */
export function enOrden<T extends Variante>(variantes: readonly T[], atributos: readonly { codigo?: string; valores?: { codigo?: string }[] }[]): T[] {
  const puesto = new Map(atributos.flatMap((a) => (a.valores ?? []).map((v, i) => [`${a.codigo}|${v.codigo}`, i] as const)))
  const en = (v: T, i: number) => puesto.get(`${v.atributos?.[i]?.atributo}|${v.atributos?.[i]?.codigo}`) ?? 0
  return [...variantes].sort((a, b) => en(a, 0) - en(b, 0) || en(a, 1) - en(b, 1) || en(a, 2) - en(b, 2))
}
