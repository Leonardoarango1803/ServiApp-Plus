import { expect, it } from 'vitest'
import { areasDe, moduloDeRuta } from './menu'

it('muestra solo lo disponible, y ningún área vacía', () => {
  const areas = areasDe(['VENTAS', 'CAJA'])
  expect(areas.map((a) => a.nombre)).toEqual(['Vender'])
  expect(areas[0]!.modulos.map((m) => m.codigo)).toEqual(['VENTAS', 'CAJA'])
})

it('un área con un solo módulo lleva su nombre', () =>
  expect(areasDe(['PERSONAL', 'INVENTARIO']).map((a) => a.nombre)).toEqual(['Inventario', 'Personal']))

it('ignora los módulos sin lugar en el menú', () => expect(areasDe(['NOTIFICACIONES'])).toEqual([]))

it('la dirección sale del código', () => {
  expect(moduloDeRuta('/pagos-en-linea')?.codigo).toBe('PAGOS_EN_LINEA')
  expect(moduloDeRuta('/otra')).toBeUndefined()
})
