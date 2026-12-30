import { useSyncExternalStore } from 'react'
import { gestor } from './cliente'

export const useSesion = () => useSyncExternalStore(gestor.suscribir, gestor.sesion)
