import { useId, useRef, useState, type FormEvent } from 'react'
import { api, datos } from '../../api/cliente'
import { ErrorApi, mensajeDe } from '../../api/errores'
import type { components } from '../../api/esquema'
import { Dialogo } from '../../base/Dialogo'
import { Icono } from '../../base/Icono'
import { useTitulo } from '../../base/Mensaje'
import { Fallo, useAviso } from '../../base/Piezas'
import { aCentimos, texto } from '../../base/dinero'
import { cuando } from '../../base/fechas'
import { useCarga } from '../../base/useCarga'
import { useTrabajo } from '../../marco/trabajo'
import { atributo, pedirCajas, pedirLista, type Item } from '../caja/caja'
import { destino } from '../caja/destino'
import { EnDuda } from '../../base/useUnico'
import { DetalleCobro } from './Deudor'
import { Devolver, sePuedeDevolver, useDevolucion } from './Devolver'

type Fila = components['schemas']['pe.gestion.ventas.servicio.ListaVentasServicio.VentaFila']
type Detallada = components['schemas']['pe.gestion.ventas.servicio.VentasServicio.VentaVista']

const ESTADOS = [['', 'Todas'], ['CONFIRMADA', 'Vigentes'], ['ANULADAS_Y_DEVUELTAS', 'Anuladas y devueltas']] as const
const seña = (estado?: string, conDevolucion?: boolean) =>
  (estado === 'ANULADA' ? 'Anulada' : estado === 'DEVUELTA' ? 'Devuelta' : conDevolucion ? 'Con devolución' : '')

export function Lista() {
  useTitulo('Ventas de hoy')
  const { sede } = useTrabajo()
  const [medio, setMedio] = useState('')
  const [estado, setEstado] = useState('')
  const [tamano, setTamano] = useState(30)
  const [abierta, setAbierta] = useState<{ id: string; comprobante?: string } | null>(null)
  const [numero, setNumero] = useState('')
  const [fallo, setFallo] = useState('')
  const { datos: medios } = useCarga('medios', () => pedirLista('MEDIO_PAGO'))
  const { datos: ventas, error, cargando, otra } = useCarga(`${medio}|${estado}|${tamano}`, () =>
    datos(api.GET('/api/v1/ventas', { params: { query: { sedeId: sede.id, tamano,
      ...(medio ? { medioPago: medio } : {}), ...(estado ? { estado } : {}) } } })))
  const nombre = (codigo?: string) => medios?.find((m) => m.codigo === codigo)?.nombre ?? codigo
  const { aviso, avisar } = useAviso()
  const devolucion = useDevolucion((d) => {
    setAbierta(null)
    avisar(`Devolución registrada.${(d.efectivo ?? 0) > 0 ? ` Entrega ${texto(aCentimos(d.efectivo!))} en efectivo.` : ''}${d.aviso ? ` ${d.aviso}` : ''}`, 10_000)
    void otra()
  })

  async function buscar(e: FormEvent) {
    e.preventDefault()
    if (!numero.trim()) return
    setFallo('')
    try {
      const v = await datos(api.GET('/api/v1/ventas/busqueda', { params: { query: { numero: numero.trim(), sedeId: sede.id } } }))
      setAbierta({ id: v.id!, comprobante: v.comprobante })
    } catch (x) {
      setFallo(x instanceof ErrorApi && x.estado === 404 ? `No hay una venta ${numero.trim()} en ${sede.nombre}.` : mensajeDe(x))
    }
  }

  return (
    <section className="hojas">
      <h1 className="titular">Ventas de hoy</h1>
      {devolucion.duda && <section className="panel vidrio" aria-label="Devolución sin respuesta"><EnDuda duda={devolucion.duda} donde="la venta" /></section>}
      <form className="buscador vidrio" role="search" onSubmit={(e) => void buscar(e)}>
        <Icono nombre="buscar" />
        <input type="search" aria-label="Número de venta o de comprobante" placeholder="Número de venta o de comprobante"
          autoComplete="off" value={numero} onChange={(e) => setNumero(e.target.value)} />
        <button className="boton">Buscar</button>
      </form>
      <p className="error" role="alert">{fallo}</p>
      <div className="filtros">
        <select className="sede vidrio" aria-label="Medio de pago" value={medio} onChange={(e) => { setMedio(e.target.value); setTamano(30) }}>
          <option value="">Todos los medios</option>
          {(medios ?? []).map((m) => <option key={m.codigo} value={m.codigo}>{m.nombre}</option>)}
        </select>
        <select className="sede vidrio" aria-label="Estado" value={estado} onChange={(e) => { setEstado(e.target.value); setTamano(30) }}>
          {ESTADOS.map(([v, t]) => <option key={v} value={v}>{t}</option>)}
        </select>
      </div>
      <div className="panel vidrio">
        {error && <Fallo error={error} otra={() => void otra()} />}
        {!ventas && !error && <p role="status" className="tenue">Buscando ventas…</p>}
        {ventas && !ventas.contenido?.length && <p role="status">{medio || estado ? 'No hay ventas con esos filtros.' : 'Todavía no hay ventas hoy.'}</p>}
        <ul className="filas" aria-label="Ventas" aria-busy={cargando}>
          {(ventas?.contenido ?? []).map((v) => <Renglon key={v.id} v={v} nombre={nombre} alAbrir={() => setAbierta({ id: v.id!, comprobante: v.comprobante })} />)}
        </ul>
        {ventas && (ventas.contenido?.length ?? 0) < Math.min(ventas.total ?? 0, 100) && (
          <button type="button" className="linea ver-mas" disabled={cargando} onClick={() => setTamano(Math.min(100, tamano + 30))}>Ver más</button>
        )}
        {tamano >= 100 && (ventas?.total ?? 0) > 100 && <p className="tenue chico">Se ven las últimas 100. Busca las demás por su número.</p>}
      </div>
      {aviso}
      {abierta && <Detalle {...abierta} devolucion={devolucion} medios={medios ?? []} alCerrar={() => setAbierta(null)} alAnular={() => void otra()} />}
    </section>
  )
}

