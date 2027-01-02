import { expect, test, type Page } from '@playwright/test'
import { entrar, sinDesborde } from './pasos'
import { llamar } from './preparar'
import { abrirCaja, CAJERO, enVender, ficha, perderRespuesta, persona, producto, tienda, ventas, verVenta, type Tienda } from './tienda'

const vender = async (t: Tienda, productoId: string, cantidad: number, pagos: object[], mas: object = {}) =>
  (await llamar('POST', '/ventas', t.token, { sedeId: t.sede, lineas: [{ productoId, cantidad }], pagos, ...mas })) as { id: string; numero: number }

async function abrirVenta(page: Page, numero: number) {
  await page.goto('/ventas/lista')
  await page.getByRole('button', { name: new RegExp(`Venta ${numero}`) }).click()
  await page.getByRole('button', { name: 'Devolver productos' }).click()
  return page.getByRole('dialog', { name: `Devolver de la venta ${numero}` })
}

test('devuelve uno de tres: no pasa de lo que llevó, dice cuánto sale y el efectivo sale de la caja', async ({ page }) => {
  const t = await tienda()
  const sesion = await abrirCaja(t, t.admin)
  const v = await vender(t, await producto(t, 'POL', 'Polo', 40), 3, [{ medioPago: 'YAPE', monto: 120 }])
  await entrar(page, t.admin)
  const d = await abrirVenta(page, v.numero)
  await expect(d.getByRole('button', { name: /^Devolver( S\/|$)/ })).toBeDisabled()
  await d.getByRole('button', { name: 'Devolver todo' }).click()
  await expect(d.getByText(/en efectivo salen de la caja/)).toContainText('S/ 120.00')
  await d.getByRole('button', { name: 'Agregar uno de Polo' }).click()
  await expect(d.getByText('De Polo solo quedan 3 por devolver.')).toBeVisible()
  await d.getByRole('button', { name: 'Quitar uno de Polo' }).click()
  await d.getByRole('button', { name: 'Quitar uno de Polo' }).click()
  await expect(d.getByText(/aunque no pagó todo en efectivo/)).toContainText('S/ 40.00')
  await sinDesborde(page)
  await d.getByLabel('¿Por qué se devuelve?').fill('No le quedó')
  await d.getByRole('button', { name: 'Devolver S/ 40.00' }).click()
  await expect(page.getByText(/Entrega S\/ 40.00 en efectivo/)).toBeVisible()
  expect((await llamar('GET', `/cajas/sesiones/${sesion}`, t.token)).movimientos.filter((m: { monto: number }) => m.monto === 40)).toHaveLength(1)
  await page.getByRole('button', { name: new RegExp(`Venta ${v.numero}`) }).click()
  await expect(page.getByText('1 devuelto')).toBeVisible()
  await page.getByRole('button', { name: 'Devolver productos' }).click()
  await expect(d.getByText('Quedan 2 de 3')).toBeVisible()
})

test('si la debía, primero baja la deuda y no sale efectivo', async ({ page }) => {
  const t = await tienda()
  const rosa = (await llamar('POST', '/clientes', t.token, { tipoDocumento: 'DNI', numeroDocumento: '45678912', nombre: 'Rosa Quispe' })).id
  const v = await vender(t, await producto(t, 'POL', 'Polo', 40), 2, [{ medioPago: 'A_CUENTA', monto: 80 }], { clienteId: rosa })
  await entrar(page, t.admin)
  const d = await abrirVenta(page, v.numero)
  await d.getByRole('button', { name: 'Agregar uno de Polo' }).click()
  await expect(d.getByText(/deja de deber/)).toContainText('S/ 40.00')
  await expect(d.getByText(/en efectivo/)).toHaveCount(0)
  await d.getByLabel('¿Por qué se devuelve?').fill('Era otra talla')
  await d.getByRole('button', { name: 'Devolver S/ 40.00' }).click()
  await expect(page.getByText('Devolución registrada.')).toBeVisible()
  expect((await llamar('GET', `/clientes/${rosa}`, t.token)).saldo).toBe(40)
})

test('si se pierde la respuesta se comprueba desde la lista y se devuelve una vez', async ({ page }) => {
  const t = await tienda()
  await abrirCaja(t, t.admin)
  const v = await vender(t, await producto(t, 'POL', 'Polo', 40), 3, [{ medioPago: 'EFECTIVO', monto: 120 }])
  await entrar(page, t.admin)
  const d = await abrirVenta(page, v.numero)
  await d.getByRole('button', { name: 'Agregar uno de Polo' }).click()
  await d.getByLabel('¿Por qué se devuelve?').fill('No le quedó')
  await perderRespuesta(page, '/ventas/*/devoluciones')
  await d.getByRole('button', { name: 'Devolver S/ 40.00' }).click()
  await expect(page.getByText(`Devolución de S/ 40.00 de la venta ${v.numero}`)).toBeVisible()
  await page.reload()
  await page.getByRole('button', { name: 'Comprobar' }).click()
  await expect(page.getByText(/Entrega S\/ 40.00 en efectivo/)).toBeVisible()
  expect((await llamar('GET', `/ventas/${v.id}`, t.token)).lineas[0].cantidadDevuelta).toBe(1)
})

test('el cajero no devuelve', async ({ page }) => {
  const t = await tienda()
  const v = await vender(t, await producto(t, 'POL', 'Polo', 40), 1, [{ medioPago: 'YAPE', monto: 40 }])
  await entrar(page, await persona(t, CAJERO))
  await page.goto('/ventas/lista')
  await page.getByRole('button', { name: new RegExp(`Venta ${v.numero}`) }).click()
  await expect(page.getByRole('dialog').getByText('Polo')).toBeVisible()
  await expect(page.getByRole('button', { name: 'Devolver productos' })).toHaveCount(0)
})

