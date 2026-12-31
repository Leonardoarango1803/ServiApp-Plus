import { expect, test, type Page } from '@playwright/test'
import { datos } from './datos'
import { enInicio, entrar, escribir, sinDesborde } from './pasos'
import { llamar, tokenOperador } from './preparar'

const cuenta = (page: Page) => page.getByRole('button', { name: 'Tu cuenta' }).click()
const fila = (page: Page, nombre: string) => page.getByRole('button', { name: nombre })
const secciones = (page: Page) => page.getByRole('main').getByRole('link')

async function enGestion(page: Page, ruta = '/gestion') {
  await expect(page.getByRole('banner')).toContainText('Gestión de empresas')
  await expect(page).toHaveURL(new RegExp(`${ruta}$`))
}

async function alEquipo(page: Page, correo: string) {
  await page.goto('/entrar')
  await escribir(page, correo)
}

test('quien solo es del equipo entra directo, y su menú no muestra lo que su rol no usa', async ({ page }) => {
  await alEquipo(page, datos().ventas)
  await enGestion(page)
  await enInicio(page)
  await expect(secciones(page)).toHaveText(['Empresas', 'Pagos', 'Planes'])
  await expect(page.getByRole('navigation')).not.toContainText(/Ajustes|Respaldos/)
  await sinDesborde(page)
  await secciones(page).filter({ hasText: 'Pagos' }).click()
  await expect(page.getByText('Esta pantalla todavía no está lista')).toBeVisible()

  await page.goto('/gestion/ajustes')
  await expect(page.getByRole('heading', { name: 'No tienes acceso a Ajustes' })).toBeVisible()
  await page.getByRole('link', { name: 'Volver a Hoy' }).click()
  await enInicio(page)
  await page.goto('/gestion/otra')
  await expect(page.getByRole('heading', { name: 'Esta página no existe' })).toBeVisible()

  // Sin empresas no hay a dónde más ir, tampoco escribiendo la dirección.
  await cuenta(page)
  await expect(page.getByRole('dialog').getByRole('listitem')).toHaveCount(0)
  await page.goto('/caja')
  await enGestion(page)
})

test('soporte ve Respaldos y no Ajustes', async ({ page }) => {
  await alEquipo(page, datos().soporte)
  await enGestion(page)
  await expect(secciones(page)).toHaveText(['Empresas', 'Pagos', 'Planes', 'Respaldos'])
})

test('quien también tiene una tienda elige, y pasa de una a otra sin escribir su contraseña', async ({ page }, info) => {
  await alEquipo(page, datos().ambos)
  await expect(page.getByRole('heading', { name: '¿A dónde quieres entrar?' })).toBeVisible()
  await expect(page.locator('.empresas b')).toHaveText(['Gestión de empresas', 'Boutique Alma'])
  await sinDesborde(page)
  await fila(page, 'Gestión de empresas').click()
  await enGestion(page)
  await expect(secciones(page)).toHaveText(['Empresas', 'Pagos', 'Planes', 'Ajustes'])
  if (info.project.name === 'celular') {
    await page.getByRole('button', { name: 'Más' }).click()
    await page.getByRole('dialog', { name: 'Todas las secciones' }).getByRole('link', { name: 'Ajustes' }).click()
    await enGestion(page, '/gestion/ajustes')
  }

  await cuenta(page)
  await expect(fila(page, 'Gestión de empresas Estás aquí')).toBeDisabled()
  await sinDesborde(page)
  await fila(page, 'Boutique Alma').click()
  await enInicio(page)
  await expect(page.getByRole('banner')).toContainText('Boutique Alma')
  await expect(page.getByRole('main')).toBeFocused()

  await cuenta(page)
  await expect(fila(page, 'Boutique Alma')).toBeDisabled()
  await fila(page, 'Gestión de empresas').click()
  await enGestion(page)
  await expect(page.getByRole('main')).toBeFocused()
  // Vuelve a la que ya había elegido sin pedir otra sesión.
  let pedidas = 0
  await page.route('**/api/v1/auth/**', (r) => { pedidas++; return r.continue() })
  await cuenta(page)
  await fila(page, 'Boutique Alma').click()
  await expect(page.getByRole('banner')).toContainText('Boutique Alma')
  expect(pedidas).toBe(0)
})

test('si en otra pestaña elige una empresa, la de Gestión de empresas sigue ahí', async ({ page, context }) => {
  await alEquipo(page, datos().ambos)
  await fila(page, 'Gestión de empresas').click()
  await page.goto('/gestion/planes')
  await enGestion(page, '/gestion/planes')
  const otra = await context.newPage()
  await otra.goto('/')
  const recarga = page.waitForEvent('load')
  await fila(otra, 'Boutique Alma').click()
  await enInicio(otra)
  await recarga
  await enGestion(page, '/gestion/planes')
  await expect(page.getByRole('heading', { name: 'Planes' })).toBeVisible()
  // Y no movió a la otra.
  await cuenta(page)
  await expect(fila(page, 'Boutique Alma')).toBeEnabled()
  await expect(otra.getByRole('banner')).toContainText('Boutique Alma')
})

