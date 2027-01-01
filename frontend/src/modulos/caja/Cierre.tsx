import { useEffect, useId, useRef, useState, type FormEvent } from 'react'
import { Link, useSearchParams } from 'react-router'
import { api, datos } from '../../api/cliente'
import { ErrorApi, mensajeDe } from '../../api/errores'
import { Mensaje, useTitulo } from '../../base/Mensaje'
import { CampoMonto, Fallo } from '../../base/Piezas'
import { aCentimos, aSoles, leerMonto, texto, type Centimos } from '../../base/dinero'
import { useCarga } from '../../base/useCarga'
import { useTrabajo } from '../../marco/trabajo'
import { atributo, pedirCajas, pedirLista, type Item, type SesionCaja } from './caja'

const DENOMINACIONES: Centimos[] = [20000, 10000, 5000, 2000, 1000, 500, 200, 100, 50, 20, 10]
const aCaja = <Link className="boton" to="/caja">Volver a Caja</Link>

export function Cierre() {
  useTitulo('Cerrar caja')
  const { sede, puede } = useTrabajo()
  const [consulta] = useSearchParams()
  const pedida = consulta.get('sesion')
  const { datos: d, error, otra } = useCarga(`${sede.id}|${pedida}`, async () => {
    const [s, cajas, medios, modo] = await Promise.all([
      pedida
        ? datos(api.GET('/api/v1/cajas/sesiones/{id}', { params: { path: { id: pedida } } }))
        : datos(api.GET('/api/v1/cajas/sesiones/actual', { params: { query: { sedeId: sede.id } } })),
      pedirCajas(sede.id), pedirLista('MEDIO_PAGO'),
      puede('VENTAS:VER') ? datos(api.GET('/api/v1/ventas/configuracion', { params: { query: { sedeId: sede.id } } })) : null,
    ])
    return { s: s as SesionCaja | undefined, tolerancia: aCentimos(cajas.tolerancia), medios,
      nombre: cajas.cajas.find((c) => c.id === s?.cajaId)?.nombre ?? 'Caja', soloTotal: modo?.modo === 'REPORTE_DIARIO' }
  })
  if (error) return <Fallo error={error} otra={() => void otra()} />
  if (!d) return <p role="status" className="tenue espera">Abriendo…</p>
  if (!d.s || d.s.sedeId !== sede.id) return <Mensaje titulo="No tienes una caja abierta" accion={aCaja}>Abre una en {sede.nombre} para poder cerrarla.</Mensaje>
  if (d.s.estado !== 'ABIERTA') return <Cerrada s={d.s} nombre={d.nombre} medios={d.medios} />
  return <Cerrar s={d.s} nombre={d.nombre} medios={d.medios} tolerancia={d.tolerancia} soloTotal={d.soloTotal} />
}

interface Conteo { contado: Centimos; esperado: Centimos }

