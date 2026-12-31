import { expect, it } from 'vitest'
import { enGestion, rolDe } from '../../api/gestion'
import { seccionDeRuta, seccionesDe } from './secciones'

it.each([
  ['ADMIN', ['Empresas', 'Pagos', 'Planes', 'Ajustes']],
  ['VENTAS', ['Empresas', 'Pagos', 'Planes']],
  ['SOPORTE', ['Empresas', 'Pagos', 'Planes', 'Respaldos']],
] as const)('el menú de %s', (rol, nombres) => expect(seccionesDe(rol).map((s) => s.nombre)).toEqual(nombres))

it('el administrador puede abrir Respaldos aunque no esté en su menú, y Ventas no', () => {
  expect(seccionDeRuta('/gestion/respaldos', 'ADMIN')?.puede).toBe(true)
  expect(seccionDeRuta('/gestion/respaldos', 'VENTAS')?.puede).toBe(false)
  expect(seccionDeRuta('/gestion/otra', 'ADMIN')).toBeNull()
})

it.each([
  [{ plataforma: true, rolOperador: 'VENTAS' }, 'VENTAS'], [{ plataforma: false, rolOperador: 'ADMIN' }, null],
  [{ plataforma: true, rolOperador: 'OTRO' }, null], [{ plataforma: true }, null], [{ rolOperador: 'ADMIN' }, null],
  [{ plataforma: 'true', rolOperador: 'ADMIN' }, null], [{}, null],
])('del token %o sale el rol %s', (token, rol) => expect(rolDe(token)).toBe(rol))

it('reconoce solo sus direcciones', () =>
  expect(['/gestion', '/gestion/pagos', '/gestiones', '/ventas'].map(enGestion)).toEqual([true, true, false, false]))
