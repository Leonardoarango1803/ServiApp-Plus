import { useId, useState, type FormEvent } from 'react'
import { api, datos } from '../../api/cliente'
import { mensajeDe } from '../../api/errores'
import { Dialogo } from '../../base/Dialogo'
import { Fallo } from '../../base/Piezas'
import { useCarga } from '../../base/useCarga'
import { useDemora } from '../../base/useDemora'
import { useTrabajo } from '../../marco/trabajo'
import { pedirLista } from '../caja/caja'
import type { ClienteElegido, EmpleadoElegido } from './venta'

const A_LA_VEZ = 20

export function Clientes({ elegido, empleadoId, alElegir, alEquipo, alCerrar }: {
  empleadoId?: string; alEquipo: (e: EmpleadoElegido) => void
  elegido: ClienteElegido | null; alElegir: (c: ClienteElegido | null) => void; alCerrar: () => void
}) {
  const { puede, sede } = useTrabajo()
  const [delEquipo, setDelEquipo] = useState(!!empleadoId)
  const { datos: equipo } = useCarga(sede.id, () => datos(api.GET('/api/v1/ventas/equipo', { params: { query: { sedeId: sede.id } } })))
  const [q, setQ] = useState('')
  const [nuevo, setNuevo] = useState(false)
  const buscado = useDemora(q.trim(), 300)
  const { datos: lista, error, otra } = useCarga(buscado, () =>
    datos(api.GET('/api/v1/clientes', { params: { query: buscado ? { q: buscado } : {} } })))
  if (nuevo) return <Nuevo escrito={q.trim()} alElegir={alElegir} alCerrar={alCerrar} />
  const activos = (lista ?? []).filter((c) => c.activo)
  return (
    <Dialogo titulo="¿Quién compra?" alCerrar={alCerrar}>
      {!!equipo?.personas?.length && (
        <div className="opciones juntas" role="group" aria-label="Tipo de comprador">
          <button type="button" aria-pressed={!delEquipo} onClick={() => setDelEquipo(false)}>Clientes</button>
          <button type="button" aria-pressed={delEquipo} onClick={() => setDelEquipo(true)}>Equipo</button>
        </div>
      )}
      {delEquipo && (equipo?.personas ?? []).length > 0 ? (
        <ul className="filas" aria-label="Equipo">
          {empleadoId && <li><button type="button" onClick={() => alElegir(null)}><b>Clientes varios</b></button></li>}
          {equipo!.personas!.map((p) => (
            <li key={p.id}><button type="button" aria-pressed={p.id === empleadoId}
              onClick={() => alEquipo({ id: p.id!, nombre: p.nombre ?? '', soyYo: p.soyYo ?? false, descuento: equipo!.descuento ?? 0, aplica: true })}>
              <b>{p.nombre}{p.soyYo && ', tú'}</b></button></li>
          ))}
        </ul>
      ) : (<>
      <div className="campo">
        <label htmlFor="buscar-cliente">Nombre o documento</label>
        <input id="buscar-cliente" type="search" autoComplete="off" value={q} onChange={(e) => setQ(e.target.value)} />
      </div>
      {error && <Fallo error={error} otra={() => void otra()} />}
      <ul className="filas" aria-label="Clientes">
        {(elegido || empleadoId) && <li><button type="button" onClick={() => alElegir(null)}><b>Clientes varios</b></button></li>}
        {activos.slice(0, A_LA_VEZ).map((c) => (
          <li key={c.id}>
            <button type="button" aria-pressed={c.id === elegido?.id} onClick={() => alElegir({ id: c.id!, nombre: c.nombre ?? '' })}>
              <span><b>{c.nombre}</b><small className="tenue">{c.tipoDocumento} {c.numeroDocumento}</small></span>
            </button>
          </li>
        ))}
      </ul>
      {lista && !activos.length && <p className="tenue" role="status">{buscado ? 'No hay nadie con ese nombre o documento.' : 'Todavía no hay clientes registrados.'}</p>}
      {activos.length > A_LA_VEZ && <p className="tenue chico">Hay más. Escribe parte del nombre o del documento.</p>}
      {puede('VENTAS:CLIENTES') && (
        <div className="acciones"><button type="button" className="linea" onClick={() => setNuevo(true)}>Registrar cliente nuevo</button></div>
      )}
      </>)}
    </Dialogo>
  )
}

function Nuevo({ escrito, alElegir, alCerrar }: {
  escrito: string; alElegir: (c: ClienteElegido) => void; alCerrar: () => void
}) {
  const id = useId()
  const esNumero = /^\d+$/.test(escrito)
  const [d, setD] = useState({ tipo: esNumero && escrito.length === 11 ? 'RUC' : 'DNI',
    numero: esNumero ? escrito : '', nombre: esNumero ? '' : escrito, telefono: '' })
  const [error, setError] = useState('')
  const [ocupado, setOcupado] = useState(false)
  const { datos: tipos, error: sinTipos, otra } = useCarga('documentos', () => pedirLista('TIPO_DOCUMENTO'))
  async function guardar(e: FormEvent) {
    e.preventDefault()
    setOcupado(true)
    setError('')
    try {
      const c = await datos(api.POST('/api/v1/clientes', { body: { tipoDocumento: d.tipo, numeroDocumento: d.numero.trim(),
        nombre: d.nombre.trim(), ...(d.telefono.trim() ? { telefono: d.telefono.trim() } : {}) } }))
      alElegir({ id: c.id!, nombre: c.nombre ?? '' })
    } catch (x) {
      setError(mensajeDe(x))
      setOcupado(false)
    }
  }
  const campo = (clave: 'numero' | 'nombre' | 'telefono', etiqueta: string, requerido = true) => (
    <div className="campo">
      <label htmlFor={`${id}${clave}`}>{etiqueta}</label>
      <input id={`${id}${clave}`} autoComplete="off" required={requerido} value={d[clave]}
        inputMode={clave === 'nombre' ? 'text' : 'numeric'} onChange={(e) => setD({ ...d, [clave]: e.target.value })} />
    </div>
  )
  return (
    <Dialogo titulo="Cliente nuevo" alCerrar={alCerrar}>
      {sinTipos && <Fallo error={sinTipos} otra={() => void otra()} />}
      <form className="formulario" onSubmit={(e) => void guardar(e)}>
        <div className="campo">
          <label htmlFor={`${id}t`}>Documento</label>
          <select id={`${id}t`} value={d.tipo} onChange={(e) => setD({ ...d, tipo: e.target.value })}>
            {(tipos ?? []).map((t) => <option key={t.codigo} value={t.codigo}>{t.nombre}</option>)}
          </select>
        </div>
        {campo('numero', 'Número')}
        {campo('nombre', 'Nombre o razón social')}
        {campo('telefono', 'Teléfono (opcional)', false)}
        <p className="error" role="alert">{error}</p>
        <button className="boton" disabled={ocupado || !tipos}>{ocupado ? 'Guardando…' : 'Guardar y elegir'}</button>
      </form>
    </Dialogo>
  )
}