function Cerrar({ s, nombre, medios, tolerancia, soloTotal }: {
  s: SesionCaja; nombre: string; medios: Item[]; tolerancia: Centimos; soloTotal: boolean
}) {
  const id = useId()
  const { puede } = useTrabajo()
  const [porTotal, setPorTotal] = useState(false)
  const [piezas, setPiezas] = useState<Record<number, string>>({})
  const [escrito, setEscrito] = useState('')
  const [declarados, setDeclarados] = useState<Record<string, string>>({})
  const [conteo, setConteo] = useState<Conteo | null>(null)
  const [sinArqueo, setSinArqueo] = useState(soloTotal)
  const [guardado, setGuardado] = useState('')
  const [explica, setExplica] = useState('')
  const [sonVentas, setSonVentas] = useState(false)
  const [error, setError] = useState('')
  const [ocupado, setOcupado] = useState(false)
  const [final, setFinal] = useState<SesionCaja | null>(null)
  const turno = useRef(false)
  const titulo = useRef<HTMLHeadingElement>(null)
  const primera = useRef(true)
  useEffect(() => {
    if (primera.current) { primera.current = false; return }
    titulo.current?.focus()
  }, [conteo])
  if (final) return <Cerrada s={final} nombre={nombre} medios={medios} />

  const entero = (t?: string) => (/^\d{0,5}$/.test((t ?? '').trim()) ? Number(t ?? 0) : null)
  const malas = DENOMINACIONES.some((d) => entero(piezas[d]) === null)
  const sumado = DENOMINACIONES.reduce((t, d) => t + d * (entero(piezas[d]) ?? 0), 0)
  const contado = porTotal ? leerMonto(escrito) : malas ? null : sumado
  const desglose = porTotal ? [] : DENOMINACIONES.filter((d) => entero(piezas[d]))
    .map((d) => ({ denominacion: aSoles(d), cantidad: entero(piezas[d])! }))
  const monto = conteo?.contado ?? contado ?? 0
  const diferencia = conteo ? conteo.contado - conteo.esperado : 0
  const guardar = guardado.trim() ? leerMonto(guardado) : 0
  const falta = conteo !== null && diferencia < 0
  const exige = falta && -diferencia > tolerancia
  const otros = medios.filter((m) => !['efectivo', 'aCuenta', 'planilla', 'enLinea'].some((a) => atributo(m, a)))
  const montosMal = otros.some((m) => declarados[m.codigo!]?.trim() && leerMonto(declarados[m.codigo!]!) === null)
  const guardarMal = guardar === null || guardar > monto
  const decide = conteo !== null || sinArqueo

  async function hacer(f: () => Promise<void>) {
    if (turno.current) return
    turno.current = true
    setOcupado(true)
    setError('')
    try { await f() } catch (e) { setError(mensajeDe(e)) } finally { turno.current = false; setOcupado(false) }
  }

  const contar = (e: FormEvent) => {
    e.preventDefault()
    if (contado === null) return
    if (sinArqueo) return void cerrar()
    // Si se corta, contar otra vez solo agrega otro conteo igual.
    void hacer(async () => {
      try {
        const c = await datos(api.POST('/api/v1/cajas/sesiones/{id}/conteos', { params: { path: { id: s.id! } },
          body: { contado: aSoles(contado), desglose } }))
        setConteo({ contado, esperado: aCentimos(c.esperado ?? 0) })
      } catch (x) {
        if (!(x instanceof ErrorApi) || x.codigo !== 'CONTEO_NO_APLICA') throw x
        setSinArqueo(true)
        setError('Esta sede registra solo el total del día. Completa los otros medios y cierra la caja.')
      }
    })
  }

  /** Lo que ya decidió (guardado, explicación) se conserva. */
  function recontar(): never {
    setConteo(null)
    setSonVentas(false)
    throw new ErrorApi(409, 'CONTEO_REQUERIDO', 'Hubo un movimiento en la caja después de tu conteo. Cuenta otra vez el efectivo.')
  }

  function cerrar() {
    if (guardarMal || montosMal || (exige && !explica.trim())) return
    void hacer(async () => {
      const otrosMontos = Object.fromEntries(otros.map((m) => [m.codigo!, leerMonto(declarados[m.codigo!] ?? '') ?? 0])
        .filter(([, v]) => (v as number) > 0).map(([m, v]) => [m, aSoles(v as number)]))
      // A quien supervisa el backend no le exige un conteo al día: se compara aquí.
      if (conteo && puede('CAJA:SUPERVISAR')) {
        const ahora = await datos(api.GET('/api/v1/cajas/sesiones/{id}', { params: { path: { id: s.id! } } }))
        if (ahora.estado !== 'ABIERTA') return setFinal(ahora)
        if (ahora.esperado !== undefined && aCentimos(ahora.esperado) !== conteo.esperado) recontar()
      }
      try {
        setFinal(await datos(api.POST('/api/v1/cajas/sesiones/{id}/cierre', { params: { path: { id: s.id! } }, body: {
          contado: aSoles(monto), desglose, guardado: aSoles(guardar!),
          ...(sinArqueo ? { declarados: otrosMontos } : {}),
          ...(explica.trim() ? (falta ? { justificacion: explica.trim() } : { observaciones: explica.trim() }) : {}),
          ...(sonVentas && diferencia > 0 ? { ventaSinRegistro: aSoles(diferencia) } : {}),
        } })))
      } catch (x) {
        if (conteo && x instanceof ErrorApi && (x.codigo === 'CONTEO_REQUERIDO' || (x.codigo === 'JUSTIFICACION_REQUERIDA' && !exige))) recontar()
        if (!(x instanceof ErrorApi) || x.estado < 400 || x.estado >= 500 || x.codigo === 'SESION_CERRADA') {
          const ahora = await datos(api.GET('/api/v1/cajas/sesiones/{id}', { params: { path: { id: s.id! } } })).catch(() => null)
          if (ahora && ahora.estado !== 'ABIERTA') return setFinal(ahora)
        }
        throw x
      }
    })
  }

  const decision = (
    <>
      <CampoMonto etiqueta="¿Cuánto guardas?" valor={guardado} alCambiar={setGuardado}
        ayuda={guardarMal ? `No puede pasar de lo que contaste, ${texto(monto)}.` : 'Sale del cajón y queda en el fondo guardado.'} />
      {!guardarMal && <p className="vuelto"><span>Queda en el cajón</span><b>{texto(monto - guardar!)}</b></p>}
      <div className="campo">
        <label htmlFor={id}>{exige ? '¿Qué pasó con lo que falta?' : 'Observaciones (opcional)'}</label>
        <input id={id} required={exige} maxLength={300} autoComplete="off" value={explica} onChange={(e) => setExplica(e.target.value)} />
      </div>
    </>
  )

  return (
    <section className="hojas">
      <h1 className="titular">Cerrar {nombre}</h1>
      {/* Con `key`, tocar «Volver a contar» no puede enviar el formulario que lo reemplaza. */}
      {conteo ? (
        <form key="comparar" className="panel vidrio formulario angosto" onSubmit={(e) => { e.preventDefault(); cerrar() }}>
          <h2 ref={titulo} tabIndex={-1}>{diferencia === 0 ? 'Cuadra' : diferencia < 0 ? `Faltan ${texto(-diferencia)}` : `Sobran ${texto(diferencia)}`}</h2>
          <dl className="cuenta">
            <div><dt>Contaste</dt><dd>{texto(conteo.contado)}</dd></div>
            <div><dt>Debía haber</dt><dd>{texto(conteo.esperado)}</dd></div>
          </dl>
          {diferencia > 0 && (
            <label className="casilla"><input type="checkbox" checked={sonVentas} onChange={(e) => setSonVentas(e.target.checked)} />
              Son ventas que no se registraron</label>
          )}
          {decision}
          <p className="error" role="alert">{error}</p>
          <button className="boton" disabled={ocupado || guardarMal || (exige && !explica.trim())}>{ocupado ? 'Cerrando…' : 'Cerrar caja'}</button>
          <button type="button" className="linea" disabled={ocupado} onClick={() => { setConteo(null); setError('') }}>Volver a contar</button>
        </form>
      ) : (
        <form key="contar" className="panel vidrio formulario angosto" onSubmit={contar}>
          <h2 ref={titulo} tabIndex={-1}>Cuenta el efectivo</h2>
          <div className="opciones juntas" role="group" aria-label="Forma de contar">
            <button type="button" aria-pressed={!porTotal} onClick={() => setPorTotal(false)}>Por billetes</button>
            <button type="button" aria-pressed={porTotal} onClick={() => setPorTotal(true)}>Escribir el total</button>
          </div>
          {porTotal
            ? <CampoMonto etiqueta="Efectivo contado" valor={escrito} alCambiar={setEscrito} />
            : (
              <div className="billetes">
                {DENOMINACIONES.map((d) => (
                  <label key={d}><span>{d < 100 ? texto(d) : `S/ ${aSoles(d)}`}</span>
                    <input inputMode="numeric" autoComplete="off" placeholder="0" aria-label={`Cuántos de ${texto(d)}`}
                      aria-invalid={entero(piezas[d]) === null} value={piezas[d] ?? ''} onChange={(e) => setPiezas({ ...piezas, [d]: e.target.value })} /></label>
                ))}
              </div>
            )}
          <p className="vuelto" role="status"><span>Contado</span><b>{contado === null ? '…' : texto(contado)}</b></p>
          {sinArqueo && (
            <>
              <h2>Lo que se vendió con otros medios</h2>
              {otros.map((m) => <CampoMonto key={m.codigo} etiqueta={m.nombre ?? ''} valor={declarados[m.codigo!] ?? ''}
                alCambiar={(v) => setDeclarados({ ...declarados, [m.codigo!]: v })} />)}
              {decision}
            </>
          )}
          <p className="error" role="alert">{error}</p>
          <button className="boton" disabled={ocupado || contado === null || (decide && (guardarMal || montosMal))}>
            {ocupado ? 'Un momento…' : sinArqueo ? 'Cerrar caja' : 'Comparar'}</button>
        </form>
      )}
    </section>
  )
}

