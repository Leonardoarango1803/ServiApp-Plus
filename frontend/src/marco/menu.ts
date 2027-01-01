import type { NombreIcono } from '../base/Icono'

export interface Modulo {
  codigo: string
  nombre: string
  icono: NombreIcono
  ruta: string
}

export interface Area {
  nombre: string
  icono: NombreIcono
  modulos: Modulo[]
}

const m = (codigo: string, nombre: string, icono: NombreIcono): Modulo =>
  ({ codigo, nombre, icono, ruta: `/${codigo.toLowerCase().replaceAll('_', '-')}` })

/** Áreas y módulos en el orden del menú, con los códigos del backend. */
const AREAS: Area[] = [
  { nombre: 'Vender', icono: 'ventas', modulos: [
    m('VENTAS', 'Ventas', 'ventas'), m('CAJA', 'Caja', 'caja'), m('TIENDA_WEB', 'Tienda web', 'tienda'),
    m('PAGOS_EN_LINEA', 'Pagos en línea', 'pagos'), m('FACTURACION', 'Facturación', 'factura')] },
  { nombre: 'Productos', icono: 'producto', modulos: [
    m('INVENTARIO', 'Inventario', 'producto'), m('ALMACENES', 'Almacenes', 'almacen'),
    m('COMPRAS', 'Compras', 'compras'), m('PRECIOS', 'Precios y promociones', 'precio')] },
  { nombre: 'Clientes', icono: 'clientes', modulos: [m('MESA_AYUDA', 'Mesa de ayuda', 'clientes')] },
  { nombre: 'Dinero', icono: 'dinero', modulos: [
    m('FINANZAS', 'Finanzas', 'dinero'), m('PERSONAL', 'Personal', 'personal'), m('PLANILLA', 'Planilla', 'planilla')] },
  { nombre: 'Reportes', icono: 'reportes', modulos: [
    m('REPORTES', 'Reportes', 'reportes'), m('SIMULADORES', 'Simuladores', 'simulador')] },
  { nombre: 'Ajustes', icono: 'ajustes', modulos: [m('CONFIGURACION', 'Ajustes', 'ajustes')] },
]

/** Las áreas con algún módulo que la persona puede usar. El menú ordena la pantalla; quien decide es el backend. */
export function areasDe(disponibles: readonly string[]): Area[] {
  return AREAS.flatMap((a) => {
    const modulos = a.modulos.filter((x) => disponibles.includes(x.codigo))
    if (!modulos.length) return []
    // Un área de un solo módulo se llama como él: es a donde lleva el botón.
    const unico = modulos.length === 1 ? modulos[0]! : null
    return [unico ? { nombre: unico.nombre, icono: unico.icono, modulos } : { ...a, modulos }]
  })
}

export const moduloDeRuta = (ruta: string) =>
  AREAS.flatMap((a) => a.modulos).find((x) => x.ruta === ruta)

/** La pantalla es del módulo o de una de sus partes, como `/ventas/lista`. */
export const esDe = (modulo: Modulo, ruta: string) => ruta === modulo.ruta || ruta.startsWith(`${modulo.ruta}/`)
