import { useEffect, useRef, useState } from 'react'
import { Link, Route, Routes, useLocation, useSearchParams } from 'react-router'
import { api, datos, gestor } from '../api/cliente'
import { mensajeDe } from '../api/errores'
import type { Sesion } from '../api/sesion'
import { Icono } from '../base/Icono'
import { Logo } from '../base/Logo'
import { Mensaje } from '../base/Mensaje'
import { Paisaje } from '../base/Paisaje'
import { Inicio } from '../modulos/inicio/Inicio'
import { Menu } from './Menu'
import { areasDe, moduloDeRuta, type Area } from './menu'
import { Perfil } from './Perfil'

interface Casa {
  areas: Area[]
  codigos: string[]
  nombre: string
  logo: string | null
  pie: boolean
}

async function cargar(): Promise<Casa> {
  const [modulos, marca] = await Promise.all([
    datos(api.GET('/api/v1/modulos/disponibles')),
    datos(api.GET('/api/v1/marca')),
  ])
  let logo: string | null = null
  if (marca.logo) {
    // Un logo que no carga no impide trabajar: queda el nombre.
    const r = await gestor.pedir(new Request(new URL('/api/v1/marca/logo', location.origin))).catch(() => null)
    if (r?.ok) logo = URL.createObjectURL(await r.blob())
  }
  const codigos = modulos.map((m) => m.codigo ?? '')
  return { areas: areasDe(codigos), codigos, nombre: marca.nombre ?? 'ServiApp Plus', logo, pie: marca.mostrarPie ?? false }
}

/** Todo lo que rodea a los módulos. Se vuelve a crear al cambiar de empresa, así no queda nada de la anterior. */
export function Marco({ sesion }: { sesion: Sesion }) {
  const [casa, setCasa] = useState<Casa | null>(null)
  const [error, setError] = useState('')
  const [intento, setIntento] = useState(0)
  // Si le cambian los permisos mientras trabaja, el menú se actualiza con la sesión renovada.
  const permisos = sesion.permisos.join()

  useEffect(() => {
    let vigente = true
    setError('')
    cargar().then(
      (c) => { if (vigente) setCasa(c); else if (c.logo) URL.revokeObjectURL(c.logo) },
      (e: unknown) => { if (vigente) setError(mensajeDe(e)) },
    )
    return () => { vigente = false }
  }, [permisos, intento])
  const logo = casa?.logo
  useEffect(() => () => { if (logo) URL.revokeObjectURL(logo) }, [logo])

  if (!casa && error) {
    return (
      <main className="centro">
        <Mensaje titulo="No pudimos abrir tu empresa" accion={
          <button type="button" className="boton" onClick={() => setIntento(intento + 1)}>Intentar otra vez</button>
        }>{error}</Mensaje>
      </main>
    )
  }
  return (
    <>
      <Carga lista={casa !== null} />
      {casa && <Armado casa={casa} sesion={sesion} />}
    </>
  )
}

function Armado({ casa, sesion }: { casa: Casa; sesion: Sesion }) {
  const { pathname } = useLocation()
  const contenido = useRef<HTMLElement>(null)
  const primera = useRef(true)
  // Al cambiar de pantalla, el teclado y los lectores de pantalla siguen desde el contenido nuevo.
  useEffect(() => {
    if (primera.current) { primera.current = false; return }
    contenido.current?.focus({ preventScroll: true })
    scrollTo(0, 0)
  }, [pathname])

  return (
    <div className="marco">
      <Paisaje abiertos={6} />
      <div className="charco" />
      <Menu areas={casa.areas} />
      <div className="contenido">
        <header className="arriba">
          <div className="marca">{casa.logo && <img src={casa.logo} alt="" />}{casa.nombre}</div>
          <Perfil sesion={sesion} />
        </header>
        <AvisoCambio nombre={casa.nombre} />
        <main ref={contenido} tabIndex={-1}>
          <Routes>
            <Route index element={<Inicio areas={casa.areas} />} />
            <Route path="*" element={<PantallaModulo codigos={casa.codigos} />} />
          </Routes>
        </main>
        {casa.pie && <footer className="pie tenue"><Logo />Funciona con ServiApp Plus</footer>}
      </div>
    </div>
  )
}

const alInicio = <Link className="boton" to="/">Volver al inicio</Link>

function PantallaModulo({ codigos }: { codigos: string[] }) {
  const { pathname } = useLocation()
  const modulo = moduloDeRuta(pathname.replace(/\/$/, ''))
  if (!modulo) {
    return <Mensaje titulo="Esta página no existe" accion={alInicio}>Revisa la dirección o vuelve al inicio.</Mensaje>
  }
  if (!codigos.includes(modulo.codigo)) {
    return (
      <Mensaje titulo={`No tienes acceso a ${modulo.nombre}`} accion={alInicio}>
        Si lo necesitas para tu trabajo, pídelo a quien administra la empresa.
      </Mensaje>
    )
  }
  return <Mensaje titulo={modulo.nombre} accion={alInicio}>Esta pantalla todavía no está lista.</Mensaje>
}

function AvisoCambio({ nombre }: { nombre: string }) {
  const [consulta, setConsulta] = useSearchParams()
  if (consulta.get('aviso') !== 'cambio') return null
  return (
    <div className="aviso vidrio" role="status">
      <span>Cambiaste de empresa en otra pestaña. Ahora estás en <b>{nombre}</b>.</span>
      <button type="button" className="redondo" aria-label="Cerrar aviso"
        onClick={() => setConsulta({}, { replace: true })}><Icono nombre="cerrar" /></button>
    </div>
  )
}

/** Cubre la pantalla mientras carga y se abre en círculo al terminar. */
function Carga({ lista }: { lista: boolean }) {
  const [puesta, setPuesta] = useState(true)
  useEffect(() => {
    if (!lista) return
    const t = setTimeout(() => setPuesta(false), 1000)
    return () => clearTimeout(t)
  }, [lista])
  if (!puesta) return null
  return (
    <div className={`carga${lista ? ' abre' : ''}`} role="status">
      <div className="velo" />
      <p>{lista ? '' : 'Abriendo tu empresa…'}</p>
    </div>
  )
}
