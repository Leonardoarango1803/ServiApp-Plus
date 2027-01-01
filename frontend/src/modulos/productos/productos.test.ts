import { describe, expect, it } from 'vitest'
import { borrarMedias, hayPendiente } from '../../base/envio'
import { cambios, enPalabras } from './cambios'
import { bloques, clave, codigoDe, enOrden, sugerirCodigo, todas } from './combinaciones'
import { medidas } from './imagen'
import { comparada, diferencia, guardarLista, intentar, leerCosto, leerLista, llaveLista, partes, ponerCantidad, ponerDato, quitar, rechazada, revisar, revisarConteo, sumar, VACIA } from './mercaderia'
import { quePaso, seRevierte } from './movimientos'

const arroz = { productoId: 'a', codigo: 'ARR', nombre: 'Arroz', decimales: false }
const aceite = { productoId: 'b', codigo: 'ACE', nombre: 'Aceite', decimales: false }
function memoria(): Storage {
  const m: Record<string, string> = {}
  const de = { getItem: (k: string) => m[k] ?? null, setItem: (k: string, v: string) => { m[k] = v }, removeItem: (k: string) => { delete m[k] } }
  return new Proxy(de, { ownKeys: () => Object.keys(m), getOwnPropertyDescriptor: () => ({ enumerable: true, configurable: true }) }) as unknown as Storage
}

describe('lista de mercadería', () => {
  it('cada lectura suma uno', () => {
    const l = [arroz, aceite, arroz].reduce((x, p) => sumar(x, p, 1), VACIA)
    expect(l.renglones.map((r) => [r.codigo, r.cantidad])).toEqual([['ARR', 2], ['ACE', 1]])
  })
  it('conserva el costo al volver a leer', () => {
    const l = { ...VACIA, renglones: [{ ...arroz, cantidad: 1, costo: '3.5' }] }
    expect(sumar(l, arroz, 1).renglones[0]).toMatchObject({ cantidad: 2, costo: '3.5' })
  })
  it('con un envío sin respuesta no cambia', () => {
    const l = intentar(sumar(VACIA, arroz, 1), { clave: 'k', cuerpo: {} })
    expect(sumar(l, aceite, 1)).toBe(l)
    expect(ponerCantidad(l, 'a', 9)).toBe(l)
    expect(quitar(l, 'a')).toBe(l)
    expect(ponerDato(l, { desde: 'x' })).toBe(l)
    expect(intentar(l, { clave: 'otra', cuerpo: {} }).intento!.clave).toBe('k')
    expect(quitar(rechazada(l), 'a').renglones).toEqual([])
  })
  it('al contar, corregir o cambiar de lugar borra la comparación', () => {
    const l = { ...VACIA, renglones: [{ ...arroz, cantidad: 47, sistema: 50 }] }
    expect(comparada(l)).toBe(true)
    expect(diferencia(l.renglones[0]!)).toBe(-3)
    expect(comparada(ponerCantidad(l, 'a', 48))).toBe(false)
    expect(comparada(ponerDato(l, { desde: 'otro' }))).toBe(false)
    expect(comparada(ponerDato(l, { motivo: 'CONTEO' }))).toBe(true)
  })
  it('lo que se movió después de comparar se cuenta otra vez', () => {
    const l = { ...VACIA, renglones: [{ ...arroz, cantidad: 47, sistema: 50 }, { ...aceite, cantidad: 5, sistema: 5 }] }
    const r = revisar(l, new Map([['a', 49], ['b', 5]]))
    expect(r.cambiaron).toEqual(['Arroz'])
    expect(r.lista.renglones.map((x) => x.cantidad)).toEqual([null, 5])
    expect(r.lista.renglones[0]).not.toHaveProperty('sistema')
  })
  it('se guarda por persona y se borra al salir, salvo lo que espera respuesta', () => {
    const s = memoria()
    const [una, otra] = [llaveLista('ana', 'e', 's', 'ingresar'), llaveLista('ana', 'e', 's', 'contar')]
    guardarLista(s, una, sumar(VACIA, arroz, 1))
    guardarLista(s, otra, intentar(sumar(VACIA, arroz, 1), { clave: 'k', cuerpo: 1 }))
    expect(leerLista(s, una).renglones).toHaveLength(1)
    expect([hayPendiente(s, 'ana'), hayPendiente(s, 'luis')]).toEqual([true, false])
    borrarMedias(s)
    expect(leerLista(s, una)).toBe(VACIA)
    expect(leerLista(s, otra).intento!.clave).toBe('k')
    // Entra Luis: lo de Ana sigue, y a él no se le avisa.
    borrarMedias(s, 'luis')
    expect([hayPendiente(s, 'ana'), hayPendiente(s, 'luis')]).toEqual([true, false])
  })
  it('lee costos de hasta cuatro decimales', () => {
    expect(['3,5', '0.1234', '1.23456', '-1', ''].map(leerCosto)).toEqual([3.5, 0.1234, null, null, null])
    // ¿Mil quinientos o uno y medio? No se adivina.
    expect(['1,500', '12,000', '0,500', '1.500'].map(leerCosto)).toEqual([null, null, 0.5, 1.5])
  })
  it('separa almacén y estante', () => {
    expect([partes('a'), partes('a/b')]).toEqual([{ almacenId: 'a' }, { almacenId: 'a', ubicacionId: 'b' }])
  })
})

