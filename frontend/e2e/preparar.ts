import { writeFileSync } from 'node:fs'
import { createServer } from 'node:net'
import { join } from 'node:path'
import { API, ARCHIVO, CLAVE, guardarCarta, plana, vaciarCartas, type Datos } from './datos'

/** Correo saliente de mentira: solo guarda lo que recibe, para sacar los enlaces de invitación. */
function buzon(puerto: number) {
  const cartas: string[] = []
  const servidor = createServer((s) => {
    let texto = ''
    let cuerpo = false
    s.write('220 prueba\r\n')
    s.on('data', (d) => {
      texto += d.toString('utf8')
      for (;;) {
        const fin = cuerpo ? texto.indexOf('\r\n.\r\n') : texto.indexOf('\r\n')
        if (fin < 0) return
        const parte = texto.slice(0, fin)
        texto = texto.slice(fin + (cuerpo ? 5 : 2))
        if (cuerpo) {
          cartas.push(parte)
          guardarCarta(parte)
          cuerpo = false
          s.write('250 ok\r\n')
        } else if (/^DATA/i.test(parte)) {
          cuerpo = true
          s.write('354 siga\r\n')
        } else if (/^QUIT/i.test(parte)) {
          s.end('221 adios\r\n')
        } else {
          s.write('250 ok\r\n')
        }
      }
    })
    s.on('error', () => {})
  })
  return new Promise<{ cartas: string[]; cerrar: () => void }>((ok) =>
    servidor.listen(puerto, '127.0.0.1', () => ok({ cartas, cerrar: () => servidor.close() })))
}

