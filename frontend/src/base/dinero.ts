/** Dinero en céntimos enteros: sumar soles con decimales arrastra errores. */
export type Centimos = number

/** Del backend, que envía soles con dos decimales. */
export const aCentimos = (soles: number): Centimos => Math.round(soles * 100)
export const aSoles = (c: Centimos): number => c / 100

const FORMATO = new Intl.NumberFormat('es-PE', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
export const texto = (c: Centimos) => `S/ ${FORMATO.format(c / 100)}`

/** Lo que la persona escribió, o null si no es un monto. Acepta coma o punto para los decimales. */
export function leerMonto(escrito: string): Centimos | null {
  const m = /^(\d{1,9})?(?:[.,](\d{0,2}))?$/.exec(escrito.trim())
  if (!m || (!m[1] && !m[2])) return null
  return Number(m[1] ?? 0) * 100 + Number((m[2] ?? '').padEnd(2, '0'))
}

export interface Pago { medio: string; monto: Centimos }

/** Lo que falta pagar; negativo si los pagos pasan del total. */
export const falta = (total: Centimos, pagos: readonly Pago[]) => total - pagos.reduce((s, p) => s + p.monto, 0)

/** Vuelto de lo recibido en efectivo, o null si no alcanza. */
export const vuelto = (efectivo: Centimos, recibido: Centimos) => (recibido < efectivo ? null : recibido - efectivo)

/** Un medio elegido. Con `escrito` nulo toma lo que falta; si no, vale lo que la persona escribió. */
export interface Parte { medio: string; escrito: string | null }

/** Montos de cada medio: el primero sin escribir se lleva lo que queda. Un monto mal escrito cuenta como 0. */
export function repartir(total: Centimos, partes: readonly Parte[]): Pago[] {
  const fijo = partes.reduce((s, p) => s + (p.escrito === null ? 0 : leerMonto(p.escrito) ?? 0), 0)
  let resto = Math.max(0, total - fijo)
  return partes.map((p) => {
    if (p.escrito !== null) return { medio: p.medio, monto: leerMonto(p.escrito) ?? 0 }
    const monto = resto
    resto = 0
    return { medio: p.medio, monto }
  })
}