test('vende a alguien del equipo con su descuento y a su sueldo', async ({ page }) => {
  const t = await tienda()
  await producto(t, 'POL', 'Polo', 40)
  await llamar('PUT', '/parametros/DESCUENTO_PERSONAL', t.token, { valor: '10' })
  const puesto = (await llamar('POST', '/personal/puestos', t.token, { nombre: 'Vendedora', tipoRemuneracion: 'MENSUAL', montoBase: 1200 })).id
  await llamar('POST', '/personal/empleados', t.token, { tipoDocumento: 'DNI', numeroDocumento: '41112223', nombres: 'Ana', apellidos: 'Ríos', puestoId: puesto, sedeId: t.sede, fechaIngreso: '2026-01-05' })
  await enVender(page, await persona(t, CAJERO))
  await ficha(page, 'Polo').click()
  const venta = await verVenta(page)
  await venta.getByRole('button', { name: /Clientes varios/ }).click()
  await page.getByRole('button', { name: 'Equipo' }).click()
  await page.getByRole('button', { name: /Ana/ }).click()
  await expect(venta.getByText('Descuento de personal')).toBeVisible()
  await expect(venta.locator('.total')).toContainText('S/ 36.00')
  await sinDesborde(page)
  await venta.getByLabel(/Con su descuento/).uncheck()
  await expect(venta.locator('.total')).toContainText('S/ 40.00')
  await venta.getByLabel(/Con su descuento/).check()
  await expect(venta.locator('.total')).toContainText('S/ 36.00')
  await venta.getByRole('button', { name: 'Cobrar' }).click()
  await expect(venta.getByRole('button', { name: 'A cuenta' })).toHaveCount(0)
  await venta.getByRole('button', { name: 'A su sueldo' }).click()
  await venta.getByRole('button', { name: 'Confirmar' }).click()
  await expect(venta.getByRole('heading', { name: 'Venta registrada' })).toBeVisible()
  expect(await ventas(t)).toMatchObject([{ total: 36, pagos: [{ medioPago: 'PLANILLA', monto: 36 }] }])
  // Cargada al sueldo no se devuelve por partes.
  await entrar(page, t.admin)
  await page.goto('/ventas/lista')
  await page.getByRole('button', { name: /Venta 1\b/ }).click()
  await expect(page.getByRole('button', { name: 'Anular la venta' })).toBeVisible()
  await expect(page.getByRole('button', { name: 'Devolver productos' })).toHaveCount(0)
})

test('quien se cobra a sí mismo ve un aviso y puede seguir', async ({ page }) => {
  const t = await tienda()
  await producto(t, 'POL', 'Polo', 40)
  const yo = ((await llamar('GET', '/usuarios', t.token)) as { id: string; correo: string }[]).find((u) => u.correo === t.admin)!
  const puesto = (await llamar('POST', '/personal/puestos', t.token, { nombre: 'Encargada', tipoRemuneracion: 'MENSUAL', montoBase: 1500 })).id
  await llamar('POST', '/personal/empleados', t.token, { tipoDocumento: 'DNI', numeroDocumento: '41112224', nombres: 'Lucía', apellidos: 'Paz', puestoId: puesto, sedeId: t.sede, usuarioId: yo.id, fechaIngreso: '2026-01-05' })
  await enVender(page, t.admin)
  await ficha(page, 'Polo').click()
  const venta = await verVenta(page)
  await venta.getByRole('button', { name: /Clientes varios/ }).click()
  await page.getByRole('button', { name: 'Equipo' }).click()
  await page.getByRole('button', { name: /Lucía Paz, tú/ }).click()
  await expect(venta.getByText(/Te estás cobrando a ti/)).toBeVisible()
  await venta.getByRole('button', { name: 'Cobrar' }).click()
  await venta.getByRole('button', { name: 'Yape' }).click()
  await venta.getByRole('button', { name: 'Confirmar' }).click()
  await expect(venta.getByRole('heading', { name: 'Venta registrada' })).toBeVisible()
})

test('vende a cuenta, devuelve una parte, cobra el resto y la caja cuadra', async ({ page }) => {
  const t = await tienda()
  const sesion = await abrirCaja(t, t.admin, 100)
  const rosa = (await llamar('POST', '/clientes', t.token, { tipoDocumento: 'DNI', numeroDocumento: '45678912', nombre: 'Rosa Quispe' })).id
  const v = await vender(t, await producto(t, 'POL', 'Polo', 40), 3, [{ medioPago: 'A_CUENTA', monto: 100 }, { medioPago: 'EFECTIVO', monto: 20 }], { clienteId: rosa })
  await entrar(page, t.admin)
  const d = await abrirVenta(page, v.numero)
  await d.getByRole('button', { name: 'Agregar uno de Polo' }).click()
  await d.getByLabel('¿Por qué se devuelve?').fill('Le sobró')
  await d.getByRole('button', { name: 'Devolver S/ 40.00' }).click()
  await expect(page.getByText('Devolución registrada.')).toBeVisible()
  await page.goto(`/ventas/por-cobrar/${rosa}`)
  await expect(page.getByText(`Venta ${v.numero}`, { exact: true })).toBeVisible()
  await page.getByRole('button', { name: 'Efectivo' }).click()
  await page.getByRole('button', { name: 'Cobrar S/ 60.00' }).click()
  await expect(page.getByText(/No debe nada en/)).toBeVisible()
  const caja = await llamar('GET', `/cajas/sesiones/${sesion}`, t.token)
  expect(caja.movimientos.reduce((s: number, m: { tipo: string; monto: number }) => s + (m.tipo === 'EGRESO' ? -m.monto : m.monto), 0) + 100).toBe(180)
})