function Renglon({ v, nombre, alAbrir }: { v: Fila; nombre: (c?: string) => string | undefined; alAbrir: () => void }) {
  const s = seña(v.estado, v.conDevolucion)
  return (
    <li>
      <button type="button" onClick={alAbrir}>
        <span>
          <b>Venta {v.numero}{v.comprobante && `, ${v.comprobante}`}</b>
          <small className="tenue">{[cuando(v.fechaHora), v.cliente ?? v.empleado, v.pagos?.map((p) => nombre(p.medioPago)).join(' y '),
            v.canal === 'WEB' && 'Tienda web'].filter(Boolean).join(', ')}</small>
          {s && <small className="poco">{s}</small>}
        </span>
        <b className={v.estado === 'ANULADA' ? 'monto tachado' : 'monto'}>{texto(aCentimos(v.total ?? 0))}</b>
      </button>
    </li>
  )
}

function Detalle({ id, comprobante, medios, devolucion, alCerrar, alAnular }: {
  devolucion: ReturnType<typeof useDevolucion>
  id: string; comprobante?: string; medios: Item[]; alCerrar: () => void; alAnular: () => void
}) {
  const { puede } = useTrabajo()
  const pedir = () => datos(api.GET('/api/v1/ventas/{id}', { params: { path: { id } } }))
  const { datos: v, error, otra } = useCarga(id, pedir)
  const [anulando, setAnulando] = useState(false)
  const [devolviendo, setDevolviendo] = useState(false)
  const nombre = (codigo?: string) => medios.find((m) => m.codigo === codigo)?.nombre ?? codigo
  if (v && anulando) {
    return <Anular venta={v} medios={medios} pedir={pedir} alCerrar={alCerrar}
      alTerminar={() => { setAnulando(false); void otra(); alAnular() }} />
  }
  if (v && devolviendo && !devolucion.duda) return <Devolver venta={v} medios={medios} unico={devolucion} alCerrar={alCerrar} />
  const s = seña(v?.estado, !!v?.devoluciones?.length)
  return (
    <Dialogo titulo={v ? `Venta ${v.numero}` : 'Venta'} alCerrar={alCerrar}>
      {error && <Fallo error={error} otra={() => void otra()} />}
      {!v && !error && <p role="status" className="tenue">Abriendo…</p>}
      {v && (
        <>
          <p className="tenue">{[cuando(v.fechaHora), comprobante].filter(Boolean).join(', ')}</p>
          {s && <p className="nota"><b>{s}</b>{v.motivoAnulacion && `: ${v.motivoAnulacion}`}</p>}
          <ul className="lineas" aria-label="Productos">
            {(v.lineas ?? []).map((l, i) => (
              <li key={l.id ?? i}>
                <div><b>{l.productoNombre}</b><small className="tenue">{l.cantidad} × {texto(aCentimos(l.precioUnitario ?? 0))}</small>
                  {l.promocion && <small className="promo">{l.promocion}</small>}
                  {(l.cantidadDevuelta ?? 0) > 0 && <small className="poco">{l.cantidadDevuelta === 1 ? '1 devuelto' : `${l.cantidadDevuelta} devueltos`}</small>}</div>
                <b className="monto">{texto(aCentimos(l.subtotal ?? 0))}</b>
              </li>
            ))}
          </ul>
          <dl className="cuenta">
            {(v.cargoEnvio ?? 0) > 0 && <div><dt>Envío</dt><dd>{texto(aCentimos(v.cargoEnvio!))}</dd></div>}
            <div className="fuerte"><dt>Total</dt><dd>{texto(aCentimos(v.total ?? 0))}</dd></div>
            {(v.pagos ?? []).map((p, i) => <div key={i}><dt>{nombre(p.medioPago)}</dt><dd>{texto(aCentimos(p.monto ?? 0))}</dd></div>)}
          </dl>
          {v.aviso && <p className="nota">{v.aviso}</p>}
          {(v.devoluciones ?? []).map((d) => <p key={d.id} className="nota">Se devolvieron {texto(aCentimos(d.total ?? 0))}, {cuando(d.fechaHora)}: {d.motivo}</p>)}
          {puede('VENTAS:ANULAR') && v.estado === 'CONFIRMADA' && (
            <div className="acciones">
              {sePuedeDevolver(v) && !devolucion.duda && <button type="button" className="linea" onClick={() => { devolucion.ponerError(''); setDevolviendo(true) }}>Devolver productos</button>}
              <button type="button" className="linea alerta" onClick={() => setAnulando(true)}>Anular la venta</button></div>
          )}
        </>
      )}
    </Dialogo>
  )
}

