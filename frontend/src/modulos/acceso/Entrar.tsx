import { useRef, useState, type FormEvent } from 'react'
import { Link, Navigate, useSearchParams } from 'react-router'
import { gestor } from '../../api/cliente'
import { ErrorApi, mensajeDe } from '../../api/errores'
import { useSesion } from '../../api/useSesion'
import { useTitulo } from '../../base/Mensaje'
import { CampoClave } from './CampoClave'
import { ClaveNueva } from './ClaveNueva'
import { correoValido } from './correo'
import { Portada } from './Portada'
import { destino } from './volver'

const MOTIVOS: Record<string, string> = {
  terminada: 'Tu sesión terminó. Vuelve a entrar para continuar.',
  salida: 'Saliste de ServiApp Plus.',
  clave: 'Contraseña guardada. Inicia sesión con ella.',
}
const FALLOS_PARA_ESPERAR = 5
const TEMPORAL_VENCIDA = 'Tu clave temporal venció. Toca “Olvidé mi contraseña” para recibir un enlace, o pide otro acceso a quien te la entregó.'

type Fallo = { campo?: 'correo' | 'clave'; texto: string }

export function Entrar() {
  useTitulo('Iniciar sesión')
  const sesion = useSesion()
  const [consulta] = useSearchParams()
  const [correo, setCorreo] = useState('')
  const [clave, setClave] = useState('')
  /** Clave temporal con la que entró: vive solo aquí, hasta que cree la suya. */
  const [temporal, setTemporal] = useState<string | null>(null)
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
    if (!correoValido(correo)) return falla({ campo: 'correo', texto: 'Escribe un correo válido' })
    if (!clave) return falla({ campo: 'clave', texto: 'Escribe tu contraseña' })
    setFallo(null)
    setEnviando(true)
    try {
      await gestor.entrar(correo.trim(), clave)
    } catch (error) {
      setEnviando(false)
      const codigo = error instanceof ErrorApi ? error.codigo : ''
      if (codigo === 'CLAVE_POR_CAMBIAR') {
        setTemporal(clave)
        return setClave('')
      }
      if (codigo === 'CLAVE_TEMPORAL_VENCIDA') {
        setClave('')
        return falla({ texto: TEMPORAL_VENCIDA })
      }
      if (!(error instanceof ErrorApi) || (error.estado !== 401 && error.estado !== 400)) {
        return falla({ texto: mensajeDe(error) })
      }
      setClave('')
      falla({
        campo: 'clave',
        texto: 'El correo o la contraseña no son correctos.'
          + (++fallos.current >= FALLOS_PARA_ESPERAR ? ' Tras varios intentos, espera 15 minutos o crea otra contraseña.' : ''),
      })
    }
  }

  const volverAEntrar = (texto?: string) => {
    setTemporal(null)
    setFallo(texto ? { texto } : null)
  }

  async function crear(nueva: string) {
    try {
      await gestor.crearClave(correo.trim(), temporal!, nueva)
    } catch (error) {
      if (!(error instanceof ErrorApi)) throw error
      if (error.codigo === 'CLAVE_TEMPORAL_VENCIDA') return volverAEntrar(TEMPORAL_VENCIDA)
      if (error.estado === 401) {
        return volverAEntrar('Tu clave temporal ya no sirve. Si ya creaste tu contraseña, entra con ella.')
      }
      throw error
    }
  }

  if (temporal) {
    return (
      <Portada key="crear" abiertos={3}>
        <h1 tabIndex={-1}>Crea tu contraseña</h1>
        <p>Entraste con una clave temporal. Desde ahora usarás la que elijas aquí.</p>
        <ClaveNueva boton="Guardar y entrar" correo={correo.trim()} temporal={temporal} alGuardar={crear}>
          <button type="button" className="enlace" onClick={() => volverAEntrar()}>Volver a iniciar sesión</button>
        </ClaveNueva>
      </Portada>
    )
  }

  const pedido = consulta.get('motivo')
  const cual = gestor.sesionVencida() && pedido !== 'clave' ? 'terminada' : pedido ?? ''
  const motivo = Object.hasOwn(MOTIVOS, cual) ? MOTIVOS[cual] : undefined
  const invalido = (campo: Fallo['campo']) =>
    fallo?.campo === campo ? { 'aria-invalid': true, 'aria-describedby': 'error' } : {}

  return (
    <Portada key="entrar" abiertos={2}>
      <h1 tabIndex={-1}>Iniciar sesión</h1>
      {motivo && !fallo && <p className="nota" role="status">
        {motivo}{gestor.cierrePendiente() && ' No pudimos avisar al sistema: se hará al volver a abrir esta página.'}
      </p>}
      <form className="formulario" noValidate ref={formulario} onSubmit={(e) => void enviar(e)}>
        <label className="campo">Correo
          <input type="email" name="correo" autoComplete="username" inputMode="email" maxLength={200} value={correo}
            onChange={(e) => setCorreo(e.target.value)} {...invalido('correo')} />
        </label>
        <CampoClave etiqueta="Contraseña" name="clave" autoComplete="current-password" value={clave}
          onChange={(e) => setClave(e.target.value)} {...invalido('clave')} />
        <p className="error" id="error" role="alert">{fallo?.texto}</p>
        <button className="boton" disabled={enviando}>{enviando ? 'Entrando…' : 'Entrar'}</button>
        <Link className="enlace" to="/recuperar" state={{ correo: correo.trim() }}>Olvidé mi contraseña</Link>
      </form>
    </Portada>
  )
}
