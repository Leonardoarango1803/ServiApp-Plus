import { describe, expect, it } from 'vitest'
import { tokenDe } from './enlace'

const de = (ruta: string) => tokenDe(new URL(ruta, 'http://app.test') as unknown as Location)

describe('token del enlace', () => {
  it('se lee tras # y como dato normal', () => {
    expect(de('/contrasena#?token=ab-C_1')).toBe('ab-C_1')
    expect(de('/contrasena?token=ab-C_1')).toBe('ab-C_1')
    expect(de('/contrasena/?de=correo&token=ab')).toBe('ab')
  })
  it('sin token, o en otra página, no hay nada', () => {
    expect(de('/contrasena')).toBeNull()
    expect(de('/contrasena#?token=')).toBeNull()
    expect(de('/entrar?token=ab')).toBeNull()
  })
})
