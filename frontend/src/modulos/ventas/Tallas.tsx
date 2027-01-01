import { useState } from 'react'
import { Cuadro } from '../../base/Cuadro'
import { Dialogo } from '../../base/Dialogo'
import { Fallo } from '../../base/Piezas'
import { texto, aCentimos } from '../../base/dinero'
import { useCarga } from '../../base/useCarga'
import { variantes, type Modelo, type Producto } from './estante'
import { impide } from './queda'

/** Lo que queda de cada talla y color. */
export function Tallas({ modelo, sedeId, negativo, enVenta, alElegir, alCerrar }: {
  modelo: Modelo; sedeId: string; negativo: boolean; enVenta: (id: string) => number
  alElegir: (p: Producto) => void; alCerrar: () => void
}) {
  const { datos: productos, error, otra } = useCarga(modelo.id!, () => variantes(sedeId, modelo.id!))
  const [nota, setNota] = useState('')
  function tocar(p: Producto) {
    const no = impide(p, enVenta(p.id!), 1, negativo)
    if (no) setNota(no)
    else alElegir(p)
  }
  const celda = (p: Producto) => {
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
      {productos && <Cuadro variantes={productos} celda={celda} />}
      {productos && <p className="tenue chico">El número es lo que queda. Tócalo para agregar uno.</p>}
      <p className="error" role="alert">{nota}</p>
    </Dialogo>
  )
}
