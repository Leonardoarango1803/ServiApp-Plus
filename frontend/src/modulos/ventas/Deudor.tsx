import { useId, useState, type FormEvent } from 'react'
import { Link, useParams } from 'react-router'
import { api, datos } from '../../api/cliente'
import { ErrorApi, mensajeDe } from '../../api/errores'
import type { components } from '../../api/esquema'
import { Dialogo } from '../../base/Dialogo'
import { useTitulo } from '../../base/Mensaje'
import { CampoMonto, Fallo, useAviso } from '../../base/Piezas'
import { aCentimos, aSoles, leerMonto, texto } from '../../base/dinero'
import { dia, hoyLima } from '../../base/fechas'
import { useCarga } from '../../base/useCarga'
import { EnDuda, useUnico } from '../../base/useUnico'
import { useTrabajo } from '../../marco/trabajo'
import { atributo, pedirLista, type Item } from '../caja/caja'
import { DeQueCaja, useDestino } from '../caja/useDestino'
import { vence, type CobroHecho, type Documento } from './deuda'

type Cuerpo = components['schemas']['pe.gestion.ventas.servicio.CuentasCobrarServicio.CobroDatos']

const MESES = 3
const haceMeses = (n: number) => {
  const d = new Date(`${hoyLima()}T12:00:00Z`)
  d.setUTCMonth(d.getUTCMonth() - n)
  return d.toISOString().slice(0, 10)
}

export function Deudor() {
  const { clienteId = '' } = useParams()
  return <DeCliente key={clienteId} id={clienteId} />
}

function DeCliente({ id }: { id: string }) {
  const { sede, puede } = useTrabajo()
  const [meses, setMeses] = useState(MESES)
  const [viendo, setViendo] = useState('')
  const { aviso, avisar } = useAviso()
  const detalle = puede('VENTAS:CUENTAS')
  const { datos: d, error, cargando, otra } = useCarga(`${id}|${sede.id}|${meses}`, async () => {
    const medios = await pedirLista('MEDIO_PAGO')
    if (!detalle) {
      const c = await datos(api.GET('/api/v1/clientes/{id}', { params: { path: { id } } }))
      return { nombre: c.nombre ?? '', debe: aCentimos(c.saldo ?? 0), medios, pendientes: null, cobros: null }
    }
    const [pendientes, cuenta] = await Promise.all([
      datos(api.GET('/api/v1/cuentas-por-cobrar/documentos', { params: { query: { clienteId: id, estado: 'PENDIENTE', sedeId: sede.id } } })),
      datos(api.GET('/api/v1/cuentas-por-cobrar/clientes/{id}/estado-cuenta', { params: { path: { id }, query: { desde: haceMeses(meses) } } })),
    ])
    return { nombre: cuenta.cliente ?? '', medios, pendientes, debe: pendientes.reduce((s, x) => s + aCentimos(x.saldo ?? 0), 0),
      cobros: (cuenta.movimientos ?? []).filter((m) => m.tipo === 'COBRO').reverse() }
  })
  useTitulo(d?.nombre ?? 'Por cobrar')
  const nombre = (codigo?: string) => d?.medios.find((m) => m.codigo === codigo)?.nombre ?? codigo
  return (
    <section className="hojas">
      <Link className="enlace" to="/ventas/por-cobrar">Volver a Por cobrar</Link>
      {error && <Fallo error={error} otra={() => void otra()} />}
      {!d && !error && <p role="status" className="tenue">Abriendo…</p>}
      {d && (
        <>
          <h1 className="titular">{d.nombre}</h1>
          <div className="dos-hojas">
            <section className="panel vidrio" aria-label="Deuda">
              <p className="tenue">{detalle ? `Debe en ${sede.nombre}` : 'Debe en tus sedes'}</p>
              <p className="grande">{texto(d.debe)}</p>
              {d.pendientes && (
                <ul className="filas quietas" aria-label="Ventas por cobrar">
                  {d.pendientes.map((x) => (
                    <li key={x.id}>
                      <span><b>{nombreVenta(x)}</b><small className={(x.diasVencidos ?? 0) > 0 ? 'poco' : 'tenue'}>{vence(x.vencimiento!, hoyLima())}</small></span>
                      <b className="monto">{texto(aCentimos(x.saldo ?? 0))}</b>
                    </li>
                  ))}
                </ul>
              )}
              {d.cobros && (
                <>
                  <h2>Cobros</h2>
                  {!d.cobros.length && <p className="tenue">No hay cobros en los últimos {meses} meses.</p>}
                  <ul className="filas" aria-label="Cobros">
                    {d.cobros.map((m) => (
                      <li key={m.id}><button type="button" onClick={() => setViendo(m.id!)}>
                        <span><b>{dia(m.fecha)}</b><small className="tenue">{nombre(m.medioPago)}</small>{m.anulado && <small className="poco">Anulado</small>}</span>
                        <b className={m.anulado ? 'monto tachado' : 'monto'}>{texto(aCentimos(m.abono ?? 0))}</b>
                      </button></li>
                    ))}
                  </ul>
                  <button type="button" className="enlace" disabled={cargando} onClick={() => setMeses(meses + 12)}>Ver más atrás</button>
                </>
              )}
            </section>
            {puede('VENTAS:COBRAR') && (
              <section className="panel vidrio" aria-label="Cobrar">
                <Cobrar key={sede.id} clienteId={id} cliente={d.nombre} debe={d.debe} pendientes={d.pendientes} medios={d.medios} cargando={cargando}
                  alRechazo={() => void otra()} alCobrar={(c) => { avisar(`Cobraste ${texto(aCentimos(c.monto ?? 0))}.`); void otra() }} />
              </section>
            )}
          </div>
        </>
      )}
      {viendo && <DetalleCobro id={viendo} alCerrar={() => setViendo('')}
        alAnular={() => { setViendo(''); avisar('Cobro anulado.'); void otra() }} />}
      {aviso}
    </section>
  )
}

