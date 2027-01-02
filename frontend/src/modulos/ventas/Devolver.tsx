import { useId, useRef, useState, type FormEvent } from 'react'
import { api, datos } from '../../api/cliente'
import type { components } from '../../api/esquema'
import { Dialogo } from '../../base/Dialogo'
import { Fallo } from '../../base/Piezas'
import { aCentimos, texto } from '../../base/dinero'
import { useCarga } from '../../base/useCarga'
import { useDemora } from '../../base/useDemora'
import { useUnico } from '../../base/useUnico'
import { atributo, type Item } from '../caja/caja'
import { DeQueCaja, useDestino } from '../caja/useDestino'
import { Cantidad } from './Cantidad'

type E = components['schemas']
type Venta = E['pe.gestion.ventas.servicio.VentasServicio.VentaVista']
type Linea = E['pe.gestion.ventas.servicio.VentasServicio.LineaVista']
type Devuelta = E['pe.gestion.ventas.servicio.DevolucionesServicio.DevolucionVista']
type Cuerpo = E['pe.gestion.ventas.web.VentasController.DevolucionSolicitud']

const redondo = (n: number) => Math.round(n * 1000) / 1000
export const queda = (l: Linea) => redondo((l.cantidad ?? 0) - (l.cantidadDevuelta ?? 0))

/** Una venta cargada al sueldo se anula completa: el descuento es de toda la compra. */
export const sePuedeDevolver = (v: Venta) => v.estado === 'CONFIRMADA' && !v.cargoId && (v.lineas ?? []).some((l) => queda(l) > 0)

/** Vive en la lista de ventas: si una devolución queda sin respuesta, se comprueba desde ahí. */
export const useDevolucion = (alTerminar: (d: Devuelta) => void) =>
  useUnico('devolucion', ({ clave, cuerpo }) => {
    const { ventaId, ...body } = cuerpo as Cuerpo & { ventaId: string }
    return datos(api.POST('/api/v1/ventas/{id}/devoluciones', { params: { path: { id: ventaId }, header: { 'Idempotency-Key': clave } }, body }))
  }, alTerminar)

export function Devolver({ venta, medios, unico, alCerrar }: {
  venta: Venta; medios: Item[]; unico: ReturnType<typeof useDevolucion>; alCerrar: () => void
}) {
  const id = useId()
  const lineas = (venta.lineas ?? []).filter((l) => queda(l) > 0)
  const [cuantos, setCuantos] = useState<Record<string, number>>({})
  const [motivo, setMotivo] = useState('')
  const [aviso, setAviso] = useState('')
  const malas = useRef(new Set<string>())
  const elegidas = lineas.flatMap((l) => (cuantos[l.id!] ? [{ lineaId: l.id!, cantidad: cuantos[l.id!]! }] : []))
  const llave = JSON.stringify(elegidas)
  const quieta = useDemora(llave, 300)
  // Si alguien devolvió o cobró mientras tanto, el envío se rechaza y se calcula otra vez.
  const { datos: d, error, cargando, otra } = useCarga(`${quieta}|${unico.error}`, async () => (quieta === '[]' ? null : { de: quieta,
    calculo: await datos(api.POST('/api/v1/ventas/{id}/devoluciones/calculo', { params: { path: { id: venta.id! } },
      body: { lineas: JSON.parse(quieta) as Cuerpo['lineas'] } })) }))
  const calculo = d?.de === llave && !cargando ? d.calculo : null
  const efectivo = aCentimos(calculo?.efectivo ?? 0)
  const caja = useDestino(efectivo > 0)
  const otroMedio = (venta.pagos ?? []).find((p) => { const m = medios.find((x) => x.codigo === p.medioPago)
    return !m || !['efectivo', 'aCuenta', 'planilla', 'enLinea'].some((a) => atributo(m, a)) })
  const listo = !!calculo && !unico.ocupado && !!motivo.trim() && caja.listo && !aviso

  function poner(l: Linea, n: number | null) {
    const mal = n === null ? `Revisa la cantidad de ${l.productoNombre}.` : n > queda(l) ? `De ${l.productoNombre} solo quedan ${queda(l)} por devolver.` : ''
    if (mal) malas.current.add(l.id!)
    else { malas.current.delete(l.id!); setCuantos((c) => ({ ...c, [l.id!]: n! })) }
    if (mal || !malas.current.size) setAviso(mal)
    unico.ponerError('')
    return !mal
  }
  function enviar(e: FormEvent) {
    e.preventDefault()
    if (!listo) return
    unico.mandar({ ventaId: venta.id!, lineas: elegidas, motivo: motivo.trim(), ...(caja.cajaId ? { cajaId: caja.cajaId } : {}) },
      `Devolución de ${texto(aCentimos(calculo.total ?? 0))} de la venta ${venta.numero}`)
  }
  return (
    <Dialogo titulo={`Devolver de la venta ${venta.numero}`} alCerrar={alCerrar}>
      <form className="formulario" onSubmit={enviar}>
        <ul className="lineas" aria-label="¿Qué vuelve?">
          {lineas.map((l) => (
            <li key={l.id}>
              <div><b>{l.productoNombre}</b><small className="tenue">{queda(l) === l.cantidad ? `Llevó ${l.cantidad}` : `Quedan ${queda(l)} de ${l.cantidad}`}</small></div>
              <Cantidad nombre={l.productoNombre ?? ''} decimales={!Number.isInteger(l.cantidad)} cantidad={cuantos[l.id!] ?? 0} alCambiar={(n) => poner(l, n)} />
            </li>
          ))}
        </ul>
        <button type="button" className="enlace" disabled={unico.ocupado}
          onClick={() => { malas.current.clear(); setAviso(''); setCuantos(Object.fromEntries(lineas.map((l) => [l.id!, queda(l)]))) }}>Devolver todo</button>
        {aviso && <p className="poco" role="alert">{aviso}</p>}
        {error && <Fallo error={error} otra={() => void otra()} />}
        {elegidas.length > 0 && (
          <ul className="avisos" role="status" aria-label="Qué pasará">
            {!calculo && !error && <li className="tenue">Calculando…</li>}
            {calculo && (
              <>
                {(calculo.aCuenta ?? 0) > 0 && <li>El cliente deja de deber <b>{texto(aCentimos(calculo.aCuenta!))}</b>.</li>}
                {efectivo > 0 && <li><b>{texto(efectivo)}</b> en efectivo salen de la caja para el cliente{otroMedio && ', aunque no pagó todo en efectivo'}.</li>}
                {(calculo.enLinea ?? 0) > 0 && <li><b>{texto(aCentimos(calculo.enLinea!))}</b> se pagaron en línea y quedan pendientes de devolver.</li>}
                <li>Lo devuelto queda disponible para vender. Si tiene una falla, apártalo.</li>
              </>
            )}
          </ul>
        )}
        <DeQueCaja caja={caja} pregunta="¿De qué caja sale?" falta="Para devolver efectivo hace falta una caja abierta." />
        <div className="campo">
          <label htmlFor={id}>¿Por qué se devuelve?</label>
          <input id={id} required maxLength={200} autoComplete="off" value={motivo} onChange={(e) => setMotivo(e.target.value)} />
        </div>
        <p className="error" role="alert">{unico.error}</p>
        <button className="boton" disabled={!listo}>{unico.ocupado ? 'Registrando…' : `Devolver${calculo ? ` ${texto(aCentimos(calculo.total ?? 0))}` : ''}`}</button>
      </form>
    </Dialogo>
  )
}
