import { GESTION } from '../../api/gestion'
import type { Empresa } from '../../api/sesion'
import { Icono } from '../../base/Icono'
import { Logo } from '../../base/Logo'
import { useMarcas } from './marcas'

const ESTADOS: Record<string, string> = {
  PENDIENTE: 'La estamos preparando',
  ERROR_APROVISIONAMIENTO: 'La estamos preparando',
  SUSPENDIDA: 'Suspendida: solo puedes consultar',
  VENCIDA: 'Plan vencido: solo puedes consultar',
  DADA_DE_BAJA: 'Dada de baja: solo puedes consultar',
}

const iniciales = (nombre: string) =>
  nombre.split(/\s+/).slice(0, 2).map((x) => x[0] ?? '').join('').toUpperCase()

export function ListaEmpresas({ empresas, actual, ocupado, alElegir, alGestion }: {
  empresas: Empresa[]
  /** Dónde está: una empresa o `GESTION`. */
  actual?: string | null
  ocupado: boolean
  alElegir: (id: string) => void
  /** Solo para quien es del equipo de ServiApp Plus. */
  alGestion?: () => void
}) {
  const marcas = useMarcas(empresas)
  const nombreDe = (e: Empresa) => marcas[e.id]?.nombre || e.razonSocial
  const igual = (nombre: string) => nombre.trim().toLocaleLowerCase('es')
  const repetido = (nombre: string) => empresas.filter((e) => igual(nombreDe(e)) === igual(nombre)).length > 1
  return (
    <ul className="empresas">
      {alGestion && (
        <li>
          <button type="button" disabled={ocupado || actual === GESTION} onClick={alGestion}>
            <span className="iniciales" aria-hidden="true"><Logo /></span>
            <span className="nombre">
              <b>Gestión de empresas</b>
              <span className="chico tenue">{actual === GESTION ? 'Estás aquí' : 'Tu trabajo en ServiApp Plus'}</span>
            </span>
            {actual !== GESTION && <Icono nombre="siguiente" />}
          </button>
        </li>
      )}
      {empresas.map((e) => {
        const nota = e.id === actual ? 'Estás aquí'
          : ESTADOS[e.estado] ?? (e.seleccionable ? null : 'No está disponible por ahora')
        const nombre = nombreDe(e)
        const logo = marcas[e.id]?.logo
        return (
          <li key={e.id}>
            <button type="button" disabled={ocupado || !e.seleccionable || e.id === actual} onClick={() => alElegir(e.id)}>
              <span className={logo ? 'iniciales logo' : 'iniciales'} aria-hidden="true">
                {logo ? <img src={logo} alt="" /> : iniciales(nombre)}
              </span>
              <span className="nombre">
                <b>{nombre}</b>
                {nombre !== e.razonSocial && repetido(nombre) && <span className="chico tenue">{e.razonSocial}</span>}
                {nota && <span className="chico tenue">{nota}</span>}
              </span>
              {e.seleccionable && e.id !== actual && <Icono nombre="siguiente" />}
            </button>
          </li>
        )
      })}
    </ul>
  )
}
