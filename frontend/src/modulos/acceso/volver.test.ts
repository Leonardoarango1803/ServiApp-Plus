import { expect, it } from 'vitest'
import { destino, directoAGestion } from './volver'

it.each([
  ['/ventas', '/ventas'], [null, '/'], ['', '/'], ['//otro.test/x', '/'], ['/\\otro.test', '/'],
  ['https://otro.test', '/'], ['javascript:alert(1)', '/'], ['/.//otro.test', '/otro.test'], ['/entrar', '/'], ['/empresa', '/'],
  ['/recuperar', '/'], ['/contrasena', '/'], ['/invitacion', '/'],
])('%s lleva a %s', (volver, esperado) => expect(destino(volver)).toBe(esperado))

const tienda = { id: 'e1', razonSocial: 'Uno', estado: 'ACTIVA', seleccionable: true }

it.each([
  ['solo del equipo', 'VENTAS', [], '/', '/gestion'],
  ['solo del equipo, desde una pantalla de empresa', 'VENTAS', [], '/caja', '/gestion'],
  ['del equipo y con tienda', 'ADMIN', [tienda], '/', null],
  ['del equipo y con tienda, desde la tienda', 'ADMIN', [tienda], '/caja', null],
  ['del equipo y con tienda, desde Gestión', 'ADMIN', [tienda], '/gestion/pagos', '/gestion/pagos'],
  ['sin equipo', null, [], '/gestion', null],
] as const)('%s', (_, equipo, empresas, volver, esperado) =>
  expect(directoAGestion({ equipo, empresas: [...empresas] }, volver)).toBe(esperado))
