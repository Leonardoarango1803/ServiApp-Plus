import { Link, useLocation } from 'react-router'
import { GESTION, type RolEquipo } from '../../api/gestion'
import type { Sesion } from '../../api/sesion'
import { Logo } from '../../base/Logo'
import { Mensaje, useTitulo } from '../../base/Mensaje'
import { momentoActual, SALUDO } from '../../base/tema'
import { Bastidor } from '../../marco/Bastidor'
import { Fichas } from '../../marco/Fichas'
import { seccionDeRuta, seccionesDe } from './secciones'

const alInicio = <Link className="boton" to={GESTION}>Volver a Hoy</Link>

export default function Gestion({ sesion, rol }: { sesion: Sesion; rol: RolEquipo }) {
  const ruta = useLocation().pathname.replace(/\/$/, '')
  return (
    <Bastidor areas={seccionesDe(rol)} inicio={{ nombre: 'Hoy', ruta: GESTION }} todo="Todas las secciones"
      sesion={sesion} marca={<><Logo />Gestión de empresas</>}>
      {ruta === GESTION ? <Hoy rol={rol} /> : <Seccion ruta={ruta} rol={rol} />}
    </Bastidor>
  )
}

function Hoy({ rol }: { rol: RolEquipo }) {
  useTitulo('Gestión de empresas')
  return (
    <>
      <section className="saludo">
        <h1>{SALUDO[momentoActual()]}</h1>
        <p>¿Qué quieres hacer hoy?</p>
      </section>
      <section className="panel vidrio" aria-labelledby="t-secciones">
        <h2 id="t-secciones">Secciones</h2>
        <Fichas areas={seccionesDe(rol)} />
      </section>
    </>
  )
}

function Seccion({ ruta, rol }: { ruta: string; rol: RolEquipo }) {
  const seccion = seccionDeRuta(ruta, rol)
  if (!seccion) {
    return <Mensaje titulo="Esta página no existe" accion={alInicio}>Revisa la dirección o vuelve a Hoy.</Mensaje>
  }
  if (!seccion.puede) {
    return (
      <Mensaje titulo={`No tienes acceso a ${seccion.nombre}`} accion={alInicio}>
        Tu rol en el equipo no usa esta sección. Si la necesitas, pídela a un administrador.
      </Mensaje>
    )
  }
  return <Mensaje titulo={seccion.nombre} accion={alInicio}>Esta pantalla todavía no está lista.</Mensaje>
}
