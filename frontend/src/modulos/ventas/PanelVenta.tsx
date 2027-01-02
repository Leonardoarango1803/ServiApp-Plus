import { useEffect, useRef, useState } from 'react'
import { api, datos } from '../../api/cliente'
import { mensajeDe } from '../../api/errores'
import { Icono } from '../../base/Icono'
import { Fallo } from '../../base/Piezas'
import { aCentimos, texto, type Centimos } from '../../base/dinero'
import { useTrabajo } from '../../marco/trabajo'
import { Cantidad } from './Cantidad'
import { Clientes } from './Clientes'
import { Cobro, Registrada, SinRespuesta } from './Cobro'
import { PonerCupon, porQueNo, Rebajar } from './Ajustes'
import { elegirCliente, elegirEmpleado, paraCalcular, ponerCantidad, ponerCupon, rebajar, VACIA, type Hecha, type Linea, type Reglas, type Venta } from './venta'

type Calculo = Awaited<ReturnType<typeof pedirCalculo>>
const pedirCalculo = (sedeId: string, venta: Venta) => datos(api.POST('/api/v1/ventas/calculo', { body: { sedeId, ...paraCalcular(venta) } }))

/** Total y promociones que calcula el backend para lo que hay ahora en la venta. */
function useCalculo(sedeId: string, venta: Venta) {
  const [vuelta, setVuelta] = useState(0)
  const huella = JSON.stringify([vuelta, paraCalcular(venta)])
  const [hecho, setHecho] = useState<{ huella: string; calculo?: Calculo; error?: string }>({ huella: '' })
  const actual = useRef(venta)
  actual.current = venta
  useEffect(() => {
    if (!actual.current.lineas.length) return
    let vigente = true
    const t = setTimeout(() => {
      pedirCalculo(sedeId, actual.current).then(
        (calculo) => { if (vigente) setHecho({ huella, calculo }) },
        (e: unknown) => { if (vigente) setHecho({ huella, error: mensajeDe(e) }) })
    }, 300)
    return () => { vigente = false; clearTimeout(t) }
  }, [huella, sedeId])
  const alDia = hecho.huella === huella
  return { calculo: hecho.calculo, alDia: alDia && !!hecho.calculo, error: alDia ? hecho.error : undefined,
    otra: () => setVuelta((n) => n + 1) }
}

