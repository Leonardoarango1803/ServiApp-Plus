import { useSyncExternalStore } from 'react'
import { gestor } from './cliente'

export const useSesion = () => useSyncExternalStore(gestor.suscribir, gestor.sesion)

/** Hay una sesión en este navegador, aunque la haya abierto otra pestaña. */
export const useHaySesion = () => useSyncExternalStore(gestor.suscribir, gestor.haySesion)
