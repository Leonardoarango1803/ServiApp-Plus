import { useEffect, useRef, useState } from 'react'
import { Link } from 'react-router'
import { api, datos } from '../../api/cliente'
import { mensajeDe } from '../../api/errores'
import { Icono } from '../../base/Icono'
import { Mensaje, useTitulo } from '../../base/Mensaje'
import { Fallo, useAviso } from '../../base/Piezas'
import { aCentimos, texto } from '../../base/dinero'
import { useCarga } from '../../base/useCarga'
import { useDemora } from '../../base/useDemora'
import { useTrabajo } from '../../marco/trabajo'
import { pedirLista } from '../caja/caja'
import { buscar, type Modelo, type Producto, type Tarjeta } from './estante'
import { impide, queda } from './queda'
import { Foto } from './Foto'
import { PanelVenta } from './PanelVenta'
import { Tallas } from './Tallas'
import { agregar, guardarVenta, leerVenta, llaveVenta, seMide, type Venta } from './venta'

export function Vender() {
  useTitulo('Vender')
  const { sede, puede, codigos } = useTrabajo()
  const { datos: reglas, error, otra } = useCarga(sede.id, async () => {
    const query = { sedeId: sede.id }
    const [modo, negativo, unidades] = await Promise.all([
      puede('VENTAS:VER') ? datos(api.GET('/api/v1/ventas/configuracion', { params: { query } })) : null,
      datos(api.GET('/api/v1/parametros/{codigo}', { params: { path: { codigo: 'PERMITIR_STOCK_NEGATIVO' }, query } })),
      pedirLista('UNIDAD_MEDIDA'),
    ])
    return { modo: modo?.modo, negativo: negativo.valor === 'true',
      medidas: new Set(unidades.filter((u) => seMide(u.atributos?.codigoSunat)).map((u) => u.codigo!)) }
  })
  if (error) return <Fallo error={error} otra={() => void otra()} />
  if (!reglas) return <p role="status" className="tenue espera">Abriendo…</p>
  if (reglas.modo === 'REPORTE_DIARIO') {
    return (
      <Mensaje titulo="Aquí se anota el total del día"
        accion={codigos.includes('CAJA') && puede('CAJA:VER') && <Link className="boton" to="/caja">Ir a Caja</Link>}>
        {sede.nombre} no registra venta por venta. Lo vendido se anota al cerrar la caja.
      </Mensaje>
    )
  }
  return <Mostrador negativo={reglas.negativo} medidas={reglas.medidas} />
}

