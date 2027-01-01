import { expect, test } from 'vitest'
import { destino } from './destino'

const caja = (id: string, usuarioSesion?: string) =>
  ({ id, nombre: id, ...(usuarioSesion ? { usuarioSesion, sesionAbiertaId: `s-${id}` } : {}) })
const sede = (cajas: ReturnType<typeof caja>[], compartida = true, obligatoria = true) => ({ cajas, compartida, obligatoria })

test('la propia gana, aunque haya otras abiertas', () => {
  expect(destino(sede([caja('1', 'otra'), caja('2', 'yo')]), 'yo', '1')).toEqual({ tipo: 'caja' })
})

test('compartida: la única abierta, o la que se elige', () => {
  expect(destino(sede([caja('1', 'otra'), caja('2')]), 'yo', null)).toEqual({ tipo: 'caja' })
  const dos = sede([caja('1', 'a'), caja('2', 'b')])
  expect(destino(dos, 'yo', null).tipo).toBe('elegir')
  expect(destino(dos, 'yo', '2')).toEqual({ tipo: 'caja', cajaId: '2' })
  expect(destino(dos, 'yo', 'cerrada').tipo).toBe('elegir')
})

test('sin caja que usar: se impide o queda aparte, según la sede', () => {
  expect(destino(sede([caja('1', 'otra')], false), 'yo', null)).toEqual({ tipo: 'ninguna' })
  expect(destino(sede([caja('1')], true, false), 'yo', null)).toEqual({ tipo: 'aparte' })
})
