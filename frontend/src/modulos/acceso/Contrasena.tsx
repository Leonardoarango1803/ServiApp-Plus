import { useEffect, useRef, useState } from 'react'
import { Link, useNavigate } from 'react-router'
import { datos, gestor, publico } from '../../api/cliente'
import { ErrorApi } from '../../api/errores'
import { useHaySesion, useSesion } from '../../api/useSesion'
import { useTitulo } from '../../base/Mensaje'
import { ClaveNueva } from './ClaveNueva'
import { olvidarEnlace, tomarEnlace, tokenDelEnlace } from './enlace'
import { Portada } from './Portada'
import { VolverAEntrar } from './VolverAEntrar'

/** Página del enlace del correo. Sirve igual para el primer acceso y para una recuperación. */
export function Contrasena() {
  useTitulo('Crear contraseña')
  const sesion = useSesion()
  const haySesion = useHaySesion()
  const navegar = useNavigate()
  const [token, setToken] = useState(tokenDelEnlace)
  const [caducado, setCaducado] = useState(false)
  /** Un envío anterior quedó sin respuesta segura: la contraseña pudo guardarse. */
  const dudoso = useRef(false)

  // Abrir otro enlace en esta misma pestaña solo cambia lo que va tras `#` y no recarga la página.
  useEffect(() => {
    const otro = () => {
      if (!tomarEnlace()) return
      setToken(tokenDelEnlace())
      setCaducado(false)
      dudoso.current = false
    }
    addEventListener('hashchange', otro)
    return () => removeEventListener('hashchange', otro)
  }, [])

  async function guardar(clave: string) {
    try {
      await datos(publico.POST('/api/v1/auth/contrasena', { body: { token: token!, clave } }))
    } catch (e) {
      if (e instanceof ErrorApi && (e.estado === 0 || e.estado >= 500)) dudoso.current = true
      if (!(e instanceof ErrorApi) || e.codigo !== 'ENLACE_NO_VIGENTE') throw e
      olvidarEnlace()
      return setCaducado(true)
    }
    olvidarEnlace()
    // La sesión abierta puede ser de otra persona: se cierra para que nadie siga trabajando en ella.
    if (gestor.haySesion()) return gestor.salir('clave')
    await navegar('/entrar?motivo=clave', { replace: true })
  }

  if (caducado || !token) {
    const guardada = caducado && dudoso.current
    return (
      <Portada key="sin" lado={1} abiertos={0}>
        <h1 tabIndex={-1}>{guardada ? 'Prueba a entrar' : caducado ? 'Este enlace ya no sirve' : 'Abre otra vez tu enlace'}</h1>
        <p>{guardada
          ? 'Es posible que tu contraseña nueva ya esté guardada. Entra con ella y, si no funciona, pide otro enlace.'
          : caducado ? 'Venció o ya se usó. Pide otro para continuar.'
          : 'Vuelve a tu correo y ábrelo desde ahí. Si no lo encuentras, pide otro.'}</p>
        <div className="formulario">
          <Link className="boton" to="/recuperar">Pedir otro enlace</Link>
          <VolverAEntrar />
        </div>
      </Portada>
    )
  }
  return (
    <Portada key={token} lado={1} abiertos={3}>
      <h1 tabIndex={-1}>Crea tu contraseña</h1>
      <p>Con ella y tu correo entrarás a ServiApp Plus. Al guardarla se cerrarán las sesiones abiertas de tu cuenta.</p>
      {haySesion && <p className="nota correo" role="status">
        En este navegador está abierta {sesion ? `la sesión de ${sesion.correo}` : 'otra sesión'}. Se cerrará al guardar.
      </p>}
      <ClaveNueva boton="Guardar contraseña" alGuardar={guardar}><VolverAEntrar /></ClaveNueva>
    </Portada>
  )
}
