import { useState } from 'react'
import { api, datos } from '../../api/cliente'
import { mensajeDe } from '../../api/errores'
import type { Atributo } from './catalogo'
import { clave, codigoDe, MAXIMO, todas, type Eje } from './combinaciones'
import { Agregar } from './Datos'

export interface Eleccion { ejes: Eje[]; quitadas: string[] }

/** Las combinaciones que se van a crear. */
export const elegidas = (e: Eleccion) => todas(e.ejes).filter((c) => !e.quitadas.includes(clave(c)))
export const completa = (e: Eleccion) => e.ejes.length > 0 && e.ejes.every((x) => x.opciones.length > 0) && elegidas(e).length > 0
  && elegidas(e).length <= MAXIMO && todas(e.ejes).length <= 2000

/** Elegir características, sus opciones y las combinaciones que se venden. `fijos`: el producto ya tiene las suyas. */
export function Combinar({ atributos, eleccion, ya = [], fijos = false, alCambiar, alCrear }: {
  atributos: readonly Atributo[]; eleccion: Eleccion; ya?: readonly string[]; fijos?: boolean
  alCambiar: (e: Eleccion) => void; alCrear: (todos: Atributo[]) => void
}) {
  const [nuevas, setNuevas] = useState<Record<string, string>>({})
  const [error, setError] = useState('')
  const [ocupado, setOcupado] = useState(false)
  const { ejes, quitadas } = eleccion
  const eje = (codigo: string) => ejes.find((e) => e.codigo === codigo)
  const ponerEjes = (x: Eje[]) => alCambiar({ ejes: x, quitadas: [] })
  const alternarEje = (codigo: string) => (eje(codigo)
    ? ponerEjes(ejes.filter((e) => e.codigo !== codigo)) : ponerEjes([...ejes, { codigo, opciones: [] }]))
  // Al agregar una opción se conservan las combinaciones que ya se quitaron.
  const alternarOpcion = (codigo: string, opcion: string) => alCambiar({ quitadas, ejes: ejes.map((e) => (e.codigo !== codigo ? e
    : { ...e, opciones: e.opciones.includes(opcion) ? e.opciones.filter((o) => o !== opcion) : [...e.opciones, opcion] })) })

  async function crear(campo: string, hacer: (nombre: string) => Promise<void>) {
    const nombre = (nuevas[campo] ?? '').trim()
    if (!nombre || ocupado) return
    setOcupado(true)
    setError('')
    try {
      await hacer(nombre)
      setNuevas((n) => ({ ...n, [campo]: '' }))
    } catch (e) {
      setError(mensajeDe(e))
    } finally {
      setOcupado(false)
    }
  }
  const mismo = (a: string | undefined, b: string) => a?.toLowerCase() === b.toLowerCase()
  const caracteristica = () => crear('', async (nombre) => {
    const existe = atributos.find((a) => mismo(a.nombre, nombre))
    if (existe) { if (!eje(existe.codigo!)) alternarEje(existe.codigo!); return }
    let codigo = codigoDe(nombre, atributos.map((a) => a.codigo!), 30)
    if (!/^[A-Z]/.test(codigo)) codigo = codigoDe(`C_${nombre}`, atributos.map((a) => a.codigo!), 30)
    const a = await datos(api.POST('/api/v1/atributos-variante', { body: { codigo, nombre } }))
    alCrear([...atributos, a])
    ponerEjes([...ejes, { codigo: a.codigo!, opciones: [] }])
  })
  const opcion = (a: Atributo) => crear(a.codigo!, async (nombre) => {
    const valores = a.valores ?? []
    const existe = valores.find((v) => mismo(v.nombre, nombre))
    if (existe?.activo) { if (!eje(a.codigo!)!.opciones.includes(existe.codigo!)) alternarOpcion(a.codigo!, existe.codigo!); return }
    const v = existe
      ? await datos(api.PUT('/api/v1/atributos-variante/{atributoId}/valores/{valorId}', { params: { path: { atributoId: a.id!, valorId: existe.id! } },
        body: { nombre: existe.nombre!, activo: true } }))
      : await datos(api.POST('/api/v1/atributos-variante/{atributoId}/valores', { params: { path: { atributoId: a.id! } },
        body: { codigo: codigoDe(nombre, valores.map((x) => x.codigo!)), nombre } }))
    alCrear(atributos.map((x) => (x.id === a.id ? { ...x, valores: [...valores.filter((y) => y.id !== v.id), v] } : x)))
    alternarOpcion(a.codigo!, v.codigo!)
  })

  const puestos = ejes.map((e) => atributos.find((a) => a.codigo === e.codigo)!)
  const nombreDe = (i: number, codigo: string) => puestos[i]?.valores?.find((v) => v.codigo === codigo)?.nombre ?? codigo
  const cruce = ejes.length && ejes.every((e) => e.opciones.length) ? todas(ejes) : []
  const nuevasCombos = elegidas(eleccion).filter((c) => !ya.includes(clave(c)))
  return (
    <div className="formulario">
      {!fijos && (
        <div className="campo">¿En qué se diferencian? Hasta tres
          <div className="opciones juntas" role="group" aria-label="Características">
            {atributos.map((a) => (
              <button key={a.id} type="button" aria-pressed={!!eje(a.codigo!)} disabled={!eje(a.codigo!) && ejes.length >= 3} onClick={() => alternarEje(a.codigo!)}>{a.nombre}</button>
            ))}
          </div>
          {ejes.length < 3 && <Agregar etiqueta="Otra, como talla o color" valor={nuevas[''] ?? ''} ocupado={ocupado}
            alCambiar={(v) => setNuevas({ ...nuevas, '': v })} alAgregar={() => void caracteristica()} />}
        </div>
      )}
      {puestos.map((a, i) => (
        <div key={a.id} className="campo">{a.nombre}
          <div className="opciones juntas" role="group" aria-label={a.nombre}>
            {(a.valores ?? []).filter((v) => v.activo || ejes[i]!.opciones.includes(v.codigo!)).map((v) => (
              <button key={v.id} type="button" aria-pressed={ejes[i]!.opciones.includes(v.codigo!)} onClick={() => alternarOpcion(a.codigo!, v.codigo!)}>{v.nombre}</button>
            ))}
          </div>
          <Agregar etiqueta={`Agregar en ${a.nombre}`} valor={nuevas[a.codigo!] ?? ''} ocupado={ocupado}
            alCambiar={(v) => setNuevas({ ...nuevas, [a.codigo!]: v })} alAgregar={() => void opcion(a)} />
        </div>
      ))}
      <p className="error" role="alert">{error}</p>
      {cruce.length > 0 && cruce.length <= 2000 && (
        <div className="campo">
          <span role="status">{nuevasCombos.length === 1 ? 'Se creará 1 combinación.' : `Se crearán ${nuevasCombos.length} combinaciones.`} Quita las que no vendes.</span>
          <div className="opciones juntas combos" role="group" aria-label="Combinaciones">
            {cruce.slice(0, MAXIMO).map((c) => {
              const k = clave(c)
              return <button key={k} type="button" disabled={ya.includes(k)} aria-pressed={!quitadas.includes(k)}
                onClick={() => alCambiar({ ejes, quitadas: quitadas.includes(k) ? quitadas.filter((x) => x !== k) : [...quitadas, k] })}>
                {c.map((o, i) => nombreDe(i, o)).join(', ')}</button>
            })}
          </div>
        </div>
      )}
      {nuevasCombos.length > MAXIMO && <p className="error" role="alert">Son demasiadas a la vez. Crea hasta {MAXIMO} y agrega las demás después.</p>}
    </div>
  )
}
