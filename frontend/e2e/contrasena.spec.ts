import { expect, test, type Page } from '@playwright/test'
import { CLAVE, datos, enlacesDe } from './datos'
import { enInicio, entrar, escribir, salir, sinDesborde } from './pasos'
import { crearEmpresa, tokenOperador } from './preparar'

const NUEVA = 'OtraDePrueba456'

/** Espera el enlace número `n` que recibe ese correo. */
async function enlace(correo: string, n = 1): Promise<string> {
  await expect.poll(() => enlacesDe(correo).length, { timeout: 15_000 }).toBeGreaterThanOrEqual(n)
  return enlacesDe(correo)[n - 1]!
}

async function pedir(page: Page, correo: string) {
  await page.goto('/entrar')
  await page.getByRole('link', { name: 'Olvidé mi contraseña' }).click()
  await expect(page.getByRole('heading', { name: 'Recupera tu contraseña' })).toBeFocused()
  await page.getByLabel('Correo').fill(correo)
  await page.getByRole('button', { name: 'Enviar enlace' }).click()
  await expect(page.getByRole('heading', { name: 'Revisa tu correo' })).toBeVisible()
}

async function crear(page: Page, clave: string, repetida = clave, boton = 'Guardar contraseña') {
  await page.getByLabel('Contraseña nueva').fill(clave)
  await page.getByLabel('Repite la contraseña').fill(repetida)
  await page.getByRole('button', { name: boton }).click()
}

/** La empresa recién creada tarda en prepararse: mientras tanto se ve ese aviso, y al estar lista se entra. */
async function hastaSuEmpresa(page: Page) {
  const revisar = page.getByRole('button', { name: 'Ver si ya está lista' })
  const inicio = page.getByRole('heading', { name: /^Buen[oa]s / })
  await expect(async () => {
    await expect(revisar.or(inicio)).toBeVisible()
    if (await revisar.isVisible()) await revisar.click()
    await expect(inicio).toBeVisible({ timeout: 2000 })
  }).toPass({ timeout: 25_000 })
}

const nuevo = (quien: string, proyecto: string) => `${quien}-${proyecto}-${Date.now().toString(36)}@tienda.test`

test('contraseña olvidada: pide el enlace, crea otra y entra; el enlace no sirve dos veces', async ({ page }, info) => {
  const correo = datos().olvida[info.project.name]!
  await pedir(page, correo)
  await sinDesborde(page)
  await expect(page.getByText(`Si ${correo} tiene una cuenta`)).toBeVisible()
  await expect(page.getByText('Vence en 1 hora')).toBeVisible()

  const direccion = await enlace(correo)
  expect(direccion).toContain('/contrasena#?token=')
  await page.goto(direccion)
  await expect(page.getByRole('heading', { name: 'Crea tu contraseña' })).toBeVisible()
  await sinDesborde(page)
  expect(new URL(page.url()).pathname + new URL(page.url()).search + new URL(page.url()).hash).toBe('/contrasena')
  const token = direccion.split('token=')[1]!
  expect(await page.evaluate(() => JSON.stringify({ ...localStorage, ...sessionStorage, h: history.state }))).not.toContain(token)

  let envios = 0
  page.on('request', (r) => { if (r.url().endsWith('/auth/contrasena')) envios++ })
  await crear(page, 'corta')
  await expect(page.getByRole('alert')).toHaveText('Usa 8 caracteres o más')
  await expect(page.getByLabel('Contraseña nueva')).toBeFocused()
  await crear(page, NUEVA, `${NUEVA}7`)
  await expect(page.getByRole('alert')).toHaveText('Las contraseñas no son iguales')
  await expect(page.getByLabel('Repite la contraseña')).toBeFocused()
  expect(envios).toBe(0)

  await crear(page, NUEVA)
  await expect(page.getByRole('heading', { name: 'Iniciar sesión' })).toBeVisible()
  await expect(page.getByRole('status')).toContainText('Contraseña guardada')
  await escribir(page, correo, CLAVE)
  await expect(page.getByRole('alert')).toContainText('no son correctos')
  await escribir(page, correo, NUEVA)
  await enInicio(page)

  await page.goto(direccion)
  await crear(page, 'TerceraDePrueba789')
  await expect(page.getByRole('heading', { name: 'Este enlace ya no sirve' })).toBeVisible()
  await sinDesborde(page)
  // La sesión que había no se tocó.
  await page.goto('/')
  await enInicio(page)
})

