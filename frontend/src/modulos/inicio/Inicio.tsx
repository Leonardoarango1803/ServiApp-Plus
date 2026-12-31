import { useTitulo } from '../../base/Mensaje'
import { momentoActual, SALUDO } from '../../base/tema'
import { Fichas } from '../../marco/Fichas'
import type { Area } from '../../marco/menu'

export function Inicio({ areas }: { areas: Area[] }) {
  useTitulo('Inicio')
  return (
    <>
      <section className="saludo">
        <h1>{SALUDO[momentoActual()]}</h1>
        <p>{areas.length ? '¿Qué quieres hacer hoy?' : 'Todavía no tienes módulos. Pide acceso a quien administra la empresa.'}</p>
      </section>
      {areas.length > 0 && (
        <section className="panel vidrio" aria-labelledby="t-modulos">
          <h2 id="t-modulos">Tus módulos</h2>
          <Fichas areas={areas} />
        </section>
      )}
    </>
  )
}
