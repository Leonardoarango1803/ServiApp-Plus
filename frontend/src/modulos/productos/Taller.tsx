import { useEffect, useRef, useState, type KeyboardEvent, type ReactNode } from 'react'
import { Link, useSearchParams } from 'react-router'
import { api, datos } from '../../api/cliente'
import { ErrorApi, mensajeDe } from '../../api/errores'
import type { components } from '../../api/esquema'
import { cuantos } from '../../base/cantidad'
import { Foto } from '../../base/Foto'
import { Icono } from '../../base/Icono'
import { useTitulo } from '../../base/Mensaje'
import { Fallo, useAviso } from '../../base/Piezas'
import { claveNueva, parecePendiente, repetir, seSabeQueNo, type Intento } from '../../base/envio'
import { useCarga } from '../../base/useCarga'
import { useDemora } from '../../base/useDemora'
import { useLector } from '../../base/useLector'
import { useTrabajo } from '../../marco/trabajo'
import { pedirProducto, pedirUnidades } from './catalogo'
import { pedirExistencias, type Tarjeta } from './existencias'
import { guardarLista, intentar, leerLista, llaveLista, rechazada, sumar, VACIA, type Lista, type Renglon, type Tarea } from './mercaderia'
import { Tabla } from './Tabla'

type E = components['schemas']
export type Movimiento = E['pe.gestion.inventario.servicio.MovimientosServicio.MovimientoVista']

function enviar(tarea: Tarea, { clave, cuerpo }: Intento): Promise<Movimiento> {
  const params = { header: { 'Idempotency-Key': clave } }
  if (tarea === 'ingresar') {
    return datos(api.POST('/api/v1/inventario/ingresos', { params,
      body: cuerpo as E['pe.gestion.inventario.web.InventarioController.MovimientoSolicitud'] }))
  }
  if (tarea === 'pasar') {
    return datos(api.POST('/api/v1/inventario/transferencias', { params,
      body: cuerpo as E['pe.gestion.inventario.servicio.MovimientosServicio.Transferencia'] }))
  }
  return datos(api.POST('/api/v1/inventario/ajustes', { params,
    body: cuerpo as E['pe.gestion.inventario.web.InventarioController.AjusteSolicitud'] }))
}

const dudoso = (e: unknown) => !(e instanceof ErrorApi) || parecePendiente(e.estado, e.codigo)

/** Lo que dice el backend, con el producto de cada línea. */
function explicar(e: unknown, renglones: readonly Renglon[]): string {
  const lineas = e instanceof ErrorApi ? e.errores.filter((x) => x.linea && renglones[x.linea - 1]) : []
  return lineas.length ? lineas.map((x) => `${renglones[x.linea! - 1]!.nombre}: ${x.mensaje}.`).join(' ') : mensajeDe(e)
}

export interface EnTaller {
  lista: Lista
  cambiar: (f: (l: Lista) => Lista) => void
  /** Registra la lista. Queda guardada antes de salir, para poder comprobarla. */
  mandar: (cuerpo: unknown) => void
  ocupado: boolean
  error: string
  ponerError: (mensaje: string) => void
  /** Cambia cada vez que un envío se rechaza. */
  rechazos: number
  /** Mientras dura una consulta previa al envío, la lista no cambia: lo que se leyera no iría en el envío. */
  pausar: <T>(tarea: () => Promise<T>) => Promise<T>
}

/** El lector termina con Enter. Dentro de un campo no debe enviar la lista a medias: sale del campo y sigue en el buscador. */
export const sinEnter = (e: KeyboardEvent) => {
  if (e.key !== 'Enter' || !(e.target instanceof HTMLInputElement)) return
  e.preventDefault()
  e.target.blur()
}

