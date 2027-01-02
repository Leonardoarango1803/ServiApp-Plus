import { useRef, useState } from 'react'
import { ErrorApi, mensajeDe } from '../api/errores'
import { useTrabajo } from '../marco/trabajo'
import { claveNueva, parecePendiente, PREFIJO_DINERO, repetir, seSabeQueNo, type Intento } from './envio'

interface Guardado { intento: Intento; que: string }

const dudoso = (e: unknown) => !(e instanceof ErrorApi) || parecePendiente(e.estado, e.codigo)

function leer(llave: string): Guardado | null {
  try {
    const g = JSON.parse(sessionStorage.getItem(llave) ?? '') as Guardado
    return g.intento?.clave ? g : null
  } catch {
    return null
  }
}

/**
 * Una operación que mueve dinero una sola vez. El envío queda guardado en la pestaña antes de salir; si no llega la
 * respuesta, no se puede empezar otra del mismo tipo hasta comprobar esa.
 */
export function useUnico<R>(tipo: string, enviar: (i: Intento) => Promise<R>, alTerminar: (r: R) => void, alRechazo?: (e: ErrorApi) => void) {
  const { sesion, sede } = useTrabajo()
  const llave = `${PREFIJO_DINERO}${sesion.personaId}/${sesion.empresaId}/${sede.id}/${tipo}`
  const [pendiente, setPendiente] = useState(() => leer(llave))
  const [ocupado, setOcupado] = useState(false)
  const [error, setError] = useState('')
  const [respondidas, setRespondidas] = useState(0)
  const enCurso = useRef(false)

  async function registrar(g: Guardado, comprobando: boolean) {
    if (enCurso.current) return
    enCurso.current = true
    setOcupado(true)
    setError('')
    const olvidar = () => { sessionStorage.removeItem(llave); setPendiente(null); setRespondidas(0) }
    try {
      const r = await (comprobando ? repetir(() => enviar(g.intento), dudoso) : enviar(g.intento))
      olvidar()
      alTerminar(r)
    } catch (e) {
      if (e instanceof ErrorApi && (comprobando ? !dudoso(e) : seSabeQueNo(e.estado, e.codigo))) {
        olvidar()
        setError(`${comprobando ? 'No se registró. ' : ''}${mensajeDe(e)}`)
        alRechazo?.(e)
      } else {
        setPendiente(g)
        if (comprobando) setError(mensajeDe(e))
        if (comprobando && e instanceof ErrorApi && e.estado >= 400) setRespondidas((n) => n + 1)
      }
    } finally {
      enCurso.current = false
      setOcupado(false)
    }
  }
  return {
    ocupado, error, ponerError: setError,
    /** `que` describe la operación, para reconocerla si queda sin respuesta. */
    mandar: (cuerpo: unknown, que: string) => {
      if (enCurso.current || leer(llave)) return
      const g = { intento: { clave: claveNueva(), cuerpo }, que }
      sessionStorage.setItem(llave, JSON.stringify(g))
      void registrar(g, false)
    },
    /** Lo que se muestra en lugar del formulario mientras no se sepa. */
    duda: pendiente && {
      que: pendiente.que, ocupado, error, respondidas,
      comprobar: () => void registrar(pendiente, true),
      descartar: () => { sessionStorage.removeItem(llave); setPendiente(null); setRespondidas(0); setError('') },
    },
  }
}
type Duda = NonNullable<ReturnType<typeof useUnico>['duda']>

export function EnDuda({ duda, donde }: { duda: Duda; donde: string }) {
  const [descartando, setDescartando] = useState(false)
  return (
    <div className="cobro">
      <h2>No sabemos si se registró</h2>
      <p>{duda.que}. No llegó la respuesta. Compruébalo antes de seguir: no se registrará dos veces.</p>
      <p className="error" role="alert">{duda.error}</p>
      <div className="total">
        <button type="button" className="boton" disabled={duda.ocupado} onClick={duda.comprobar}>{duda.ocupado ? 'Comprobando…' : 'Comprobar'}</button>
        {duda.respondidas >= 3 && (
          <>
            <p className="tenue chico">Si sigue fallando, mira en {donde} si aparece y luego empieza otra vez.</p>
            <button type="button" className="linea" disabled={duda.ocupado} onClick={() => (descartando ? duda.descartar() : setDescartando(true))}>
              {descartando ? 'Ya lo revisé, descartar' : 'Descartar'}</button>
          </>
        )}
      </div>
    </div>
  )
}
