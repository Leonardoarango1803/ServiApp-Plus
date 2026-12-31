import { lazy, Suspense, useEffect, useState } from 'react'
import { BrowserRouter, Navigate, Route, Routes, useLocation } from 'react-router'
import { gestor } from './api/cliente'
import { mensajeDe } from './api/errores'
import { enGestion } from './api/gestion'
import { useSesion } from './api/useSesion'
import { Barrera } from './base/Barrera'
import { Mensaje } from './base/Mensaje'
import { Marco } from './marco/Marco'
import { ElegirEmpresa } from './modulos/acceso/ElegirEmpresa'
import { Contrasena } from './modulos/acceso/Contrasena'
import { Entrar } from './modulos/acceso/Entrar'
import { Invitacion } from './modulos/acceso/Invitacion'
import { Escenario } from './modulos/acceso/Portada'
import { Recuperar } from './modulos/acceso/Recuperar'

/** Se carga aparte: quien no es del equipo nunca la descarga. */
const Gestion = lazy(() => import('./modulos/gestion/Gestion'))

/** Se pide una sola vez por página: cada renovación gasta la cookie anterior. */
let recuperacion: Promise<boolean> | null = null

export function Aplicacion() {
  const [estado, setEstado] = useState<'cargando' | 'lista' | { error: string }>('cargando')
  useEffect(() => {
    if (estado !== 'cargando') return
    recuperacion ??= gestor.recuperar()
    recuperacion.then(
      () => setEstado('lista'),
      (e: unknown) => { recuperacion = null; setEstado({ error: mensajeDe(e) }) },
    )
  }, [estado])

  if (estado === 'cargando') return <main className="centro" role="status" aria-label="Cargando" />
  if (estado !== 'lista') {
    return (
      <main className="centro">
        <Mensaje titulo="No pudimos abrir la aplicación" accion={
          <div className="acciones">
            <button type="button" className="boton" onClick={() => setEstado('cargando')}>Intentar otra vez</button>
            {/* Si lo que falla es la empresa elegida, al entrar de nuevo se puede ir a otra. */}
            <button type="button" className="linea" onClick={() => void gestor.salir()}>Salir</button>
          </div>
        }>{estado.error}</Mensaje>
      </main>
    )
  }
  return (
    <BrowserRouter>
      <Routes>
        <Route element={<Escenario />}>
          <Route path="/entrar" element={<Entrar />} />
          <Route path="/empresa" element={<ElegirEmpresa />} />
          <Route path="/recuperar" element={<Recuperar />} />
          <Route path="/contrasena" element={<Contrasena />} />
          <Route path="/invitacion" element={<Invitacion />} />
        </Route>
        <Route path="*" element={<Privado />} />
      </Routes>
    </BrowserRouter>
  )
}

function Privado() {
  const sesion = useSesion()
  const { pathname } = useLocation()
  if (!sesion) return <Navigate replace to={pathname === '/' ? '/entrar' : `/entrar?${new URLSearchParams({ volver: pathname })}`} />
  if (sesion.equipo && enGestion(pathname)) {
    return (
      // Si no se puede descargar, se cae solo esta pantalla: retroceder devuelve a la empresa.
      <Barrera>
        <Suspense fallback={<main className="centro" role="status" aria-label="Cargando" />}>
          <Gestion key={sesion.personaId} sesion={sesion} rol={sesion.equipo} />
        </Suspense>
      </Barrera>
    )
  }
  if (!sesion.empresaId) return <Navigate replace to={`/empresa?${new URLSearchParams({ volver: pathname })}`} />
  return <Marco key={`${sesion.personaId}/${sesion.empresaId}`} sesion={sesion} />
}
