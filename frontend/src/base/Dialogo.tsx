import { useEffect, useId, useRef, type ReactNode } from 'react'
import { Icono } from './Icono'

/** Ventana sobre la pantalla. El navegador atrapa el foco, cierra con Escape y lo devuelve a donde estaba. */
export function Dialogo({ titulo, alCerrar, children }: { titulo: string; alCerrar: () => void; children: ReactNode }) {
  const ref = useRef<HTMLDialogElement>(null)
  const id = useId()
  useEffect(() => {
    const d = ref.current!
    d.showModal()
    return () => d.close()
  }, [])
  return (
    <dialog ref={ref} className="dialogo" aria-labelledby={id}
      onCancel={(e) => { e.preventDefault(); alCerrar() }}
      onClick={(e) => { if (e.target === ref.current) alCerrar() }}>
      <div className="dialogo-caja">
        <div className="cabeza">
          <h2 id={id}>{titulo}</h2>
          <button type="button" className="redondo" aria-label="Cerrar" onClick={alCerrar}><Icono nombre="cerrar" /></button>
        </div>
        {children}
      </div>
    </dialog>
  )
}
