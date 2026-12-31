import type { Empresa } from '../../api/sesion'
import { Icono } from '../../base/Icono'

const ESTADOS: Record<string, string> = {
  PENDIENTE: 'La estamos preparando',
  ERROR_APROVISIONAMIENTO: 'La estamos preparando',
  SUSPENDIDA: 'Suspendida: solo puedes consultar',
  VENCIDA: 'Plan vencido: solo puedes consultar',
  DADA_DE_BAJA: 'Dada de baja: solo puedes consultar',
}

const iniciales = (nombre: string) =>
  nombre.split(/\s+/).slice(0, 2).map((x) => x[0] ?? '').join('').toUpperCase()

export function ListaEmpresas({ empresas, actual, ocupado, alElegir }: {
  empresas: Empresa[]
  actual?: string | null
  ocupado: boolean
  alElegir: (id: string) => void
}) {
  return (
    <ul className="empresas">
      {empresas.map((e) => {
        const nota = e.id === actual ? 'Estás aquí'
          : ESTADOS[e.estado] ?? (e.seleccionable ? null : 'No está disponible por ahora')
        return (
          <li key={e.id}>
            <button type="button" disabled={ocupado || !e.seleccionable || e.id === actual} onClick={() => alElegir(e.id)}>
              <span className="iniciales" aria-hidden="true">{iniciales(e.razonSocial)}</span>
              <span className="nombre"><b>{e.razonSocial}</b>{nota && <span className="chico tenue">{nota}</span>}</span>
              {e.seleccionable && e.id !== actual && <Icono nombre="siguiente" />}
            </button>
          </li>
        )
      })}
    </ul>
  )
}
