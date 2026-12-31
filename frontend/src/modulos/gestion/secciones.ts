import { GESTION, type RolEquipo } from '../../api/gestion'
import type { NombreIcono } from '../../base/Icono'
import type { Area } from '../../marco/menu'

interface Seccion {
  nombre: string
  icono: NombreIcono
  ruta: string
  /** Quiénes la ven en el menú. */
  menu: RolEquipo[]
  /** Quiénes la usan desde otra sección. */
  dentro?: RolEquipo[]
}

const s = (nombre: string, icono: NombreIcono, menu: RolEquipo[], dentro?: RolEquipo[]): Seccion =>
  ({ nombre, icono, ruta: `${GESTION}/${nombre.toLowerCase()}`, menu, dentro })

const TODOS: RolEquipo[] = ['ADMIN', 'VENTAS', 'SOPORTE']
/** Hoy es el inicio y no va aquí. */
const SECCIONES = [
  s('Empresas', 'empresa', TODOS), s('Pagos', 'dinero', TODOS), s('Planes', 'planes', TODOS),
  s('Ajustes', 'ajustes', ['ADMIN']), s('Respaldos', 'respaldo', ['SOPORTE'], ['ADMIN']),
]

export const seccionesDe = (rol: RolEquipo): Area[] => SECCIONES.filter((x) => x.menu.includes(rol))
  .map(({ nombre, icono, ruta }) => ({ nombre, icono, modulos: [{ codigo: nombre, nombre, icono, ruta }] }))

export function seccionDeRuta(ruta: string, rol: RolEquipo): { nombre: string; puede: boolean } | null {
  const x = SECCIONES.find((e) => e.ruta === ruta)
  return x ? { nombre: x.nombre, puede: [...x.menu, ...x.dentro ?? []].includes(rol) } : null
}
