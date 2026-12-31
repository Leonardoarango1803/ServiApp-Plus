import { beforeEach, describe, expect, it } from 'vitest'
import { GestorSesion, MARCA, type Motivo } from './sesion'

globalThis.location ??= { origin: 'http://app.test' } as Location

const b64 = (o: object) => Buffer.from(JSON.stringify(o)).toString('base64url')
const EMPRESAS = [{ id: 'e1', razonSocial: 'Uno', estado: 'ACTIVA', seleccionable: true }]

/** Navegador de mentira: una cookie, un almacén y un turno que comparten todas las pestañas. */
class Navegador {
  datos = new Map<string, string>()
  pestanas: { gestor: GestorSesion; dejada: Motivo | null }[] = []
  cola: Promise<unknown> = Promise.resolve()
  emitidos = 0
  cookie: string | null = null
  gastadas = new Set<string>()
  empresa: string | null = null
  persona = 'p1'
  validos = new Set<string>()
  registro: string[] = []
  hora = 0
  sinRed = false
  rechazaTodo = false
  alRenovar: () => void = () => {}
  alElegir: () => Promise<void> | void = () => {}

  almacen = {
    getItem: (k: string) => this.datos.get(k) ?? null,
    setItem: (k: string, v: string) => void this.datos.set(k, v),
    removeItem: (k: string) => void this.datos.delete(k),
  }

  emitir() {
    const n = ++this.emitidos
    this.cookie = `r${n}`
    const tokenAcceso = `x.${b64({ sub: this.persona, correo: 'ana@tienda.test', n })}.y`
    this.validos.add(tokenAcceso)
    return Response.json({ tokenAcceso, expiraEnSegundos: 900, permisos: ['VENTAS:VER'], empresas: EMPRESAS,
      ...(this.empresa ? { empresaId: this.empresa } : {}) })
  }

  fetch = (async (entrada: RequestInfo | URL, init?: RequestInit) => {
    const r = entrada instanceof Request ? entrada : new Request(new URL(String(entrada), 'http://app.test'), init)
    const ruta = new URL(r.url).pathname.replace('/api/v1', '')
    const token = r.headers.get('Authorization')?.replace('Bearer ', '')
    await new Promise((s) => setTimeout(s, 1))
    this.registro.push(`${r.method} ${ruta}`)
    if (this.sinRed) throw new TypeError('Failed to fetch')
    if (ruta === '/auth/sesiones' || ruta === '/auth/clave-inicial') return this.emitir()
    if (ruta === '/auth/sesiones/renovacion') {
      this.alRenovar()
      if (!this.cookie || this.gastadas.has(this.cookie)) return new Response('{}', { status: 401 })
      this.gastadas.add(this.cookie)
      return this.emitir()
    }
    if (ruta === '/auth/sesiones/cierre') {
      if (this.cookie) this.gastadas.add(this.cookie)
      this.cookie = null
      return new Response(null, { status: 204 })
    }
    if (!token || !this.validos.has(token) || (this.rechazaTodo && ruta === '/ventas')) return new Response('{}', { status: 401 })
    if (ruta === '/auth/sesiones/actual/empresa') {
      await this.alElegir()
      if (!this.cookie || this.gastadas.has(this.cookie)) return new Response('{}', { status: 401 })
      this.gastadas.add(this.cookie)
      this.empresa = ((await r.json()) as { empresaId: string }).empresaId
      return this.emitir()
    }
    return Response.json({ ruta, cuerpo: r.method === 'POST' ? await r.text() : null })
  }) as typeof fetch

  abrir() {
    const p: { gestor: GestorSesion; dejada: Motivo | null } = { dejada: null, gestor: null! }
    p.gestor = new GestorSesion({
      fetch: this.fetch,
      almacen: this.almacen,
      turno: <T>(t: () => Promise<T>) => {
        const r = this.cola.then(t)
        this.cola = r.catch(() => {})
        return r
      },
      dejarPagina: (m) => { p.dejada = m },
      ahora: () => this.hora,
    })
    this.pestanas.push(p)
    return p
  }

  veces = (linea: string) => this.registro.filter((x) => x === linea).length
}

const get = (ruta = '/ventas') => new Request(`http://app.test/api/v1${ruta}`)
const post = () => new Request('http://app.test/api/v1/ventas', { method: 'POST', body: 'venta' })
const pausa = (ms = 40) => new Promise((r) => setTimeout(r, ms))
const RENUEVA = 'POST /auth/sesiones/renovacion'

