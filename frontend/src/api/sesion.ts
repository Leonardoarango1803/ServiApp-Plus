import { ErrorApi, errorDe, sinConexion } from './errores'
import { rolDe, type RolEquipo } from './gestion'

/**
 * Sesión de la persona. El token de acceso vive solo en la memoria de esta página y el de renovación en una cookie
 * que la página no puede leer. En el navegador se guarda únicamente una marca sin secretos (quién y en qué empresa),
 * para que las pestañas noten cuando otra cambia de empresa, de persona o sale.
 */

export interface Empresa {
  id: string
  razonSocial: string
  estado: string
  seleccionable: boolean
}

export interface Sesion {
  personaId: string
  correo: string
  /** Rol en el equipo de ServiApp Plus, si es parte de él. */
  equipo: RolEquipo | null
  empresaId: string | null
  permisos: string[]
  empresas: Empresa[]
  token: string
  /** Momento, en milisegundos, desde el que conviene renovar antes de enviar. */
  renovarDesde: number
}

/** Lo que responde el backend al entrar, elegir empresa o renovar. */
export interface RespuestaSesion {
  tokenAcceso?: string
  expiraEnSegundos?: number
  empresaId?: string
  permisos?: string[]
  empresas?: Partial<Empresa>[]
}

/** Por qué se dejó la pantalla en la que estaba la persona. */
export type Motivo = 'terminada' | 'cambio' | 'salida' | 'clave'

export interface Entorno {
  fetch: typeof fetch
  almacen: Pick<Storage, 'getItem' | 'setItem' | 'removeItem'>
  /** Corre la tarea sin que otra pestaña haga lo mismo a la vez. */
  turno: <T>(tarea: () => Promise<T>) => Promise<T>
  /** Descarta la página y su memoria. Tras llamarla no se envía nada más. */
  dejarPagina: (motivo: Motivo) => void
  ahora: () => number
}

export const MARCA = 'serviapp.sesion'
const POR_CERRAR = 'por-cerrar'
const AUTH = '/api/v1/auth/sesiones'
const MARGEN_MS = 30_000
/** Lo que se espera una respuesta con el turno tomado: colgada, dejaría a todas las pestañas sin entrar ni salir. */
const ESPERA_MS = 25_000

const esperar = (ms: number) => new Promise((r) => setTimeout(r, ms))
/** La página se está yendo: quien espera la respuesta no debe seguir. */
const nunca = <T>() => new Promise<T>(() => {})

function leerToken(token: string): { sub?: string; correo?: string; plataforma?: unknown; rolOperador?: unknown } {
  const parte = (token.split('.')[1] ?? '').replace(/-/g, '+').replace(/_/g, '/')
  const bytes = Uint8Array.from(atob(parte), (c) => c.charCodeAt(0))
  return JSON.parse(new TextDecoder().decode(bytes))
}

const huella = (s: Pick<Sesion, 'personaId' | 'empresaId'>) => `${s.personaId}/${s.empresaId ?? ''}`

export class GestorSesion {
  private actual: Sesion | null = null
  private renovacion: Promise<void> | null = null
  private oyentes = new Set<() => void>()
  private readonly e: Entorno
  private saliendo = false
  private vencida = false

  constructor(entorno: Entorno) {
    this.e = entorno
  }

  readonly sesion = () => this.actual

  readonly suscribir = (oyente: () => void) => {
    this.oyentes.add(oyente)
    return () => void this.oyentes.delete(oyente)
  }

  // ---- Entrar, elegir y salir ----

  /** Recupera la sesión al abrir la página. Devuelve si hay una; sin conexión, lanza el error. */
  async recuperar(): Promise<boolean> {
    const marca = this.marca()
    if (marca === POR_CERRAR) await this.cerrarPendiente()
    if (this.marca() === null || this.marca() === POR_CERRAR) return false
    try {
      await this.e.turno(async () => {
        const antes = this.marca()
        const r = await this.pedirSesion(`${AUTH}/renovacion`)
        // Otra pestaña pudo salir mientras tanto: ese cierre manda.
        if (antes !== null && antes !== POR_CERRAR && this.marca() === antes) this.guardar(r)
      })
    } catch (e) {
      if (!(e instanceof ErrorApi) || e.estado !== 401) throw e
      this.e.almacen.removeItem(MARCA)
      this.vencida = true
    }
    return this.actual !== null
  }

  async entrar(correo: string, clave: string): Promise<Sesion> {
    return this.e.turno(async () => this.guardar(await this.pedirSesion(AUTH, { correo, clave })))
  }

  /** Primer ingreso: cambia la clave temporal por la contraseña propia y entra. */
  async crearClave(correo: string, claveTemporal: string, clave: string): Promise<Sesion> {
    return this.e.turno(async () => this.guardar(
      await this.pedirSesion('/api/v1/auth/clave-inicial', { correo, claveTemporal, clave })))
  }

