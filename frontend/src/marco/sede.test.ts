import { expect, test } from 'vitest'
import { recordarSede, sedeInicial } from './sede'

const sedes = [{ id: 'n', nombre: 'Norte', porDefecto: false }, { id: 'c', nombre: 'Centro', porDefecto: true }]
function almacen() {
  const m = new Map<string, string>()
  return { getItem: (k: string) => m.get(k) ?? null, setItem: (k: string, v: string) => void m.set(k, v) }
}

test('empieza en la sede por defecto y recuerda la elegida, por persona y empresa', () => {
  const a = almacen()
  expect(sedeInicial(sedes, a, 'p', 'e')?.id).toBe('c')
  recordarSede(a, 'p', 'e', 'n')
  expect(sedeInicial(sedes, a, 'p', 'e')?.id).toBe('n')
  expect(sedeInicial(sedes, a, 'p', 'otra')?.id).toBe('c')
  expect(sedeInicial(sedes, a, 'otra', 'e')?.id).toBe('c')
})

test('si le quitaron la sede recordada vuelve a la suya', () => {
  const a = almacen()
  recordarSede(a, 'p', 'e', 'cerrada')
  expect(sedeInicial(sedes, a, 'p', 'e')?.id).toBe('c')
  expect(sedeInicial([], a, 'p', 'e')).toBeNull()
})