/** Lo común a ingresar, pasar y contar: buscar, leer códigos, la lista guardada y el envío que no se registra dos veces. */
export function Taller({ tarea, titulo, explica, hecho, otraVez, antesDeComprobar, children }: {
  tarea: Tarea; titulo: string; explica: string; otraVez: string
  /** Lo que hay que corregir en lugar de repetir el envío, si repetirlo ya no es correcto. */
  antesDeComprobar?: (l: Lista, sedeId: string) => Promise<{ lista: Lista; mensaje: string } | null>
  hecho: (m: Movimiento, l: Lista) => ReactNode; children: (t: EnTaller) => ReactNode
}) {
  useTitulo(titulo)
  const { sesion, sede, puede } = useTrabajo()
  const llave = llaveLista(sesion.personaId, sesion.empresaId!, sede.id, tarea)
  const [lista, setLista] = useState(() => leerLista(sessionStorage, llave))
  const ahora = useRef(lista)
  const cambiar = (f: (l: Lista) => Lista) => {
    ahora.current = f(ahora.current)
    guardarLista(sessionStorage, llave, ahora.current)
    setLista(ahora.current)
  }
  const [q, setQ] = useState('')
  const [noHay, setNoHay] = useState('')
  const [modelo, setModelo] = useState<{ id: string; nombre: string } | null>(null)
  const [resultado, setResultado] = useState<ReactNode>(null)
  const [error, ponerError] = useState('')
  const [ocupado, setOcupado] = useState(false)
  const [rechazos, setRechazos] = useState(0)
  const [comprobando, setComprobando] = useState(false)
  const enCurso = useRef(false)
  const enPausa = useRef(false)
  const montado = useRef(true)
  useEffect(() => { montado.current = true; return () => { montado.current = false } }, [])
  const { aviso, avisar } = useAviso()
  const { datos: unidades, error: sinUnidades, otra } = useCarga('unidades', pedirUnidades)
  const frena = () => {
    if (!ahora.current.intento && !enCurso.current && !enPausa.current) return false
    avisar('Termina primero lo que está por registrarse.')
    return true
  }

  function poner(p: Pick<Tarjeta, 'id' | 'codigo' | 'nombre' | 'unidad'>, cantidad: number | null) {
    if (frena()) return
    setResultado(null)
    ponerError('')
    cambiar((l) => sumar(l, { productoId: p.id, codigo: p.codigo, nombre: p.nombre, decimales: unidades!.medidas.has(p.unidad) }, cantidad))
    avisar(`Agregado: ${p.nombre}`, 2000)
  }
  function tocar(t: Tarjeta) {
    if (t.tipo === 'MODELO') { if (!frena()) setModelo(t) } else poner(t, tarea === 'contar' ? null : 1)
  }
  const { buscador, leer } = useLector(async (codigo) => {
    try {
      const r = await pedirExistencias(sede.id, { q: codigo })
      const t = r.contenido[0]
      if (r.exacto && t?.tipo === 'PRODUCTO') poner(t, 1)
      else if (r.exacto && t) { if (!frena()) setModelo(t) }
      else if (r.total) setQ((escrito) => escrito || codigo)
      else { setNoHay(codigo); avisar(`No encontramos ${codigo}. La lista no cambió.`) }
    } catch (e) {
      avisar(`${codigo}: ${mensajeDe(e)}`)
    }
  }, () => { setQ(''); setNoHay('') })

  // Desde la ficha se llega con el producto en la dirección. Se quita, para que recargar no lo sume otra vez.
  const [consulta, setConsulta] = useSearchParams()
  const pedido = consulta.toString()
  const listas = unidades !== null
  useEffect(() => {
    if (!pedido || !listas) return
    const [productoId, modeloId, motivo] = ['producto', 'modelo', 'motivo'].map((c) => consulta.get(c))
    setConsulta({}, { replace: true })
    if (motivo && !ahora.current.renglones.length) cambiar((l) => ({ ...l, motivo }))
    if (modeloId && !frena()) setModelo({ id: modeloId, nombre: '' })
    if (productoId && !ahora.current.renglones.some((r) => r.productoId === productoId)) {
      pedirProducto(productoId).then((p) => poner({ id: p.id!, codigo: p.codigo!, nombre: p.nombre!, unidad: p.unidad! }, tarea === 'contar' ? null : 1),
        (e: unknown) => avisar(mensajeDe(e)))
    }
  }, [pedido, listas]) // eslint-disable-line

  async function registrar(intento: Intento, otraVuelta: boolean, alFallar?: (e: unknown) => void) {
    if (enCurso.current) return
    enCurso.current = true
    setOcupado(true)
    setComprobando(otraVuelta)
    ponerError('')
    try {
      const corregir = otraVuelta ? await antesDeComprobar?.(ahora.current, sede.id) : null
      if (corregir) {
        cambiar(() => corregir.lista)
        ponerError(corregir.mensaje)
        return
      }
      const una = () => enviar(tarea, intento)
      const m = await (otraVuelta ? repetir(una, dudoso) : una())
      const quedo = ahora.current
      cambiar(() => VACIA)
      setResultado(hecho(m, quedo))
    } catch (e) {
      const seSabe = e instanceof ErrorApi && (otraVuelta ? !dudoso(e) : seSabeQueNo(e.estado, e.codigo))
      if (seSabe) {
        cambiar(rechazada)
        setRechazos((n) => n + 1)
        ponerError(`${otraVuelta ? 'No se registró. ' : ''}${explicar(e, ahora.current.renglones)}`)
      } else if (otraVuelta) ponerError(mensajeDe(e))
      alFallar?.(e)
    } finally {
      enCurso.current = false
      setOcupado(false)
      setComprobando(false)
    }
  }
  async function pausar<T>(consulta: () => Promise<T>): Promise<T> {
    enPausa.current = true
    try {
      return await consulta()
    } finally {
      enPausa.current = false
    }
  }
  function mandar(cuerpo: unknown) {
    // Si la persona salió de la pantalla mientras se comparaba, ya no se envía.
    if (!montado.current || enCurso.current || ahora.current.intento) return
    const intento = { clave: claveNueva(), cuerpo }
    cambiar((l) => intentar(l, intento))
    void registrar(intento, false)
  }

  if (sinUnidades) return <Fallo error={sinUnidades} otra={() => void otra()} />
  if (!unidades) return <p role="status" className="tenue espera">Abriendo…</p>
  return (
    <section className="hojas">
      <h1 className="titular">{titulo}</h1>
      <div className="taller">
        <div>
          <form className="buscador vidrio" role="search" onSubmit={(e) => { e.preventDefault(); if (q.trim()) leer(q.trim()) }}>
            <Icono nombre="buscar" />
            <input ref={buscador} type="search" aria-label="Buscar productos" placeholder="Nombre o código"
              autoComplete="off" enterKeyHint="search" value={q} onChange={(e) => setQ(e.target.value)} />
          </form>
          {noHay && (
            <p className="nota">No hay un producto que se venda con el código {noHay}.{' '}
              {tarea === 'ingresar' && puede('INVENTARIO:EDITAR')
                && <Link className="enlace" to={`/inventario/nuevo?barras=${encodeURIComponent(noHay)}`}>Crearlo</Link>}</p>
          )}
          {q.trim() && <Resultados q={q.trim()} alTocar={tocar} />}
        </div>
        <section className="panel vidrio" aria-label="Lista">
          {lista.intento && (!ocupado || comprobando)
            ? <SinRespuesta lista={lista} error={error} alComprobar={(alFallar) => void registrar(lista.intento!, true, alFallar)}
                alDescartar={() => { ponerError(''); cambiar(() => VACIA) }} />
            : resultado && !lista.renglones.length
              ? <div className="formulario"><div role="status">{resultado}</div>
                  <button type="button" className="boton" onClick={() => setResultado(null)}>{otraVez}</button></div>
              : lista.renglones.length
                ? children({ lista, cambiar, mandar, ocupado, error, ponerError, rechazos, pausar })
                : <><p className="tenue">{explica}</p><p className="error" role="alert">{error}</p></>}
        </section>
      </div>
      {modelo && <Tabla modeloId={modelo.id} nombre={modelo.nombre} alCerrar={() => setModelo(null)} medidas={unidades.medidas}
        alAgregar={(filas) => { setModelo(null); [...filas].reverse().forEach(([p, n]) => poner(p, n)) }} />}
      {aviso}
    </section>
  )
}

