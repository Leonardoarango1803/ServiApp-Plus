import { cuantos } from '../../base/cantidad'
import { Fallo } from '../../base/Piezas'
import { useTrabajo } from '../../marco/trabajo'
import { leerCosto, partes, ponerCosto, ponerDato } from './mercaderia'
import { Elegir, Renglones, useConfirmaMucho } from './Renglones'
import { sinEnter, Taller, type EnTaller } from './Taller'
import { useSitios } from './useSitios'

const MOTIVOS = [
  { clave: 'COMPRA', nombre: 'Compra' }, { clave: 'INVENTARIO_INICIAL', nombre: 'Ya lo tenía (inventario inicial)' },
  { clave: 'DEVOLUCION_CLIENTE', nombre: 'Devolución de un cliente' }, { clave: 'OTRO', nombre: 'Otro' },
]

export const Ingresar = () => (
  <Taller tarea="ingresar" titulo="Ingresar mercadería" otraVez="Ingresar más"
    explica="Lee el código o busca cada producto que llegó. Cada lectura suma uno."
    hecho={(m) => <p>Listo. Ingresaste {cuantos((m.lineas ?? []).reduce((s, l) => s + (l.cantidad ?? 0), 0))} en total.</p>}>
    {(t) => <Formulario {...t} />}
  </Taller>
)

function Formulario({ lista, cambiar, mandar, ocupado, error }: EnTaller) {
  const { puede } = useTrabajo()
  // Sin permiso para ver los almacenes, los productos dicen cuál es la tienda y en qué otros lugares están.
  const sitios = useSitios(puede('ALMACENES:VER') ? [] : lista.renglones.map((r) => r.productoId))
  const opciones = sitios.opciones.filter((o) => !o.clave.includes('/'))
  // Si el lugar elegido ya no está entre las opciones, se vuelve a elegir: mandarlo a la tienda sería otro lugar.
  const hacia = lista.hacia ? (opciones.some((o) => o.clave === lista.hacia) ? lista.hacia : '') : sitios.tiendaId ?? ''
  const motivo = lista.motivo || 'COMPRA'
  const costoMal = (c?: string) => !!c?.trim() && leerCosto(c) === null
  const completa = lista.renglones.every((r) => r.cantidad !== null && !costoMal(r.costo)) && !!hacia && !ocupado
  const { registrar, dialogo } = useConfirmaMucho(lista, () => mandar({
    ...partes(hacia), motivo, ...(lista.guia.trim() ? { documentoRef: lista.guia.trim() } : {}),
    lineas: lista.renglones.map((r) => ({ productoId: r.productoId, cantidad: r.cantidad!,
      ...(r.costo?.trim() ? { costoUnitario: leerCosto(r.costo)! } : {}) })),
  }))
  return (
    <form className="formulario" onKeyDown={sinEnter} onSubmit={(e) => { e.preventDefault(); if (completa) registrar() }}>
      <div className="dos">
        <Elegir etiqueta="¿A dónde va?" valor={hacia} opciones={opciones} bloqueado={ocupado} alElegir={(c) => cambiar((l) => ponerDato(l, { hacia: c }))} />
        <Elegir etiqueta="¿Por qué ingresa?" valor={motivo} opciones={MOTIVOS} bloqueado={ocupado} alElegir={(c) => cambiar((l) => ponerDato(l, { motivo: c }))} />
      </div>
      {sitios.error && <Fallo error={sitios.error} otra={sitios.otra} />}
      {sitios.listo && !opciones.length && <p className="error" role="alert">Esta sede no tiene un almacén para recibir mercadería.</p>}
      <Renglones lista={lista} cambiar={cambiar} ocupado={ocupado} extra={(r) => (<>
        <label className="costo">Costo de cada uno
          <input className="cifra" inputMode="decimal" autoComplete="off" placeholder="Opcional" value={r.costo ?? ''} disabled={ocupado}
            aria-label={`Costo de ${r.nombre}`} aria-invalid={costoMal(r.costo) || undefined}
            onChange={(e) => cambiar((l) => ponerCosto(l, r.productoId, e.target.value))} /></label>
        {costoMal(r.costo) && <small className="poco">Escribe el costo sin separar los miles, como 1500 o 1.50.</small>}
      </>)} />
      <label className="campo">Guía o factura
        <input autoComplete="off" maxLength={60} placeholder="Opcional" value={lista.guia} disabled={ocupado}
          onChange={(e) => cambiar((l) => ponerDato(l, { guia: e.target.value }))} /></label>
      <p className="error" role="alert">{error}</p>
      <button type="submit" className="boton" disabled={!completa}>
        {ocupado ? 'Registrando…' : `Ingresar ${cuantos(lista.renglones.reduce((s, r) => s + (r.cantidad ?? 0), 0))}`}</button>
      {dialogo}
    </form>
  )
}
