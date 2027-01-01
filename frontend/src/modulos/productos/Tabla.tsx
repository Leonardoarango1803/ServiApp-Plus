import { useRef, useState, type FormEvent } from 'react'
import { Cuadro } from '../../base/Cuadro'
import { Dialogo } from '../../base/Dialogo'
import { Fallo } from '../../base/Piezas'
import { cuantos } from '../../base/cantidad'
import { useCarga } from '../../base/useCarga'
import { pedirModelo } from './catalogo'
import { leer } from './Renglones'

interface Fila { id: string; codigo: string; nombre: string; unidad: string }

/** Una casilla por talla y color. Enter pasa a la siguiente. */
export function Tabla({ modeloId, nombre, medidas, alAgregar, alCerrar }: {
  modeloId: string; nombre: string; medidas: ReadonlySet<string>
  alAgregar: (filas: [Fila, number][]) => void; alCerrar: () => void
}) {
  const { datos: modelo, error, otra } = useCarga(modeloId, () => pedirModelo(modeloId))
  const [escritas, setEscritas] = useState<Record<string, string>>({})
  const forma = useRef<HTMLFormElement>(null)
  const variantes = (modelo?.variantes ?? []).filter((v) => v.activo)
  const decimales = medidas.has(modelo?.unidad ?? '')
  const llenas = variantes.filter((v) => escritas[v.id!]?.trim())
  const cantidad = (id: string) => leer(escritas[id] ?? '', decimales, false)
  const mal = llenas.some((v) => cantidad(v.id!) === null)
  const total = llenas.reduce((s, v) => s + (cantidad(v.id!) ?? 0), 0)

  function agregar(e: FormEvent) {
    e.preventDefault()
    if (!llenas.length || mal) return
    alAgregar(llenas.map((v) => [{ id: v.id!, codigo: v.codigo!, nombre: v.nombre!, unidad: v.unidad! }, cantidad(v.id!)!]))
  }
  function siguiente(de: HTMLInputElement) {
    const casillas = [...forma.current!.querySelectorAll<HTMLInputElement>('.cifra')]
    const s = casillas[casillas.indexOf(de) + 1]
    if (s) s.focus()
    else forma.current!.querySelector<HTMLButtonElement>('button[type=submit]')!.focus()
  }
  return (
    <Dialogo titulo={modelo?.nombre ?? nombre} alCerrar={alCerrar}>
      {error && <Fallo error={error} otra={() => void otra()} />}
      {!modelo && !error && <p role="status" className="tenue">Buscando tallas…</p>}
      {modelo && !variantes.length && <p>Este producto todavía no tiene tallas ni colores a la venta.</p>}
      {variantes.length > 0 && (
        <form ref={forma} onSubmit={agregar}>
          <Cuadro variantes={variantes} celda={(v) => (
            <input className="cifra" inputMode={decimales ? 'decimal' : 'numeric'} autoComplete="off" value={escritas[v.id!] ?? ''}
              aria-label={(v.atributos ?? []).map((a) => a.nombre).join(', ') || v.nombre}
              aria-invalid={(!!escritas[v.id!]?.trim() && cantidad(v.id!) === null) || undefined}
              onChange={(e) => setEscritas({ ...escritas, [v.id!]: e.target.value })}
              onKeyDown={(e) => { if (e.key === 'Enter') { e.preventDefault(); siguiente(e.currentTarget) } }} />
          )} />
          <div className="acciones">
            <button type="submit" className="boton" disabled={!llenas.length || mal}>{total ? `Agregar ${cuantos(total)}` : 'Agregar'}</button>
          </div>
        </form>
      )}
    </Dialogo>
  )
}
