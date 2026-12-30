import { execFileSync } from 'node:child_process'
import { mkdtempSync, readFileSync } from 'node:fs'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { expect, test, type Page } from '@playwright/test'
import { API, datos } from './datos'
import { enInicio, entrar, escribir, sinDesborde } from './pasos'

const menu = (page: Page) => page.getByRole('navigation', { name: 'Menú principal' })

test('el cajero solo ve Ventas y Caja, y la dirección de Finanzas no le abre nada', async ({ page }) => {
  await entrar(page, datos().cajero)
  await expect(page.getByRole('main').getByRole('link')).toHaveText(['Ventas', 'Caja'])
  await menu(page).getByRole('button', { name: 'Vender' }).click()
  await expect(menu(page).getByRole('list', { name: 'Vender' }).getByRole('link')).toHaveText(['Ventas', 'Caja'])
  await expect(menu(page)).not.toContainText(/Dinero|Finanzas|Personal/)
  await page.goto('/finanzas')
  await expect(page.getByRole('heading', { name: 'No tienes acceso a Finanzas' })).toBeVisible()
  await page.getByRole('link', { name: 'Volver al inicio' }).click()
  await enInicio(page)
})

test('cada área despliega sus módulos en lista, dentro de la pantalla', async ({ page }) => {
  await entrar(page, datos().una)
  const { width, height } = page.viewportSize()!
  for (const area of ['Vender', 'Productos']) {
    await menu(page).getByRole('button', { name: area }).click()
    const cajas = await menu(page).getByRole('list', { name: area }).getByRole('link')
      .evaluateAll((l) => l.map((x) => x.getBoundingClientRect().toJSON() as DOMRect))
    expect(cajas.length).toBeGreaterThan(3)
    cajas.forEach((c, i) => {
      expect(c.left).toBeGreaterThanOrEqual(0)
      expect(c.right).toBeLessThanOrEqual(width)
      expect(c.bottom).toBeLessThanOrEqual(height)
      if (i) expect(c.top).toBeGreaterThanOrEqual(cajas[i - 1]!.bottom - 1)
    })
  }
})

test('un módulo sin pantalla lo dice, y una dirección que no existe también', async ({ page }) => {
  await entrar(page, datos().una)
  await page.goto('/inventario')
  await expect(page.getByText('Esta pantalla todavía no está lista')).toBeVisible()
  await sinDesborde(page)
  await page.goto('/no-existe')
  await expect(page.getByRole('heading', { name: 'Esta página no existe' })).toBeVisible()
})

test('el tema sigue la hora del equipo', async ({ page }) => {
  for (const [hora, momento] of [['08:00', 'manana'], ['13:00', 'tarde'], ['18:00', 'atardecer'], ['20:00', 'noche']]) {
    await page.clock.setFixedTime(new Date(`2026-12-29T${hora}:00-05:00`))
    await page.goto('/entrar')
    await expect(page.locator('html')).toHaveAttribute('data-m', momento!)
  }
})

test('sin animaciones ni transparencia si el equipo lo pide', async ({ page }) => {
  await page.emulateMedia({ reducedMotion: 'reduce' })
  await entrar(page, datos().una)
  const duraciones = await page.evaluate(() => [...document.querySelectorAll('*')]
    .map((e) => getComputedStyle(e).transitionDuration).filter((d) => !/^0s(, 0s)*$/.test(d)))
  expect(duraciones).toEqual([])
})

test('sin internet lo avisa, conserva lo escrito y no reenvía solo', async ({ page }) => {
  await page.goto('/entrar')
  let envios = 0
  await page.route('**/api/v1/auth/sesiones', (r) => { envios++; return r.abort('internetdisconnected') })
  await escribir(page, datos().una)
  await expect(page.getByRole('alert')).toContainText('No hay conexión')
  await expect(page.getByLabel('Correo')).toHaveValue(datos().una)
  await expect(page.getByLabel('Contraseña', { exact: true })).not.toHaveValue('')
  await page.waitForTimeout(1500)
  expect(envios).toBe(1)
  await page.unroute('**/api/v1/auth/sesiones')
  await page.getByRole('button', { name: 'Entrar' }).click()
  await enInicio(page)
})

