import { useState } from 'react'
import { api, datos } from '../../api/cliente'
import { ErrorApi, mensajeDe } from '../../api/errores'
import { cuantos } from '../../base/cantidad'
import { Dialogo } from '../../base/Dialogo'
import { Fallo } from '../../base/Piezas'
import { useCarga } from '../../base/useCarga'
import { useTrabajo } from '../../marco/trabajo'
import { pedirAlmacenes } from './catalogo'
import { quePaso, seRevierte } from './movimientos'

const DIAS = 90
const dia = new Intl.DateTimeFormat('es-PE', { day: 'numeric', month: 'short', timeZone: 'UTC' })
const signo = (n = 0) => `${n > 0 ? '+' : ''}${cuantos(n)}`

export function Movimientos({ productoId, vuelta, alCambiar }: { productoId: string; vuelta: number; alCambiar: () => void }) {
  const { sesion, sede, puede } = useTrabajo()
  const ver = puede('ALMACENES:VER')
  const [cuantas, setCuantas] = useState(10)
  const [abierto, setAbierto] = useState('')
  const { datos: lineas, error, otra } = useCarga(`${productoId}|${vuelta}`, async () => {
    const desde = new Date(Date.now() - DIAS * 86_400_000).toISOString().slice(0, 10)
    const [kardex, almacenes] = await Promise.all([
      datos(api.GET('/api/v1/inventario/productos/{productoId}/kardex', { params: { path: { productoId }, query: { desde } } })),
      ver ? pedirAlmacenes(sede.id) : null,
    ])
    const deSede = almacenes && new Set(almacenes.map((a) => a.id))
    return kardex.filter((k) => !deSede || deSede.has(k.almacenId)).sort((a, b) => (b.id ?? 0) - (a.id ?? 0))
  })
  if (error) return <Fallo error={error} otra={() => void otra()} />
  if (!lineas) return <p role="status" className="tenue">Buscando movimientos…</p>
  if (!lineas.length) return <p className="tenue">Sin movimientos en los últimos {DIAS} días.</p>
  return (
    <>
      <ul className="filas quietas">
        {lineas.slice(0, cuantas).map((k) => (
          <li key={k.id}>
            <span>{quePaso(k.tipo, k.motivo, k.cantidad)}
              <small className="tenue">{k.fecha && dia.format(new Date(k.fecha))}
                {k.usuarioId && (k.usuarioId === sesion.personaId ? ', tú' : ', otra persona')}{k.documentoRef && `, ${k.documentoRef}`}</small>
            </span>
            <span className="monto"><b>{signo(k.cantidad)}</b><small className="tenue">quedó en {cuantos(k.saldo)}</small></span>
            {puede('INVENTARIO:REVERTIR') && seRevierte(k.tipo, k.motivo)
              && <button type="button" className="enlace" aria-label={`Revertir: ${quePaso(k.tipo, k.motivo, k.cantidad)}, ${signo(k.cantidad)}`} onClick={() => setAbierto(k.movimientoId!)}>Revertir</button>}
          </li>
        ))}
      </ul>
      {lineas.length > cuantas && <button type="button" className="linea ver-mas" onClick={() => setCuantas(cuantas + 20)}>Ver más</button>}
      {abierto && <Revertir id={abierto} alCerrar={() => setAbierto('')} alRevertir={() => { setAbierto(''); alCambiar() }} />}
    </>
  )
}

/** Un movimiento puede tener varios productos, y se revierte completo: se muestran todos antes de confirmar. */
function Revertir({ id, alCerrar, alRevertir }: { id: string; alCerrar: () => void; alRevertir: () => void }) {
  const params = { path: { id } }
  const { datos: m, error: sinDatos, otra } = useCarga(id, () => datos(api.GET('/api/v1/inventario/movimientos/{id}', { params })))
  const [error, setError] = useState('')
  const [ocupado, setOcupado] = useState(false)
  async function revertir() {
    setOcupado(true)
    setError('')
    try {
      await datos(api.POST('/api/v1/inventario/movimientos/{id}/reversion', { params, body: {} }))
      alRevertir()
    } catch (e) {
      // Solo se revierte una vez: al leerlo de nuevo se ve si el corte llegó a registrarse.
      if (!(e instanceof ErrorApi) || e.estado < 400 || e.estado >= 500 || e.estado === 409) await otra()
      setError(mensajeDe(e))
      setOcupado(false)
    }
  }
  return (
    <Dialogo titulo="Revertir movimiento" alCerrar={alCerrar}>
      {sinDatos && <Fallo error={sinDatos} otra={() => void otra()} />}
      {m && !m.revertido && (
        <>
          <p>{(m.lineas ?? []).length > 1 ? 'Se registró junto y se revierte todo:' : 'El stock vuelve a como estaba antes de:'}</p>
          <ul className="lineas">{(m.lineas ?? []).map((l, i) => <li key={i}><b>{l.productoCodigo}</b><span>{signo(l.cantidad)}</span></li>)}</ul>
          <p className="error" role="alert">{error}</p>
          <div className="acciones">
            <button type="button" className="boton" disabled={ocupado} onClick={() => void revertir()}>{ocupado ? 'Revirtiendo…' : 'Revertir'}</button>
            <button type="button" className="linea" onClick={alCerrar}>Cancelar</button>
          </div>
        </>
      )}
      {m?.revertido && (
        <><p>Este movimiento ya está revertido.</p>
          <div className="acciones"><button type="button" className="boton" onClick={alRevertir}>Entendido</button></div></>
      )}
    </Dialogo>
  )
}
