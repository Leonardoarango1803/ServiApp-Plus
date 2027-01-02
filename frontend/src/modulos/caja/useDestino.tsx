import { useState } from 'react'
import { Link } from 'react-router'
import { Fallo } from '../../base/Piezas'
import { useCarga } from '../../base/useCarga'
import { useTrabajo } from '../../marco/trabajo'
import { pedirCajas } from './caja'
import { destino, type Destino } from './destino'

/** De qué caja sale o a cuál entra el efectivo de esta persona. Solo pregunta si `hace` falta. */
export function useDestino(hace: boolean) {
  const { sesion, sede, puede, codigos } = useTrabajo()
  const [elegida, setElegida] = useState<string | null>(null)
  const ver = codigos.includes('CAJA') && puede('CAJA:VER')
  const { datos, error, otra } = useCarga(`${sede.id}|${hace && ver}`, async () => ({ cajas: hace && ver ? await pedirCajas(sede.id) : null }))
  const donde: Destino | null = !hace || !ver ? { tipo: 'caja' } : datos?.cajas ? destino(datos.cajas, sesion.personaId, elegida) : null
  return { donde, error, otra, elegir: setElegida,
    cajaId: hace && donde?.tipo === 'caja' ? donde.cajaId : undefined,
    listo: !!donde && donde.tipo !== 'elegir' && donde.tipo !== 'ninguna' }
}

/** Lo que falta resolver sobre la caja, o nada. */
export function DeQueCaja({ caja, pregunta, falta }: { caja: ReturnType<typeof useDestino>; pregunta: string; falta: string }) {
  const { puede } = useTrabajo()
  const { donde, error } = caja
  if (error) return <Fallo error={error} otra={() => void caja.otra()} />
  if (donde?.tipo === 'ninguna') {
    return <p className="nota">{falta} {puede('CAJA:OPERAR') && <Link className="enlace" to="/caja">Abrir una caja</Link>}</p>
  }
  if (donde?.tipo !== 'elegir') return null
  return (
    <div className="opciones juntas" role="group" aria-label={pregunta}><p>{pregunta}</p>
      {donde.cajas.map((c) => <button key={c.id} type="button" onClick={() => caja.elegir(c.id!)}>{c.nombre}</button>)}</div>
  )
}
