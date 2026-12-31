import { expect, it } from 'vitest'
import { destino } from './volver'

it.each([
  ['/ventas', '/ventas'], [null, '/'], ['', '/'], ['//otro.test/x', '/'], ['/\\otro.test', '/'],
  ['https://otro.test', '/'], ['javascript:alert(1)', '/'], ['/.//otro.test', '/otro.test'], ['/entrar', '/'], ['/empresa', '/'],
  ['/recuperar', '/'], ['/contrasena', '/'], ['/invitacion', '/'],
])('%s lleva a %s', (volver, esperado) => expect(destino(volver)).toBe(esperado))
