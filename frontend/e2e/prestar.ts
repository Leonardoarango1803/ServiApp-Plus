import type { Page } from '@playwright/test'
import { llamar } from './preparar'
/** Temporal: arma /inventario/existencias con las rutas que ya existen. */
export async function prestar(page: Page, t: any) {
  await page.route('**/api/v1/inventario/existencias*', async (r) => {
    const c = new URL(r.request().url()).searchParams
    const v = await llamar('GET', `/ventas/productos?sedeId=${c.get('sedeId')}&q=${encodeURIComponent(c.get('q') ?? '')}&categoriaId=${c.get('categoriaId') ?? ''}&pagina=${c.get('pagina') ?? 0}&tamano=24`, t.token)
    let contenido = v.contenido.map((x: any) => {
      const p = x.productos?.[0]; const m = x.modelo
      return m ? { ...m, tipo: 'MODELO', unidad: 'UND', activo: true, precio: m.precioDesde, sinPrecio: !!m.sinPrecio, stockTienda: m.stock ?? 0, stockSede: m.stock ?? 0, stockMinimo: 0, porReponer: false, variantes: 2 }
        : { ...p, tipo: 'PRODUCTO', fotoProductoId: p.id, activo: true, sinPrecio: !!p.sinPrecio, stockTienda: p.stock ?? 0, stockSede: p.stock ?? 0, stockMinimo: 0, porReponer: false }
    })
    if (c.get('sinPrecio')) contenido = contenido.filter((x: any) => x.sinPrecio)
    await r.fulfill({ json: { contenido, total: v.total, pagina: 0, tamano: 24, exacto: !!v.exacto, sedeId: t.sede, almacenTiendaId: t.almacen } })
  })
}
