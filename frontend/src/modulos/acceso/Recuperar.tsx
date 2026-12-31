import { useEffect, useRef, useState, type FormEvent } from 'react'
import { useLocation } from 'react-router'
import { datos, publico } from '../../api/cliente'
import { ErrorApi, mensajeDe } from '../../api/errores'
import { useTitulo } from '../../base/Mensaje'
import { correoValido } from './correo'
import { anotarPedido, otroDesde } from './pedidos'
import { Portada } from './Portada'
import { VolverAEntrar } from './VolverAEntrar'

/** Pide el enlace para crear otra contraseña. Nunca dice si el correo tiene una cuenta. */
export function Recuperar() {
  useTitulo('Recuperar contraseña')
  const { state } = useLocation() as { state: { correo?: string } | null }
  const [correo, setCorreo] = useState(state?.correo ?? '')
  /** Correo para el que ya se pidió: se muestra el aviso. */
  const [enviado, setEnviado] = useState<string | null>(null)
  const [otraVez, setOtraVez] = useState(false)
  const [enviando, setEnviando] = useState(false)
  const [fallo, setFallo] = useState<{ delCorreo: boolean; texto: string } | null>(null)
  const campo = useRef<HTMLInputElement>(null)
  const faltan = useFaltan(enviado ? otroDesde(enviado) : 0)

  const falla = (delCorreo: boolean, texto: string) => {
    setFallo({ delCorreo, texto })
    if (delCorreo) campo.current?.focus()
  }

  async function pedir(a: string, repetido: boolean) {
    setFallo(null)
    setOtraVez(false)
    setEnviando(true)
    try {
      await datos(publico.POST('/api/v1/auth/recuperacion', { body: { correo: a } }))
      anotarPedido(a)
      setEnviado(a)
      setOtraVez(repetido)
    } catch (e) {
      if (e instanceof ErrorApi && e.estado === 400) falla(true, 'Escribe un correo válido')
      else if (e instanceof ErrorApi && e.codigo === 'CORREO_NO_CONFIGURADO') {
        falla(false, 'Por ahora no podemos enviar enlaces. Escribe a ServiApp Plus para que te ayuden a entrar.')
      } else falla(false, mensajeDe(e))
    } finally {
      setEnviando(false)
    }
  }

  function enviar(e: FormEvent) {
    e.preventDefault()
    if (enviando) return
    if (!correoValido(correo)) return falla(true, 'Escribe un correo válido')
    // Recién se pidió para ese correo: el enlace ya va en camino.
    if (Date.now() < otroDesde(correo)) return setEnviado(correo.trim())
    void pedir(correo.trim(), false)
  }

  const error = <p className="error" id="error" role="alert">{fallo?.texto}</p>
  if (enviado) {
    return (
      <Portada key="enviado" lado={1} abiertos={2}>
        <svg className="sobre" viewBox="0 0 92 70" aria-hidden="true">
          <rect width="92" height="70" rx="15" /><path d="M14 18l28 23a6 6 0 0 0 8 0l28-23" />
        </svg>
        <h1 tabIndex={-1}>Revisa tu correo</h1>
        <p>
          Si <b className="correo">{enviado}</b> tiene una cuenta, recibirá un enlace en unos minutos. Vence en 1 hora.
          Mira también en correo no deseado.
        </p>
        <div className="formulario">
          <p className="nota" role="status" hidden={!otraVez}>{otraVez && 'Pedimos otro enlace. Usa el último que te llegue.'}</p>
          {error}
          <button type="button" className="linea" disabled={enviando || faltan > 0} onClick={() => void pedir(enviado, true)}>
            {enviando ? 'Enviando…' : faltan > 0 ? `Enviar otra vez en ${faltan} s` : 'Enviar otra vez'}
          </button>
          <button type="button" className="enlace" disabled={enviando}
            onClick={() => { setFallo(null); setOtraVez(false); setEnviado(null) }}>Usar otro correo</button>
          <VolverAEntrar />
        </div>
      </Portada>
    )
  }
  return (
    <Portada key="pedir" lado={1} abiertos={1}>
      <h1 tabIndex={-1}>Recupera tu contraseña</h1>
      <p>Te enviaremos un enlace para crear otra. Vence en 1 hora.</p>
      <form className="formulario" noValidate onSubmit={enviar}>
        <label className="campo">Correo
          <input ref={campo} type="email" name="correo" autoComplete="username" inputMode="email" maxLength={200}
            value={correo} readOnly={enviando} onChange={(e) => setCorreo(e.target.value)}
            {...(fallo?.delCorreo ? { 'aria-invalid': true, 'aria-describedby': 'error' } : {})} />
        </label>
        {error}
        <button className="boton" disabled={enviando}>{enviando ? 'Enviando…' : 'Enviar enlace'}</button>
        <VolverAEntrar />
      </form>
    </Portada>
  )
}

/** Segundos que faltan hasta ese momento. */
function useFaltan(hasta: number): number {
  const [ahora, setAhora] = useState(Date.now)
  useEffect(() => {
    setAhora(Date.now())
    if (hasta <= Date.now()) return
    const reloj = setInterval(() => {
      setAhora(Date.now())
      if (Date.now() >= hasta) clearInterval(reloj)
    }, 500)
    return () => clearInterval(reloj)
  }, [hasta])
  return Math.max(0, Math.ceil((hasta - ahora) / 1000))
}
