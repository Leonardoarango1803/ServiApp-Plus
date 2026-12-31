import { describe, expect, it, vi } from 'vitest'
import { Marcas, type Marca } from './marcas'

vi.mock('../../api/cliente', () => ({ api: {}, datos: null, gestor: {} }))

const nada = () => {}
const una = (nombre: string): Marca => ({ nombre, logo: null })

describe('marcas de las empresas', () => {
  it('pide cada una una sola vez y avisa cuando llega', async () => {
    const traer = vi.fn(async (id: string) => una(id.toUpperCase()))
    const m = new Marcas(traer, nada)
    const aviso = vi.fn()
    m.suscribir(aviso)
    await Promise.all([m.pedir('ana', '', ['a', 'b']), m.pedir('ana', '', ['a', 'b'])])
    await m.pedir('ana', 'a', ['a', 'b'])
    expect(traer).toHaveBeenCalledTimes(2)
    expect(m.todas()).toEqual({ a: una('A'), b: una('B') })
    expect(aviso).toHaveBeenCalled()
  })

  it('una que falla no afecta a las demás y se vuelve a pedir después', async () => {
    let falla = true
    const m = new Marcas(async (id) => { if (id === 'a' && falla) throw new Error('caída'); return una(id) }, nada)
    await m.pedir('ana', '', ['a', 'b'])
    expect(m.todas()).toEqual({ b: una('b') })
    falla = false
    await m.pedir('ana', '', ['a', 'b'])
    expect(m.todas()).toEqual({ a: una('a'), b: una('b') })
  })

  it('no trae más de cuatro a la vez', async () => {
    let ahora = 0
    let tope = 0
    const m = new Marcas(async (id) => {
      tope = Math.max(tope, ++ahora)
      await new Promise((r) => setTimeout(r, 1))
      ahora--
      return una(id)
    }, nada)
    await m.pedir('ana', '', [...'abcdefghij'])
    expect(tope).toBe(4)
    expect(Object.keys(m.todas())).toHaveLength(10)
  })

  it('lo que quedó sin respuesta al cambiar de empresa se pide otra vez', async () => {
    let responde = false
    const m = new Marcas((id) => responde ? Promise.resolve(una(id)) : new Promise(() => {}), nada)
    void m.pedir('ana', '', ['a'])
    responde = true
    await m.pedir('ana', 'b', ['b'])
    // También al volver a donde se había quedado sin respuesta.
    await m.pedir('ana', '', ['a'])
    expect(m.todas()).toEqual({ a: una('a'), b: una('b') })
  })

  it('no mezcla las de otra persona, aunque lleguen tarde', async () => {
    let soltar = () => {}
    const espera = new Promise<void>((r) => { soltar = r })
    const liberadas: string[] = []
    const m = new Marcas(async (id) => { if (id === 'a') await espera; return una(id) }, (x) => { liberadas.push(x.nombre) })
    await m.pedir('ana', '', ['c'])
    const deAna = m.pedir('ana', '', ['a'])
    await m.pedir('luis', '', ['b'])
    soltar()
    await deAna
    expect(m.todas()).toEqual({ b: una('b') })
    // Sus imágenes no quedan ocupando memoria.
    expect(liberadas).toEqual(['c', 'a'])
  })
})
