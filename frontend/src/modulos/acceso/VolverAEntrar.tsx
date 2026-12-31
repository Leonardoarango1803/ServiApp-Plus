import { useState } from 'react'
import { Link } from 'react-router'
import { gestor } from '../../api/cliente'
import { useHaySesion, useSesion } from '../../api/useSesion'
import { olvidarEnlace } from './enlace'

/**
 * Regreso a la entrada desde las páginas de contraseña e invitación. Si en el navegador hay una sesión, que puede ser de otra
 * persona, volver a la entrada llevaría a su cuenta: se elige entre cerrarla y seguir en ella.
 */
export function VolverAEntrar({ principal }: { principal?: boolean }) {
  const hay = useHaySesion()
  const sesion = useSesion()
  const [cerrando, setCerrando] = useState(false)
  if (!hay && !cerrando) {
    return (
      <Link className={principal ? 'boton' : 'enlace'} to="/entrar" onClick={olvidarEnlace}>
        {principal ? 'Iniciar sesión' : 'Volver a iniciar sesión'}
      </Link>
    )
  }
  const cerrar = () => {
    setCerrando(true)
    olvidarEnlace()
    void gestor.salir()
  }
  return (
    <>
      <button type="button" className={principal ? 'boton' : 'linea'} disabled={cerrando} onClick={cerrar}>Cerrar la sesión abierta y entrar</button>
      {/* Recarga la página: la sesión pudo cambiar en otra pestaña. */}
      <a className="enlace correo" href="/">Seguir con la sesión {sesion ? `de ${sesion.correo}` : 'abierta'}</a>
    </>
  )
}
