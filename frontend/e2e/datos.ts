import { readFileSync } from 'node:fs'
import { join } from 'node:path'

export const API = 'http://localhost:18080'
/** Clave de mentira, solo para las bases que crea la prueba. */
export const CLAVE = 'ClaveDePrueba123'
export const ARCHIVO = '.datos.json'

export interface Datos {
  una: string
  dos: string
  cajero: string
  sinEmpresa: string
  retirado: Record<string, { correo: string; id: string }>
  empresa: string
}

export const datos = (): Datos => JSON.parse(readFileSync(join(import.meta.dirname, ARCHIVO), 'utf8'))
