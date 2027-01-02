import { useState } from 'react'
import { leerCantidad } from './venta'

/** Más, menos o escrita a mano. `alCambiar` dice si la cantidad vale. */
export function Cantidad({ nombre, decimales, cantidad, alCambiar }: {
  nombre: string; decimales: boolean; cantidad: number; alCambiar: (n: number | null) => boolean
}) {
  const [escrita, setEscrita] = useState<string | null>(null)
  const [mal, setMal] = useState(false)
  function aplicar() {
    if (escrita === null) return
    poner(leerCantidad(escrita, decimales), true)
  }
  /** Con los botones, un tope de stock deja la cantidad como estaba; lo escrito queda a la vista para corregirlo. */
  function poner(n: number | null, aMano = false) {
    const vale = alCambiar(n)
    setMal(aMano && !vale)
    if (vale || !aMano) setEscrita(null)
  }
  return (
    <div className="cantidad">
      <button type="button" className="redondo" aria-label={cantidad > 1 ? `Quitar uno de ${nombre}` : `Quitar ${nombre}`}
        onClick={() => poner(cantidad > 1 ? Math.round((cantidad - 1) * 1000) / 1000 : 0)}>−</button>
      <input aria-label={`Cantidad de ${nombre}`} aria-invalid={mal || undefined} inputMode={decimales ? 'decimal' : 'numeric'}
        value={escrita ?? String(cantidad)} onChange={(e) => setEscrita(e.target.value)} onFocus={(e) => e.target.select()}
        onBlur={aplicar} onKeyDown={(e) => { if (e.key === 'Enter') aplicar() }} />
      <button type="button" className="redondo" aria-label={`Agregar uno de ${nombre}`} onClick={() => poner(cantidad + 1)}>+</button>
    </div>
  )
}
