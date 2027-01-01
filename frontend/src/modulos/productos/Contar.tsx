import { useState } from 'react'
import { mensajeDe } from '../../api/errores'
import { cuantos } from '../../base/cantidad'
import { Fallo } from '../../base/Piezas'
import { useTrabajo } from '../../marco/trabajo'
import { pedirStock } from './catalogo'
import { comparada, diferencia, partes, ponerDato, revisar, revisarConteo, type Lista, type Renglon } from './mercaderia'
import { Elegir, Renglones, useConfirmaMucho } from './Renglones'
import { sinEnter, Taller, type EnTaller, type Movimiento } from './Taller'
import { useSitios } from './useSitios'

const MOTIVOS = [{ clave: 'CONTEO', nombre: 'No cuadraba al contar' }, { clave: 'DETERIORO', nombre: 'Había dañados o vencidos' }, { clave: 'OTRO', nombre: 'Otro' }]

/** Lo que se movió en el instante entre la última lectura y el registro: el conteo lo habría borrado. */
function movidos(m: Movimiento, l: Lista): Renglon[] {
  return l.renglones.filter((r) => {
    const x = m.lineas?.find((y) => y.productoId === r.productoId)
    return x?.cantidadSistema !== undefined && x.cantidadSistema !== r.sistema
  })
}

/** Lo que dice el sistema ahora en ese lugar. */
const leerStock = async (l: Lista, sedeId: string, desde: string) => new Map(await Promise.all(l.renglones.map(async (r) => [r.productoId,
  (await pedirStock(r.productoId, sedeId)).find((x) => x.clave === desde)?.cantidad ?? 0] as const)))

const otraVez = (nombres: readonly string[]) => `Hubo movimiento mientras contabas. Cuenta otra vez: ${nombres.join(', ')}.`

async function antesDeComprobar(l: Lista, sedeId: string) {
  const { lista, cambiaron } = revisarConteo(l, await leerStock(l, sedeId, l.desde))
  return cambiaron.length ? { lista, mensaje: otraVez(cambiaron) } : null
}

export const Contar = () => (
  <Taller tarea="contar" titulo="Contar" otraVez="Contar más" antesDeComprobar={antesDeComprobar}
    explica="Busca o lee cada producto y escribe cuántos ves. Después te diremos si cuadra."
    hecho={(m, l) => {
      const otra = movidos(m, l)
      return (
        <>
          <p>Listo. {l.renglones.length === 1 ? 'Contaste un producto' : `Contaste ${l.renglones.length} productos`} y el stock quedó como lo viste.</p>
          {otra.length > 0 && <p className="error">Justo al guardar hubo movimiento en {otra.map((r) => r.nombre).join(', ')}. Cuéntalo otra vez.</p>}
        </>
      )
    }}>
    {(t) => <Formulario {...t} />}
  </Taller>
)

function Formulario({ lista, cambiar, mandar, ocupado, error, ponerError, pausar }: EnTaller) {
  const { sede } = useTrabajo()
  const sitios = useSitios(lista.renglones.map((r) => r.productoId))
  const [leyendo, setLeyendo] = useState(false)
  const quieto = ocupado || leyendo
  const desde = lista.desde || (sitios.tiendaId ?? '')
  const escrita = lista.renglones.every((r) => r.cantidad !== null)
  const yaComparada = comparada(lista)
  const difieren = yaComparada ? lista.renglones.filter((r) => diferencia(r) !== 0) : []
  const motivo = lista.motivo && MOTIVOS.some((m) => m.clave === lista.motivo) ? lista.motivo : ''

  async function leerSistema(): Promise<Map<string, number> | null> {
    setLeyendo(true)
    ponerError('')
    try {
      return await pausar(() => leerStock(lista, sede.id, desde))
    } catch (e) {
      ponerError(mensajeDe(e))
      return null
    } finally {
      setLeyendo(false)
    }
  }
  async function comparar() {
    const hay = await leerSistema()
    if (!hay) return
    cambiar((l) => ({ ...l, desde, motivo: '', renglones: l.renglones.map((r) => ({ ...r, sistema: hay.get(r.productoId) ?? 0 })) }))
  }
  async function guardar() {
    const hay = await leerSistema()
    if (!hay) return
    const { lista: nueva, cambiaron } = revisar(lista, hay)
    if (cambiaron.length) {
      cambiar(() => nueva)
      ponerError(otraVez(cambiaron))
      return
    }
    mandar({ ...partes(desde), motivo: motivo || 'CONTEO',
      conteos: lista.renglones.map((r) => ({ productoId: r.productoId, cantidadContada: r.cantidad! })) })
  }
  const { registrar, dialogo } = useConfirmaMucho(lista, () => void guardar())
  const estantes = sitios.opciones.filter((o) => desde && !desde.includes('/') && o.clave.startsWith(`${desde}/`))
  return (
    <form className="formulario" onKeyDown={sinEnter} onSubmit={(e) => {
      e.preventDefault()
      if (quieto || !desde || !escrita) return
      if (!yaComparada) void comparar()
      else if (!difieren.length || motivo) registrar()
    }}>
      <Elegir etiqueta="¿Dónde estás contando?" valor={desde} opciones={sitios.opciones} bloqueado={quieto} alElegir={(c) => cambiar((l) => ponerDato(l, { desde: c }))} />
      {estantes.length > 0 && <p className="nota">Lo que está en {estantes.map((e) => e.nombre).join(' y ')} se cuenta aparte. No lo sumes aquí.</p>}
      {sitios.error && <Fallo error={sitios.error} otra={sitios.otra} />}
      <Renglones lista={lista} cambiar={cambiar} ocupado={quieto} conCero extra={(r) => {
        if (!yaComparada) return null
        const d = diferencia(r)
        return <small className={d ? 'poco' : 'tenue'}>{d ? `${d < 0 ? 'Faltan' : 'Sobran'} ${cuantos(Math.abs(d))}. El sistema dice ${cuantos(r.sistema)}` : 'Cuadra'}</small>
      }} />
      {difieren.length > 0 && <Elegir etiqueta="¿Por qué no cuadra?" valor={motivo} opciones={MOTIVOS} bloqueado={quieto} alElegir={(c) => cambiar((l) => ponerDato(l, { motivo: c }))} />}
      <p className="error" role="alert">{error}</p>
      <button type="submit" className="boton" disabled={quieto || !desde || !escrita || (difieren.length > 0 && !motivo)}>
        {ocupado ? 'Registrando…' : leyendo ? 'Comparando…' : yaComparada ? 'Guardar el conteo' : 'Comparar'}</button>
      {dialogo}
    </form>
  )
}
