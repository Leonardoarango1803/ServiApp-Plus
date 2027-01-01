import { expect, test } from '@playwright/test'
import { API, datos } from './datos'
import { enInicio, entrar, escribir, salir, sinDesborde } from './pasos'
import { tokenDe } from './preparar'

test('con una sola empresa llega directo al inicio, y ningún token queda en el navegador', async ({ page, context }) => {
  await page.goto('/')
  await expect(page).toHaveURL(/\/entrar$/)
  await sinDesborde(page)
  await escribir(page, datos().una)
  await enInicio(page)
  await sinDesborde(page)
  const guardado = await page.evaluate(() => JSON.stringify({ ...localStorage, ...sessionStorage }))
  expect(guardado).not.toMatch(/eyJ/)
  expect(await page.evaluate(() => document.cookie)).toBe('')
  const [cookie] = await context.cookies(`${new URL(page.url()).origin}/api/v1/auth/sesiones`)
  expect(cookie).toMatchObject({ httpOnly: true, secure: true, sameSite: 'Strict', path: '/api/v1/auth/sesiones' })
  expect(guardado).not.toContain(cookie!.value)
})

test('una contraseña equivocada lo dice, conserva el correo y deja intentar otra vez', async ({ page }) => {
  await page.goto('/entrar')
  await escribir(page, datos().una, 'otra-clave')
  await expect(page.getByRole('alert')).toHaveText('El correo o la contraseña no son correctos.')
  await expect(page.getByLabel('Correo')).toHaveValue(datos().una)
  await expect(page.getByLabel('Contraseña', { exact: true })).toBeFocused()
  await escribir(page, datos().una)
  await enInicio(page)
})

test('tras cinco fallos sugiere esperar, y ante demasiados intentos no borra lo escrito', async ({ page }) => {
  await page.goto('/entrar')
  for (let i = 0; i < 5; i++) {
    await escribir(page, 'nadie@tienda.test', 'otra-clave')
    await expect(page.getByLabel('Contraseña', { exact: true })).toHaveValue('')
  }
  await expect(page.getByRole('alert')).toContainText('espera 15 minutos')
  await page.route('**/api/v1/auth/sesiones', (r) => r.fulfill({ status: 429, json: { codigo: 'DEMASIADAS_SOLICITUDES' } }))
  await escribir(page, 'nadie@tienda.test', 'otra-clave')
  await expect(page.getByRole('alert')).toContainText('Espera un minuto')
  await expect(page.getByLabel('Contraseña', { exact: true })).toHaveValue('otra-clave')
})

test('con dos empresas elige una y después la cambia sin escribir su contraseña', async ({ page }) => {
  await page.goto('/entrar')
  await escribir(page, datos().dos)
  await expect(page.getByRole('heading', { name: 'Elige tu empresa' })).toBeVisible()
  await sinDesborde(page)
  await page.getByRole('button', { name: 'Boutique Alma' }).click()
  await enInicio(page)
  await page.getByRole('button', { name: 'Tu cuenta' }).click()
  await expect(page.getByRole('button', { name: /Boutique Alma/ })).toBeDisabled()
  await page.getByRole('button', { name: /Mercado Don Julio/ }).click()
  await enInicio(page)
  await page.getByRole('button', { name: 'Tu cuenta' }).click()
  await expect(page.getByRole('button', { name: /Mercado Don Julio/ })).toBeDisabled()
})

test('reconoce sus empresas por su nombre comercial y su logo, y si se llaman igual por su razón social', async ({ page }) => {
  await page.goto('/entrar')
  await escribir(page, datos().varias)
  const fila = (texto: string) => page.getByRole('button', { name: texto })
  const conLogo = fila('Tienda Kusi Inversiones Kusi S.A.C.')
  await expect(conLogo).toBeVisible()
  await expect(fila('Tienda Kusi Comercial Kusi Norte E.I.R.L.')).toBeVisible()
  await expect(fila('Boutique Alma')).toHaveText('BABoutique Alma')
  await expect.poll(() => conLogo.locator('img').evaluate((i: HTMLImageElement) => i.naturalWidth)).toBe(300)
  await expect(page.locator('.empresas img')).toHaveCount(1)
  await sinDesborde(page)

  await conLogo.click()
  await enInicio(page)
  await page.getByRole('button', { name: 'Tu cuenta' }).click()
  await expect(conLogo).toBeDisabled()
  await expect(conLogo.locator('img')).toBeVisible()
  await sinDesborde(page)
  await fila('Tienda Kusi Comercial').click()
  await enInicio(page)
  await page.getByRole('button', { name: 'Tu cuenta' }).click()
  await expect(fila('Tienda Kusi Comercial')).toBeDisabled()
})

test('si no llega la marca de una empresa, la ve con su razón social y la elige igual', async ({ page }) => {
  await page.route(`**/api/v1/mis-empresas/${datos().kusi}/marca`, (r) => r.fulfill({ status: 503, json: {} }))
  await page.goto('/entrar')
  await escribir(page, datos().varias)
  await expect(page.getByRole('button', { name: 'Tienda Kusi' })).toHaveCount(1)
  await page.getByRole('button', { name: 'Inversiones Kusi S.A.C.' }).click()
  await enInicio(page)
})

