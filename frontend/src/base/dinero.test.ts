import { expect, test } from 'vitest'
import { aCentimos, falta, leerMonto, repartir, texto, vuelto } from './dinero'

test('los decimales no arrastran errores', () => {
  expect(aCentimos(0.1) + aCentimos(0.2)).toBe(30)
  expect(aCentimos(1.005 * 100 / 100 + 18.995)).toBe(2000)
  expect(aCentimos(4.35)).toBe(435)
})

test('lee lo que se escribe, con coma o punto', () => {
  expect(['50', '50.5', '50,05', '.5', ' 7. '].map(leerMonto)).toEqual([5000, 5050, 5005, 50, 700])
  expect(['', '.', '-5', '1.234', '1e3', '12a', '1,000.00'].map(leerMonto)).toEqual(Array(7).fill(null))
})

test('muestra soles con dos decimales', () => {
  expect(texto(123450)).toBe('S/ 1,234.50')
})

test('lo que falta y el vuelto', () => {
  expect(falta(5000, [{ medio: 'EFECTIVO', monto: 3000 }, { medio: 'YAPE', monto: 2000 }])).toBe(0)
  expect(falta(5000, [{ medio: 'EFECTIVO', monto: 3000 }])).toBe(2000)
  expect(vuelto(4800, 5000)).toBe(200)
  expect(vuelto(4800, 4000)).toBeNull()
})

test('al dividir, el medio sin escribir toma lo que falta', () => {
  const montos = (a: string | null, b: string | null) =>
    repartir(5000, [{ medio: 'EFECTIVO', escrito: a }, { medio: 'YAPE', escrito: b }]).map((p) => p.monto)
  expect(montos(null, null)).toEqual([5000, 0])
  expect(montos('30', null)).toEqual([3000, 2000])
  expect(montos(null, '20')).toEqual([3000, 2000])
  expect(montos('30', '10')).toEqual([3000, 1000])
  expect(montos('60', null)).toEqual([6000, 0])
  expect(montos('x', null)).toEqual([0, 5000])
})