test('con un correo sin cuenta se ve lo mismo, y pedir otro espera 60 segundos', async ({ page }) => {
  await page.clock.install()
  await pedir(page, 'nadie-con-cuenta@tienda.test')
  await expect(page.getByText('Si nadie-con-cuenta@tienda.test tiene una cuenta, recibirá un enlace en unos minutos')).toBeVisible()
  await page.clock.runFor(20_000)
  const boton = page.getByRole('button', { name: /^Enviar otra vez/ })
  await expect(boton).toBeDisabled()
  await expect(boton).toHaveText(/^Enviar otra vez en (39|40|41) s$/)
  await page.clock.runFor(41_000)
  await expect(boton).toHaveText('Enviar otra vez')
  await boton.click()
  await expect(page.getByRole('status')).toContainText('Pedimos otro enlace')
  await expect(boton).toBeDisabled()
  // Volver a empezar no se salta la espera ni pide otro.
  let pedidos = 0
  page.on('request', (r) => { if (r.url().endsWith('/auth/recuperacion')) pedidos++ })
  await page.getByRole('link', { name: 'Volver a iniciar sesión' }).click()
  await page.getByRole('link', { name: 'Olvidé mi contraseña' }).click()
  await expect(page.getByRole('heading', { name: 'Recupera tu contraseña' })).toBeFocused()
  await page.getByLabel('Correo').fill('Nadie-con-cuenta@tienda.test')
  await page.getByRole('button', { name: 'Enviar enlace' }).click()
  await expect(boton).toBeDisabled()
  expect(pedidos).toBe(0)
})

test('sin correo saliente, sin internet o con muchos intentos lo dice y conserva el correo', async ({ page }) => {
  const ruta = '**/api/v1/auth/recuperacion'
  await page.goto('/recuperar')
  await page.getByLabel('Correo').fill('ana@tienda.test')
  const enviar = page.getByRole('button', { name: 'Enviar enlace' })
  await page.route(ruta, (r) => r.fulfill({ status: 422, json: { codigo: 'CORREO_NO_CONFIGURADO', detail: 'x' } }))
  await enviar.click()
  await expect(page.getByRole('alert')).toContainText('Por ahora no podemos enviar enlaces. Escribe a ServiApp Plus')
  await page.unroute(ruta)
  await page.route(ruta, (r) => r.abort())
  await enviar.click()
  await expect(page.getByRole('alert')).toContainText('No hay conexión')
  await page.unroute(ruta)
  await page.route(ruta, (r) => r.fulfill({ status: 429, json: { codigo: 'DEMASIADAS_SOLICITUDES' } }))
  await enviar.click()
  await expect(page.getByRole('alert')).toContainText('Espera un minuto')
  await expect(page.getByLabel('Correo')).toHaveValue('ana@tienda.test')
})

test('al recargar la página del enlace pide abrirlo otra vez, y abrirlo en la misma pestaña funciona', async ({ page }) => {
  // También sirve si la dirección se configuró sin `#`.
  await page.goto('/contrasena?token=uno-de-mentira')
  await expect(page.getByRole('heading', { name: 'Crea tu contraseña' })).toBeVisible()
  expect(page.url()).toMatch(/\/contrasena$/)
  await page.reload()
  await expect(page.getByRole('heading', { name: 'Abre otra vez tu enlace' })).toBeVisible()
  await page.goto('/contrasena#?token=otro-de-mentira')
  await expect(page.getByRole('heading', { name: 'Crea tu contraseña' })).toBeVisible()
  expect(page.url()).toMatch(/\/contrasena$/)
  await crear(page, NUEVA)
  await page.getByRole('link', { name: 'Pedir otro enlace' }).click()
  await expect(page.getByRole('heading', { name: 'Recupera tu contraseña' })).toBeFocused()
})

