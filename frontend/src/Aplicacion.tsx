import { useEffect, useState } from 'react'
import { BrowserRouter, Navigate, Route, Routes, useLocation } from 'react-router'
import { gestor } from './api/cliente'
import { mensajeDe } from './api/errores'
import { useSesion } from './api/useSesion'
import { Mensaje } from './base/Mensaje'
import { Marco } from './marco/Marco'
import { ElegirEmpresa } from './modulos/acceso/ElegirEmpresa'
import { Entrar } from './modulos/acceso/Entrar'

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
          <button type="button" className="boton" onClick={() => setEstado('cargando')}>Intentar otra vez</button>
        }>{estado.error}</Mensaje>
      </main>
    )
  }
  return (
    <BrowserRouter>
      <Routes>
        <Route path="/entrar" element={<Entrar />} />
        <Route path="/empresa" element={<ElegirEmpresa />} />
        <Route path="*" element={<Privado />} />
      </Routes>
    </BrowserRouter>
  )
}

function Privado() {
  const sesion = useSesion()
  const { pathname } = useLocation()
  if (!sesion) return <Navigate replace to={pathname === '/' ? '/entrar' : `/entrar?${new URLSearchParams({ volver: pathname })}`} />
  if (!sesion.empresaId) return <Navigate replace to={`/empresa?${new URLSearchParams({ volver: pathname })}`} />
  return <Marco key={`${sesion.personaId}/${sesion.empresaId}`} sesion={sesion} />
}
