/** Códigos de SUNAT de peso, volumen y longitud. Lo demás se cuenta entero. */
const POR_MEDIDA = new Set(['KGM', 'GRM', 'TNE', 'LBR', 'ONZ', 'LTR', 'MLT', 'GLL', 'MTR', 'CMT', 'MMT', 'MTK', 'MTQ'])
export const seMide = (codigoSunat: unknown) => POR_MEDIDA.has(String(codigoSunat ?? '').toUpperCase())

/** Cantidad válida, o null. */
export function leerCantidad(escrita: string, decimales: boolean): number | null {
  const t = escrita.trim().replace(',', '.')
  if (!(decimales ? /^\d{1,6}(\.\d{1,3})?$/ : /^\d{1,6}$/).test(t)) return null
  return Number(t) > 0 ? Number(t) : null
}

export const redondear = (n: number) => Math.round(n * 1000) / 1000
const FORMATO = new Intl.NumberFormat('es-PE', { maximumFractionDigits: 3 })
export const cuantos = (n: number | undefined) => FORMATO.format(n ?? 0)
