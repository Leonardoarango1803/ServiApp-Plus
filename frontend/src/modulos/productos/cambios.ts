/** Los datos de la ficha que se guardan juntos, con su nombre para la persona. */
const CAMPOS = {
  nombre: 'el nombre', descripcion: 'la descripción', categoriaId: 'la categoría', unidad: 'la unidad', rubro: 'el rubro',
  stockMinimo: 'el mínimo', codigosBarras: 'los códigos de barras', afectacionIgv: 'el IGV', costo: 'el costo', precio: 'el precio',
} as const
type Campo = keyof typeof CAMPOS
export type Ficha = { [c in Campo]?: unknown }

const igual = (a: unknown, b: unknown) => (Array.isArray(a) && Array.isArray(b)
  ? JSON.stringify([...a].sort()) === JSON.stringify([...b].sort()) : (a ?? '') === (b ?? ''))

/** Qué cambió otra persona mientras la ficha estaba abierta. */
export const cambios = (antes: Ficha, ahora: Ficha): Campo[] =>
  (Object.keys(CAMPOS) as Campo[]).filter((c) => !igual(antes[c], ahora[c]))

export function enPalabras(campos: readonly Campo[]): string {
  const x = campos.map((c) => CAMPOS[c])
  return x.length < 2 ? x.join('') : `${x.slice(0, -1).join(', ')} y ${x.at(-1)}`
}
