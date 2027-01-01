import { useId, useRef, useState, type FormEvent } from 'react'
import { Link } from 'react-router'
import { api, datos } from '../../api/cliente'
import { ErrorApi, mensajeDe } from '../../api/errores'
import { Dialogo } from '../../base/Dialogo'
import { Icono } from '../../base/Icono'
import { Mensaje, useTitulo } from '../../base/Mensaje'
import { CampoMonto, Fallo, useAviso } from '../../base/Piezas'
import { aCentimos, aSoles, leerMonto, texto } from '../../base/dinero'
import { cuando, esDeHoy, hora } from '../../base/fechas'
import { useCarga } from '../../base/useCarga'
import { useTrabajo } from '../../marco/trabajo'
import { atributo, pedirCajas, pedirLista, type Caja, type SesionCaja } from './caja'
import { registrado, type Movimiento } from './corte'

const pedirSesion = (id: string) => datos(api.GET('/api/v1/cajas/sesiones/{id}', { params: { path: { id } } }))
/** El envío pudo llegar o no: se cortó, o falló el sistema. */
const enDuda = (e: unknown) => !(e instanceof ErrorApi) || e.estado < 400 || e.estado >= 500

export function Cajon() {
  useTitulo('Caja')
  const { sesion, sede, puede } = useTrabajo()
  const { datos: d, error, otra } = useCarga(sede.id, () => pedirCajas(sede.id))
  const [elegida, setElegida] = useState<string | null>(null)
  if (error) return <Fallo error={error} otra={() => void otra()} />
  if (!d) return <p role="status" className="tenue espera">Abriendo…</p>
  if (!d.cajas.length) {
    return <Mensaje titulo="Esta sede no tiene cajas">Pide a quien administra la empresa que agregue una caja en {sede.nombre}.</Mensaje>
  }
  const mia = d.cajas.find((c) => c.usuarioSesion === sesion.personaId)
  const caja = d.cajas.find((c) => c.id === elegida) ?? mia ?? d.cajas.find((c) => c.sesionAbiertaId) ?? d.cajas[0]!
  const propia = caja.usuarioSesion === sesion.personaId
  return (
    <section className="hojas">
      <h1 className="titular">{caja.nombre}</h1>
      {d.cajas.length > 1 && (
        <div className="opciones" role="group" aria-label="Cajas">
          {d.cajas.map((c) => (
            <button key={c.id} type="button" aria-pressed={c.id === caja.id} onClick={() => setElegida(c.id!)}>
              {c.nombre}{c.sesionAbiertaId ? '' : ', cerrada'}</button>
          ))}
        </div>
      )}
      {!caja.sesionAbiertaId
        ? <Abrir key={caja.id} caja={caja} tengoOtra={mia} alCambiar={otra} />
        : propia || puede('CAJA:SUPERVISAR')
          ? <Abierta key={caja.sesionAbiertaId} sesionId={caja.sesionAbiertaId} propia={propia} alCambiar={otra} />
          : <p className="panel vidrio">La abrió otra persona.{d.compartida && !mia && ' El efectivo que cobres se registra en esta caja.'}</p>}
    </section>
  )
}

function Abrir({ caja, tengoOtra, alCambiar }: { caja: Caja; tengoOtra?: Caja; alCambiar: () => Promise<void> }) {
  const { puede } = useTrabajo()
  const propuesto = aCentimos(caja.fondoPropuesto ?? 0)
  const [monto, setMonto] = useState(aSoles(propuesto).toFixed(2))
  const [error, setError] = useState('')
  const [ocupado, setOcupado] = useState(false)
  const fondo = leerMonto(monto)
  const diferencia = fondo === null ? 0 : fondo - propuesto
  if (!puede('CAJA:OPERAR')) return <p className="panel vidrio">Esta caja está cerrada.</p>
  if (tengoOtra) return <p className="panel vidrio">Ya tienes abierta {tengoOtra.nombre}. Ciérrala antes de abrir esta.</p>
  async function abrir(e: FormEvent) {
    e.preventDefault()
    if (fondo === null || ocupado) return
    setOcupado(true)
    setError('')
    try {
      await datos(api.POST('/api/v1/cajas/sesiones', { body: { cajaId: caja.id!, fondoInicial: aSoles(fondo) } }))
    } catch (x) {
      // Si se cortó, al leer las cajas otra vez se ve si quedó abierta. Una segunda apertura la rechaza el backend.
      setError(x instanceof ErrorApi && x.codigo === 'CAJA_YA_ABIERTA' ? 'Otra persona la abrió hace un momento.' : mensajeDe(x))
    }
    await alCambiar()
    setOcupado(false)
  }
  return (
    <form className="panel vidrio formulario angosto" onSubmit={(e) => void abrir(e)}>
      <h2>Abrir la caja</h2>
      <CampoMonto etiqueta="¿Cuánto hay en el cajón?" valor={monto} alCambiar={setMonto}
        ayuda={`En el último cierre quedó ${texto(propuesto)}.`} />
      {diferencia !== 0 && <p className="nota" role="status">Hay {texto(Math.abs(diferencia))} {diferencia > 0 ? 'más' : 'menos'} de lo que quedó. La diferencia se registrará.</p>}
      <p className="error" role="alert">{error}</p>
      <button className="boton" disabled={fondo === null || ocupado}>{ocupado ? 'Abriendo…' : 'Abrir caja'}</button>
    </form>
  )
}

