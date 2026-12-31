import { useEffect, useRef, useState } from 'react'

/** Páginas que se abren desde un enlace del correo. */
export type Pagina = 'contrasena' | 'invitacion'

export interface Enlace { pagina: Pagina; token: string }

/** Lo que trajo el enlace. Vive solo en la memoria de esta página: no se guarda ni queda en la dirección. */
let enlace: Enlace | null = null

/** El token puede venir tras `#`, que no viaja al servidor web, o como un dato normal de la dirección. */
export function enlaceDe(direccion: Pick<Location, 'pathname' | 'search' | 'hash'>): Enlace | null {
  const pagina = /^\/(contrasena|invitacion)\/?$/.exec(direccion.pathname)?.[1] as Pagina | undefined
  if (!pagina) return null
  const token = new URLSearchParams(direccion.hash.replace(/^#\??/, '')).get('token')
    || new URLSearchParams(direccion.search).get('token')
  return token ? { pagina, token } : null
}

/** Guarda el token en memoria y lo quita de la dirección y del historial. Va antes de cualquier llamada. */
export function tomarEnlace(): boolean {
  const nuevo = enlaceDe(location)
  if (!nuevo) return false
  enlace = nuevo
  history.replaceState(history.state, '', location.pathname)
  return true
}

export const olvidarEnlace = () => { enlace = null }

/** Falso si, mientras se esperaba una respuesta, se abrió otro enlace en esta pestaña. */
export const sigueAbierto = (e: Enlace) => enlace === e

const enlacePara = (pagina: Pagina) => (enlace?.pagina === pagina ? enlace : null)

/**
 * Enlace con el que se abrió esta página. `alAbrirOtro` corre si se abre un enlace en la misma pestaña, aunque sea el
 * mismo: cada vez es un objeto nuevo.
 */
export function useEnlace(pagina: Pagina, alAbrirOtro: () => void): Enlace | null {
  const [abierto, setAbierto] = useState(() => enlacePara(pagina))
  const avisar = useRef(alAbrirOtro)
  avisar.current = alAbrirOtro
  // En ese caso solo cambia lo que va tras `#` y el navegador no recarga la página.
  useEffect(() => {
    const otro = () => {
      if (!tomarEnlace()) return
      setAbierto(enlacePara(pagina))
      avisar.current()
    }
    addEventListener('hashchange', otro)
    return () => removeEventListener('hashchange', otro)
  }, [pagina])
  return abierto
}
