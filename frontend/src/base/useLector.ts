import { useEffect, useRef } from 'react'

/**
 * El lector de códigos escribe como un teclado y termina con Enter: lo que llega fuera de un campo va al buscador. Cada
 * lectura espera a la anterior, para que ninguna se pierda ni se adelante.
 */
export function useLector(leido: (codigo: string) => Promise<void>, alEmpezar: () => void) {
  const buscador = useRef<HTMLInputElement>(null)
  const fila = useRef(Promise.resolve())
  const ultimo = useRef(leido)
  ultimo.current = leido
  function leer(codigo: string) {
    alEmpezar()
    fila.current = fila.current.then(() => ultimo.current(codigo))
  }
  useEffect(() => {
    const tecla = (e: KeyboardEvent) => {
      if (e.key.length !== 1 || e.key === ' ' || e.ctrlKey || e.metaKey || e.altKey) return
      if ((e.target as HTMLElement).closest?.('input, select, textarea, dialog')) return
      buscador.current?.focus()
    }
    document.addEventListener('keydown', tecla)
    return () => document.removeEventListener('keydown', tecla)
  }, [])
  return { buscador, leer }
}
