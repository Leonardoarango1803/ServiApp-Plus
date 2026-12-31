import { useEffect, useRef, useState } from 'react'
import { Navigate, useNavigate, useSearchParams } from 'react-router'
import { gestor } from '../../api/cliente'
import { mensajeDe } from '../../api/errores'
import { GESTION } from '../../api/gestion'
import { useSesion } from '../../api/useSesion'
import { useTitulo } from '../../base/Mensaje'
import { ListaEmpresas } from './ListaEmpresas'
import { Portada } from './Portada'
import { destino, directoAGestion } from './volver'

export function ElegirEmpresa() {
  useTitulo('Elegir empresa')
  const navegar = useNavigate()
  const sesion = useSesion()
  const [consulta] = useSearchParams()
  const [ocupado, setOcupado] = useState(false)
  const [error, setError] = useState('')
  const intentada = useRef(false)
  const volver = destino(consulta.get('volver'))
  const empresas = sesion?.empresas ?? []
  const unica = !sesion?.equipo && empresas.length === 1 && empresas[0]!.seleccionable ? empresas[0]!.id : null

  async function elegir(id: string) {
    setOcupado(true)
    setError('')
    try {
      await gestor.elegirEmpresa(id)
    } catch (e) {
      setError(mensajeDe(e))
      setOcupado(false)
    }
  }

  // Quien tiene una sola empresa no elige: entra directo. Si falla, la lista le deja intentar otra vez.
  useEffect(() => {
    if (unica && !sesion?.empresaId && !intentada.current) {
      intentada.current = true
      void elegir(unica)
    }
  }, [unica, sesion?.empresaId])

  if (!sesion) return <Navigate replace to={`/entrar?${new URLSearchParams({ volver })}`} />
  if (sesion.empresaId) return <Navigate replace to={volver} />
  const directo = directoAGestion(sesion, volver)
  if (directo) return <Navigate replace to={directo} />

  const salir = <button type="button" className="enlace" onClick={() => void gestor.salir()}>Salir</button>
  if (!empresas.length) {
    return (
      <Portada abiertos={1}>
        <h1 tabIndex={-1}>Todavía no puedes entrar a una empresa</h1>
        <p>Si tu tienda es nueva, la estamos preparando: tarda unos minutos. Si trabajas en una tienda, pide a quien la administra que te dé acceso.</p>
        <div className="formulario">
          {/* Al recargar, la sesión se renueva y trae la lista actual. */}
          <button type="button" className="boton" onClick={() => location.reload()}>Ver si ya está lista</button>
          {salir}
        </div>
      </Portada>
    )
  }
  if (unica && !error) {
    return <Portada abiertos={6}><h1 tabIndex={-1}>Entrando…</h1><p role="status">Abrimos {empresas[0]!.razonSocial}.</p></Portada>
  }
  return (
    <Portada abiertos={4}>
      <h1 tabIndex={-1}>{sesion.equipo ? '¿A dónde quieres entrar?' : 'Elige tu empresa'}</h1>
      <ListaEmpresas empresas={empresas} ocupado={ocupado} alElegir={(id) => void elegir(id)}
        alGestion={sesion.equipo ? () => void navegar(GESTION, { replace: true }) : undefined} />
      <div className="formulario"><p className="error" role="alert">{error}</p>{salir}</div>
    </Portada>
  )
}
