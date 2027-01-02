/** Lo que devuelve el backend cuando algo falla (problem+json). */
export interface Problema {
  codigo?: string
  detail?: string
  idSolicitud?: string
  [otro: string]: unknown
}

export const SIN_CONEXION = 'No hay conexión. Revisa tu internet y vuelve a intentar.'

export interface Detalle { linea?: number; campo?: string; mensaje?: string }

/** Error con un texto que la persona puede leer tal cual. */
export class ErrorApi extends Error {
  readonly estado: number
  readonly codigo: string
  /** Qué está mal en cada línea o campo, si el backend lo dice. */
  readonly errores: Detalle[]
  /** Lo demás que envía el backend, como los cobros que impiden anular una venta. */
  readonly extra: Problema

  constructor(estado: number, codigo: string, mensaje: string, errores: Detalle[] = [], extra: Problema = {}) {
    super(mensaje)
    this.name = 'ErrorApi'
    this.estado = estado
    this.codigo = codigo
    this.errores = errores
    this.extra = extra
  }
}

export const sinConexion = () => new ErrorApi(0, 'SIN_CONEXION', SIN_CONEXION)

const OCUPADO = new Set(['OPERACION_OCUPADA', 'EMPRESA_OCUPADA'])

export function errorDe(respuesta: Response, cuerpo: unknown): ErrorApi {
  const p: Problema = cuerpo && typeof cuerpo === 'object' ? (cuerpo as Problema) : {}
  const estado = respuesta.status
  const codigo = p.codigo ?? ''
  if (OCUPADO.has(codigo)) {
    return new ErrorApi(estado, codigo, 'Otra persona está usando estos datos. Espera un momento y vuelve a intentar.')
  }
  if (estado === 429) {
    return new ErrorApi(estado, codigo, 'Hay muchos intentos seguidos. Espera un minuto y vuelve a intentar.')
  }
  if (estado === 403 && (codigo === 'PERMISO_DENEGADO' || !p.detail)) {
    return new ErrorApi(estado, codigo, 'No tienes permiso para hacer esto. Pídelo a quien administra la empresa.')
  }
  // Lo que explica el negocio (4xx con código) ya viene en palabras del usuario.
  if (estado < 500 && codigo && p.detail) {
    return new ErrorApi(estado, codigo, p.detail, Array.isArray(p.errores) ? p.errores as Detalle[] : [], p)
  }
  const id = p.idSolicitud ?? respuesta.headers.get('X-Id-Solicitud')
  return new ErrorApi(estado, codigo,
    'Algo salió mal de nuestro lado. Vuelve a intentar en un momento.'
    + (id ? ` Si sigue igual, danos este número: ${id}` : ''))
}

export const mensajeDe = (e: unknown) =>
  e instanceof ErrorApi ? e.message : 'Algo salió mal. Vuelve a intentar en un momento.'