function Mostrador({ negativo, medidas }: { negativo: boolean; medidas: Set<string> }) {
  const { sesion, sede } = useTrabajo()
  const llave = llaveVenta(sesion.personaId, sesion.empresaId!, sede.id)
  const [venta, setVenta] = useState(() => leerVenta(sessionStorage, llave))
  const ahora = useRef(venta)
  // Se guarda en el momento: si la página se cierra justo después de enviar el cobro, la clave ya está a salvo.
  const cambiar = (f: (v: Venta) => Venta) => {
    ahora.current = f(ahora.current)
    guardarVenta(sessionStorage, llave, ahora.current)
    setVenta(ahora.current)
  }

  const vistos = useRef(new Map<string, Producto>())
  const [q, setQ] = useState('')
  const [categoria, setCategoria] = useState('')
  const [modelo, setModelo] = useState<Modelo | null>(null)
  const [vuelta, setVuelta] = useState(0)
  const { aviso, avisar } = useAviso()
  const buscador = useRef<HTMLInputElement>(null)
  const enVenta = (id: string) => ahora.current.lineas.find((l) => l.productoId === id)?.cantidad ?? 0

  function poner(p: Producto) {
    vistos.current.set(p.id!, p)
    if (ahora.current.intento) return avisar('Termina primero la venta que estás cobrando.')
    const no = impide(p, enVenta(p.id!), 1, negativo)
    if (no) return avisar(no)
    cambiar((v) => agregar(v, { productoId: p.id!, nombre: nombreDe(p), decimales: medidas.has(p.unidad ?? '') }))
    avisar(`Agregado: ${nombreDe(p)}`, 2000)
  }

  // Cada lectura espera a la anterior, para que ninguna se pierda ni se adelante.
  const fila = useRef(Promise.resolve())
  function leer(codigo: string) {
    setQ('')
    fila.current = fila.current.then(async () => {
      try {
        const r = await buscar(sede.id, codigo, '')
        const t = r.contenido?.[0]
        if (r.exacto && t?.productos?.[0]) poner(t.productos[0])
        else if (r.exacto && t?.modelo) setModelo(t.modelo)
        else if (r.total) setQ((escrito) => escrito || codigo)
        else avisar(`No encontramos ${codigo}. La venta no cambió.`)
      } catch (e) {
        avisar(`${codigo}: ${mensajeDe(e)}`)
      }
    })
  }

  // El lector escribe como un teclado: lo que llega fuera de un campo va al buscador.
  useEffect(() => {
    const tecla = (e: KeyboardEvent) => {
      if (e.key.length !== 1 || e.key === ' ' || e.ctrlKey || e.metaKey || e.altKey) return
      if ((e.target as HTMLElement).closest?.('input, select, textarea, dialog')) return
      buscador.current?.focus()
    }
    document.addEventListener('keydown', tecla)
    return () => document.removeEventListener('keydown', tecla)
  }, [])

  return (
    <div className="mostrador">
      <h1 className="oculto">Vender</h1>
      <section aria-label="Productos">
        <form className="buscador vidrio" role="search" onSubmit={(e) => { e.preventDefault(); if (q.trim()) leer(q.trim()) }}>
          <Icono nombre="buscar" />
          <input ref={buscador} type="search" aria-label="Buscar productos" placeholder="Nombre, código o código de barras"
            autoComplete="off" enterKeyHint="search" value={q} onChange={(e) => setQ(e.target.value)} />
        </form>
        <Categorias elegida={categoria} alElegir={setCategoria} />
        <Estante q={q.trim()} categoria={categoria} vuelta={vuelta} alTocar={(t) => {
          if (t.modelo) setModelo(t.modelo)
          else if (t.productos?.[0]) poner(t.productos[0])
        }} />
      </section>
      <PanelVenta venta={venta} cambiar={cambiar} avisar={avisar} alVender={() => setVuelta((n) => n + 1)}
        impide={(id, cantidad) => {
          const p = vistos.current.get(id)
          return p ? impide(p, 1, cantidad - 1, negativo) : ''
        }} />
      {modelo && <Tallas modelo={modelo} sedeId={sede.id} negativo={negativo} enVenta={enVenta}
        alElegir={(p) => { setModelo(null); poner(p) }} alCerrar={() => setModelo(null)} />}
      {aviso}
    </div>
  )
}

/** El nombre de una variante no siempre dice su talla. */
function nombreDe(p: Producto) {
  const nombre = p.nombre ?? ''
  const faltan = (p.atributos ?? []).map((a) => a.nombre ?? '').filter((a) => a && !nombre.toLowerCase().includes(a.toLowerCase()))
  return faltan.length ? `${nombre}, ${faltan.join(', ')}` : nombre
}

function Categorias({ elegida, alElegir }: { elegida: string; alElegir: (id: string) => void }) {
  const { datos: todas } = useCarga('categorias', () => datos(api.GET('/api/v1/categorias')))
  const raiz = (todas ?? []).filter((c) => c.activo && !c.padreId)
  if (!raiz.length) return null
  return (
    <div className="opciones" role="group" aria-label="Categorías">
      {[{ id: '', nombre: 'Todo' }, ...raiz].map((c) => (
        <button key={c.id} type="button" aria-pressed={c.id === elegida} onClick={() => alElegir(c.id!)}>{c.nombre}</button>
      ))}
    </div>
  )
}

