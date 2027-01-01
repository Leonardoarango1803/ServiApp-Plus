import { expect, test } from 'vitest'
import { agregar, borrarVentas, elegirCliente, guardarVenta, intentar, leerCantidad, leerVenta, parecePendiente, ponerCantidad, rechazada, seMide, seSabeQueNo, VACIA } from './venta'

const arroz = { productoId: 'a', nombre: 'Arroz 5 kg', decimales: false }
const queso = { productoId: 'q', nombre: 'Queso', decimales: true }

test('agregar dos veces suma en la misma línea, y 0 la quita', () => {
  const v = agregar(agregar(agregar(VACIA, arroz), arroz), queso, 0.1)
  expect(v.lineas.map((l) => l.cantidad)).toEqual([2, 0.1])
  expect(agregar(v, queso, 0.2).lineas[1]!.cantidad).toBe(0.3)
  expect(ponerCantidad(v, 'a', 0).lineas.map((l) => l.productoId)).toEqual(['q'])
})

test('solo lo que se mide admite decimales', () => {
  expect([leerCantidad('0.5', false), leerCantidad('0,5', true), leerCantidad('3', false)]).toEqual([null, 0.5, 3])
  expect(['KGM', 'NIU', undefined].map(seMide)).toEqual([true, false, false])
  expect(['0', '-1', '', '1.2345', 'x'].map((t) => leerCantidad(t, true))).toEqual(Array(5).fill(null))
})

test('con un cobro sin respuesta no cambia nada y se repite el mismo pedido', () => {
  const v = intentar(agregar(VACIA, arroz), { total: 1 }, 'clave-1')
  expect(agregar(v, queso)).toBe(v)
  expect(ponerCantidad(v, 'a', 5)).toBe(v)
  expect(elegirCliente(v, { id: 'c', nombre: 'Rosa' })).toBe(v)
  expect(intentar(v, { total: 2 }, 'clave-2')).toBe(v)
  const libre = rechazada(v)
  expect(intentar(libre, { total: 2 }, 'clave-2').intento!.clave).toBe('clave-2')
})

test('solo un rechazo claro permite corregir', () => {
  expect([409, 422, 400].every((e) => seSabeQueNo(e, 'STOCK_INSUFICIENTE'))).toBe(true)
  expect([0, 500, 503].some((e) => seSabeQueNo(e, ''))).toBe(false)
  expect(seSabeQueNo(409, 'CONFLICTO')).toBe(false)
})

test('al comprobar, solo un rechazo del contenido hace pensar que no se registró', () => {
  expect([401, 403, 404, 408, 429, 500, 503, 0].every((e) => parecePendiente(e, ''))).toBe(true)
  expect(['CONFLICTO', 'OPERACION_OCUPADA'].every((c) => parecePendiente(409, c))).toBe(true)
  expect([parecePendiente(422, 'LIMITE_CREDITO'), parecePendiente(409, 'STOCK_INSUFICIENTE'), parecePendiente(400, '')]).toEqual([false, false, false])
})

test('al salir solo queda la que espera respuesta, y al entrar también se conserva la ajena que espera', () => {
  const a = { 'serviapp.venta/ana/e/s': JSON.stringify(agregar(VACIA, arroz)),
    'serviapp.venta/ana/e/t': JSON.stringify(intentar(agregar(VACIA, arroz), {}, 'x')), otra: '1' } as unknown as Storage
  Object.defineProperties(a, { getItem: { value: (k: string) => a[k] ?? null }, removeItem: { value: (k: string) => { delete a[k] } } })
  borrarVentas(a)
  expect(Object.keys(a)).toEqual(['serviapp.venta/ana/e/t', 'otra'])
  borrarVentas(a, 'ana')
  expect(Object.keys(a)).toHaveLength(2)
  ;(a as unknown as Record<string, string>)['serviapp.venta/ana/e/s'] = JSON.stringify(agregar(VACIA, arroz))
  borrarVentas(a, 'an')
  expect(Object.keys(a)).toEqual(['serviapp.venta/ana/e/t', 'otra'])
})

test('se recupera al recargar, con su intento, y un guardado dañado no estorba', () => {
  const m = new Map<string, string>()
  const a = { getItem: (k: string) => m.get(k) ?? null, setItem: (k: string, x: string) => void m.set(k, x),
    removeItem: (k: string) => void m.delete(k) }
  const v = intentar(agregar(VACIA, arroz), { total: 1 }, 'clave-1')
  guardarVenta(a, 'k', v)
  expect(leerVenta(a, 'k')).toEqual(v)
  guardarVenta(a, 'k', VACIA)
  expect(m.size).toBe(0)
  for (const roto of ['{', 'null', '5', '{}']) { m.set('k', roto); expect(leerVenta(a, 'k')).toEqual(VACIA) }
})
