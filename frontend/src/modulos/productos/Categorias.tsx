import type { Categoria } from './catalogo'

/** Las subcategorías van debajo de la suya. */
export function ordenadas(todas: readonly Categoria[], actual = ''): { id: string; nombre: string }[] {
  const vale = (c: Categoria) => c.activo || c.id === actual
  const hijas = (padreId?: string) => todas.filter((c) => c.padreId === padreId && vale(c))
  const sueltas = todas.filter((c) => vale(c) && (!c.padreId || !todas.some((p) => p.id === c.padreId && vale(p))))
  return sueltas.flatMap((c) => [{ id: c.id!, nombre: c.nombre! }, ...hijas(c.id).map((h) => ({ id: h.id!, nombre: `${c.nombre}: ${h.nombre}` }))])
}

export function FiltroCategorias({ todas, elegida, alElegir }: {
  todas: readonly Categoria[]; elegida: string; alElegir: (id: string) => void
}) {
  const activas = todas.filter((c) => c.activo)
  const madre = activas.find((c) => c.id === elegida)?.padreId ?? elegida
  const raiz = activas.filter((c) => !c.padreId)
  const hijas = madre ? activas.filter((c) => c.padreId === madre) : []
  if (!raiz.length) return null
  const boton = (id: string, nombre: string, puesta: boolean) => (
    <button key={nombre + id} type="button" aria-pressed={puesta} onClick={() => alElegir(id)}>{nombre}</button>
  )
  return (
    <>
      <div className="opciones" role="group" aria-label="Categorías">
        {boton('', 'Todo', !elegida)}{raiz.map((c) => boton(c.id!, c.nombre!, c.id === madre))}
      </div>
      {hijas.length > 0 && (
        <div className="opciones" role="group" aria-label="Subcategorías">
          {boton(madre, 'Todas', elegida === madre)}{hijas.map((c) => boton(c.id!, c.nombre!, c.id === elegida))}
        </div>
      )}
    </>
  )
}
