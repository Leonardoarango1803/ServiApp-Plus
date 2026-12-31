import { expect, test, type Page } from '@playwright/test'
import { CLAVE, datos, enlacesDe } from './datos'
import { enInicio, enlaceRecibido, entrar, escribir, sinDesborde } from './pasos'
import { llamar, tokenDe } from './preparar'

const NUEVA = 'OtraDePrueba456'

/** El plan de la empresa admite 20 usuarios: cada prueba deja libre el lugar de los suyos. */
let invitados: string[] = []
test.afterEach(async () => {
  const token = await tokenDe(datos().una, datos().empresa)
  const estados = new Map<string, string>((await llamar('GET', '/usuarios', token)).map((u: { id: string; estado: string }) => [u.id, u.estado]))
  for (const id of invitados) {
    if (estados.get(id) === 'PENDIENTE') await llamar('DELETE', `/usuarios/${id}/invitacion`, token)
    if (estados.get(id) === 'ACTIVO') await llamar('PATCH', `/usuarios/${id}/estado`, token, { activo: false })
  }
  invitados = []
})

async function invitar(correo: string, nombre = 'Brenda Soto') {
  const token = await tokenDe(datos().una, datos().empresa)
  const yaTenia = enlacesDe(correo, 'invitacion').length
  const u = await llamar('POST', '/usuarios', token, { correo, nombre, roles: [datos().rolCajero] })
  invitados.push(u.id)
  return {
    enlace: await enlaceRecibido(correo, 'invitacion', yaTenia),
    cancelar: () => llamar('DELETE', `/usuarios/${u.id}/invitacion`, token),
  }
}

const nuevo = (quien: string, proyecto: string) => `${quien}-${proyecto}-${Date.now().toString(36)}@tienda.test`
const titulo = (page: Page, name: string | RegExp) => expect(page.getByRole('heading', { name })).toBeVisible()

async function crear(page: Page, clave = NUEVA) {
  await page.getByLabel('Crea tu contraseña').fill(clave)
  await page.getByLabel('Repite la contraseña').fill(clave)
  await page.getByRole('button', { name: 'Aceptar invitación' }).click()
}

test('sin cuenta: ve la empresa y el rol, crea su contraseña, acepta y entra', async ({ page }, info) => {
  const correo = nuevo('brenda', info.project.name)
  const { enlace } = await invitar(correo)
  expect(enlace).toContain('/invitacion#?token=')
  await page.goto(enlace)
  await titulo(page, 'Únete a Mercado Don Julio')
  await sinDesborde(page)
  await expect(page.getByText('Te invitaron como Cajero')).toBeVisible()
  await expect(page.getByText(/Puedes aceptar hasta el \S+ \d+ de \S+ a las? \d+:\d\d\s[ap]\.\sm\.$/)).toBeVisible()
  await expect(page.getByText(`Entrarás con el correo ${correo}`)).toBeVisible()
  await expect(page.getByText('la nueva la reemplaza y se cierran tus sesiones')).toBeVisible()
  await expect(page.getByLabel('Correo')).toHaveCount(0)

  const token = enlace.split('token=')[1]!
  expect(page.url()).toMatch(/\/invitacion$/)
  expect(await page.evaluate(() => JSON.stringify({ ...localStorage, ...sessionStorage, h: history.state }))).not.toContain(token)

  await crear(page, 'corta')
  await expect(page.getByRole('alert')).toHaveText('Usa 8 caracteres o más')
  await crear(page)
  await expect(page.getByRole('heading', { name: 'Ya eres parte de Mercado Don Julio' })).toBeFocused()
  await sinDesborde(page)
  await page.getByRole('link', { name: 'Iniciar sesión' }).click()
  await titulo(page, 'Iniciar sesión')
  await escribir(page, correo, NUEVA)
  await enInicio(page)

  // Usada: ya no sirve.
  await page.goto(enlace)
  await titulo(page, 'Esta invitación ya no sirve')
})