function Cerrada({ s, nombre, medios }: { s: SesionCaja; nombre: string; medios: Item[] }) {
  const diferencia = aCentimos(s.diferencia ?? 0)
  const efectivo = s.ventasEfectivoCalculadas
  const otros = Object.entries(s.declarados ?? {})
  const vendido = aCentimos(efectivo ?? 0) + otros.reduce((t, [, v]) => t + aCentimos(v), 0)
  const dato = (etiqueta: string, v?: number) => (v ? <div><dt>{etiqueta}</dt><dd>{texto(aCentimos(v))}</dd></div> : null)
  return (
    <section className="hojas">
      <h1 className="titular">{nombre} cerrada</h1>
      <div className="panel vidrio angosto">
        <h2>{efectivo !== undefined ? `Se vendió ${texto(vendido)}`
          : diferencia === 0 ? 'Cerró sin diferencia' : `${diferencia < 0 ? 'Faltaron' : 'Sobraron'} ${texto(Math.abs(diferencia))}`}</h2>
        <dl className="cuenta">
          {dato('Efectivo contado', s.contado)}
          {dato('Ventas en efectivo', efectivo)}
          {otros.map(([m, v]) => <div key={m}><dt>{medios.find((x) => x.codigo === m)?.nombre ?? m}</dt><dd>{texto(aCentimos(v))}</dd></div>)}
          {dato('Ventas sin registro', s.ventaSinRegistro)}
          {dato('Guardado', s.guardado)}
          <div className="fuerte"><dt>Queda en el cajón</dt><dd>{texto(aCentimos(s.queda ?? 0))}</dd></div>
        </dl>
        <div className="total">{aCaja}</div>
      </div>
    </section>
  )
}
