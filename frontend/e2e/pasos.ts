import { expect, type Page } from '@playwright/test'
import { CLAVE } from './datos'

export async function escribir(page: Page, correo: string, clave = CLAVE) {
  await page.getByLabel('Correo').fill(correo)
  await page.getByLabel('Contraseña', { exact: true }).fill(clave)
  await page.getByRole('button', { name: 'Entrar' }).click()
}

export async function entrar(page: Page, correo: string, empresa?: string) {
  await page.goto('/entrar')
  await escribir(page, correo)
  if (empresa) await page.getByRole('button', { name: empresa }).click()
  await enInicio(page)
}

export const enInicio = (page: Page) =>
  expect(page.getByRole('heading', { name: /^Buen[oa]s (días|tardes|noches)$/ })).toBeVisible()

export async function salir(page: Page) {
  await page.getByRole('button', { name: 'Tu cuenta' }).click()
  await page.getByRole('button', { name: 'Salir' }).click()
}

/** Nada se sale por los lados. */
export async function sinDesborde(page: Page) {
  const [ancho, vista] = await page.evaluate(() => [document.documentElement.scrollWidth, innerWidth])
  expect(ancho).toBeLessThanOrEqual(vista!)
}