describe('combinaciones', () => {
  const ejes = [{ codigo: 'TALLA', opciones: ['S', 'M', 'L'] }, { codigo: 'COLOR', opciones: ['NEG', 'BLA'] }, { codigo: 'TELA', opciones: ['ALG', 'POL'] }]
  const abrir = (b: string[][][]) => b.flatMap((x) => todas(x.map((opciones) => ({ codigo: '', opciones })))).map(clave).sort()
  it('completas van en un pedido', () => {
    expect(bloques(todas(ejes))).toEqual([[['S', 'M', 'L'], ['NEG', 'BLA'], ['ALG', 'POL']]])
  })
  it('cinco de seis van en dos, sin la que se quitó', () => {
    const cinco = todas(ejes.slice(0, 2)).filter((c) => clave(c) !== 'L|BLA')
    expect(bloques(cinco)).toHaveLength(2)
    expect(abrir(bloques(cinco))).toEqual(cinco.map(clave).sort())
  })
  it('nunca pide una combinación que no se eligió, ni deja una sin pedir', () => {
    const t = todas(ejes)
    for (let m = 1; m < 2 ** t.length; m++) {
      const elegidas = t.filter((_, i) => m & (1 << i))
      expect(abrir(bloques(elegidas))).toEqual(elegidas.map(clave).sort())
    }
  })
  it('las tallas van en su orden, no en el del código', () => {
    const v = ['L', 'M', 'S'].map((codigo) => ({ atributos: [{ atributo: 'TALLA', codigo }] }))
    expect(enOrden(v, [{ codigo: 'TALLA', valores: [{ codigo: 'S' }, { codigo: 'M' }, { codigo: 'L' }] }]).map((x) => x.atributos[0]!.codigo)).toEqual(['S', 'M', 'L'])
  })
  it('arma códigos', () => {
    expect(codigoDe('Azul marino', [])).toBe('AZUL_MARINO')
    expect(codigoDe('Niño', ['NINO'])).toBe('NINO_2')
    expect(codigoDe('¿?', [])).toBe('X')
    expect(sugerirCodigo('Gorra negra de niño')).toBe('GOR-NEG-NIN')
    expect(sugerirCodigo('Arroz 5 kg')).toBe('ARR-5')
  })
})

it('dice qué cambió otra persona', () => {
  const antes = { nombre: 'Gorra', categoriaId: undefined, codigosBarras: ['1', '2'], stockMinimo: 0 }
  expect(cambios(antes, { ...antes, codigosBarras: ['2', '1'] })).toEqual([])
  expect(enPalabras(cambios(antes, { ...antes, categoriaId: 'x', precio: 25 }))).toBe('la categoría y el precio')
})

it('reduce la foto sin deformarla', () => {
  expect(medidas(4000, 3000)).toEqual({ ancho: 1600, alto: 1200 })
  expect(medidas(800, 600)).toEqual({ ancho: 800, alto: 600 })
  expect(medidas(150, 600)).toBeNull()
  expect(medidas(8000, 400)).toBeNull()
})

it('cuenta los movimientos en palabras', () => {
  expect(quePaso('SALIDA', 'VENTA', -1)).toBe('Se vendió')
  expect(quePaso('TRANSFERENCIA', 'TRANSFERENCIA', -5)).toBe('Salió a otro lugar de la sede')
  expect([seRevierte('INGRESO', 'COMPRA'), seRevierte('SALIDA', 'VENTA'), seRevierte('REVERSION', 'INGRESO')]).toEqual([true, false, false])
})

it('un conteo sin respuesta solo se repite si nada se movió', () => {
  const r = { productoId: 'a', codigo: 'A', nombre: 'Arroz', decimales: false, cantidad: 47, sistema: 50 }
  const l = { ...VACIA, renglones: [r], intento: { clave: 'x', cuerpo: {} } }
  // Como al comparar, no llegó; como se contó, ya se registró.
  expect([50, 47].map((n) => revisarConteo(l, new Map([['a', n]])).cambiaron)).toEqual([[], []])
  const { lista, cambiaron } = revisarConteo(l, new Map([['a', 44]]))
  expect([cambiaron, lista.intento, lista.renglones[0]!.cantidad, 'sistema' in lista.renglones[0]!]).toEqual([['Arroz'], null, null, false])
})
