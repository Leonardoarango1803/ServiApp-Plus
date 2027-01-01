import { useId, useState, type ReactNode } from 'react'
import { api, datos } from '../../api/cliente'
import { mensajeDe } from '../../api/errores'
import type { Item } from '../caja/caja'
import type { Categoria } from './catalogo'
import { ordenadas } from './Categorias'

export function Campo({ etiqueta, valor, alCambiar, ayuda, maximo, obligatorio, numero }: {
  etiqueta: string; valor: string; alCambiar: (v: string) => void; ayuda?: string; maximo?: number; obligatorio?: boolean; numero?: boolean
}) {
  const id = useId()
  return (
    <div className="campo">
      <label htmlFor={id}>{etiqueta}</label>
      <input id={id} value={valor} maxLength={maximo} required={obligatorio} autoComplete="off" inputMode={numero ? 'decimal' : undefined}
        aria-describedby={ayuda ? `${id}a` : undefined} onChange={(e) => alCambiar(e.target.value)} />
      {ayuda && <small id={`${id}a`} className="tenue">{ayuda}</small>}
    </div>
  )
}

function Lista({ etiqueta, valor, alCambiar, children }: { etiqueta: string; valor: string; alCambiar: (v: string) => void; children: ReactNode }) {
  const id = useId()
  return (
    <div className="campo">
      <label htmlFor={id}>{etiqueta}</label>
      <select id={id} value={valor} onChange={(e) => alCambiar(e.target.value)}>{children}</select>
    </div>
  )
}

export const Unidad = ({ valor, unidades, alCambiar }: { valor: string; unidades: readonly Item[]; alCambiar: (v: string) => void }) => (
  <Lista etiqueta="Se vende por" valor={valor} alCambiar={alCambiar}>
    {valor && !unidades.some((u) => u.codigo === valor) && <option value={valor}>{valor}</option>}
    {unidades.map((u) => <option key={u.codigo} value={u.codigo}>{u.nombre}</option>)}
  </Lista>
)

/** Elegir una categoría, o crearla ahí mismo. */
export function ElegirCategoria({ valor, todas, alCambiar, alCrear }: {
  valor: string; todas: readonly Categoria[]; alCambiar: (id: string) => void; alCrear: (c: Categoria) => void
}) {
  const [nueva, setNueva] = useState<string | null>(null)
  const [error, setError] = useState('')
  const [ocupado, setOcupado] = useState(false)
  async function crear() {
    const nombre = nueva!.trim()
    if (!nombre || ocupado) return
    const ya = todas.find((c) => c.activo && c.nombre?.toLowerCase() === nombre.toLowerCase())
    if (ya) { alCambiar(ya.id!); return setNueva(null) }
    setOcupado(true)
    setError('')
    try {
      const c = await datos(api.POST('/api/v1/categorias', { body: { nombre } }))
      alCrear(c)
      alCambiar(c.id!)
      setNueva(null)
    } catch (e) {
      setError(mensajeDe(e))
    } finally {
      setOcupado(false)
    }
  }
  return (
    <div className="campo">
      <Lista etiqueta="Categoría" valor={valor} alCambiar={alCambiar}>
        <option value="">Sin categoría</option>
        {ordenadas(todas, valor).map((c) => <option key={c.id} value={c.id}>{c.nombre}</option>)}
      </Lista>
      {nueva === null
        ? <button type="button" className="enlace" onClick={() => setNueva('')}>Agregar una categoría</button>
        : <Agregar etiqueta="Categoría nueva" valor={nueva} ocupado={ocupado} alCambiar={setNueva} alAgregar={() => void crear()} />}
      <p className="error" role="alert">{error}</p>
    </div>
  )
}

/** Un campo corto con su botón. Enter agrega sin enviar el formulario que lo contiene. */
export const Agregar = ({ etiqueta, valor, ocupado, alCambiar, alAgregar, maximo = 60 }: {
  etiqueta: string; valor: string; ocupado?: boolean; maximo?: number; alCambiar: (v: string) => void; alAgregar: () => void
}) => (
  <div className="agregar">
    <input aria-label={etiqueta} placeholder={etiqueta} value={valor} maxLength={maximo} autoComplete="off" onChange={(e) => alCambiar(e.target.value)}
      onKeyDown={(e) => { if (e.key === 'Enter') { e.preventDefault(); alAgregar() } }} />
    <button type="button" className="linea" disabled={ocupado || !valor.trim()} onClick={alAgregar}>Agregar</button>
  </div>
)

/** Con el que quedó escrito sin tocar «Agregar». */
export const conSuelto = (codigos: readonly string[], suelto: string) => {
  const c = suelto.trim()
  return c && !codigos.includes(c) ? [...codigos, c] : [...codigos]
}

export function Barras({ codigos, suelto, alEscribir, alCambiar }: {
  codigos: readonly string[]; suelto: string; alEscribir: (v: string) => void; alCambiar: (c: string[]) => void
}) {
  const agregar = () => {
    alCambiar(conSuelto(codigos, suelto))
    alEscribir('')
  }
  return (
    <div className="campo">Códigos de barras
      {codigos.length > 0 && (
        <div className="opciones juntas">
          {codigos.map((c) => <button key={c} type="button" aria-label={`Quitar el código ${c}`} onClick={() => alCambiar(codigos.filter((x) => x !== c))}>{c} ×</button>)}
        </div>
      )}
      <Agregar etiqueta="Lee o escribe un código" valor={suelto} alCambiar={alEscribir} alAgregar={agregar} />
    </div>
  )
}
