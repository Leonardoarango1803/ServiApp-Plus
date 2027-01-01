import { useEffect, useId, useRef, type ReactNode } from 'react'
import { Icono } from './Icono'

/** Ventana sobre la pantalla. El navegador atrapa el foco, y cierra con Escape. Al cerrar, el foco vuelve a donde estaba. */
export function Dialogo({ titulo, alCerrar, children }: { titulo: string; alCerrar: () => void; children: ReactNode }) {
  const ref = useRef<HTMLDialogElement>(null)
  const id = useId()
  useEffect(() => {
    const d = ref.current!
    const antes = document.activeElement as HTMLElement | null
    d.showModal()
    // autoFocus de React corre con la ventana cerrada, y el navegador enfocaría «Cerrar».
    d.querySelector<HTMLElement>('[data-enfocar]')?.focus()
    return () => {
      d.close()
      // React ya quitó la ventana de la página, y el navegador no alcanza a devolver el foco.
      if (antes?.isConnected && document.activeElement === document.body) antes.focus()
    }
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
