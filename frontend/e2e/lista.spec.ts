import { expect, test, type Page } from '@playwright/test'
import { entrar, sinDesborde } from './pasos'
import { llamar } from './preparar'
import { ingresar, producto, tienda, type Tienda } from './tienda'

const ver = (page: Page, nombre: string) => page.getByRole('group', { name: 'Ver' }).getByRole('button', { name: nombre, exact: true }).click()
const tarjetas = (page: Page) => page.locator('.estante').getByRole('link')
async function abrir(page: Page, t: Tienda) {
  await entrar(page, t.admin)
  await page.goto('/inventario')
}
const leer = async (page: Page, codigo: string) => {
  await page.getByRole('searchbox', { name: 'Buscar productos' }).fill(codigo)
  await page.keyboard.press('Enter')
}

test('por reponer, esperan precio y ya no se venden', async ({ page }) => {
  const t = await tienda()
  await producto(t, 'ARR', 'Arroz', 5, 20, { stockMinimo: 5 })
  await producto(t, 'ACE', 'Aceite', 9, 2, { stockMinimo: 5 })
  await producto(t, 'GOR', 'Gorra', null, 3)
  const viejo = await producto(t, 'VIE', 'Vieja', 7, 1)
  await llamar('PATCH', `/productos/${viejo}/estado`, t.token, { activo: false })
  await abrir(page, t)
  await expect(tarjetas(page)).toHaveCount(3)
  await ver(page, 'Por reponer')
  await expect(tarjetas(page)).toHaveCount(1)
  await expect(tarjetas(page)).toContainText('Aceite')
  await ver(page, 'Esperan precio')
  await expect(tarjetas(page)).toHaveCount(1)
  await expect(tarjetas(page)).toContainText(/Gorra.*Espera precio.*3 en tienda.+/)
  await ver(page, 'Ya no se venden')
  await expect(tarjetas(page)).toContainText('Vieja')
  await expect(tarjetas(page)).toHaveCount(1)
  await tarjetas(page).click()
  await expect(page.getByText('Ya no se vende.')).toBeVisible()
  await page.goBack()
  await expect(page.getByRole('button', { name: 'Ya no se venden' })).toHaveAttribute('aria-pressed', 'true')
  await sinDesborde(page)
  // Su código sigue ocupado: con el lector también se llega a su ficha.
  await ver(page, 'Se venden')
  await leer(page, 'VIE')
  await expect(page.getByRole('heading', { name: 'Vieja' })).toBeVisible()
})

test('una categoría incluye sus subcategorías', async ({ page }) => {
  const t = await tienda()
  const ropa = await llamar('POST', '/categorias', t.token, { nombre: 'Ropa' })
  const polos = await llamar('POST', '/categorias', t.token, { nombre: 'Polos', padreId: ropa.id })
  await producto(t, 'POL', 'Polo blanco', 30, 1, { categoriaId: polos.id })
  await producto(t, 'ARR', 'Arroz', 5, 1)
  await abrir(page, t)
  await page.getByRole('button', { name: 'Ropa', exact: true }).click()
  await expect(tarjetas(page)).toHaveCount(1)
  await expect(tarjetas(page)).toContainText('Polo blanco')
})

test('un modelo es una sola tarjeta con su stock sumado; el lector abre la variante', async ({ page }) => {
  const t = await tienda()
  const dep = await llamar('POST', '/almacenes', t.token, { codigo: 'DEP', nombre: 'Depósito', tipo: 'PRINCIPAL', sedeId: t.sede })
  const m = await llamar('POST', '/modelos-producto', t.token, { codigo: 'POLO', nombre: 'Polo básico', unidad: 'UND', costo: 22, precio: 40, atributos: ['TALLA'] })
  const g = await llamar('POST', `/modelos-producto/${m.id}/variantes/generacion`, t.token, { valores: { TALLA: ['S', 'M', 'L'] } })
  const [a, b] = g.creadas
  await ingresar(t, a.id, 4)
  await ingresar(t, b.id, 3)
  await ingresar(t, b.id, 10, dep.id)
  await abrir(page, t)
  await page.getByRole('searchbox', { name: 'Buscar productos' }).fill('polo')
  await expect(tarjetas(page)).toHaveCount(1)
  await expect(tarjetas(page)).toContainText('7 en tienda, 17 en la sede')
  await leer(page, b.codigo)
  await expect(page).toHaveURL(new RegExp(`/productos/${b.id}`))
  await page.goto('/inventario')
  await leer(page, 'POLO')
  await expect(page).toHaveURL(new RegExp(`/modelos/${m.id}`))
  await page.goto('/inventario')
  await leer(page, 'NADA-9')
  await expect(page.getByText('No encontramos NADA-9.')).toBeVisible()
})

test('más de una página se completa con «Ver más», sin repetir', async ({ page }) => {
  const t = await tienda()
  for (let i = 10; i < 40; i++) await producto(t, `P${i}`, `Producto ${i}`, 5, 0)
  await abrir(page, t)
  await expect(tarjetas(page)).toHaveCount(24)
  await page.getByRole('button', { name: 'Ver más' }).click()
  await expect(tarjetas(page)).toHaveCount(30)
  await expect(page.getByRole('button', { name: 'Ver más' })).toHaveCount(0)
})
