import { expect, it } from 'vitest'
import { errorDe } from './errores'

const de = (estado: number, codigo: string, detail: string) =>
  errorDe(new Response(null, { status: estado }), { codigo, detail }).message

it('sin permiso manda a quien administra; los demás rechazos explican su causa', () => {
  expect(de(403, 'PERMISO_DENEGADO', 'No tiene permiso para esta operación')).toMatch(/^No tienes permiso/)
  expect(de(403, 'SUSCRIPCION_VENCIDA', 'La suscripción venció')).toBe('La suscripción venció')
})
