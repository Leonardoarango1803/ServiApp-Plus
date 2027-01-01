/** Variantes en una tabla: la primera característica en filas, la segunda en columnas y las demás aparte. */
export interface ConAtributos { atributos?: { nombre?: string }[] }
export const valor = (p: ConAtributos, i: number) => p.atributos?.[i]?.nombre ?? ''
const distintos = (x: string[]) => [...new Set(x)]
const resto = (p: ConAtributos) => (p.atributos ?? []).slice(2).map((a) => a.nombre).join(', ')

export function cuadro<T extends ConAtributos>(todas: readonly T[], extra: string | null) {
  const extras = distintos(todas.map(resto)).filter(Boolean)
  const actual = extra ?? extras[0] ?? ''
  const visibles = todas.filter((p) => resto(p) === actual)
  return {
    extras, actual,
    filas: distintos(visibles.map((p) => valor(p, 0))),
    columnas: distintos(visibles.map((p) => valor(p, 1))),
    en: (f: string, c: string) => visibles.find((p) => valor(p, 0) === f && valor(p, 1) === c),
  }
}
