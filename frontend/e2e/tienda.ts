import type { Page } from '@playwright/test'
import { CLAVE, enlacesDe } from './datos'
import { entrar } from './pasos'
import { crearEmpresa, llamar, tokenDe, tokenOperador } from './preparar'

/** Una empresa nueva para cada prueba: nadie más vende en sus cajas. */
export interface Tienda {
  admin: string
  empresa: string
  token: string
  sede: string
  almacen: string
  caja: string
}

let cuenta = 0
const marca = () => `${Date.now().toString(36)}${process.env.TEST_WORKER_INDEX ?? ''}${cuenta++}`

async function hasta<T>(que: string, busca: () => Promise<T | undefined> | T | undefined): Promise<T> {
  for (let i = 0; i < 80; i++) {
    const x = await busca()
    if (x !== undefined) return x
    await new Promise((r) => setTimeout(r, 250))
  }
  throw new Error(`No llegó: ${que}`)
}

export async function tienda(config: { modoCaja?: string; cajaObligatoria?: boolean; toleranciaCaja?: number } = {}): Promise<Tienda> {
  const admin = `tienda-${marca()}@tienda.test`
  const e = await crearEmpresa(await tokenOperador(), 'Bodega Rosita', admin, 'PANTALLA')
  await llamar('POST', '/auth/clave-inicial', null, { correo: admin, claveTemporal: e.accesoNuevo.claveTemporal, clave: CLAVE })
  const empresa = (e.id ?? e.empresaId) as string
  const token = await hasta('empresa lista', () => tokenDe(admin, empresa).catch(() => undefined))
  const sede = (await llamar('GET', '/sedes', token))[0].id as string
  const almacen = (await llamar('GET', '/almacenes', token))[0].id as string
  const caja = (await llamar('POST', '/cajas', token, { sedeId: sede, codigo: 'C1', nombre: 'Caja 1' })).id as string
  await llamar('PUT', '/cajas/configuracion', token, { sedeId: sede, modoCaja: 'POR_USUARIO', cajaObligatoria: true, toleranciaCaja: 5, ...config })
  return { admin, empresa, token, sede, almacen, caja }
}

export async function ingresar(t: Tienda, productoId: string, cantidad: number, almacenId = t.almacen) {
  await llamar('POST', '/inventario/ingresos', t.token, { almacenId, motivo: 'COMPRA', lineas: [{ productoId, cantidad, costoUnitario: 1 }] })
}

export async function producto(t: Tienda, codigo: string, nombre: string, precio: number | null, stock = 20, mas: object = {}) {
  const p = await llamar('POST', '/productos', t.token, { codigo, nombre, unidad: 'UND', costo: 1, ...(precio === null ? {} : { precio }), ...mas })
  if (stock) await ingresar(t, p.id, stock)
  return p.id as string
}

/** Invita a alguien con esos permisos y devuelve su correo. */
export async function persona(t: Tienda, permisos: string[], sedes?: string[]) {
  const correo = `persona-${marca()}@tienda.test`
  const rol = await llamar('POST', '/roles', t.token, { nombre: `Rol ${correo.slice(8, 20)}`, permisos })
  const u = await llamar('POST', '/usuarios', t.token, { correo, nombre: 'Persona', roles: [rol.id] })
  const enlace = await hasta(`invitación de ${correo}`, () => enlacesDe(correo, 'invitacion')[0])
  await llamar('POST', '/auth/invitaciones/aceptacion', null, { token: enlace.split('token=')[1], clave: CLAVE })
  if (sedes) await llamar('PUT', `/usuarios/${u.id}/sedes`, t.token, { sedeIds: sedes, sedePorDefectoId: sedes[0] })
  return correo
}
export const CAJERO = ['VENTAS:VER', 'VENTAS:CREAR', 'CAJA:VER', 'CAJA:OPERAR']

export const abrirCaja = async (t: Tienda, correo: string, fondoInicial = 100) =>
  (await llamar('POST', '/cajas/sesiones', await tokenDe(correo, t.empresa), { cajaId: t.caja, fondoInicial })).id as string

export const ventas = async (t: Tienda) => (await llamar('GET', `/ventas?sedeId=${t.sede}`, t.token)).contenido as
  { numero: number; total: number; estado: string; pagos: { medioPago: string; monto: number }[] }[]

export async function enVender(page: Page, correo: string) {
  await entrar(page, correo)
  await page.goto('/ventas')
}

/** En el celular la venta se abre desde su barra; en la computadora siempre está a la vista. */
export async function verVenta(page: Page) {
  if (page.viewportSize()!.width <= 860) await page.locator('.barra-venta').click()
  return page.getByRole('complementary', { name: 'Venta' })
}

export const ficha = (page: Page, nombre: string) => page.locator('.estante').getByRole('button', { name: nombre })

/** El backend atiende, pero la respuesta se pierde. Solo la primera vez. */
export async function perderRespuesta(page: Page, ruta: string) {
  let perdida = false
  await page.route(`**/api/v1${ruta}`, async (r) => {
    if (r.request().method() !== 'POST' || perdida) return r.fallback()
    perdida = true
    await r.fetch()
    await r.abort('connectionreset')
  })
}