let n: Navegador
beforeEach(() => { n = new Navegador() })

async function dentro() {
  const p = n.abrir()
  await p.gestor.entrar('ana@tienda.test', 'x')
  await p.gestor.elegirEmpresa('e1')
  return p
}

describe('sesión', () => {
  it('guarda en el navegador quién entró y dónde, sin ningún token', async () => {
    await dentro()
    expect([...n.datos]).toEqual([[MARCA, 'p1/e1']])
  })

  it('se recupera al recargar', async () => {
    await dentro()
    const otra = n.abrir()
    expect(await otra.gestor.recuperar()).toBe(true)
    expect(otra.gestor.sesion()).toMatchObject({ personaId: 'p1', empresaId: 'e1', correo: 'ana@tienda.test' })
  })

  it('sin haber entrado no pregunta al sistema', async () => {
    expect(await n.abrir().gestor.recuperar()).toBe(false)
    expect(n.registro).toEqual([])
  })

  it('crear la contraseña con la clave temporal entra, espera su turno y no guarda ninguna clave', async () => {
    const [p, otra] = [n.abrir(), await dentro()]
    n.registro = []
    n.persona = 'p2'
    n.empresa = null
    let libera = () => {}
    n.cola = new Promise<void>((r) => { libera = r })
    const creada = p.gestor.crearClave('luis@tienda.test', 'abcd-efgh-jkmn', 'nueva-clave')
    await pausa()
    expect(n.registro).toEqual([])
    libera()
    expect(await creada).toMatchObject({ personaId: 'p2' })
    expect([...n.datos]).toEqual([[MARCA, 'p2/']])
    otra.gestor.alCambiarMarca()
    expect(otra.dejada).toBe('cambio')
  })

  it('tras crear la contraseña desde un enlace cierra la sesión que había y dice por qué', async () => {
    const p = await dentro()
    await p.gestor.salir('clave')
    expect(p.dejada).toBe('clave')
    expect(p.gestor.sesion()).toBeNull()
    expect(n.cookie).toBeNull()
  })

  it('una página que no depende de la sesión olvida la que cambió, sin irse, y sabe que hay otra', async () => {
    const p = await dentro()
    p.gestor.soltar()
    expect(p.gestor.sesion()).not.toBeNull()
    n.datos.set(MARCA, 'p2/e1')
    p.gestor.soltar()
    expect(p.gestor.sesion()).toBeNull()
    expect(p.gestor.haySesion()).toBe(true)
    expect(p.dejada).toBeNull()
    n.datos.set(MARCA, 'por-cerrar')
    expect(p.gestor.haySesion()).toBe(false)
  })

  it('si al recargar ya no sirve, lo dice', async () => {
    await dentro()
    n.cookie = null
    const otra = n.abrir()
    expect(await otra.gestor.recuperar()).toBe(false)
    expect(otra.gestor.sesionVencida()).toBe(true)
    expect(n.datos.has(MARCA)).toBe(false)
  })

  it('sin conexión al recargar avisa y no la da por terminada', async () => {
    await dentro()
    n.sinRed = true
    await expect(n.abrir().gestor.recuperar()).rejects.toMatchObject({ codigo: 'SIN_CONEXION' })
    expect(n.datos.has(MARCA)).toBe(true)
  })

  it('renueva antes de que venza', async () => {
    const p = await dentro()
    n.hora = 880_000
    expect((await p.gestor.pedir(get())).status).toBe(200)
    expect(n.veces(RENUEVA)).toBe(1)
    expect(n.veces('GET /ventas')).toBe(1)
  })

  it('ante varios 401 renueva una vez y repite cada llamada una vez, con su contenido', async () => {
    const p = await dentro()
    n.validos.clear()
    const r = await Promise.all([p.gestor.pedir(get()), p.gestor.pedir(post()), p.gestor.pedir(get('/caja'))])
    expect(r.map((x) => x.status)).toEqual([200, 200, 200])
    expect(await r[1]!.json()).toMatchObject({ cuerpo: 'venta' })
    expect(n.veces(RENUEVA)).toBe(1)
    expect(n.veces('POST /ventas')).toBe(2)
  })

  it('dos pestañas que renuevan a la vez siguen dentro', async () => {
    const a = await dentro()
    const b = n.abrir()
    await b.gestor.recuperar()
    n.hora = 880_000
    const r = await Promise.all([a.gestor.pedir(get()), b.gestor.pedir(get())])
    expect(r.map((x) => x.status)).toEqual([200, 200])
    expect([a.dejada, b.dejada]).toEqual([null, null])
  })

  it('si la renovación se rechaza, termina la sesión', async () => {
    const p = await dentro()
    n.validos.clear()
    n.cookie = null
    void p.gestor.pedir(get())
    await pausa()
    expect(p.dejada).toBe('terminada')
    expect(n.datos.has(MARCA)).toBe(false)
  })

  it('tras un corte repite sola una consulta, pero nunca lo que registra algo', async () => {
    const p = await dentro()
    n.sinRed = true
    await expect(p.gestor.pedir(post())).rejects.toMatchObject({ codigo: 'SIN_CONEXION' })
    await expect(p.gestor.pedir(get())).rejects.toMatchObject({ codigo: 'SIN_CONEXION' })
    expect(n.veces('POST /ventas')).toBe(1)
    expect(n.veces('GET /ventas')).toBe(2)
  })

  it('no envía nada si otra pestaña cambió de empresa', async () => {
    const a = await dentro()
    const b = n.abrir()
    await b.gestor.recuperar()
    await b.gestor.elegirEmpresa('e2')
    void a.gestor.pedir(post())
    await pausa()
    expect(a.dejada).toBe('cambio')
    expect(n.veces('POST /ventas')).toBe(0)
  })

  it('no repite en la empresa nueva una llamada hecha para la anterior', async () => {
    const p = await dentro()
    n.validos.clear()
    n.alRenovar = () => { n.empresa = 'e2' }
    void p.gestor.pedir(post())
    await pausa()
    expect(n.veces('POST /ventas')).toBe(1)
    expect(p.dejada).toBe('cambio')
  })

  it('no envía a la empresa nueva lo que esperaba mientras se elegía', async () => {
    const p = await dentro()
    let seguir = () => {}
    n.alElegir = () => new Promise<void>((r) => { seguir = r })
    const eleccion = p.gestor.elegirEmpresa('e2')
    await pausa(5)
    n.hora = 880_000
    void p.gestor.pedir(post())
    await pausa(5)
    seguir()
    await eleccion
    await pausa()
    expect(p.gestor.sesion()?.empresaId).toBe('e2')
    expect(n.veces('POST /ventas')).toBe(0)
  })

  it('si tras renovar se sigue rechazando, cierra también en el sistema', async () => {
    const p = await dentro()
    n.rechazaTodo = true
    void p.gestor.pedir(get())
    await pausa()
    expect(p.dejada).toBe('terminada')
    expect(n.veces('POST /auth/sesiones/cierre')).toBe(1)
    expect(n.datos.has(MARCA)).toBe(false)
  })
})