function Resultados({ q, alTocar }: { q: string; alTocar: (t: Tarjeta) => void }) {
  const { sede } = useTrabajo()
  const buscado = useDemora(q, 250)
  const { datos: r, error, otra } = useCarga(buscado, () => pedirExistencias(sede.id, { q: buscado }))
  if (error) return <Fallo error={error} otra={() => void otra()} />
  if (!r) return <p role="status" className="tenue espera">Buscando productos…</p>
  if (!r.contenido.length) return <p role="status" className="espera">No hay productos con esa búsqueda.</p>
  return (
    <>
      <ul className="filas panel vidrio" aria-label="Resultados">
        {r.contenido.map((t) => (
          <li key={t.id}><button type="button" onClick={() => alTocar(t)}>
            <Foto productoId={t.fotoProductoId} fotoId={t.fotoId} nombre={t.nombre} />
            <span>{t.nombre}<small className="tenue">{t.tipo === 'MODELO' ? `${cuantos(t.variantes)} variantes` : t.codigo}</small></span>
          </button></li>
        ))}
      </ul>
      {r.total > r.contenido.length && <p className="tenue chico">Hay más. Escribe algo más para encontrarlo.</p>}
    </>
  )
}

/** Se envió y no hubo respuesta. Solo se puede repetir el mismo. */
function SinRespuesta({ lista, error, alComprobar, alDescartar }: {
  lista: Lista; error: string; alComprobar: (alFallar: (e: unknown) => void) => void; alDescartar: () => void
}) {
  const [ocupado, setOcupado] = useState(false)
  const [respondidas, setRespondidas] = useState(0)
  const [descartando, setDescartando] = useState(false)
  return (
    <div className="cobro">
      <h2>No sabemos si se registró</h2>
      <p>No llegó la respuesta. Compruébalo antes de seguir: no se registrará dos veces.</p>
      <ul className="lineas">
        {lista.renglones.map((r) => <li key={r.productoId}><b>{r.nombre}</b><span>{cuantos(r.cantidad ?? 0)}</span></li>)}
      </ul>
      <p className="error" role="alert">{error}</p>
      <div className="total">
        <button type="button" className="boton" disabled={ocupado} onClick={() => {
          setOcupado(true)
          alComprobar((e) => {
            setOcupado(false)
            if (e instanceof ErrorApi && e.estado >= 400) setRespondidas((n) => n + 1)
          })
        }}>{ocupado ? 'Comprobando…' : 'Comprobar'}</button>
        {respondidas >= 3 && (
          <>
            <p className="tenue chico">Si sigue fallando, mira en los movimientos del producto si aparece y luego empieza otra lista.</p>
            <button type="button" className="linea" disabled={ocupado} onClick={() => (descartando ? alDescartar() : setDescartando(true))}>
              {descartando ? 'Ya lo revisé, descartar' : 'Descartar esta lista'}</button>
          </>
        )}
      </div>
    </div>
  )
}
