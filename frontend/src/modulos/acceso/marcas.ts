import { useEffect, useSyncExternalStore } from 'react'
import { api, datos, gestor } from '../../api/cliente'
import type { Empresa } from '../../api/sesion'

/** Nombre y logo con que la persona conoce su empresa. */
export interface Marca { nombre: string; logo: string | null }

type Traer = (id: string) => Promise<Marca>

const A_LA_VEZ = 4
const ESPERA = 10_000

/**
 * Marcas ya traídas. Viven en la memoria de la página, así que se van al salir, que la recarga. La lista no las espera:
 * la que falta se ve con su razón social y se vuelve a pedir la próxima vez.
 */
export class Marcas {
  private de = ''
  private donde = ''
  /** Sube al cambiar de persona o de empresa: lo que estaba en camino ya no cuenta. */
  private turno = 0
  private lista: Readonly<Record<string, Marca>> = {}
  private readonly pedidas = new Set<string>()
  private readonly oyentes = new Set<() => void>()

  private readonly traer: Traer
  private readonly liberar: (m: Marca) => void

  constructor(traer: Traer, liberar: (m: Marca) => void) {
    this.traer = traer
    this.liberar = liberar
  }

  readonly suscribir = (oyente: () => void) => {
    this.oyentes.add(oyente)
    return () => { this.oyentes.delete(oyente) }
  }

  readonly todas = () => this.lista

  /**
   * `quien` y `donde` son la persona y la empresa en que está. Al cambiar de empresa, lo que estaba en camino puede no
   * responder nunca, y se vuelve a pedir.
   */
  async pedir(quien: string, donde: string, ids: string[]): Promise<void> {
    if (this.de !== quien || this.donde !== donde) {
      this.turno++
      this.pedidas.clear()
      this.donde = donde
    }
    if (this.de !== quien) {
      this.de = quien
      Object.values(this.lista).forEach(this.liberar)
      this.cambiar({})
    }
    const turno = this.turno
    const faltan = ids.filter((id) => !this.lista[id] && !this.pedidas.has(id))
    for (const id of faltan) this.pedidas.add(id)
    // De a pocas: elegir una empresa no espera a que respondan todas.
    await Promise.all(Array.from({ length: Math.min(A_LA_VEZ, faltan.length) }, async () => {
      for (let id = faltan.shift(); id; id = faltan.shift()) {
        const marca = await this.traer(id).catch(() => null)
        if (this.turno !== turno) {
          if (marca) this.liberar(marca)
          return
        }
        this.pedidas.delete(id)
        if (marca) this.cambiar({ ...this.lista, [id]: marca })
      }
    }))
  }

  private cambiar(lista: Record<string, Marca>) {
    this.lista = lista
    for (const avisar of this.oyentes) avisar()
  }
}

async function traer(empresaId: string): Promise<Marca> {
  const signal = AbortSignal.timeout(ESPERA)
  const m = await datos(api.GET('/api/v1/mis-empresas/{empresaId}/marca', { params: { path: { empresaId } }, signal }))
  let logo: string | null = null
  if (m.logo) {
    // Sin su logo igual sirve el nombre.
    const r = await gestor.pedir(new Request(new URL(`/api/v1/mis-empresas/${empresaId}/marca/logo`, location.origin), { signal }))
      .catch(() => null)
    if (r?.ok) logo = await r.blob().then((b) => URL.createObjectURL(b), () => null)
  }
  return { nombre: m.nombre ?? '', logo }
}

const marcas = new Marcas(traer, (m) => { if (m.logo) URL.revokeObjectURL(m.logo) })

/** Marcas de esas empresas, a medida que llegan. Solo pide las de las que se pueden elegir. */
export function useMarcas(empresas: Empresa[]): Readonly<Record<string, Marca>> {
  useEffect(() => {
    const sesion = gestor.sesion()
    if (sesion) void marcas.pedir(sesion.correo, sesion.empresaId ?? '', empresas.filter((e) => e.seleccionable).map((e) => e.id))
  }, [empresas])
  return useSyncExternalStore(marcas.suscribir, marcas.todas)
}