describe('salir', () => {
  it('cierra en el sistema y en las demás pestañas', async () => {
    const a = await dentro()
    const b = n.abrir()
    await b.gestor.recuperar()
    await a.gestor.salir()
    b.gestor.alCambiarMarca()
    expect(n.cookie).toBeNull()
    expect(a.gestor.sesion()).toBeNull()
    expect(a.dejada).toBe('salida')
    expect(b.dejada).not.toBeNull()
  })

  it('mientras se renueva, aquí o en otra pestaña, no deja la sesión abierta', async () => {
    for (const otra of [false, true]) {
      n = new Navegador()
      const a = await dentro()
      const b = n.abrir()
      await b.gestor.recuperar()
      n.hora = 880_000
      let cierre: Promise<void> | undefined
      n.alRenovar = () => { cierre ??= (otra ? b : a).gestor.salir() }
      void a.gestor.pedir(get())
      await pausa()
      await cierre
      expect(n.cookie).toBeNull()
      expect(n.datos.has(MARCA)).toBe(false)
    }
  })

  it('sin conexión no vuelve a entrar solo, y completa el cierre al volver', async () => {
    const a = await dentro()
    n.sinRed = true
    await a.gestor.salir()
    expect(n.cookie).not.toBeNull()
    expect(await n.abrir().gestor.recuperar()).toBe(false)
    n.sinRed = false
    expect(await n.abrir().gestor.recuperar()).toBe(false)
    expect(n.cookie).toBeNull()
  })
})
