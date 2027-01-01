import { useState } from 'react'
import { Link, useLocation, useNavigate, useParams, useSearchParams } from 'react-router'
import { api, datos } from '../../api/cliente'
import { ErrorApi, mensajeDe } from '../../api/errores'
import { cuantos } from '../../base/cantidad'
import { Cuadro } from '../../base/Cuadro'
import { Dialogo } from '../../base/Dialogo'
import { useTitulo } from '../../base/Mensaje'
import { Fallo } from '../../base/Piezas'
import { useCarga } from '../../base/useCarga'
import { useTrabajo } from '../../marco/trabajo'
import { nombreAlmacen, pedirAlmacenes, pedirAtributos, pedirCategorias, pedirLugares, pedirModelo, type Modelo } from './catalogo'
import { clave, todas } from './combinaciones'
import { Combinar, completa, elegidas, type Eleccion } from './Combinar'
import { Editar, PonerPrecio } from './Editar'
import { pedirTarjeta } from './existencias'
import { DejarDeVender, NoEsta, Precio } from './Ficha'
import { anotar, generar, olvidar, pendientes } from './generar'

export function FichaModelo() {
  const { id = '' } = useParams()
  return <Uno key={id} id={id} />
}

const combo = (m: Modelo, v: NonNullable<Modelo['variantes']>[number]) =>
  (m.atributos ?? []).map((a) => v.atributos?.find((x) => x.atributo === a.codigo)?.codigo ?? '')

async function pedirStock(m: Modelo, almacenId: string) {
  const r = await datos(api.GET('/api/v1/modelos-producto/{modeloId}/matriz-stock', { params: { path: { modeloId: m.id! }, query: { almacenId } } }))
  return new Map((r.matrices ?? []).flatMap((x) => x.filas ?? []).flatMap((f) => f.celdas ?? [])
    .filter((c) => c.productoId).map((c) => [c.productoId!, c.stock ?? 0]))
}

function Uno({ id }: { id: string }) {
  const { sede, puede } = useTrabajo()
  const ir = useNavigate()
  const nuevo = useSearchParams()[0].has('nuevo')
  const omitidas = (useLocation().state as { omitidas?: string } | null)?.omitidas
  const [ventana, setVentana] = useState<'' | 'editar' | 'precio' | 'vender' | 'agregar'>('')
  const [vuelta, setVuelta] = useState(0)
  const [elegido, setElegido] = useState('')
  const { datos: d, error, otra } = useCarga(`${id}|${vuelta}|${elegido}`, async () => {
    const modelo = await pedirModelo(id).catch((e: unknown) => {
      if (e instanceof ErrorApi && (e.estado === 404 || e.estado === 400)) return null
      throw e
    })
    if (!modelo) return { modelo }
    const una = modelo.variantes?.[0]
    const [almacenes, categorias, lugares, tarjeta] = await Promise.all([puede('ALMACENES:VER') ? pedirAlmacenes(sede.id) : [], pedirCategorias(),
      una ? pedirLugares(una.id!, sede.id) : null, pedirTarjeta(sede.id, modelo)])
    const almacenId = elegido || (almacenes.find((a) => a.tipo === 'TIENDA')?.id ?? lugares?.tiendaId ?? '')
    return { modelo, tarjeta, almacenes, almacenId, stock: una && almacenId ? await pedirStock(modelo, almacenId) : new Map<string, number>(),
      categoria: categorias.find((c) => c.id === modelo.categoriaId)?.nombre }
  })
  const m = d?.modelo
  useTitulo(m?.nombre ?? 'Producto')
  if (error) return <Fallo error={error} otra={() => void otra()} />
  if (!d) return <p role="status" className="tenue espera">Abriendo…</p>
  if (!m || !d.stock) return <NoEsta />
  const cerrar = () => { setVentana(''); setVuelta((n) => n + 1) }
  const variantes = m.variantes ?? []
  const ya = new Set(variantes.map((v) => clave(combo(m, v))))
  const faltan = pendientes(id).filter((c) => !ya.has(clave(c)))
  const editar = puede('INVENTARIO:EDITAR')
  const hay = d.tarjeta?.stockSede ?? 0
  return (
    <section className="hojas">
      <Link className="enlace" to="/inventario">Volver a Productos</Link>
      <h1 className="titular">{m.nombre}</h1>
      {faltan.length > 0 && editar
        ? <Terminar modelo={m} faltan={faltan} alTerminar={cerrar} />
        : nuevo && <p className="nota" role="status">Producto creado con {variantes.length === 1 ? 'una variante' : `${variantes.length} variantes`}.</p>}
      {omitidas && <p className="nota" role="alert">{omitidas}</p>}
      <div className="dos-hojas">
        <section className="panel vidrio formulario" aria-label="Producto">
          <Precio de={m} enSede={d.tarjeta} />
          {variantes.some((v) => v.precioPropio) && <p className="tenue">{variantes.filter((v) => v.precioPropio).map((v) => v.nombre).join(', ')}: con su propio precio.</p>}
          <dl className="cuenta">
            <div><dt>Código</dt><dd>{m.codigo}</dd></div>
            <div><dt>Categoría</dt><dd>{d.categoria ?? 'Sin categoría'}</dd></div>
          </dl>
          {m.descripcion && <p>{m.descripcion}</p>}
          {editar && (
            <div className="opciones juntas">
              <button type="button" onClick={() => setVentana('editar')}>Editar</button>
              {puede('INVENTARIO:PRECIOS') && <button type="button" onClick={() => setVentana('precio')}>{m.sinPrecio ? 'Poner precio' : 'Costo y precio'}</button>}
              {m.activo && <button type="button" onClick={() => setVentana('agregar')}>Agregar combinaciones</button>}
              <button type="button" onClick={() => setVentana('vender')}>{m.activo ? 'Dejar de vender' : 'Volver a vender'}</button>
            </div>
          )}
        </section>
        <section className="panel vidrio formulario" aria-label="Cuántos hay">
          <h2>Cuántos hay</h2>
          {d.almacenes.length > 1 && (
            <div className="opciones" role="group" aria-label="Almacenes">
              {d.almacenes.map((a) => <button key={a.id} type="button" aria-pressed={a.id === d.almacenId} onClick={() => setElegido(a.id!)}>{nombreAlmacen(a)}</button>)}
            </div>
          )}
          {variantes.length
            ? <><Cuadro variantes={variantes} celda={(v) => {
                const n = d.stock.get(v.id!) ?? 0
                const nombre = (v.atributos ?? []).map((a) => a.nombre).join(', ')
                return <button type="button" className={`talla${v.activo && n > 0 ? '' : ' agotada'}`} onClick={() => void ir(`/inventario/productos/${v.id}`)}
                  aria-label={`${nombre}: ${v.activo ? `hay ${cuantos(n)}` : 'ya no se vende'}`}>{v.activo ? cuantos(n) : '—'}</button>
              }} />
              <p className="tenue chico">Toca un número para ver sus fotos, sus movimientos y dónde está.</p></>
            : <p>Todavía no tiene combinaciones a la venta.</p>}
          {puede('INVENTARIO:INGRESAR') && m.activo && variantes.length > 0
            && <div className="opciones juntas"><Link to={`/inventario/ingresar?modelo=${id}${nuevo ? '&motivo=INVENTARIO_INICIAL' : ''}`}>Ingresar</Link></div>}
        </section>
      </div>
      {ventana === 'editar' && <Editar de={m} alGuardar={cerrar} alCerrar={() => setVentana('')} />}
      {ventana === 'precio' && <PonerPrecio de={m} alGuardar={cerrar} alCerrar={() => setVentana('')} />}
      {ventana === 'vender' && <DejarDeVender de={m} hay={hay} alGuardar={cerrar} alCerrar={() => setVentana('')} />}
      {ventana === 'agregar' && <AgregarCombinaciones modelo={m} ya={[...ya]} alGuardar={cerrar} alCerrar={() => setVentana('')} />}
    </section>
  )
}