  async elegirEmpresa(empresaId: string): Promise<Sesion> {
    // Renovar toma el mismo turno que elegir: va antes de pedirlo, para no esperarse a sí mismo.
    await this.renovarSiVence()
    const rechazado = this.firmada().token
    try {
      return await this.pedirEmpresa(empresaId)
    } catch (e) {
      if (!(e instanceof ErrorApi) || e.estado !== 401) throw e
      await this.renovar(rechazado)
      return this.pedirEmpresa(empresaId)
    }
  }

  private async pedirEmpresa(empresaId: string): Promise<Sesion> {
    const s = await this.e.turno(async () => {
      this.comprobarPestana()
      if (this.saliendo) return null
      const r = await this.red(() => this.enviar(new Request(new URL(`${AUTH}/actual/empresa`, location.origin), {
        method: 'PUT',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ empresaId }),
        signal: AbortSignal.timeout(ESPERA_MS),
      })))
      const cuerpo = await leerSesion(r)
      this.comprobarPestana()
      return this.saliendo ? null : this.guardar(cuerpo)
    })
    return s ?? nunca()
  }

  /** Cierra la sesión en el sistema y en todas las pestañas. Sin conexión, el cierre se completa al volver. */
  async salir(motivo: 'salida' | 'clave' = 'salida'): Promise<void> {
    this.saliendo = true
    this.e.almacen.setItem(MARCA, POR_CERRAR)
    this.olvidar()
    await this.cerrarPendiente()
    this.e.dejarPagina(motivo)
  }

  /** Había una sesión al abrir la página, pero el sistema ya no la acepta. */
  readonly sesionVencida = () => this.vencida

  /** Se salió sin conexión y falta avisar al sistema. */
  readonly cierrePendiente = () => this.marca() === POR_CERRAR

  /** Otra pestaña escribió la marca. */
  alCambiarMarca(): void {
    this.comprobarPestana()
  }

  /** Hay una sesión en este navegador, aunque la haya abierto otra pestaña. */
  readonly haySesion = () => {
    const marca = this.marca()
    return marca !== null && marca !== POR_CERRAR
  }

  /** Como `alCambiarMarca`, para una página que no depende de la sesión: olvida la que ya no vale, sin irse. */
  soltar(): void {
    if (this.actual && this.marca() !== huella(this.actual)) this.actual = null
    this.avisar()
  }

  // ---- Llamadas a la API ----

  /** `fetch` con sesión: la renueva si hace falta y repite la llamada una sola vez. */
  readonly pedir = async (entrada: Request): Promise<Response> => {
    const donde = huella(this.firmada())
    await this.renovarSiVence()
    if (this.yaNoVale(donde)) return nunca()
    const antes = this.firmada()
    const repuesto = entrada.clone()
    let respuesta = await this.conReintento(entrada, donde)
    if (respuesta.status !== 401) return respuesta

    await this.renovar(antes.token)
    if (this.yaNoVale(donde)) return nunca()
    respuesta = await this.red(() => this.enviar(repuesto))
    if (respuesta.status === 401) {
      // La cookie todavía sirve: además de dejar la página hay que cerrar la sesión en el sistema.
      this.saliendo = true
      this.e.almacen.setItem(MARCA, POR_CERRAR)
      await this.cerrarPendiente()
      this.e.dejarPagina('terminada')
      return nunca()
    }
    return respuesta
  }

  /** Si la empresa o la persona cambió mientras se esperaba, la llamada era para la anterior y no se envía. */
  private yaNoVale(donde: string): boolean {
    this.comprobarPestana()
    return this.saliendo || huella(this.firmada()) !== donde
  }

  /** Tras un corte se repite sola únicamente una consulta: lo que registra algo lo decide la persona. */
  private async conReintento(entrada: Request, donde: string): Promise<Response> {
    if (entrada.method !== 'GET') return this.red(() => this.enviar(entrada))
    const repuesto = entrada.clone()
    try {
      return await this.red(() => this.enviar(entrada))
    } catch (e) {
      if (entrada.signal.aborted) throw e
      await esperar(600)
      if (this.yaNoVale(donde)) return nunca()
      return this.red(() => this.enviar(repuesto))
    }
  }

  private enviar(solicitud: Request): Promise<Response> {
    solicitud.headers.set('Authorization', `Bearer ${this.firmada().token}`)
    return this.e.fetch(solicitud)
  }

  private async red(tarea: () => Promise<Response>): Promise<Response> {
    try {
      return await tarea()
    } catch (e) {
      if (e instanceof ErrorApi || (e instanceof DOMException && e.name === 'AbortError')) throw e
      throw sinConexion()
    }
  }

  // ---- Renovación ----

  private async renovarSiVence(): Promise<void> {
    const s = this.firmada()
    if (this.e.ahora() >= s.renovarDesde) await this.renovar(s.token)
  }

  /** Una sola renovación aunque la pidan varias llamadas. No hace nada si el token rechazado ya se cambió. */
  private renovar(tokenRechazado: string): Promise<void> {
    if (this.actual && this.actual.token !== tokenRechazado) return Promise.resolve()
    this.renovacion ??= this.e.turno(async () => {
      this.comprobarPestana()
      if (this.saliendo) return
      const antes = this.firmada()
      let r: RespuestaSesion
      try {
        r = await this.pedirSesion(`${AUTH}/renovacion`)
      } catch (e) {
        if (!(e instanceof ErrorApi) || e.estado !== 401) throw e
        this.terminar()
        return
      }
      // Si mientras tanto se salió, aquí o en otra pestaña, lo renovado no se usa: el cierre viene detrás.
      this.comprobarPestana()
      if (this.saliendo) return
      if (huella(this.guardar(r)) !== huella(antes)) this.irse('cambio')
    }).finally(() => { this.renovacion = null })
      // Fuera del turno: esperar dentro no dejaría cerrar la sesión.
      .then(() => (this.saliendo ? nunca<void>() : undefined))
    return this.renovacion
  }

  private async pedirSesion(ruta: string, cuerpo?: object): Promise<RespuestaSesion> {
    return leerSesion(await this.red(() => this.e.fetch(ruta, {
      method: 'POST',
      signal: AbortSignal.timeout(ESPERA_MS),
      headers: cuerpo ? { 'Content-Type': 'application/json' } : {},
      ...(cuerpo ? { body: JSON.stringify(cuerpo) } : {}),
    })))
  }

  // ---- Estado y pestañas ----

  private guardar(r: RespuestaSesion): Sesion {
    const token = r.tokenAcceso ?? ''
    const datos = leerToken(token)
    const nueva: Sesion = {
      personaId: datos.sub ?? '',
      correo: datos.correo ?? '',
      equipo: rolDe(datos),
      empresaId: r.empresaId ?? null,
      permisos: r.permisos ?? [],
      empresas: (r.empresas ?? []).map((x) => ({
        id: x.id ?? '', razonSocial: x.razonSocial ?? '', estado: x.estado ?? '', seleccionable: x.seleccionable ?? false,
      })),
      token,
      renovarDesde: this.e.ahora() + (r.expiraEnSegundos ?? 0) * 1000 - MARGEN_MS,
    }
    this.actual = nueva
    this.vencida = false
    this.e.almacen.setItem(MARCA, huella(nueva))
    this.avisar()
    return nueva
  }

  private marca = () => this.e.almacen.getItem(MARCA)

  /** Si otra pestaña salió o cambió de empresa o de persona, esta página ya no vale y se descarta. */
  private comprobarPestana(): void {
    if (!this.actual || this.saliendo) return
    const marca = this.marca()
    if (marca === huella(this.actual)) return
    this.irse(marca === null ? 'terminada' : marca === POR_CERRAR ? 'salida' : 'cambio')
  }

  private terminar(): void {
    if (this.saliendo) return
    this.e.almacen.removeItem(MARCA)
    this.irse('terminada')
  }

  private irse(motivo: Motivo): void {
    this.saliendo = true
    this.e.dejarPagina(motivo)
  }

  private async cerrarPendiente(): Promise<void> {
    try {
      await this.e.turno(async () => {
        // Alguien pudo entrar de nuevo mientras se esperaba el turno: esa sesión no se cierra.
        if (this.marca() !== POR_CERRAR) return
        const r = await this.e.fetch(`${AUTH}/cierre`, { method: 'POST', signal: AbortSignal.timeout(ESPERA_MS) })
        if (r.ok || r.status === 401) this.e.almacen.removeItem(MARCA)
      })
    } catch {
      // Sin conexión: la marca queda puesta y se cierra la próxima vez que se abra la aplicación.
    }
  }

  private firmada(): Sesion {
    if (!this.actual) throw new ErrorApi(401, 'SIN_SESION', 'Tu sesión terminó. Vuelve a entrar.')
    return this.actual
  }

  private olvidar(): void {
    this.actual = null
    this.avisar()
  }

  private avisar(): void {
    this.oyentes.forEach((o) => o())
  }
}

async function leerSesion(r: Response): Promise<RespuestaSesion> {
  const cuerpo: unknown = await r.json().catch(() => null)
  if (!r.ok) throw errorDe(r, cuerpo)
  return cuerpo as RespuestaSesion
}
