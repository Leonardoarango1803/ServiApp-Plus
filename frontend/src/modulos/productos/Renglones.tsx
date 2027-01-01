import { useEffect, useState, type ReactNode } from 'react'
import { leerCantidad } from '../../base/cantidad'
import { Dialogo } from '../../base/Dialogo'
import { Icono } from '../../base/Icono'
import { cuantos } from '../../base/cantidad'
import { leerCosto, MUCHO, ponerCantidad, quitar, type Lista, type Renglon } from './mercaderia'

/** Al contar, 0 también es una cantidad. */
export const leer = (escrita: string, decimales: boolean, conCero: boolean) =>
  (conCero && /^0+$/.test(escrita.trim()) ? 0 : leerCantidad(escrita, decimales))

export function CampoCantidad({ etiqueta, valor, decimales, conCero = false, bloqueado, alCambiar }: {
  etiqueta: string; valor: number | null; decimales: boolean; conCero?: boolean; bloqueado?: boolean
  alCambiar: (n: number | null) => void
}) {
  const [escrita, setEscrita] = useState(valor === null ? '' : String(valor))
  // La cantidad también cambia desde afuera: con el lector, o al pedir que se cuente otra vez.
  useEffect(() => {
    setEscrita((e) => (leer(e, decimales, conCero) === valor ? e : valor === null ? '' : String(valor)))
  }, [valor]) // eslint-disable-line
  return (
    <input className="cifra" aria-label={etiqueta} inputMode={decimales ? 'decimal' : 'numeric'} autoComplete="off" value={escrita}
      disabled={bloqueado} aria-invalid={(escrita.trim() !== '' && leer(escrita, decimales, conCero) === null) || undefined}
      onFocus={(e) => e.target.select()}
      onChange={(e) => { setEscrita(e.target.value); alCambiar(leer(e.target.value, decimales, conCero)) }} />
  )
}

export function Renglones({ lista, cambiar, ocupado, conCero, extra }: {
  lista: Lista; cambiar: (f: (l: Lista) => Lista) => void; ocupado: boolean; conCero?: boolean; extra?: (r: Renglon) => ReactNode
}) {
  return (
    <ul className="lineas renglones">
      {lista.renglones.map((r) => (
        <li key={r.productoId}>
          <span><b>{r.nombre}</b><small className="tenue">{r.codigo}</small></span>
          <CampoCantidad etiqueta={`Cantidad de ${r.nombre}`} valor={r.cantidad} decimales={r.decimales} conCero={conCero} bloqueado={ocupado}
            alCambiar={(n) => cambiar((l) => ponerCantidad(l, r.productoId, n))} />
          <button type="button" className="redondo" aria-label={`Quitar ${r.nombre}`} disabled={ocupado}
            onClick={() => cambiar((l) => quitar(l, r.productoId))}><Icono nombre="cerrar" /></button>
          {extra?.(r)}
        </li>
      ))}
    </ul>
  )
}

/** Antes de registrar una cantidad o un costo muy grande, pregunta: suele ser un código leído en el campo equivocado. */
export function useConfirmaMucho(lista: Lista, seguir: () => void) {
  const [abierto, setAbierto] = useState(false)
  const muchos = lista.renglones.filter((r) => (r.cantidad ?? 0) > MUCHO)
  const caros = lista.renglones.filter((r) => (leerCosto(r.costo ?? '') ?? 0) > MUCHO)
  return {
    registrar: () => (muchos.length || caros.length ? setAbierto(true) : seguir()),
    dialogo: abierto && (
      <Dialogo titulo={muchos.length ? '¿Son tantas?' : '¿Cuesta tanto?'} alCerrar={() => setAbierto(false)}>
        {muchos.map((r) => <p key={r.productoId}>{r.nombre}: <b>{cuantos(r.cantidad ?? 0)}</b></p>)}
        {caros.map((r) => <p key={r.productoId}>{r.nombre}: <b>S/ {cuantos(leerCosto(r.costo!)!)}</b> cada uno</p>)}
        <div className="acciones">
          <button type="button" className="boton" onClick={() => { setAbierto(false); seguir() }}>Sí, registrar</button>
          <button type="button" className="linea" onClick={() => setAbierto(false)}>Corregir</button>
        </div>
      </Dialogo>
    ),
  }
}

export const Elegir = ({ etiqueta, valor, opciones, bloqueado, alElegir }: {
  etiqueta: string; valor: string; opciones: { clave: string; nombre: string }[]; bloqueado?: boolean; alElegir: (clave: string) => void
}) => (
  <label className="campo">{etiqueta}
    <select value={valor} disabled={bloqueado} onChange={(e) => alElegir(e.target.value)}>
      {!opciones.some((o) => o.clave === valor) && <option value="">Elige uno</option>}
      {opciones.map((o) => <option key={o.clave} value={o.clave}>{o.nombre}</option>)}
    </select>
  </label>
)
