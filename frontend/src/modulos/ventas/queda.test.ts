import { expect, test } from 'vitest'
import { impide, queda } from './queda'

const aceite = { id: 'a', nombre: 'Aceite', stock: 2, sinPrecio: false }

test('dice lo que queda y, si no queda, dónde hay', () => {
  expect(queda(aceite)).toBe('Quedan 2')
  expect(queda({ ...aceite, stock: 40 })).toBe('')
  expect(queda({ ...aceite, stock: 0, otrosLugares: [{ almacen: 'Tienda', ubicacion: 'Góndola A', cantidad: 5 }, { sede: 'Norte', cantidad: 3 }] }))
    .toBe('Sin stock. Hay 5 en Góndola A, 3 en Norte')
})

test('no deja pasar de lo que hay, salvo que la empresa permita vender sin stock', () => {
  expect(impide(aceite, 1, 1, false)).toBe('')
  expect(impide(aceite, 2, 1, false)).toContain('Solo quedan 2')
  expect(impide(aceite, 2, 1, true)).toBe('')
  expect(impide({ ...aceite, sinPrecio: true }, 0, 1, true)).toContain('no tiene precio')
})