function Estante({ q, categoria, vuelta, alTocar }: {
  q: string; categoria: string; vuelta: number; alTocar: (t: Tarjeta) => void
}) {
  const { sede } = useTrabajo()
  const buscado = useDemora(q, 250)
  const llave = `${buscado}|${categoria}|${vuelta}`
  const [mas, setMas] = useState<{ llave: string; tarjetas: Tarjeta[]; pagina: number }>({ llave: '', tarjetas: [], pagina: 0 })
  const [falloMas, setFalloMas] = useState('')
  const pidiendo = useRef('')
  const { datos: primera, error, otra } = useCarga(llave, () => buscar(sede.id, buscado, categoria))
  const extra = mas.llave === llave ? mas : { llave, tarjetas: [], pagina: 0 }
  const tarjetas = [...(primera?.contenido ?? []), ...extra.tarjetas]
  const faltan = tarjetas.length < (primera?.total ?? 0)

  async function traerMas() {
    const pagina = extra.pagina + 1
    const turno = `${llave}|${pagina}`
    if (pidiendo.current === turno) return
    pidiendo.current = turno
    setFalloMas('')
    try {
      const r = await buscar(sede.id, buscado, categoria, pagina)
      if (pidiendo.current === turno) setMas({ llave, tarjetas: [...extra.tarjetas, ...(r.contenido ?? [])], pagina })
    } catch (e) {
      if (pidiendo.current === turno) { pidiendo.current = ''; setFalloMas(mensajeDe(e)) }
    }
  }
  const fin = useRef<HTMLButtonElement>(null)
  const pedir = useRef(traerMas)
  pedir.current = traerMas
  useEffect(() => {
    if (!fin.current) return
    const o = new IntersectionObserver((e) => { if (e.some((x) => x.isIntersecting)) void pedir.current() }, { rootMargin: '300px' })
    o.observe(fin.current)
    return () => o.disconnect()
  }, [faltan, tarjetas.length])

  if (error) return <Fallo error={error} otra={() => void otra()} />
  if (!primera) return <p role="status" className="tenue espera">Buscando productos…</p>
  if (!tarjetas.length) {
    return <p role="status" className="espera">{q || categoria ? 'No hay productos con esa búsqueda.' : 'Todavía no hay productos para vender.'}</p>
  }
  return (
    <>
      <ul className="estante">
        {tarjetas.map((t) => <li key={t.modelo?.id ?? t.productos?.[0]?.id}><Ficha t={t} alTocar={() => alTocar(t)} /></li>)}
      </ul>
      {falloMas && <p className="error" role="alert">{falloMas}</p>}
      {faltan && <button ref={fin} type="button" className="linea ver-mas" onClick={() => void traerMas()}>Ver más</button>}
    </>
  )
}

function Ficha({ t, alTocar }: { t: Tarjeta; alTocar: () => void }) {
  const p = t.productos?.[0]
  const m = t.modelo
  const sinPrecio = m ? m.sinPrecio : p?.sinPrecio
  const precio = m ? m.precioDesde : p?.precio
  const nota = m
    ? sinPrecio ? 'Todavía no tiene precio' : (m.stock ?? 0) > 0 ? 'Elige la talla' : 'Sin stock. Mira dónde hay'
    : p ? queda(p) : ''
  const apagada = sinPrecio || ((m ? m.stock : p?.stock) ?? 0) <= 0
  return (
    <button type="button" className={`producto vidrio${apagada ? ' apagado' : ''}`} onClick={alTocar}>
      <Foto productoId={m ? m.fotoProductoId : p?.id} fotoId={m ? m.fotoId : p?.fotoId} nombre={(m ?? p)?.nombre ?? ''} />
      <span>{(m ?? p)?.nombre}</span>
      {!sinPrecio && <b>{m ? 'Desde ' : ''}{texto(aCentimos(precio ?? 0))}</b>}
      {nota && <small className={m && !apagada ? 'tenue' : 'poco'}>{nota}</small>}
    </button>
  )
}