test('con cuenta en otra empresa: solo acepta, y al entrar puede elegir la nueva', async ({ page }, info) => {
  const correo = datos().otraEmpresa[info.project.name]!
  const { enlace } = await invitar(correo, 'Ana')
  await page.goto(enlace)
  await expect(page.getByText(`Ya tienes una cuenta con ${correo}`)).toBeVisible()
  await expect(page.locator('input')).toHaveCount(0)
  // Un corte antes de llegar al sistema: se puede repetir.
  await page.route('**/api/v1/auth/invitaciones/aceptacion', (r) => r.abort(), { times: 1 })
  await page.getByRole('button', { name: 'Aceptar invitación' }).click()
  await expect(page.getByRole('alert')).toContainText('No pudimos confirmar si se aceptó')
  await page.getByRole('button', { name: 'Aceptar invitación' }).click()
  await titulo(page, 'Ya eres parte de Mercado Don Julio')
  await expect(page.getByText('tu contraseña de siempre')).toBeVisible()
  await page.getByRole('link', { name: 'Iniciar sesión' }).click()
  await escribir(page, correo, CLAVE)
  await titulo(page, 'Elige tu empresa')
  await page.getByRole('button', { name: 'Mercado Don Julio' }).click()
  await enInicio(page)
})

test('una que no existe, y otra cancelada mientras la lee, dicen que ya no sirven', async ({ page }, info) => {
  await page.goto('/invitacion#?token=de-mentira')
  await titulo(page, 'Esta invitación ya no sirve')
  await sinDesborde(page)
  const { enlace, cancelar } = await invitar(nuevo('cancelada', info.project.name))
  // En la misma pestaña, sin recargar.
  await page.goto(enlace)
  await titulo(page, 'Únete a Mercado Don Julio')
  await cancelar()
  await crear(page)
  await titulo(page, 'Esta invitación ya no sirve')
  await expect(page.getByText('Pide otra a quien te invitó')).toBeVisible()
})

test('un corte al abrir o al aceptar se puede repetir, y si ya se aceptó manda a iniciar sesión', async ({ page }, info) => {
  const consulta = '**/api/v1/auth/invitaciones/consulta'
  const aceptacion = '**/api/v1/auth/invitaciones/aceptacion'
  const { enlace } = await invitar(nuevo('corte', info.project.name))
  await page.route(consulta, (r) => r.abort())
  await page.goto(enlace)
  await titulo(page, 'No pudimos abrir tu invitación')
  await page.unroute(consulta)
  await page.getByRole('button', { name: 'Intentar otra vez' }).click()
  await titulo(page, 'Únete a Mercado Don Julio')

  // No llegó al sistema: se repite y sigue vigente.
  await page.route(aceptacion, (r) => r.abort(), { times: 1 })
  await crear(page)
  await expect(page.getByRole('alert')).toContainText('No pudimos confirmar si se aceptó')
  // Llegó, pero la respuesta se perdió.
  await page.route(aceptacion, async (r) => { await r.fetch(); await r.abort() }, { times: 1 })
  await page.getByRole('button', { name: 'Aceptar invitación' }).click()
  await expect(page.getByRole('button', { name: 'Aceptar invitación' })).toBeEnabled()
  await page.getByRole('button', { name: 'Aceptar invitación' }).click()
  await titulo(page, 'Prueba a iniciar sesión')
})

test('recargar pide abrir otra vez la invitación, y un enlace no sirve para la otra página', async ({ page }) => {
  await page.goto('/invitacion?token=de-mentira')
  await titulo(page, 'Esta invitación ya no sirve')
  // Cambia de página sin recargar: el token sigue en memoria, pero no es para ella.
  const ir = (ruta: string) => page.evaluate((r) => { history.pushState(null, '', r); dispatchEvent(new PopStateEvent('popstate')) }, ruta)
  await ir('/contrasena')
  await titulo(page, 'Abre otra vez tu enlace')
  await ir('/invitacion')
  await titulo(page, 'Esta invitación ya no sirve')
  await page.reload()
  await titulo(page, 'Abre otra vez tu invitación')
})

