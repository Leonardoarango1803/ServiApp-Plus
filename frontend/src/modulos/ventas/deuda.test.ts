import { expect, test } from 'vitest'
import { dia, hoyLima } from '../../base/fechas'
import { vence, vencido } from './deuda'

test('cuándo vence, también al cambiar de mes', () => {
  expect(['2027-03-01', '2027-02-28', '2027-02-27', '2027-02-18'].map((f) => vence(f, '2027-02-28')))
    .toEqual(['Vence en 1 día', 'Vence hoy', 'Venció hace 1 día', 'Venció hace 10 días'])
})

test('lo vencido suma todos los tramos menos lo que aún no vence', () => {
  expect(vencido({ porVencer: 50, de1a30: 0.1, de31a60: 0.2, masDe90: 3, total: 53.3 })).toBe(330)
  expect(vencido()).toBe(0)
})

test('una fecha sin hora no se corre de día', () => {
  expect(dia(`${hoyLima().slice(0, 4)}-01-31`)).toMatch(/^31 ene/)
  expect(dia('2020-12-31')).toMatch(/2020/)
})