const nombreVenta = (x: Documento) => (x.ventaNumero ? `Venta ${x.ventaNumero}` : `Venta del ${dia(x.emision)}`)

function Cobrar({ clienteId, cliente, debe, pendientes, medios, cargando, alCobrar, alRechazo }: {
  clienteId: string; cliente: string; debe: number; pendientes: Documento[] | null; medios: Item[]; cargando: boolean
  alCobrar: (c: CobroHecho) => void; alRechazo: () => void
}) {
  const id = useId()
  const { sede } = useTrabajo()
  const sirven = medios.filter((m) => !['aCuenta', 'planilla', 'enLinea'].some((a) => atributo(m, a)))
  const [medio, setMedio] = useState('')
  const [monto, setMonto] = useState<string | null>(null)
  const [venta, setVenta] = useState('')
  const elegida = pendientes?.find((x) => x.id === venta)
  const tope = elegida ? aCentimos(elegida.saldo ?? 0) : debe
  const efectivo = sirven.some((m) => m.codigo === medio && atributo(m, 'efectivo'))
  const caja = useDestino(efectivo)
  const unico = useUnico('cobro', ({ clave, cuerpo }) => datos(api.POST('/api/v1/cuentas-por-cobrar/cobros', {
    params: { header: { 'Idempotency-Key': clave } }, body: cuerpo as Cuerpo })),
    (c) => { setMonto(null); setVenta(''); alCobrar(c) }, () => { setMonto(null); alRechazo() })
  if (unico.duda) return <EnDuda duda={unico.duda} donde="los cobros del cliente" />
  if (!debe) return <p role="status">{pendientes ? `No debe nada en ${sede.nombre}.` : 'No debe nada.'}</p>
  const escrito = monto ?? aSoles(tope).toFixed(2)
  const c = leerMonto(escrito)
  const mal = c === null || c <= 0 ? 'Escribe un monto, por ejemplo 1000.50.' : c > tope ? `No puede pasar de ${texto(tope)}.` : ''
  function cobrar(e: FormEvent) {
    e.preventDefault()
    if (mal || !medio || !caja.listo || cargando) return
    const cuerpo: Cuerpo = { clienteId, sedeId: sede.id, medioPago: medio, monto: aSoles(c!),
      // Sin decir cuáles, el backend cobraría también lo de las otras sedes de la persona.
      ...(pendientes ? { documentos: elegida ? [elegida.id!] : pendientes.map((x) => x.id!) } : {}),
      ...(caja.cajaId ? { cajaId: caja.cajaId } : {}) }
    unico.mandar(cuerpo, `Cobro de ${texto(c!)} a ${cliente}`)
  }
  return (
    <form className="formulario" onSubmit={cobrar}>
      <h2>Cobrar</h2>
      {(pendientes?.length ?? 0) > 1 && (
        <div className="campo">
          <label htmlFor={`${id}v`}>¿Qué paga?</label>
          <select id={`${id}v`} value={venta} disabled={unico.ocupado} onChange={(e) => { setVenta(e.target.value); setMonto(null) }}>
            <option value="">Empezar por lo más antiguo</option>
            {pendientes!.map((x) => <option key={x.id} value={x.id}>{nombreVenta(x)}, {texto(aCentimos(x.saldo ?? 0))}</option>)}
          </select>
        </div>
      )}
      {!pendientes && <p className="tenue">Se paga primero lo más antiguo, aunque sea de otra de tus sedes.</p>}
      <CampoMonto etiqueta="¿Cuánto paga?" valor={escrito} alCambiar={setMonto} error={mal || undefined} />
      <div className="opciones juntas" role="group" aria-label="Medios de pago">
        {sirven.map((m) => <button key={m.codigo} type="button" aria-pressed={m.codigo === medio} disabled={unico.ocupado}
          onClick={() => { setMedio(m.codigo!); unico.ponerError('') }}>{m.nombre}</button>)}
      </div>
      <DeQueCaja caja={caja} pregunta="¿A qué caja va el efectivo?" falta="Para cobrar en efectivo hace falta una caja abierta." />
      {efectivo && caja.donde?.tipo === 'aparte' && <p className="nota">No tienes una caja abierta. El efectivo quedará anotado fuera de caja.</p>}
      <p className="error" role="alert">{unico.error}</p>
      <button className="boton" disabled={unico.ocupado || cargando || !!mal || !medio || !caja.listo}>
        {unico.ocupado ? 'Registrando…' : `Cobrar ${mal ? '' : texto(c!)}`}</button>
    </form>
  )
}