test('quien no es del equipo ve que esa página no existe, y no la descarga', async ({ page, browser }) => {
  const archivos: string[] = []
  page.on('request', (r) => archivos.push(r.url()))
  await entrar(page, datos().cajero)
  await cuenta(page)
  await expect(page.getByRole('dialog')).not.toContainText('Gestión de empresas')
  for (const ruta of ['/gestion', '/gestion/empresas']) {
    await page.goto(ruta)
    await expect(page.getByRole('heading', { name: 'Esta página no existe' })).toBeVisible()
  }
  expect(archivos.filter((a) => /Gestion/.test(a))).toEqual([])

  // Quien sí es del equipo descarga ese archivo: el nombre que se busca es el correcto.
  const otra = await (await browser.newContext()).newPage()
  const suyos: string[] = []
  otra.on('request', (r) => suyos.push(r.url()))
  await alEquipo(otra, datos().ventas)
  await enGestion(otra)
  expect(suyos.filter((a) => /Gestion/.test(a))).toHaveLength(1)
  await otra.context().close()
})

test('retirado del equipo, al recargar vuelve a la entrada; de vuelta, regresa a donde estaba', async ({ page }, info) => {
  const persona = datos().exequipo[info.project.name]!
  await alEquipo(page, persona.correo)
  await enGestion(page)
  await page.goto('/gestion/respaldos')
  await expect(page.getByRole('heading', { name: 'Respaldos' })).toBeVisible()
  const estado = async (activo: boolean) =>
    llamar('PATCH', `/plataforma/operadores/${persona.id}/estado`, await tokenOperador(), { activo })
  await estado(false)
  await page.reload()
  await expect(page.getByRole('status')).toContainText('Tu sesión terminó')
  await escribir(page, persona.correo)
  await expect(page.getByRole('heading', { name: 'Todavía no puedes entrar a una empresa' })).toBeVisible()
  await page.getByRole('button', { name: 'Salir' }).click()
  await estado(true)
  await page.goto(`/entrar?${new URLSearchParams({ volver: '/gestion/respaldos' })}`)
  await escribir(page, persona.correo)
  await enGestion(page, '/gestion/respaldos')

  // Con otro rol también vuelve a entrar, y ve lo que le toca ahora.
  await llamar('PUT', `/plataforma/operadores/${persona.id}/rol`, await tokenOperador(), { rol: 'VENTAS' })
  await page.reload()
  await expect(page.getByRole('status')).toContainText('Tu sesión terminó')
  await escribir(page, persona.correo)
  await expect(page.getByRole('heading', { name: 'No tienes acceso a Respaldos' })).toBeVisible()
})

test('si la base de su tienda no responde, puede salir y entrar a Gestión de empresas', async ({ page }) => {
  await alEquipo(page, datos().ambos)
  await fila(page, 'Boutique Alma').click()
  await enInicio(page)
  await page.route('**/api/v1/auth/sesiones/renovacion', (r) => r.fulfill({ status: 503, json: { codigo: 'EMPRESA_NO_DISPONIBLE' } }))
  await page.goto('/gestion')
  await expect(page.getByRole('heading', { name: 'No pudimos abrir la aplicación' })).toBeVisible()
  await sinDesborde(page)
  await page.getByRole('button', { name: 'Salir' }).click()
  await escribir(page, datos().ambos)
  await fila(page, 'Gestión de empresas').click()
  await enGestion(page)
})

test('si no se puede descargar Gestión de empresas, retroceder devuelve a la tienda', async ({ page }) => {
  await alEquipo(page, datos().ambos)
  await fila(page, 'Boutique Alma').click()
  await enInicio(page)
  await page.route('**/Gestion-*.js', (r) => r.abort())
  await cuenta(page)
  await fila(page, 'Gestión de empresas').click()
  await expect(page.getByRole('heading', { name: 'Algo salió mal' })).toBeVisible()
  await page.goBack()
  await enInicio(page)
  await page.goForward()
  await page.unroute('**/Gestion-*.js')
  await page.getByRole('button', { name: 'Cargar otra vez' }).click()
  await enGestion(page)
})

test('con su tienda todavía en preparación, igual puede entrar a Gestión de empresas', async ({ page }) => {
  await page.route('**/api/v1/auth/sesiones', async (r) => {
    const respuesta = await r.fetch()
    const sesion = await respuesta.json()
    Object.assign(sesion.empresas[0], { estado: 'PENDIENTE', seleccionable: false })
    await r.fulfill({ response: respuesta, json: sesion })
  })
  await alEquipo(page, datos().ambos)
  await expect(page.getByRole('button', { name: /La estamos preparando/ })).toBeDisabled()
  await fila(page, 'Gestión de empresas').click()
  await enGestion(page)
})
