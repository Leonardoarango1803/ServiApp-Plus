import { expect, it } from 'vitest'
import { revisarClave } from './clave'

it('revisa la contraseña antes de enviarla', () => {
  expect(revisarClave('corta', 'corta')?.campo).toBe('nueva')
  expect(revisarClave('12345678', '12345678')).toBeNull()
  expect(revisarClave('a'.repeat(72), 'a'.repeat(72))).toBeNull()
  expect(revisarClave('a'.repeat(73), 'a'.repeat(73))?.campo).toBe('nueva')
  // La eñe ocupa dos bytes.
  expect(revisarClave('ñ'.repeat(37), 'ñ'.repeat(37))?.campo).toBe('nueva')
  expect(revisarClave('12345678', '12345679')?.campo).toBe('repetida')
  expect(revisarClave('abcd-efgh-jkmn', 'abcd-efgh-jkmn', 'abcd-efgh-jkmn')?.texto).toContain('distinta')
})
