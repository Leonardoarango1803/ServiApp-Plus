import { writeFileSync } from 'node:fs'
import { createServer } from 'node:net'
import { join } from 'node:path'
import { API, ARCHIVO, CLAVE, type Datos } from './datos'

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

async function llamar(metodo: string, ruta: string, token: string | null, cuerpo?: object) {
  const r = await fetch(`${API}/api/v1${ruta}`, {
    method: metodo,
    headers: { 'Content-Type': 'application/json', ...(token ? { Authorization: `Bearer ${token}` } : {}) },
    ...(cuerpo ? { body: JSON.stringify(cuerpo) } : {}),
  })
  const texto = await r.text()
  if (!r.ok) throw new Error(`${metodo} ${ruta}: ${r.status} ${texto}`)
  return texto ? JSON.parse(texto) : null
}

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

export default async function preparar() {
  const correo = await buzon(Number(process.env.CORREO_PUERTO ?? 12525))
  try {
    const marca = Date.now().toString(36)
    const operador = (await llamar('POST', '/auth/sesiones', null,
      { correo: 'operador@serviapp.test', clave: CLAVE })).tokenAcceso
    let n = 0
    const crear = async (razonSocial: string, admin: string) => {
      const ruc = `20${String(Date.now() + ++n).slice(-9)}`
      const e = await llamar('POST', '/plataforma/empresas', operador, {
        empresa: { ruc, razonSocial, rubro: 'GENERAL', correoContacto: admin,
          administrador: { correo: admin, nombre: 'Ana' } },
        plan: 'PRO', prioritaria: false, entrega: 'PANTALLA',
      })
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
        const plano = /base64/i.test(carta!)
          ? Buffer.from(carta!.split('\r\n\r\n').slice(1).join(''), 'base64').toString('utf8')
          : carta!.replace(/=\r\n/g, '').replace(/=3D/g, '=')
        return /token=([\w-]+)/.exec(plano)?.[1]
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
    const datos: Datos = { una, dos, cajero: deCaja, sinEmpresa: sin, retirado, empresa: uno }
    writeFileSync(join(import.meta.dirname, ARCHIVO), JSON.stringify(datos))
  } finally {
    correo.cerrar()
  }
}