/** Un cobro, con lo que pagó y la opción de anularlo. */
export function DetalleCobro({ id, alCerrar, alAnular }: { id: string; alCerrar: () => void; alAnular: () => void }) {
  const campo = useId()
  const { puede, codigos } = useTrabajo()
  const pedir = () => datos(api.GET('/api/v1/cuentas-por-cobrar/cobros/{id}', { params: { path: { id } } }))
  const { datos: d, error: sinDatos, otra } = useCarga(id, async () => {
    const [cobro, medios] = await Promise.all([pedir(), pedirLista('MEDIO_PAGO')])
    return { cobro, medio: medios.find((m) => m.codigo === cobro.medioPago) }
  })
  const [anulando, setAnulando] = useState(false)
  const [motivo, setMotivo] = useState('')
  const [error, setError] = useState('')
  const [ocupado, setOcupado] = useState(false)
  const efectivo = !!d?.medio && atributo(d.medio, 'efectivo')
  const caja = useDestino(anulando && efectivo)
  const monto = texto(aCentimos(d?.cobro.monto ?? 0))
  async function anular(e: FormEvent) {
    e.preventDefault()
    setOcupado(true)
    setError('')
    try {
      await datos(api.POST('/api/v1/cuentas-por-cobrar/cobros/{id}/anulacion', { params: { path: { id } },
        body: { motivo: motivo.trim(), ...(caja.cajaId ? { cajaId: caja.cajaId } : {}) } }))
      return alAnular()
    } catch (x) {
      // Sin respuesta, quien sabe si se anuló es el cobro. Anular dos veces no es posible.
      if (!(x instanceof ErrorApi) || x.estado < 400 || x.estado >= 500) {
        const ahora = await pedir().catch(() => null)
        if (ahora?.estado === 'ANULADO') return alAnular()
      }
      setError(mensajeDe(x))
    }
    setOcupado(false)
  }
  return (
    <Dialogo titulo={anulando ? 'Anular el cobro' : `Cobro de ${d ? monto : ''}`} alCerrar={alCerrar}>
      {sinDatos && <Fallo error={sinDatos} otra={() => void otra()} />}
      {!d && !sinDatos && <p role="status" className="tenue">Abriendo…</p>}
      {d && !anulando && (
        <>
          <p className="tenue">{[dia(d.cobro.fecha), d.medio?.nombre ?? d.cobro.medioPago, d.cobro.nota].filter(Boolean).join(', ')}</p>
          {(d.cobro.aplicaciones ?? []).some((a) => a.ventaNumero) && (
            <ul className="lineas" aria-label="Ventas que pagó">
              {d.cobro.aplicaciones!.map((a, i) => <li key={i}><b>{a.ventaNumero ? `Venta ${a.ventaNumero}` : 'Otra sede'}</b><span>{texto(aCentimos(a.monto ?? 0))}</span></li>)}
            </ul>
          )}
          {d.cobro.estado === 'ANULADO' && <p className="nota"><b>Anulado</b>{d.cobro.motivoAnulacion && `: ${d.cobro.motivoAnulacion}`}</p>}
          {puede('VENTAS:ANULAR') && d.cobro.estado === 'VIGENTE' && (
            <div className="acciones"><button type="button" className="linea alerta" onClick={() => setAnulando(true)}>Anular el cobro</button></div>
          )}
        </>
      )}
      {d && anulando && (
        <form className="formulario" onSubmit={(e) => void anular(e)}>
          <ul className="avisos">
            <li>El cliente vuelve a deber <b>{monto}</b>.</li>
            {efectivo && codigos.includes('CAJA') && <li><b>{monto}</b> en efectivo salen de la caja donde entraron. Si ya cerró, salen de la que esté abierta.</li>}
            {!efectivo && <li><b>{monto}</b> por {d.medio?.nombre ?? d.cobro.medioPago} se devuelven a mano: el sistema no los envía.</li>}
          </ul>
          {caja.donde?.tipo === 'elegir' && <DeQueCaja caja={caja} pregunta="Si la caja ya cerró, ¿de cuál sale?" falta="" />}
          <div className="campo">
            <label htmlFor={campo}>¿Por qué se anula?</label>
            <input id={campo} required maxLength={200} autoComplete="off" data-enfocar value={motivo} onChange={(e) => setMotivo(e.target.value)} />
          </div>
          <p className="error" role="alert">{error}</p>
          <button className="boton" disabled={ocupado || !motivo.trim()}>{ocupado ? 'Anulando…' : 'Anular el cobro'}</button>
        </form>
      )}
    </Dialogo>
  )
}