test('puede elegir mientras las marcas todavía no llegan', async ({ page }) => {
  let soltar = () => {}
  const espera = new Promise<void>((r) => { soltar = r })
  await page.route('**/api/v1/mis-empresas/**', async (r) => { await espera; await r.continue().catch(() => {}) })
  await page.goto('/entrar')
  await escribir(page, datos().varias)
  await page.getByRole('button', { name: 'Boutique Alma' }).click()
  await enInicio(page)
  soltar()
  await page.getByRole('button', { name: 'Tu cuenta' }).click()
  await expect(page.getByRole('button', { name: 'Tienda Kusi' })).toHaveCount(2)
})

test('una empresa en preparación se ve y no se puede elegir', async ({ page }) => {
  await page.route('**/api/v1/auth/sesiones', async (r) => {
    const respuesta = await r.fetch()
    const sesion = await respuesta.json()
    Object.assign(sesion.empresas[0], { estado: 'PENDIENTE', seleccionable: false })
    await r.fulfill({ response: respuesta, json: sesion })
  })
  await page.goto('/entrar')
  await escribir(page, datos().dos)
  await expect(page.getByRole('button', { name: /La estamos preparando/ })).toBeDisabled()
})

test('sin empresa explica qué hacer', async ({ page }) => {
  await page.goto('/entrar')
  await escribir(page, datos().sinEmpresa)
  await expect(page.getByRole('heading', { name: 'Todavía no puedes entrar a una empresa' })).toBeVisible()
  await expect(page.getByText('pide a quien la administra')).toBeVisible()
  await page.getByRole('button', { name: 'Salir' }).click()
  await expect(page.getByRole('heading', { name: 'Iniciar sesión' })).toBeVisible()
})

test('sigue dentro al recargar, en la misma pantalla', async ({ page }) => {
  await entrar(page, datos().una)
  await page.goto('/ventas')
  await expect(page.getByRole('heading', { name: 'Vender' })).toBeVisible()
  await page.reload()
  await expect(page.getByRole('heading', { name: 'Vender' })).toBeVisible()
})

test('dos pestañas que recargan a la vez siguen dentro', async ({ page, context }) => {
  await entrar(page, datos().una)
  const otra = await context.newPage()
  for (let i = 0; i < 4; i++) {
    await Promise.all([page.goto('/'), otra.goto('/')])
    await Promise.all([enInicio(page), enInicio(otra)])
  }
})

test('si otra pestaña cambia de empresa, esta pasa a la nueva', async ({ page, context }) => {
  await entrar(page, datos().dos, 'Boutique Alma')
  const otra = await context.newPage()
  await otra.goto('/')
  await enInicio(otra)
  await otra.getByRole('button', { name: 'Tu cuenta' }).click()
  await otra.getByRole('button', { name: /Mercado Don Julio/ }).click()
  await expect(page.getByText('Cambiaste de empresa en otra pestaña')).toBeVisible()
  await expect(page.getByRole('status').getByText('Mercado Don Julio')).toBeVisible()
  await page.getByRole('button', { name: 'Tu cuenta' }).click()
  await expect(page.getByRole('button', { name: /Mercado Don Julio/ })).toBeDisabled()
})

test('sin acceso, su siguiente acción lo lleva a la entrada y al volver regresa a donde estaba', async ({ page }, info) => {
  const persona = datos().retirado[info.project.name]!
  await entrar(page, persona.correo)
  await page.goto('/caja')
  await expect(page.getByRole('heading', { name: 'Caja' })).toBeVisible()
  const estado = async (activo: boolean) => {
    const token = await tokenDe(datos().una, datos().empresa)
    const r = await fetch(`${API}/api/v1/usuarios/${persona.id}/estado`, { method: 'PATCH',
      headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${token}` }, body: JSON.stringify({ activo }) })
    expect(r.ok).toBe(true)
  }
  await estado(false)
  await page.reload()
  await expect(page.getByRole('heading', { name: 'Iniciar sesión' })).toBeVisible()
  await expect(page.getByRole('status')).toContainText('Tu sesión terminó')
  await estado(true)
  await escribir(page, persona.correo)
  await expect(page.getByRole('heading', { name: 'Caja' })).toBeVisible()
})

test('salir cierra las dos pestañas y retroceder no muestra la empresa', async ({ page, context }) => {
  await entrar(page, datos().una)
  const otra = await context.newPage()
  await otra.goto('/ventas')
  await expect(otra.getByRole('heading', { name: 'Vender' })).toBeVisible()
  await salir(page)
  for (const p of [page, otra]) await expect(p.getByRole('heading', { name: 'Iniciar sesión' })).toBeVisible()
  await expect(page.getByRole('status')).toContainText('Saliste')
  expect(await context.cookies(`${new URL(page.url()).origin}/api/v1/auth/sesiones`)).toEqual([])
  for (const p of [page, otra]) {
    await p.goBack().catch(() => {})
    await expect(p.getByText('Mercado Don Julio')).toHaveCount(0)
    await expect(p.getByRole('button', { name: 'Tu cuenta' })).toHaveCount(0)
  }
})