const ORIGENES: Record<string, string> = { VENTA: 'Venta', ANULACION_VENTA: 'Anulación de venta', SEPARACION: 'Guardado', PASE_DEL_FONDO: 'Del fondo guardado' }
type Tipo = 'INGRESO' | 'EGRESO' | 'GUARDAR'

function Abierta({ sesionId, propia, alCambiar }: { sesionId: string; propia: boolean; alCambiar: () => Promise<void> }) {
  const { sesion, puede } = useTrabajo()
  const { datos: s, error, otra } = useCarga(sesionId, () => pedirSesion(sesionId))
  const { datos: listas } = useCarga('listas', async () => {
    const [medios, egresos, ingresos] = await Promise.all(['MEDIO_PAGO', 'CATEGORIA_EGRESO_CAJA', 'CATEGORIA_INGRESO_CAJA'].map(pedirLista))
    return { medios: medios!, egresos: egresos!, ingresos: ingresos! }
  })
  const [nuevo, setNuevo] = useState<Tipo | null>(null)
  const { aviso, avisar } = useAviso()
  if (error) return <Fallo error={error} otra={() => void otra()} />
  if (!s) return <p role="status" className="tenue espera">Abriendo…</p>
  if (s.estado !== 'ABIERTA') {
    return <p className="panel vidrio">Esta caja ya se cerró. <button type="button" className="enlace" onClick={() => void alCambiar()}>Ver cómo está ahora</button></p>
  }
  const nombre = (codigo?: string) => listas?.medios.find((m) => m.codigo === codigo)?.nombre ?? codigo
  const categoria = (codigo?: string) => [...(listas?.egresos ?? []), ...(listas?.ingresos ?? [])].find((c) => c.codigo === codigo)?.nombre
  // El efectivo no se suma aquí: solo se ve si el backend lo entrega.
  const efectivos = new Set((listas?.medios ?? []).filter((m) => atributo(m, 'efectivo')).map((m) => m.codigo))
  const otros = listas ? Object.entries(s.resumen?.porMedioPago ?? {}).filter(([m, v]) => !efectivos.has(m) && v !== 0) : []
  const movimientos = [...(s.movimientos ?? [])].reverse()
  return (
    <>
      <p className="tenue">{propia ? 'La abriste' : 'La abrió otra persona'} {esDeHoy(s.abiertaEn) ? 'a las' : 'el'} {cuando(s.abiertaEn)}</p>
      <div className="cajon">
        <div className="panel vidrio">
          <dl className="cuenta">
            <div><dt>Fondo inicial</dt><dd>{texto(aCentimos(s.fondoInicial ?? 0))}</dd></div>
            {s.esperado !== undefined && <div className="fuerte"><dt>Debe haber en el cajón</dt><dd>{texto(aCentimos(s.esperado))}</dd></div>}
          </dl>
          {otros.length > 0 && (
            <div className="nota">
              <dl className="cuenta">{otros.map(([m, v]) => <div key={m}><dt>{nombre(m)}</dt><dd>{texto(aCentimos(v))}</dd></div>)}</dl>
              <p className="tenue chico">No está en el cajón.</p>
            </div>
          )}
          {s.esperado === undefined && <p className="tenue">Al cerrar, cuentas el cajón y ahí ves si coincide.</p>}
          {puede('CAJA:OPERAR') && <div className="total"><Link className="boton" to={`/caja/cierre?sesion=${sesionId}`}>Cerrar caja</Link></div>}
        </div>
        <div className="panel vidrio">
          <div className="cabeza"><h2>Movimientos</h2></div>
          {puede('CAJA:OPERAR') && (
            <div className="opciones juntas">
              <button type="button" disabled={!listas} onClick={() => setNuevo('INGRESO')}><Icono nombre="entra" />Ingreso</button>
              <button type="button" disabled={!listas} onClick={() => setNuevo('EGRESO')}><Icono nombre="sale" />Egreso</button>
              <button type="button" disabled={!listas} onClick={() => setNuevo('GUARDAR')}><Icono nombre="guardar" />Guardar</button>
            </div>
          )}
          {!movimientos.length && <p>Todavía no hay movimientos.</p>}
          <ul className="filas quietas" aria-label="Movimientos">
            {movimientos.map((m) => (
              <li key={m.id}>
                <Icono nombre={m.tipo === 'EGRESO' ? 'sale' : 'entra'} />
                <span><b>{m.motivo?.replace(/^VENTA (?=\d)/, 'Venta ') || ORIGENES[m.origen ?? ''] || categoria(m.categoria)}</b>
                  <small className="tenue">{[hora(m.fechaHora), m.usuarioId === sesion.personaId ? 'tú' : 'otra persona',
                    m.efectivo ? categoria(m.categoria) : nombre(m.medioPago)].filter(Boolean).join(', ')}</small></span>
                <b className="monto">{m.tipo === 'EGRESO' ? '− ' : ''}{texto(aCentimos(m.monto ?? 0))}</b>
              </li>
            ))}
          </ul>
        </div>
      </div>
      {nuevo && listas && (
        <Nuevo tipo={nuevo} sesion={s} categorias={nuevo === 'INGRESO' ? listas.ingresos : listas.egresos} alCerrar={() => { setNuevo(null); void otra() }}
          alTerminar={() => { setNuevo(null); avisar('Registrado.'); void otra() }} />
      )}
      {aviso}
    </>
  )
}

