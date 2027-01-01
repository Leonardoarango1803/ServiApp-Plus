import { useEffect } from 'react'
import { cuantos } from '../../base/cantidad'
import { Fallo } from '../../base/Piezas'
import { partes, ponerDato, type Lista } from './mercaderia'
import { Elegir, Renglones, useConfirmaMucho } from './Renglones'
import { sinEnter, Taller, type EnTaller } from './Taller'
import { useSitios } from './useSitios'

export const Pasar = () => (
  <Taller tarea="pasar" titulo="Pasar mercadería" otraVez="Pasar más"
    explica="Busca lo que vas a llevar del almacén a la tienda, o de un lugar a otro de la sede."
    hecho={(_, l) => <p>Listo. Pasaste {cuantos(l.renglones.reduce((s, r) => s + (r.cantidad ?? 0), 0))} en total.</p>}>
    {(t) => <Formulario {...t} />}
  </Taller>
)

const origen = (lista: Lista, s: ReturnType<typeof useSitios>) => {
  if (lista.desde) return lista.desde
  const total = (clave: string) => lista.renglones.reduce((n, r) => n + Math.max(0, s.hay(r.productoId, clave)), 0)
  return s.opciones.filter((o) => o.clave !== s.tiendaId && total(o.clave) > 0).sort((a, b) => total(b.clave) - total(a.clave))[0]?.clave ?? ''
}

function Formulario({ lista, cambiar, mandar, ocupado, error, rechazos }: EnTaller) {
  const sitios = useSitios(lista.renglones.map((r) => r.productoId))
  // Un rechazo suele ser porque ya no alcanza: se vuelve a leer lo que hay.
  useEffect(() => { if (rechazos) sitios.otra() }, [rechazos]) // eslint-disable-line
  const desde = origen(lista, sitios)
  const hacia = lista.hacia ? (sitios.opciones.some((o) => o.clave === lista.hacia) ? lista.hacia : '') : (desde === sitios.tiendaId ? '' : sitios.tiendaId ?? '')
  const completa = sitios.listo && !!desde && !!hacia && desde !== hacia && !ocupado
    && lista.renglones.every((r) => r.cantidad !== null && r.cantidad <= sitios.hay(r.productoId, desde))
  const { registrar, dialogo } = useConfirmaMucho(lista, () => {
    const [o, d] = [partes(desde), partes(hacia)]
    mandar({ origenAlmacenId: o.almacenId, destinoAlmacenId: d.almacenId,
      ...(o.ubicacionId ? { origenUbicacionId: o.ubicacionId } : {}), ...(d.ubicacionId ? { destinoUbicacionId: d.ubicacionId } : {}),
      lineas: lista.renglones.map((r) => ({ productoId: r.productoId, cantidad: r.cantidad! })) })
  })
  return (
    <form className="formulario" onKeyDown={sinEnter} onSubmit={(e) => { e.preventDefault(); if (completa) registrar() }}>
      <div className="dos">
        <Elegir etiqueta="¿De dónde sale?" valor={desde} opciones={sitios.opciones} bloqueado={ocupado} alElegir={(c) => cambiar((l) => ponerDato(l, { desde: c }))} />
        <Elegir etiqueta="¿A dónde va?" valor={hacia} opciones={sitios.opciones} bloqueado={ocupado} alElegir={(c) => cambiar((l) => ponerDato(l, { hacia: c }))} />
      </div>
      {desde && desde === hacia && <p className="error" role="alert">Elige dos lugares distintos.</p>}
      {sitios.error && <Fallo error={sitios.error} otra={sitios.otra} />}
      <Renglones lista={lista} cambiar={cambiar} ocupado={ocupado} extra={(r) => {
        if (!sitios.sitios.has(r.productoId) || !desde) return null
        const hay = sitios.hay(r.productoId, desde)
        return <small className={(r.cantidad ?? 0) > hay ? 'poco' : 'tenue'}>{hay > 0 ? `Hay ${cuantos(hay)}` : 'No hay en ese lugar'}</small>
      }} />
      <p className="error" role="alert">{error}</p>
      <button type="submit" className="boton" disabled={!completa}>
        {ocupado ? 'Registrando…' : `Pasar ${cuantos(lista.renglones.reduce((s, r) => s + (r.cantidad ?? 0), 0))}`}</button>
      {dialogo}
    </form>
  )
}
