import { useRef, useState, type FormEvent } from 'react'
import { Navigate, useSearchParams } from 'react-router'
import { gestor } from '../../api/cliente'
import { ErrorApi, mensajeDe } from '../../api/errores'
import { useSesion } from '../../api/useSesion'
import { useTitulo } from '../../base/Mensaje'
import { Portada } from './Portada'
import { destino } from './volver'

const MOTIVOS: Record<string, string> = {
  terminada: 'Tu sesión terminó. Vuelve a entrar para continuar.',
  salida: 'Saliste de ServiApp Plus.',
}
const FALLOS_PARA_ESPERAR = 5

type Fallo = { campo?: 'correo' | 'clave'; texto: string }

export function Entrar() {
  useTitulo('Iniciar sesión')
  const sesion = useSesion()
  const [consulta] = useSearchParams()
  const [correo, setCorreo] = useState('')
  const [clave, setClave] = useState('')
  const [visible, setVisible] = useState(false)
  const [enviando, setEnviando] = useState(false)
  const [fallo, setFallo] = useState<Fallo | null>(null)
  const fallos = useRef(0)
  const formulario = useRef<HTMLFormElement>(null)

  if (sesion) {
    const a = destino(consulta.get('volver'))
    return <Navigate replace to={sesion.empresaId ? a : `/empresa?${new URLSearchParams({ volver: a })}`} />
  }

  const falla = (f: Fallo) => {
    setFallo(f)
    if (f.campo) formulario.current?.querySelector<HTMLInputElement>(`[name=${f.campo}]`)?.focus()
  }

  async function enviar(e: FormEvent) {
    e.preventDefault()
    if (enviando) return
    if (!/^\S+@\S+\.\S+$/.test(correo.trim())) return falla({ campo: 'correo', texto: 'Escribe un correo válido' })
    if (!clave) return falla({ campo: 'clave', texto: 'Escribe tu contraseña' })
    setFallo(null)
    setEnviando(true)
    try {
      await gestor.entrar(correo.trim(), clave)
    } catch (error) {
      setEnviando(false)
      if (!(error instanceof ErrorApi) || (error.estado !== 401 && error.estado !== 400)) {
        return falla({ texto: mensajeDe(error) })
      }
      setClave('')
      falla({
        campo: 'clave',
        texto: 'El correo o la contraseña no son correctos.'
          + (++fallos.current >= FALLOS_PARA_ESPERAR ? ' Tras varios intentos, espera 15 minutos antes de probar otra vez.' : ''),
      })
    }
  }

  const motivo = MOTIVOS[gestor.sesionVencida() ? 'terminada' : consulta.get('motivo') ?? '']
  const invalido = (campo: Fallo['campo']) =>
    fallo?.campo === campo ? { 'aria-invalid': true, 'aria-describedby': 'error' } : {}

  return (
    <Portada abiertos={2}>
      <h1>Iniciar sesión</h1>
      {motivo && !fallo && <p className="nota" role="status">
        {motivo}{gestor.cierrePendiente() && ' No pudimos avisar al sistema: se hará al volver a abrir esta página.'}
      </p>}
      <form className="formulario" noValidate ref={formulario} onSubmit={(e) => void enviar(e)}>
        <label className="campo">Correo
          <input type="email" name="correo" autoComplete="username" inputMode="email" maxLength={200} value={correo}
            onChange={(e) => setCorreo(e.target.value)} {...invalido('correo')} />
        </label>
        <div className="campo">
          <label htmlFor="clave">Contraseña</label>
          <span className="clave">
            <input id="clave" name="clave" type={visible ? 'text' : 'password'} autoComplete="current-password"
              value={clave} onChange={(e) => setClave(e.target.value)} {...invalido('clave')} />
            <button type="button" aria-label={visible ? 'Ocultar la contraseña' : 'Mostrar la contraseña'}
              onClick={() => setVisible(!visible)}>{visible ? 'Ocultar' : 'Ver'}</button>
          </span>
        </div>
        <p className="error" id="error" role="alert">{fallo?.texto}</p>
        <button className="boton" disabled={enviando}>{enviando ? 'Entrando…' : 'Entrar'}</button>
      </form>
    </Portada>
  )
}