/** Crea las que faltan y dice las que no se pudieron. Si se corta, quedan anotadas. */
function useCrear(modelo: Modelo, alTerminar: () => void) {
  const [error, setError] = useState('')
  const [ocupado, setOcupado] = useState(false)
  async function crear(combos: string[][]) {
    if (ocupado) return
    setOcupado(true)
    setError('')
    anotar(modelo.id!, combos)
    try {
      const omitidas = await generar(modelo.id!, (modelo.atributos ?? []).map((a) => a.codigo!), combos)
      olvidar(modelo.id!)
      if (omitidas) setError(omitidas)
      else alTerminar()
    } catch (e) {
      setError(mensajeDe(e))
    } finally {
      setOcupado(false)
    }
  }
  return { crear, error, ocupado }
}

function Terminar({ modelo, faltan, alTerminar }: { modelo: Modelo; faltan: string[][]; alTerminar: () => void }) {
  const { crear, error, ocupado } = useCrear(modelo, alTerminar)
  return (
    <div className="nota" role="alert">
      <p>La creación se cortó. {faltan.length === 1 ? 'Falta 1 combinación' : `Faltan ${faltan.length} combinaciones`}.</p>
      <p className="error">{error}</p>
      <button type="button" className="enlace" disabled={ocupado} onClick={() => void crear(faltan)}>{ocupado ? 'Creando…' : 'Terminar de crearlas'}</button>
    </div>
  )
}

function AgregarCombinaciones({ modelo, ya, alGuardar, alCerrar }: { modelo: Modelo; ya: string[]; alGuardar: () => void; alCerrar: () => void }) {
  const { datos: todos, error: sinDatos, otra } = useCarga('atributos', pedirAtributos)
  const [creados, setCreados] = useState<Awaited<ReturnType<typeof pedirAtributos>> | null>(null)
  const codigos = (modelo.atributos ?? []).map((a) => a.codigo!)
  const combos = (modelo.variantes ?? []).map((v) => combo(modelo, v))
  // Las que faltan hoy se quitaron a propósito: no se proponen otra vez.
  const [eleccion, setEleccion] = useState<Eleccion>(() => {
    const ejes = codigos.map((codigo, i) => ({ codigo, opciones: [...new Set(combos.map((c) => c[i]!))] }))
    return { ejes, quitadas: todas(ejes).map(clave).filter((c) => !ya.includes(c)) }
  })
  const { crear, error, ocupado } = useCrear(modelo, alGuardar)
  const nuevas = elegidas(eleccion).filter((c) => !ya.includes(clave(c)))
  return (
    <Dialogo titulo="Agregar combinaciones" alCerrar={alCerrar}>
      {sinDatos && <Fallo error={sinDatos} otra={() => void otra()} />}
      {todos && <Combinar fijos atributos={creados ?? todos} eleccion={eleccion} ya={ya} alCambiar={setEleccion} alCrear={setCreados} />}
      <p className="error" role="alert">{error}</p>
      <div className="acciones">
        <button type="button" className="boton" disabled={!nuevas.length || !completa(eleccion) || ocupado} onClick={() => void crear(nuevas)}>{ocupado ? 'Creando…' : 'Crear'}</button>
      </div>
    </Dialogo>
  )
}
