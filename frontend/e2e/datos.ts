import { appendFileSync, readFileSync, writeFileSync } from 'node:fs'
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
  /** Por proyecto: cada uno olvida su propia contraseña. */
  olvida: Record<string, string>
  presta: Record<string, string>
  empresa: string
}

const CARTAS = join(import.meta.dirname, '.cartas.jsonl')
export const vaciarCartas = () => writeFileSync(CARTAS, '')
export const guardarCarta = (carta: string) => appendFileSync(CARTAS, `${JSON.stringify(plana(carta))}\n`)
const cartas = () => readFileSync(CARTAS, 'utf8').split('\n').filter(Boolean).map((l) => JSON.parse(l) as string)

/** Texto de la carta, con sus cabeceras. */
export function plana(carta: string): string {
  const [cabeceras, ...cuerpo] = carta.split('\r\n\r\n')
  return `${cabeceras}\n${/base64/i.test(carta)
    ? Buffer.from(cuerpo.join(''), 'base64').toString('utf8')
    : cuerpo.join('\n').replace(/=\r\n/g, '').replace(/=3D/g, '=')}`
}

/** Direcciones de los enlaces para crear la contraseña que recibió ese correo, en orden. */
export const enlacesDe = (correo: string) => cartas().filter((c) => c.includes(correo))
  .flatMap((c) => /http:\/\/localhost(\/contrasena\S*token=[\w-]+)/.exec(c)?.[1] ?? [])

export const datos = (): Datos => JSON.parse(readFileSync(join(import.meta.dirname, ARCHIVO), 'utf8'))
