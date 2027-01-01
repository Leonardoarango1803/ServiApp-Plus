import { expect, test } from 'vitest'
import { registrado } from './corte'

const pasaje = { tipo: 'EGRESO', categoria: 'GASTO_MENOR', monto: 12, motivo: 'Pasajes', usuarioId: 'yo' }

test('encuentra el que se registró aunque no llegó la respuesta', () => {
  expect(registrado(['1'], [{ id: '2', ...pasaje }, { id: '1', ...pasaje }], pasaje)?.id).toBe('2')
})

test('uno igual de antes, o de otra persona, no cuenta', () => {
  expect(registrado(['1'], [{ id: '1', ...pasaje }], pasaje)).toBeNull()
  expect(registrado([], [{ id: '2', ...pasaje, usuarioId: 'otra' }], pasaje)).toBeNull()
  expect(registrado([], [{ id: '2', ...pasaje, monto: 13 }], pasaje)).toBeNull()
})
