import { describe, expect, it } from 'vitest'
import { enlaceDe } from './enlace'

const de = (ruta: string) => enlaceDe(new URL(ruta, 'http://app.test') as unknown as Location)

describe('enlace del correo', () => {
  it('el token se lee tras # y como dato normal, y dice para qué página es', () => {
    expect(de('/contrasena#?token=ab-C_1')).toEqual({ pagina: 'contrasena', token: 'ab-C_1' })
    expect(de('/contrasena?token=ab-C_1')).toEqual({ pagina: 'contrasena', token: 'ab-C_1' })
    expect(de('/invitacion/?de=correo&token=ab')).toEqual({ pagina: 'invitacion', token: 'ab' })
  })
  it('sin token, o en otra página, no hay nada', () => {
    expect(de('/contrasena')).toBeNull()
    expect(de('/invitacion#?token=')).toBeNull()
    expect(de('/entrar?token=ab')).toBeNull()
  })
})
