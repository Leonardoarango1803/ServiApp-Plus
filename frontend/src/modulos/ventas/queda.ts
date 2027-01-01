import type { Producto } from './estante'

const cantidad = (n: number) => String(Math.round(n * 1000) / 1000)

/** Lo que queda, y si no queda, dónde hay. */
export function queda(p: Producto): string {
  if (p.sinPrecio) return 'Todavía no tiene precio'
  const s = p.stock ?? 0
  if (s > 0) return s <= 6 ? `Quedan ${cantidad(s)}` : ''
  const donde = (p.otrosLugares ?? []).slice(0, 2)
    .map((o) => `${cantidad(o.cantidad ?? 0)} en ${o.ubicacion ?? o.almacen ?? o.sede}`).join(', ')
  return donde ? `Sin stock. Hay ${donde}` : 'Sin stock'
}

/** Por qué no se puede agregar, o nada. */
export function impide(p: Producto, enVenta: number, sumar: number, negativo: boolean): string {
  if (p.sinPrecio) return `${p.nombre} todavía no tiene precio en esta sede.`
  if (negativo || (p.stock ?? 0) >= enVenta + sumar) return ''
  return enVenta > 0 ? `Solo quedan ${cantidad(p.stock ?? 0)} de ${p.nombre}.` : `${p.nombre}: ${queda(p).toLowerCase()}.`
}