test('datos ocupados o un error del sistema se explican y se puede intentar otra vez', async ({ page }) => {
  await entrar(page, datos().una)
  const ruta = '**/api/v1/modulos/disponibles'
  await page.route(ruta, (r) => r.fulfill({ status: 503, json: { codigo: 'EMPRESA_OCUPADA', detail: 'x' } }))
  await page.goto('/')
  await expect(page.getByText('Otra persona está usando estos datos')).toBeVisible()
  await page.unroute(ruta)
  await page.route(ruta, (r) => r.fulfill({ status: 500, json: { idSolicitud: 'abc-12345', detail: 'NullPointerException' } }))
  await page.getByRole('button', { name: 'Intentar otra vez' }).click()
  await expect(page.getByText('abc-12345')).toBeVisible()
  await expect(page.getByText('NullPointer')).toHaveCount(0)
  await page.unroute(ruta)
  await page.getByRole('button', { name: 'Intentar otra vez' }).click()
  await enInicio(page)
})

test('se entra y se abre un módulo solo con el teclado, con el foco a la vista', async ({ page }) => {
  const foco = async () => {
    const e = page.locator(':focus')
    const borde = await e.evaluate((x) => getComputedStyle(x).outlineStyle)
    expect(borde).toBe('solid')
    return e
  }
  await page.goto('/entrar')
  await expect(page.getByLabel('Correo')).toBeVisible()
  await page.keyboard.press('Tab')
  await expect(await foco()).toHaveAttribute('name', 'correo')
  await page.keyboard.type(datos().cajero)
  await page.keyboard.press('Tab')
  await foco()
  await page.keyboard.type('ClaveDePrueba123')
  await page.keyboard.press('Enter')
  await enInicio(page)
  await page.keyboard.press('Tab')
  await expect(await foco()).toHaveText('Inicio')
  await page.keyboard.press('Tab')
  await expect(await foco()).toHaveText('Vender')
  await page.keyboard.press('Enter')
  await page.keyboard.press('Escape')
  await expect(await foco()).toHaveText('Vender')
  await page.keyboard.press('Enter')
  await page.keyboard.press('Tab')
  await expect(await foco()).toHaveText('Ventas')
  await page.keyboard.press('Enter')
  await expect(page.getByRole('heading', { name: 'Ventas' })).toBeVisible()
})

test('en el celular el menú es una barra inferior y «Más» muestra todo', async ({ page }, info) => {
  test.skip(info.project.name !== 'celular', 'solo celular')
  await entrar(page, datos().una)
  const caja = (await menu(page).locator('.menu').boundingBox())!
  expect(caja.y + caja.height).toBeGreaterThan(700)
  await expect(menu(page).getByRole('listitem').filter({ visible: true })).toHaveCount(4)
  await page.getByRole('button', { name: 'Más' }).click()
  const dialogo = page.getByRole('dialog', { name: 'Todos tus módulos' })
  await sinDesborde(page)
  await dialogo.getByRole('link', { name: 'Finanzas' }).click()
  await expect(page.getByRole('heading', { name: 'Finanzas' })).toBeVisible()
  await expect(dialogo).toHaveCount(0)
})

test('el contrato guardado es el del backend', async ({}, info) => {
  test.skip(info.project.name !== 'escritorio', 'basta una vez')
  test.setTimeout(60_000)
  const salida = join(mkdtempSync(join(tmpdir(), 'contrato-')), 'esquema.d.ts')
  execFileSync('npx', ['openapi-typescript', `${API}/v3/api-docs`, '-o', salida])
  expect(readFileSync(salida, 'utf8') === readFileSync('src/api/esquema.d.ts', 'utf8'),
    'corre «npm run contrato» y revisa lo que cambió').toBe(true)
})
