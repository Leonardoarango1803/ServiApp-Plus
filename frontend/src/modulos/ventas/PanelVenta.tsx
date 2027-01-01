import { useEffect, useRef, useState } from 'react'
import { api, datos } from '../../api/cliente'
import { mensajeDe } from '../../api/errores'
import { Icono } from '../../base/Icono'
import { Fallo } from '../../base/Piezas'
import { aCentimos, texto, type Centimos } from '../../base/dinero'
import { useTrabajo } from '../../marco/trabajo'
import { Clientes } from './Clientes'
import { Cobro, Registrada, SinRespuesta } from './Cobro'
import { elegirCliente, leerCantidad, ponerCantidad, VACIA, type Hecha, type Linea, type Venta } from './venta'

type Calculo = Awaited<ReturnType<typeof pedirCalculo>>
const pedirCalculo = (sedeId: string, lineas: Linea[]) => datos(api.POST('/api/v1/ventas/calculo', {
  body: { sedeId, lineas: lineas.map(({ productoId, cantidad }) => ({ productoId, cantidad })) } }))

/** Total y promociones que calcula el backend para lo que hay ahora en la venta. */
function useCalculo(sedeId: string, lineas: Linea[]) {
  const [vuelta, setVuelta] = useState(0)
  const huella = JSON.stringify([vuelta, lineas.map((l) => [l.productoId, l.cantidad])])
  const [hecho, setHecho] = useState<{ huella: string; calculo?: Calculo; error?: string }>({ huella: '' })
  const actuales = useRef(lineas)
  actuales.current = lineas
  useEffect(() => {
    if (!actuales.current.length) return
    let vigente = true
    const t = setTimeout(() => {
      pedirCalculo(sedeId, actuales.current).then(
        (calculo) => { if (vigente) setHecho({ huella, calculo }) },
        (e: unknown) => { if (vigente) setHecho({ huella, error: mensajeDe(e) }) })
    }, 300)
    return () => { vigente = false; clearTimeout(t) }
  }, [huella, sedeId])
  const alDia = hecho.huella === huella
  return { calculo: hecho.calculo, alDia: alDia && !!hecho.calculo, error: alDia ? hecho.error : undefined,
    otra: () => setVuelta((n) => n + 1) }
}

export function PanelVenta({ venta, cambiar, avisar, alVender, impide }: {
  venta: Venta; cambiar: (f: (v: Venta) => Venta) => void; avisar: (t: string) => void; alVender: () => void
  impide: (productoId: string, cantidad: number) => string
}) {
  const { sede, puede } = useTrabajo()
  const { calculo, alDia, error, otra } = useCalculo(sede.id, venta.lineas)
  const [abierto, setAbierto] = useState(false)
  const [cobrando, setCobrando] = useState(false)
  const [enviando, setEnviando] = useState(false)
  const [eligiendo, setEligiendo] = useState(false)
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
    else { malas.current.delete(l.productoId); cambiar((v) => ponerCantidad(v, l.productoId, n!)) }
    return !no
  }
  function cobrar() {
    const mal = venta.lineas.map((l) => malas.current.get(l.productoId)).find(Boolean)
    if (mal) avisar(mal)
    else setCobrando(true)
  }
  const delProducto = (id: string) => (calculo?.lineas ?? []).filter((x) => x.productoId === id)
  const cliente = (bloqueado = false) => puede('VENTAS:VER') && (
    <button type="button" className="cliente" disabled={bloqueado} onClick={() => setEligiendo(true)}>
      <Icono nombre="personal" /><span>{venta.cliente?.nombre ?? 'Clientes varios'}</span><Icono nombre="siguiente" />
    </button>
  )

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
        {paso === 'duda' && <SinRespuesta venta={venta} cambiar={cambiar} alTerminar={terminar}
          alRechazo={(m) => { avisar(m); otra() }} />}
        {paso === 'cobro' && (
          <Cobro venta={venta} total={total} alDia={alDia} error={error} recalcular={otra} cambiar={cambiar} cliente={cliente}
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
                    <div><b>{l.nombre}</b>{promo && alDia && <small className="promo">{promo}</small>}</div>
                    <b className={alDia ? 'monto' : 'monto viejo'}>
                      {partes.length ? texto(partes.reduce((s, x) => s + aCentimos(x.subtotal ?? 0), 0)) : '…'}</b>
                    <Cantidad linea={l} alCambiar={(n) => cantidad(l, n)} />
                  </li>
                )
              })}
            </ul>
            {error && <Fallo error={error} otra={otra} />}
            <div className="total">
              {unidades > 0 && (
                <p aria-live="polite" className={alDia ? '' : 'viejo'}>
                  <span>Total</span><b>{calculo ? texto(total) : '…'}</b></p>
              )}
              {unidades > 0 && alDia && (calculo?.descuento ?? 0) > 0 && (
                <p className="tenue chico"><span>Descuento incluido</span><span>{texto(aCentimos(calculo!.descuento!))}</span></p>
              )}
              {/* No espera al total nuevo: al escribir una cantidad y tocar aquí, el toque se perdería. Confirmar sí espera. */}
              <button type="button" className="boton" disabled={!unidades || !calculo || !!error} onClick={cobrar}>Cobrar</button>
            </div>
          </>
        )}
      </aside>
      {eligiendo && <Clientes elegido={venta.cliente} alCerrar={() => setEligiendo(false)}
        alElegir={(c) => { cambiar((v) => elegirCliente(v, c)); setEligiendo(false) }} />}
    </>
  )
}

function Cantidad({ linea, alCambiar }: { linea: Linea; alCambiar: (n: number | null) => boolean }) {
  const [escrita, setEscrita] = useState<string | null>(null)
  const [mal, setMal] = useState(false)
  function aplicar() {
    if (escrita === null) return
    poner(leerCantidad(escrita, linea.decimales), true)
  }
  /** Con los botones, un tope de stock deja la cantidad como estaba; lo escrito queda a la vista para corregirlo. */
  function poner(n: number | null, aMano = false) {
    const vale = alCambiar(n)
    setMal(aMano && !vale)
    if (vale || !aMano) setEscrita(null)
  }
  return (
    <div className="cantidad">
      <button type="button" className="redondo" aria-label={linea.cantidad > 1 ? `Quitar uno de ${linea.nombre}` : `Quitar ${linea.nombre}`}
        onClick={() => poner(linea.cantidad > 1 ? Math.round((linea.cantidad - 1) * 1000) / 1000 : 0)}>−</button>
      <input aria-label={`Cantidad de ${linea.nombre}`} aria-invalid={mal || undefined} inputMode={linea.decimales ? 'decimal' : 'numeric'}
        value={escrita ?? String(linea.cantidad)} onChange={(e) => setEscrita(e.target.value)} onFocus={(e) => e.target.select()}
        onBlur={aplicar} onKeyDown={(e) => { if (e.key === 'Enter') aplicar() }} />
      <button type="button" className="redondo" aria-label={`Agregar uno de ${linea.nombre}`} onClick={() => poner(linea.cantidad + 1)}>+</button>
    </div>
  )
}