test('un motivo inventado en la dirección no rompe la entrada', async ({ page }) => {
  await page.goto('/entrar?motivo=__proto__')
  await expect(page.getByRole('heading', { name: 'Iniciar sesión' })).toBeVisible()
})

test('un corte al guardar pide probar primero la contraseña nueva', async ({ page }) => {
  await page.route('**/api/v1/auth/contrasena', (r) => r.abort())
  await page.goto('/contrasena#?token=de-mentira')
  await crear(page, NUEVA)
  await expect(page.getByRole('alert')).toContainText('prueba primero a entrar con la contraseña nueva')
  await expect(page.getByLabel('Contraseña nueva')).toHaveValue(NUEVA)
})

test('con la sesión de otra persona abierta avisa, y la cierra solo después de guardar', async ({ page, context }, info) => {
  const correo = datos().presta[info.project.name]!
  await pedir(page, correo)
  const direccion = await enlace(correo)
  await entrar(page, datos().cajero)
  const otra = await context.newPage()
  await otra.goto(direccion)
  await expect(otra.getByRole('status')).toContainText(`está abierta la sesión de ${datos().cajero}`)
  await page.reload()
  await enInicio(page)
  await crear(otra, NUEVA)
  await expect(otra.getByRole('status')).toContainText('Contraseña guardada')
  await expect(page.getByRole('heading', { name: 'Iniciar sesión' })).toBeVisible()
  await escribir(otra, correo, NUEVA)
  await enInicio(otra)
})

test('si no se sabe si se guardó y hay otra sesión, se puede cerrar para probar la contraseña nueva', async ({ page, context }) => {
  await entrar(page, datos().cajero)
  const otra = await context.newPage()
  await otra.route('**/api/v1/auth/contrasena', (r) => r.abort())
  await otra.goto('/contrasena#?token=de-mentira')
  await crear(otra, NUEVA)
  await expect(otra.getByRole('alert')).toContainText('No pudimos confirmar')
  await otra.unroute('**/api/v1/auth/contrasena')
  await otra.getByRole('button', { name: 'Guardar contraseña' }).click()
  await expect(otra.getByRole('heading', { name: 'Prueba a entrar' })).toBeVisible()
  await expect(otra.getByRole('link', { name: `Seguir con la sesión de ${datos().cajero}` })).toBeVisible()
  await sinDesborde(otra)
  await otra.getByRole('button', { name: 'Cerrar la sesión abierta y entrar' }).click()
  for (const p of [page, otra]) await expect(p.getByRole('heading', { name: 'Iniciar sesión' })).toBeVisible()
})

test('lo que haga otra pestaña no quita el enlace, y el aviso de sesión abierta se actualiza', async ({ page, context }) => {
  await page.goto('/contrasena#?token=de-mentira')
  await page.getByLabel('Contraseña nueva').fill(NUEVA)
  await expect(page.getByRole('status')).toHaveCount(0)
  const otra = await context.newPage()
  await entrar(otra, datos().cajero)
  await expect(page.getByRole('status')).toContainText('está abierta otra sesión')
  await salir(otra)
  await expect(page.getByRole('status')).toHaveCount(0)
  await expect(page.getByLabel('Contraseña nueva')).toHaveValue(NUEVA)
  await page.getByRole('link', { name: 'Volver a iniciar sesión' }).click()
  await expect(page.getByRole('heading', { name: 'Iniciar sesión' })).toBeVisible()
  await page.goBack()
  await expect(page.getByRole('heading', { name: 'Abre otra vez tu enlace' })).toBeVisible()
})

test('primer acceso por correo: crea su contraseña y entra con ella', async ({ page }, info) => {
  const correo = nuevo('acceso', info.project.name)
  await crearEmpresa(await tokenOperador(), 'Librería El Sol', correo, 'CORREO')
  await page.goto(await enlace(correo))
  await crear(page, NUEVA)
  await expect(page.getByRole('status')).toContainText('Contraseña guardada')
  await escribir(page, correo, NUEVA)
  await hastaSuEmpresa(page)
})