test('abrir otra vez el mismo enlace en la pestaña la vuelve a mostrar', async ({ page }, info) => {
  const { enlace } = await invitar(nuevo('repite', info.project.name))
  await page.goto(enlace)
  await titulo(page, 'Únete a Mercado Don Julio')
  await page.goto(enlace)
  await expect(page).toHaveURL(/\/invitacion$/)
  await titulo(page, 'Únete a Mercado Don Julio')
  await crear(page)
  await titulo(page, 'Ya eres parte de Mercado Don Julio')
  await page.goto(enlace)
  await titulo(page, 'Esta invitación ya no sirve')
})

test('la respuesta de una invitación no pisa la que se abrió después', async ({ page }, info) => {
  const { enlace } = await invitar(nuevo('lenta', info.project.name))
  const { enlace: otro } = await invitar(nuevo('siguiente', info.project.name), 'Luisa Rey')
  let soltar = () => {}
  const espera = new Promise<void>((r) => { soltar = r })
  const respondida = page.waitForResponse('**/api/v1/auth/invitaciones/aceptacion')
  await page.route('**/api/v1/auth/invitaciones/aceptacion', async (r) => { await espera; await r.continue() }, { times: 1 })
  await page.goto(enlace)
  await crear(page)
  await page.goto(otro)
  await expect(page.getByText('siguiente-')).toBeVisible()
  soltar()
  await respondida
  await crear(page)
  await titulo(page, 'Ya eres parte de Mercado Don Julio')
  await expect(page.getByText('siguiente-')).toBeVisible()
})

test('si el correo se verificó mientras tanto, no promete una contraseña que no se guardó', async ({ page }, info) => {
  const correo = nuevo('dospestanas', info.project.name)
  const { enlace } = await invitar(correo)
  const tAlma = await tokenDe(datos().dos, datos().alma)
  const rol = (await llamar('GET', '/roles', tAlma))[0].id
  await llamar('POST', '/usuarios', tAlma, { correo, nombre: 'Brenda', roles: [rol] })
  const segunda = await enlaceRecibido(correo, 'invitacion', 1)
  await page.goto(enlace)
  await titulo(page, 'Únete a Mercado Don Julio')
  await llamar('POST', '/auth/invitaciones/aceptacion', null, { token: segunda.split('token=')[1], clave: CLAVE })
  await crear(page)
  await titulo(page, 'Ya eres parte de Mercado Don Julio')
  await expect(page.getByText('tu contraseña de siempre')).toBeVisible()
})

test('con otra sesión abierta, aceptar no la cierra y deja elegir', async ({ page, context }, info) => {
  const correo = nuevo('conluis', info.project.name)
  const { enlace } = await invitar(correo)
  await entrar(page, datos().cajero)
  const otra = await context.newPage()
  await otra.goto(enlace)
  await crear(otra)
  await titulo(otra, 'Ya eres parte de Mercado Don Julio')
  await expect(otra.getByRole('link', { name: `Seguir con la sesión de ${datos().cajero}` })).toBeVisible()
  await page.reload()
  await enInicio(page)
  await otra.getByRole('button', { name: 'Cerrar la sesión abierta y entrar' }).click()
  for (const p of [page, otra]) await titulo(p, 'Iniciar sesión')
  await escribir(otra, correo, NUEVA)
  await enInicio(otra)
})

test('se acepta solo con el teclado', async ({ page }, info) => {
  const { enlace } = await invitar(nuevo('teclado', info.project.name))
  await page.goto(enlace)
  await titulo(page, 'Únete a Mercado Don Julio')
  await page.keyboard.press('Tab')
  await expect(page.getByLabel('Crea tu contraseña')).toBeFocused()
  await page.keyboard.type(NUEVA)
  await page.keyboard.press('Tab')
  await page.keyboard.press('Tab')
  await page.keyboard.type(NUEVA)
  await page.keyboard.press('Enter')
  await expect(page.getByRole('heading', { name: 'Ya eres parte de Mercado Don Julio' })).toBeFocused()
  await page.keyboard.press('Tab')
  await page.keyboard.press('Enter')
  await titulo(page, 'Iniciar sesión')
})
