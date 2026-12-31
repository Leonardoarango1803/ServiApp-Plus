import { expect, it } from 'vitest'
import { cuando } from './cuando'

it('escribe el momento en la hora de Lima, como en el correo', () => {
  const texto = (f: string) => cuando(f).replaceAll('\u00a0', ' ')
  expect(texto('2026-12-26T23:20:00Z')).toBe('sábado 26 de diciembre a las 6:20 p. m.')
  expect(texto('2026-12-27T03:05:00Z')).toBe('sábado 26 de diciembre a las 10:05 p. m.')
  expect(texto('2026-12-26T18:00:00Z')).toBe('sábado 26 de diciembre a la 1:00 p. m.')
  expect(texto('2026-12-26T05:00:00Z')).toBe('sábado 26 de diciembre a las 12:00 a. m.')
})