const TITULOS: Record<Tipo, string> = { INGRESO: 'Ingreso de dinero', EGRESO: 'Egreso de dinero', GUARDAR: 'Guardar dinero' }

function Nuevo({ tipo, sesion: s, categorias, alTerminar, alCerrar }: {
  tipo: Tipo; sesion: SesionCaja; categorias: Awaited<ReturnType<typeof pedirLista>>; alTerminar: () => void; alCerrar: () => void
}) {
  const id = useId()
  const { sesion, puede, codigos } = useTrabajo()
  const [categoria, setCategoria] = useState('')
  const [monto, setMonto] = useState('')
  const [motivo, setMotivo] = useState(tipo === 'GUARDAR' ? 'Guardado del día' : '')
  const [error, setError] = useState('')
  const [ocupado, setOcupado] = useState(false)
  /** `duda`: no se sabe si entró. `repetir`: se comprobó que no está y la persona decide. */
  const [corte, setCorte] = useState<'' | 'duda' | 'repetir'>('')
  const [ultimos, setUltimos] = useState<Movimiento[]>([])
  const antes = useRef<string[]>((s.movimientos ?? []).map((m) => m.id!))
  const turno = useRef(false)
  const c = leerMonto(monto)
  const naturaleza = (x: (typeof categorias)[number]) => String(x.atributos?.naturaleza ?? '')
  // Lo que necesita elegir a un empleado o una cuenta se registra en su módulo.
  const visibles = categorias.filter((x) => !atributo(x, 'sistema') && naturaleza(x) !== 'ADELANTO_PERSONAL'
    && (naturaleza(x) !== 'RETIRO_DUENO' || puede('CAJA:SUPERVISAR'))
    && !(atributo(x, 'deposito') && codigos.includes('FINANZAS')))
  const listo = c !== null && c > 0 && motivo.trim() !== '' && (tipo === 'GUARDAR' || categoria !== '')

  /** Dice si se puede enviar: solo cuando se leyó la caja y el movimiento no está. */
  async function comprobar(): Promise<boolean> {
    try {
      const ahora = ((await pedirSesion(s.id!)).movimientos ?? []) as Movimiento[]
      const esta = registrado(antes.current, ahora, { tipo: tipo === 'INGRESO' ? 'INGRESO' : 'EGRESO',
        categoria: tipo === 'GUARDAR' ? 'GUARDADO' : categoria, monto: aSoles(c!), motivo: motivo.trim(), usuarioId: sesion.personaId })
      if (esta) { alTerminar(); return false }
      setUltimos(ahora.slice(-3).reverse())
      setCorte('repetir')
      setError('')
      return true
    } catch (e) {
      setCorte('duda')
      setError(mensajeDe(e))
      return false
    }
  }

  async function enviar(e: FormEvent) {
    e.preventDefault()
    if (!listo || turno.current) return
    turno.current = true
    setOcupado(true)
    setError('')
    try {
      if (corte === 'duda') return void await comprobar()
      // El primero pudo entrar mientras la persona decidía.
      if (corte === 'repetir' && !await comprobar()) return
      const params = { path: { id: s.id! } }
      if (tipo === 'GUARDAR') {
        await datos(api.POST('/api/v1/cajas/sesiones/{id}/separaciones', { params, body: { monto: aSoles(c!), motivo: motivo.trim() } }))
      } else {
        await datos(api.POST('/api/v1/cajas/sesiones/{id}/movimientos', { params,
          body: { tipo, categoria, monto: aSoles(c!), motivo: motivo.trim() } }))
      }
      alTerminar()
    } catch (x) {
      if (enDuda(x)) return void await comprobar()
      // El rechazo de un reenvío puede deberse a que el primero entró: se mira antes de volver a empezar.
      if (corte === 'repetir') {
        if (!await comprobar()) return
        if (x instanceof ErrorApi && x.codigo === 'OPERACION_OCUPADA') return setError(mensajeDe(x))
      }
      setCorte('')
      setError(mensajeDe(x))
    } finally {
      turno.current = false
      setOcupado(false)
    }
  }
  return (
    <Dialogo titulo={TITULOS[tipo]} alCerrar={() => { if (!turno.current) alCerrar() }}>
      <form className="formulario" onSubmit={(e) => void enviar(e)}>
        <fieldset disabled={ocupado || corte !== ''}>
          <CampoMonto etiqueta="Monto" valor={monto} alCambiar={setMonto} enfocar />
          {tipo !== 'GUARDAR' && (
            <div className="campo">
              <label htmlFor={`${id}c`}>Categoría</label>
              <select id={`${id}c`} required value={categoria} onChange={(e) => setCategoria(e.target.value)}>
                <option value="" disabled>Elige una</option>
                {visibles.map((x) => <option key={x.codigo} value={x.codigo}>{x.nombre}</option>)}
              </select>
            </div>
          )}
          <div className="campo">
            <label htmlFor={`${id}m`}>Motivo</label>
            <input id={`${id}m`} required maxLength={300} autoComplete="off" value={motivo} onChange={(e) => setMotivo(e.target.value)} />
          </div>
        </fieldset>
        {tipo === 'GUARDAR' && <p className="tenue chico">Sale del cajón y queda en el fondo guardado de la sede.</p>}
        {corte === 'duda' && <p className="nota" role="status">No sabemos si quedó registrado. Compruébalo antes de seguir.</p>}
        {corte === 'repetir' && <p className="nota" role="status">Se cortó la conexión y este movimiento no aparece en la caja. ¿Lo enviamos otra vez?</p>}
        {corte === 'repetir' && ultimos.length > 0 && (
          <ul className="filas quietas" aria-label="Últimos movimientos">
            {ultimos.map((m) => <li key={m.id}><span>{m.motivo}</span>
              <b className="monto">{m.tipo === 'EGRESO' ? '− ' : ''}{texto(aCentimos(m.monto))}</b></li>)}
          </ul>
        )}
        <p className="error" role="alert">{error}</p>
        <button className="boton" disabled={!listo || ocupado}>
          {ocupado ? 'Un momento…' : corte === 'duda' ? 'Comprobar' : corte === 'repetir' ? 'Enviar otra vez' : 'Registrar'}</button>
        {corte === 'repetir' && <button type="button" className="linea" disabled={ocupado} onClick={alCerrar}>No, dejarlo así</button>}
      </form>
    </Dialogo>
  )
}