test('clave temporal: pide una propia, distinta, y entra directo; no queda guardada', async ({ page }, info) => {
  const correo = nuevo('temporal', info.project.name)
  const { accesoNuevo } = await crearEmpresa(await tokenOperador(), 'Ferretería Norte', correo, 'PANTALLA')
  const temporal = accesoNuevo.claveTemporal as string
  await page.goto('/entrar')
  await escribir(page, correo, temporal)
  await expect(page.getByRole('heading', { name: 'Crea tu contraseña' })).toBeFocused()
  await sinDesborde(page)
  expect(await page.evaluate(() => JSON.stringify({ ...localStorage, ...sessionStorage, h: history.state }))).not.toContain(temporal)
  await crear(page, temporal, temporal, 'Guardar y entrar')
  await expect(page.getByRole('alert')).toHaveText('Elige una distinta de tu clave temporal')
  await crear(page, NUEVA, NUEVA, 'Guardar y entrar')
  await hastaSuEmpresa(page)
})

test('clave temporal vencida: lo dice y desde ahí se pide un enlace', async ({ page }) => {
  await page.route('**/api/v1/auth/sesiones', (r) =>
    r.fulfill({ status: 403, json: { codigo: 'CLAVE_TEMPORAL_VENCIDA', detail: 'x' } }))
  await page.goto('/entrar')
  await escribir(page, 'ana@tienda.test', 'abcd-efgh-jkmn')
  await expect(page.getByRole('alert')).toContainText('Tu clave temporal venció')
  await page.getByRole('link', { name: 'Olvidé mi contraseña' }).click()
  await expect(page.getByLabel('Correo')).toHaveValue('ana@tienda.test')
})

test('se recupera y se crea la contraseña solo con el teclado', async ({ page }) => {
  await page.goto('/entrar')
  const enlaceOlvide = page.getByRole('link', { name: 'Olvidé mi contraseña' })
  await expect(enlaceOlvide).toBeVisible()
  for (let i = 0; i < 5; i++) await page.keyboard.press('Tab')
  await expect(enlaceOlvide).toBeFocused()
  await page.keyboard.press('Enter')
  await expect(page.getByRole('heading', { name: 'Recupera tu contraseña' })).toBeFocused()
  await page.keyboard.press('Tab')
  await page.keyboard.type('teclado@tienda.test')
  await page.keyboard.press('Enter')
  await expect(page.getByRole('heading', { name: 'Revisa tu correo' })).toBeFocused()

  await page.goto('/contrasena#?token=de-mentira')
  await expect(page.getByLabel('Contraseña nueva')).toBeVisible()
  await page.keyboard.press('Tab')
  await expect(page.getByLabel('Contraseña nueva')).toBeFocused()
  await page.keyboard.type(NUEVA)
  await page.keyboard.press('Tab')
  await page.keyboard.press('Tab')
  await expect(page.getByLabel('Repite la contraseña')).toBeFocused()
  await page.keyboard.type(NUEVA)
  await page.keyboard.press('Enter')
  await expect(page.getByRole('heading', { name: 'Este enlace ya no sirve' })).toBeFocused()
})

test('la hoja se desliza al otro lado y, si se pidió menos movimiento, cambia sin animación', async ({ page }, info) => {
  test.skip(info.project.name !== 'escritorio', 'en el celular la hoja sube y baja en el mismo lugar')
  const centro = async () => {
    await expect(page.locator('main')).not.toHaveAttribute('data-fluye', '')
    const c = (await page.getByRole('heading', { level: 1 }).boundingBox())!
    return c.x + c.width / 2
  }
  await page.goto('/entrar')
  expect(await centro()).toBeLessThan(640)
  await page.getByRole('link', { name: 'Olvidé mi contraseña' }).click()
  await expect(page.locator('main')).toHaveAttribute('data-fluye', '')
  await expect(page.getByRole('heading', { name: 'Recupera tu contraseña' })).toBeVisible()
  expect(await centro()).toBeGreaterThan(640)
  await page.emulateMedia({ reducedMotion: 'reduce' })
  await page.getByRole('link', { name: 'Volver a iniciar sesión' }).click()
  await expect(page.getByRole('heading', { name: 'Iniciar sesión' })).toBeVisible()
  expect(await page.locator('main').getAttribute('data-fluye')).toBeNull()
  expect(await centro()).toBeLessThan(640)
})
