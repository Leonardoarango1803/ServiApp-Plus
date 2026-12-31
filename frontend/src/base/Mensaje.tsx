import { useEffect, type ReactNode } from 'react'

export function useTitulo(titulo: string) {
  useEffect(() => { document.title = `${titulo} · ServiApp Plus` }, [titulo])
}

/** Pantalla de un solo mensaje, con lo que se puede hacer a continuación. */
export function Mensaje({ titulo, children, accion }: { titulo: string; children: ReactNode; accion?: ReactNode }) {
  useTitulo(titulo)
  return (
    <section className="mensaje vidrio">
      <h1>{titulo}</h1>
      <p className="tenue">{children}</p>
      {accion}
    </section>
  )
}