export function PanelVenta({ venta, cambiar, avisar, alVender, impide, reglas }: {
  reglas: Reglas
  venta: Venta; cambiar: (f: (v: Venta) => Venta) => void; avisar: (t: string) => void; alVender: () => void
  impide: (productoId: string, cantidad: number) => string
}) {
  const { sede, puede } = useTrabajo()
  const { calculo, alDia, error, otra } = useCalculo(sede.id, venta)
  const [abierto, setAbierto] = useState(false)
  const [cobrando, setCobrando] = useState(false)
  const [enviando, setEnviando] = useState(false)
  const [eligiendo, setEligiendo] = useState(false)
  const [rebajando, setRebajando] = useState<Linea | null>(null)
  const [conCupon, setConCupon] = useState(false)
  const { hecha } = venta
  const titulo = useRef<HTMLHeadingElement>(null)
  const total: Centimos = aCentimos(calculo?.total ?? 0)
  const unidades = venta.lineas.length
  const paso = hecha ? 'hecha' : venta.intento && !enviando ? 'duda' : cobrando && unidades ? 'cobro' : 'venta'
  // El teclado y el lector de pantalla siguen al paso nuevo.
  const anterior = useRef(paso)
  useEffect(() => {
    if (anterior.current !== paso) titulo.current?.focus()
    anterior.current = paso
  }, [paso])

  // En el celular la venta ocupa toda la pantalla: al empezar otra se vuelve a los productos.
  const nueva = () => { cambiar((v) => ({ ...v, hecha: null })); setCobrando(false); setAbierto(false) }
  const terminar = (h: Hecha) => { setEnviando(false); cambiar(() => ({ ...VACIA, hecha: h })); alVender() }
  // Cantidades escritas que no valen: no se cobra lo anterior sin que la persona lo note.
  const malas = useRef(new Map<string, string>())
  function cantidad(l: Linea, n: number | null) {
    const no = n === null ? `Revisa la cantidad de ${l.nombre}${l.decimales ? '.' : ': se vende por unidades enteras.'}`
      : n > l.cantidad ? impide(l.productoId, n) : ''
    if (no) { malas.current.set(l.productoId, no); avisar(no) }
    else {
      malas.current.delete(l.productoId)
      if (l.rebaja && n && n !== l.cantidad) avisar(`Cambió la cantidad de ${l.nombre}: se quitó su rebaja.`)
      cambiar((v) => ponerCantidad(v, l.productoId, n!))
    }
    return !no
  }
  function cobrar() {
    const mal = venta.lineas.map((l) => malas.current.get(l.productoId)).find(Boolean)
    if (mal) avisar(mal)
    else setCobrando(true)
  }
  const delProducto = (id: string) => (calculo?.lineas ?? []).filter((x) => x.productoId === id)
  // Con un cupón que no se aplicó no se cobra: el cliente espera ese descuento.
  const cuponMal = !!venta.cupon && !!calculo && alDia && !calculo.cupon?.aplicado
  const importe = (x: { subtotal?: number; descuento?: number }) => aCentimos(x.subtotal ?? 0) + aCentimos(x.descuento ?? 0)
  const e = venta.empleado
  const cliente = (bloqueado = false) => puede('VENTAS:VER') && (<>
    <button type="button" className="cliente" disabled={bloqueado} onClick={() => setEligiendo(true)}>
      <Icono nombre="personal" /><span>{venta.empleado ? <>{venta.empleado.nombre}<small className="tenue"> del equipo</small></> : venta.cliente?.nombre ?? 'Clientes varios'}</span><Icono nombre="siguiente" />
    </button>
    {e && e.descuento > 0 && (
      <label className="casilla"><input type="checkbox" checked={e.aplica} disabled={bloqueado}
        onChange={(x) => cambiar((v) => elegirEmpleado(v, { ...e, aplica: x.target.checked }))} />Con su descuento de {e.descuento} %</label>
    )}
    {e?.soyYo && <p className="nota">Te estás cobrando a ti. La venta queda a tu nombre.</p>}
  </>)

  return (
    <>
      {(unidades > 0 || hecha) && !abierto && (
        <button type="button" className="barra-venta" onClick={() => setAbierto(true)}>
          <span>{hecha ? 'Venta registrada' : venta.intento ? 'Venta sin respuesta' : `${unidades} ${unidades === 1 ? 'producto' : 'productos'}`}</span>
          <b>{!hecha && calculo && alDia ? texto(total) : 'Ver'}</b>
        </button>
      )}
      <aside className={`venta vidrio${abierto ? ' abierta' : ''}`} aria-label="Venta">
        <div className="cabeza">
          <h2 ref={titulo} tabIndex={-1}>{{ venta: 'Venta', cobro: 'Cobrar', duda: 'Venta sin respuesta', hecha: 'Venta registrada' }[paso]}</h2>
          <button type="button" className="redondo solo-chico" aria-label="Volver a los productos" onClick={() => setAbierto(false)}>
            <Icono nombre="cerrar" /></button>
        </div>
        {paso === 'hecha' && <Registrada hecha={hecha!} alSeguir={nueva} />}
        {paso === 'duda' && <SinRespuesta comprobantes={reglas.comprobantes} venta={venta} cambiar={cambiar} alTerminar={terminar}
          alRechazo={(m) => { avisar(m); otra() }} />}
        {paso === 'cobro' && (
          <Cobro comprobantes={reglas.comprobantes} venta={venta} total={total} alDia={alDia && !cuponMal} error={error} recalcular={otra} cambiar={cambiar} cliente={cliente}
            alEnviar={setEnviando} alTerminar={terminar} alVolver={() => setCobrando(false)} />
        )}
        {paso === 'venta' && (
          <>
            {cliente()}
            {!unidades && <p className="vacia tenue">Toca un producto o pasa el lector de código de barras.</p>}
            <ul className="lineas" aria-label="Productos de la venta">
              {venta.lineas.map((l) => {
                const partes = delProducto(l.productoId)
                const promo = partes.find((x) => x.promocion)?.promocion
                return (
                  <li key={l.productoId}>
                    <div><b>{l.nombre}</b>{promo && alDia && <small className="promo">{promo}</small>}
                      {alDia && partes.some((x) => x.origenDescuento === 'PERSONAL' && x.descuento) && <small className="promo">Descuento de personal</small>}</div>
                    <b className={alDia ? 'monto' : 'monto viejo'}>
                      {partes.length ? texto(partes.reduce((s, x) => s + aCentimos(x.subtotal ?? 0), 0)) : '…'}</b>
                    <Cantidad nombre={l.nombre} decimales={l.decimales} cantidad={l.cantidad} alCambiar={(n) => cantidad(l, n)} />
                    {(l.rebaja || puede('VENTAS:DESCONTAR')) && (
                      <div className="rebaja">
                        {l.rebaja && <small className="promo">Rebaja de {texto(l.rebaja)}</small>}
                        {puede('VENTAS:DESCONTAR') && <button type="button" className="enlace" disabled={!alDia || !partes.length} onClick={() => setRebajando(l)}
                          aria-label={`${l.rebaja ? 'Cambiar la rebaja de' : 'Rebajar'} ${l.nombre}`}>{l.rebaja ? 'Cambiar' : 'Rebajar'}</button>}
                        {l.rebaja && <button type="button" className="enlace" aria-label={`Quitar la rebaja de ${l.nombre}`}
                          onClick={() => cambiar((v) => rebajar(v, l.productoId))}>Quitar</button>}
                      </div>
                    )}
                  </li>
                )
              })}
            </ul>
            {error && <Fallo error={error} otra={otra} />}
            {unidades > 0 && (venta.cupon ? (
              <div className="cupon" role="status">
                <span>Cupón {venta.cupon}{alDia && calculo && (cuponMal
                  ? <small className="poco">No se aplicó: {porQueNo(calculo.cupon?.motivo, texto(aCentimos(calculo.cupon?.falta ?? 0)))}.</small>
                  : <small className="promo">Descuenta {texto(aCentimos(calculo.descuentoCupon ?? 0))}</small>)}</span>
                <button type="button" className="enlace" aria-label="Quitar el cupón" onClick={() => cambiar((v) => ponerCupon(v, ''))}>Quitar</button>
              </div>
            ) : reglas.cupones && <button type="button" className="enlace" onClick={() => setConCupon(true)}>Agregar cupón</button>)}
            <div className="total">
              {unidades > 0 && (
                <p aria-live="polite" className={alDia ? '' : 'viejo'}>
                  <span>Total</span><b>{calculo ? texto(total) : '…'}</b></p>
              )}
              {unidades > 0 && alDia && (calculo?.descuento ?? 0) > 0 && (
                <p className="tenue chico"><span>Descuento incluido</span><span>{texto(aCentimos(calculo!.descuento!))}</span></p>
              )}
              {/* No espera al total nuevo: al escribir una cantidad y tocar aquí, el toque se perdería. Confirmar sí espera. */}
              <button type="button" className="boton" disabled={!unidades || !calculo || !!error || cuponMal} onClick={cobrar}>Cobrar</button>
            </div>
          </>
        )}
      </aside>
      {conCupon && <PonerCupon alCerrar={() => setConCupon(false)} alAplicar={(c) => { cambiar((v) => ponerCupon(v, c)); setConCupon(false) }} />}
      {rebajando && <Rebajar nombre={rebajando.nombre} rebaja={rebajando.rebaja} alCerrar={() => setRebajando(null)}
        importe={delProducto(rebajando.productoId).reduce((s, x) => s + importe(x), 0)}
        pierde={delProducto(rebajando.productoId).map((x) => (x.promocion ? `la promoción «${x.promocion}»` : x.origenDescuento === 'PERSONAL' && x.descuento && 'el descuento de personal')).find(Boolean) || undefined}
        alAplicar={(r) => { cambiar((v) => rebajar(v, rebajando.productoId, r)); setRebajando(null) }} />}
      {eligiendo && <Clientes elegido={venta.cliente} empleadoId={venta.empleado?.id} alCerrar={() => setEligiendo(false)}
        alElegir={(c) => { cambiar((v) => elegirCliente(v, c)); setEligiendo(false) }}
        alEquipo={(c) => { cambiar((v) => elegirEmpleado(v, c)); setEligiendo(false) }} />}
    </>
  )
}
