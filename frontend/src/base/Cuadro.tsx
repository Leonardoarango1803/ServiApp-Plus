import { useState, type ReactNode } from 'react'
import { cuadro, type ConAtributos } from './tablero'

/** Tabla de tallas y colores. Con una tercera característica, se elige arriba. */
export function Cuadro<T extends ConAtributos>({ variantes, celda }: {
  variantes: readonly T[]; celda: (p: T) => ReactNode
}) {
  const [extra, setExtra] = useState<string | null>(null)
  const { extras, actual, filas, columnas, en } = cuadro(variantes, extra)
  const pintar = (p: T | undefined) => (p ? celda(p) : <span className="tenue" aria-hidden="true">·</span>)
  return (
    <>
      {extras.length > 1 && (
        <div className="opciones" role="group" aria-label="Característica">
          {extras.map((x) => <button key={x} type="button" aria-pressed={x === actual} onClick={() => setExtra(x)}>{x}</button>)}
        </div>
      )}
      <div className="tabla-tallas">
        <table>
          {columnas.some(Boolean) && (
            <thead><tr><td />{columnas.map((c) => <th key={c} scope="col">{c}</th>)}</tr></thead>
          )}
          <tbody>
            {filas.map((f) => (
              <tr key={f}><th scope="row">{f}</th>{columnas.map((c) => <td key={c}>{pintar(en(f, c))}</td>)}</tr>
            ))}
          </tbody>
        </table>
      </div>
    </>
  )
}
