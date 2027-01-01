import { useState } from 'react'
import type { Sesion } from '../api/sesion'
import { Dialogo } from '../base/Dialogo'
import { leerVenta, llaveVenta } from '../modulos/ventas/venta'
import { leerLista, llaveLista } from '../modulos/productos/mercaderia'
import type { Sede } from './sede'

export function SelectorSede({ sesion, sedes, sede, alCambiar }: {
  sesion: Sesion; sedes: Sede[]; sede: Sede; alCambiar: (s: Sede) => void
}) {
  const [pedida, setPedida] = useState<{ sede: Sede; que: string } | null>(null)
  function elegir(id: string) {
    const nueva = sedes.find((s) => s.id === id)!
    const v = leerVenta(sessionStorage, llaveVenta(sesion.personaId, sesion.empresaId!, sede.id))
    const mercaderia = (['ingresar', 'pasar', 'contar'] as const)
      .some((t) => leerLista(sessionStorage, llaveLista(sesion.personaId, sesion.empresaId!, sede.id, t)).renglones.length)
    if (v.lineas.length || mercaderia) setPedida({ sede: nueva, que: v.lineas.length ? 'una venta a medias' : 'mercadería a medias' })
    else alCambiar(nueva)
  }
  return (
    <>
      <select className="sede vidrio" aria-label="Sede" value={sede.id} onChange={(e) => elegir(e.target.value)}>
        {sedes.map((s) => <option key={s.id} value={s.id}>{s.nombre}</option>)}
      </select>
      {pedida && (
        <Dialogo titulo={`Tienes ${pedida.que}`} alCerrar={() => setPedida(null)}>
          <p>Se queda guardada en {sede.nombre}. La encontrarás ahí cuando vuelvas.</p>
          <div className="acciones">
            <button type="button" className="boton" onClick={() => { setPedida(null); alCambiar(pedida.sede) }}>Ir a {pedida.sede.nombre}</button>
            <button type="button" className="linea" onClick={() => setPedida(null)}>Quedarme</button>
          </div>
        </Dialogo>
      )}
    </>
  )
}