function Anular({ venta, medios, pedir, alTerminar, alCerrar }: {
  venta: Detallada; medios: Item[]; pedir: () => Promise<Detallada>; alTerminar: () => void; alCerrar: () => void
}) {
  const id = useId()
  const { sesion, sede, codigos, puede } = useTrabajo()
  const [motivo, setMotivo] = useState('')
  const [cajaId, setCajaId] = useState<string | null>(null)
  const [error, setError] = useState('')
  const [cobros, setCobros] = useState<string[]>([])
  const [viendo, setViendo] = useState('')
  const [ocupado, setOcupado] = useState(false)
  const enCurso = useRef(false)
  const con = (a: string) => (venta.pagos ?? []).filter((p) => { const m = medios.find((x) => x.codigo === p.medioPago); return m && atributo(m, a) })
  const efectivo = con('efectivo')
  const cuenta = con('aCuenta')
  const planilla = con('planilla')
  const aMano = (venta.pagos ?? []).filter((p) => ![...efectivo, ...cuenta, ...planilla].includes(p))
  const { datos: cajas } = useCarga(sede.id, async () =>
    (efectivo.length && codigos.includes('CAJA') && puede('CAJA:VER') ? pedirCajas(sede.id) : null))
  const donde = cajas ? destino(cajas, sesion.personaId, cajaId) : null
  const suma = (x: typeof aMano) => texto(x.reduce((s, p) => s + aCentimos(p.monto ?? 0), 0))

  async function anular(e: FormEvent) {
    e.preventDefault()
    if (enCurso.current) return
    enCurso.current = true
    setOcupado(true)
    setError('')
    try {
      await datos(api.POST('/api/v1/ventas/{id}/anulacion', { params: { path: { id: venta.id! } },
        body: { motivo: motivo.trim(), ...(donde?.tipo === 'caja' && donde.cajaId ? { cajaId: donde.cajaId } : {}) } }))
      return alTerminar()
    } catch (x) {
      // Sin respuesta, quien sabe si se anuló es la venta. Anular dos veces no es posible.
      if (!(x instanceof ErrorApi) || x.estado < 400 || x.estado >= 500) {
        const ahora = await pedir().catch(() => null)
        if (ahora?.estado === 'ANULADA') return alTerminar()
      }
      const conCobros = x instanceof ErrorApi && x.codigo === 'VENTA_CON_COBROS'
      setCobros(conCobros && Array.isArray(x.extra.cobros) ? x.extra.cobros as string[] : [])
      setError(conCobros ? 'El cliente ya pagó una parte de esta venta. Primero anula ese cobro y después la venta.' : mensajeDe(x))
    } finally {
      enCurso.current = false
      setOcupado(false)
    }
  }
  return (
    <Dialogo titulo={`Anular la venta ${venta.numero}`} alCerrar={alCerrar}>
      <form className="formulario" onSubmit={(e) => void anular(e)}>
        <ul className="avisos">
          <li>Los productos vuelven al stock.</li>
          {efectivo.length > 0 && <li><b>{suma(efectivo)}</b> en efectivo salen de la caja para el cliente.</li>}
          {cuenta.length > 0 && <li>El cliente deja de deber <b>{suma(cuenta)}</b>.</li>}
          {planilla.length > 0 && <li><b>{suma(planilla)}</b> ya no se descuentan del sueldo.</li>}
          {aMano.map((p, i) => (
            <li key={i}><b>{texto(aCentimos(p.monto ?? 0))}</b> por {medios.find((m) => m.codigo === p.medioPago)?.nombre ?? p.medioPago} se devuelven a mano: el sistema no los envía.</li>
          ))}
          {!!venta.devoluciones?.length && <li>Ya hubo una devolución. Solo se devuelve lo que falta.</li>}
        </ul>
        {donde?.tipo === 'elegir' && (
          <div className="opciones juntas" role="group" aria-label="¿De qué caja sale?"><p>¿De qué caja sale?</p>
            {donde.cajas.map((c) => <button key={c.id} type="button" onClick={() => setCajaId(c.id!)}>{c.nombre}</button>)}</div>
        )}
        <div className="campo">
          <label htmlFor={id}>¿Por qué se anula?</label>
          <input id={id} required maxLength={200} autoComplete="off" value={motivo} onChange={(e) => setMotivo(e.target.value)} />
        </div>
        <p className="error" role="alert">{error}</p>
        {(puede('VENTAS:COBRAR') || puede('VENTAS:CUENTAS')) && cobros.map((c, i) => (
          <button key={c} type="button" className="linea" onClick={() => setViendo(c)}>Ver el cobro{cobros.length > 1 && ` ${i + 1}`}</button>
        ))}
        <button className="boton" disabled={ocupado || !motivo.trim() || donde?.tipo === 'elegir'}>{ocupado ? 'Anulando…' : 'Anular la venta'}</button>
      </form>
      {viendo && <DetalleCobro id={viendo} alCerrar={() => setViendo('')}
        alAnular={() => { setViendo(''); setCobros(cobros.filter((c) => c !== viendo)); setError('') }} />}
    </Dialogo>
  )
}
