import { lazy, Suspense, useEffect, useState, type ReactNode } from 'react'
import { Link, Route, Routes, useLocation, useSearchParams } from 'react-router'
import { api, datos, gestor } from '../api/cliente'
import { mensajeDe } from '../api/errores'
import type { Sesion } from '../api/sesion'
import { Barrera } from '../base/Barrera'
import { Icono } from '../base/Icono'
import { Logo } from '../base/Logo'
import { Mensaje } from '../base/Mensaje'
import { Inicio } from '../modulos/inicio/Inicio'
import { borrarMedias } from '../base/envio'
import { Bastidor } from './Bastidor'
import { areasDe, moduloDeRuta, type Area } from './menu'
import { sedeInicial, recordarSede, type Sede } from './sede'
import { SelectorSede } from './SelectorSede'
import { Trabajo } from './trabajo'

const Ventas = lazy(() => import('../modulos/ventas/Ventas'))
const Caja = lazy(() => import('../modulos/caja/Caja'))
const Productos = lazy(() => import('../modulos/productos/Productos'))

interface Casa {
  areas: Area[]
  codigos: string[]
  nombre: string
  logo: string | null
  pie: boolean
  sedes: Sede[]
}

async function cargar(): Promise<Casa> {
  const [modulos, marca, sedes] = await Promise.all([
    datos(api.GET('/api/v1/modulos/disponibles')),
    datos(api.GET('/api/v1/marca')),
    datos(api.GET('/api/v1/sedes')),
  ])
  let logo: string | null = null
  if (marca.logo) {
    // Un logo que no carga no impide trabajar: queda el nombre.
    const r = await gestor.pedir(new Request(new URL('/api/v1/marca/logo', location.origin))).catch(() => null)
    if (r?.ok) logo = URL.createObjectURL(await r.blob())
  }
  const codigos = modulos.map((m) => m.codigo ?? '')
  return { areas: areasDe(codigos), codigos, nombre: marca.nombre ?? 'ServiApp Plus', logo, pie: marca.mostrarPie ?? false,
    sedes: sedes.map((s) => ({ id: s.id!, nombre: s.nombre ?? '', porDefecto: s.porDefecto ?? false })) }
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
  useEffect(() => borrarMedias(sessionStorage, sesion.personaId), [sesion.personaId])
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
  const empresaId = sesion.empresaId!
  const [sede, setSede] = useState(() => sedeInicial(casa.sedes, localStorage, sesion.personaId, empresaId))
  const cambiar = (s: Sede) => { recordarSede(localStorage, sesion.personaId, empresaId, s.id); setSede(s) }
  const pantalla = (codigo: string, hijo: ReactNode) => (casa.codigos.includes(codigo) && sede
    ? <Barrera><Suspense fallback={<p role="status" className="tenue espera">Abriendo…</p>}>
        <Trabajo value={{ sesion, sede, codigos: casa.codigos, puede: (p) => sesion.permisos.includes(p) }}>
          {/* Al cambiar de sede se empieza de nuevo: no queda nada de la anterior. */}
          <div key={sede.id}>{hijo}</div>
        </Trabajo></Suspense></Barrera>
    : <PantallaModulo codigos={casa.codigos} />)
  return (
    <Bastidor areas={casa.areas} inicio={{ nombre: 'Inicio', ruta: '/' }} todo="Todos tus módulos" sesion={sesion}
      marca={<>{casa.logo && <img src={casa.logo} alt="" />}{casa.nombre}</>}
      sede={sede && casa.sedes.length > 1 && <SelectorSede sesion={sesion} sedes={casa.sedes} sede={sede} alCambiar={cambiar} />}
      aviso={<AvisoCambio nombre={casa.nombre} />}
      pie={casa.pie && <footer className="pie tenue"><Logo />Funciona con ServiApp Plus</footer>}>
      <Routes>
        <Route index element={<Inicio areas={casa.areas} />} />
        <Route path="/ventas/*" element={pantalla('VENTAS', <Ventas />)} />
        <Route path="/caja/*" element={pantalla('CAJA', <Caja />)} />
        <Route path="/inventario/*" element={pantalla('INVENTARIO', <Productos />)} />
        <Route path="*" element={<PantallaModulo codigos={casa.codigos} />} />
      </Routes>
    </Bastidor>
  )
}

const alInicio = <Link className="boton" to="/">Volver al inicio</Link>

function PantallaModulo({ codigos }: { codigos: string[] }) {
  const { pathname } = useLocation()
  const modulo = moduloDeRuta(/^\/(ventas|caja|inventario)\b/.exec(pathname)?.[0] ?? pathname.replace(/\/$/, ''))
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
