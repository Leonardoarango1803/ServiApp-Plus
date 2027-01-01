import { useState } from 'react'
import { Dialogo } from '../../base/Dialogo'
import { Fallo } from '../../base/Piezas'
import { texto, aCentimos } from '../../base/dinero'
import { useCarga } from '../../base/useCarga'
import { variantes, type Modelo, type Producto } from './estante'
import { impide } from './queda'

const valor = (p: Producto, i: number) => p.atributos?.[i]?.nombre ?? ''
const distintos = (x: string[]) => [...new Set(x)]

/** Tabla de tallas y colores. Con una tercera característica, se elige arriba. */
export function Tallas({ modelo, sedeId, negativo, enVenta, alElegir, alCerrar }: {
  modelo: Modelo; sedeId: string; negativo: boolean; enVenta: (id: string) => number
  alElegir: (p: Producto) => void; alCerrar: () => void
}) {
  const { datos: productos, error, otra } = useCarga(modelo.id!, () => variantes(sedeId, modelo.id!))
  const [extra, setExtra] = useState<string | null>(null)
  const [nota, setNota] = useState('')
  const resto = (p: Producto) => (p.atributos ?? []).slice(2).map((a) => a.nombre).join(', ')
  const extras = distintos((productos ?? []).map(resto)).filter(Boolean)
  const actual = extra ?? extras[0] ?? ''
  const visibles = (productos ?? []).filter((p) => resto(p) === actual)
  const filas = distintos(visibles.map((p) => valor(p, 0)))
  const columnas = distintos(visibles.map((p) => valor(p, 1)))

  function tocar(p: Producto) {
    const no = impide(p, enVenta(p.id!), 1, negativo)
    if (no) setNota(no)
    else alElegir(p)
  }
  const celda = (p: Producto | undefined) => {
    if (!p) return <span className="tenue" aria-hidden="true">·</span>
    const hay = Math.max(0, (p.stock ?? 0) - enVenta(p.id!))
    const nombre = (p.atributos ?? []).map((a) => a.nombre).join(', ') || p.nombre
    return (
      <button type="button" className={`talla${hay > 0 ? '' : ' agotada'}`} onClick={() => tocar(p)}
        aria-label={`${nombre}: ${p.sinPrecio ? 'sin precio' : `${texto(aCentimos(p.precio ?? 0))}, ${hay > 0 ? `quedan ${hay}` : 'sin stock'}`}`}>
        {p.sinPrecio ? '—' : hay}
      </button>
    )
  }
  return (
    <Dialogo titulo={modelo.nombre ?? ''} alCerrar={alCerrar}>
      {error && <Fallo error={error} otra={() => void otra()} />}
      {!productos && !error && <p role="status" className="tenue">Buscando tallas…</p>}
      {extras.length > 1 && (
        <div className="opciones" role="group" aria-label="Característica">
          {extras.map((x) => <button key={x} type="button" aria-pressed={x === actual} onClick={() => setExtra(x)}>{x}</button>)}
        </div>
      )}
      {productos && (
        <div className="tabla-tallas">
          <table>
            {columnas.some(Boolean) && (
              <thead><tr><td />{columnas.map((c) => <th key={c} scope="col">{c}</th>)}</tr></thead>
            )}
            <tbody>
              {filas.map((f) => (
                <tr key={f}><th scope="row">{f}</th>
                  {columnas.map((c) => <td key={c}>{celda(visibles.find((p) => valor(p, 0) === f && valor(p, 1) === c))}</td>)}
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      {productos && <p className="tenue chico">El número es lo que queda. Tócalo para agregar uno.</p>}
      <p className="error" role="alert">{nota}</p>
    </Dialogo>
  )
}
