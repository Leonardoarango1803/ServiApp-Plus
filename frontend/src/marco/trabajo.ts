import { createContext, useContext } from 'react'
import type { Sesion } from '../api/sesion'
import type { Sede } from './sede'

/** Quién trabaja, en qué sede y con qué módulos. */
export interface DatosTrabajo {
  sesion: Sesion
  sede: Sede
  codigos: string[]
  puede: (permiso: string) => boolean
}

const Contexto = createContext<DatosTrabajo | null>(null)
export const Trabajo = Contexto.Provider
export const useTrabajo = () => useContext(Contexto)!
