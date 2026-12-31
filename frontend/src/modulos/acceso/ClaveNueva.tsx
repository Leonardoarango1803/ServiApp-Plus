import { useRef, useState, type FormEvent, type ReactNode } from 'react'
import { ErrorApi, mensajeDe } from '../../api/errores'
import { CampoClave } from './CampoClave'
import { revisarClave, type FalloClave } from './clave'

const SI_SE_CORTA = 'No pudimos confirmar si se guardó. Revisa tu internet y prueba primero a entrar con la contraseña nueva.'

/** Formulario para elegir la contraseña. `alGuardar` lanza el error si no se pudo. */
export function ClaveNueva({ boton, etiqueta = 'Contraseña nueva', correo, temporal, alGuardar, siSeCorta, children }: {
  boton: string
  etiqueta?: string
  /** Para que el navegador ofrezca guardar la contraseña con su correo. */
  correo?: string
  temporal?: string
  alGuardar: (clave: string) => Promise<void>
  /** Qué hacer cuando no se sabe si el sistema llegó a guardarla. */
  siSeCorta?: string
  children?: ReactNode
}) {
  const [nueva, setNueva] = useState('')
  const [repetida, setRepetida] = useState('')
  const [enviando, setEnviando] = useState(false)
  const [fallo, setFallo] = useState<FalloClave | null>(null)
  const formulario = useRef<HTMLFormElement>(null)

  const falla = (f: FalloClave) => {
    setFallo(f)
    if (f.campo) formulario.current?.querySelector<HTMLInputElement>(`[name=${f.campo}]`)?.focus()
  }

  async function enviar(e: FormEvent) {
    e.preventDefault()
    if (enviando) return
    const invalida = revisarClave(nueva, repetida, temporal)
    if (invalida) return falla(invalida)
    setFallo(null)
    setEnviando(true)
    try {
      await alGuardar(nueva)
    } catch (error) {
      setEnviando(false)
      if (error instanceof ErrorApi && error.estado === 400) return falla({ campo: 'nueva', texto: error.message })
      // Sin respuesta no se sabe si el sistema llegó a guardarla.
      if (error instanceof ErrorApi && error.estado === 0) {
        return falla({ texto: siSeCorta ?? SI_SE_CORTA })
      }
      if (error instanceof ErrorApi && error.estado >= 500 && !siSeCorta) {
        return falla({ texto: `${error.message} Antes de repetir, prueba a entrar con la contraseña nueva: pudo quedar guardada.` })
      }
      falla({ texto: mensajeDe(error) })
    }
  }

  const invalido = (campo: FalloClave['campo']) =>
    fallo?.campo === campo ? { 'aria-invalid': true, 'aria-describedby': 'error' } : {}

  return (
    <form className="formulario" noValidate ref={formulario} onSubmit={(e) => void enviar(e)}>
      {correo && <input type="email" name="correo" autoComplete="username" value={correo} readOnly hidden />}
      <CampoClave etiqueta={etiqueta} ayuda="8 caracteres o más." name="nueva" autoComplete="new-password"
        value={nueva} onChange={(e) => setNueva(e.target.value)} {...invalido('nueva')} />
      <CampoClave etiqueta="Repite la contraseña" name="repetida" autoComplete="new-password"
        value={repetida} onChange={(e) => setRepetida(e.target.value)} {...invalido('repetida')} />
      <p className="error" id="error" role="alert">{fallo?.texto}</p>
      <button className="boton" disabled={enviando}>{enviando ? 'Guardando…' : boton}</button>
      {children}
    </form>
  )
}