/** Entra y elige la empresa: el token de acceso va con la cookie de la misma sesión. */
export async function tokenDe(correo: string, empresaId: string): Promise<string> {
  const sesion = await fetch(`${API}/api/v1/auth/sesiones`, { method: 'POST',
    headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ correo, clave: CLAVE }) })
  const { tokenAcceso } = await sesion.json()
  const r = await fetch(`${API}/api/v1/auth/sesiones/actual/empresa`, { method: 'PUT',
    headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${tokenAcceso}`,
      Cookie: sesion.headers.getSetCookie()[0]!.split(';')[0]! },
    body: JSON.stringify({ empresaId }) })
  if (!r.ok) throw new Error(`Elegir empresa: ${r.status} ${await r.text()}`)
  return (await r.json()).tokenAcceso
}

export async function llamar(metodo: string, ruta: string, token: string | null, cuerpo?: object) {
  const r = await fetch(`${API}/api/v1${ruta}`, {
    method: metodo,
    headers: { 'Content-Type': 'application/json', ...(token ? { Authorization: `Bearer ${token}` } : {}) },
    ...(cuerpo ? { body: JSON.stringify(cuerpo) } : {}),
  })
  const texto = await r.text()
  if (!r.ok) throw new Error(`${metodo} ${ruta}: ${r.status} ${texto}`)
  return texto ? JSON.parse(texto) : null
}

/** Logo ancho de mentira, de 300 × 120. */
const LOGO = 'iVBORw0KGgoAAAANSUhEUgAAASwAAAB4BAMAAAC6O9ITAAAAGFBMVEXWRUEAAAD/////0loAAAAAAAAAAAAAAABfoKrfAAAACHRSTlP/AP//AAAAAL8MOAcAAAIBSURBVHja7ZtNboQwDEa/OHOAsOu6J4g09z/CqJyg6rqbyQVSuoCR+Ekiikb4G9XZJbB4enaMg8B1YBwCwzIswzIsw3rCuMwnQ9JEmT9vXEcCtQQTIirct7buFDnlwtLWwJHqwzKIBBFcBG3CSjSlIc2wBhqqCUXIZE0sQiZrghE2WSONsMkacYROFpAAoZMFDMz9VqKDShC+GAKDNc3HW1Wa4S7VS1cAyL1WO5jqUHpggjYVfKTB8tfaRBUrNqen5FYzgmr5VbDld6woYMVdS2djldR4fay4YxOcj1UW47WxKl6iLlZNi9fFqlqJ2gWCYVz2xmp15f3JHD9fLVuNUEUL4mtgtcqAN1srrGZaR7NlWIex2pvNmy3DMizDMizDej5Wbt6azZZhHcfqW7f2Zkt2b7ZsufUiWD1Hxq9fJOW9qfX5L4O4PmV9v1Vu/FBN+cxQHgpn0oquD+UCkRlkFU7wRV0nyyrsxEwgq/S+o6DrbFmlupX1ZUHCdu22pupBYGvz+DufqoyVb7WJcmNz04wgANfVvrHW/MbGkX6RJAiEWMF6+b9hOcLUgoAwuQLxgczxxRACviiGEcvRyRpzK7DJGrEcm6xpJwYyWROWI5P1qFuBS9YDy7FwdctHtWMK4fy3SYa/27ptY0MQx27Wy8+WKf99te7UsAzLsAzr+PgFKx1Z51G9O6QAAAAASUVORK5CYII='

async function hasta<T>(que: string, busca: () => Promise<T | undefined> | T | undefined): Promise<T> {
  for (let i = 0; i < 120; i++) {
    const x = await busca()
    if (x !== undefined) return x
    await new Promise((r) => setTimeout(r, 500))
  }
  throw new Error(`No llegó: ${que}`)
}

const entrar = async (correo: string) =>
  (await llamar('POST', '/auth/sesiones', null, { correo, clave: CLAVE }))

export const tokenOperador = async () => (await llamar('POST', '/auth/sesiones', null,
  { correo: 'operador@serviapp.test', clave: CLAVE })).tokenAcceso as string

/** `PANTALLA` devuelve la clave temporal y `CORREO` envía el enlace. */
export function crearEmpresa(operador: string, razonSocial: string, admin: string, entrega: 'PANTALLA' | 'CORREO') {
  const ruc = `20${String(Math.floor(Math.random() * 1e9)).padStart(9, '0')}`
  return llamar('POST', '/plataforma/empresas', operador, {
    empresa: { ruc, razonSocial, rubro: 'GENERAL', correoContacto: admin, administrador: { correo: admin, nombre: 'Ana' } },
    plan: 'PRO', prioritaria: false, entrega,
  })
}

export default async function preparar() {
  vaciarCartas()
  const correo = await buzon(Number(process.env.CORREO_PUERTO ?? 12525))
  try {
    const marca = Date.now().toString(36)
    const operador = await tokenOperador()
    const crear = async (razonSocial: string, admin: string) => {
      const e = await crearEmpresa(operador, razonSocial, admin, 'PANTALLA')
      await llamar('POST', '/auth/clave-inicial', null,
        { correo: admin, claveTemporal: e.accesoNuevo.claveTemporal, clave: CLAVE })
      return (e.id ?? e.empresaId) as string
    }
    const lista = (admin: string, id: string) => hasta('empresa lista', async () => {
      const s = await entrar(admin)
      return s.empresas.some((x: { id: string; seleccionable: boolean }) => x.id === id && x.seleccionable) || undefined
    })
    const invitar = async (token: string, a: string, rolId: string, clave: boolean) => {
      const u = await llamar('POST', '/usuarios', token, { correo: a, nombre: 'Persona', roles: [rolId] })
      const enlace = await hasta(`invitación de ${a}`, () => {
        const i = correo.cartas.findIndex((c) => c.includes(a))
        if (i < 0) return undefined
        const [carta] = correo.cartas.splice(i, 1)
        return /token=([\w-]+)/.exec(plana(carta!))?.[1]
      })
      await llamar('POST', '/auth/invitaciones/aceptacion', null, { token: enlace, ...(clave ? { clave: CLAVE } : {}) })
      return u.id as string
    }

    const una = `una-${marca}@tienda.test`
    const dos = `dos-${marca}@tienda.test`
    const uno = await crear('Mercado Don Julio', una)
    const alma = await crear('Boutique Alma', dos)
    await Promise.all([lista(una, uno), lista(dos, alma)])
    const tUno = await tokenDe(una, uno)
    const roles = await llamar('GET', '/roles', tUno)
    const administrador = roles[0].id as string
    const cajero = (await llamar('POST', '/roles', tUno,
      { nombre: 'Cajero', permisos: ['VENTAS:VER', 'VENTAS:CREAR', 'CAJA:VER', 'CAJA:OPERAR'] })).id as string

    await invitar(tUno, dos, administrador, true)
    const deCaja = `caja-${marca}@tienda.test`
    await invitar(tUno, deCaja, cajero, true)
    const sin = `sin-${marca}@tienda.test`
    await llamar('PATCH', `/usuarios/${await invitar(tUno, sin, cajero, true)}/estado`, tUno, { activo: false })
    const retirado: Record<string, { correo: string; id: string }> = {}
    for (const p of ['escritorio', 'celular']) {
      const c = `retira-${p}-${marca}@tienda.test`
      retirado[p] = { correo: c, id: await invitar(tUno, c, cajero, true) }
    }
    const olvida: Record<string, string> = {}
    const presta: Record<string, string> = {}
    const otraEmpresa: Record<string, string> = {}
    const tAlma = await tokenDe(dos, alma)
    const deAlma = (await llamar('GET', '/roles', tAlma))[0].id as string
    for (const p of ['escritorio', 'celular']) {
      await invitar(tUno, olvida[p] = `olvida-${p}-${marca}@tienda.test`, cajero, true)
      await invitar(tAlma, otraEmpresa[p] = `alma-${p}-${marca}@tienda.test`, deAlma, true)
      await invitar(tUno, presta[p] = `presta-${p}-${marca}@tienda.test`, cajero, true)
    }
    // Dos empresas que se llaman igual para sus clientes, y solo una con logo.
    const kusi = await Promise.all(['Inversiones Kusi S.A.C.', 'Comercial Kusi Norte E.I.R.L.'].map(async (razon, i) => {
      const admin = `kusi${i}-${marca}@tienda.test`
      const id = await crear(razon, admin)
      await lista(admin, id)
      await llamar('PUT', `/plataforma/empresas/${id}/marca`, operador, { nombreComercial: 'Tienda Kusi' })
      return { id, admin }
    }))
    const cuerpo = new FormData()
    cuerpo.set('archivo', new Blob([Buffer.from(LOGO, 'base64')], { type: 'image/png' }), 'logo.png')
    const subida = await fetch(`${API}/api/v1/plataforma/empresas/${kusi[0]!.id}/marca/logo`,
      { method: 'PUT', headers: { Authorization: `Bearer ${operador}` }, body: cuerpo })
    if (!subida.ok) throw new Error(`Logo: ${subida.status} ${await subida.text()}`)
    const varias = `varias-${marca}@tienda.test`
    await invitar(tAlma, varias, deAlma, true)
    for (const k of kusi) {
      const t = await tokenDe(k.admin, k.id)
      await invitar(t, varias, (await llamar('GET', '/roles', t))[0].id, false)
    }

    const delEquipo = async (correo: string, rol: string) => {
      const o = await llamar('POST', '/plataforma/operadores', operador, { correo, nombre: 'Equipo', rol, entrega: 'PANTALLA' })
      if (o.accesoNuevo?.claveTemporal) {
        await llamar('POST', '/auth/clave-inicial', null, { correo, claveTemporal: o.accesoNuevo.claveTemporal, clave: CLAVE })
      }
      return o.id as string
    }
    const [ventas, soporte, ambos] = ['ventas', 'soporte', 'ambos'].map((p) => `${p}-${marca}@serviapp.test`) as [string, string, string]
    await delEquipo(ventas, 'VENTAS')
    await delEquipo(soporte, 'SOPORTE')
    await invitar(tAlma, ambos, deAlma, true)
    await delEquipo(ambos, 'ADMIN')
    const exequipo: Datos['exequipo'] = {}
    for (const p of ['escritorio', 'celular']) {
      const c = `exequipo-${p}-${marca}@serviapp.test`
      exequipo[p] = { correo: c, id: await delEquipo(c, 'SOPORTE') }
    }

    const datos: Datos = { una, dos, cajero: deCaja, sinEmpresa: sin, retirado, olvida, presta, otraEmpresa, empresa: uno, alma, rolCajero: cajero, varias, kusi: kusi[0]!.id, ventas, soporte, ambos, exequipo }
    writeFileSync(join(import.meta.dirname, ARCHIVO), JSON.stringify(datos))
    // El buzón sigue abierto: las pruebas reciben enlaces.
    return correo.cerrar
  } catch (e) {
    correo.cerrar()
    throw e
  }
}
