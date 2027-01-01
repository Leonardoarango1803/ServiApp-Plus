import { useState } from 'react'
import { Link, useParams, useSearchParams } from 'react-router'
import { ErrorApi, mensajeDe } from '../../api/errores'
import { cuantos } from '../../base/cantidad'
import { Dialogo } from '../../base/Dialogo'
import { aCentimos, texto } from '../../base/dinero'
import { Mensaje, useTitulo } from '../../base/Mensaje'
import { Fallo } from '../../base/Piezas'
import { useCarga } from '../../base/useCarga'
import { useTrabajo } from '../../marco/trabajo'
import { nombrar, pedirAlmacenes, pedirCategorias, pedirLugares, pedirModelo, pedirProducto, type Modelo, type Producto } from './catalogo'
import { Editar, PonerPrecio } from './Editar'
import { Fotos } from './Fotos'
import { vender, venderModelo } from './guardar'
import { Movimientos } from './Movimientos'

export const NoEsta = () => (
  <Mensaje titulo="Este producto no existe" accion={<Link className="boton" to="/inventario">Ver productos</Link>}>Puede ser de otra empresa o una dirección mal escrita.</Mensaje>
)

export function Ficha() {
  const { id = '' } = useParams()
  return <Una key={id} id={id} />
}

function Una({ id }: { id: string }) {
  const { sede, puede } = useTrabajo()
  const nuevo = useSearchParams()[0].has('nuevo')
  const [ventana, setVentana] = useState<'' | 'editar' | 'precio' | 'vender'>('')
  const [vuelta, setVuelta] = useState(0)
  const { datos: d, error, otra } = useCarga(`${id}|${vuelta}`, async () => {
    const producto = await pedirProducto(id).catch((e: unknown) => {
      if (e instanceof ErrorApi && (e.estado === 404 || e.estado === 400)) return null
      throw e
    })
    if (!producto) return { producto }
    const [sitio, categorias, modelo, almacenes] = await Promise.all([pedirLugares(id, sede.id), pedirCategorias(),
      producto.modeloId ? pedirModelo(producto.modeloId) : null, puede('ALMACENES:VER') ? pedirAlmacenes(sede.id) : []])
    const lugares = { ...sitio, lugares: nombrar(sitio.lugares, almacenes) }
    return { producto, lugares, categoria: categorias.find((c) => c.id === producto.categoriaId)?.nombre, modelo }
  })
  const p = d?.producto
  useTitulo(p?.nombre ?? 'Producto')
  if (error) return <Fallo error={error} otra={() => void otra()} />
  if (!d) return <p role="status" className="tenue espera">Abriendo…</p>
  if (!p || !d.lugares) return <NoEsta />
  const cerrar = () => { setVentana(''); setVuelta((n) => n + 1) }
  const editar = puede('INVENTARIO:EDITAR')
  const hay = d.lugares.lugares.reduce((s, l) => s + l.cantidad, 0)
  const enTienda = d.lugares.lugares.filter((l) => l.tienda && !l.estante).reduce((s, l) => s + l.cantidad, 0)
  const enEstante = d.lugares.lugares.filter((l) => l.tienda && l.estante && l.cantidad > 0)
  const fuera = d.lugares.lugares.some((l) => l.clave !== d.lugares.tiendaId && l.cantidad > 0)
  return (
    <section className="hojas">
      <Link className="enlace" to={d.modelo ? `/inventario/modelos/${d.modelo.id}` : '/inventario'}>Volver a {d.modelo?.nombre ?? 'Productos'}</Link>
      <h1 className="titular">{p.nombre}</h1>
      {nuevo && <p className="nota" role="status">Producto creado.{puede('INVENTARIO:INGRESAR') && ' Si ya lo tienes, ingrésalo para que se pueda vender.'}</p>}
      <div className="dos-hojas">
        <div className="hojas">
          <section className="panel vidrio formulario" aria-label="Producto">
            <Fotos productoId={id} nombre={p.nombre ?? ''} editar={editar} />
            <Precio de={p} />
            <dl className="cuenta">
              <div><dt>Código</dt><dd>{p.codigo}</dd></div>
              {(p.codigosBarras ?? []).map((c) => <div key={c}><dt>Código de barras</dt><dd>{c}</dd></div>)}
              <div><dt>Categoría</dt><dd>{d.categoria ?? 'Sin categoría'}</dd></div>
              {!!p.stockMinimo && <div><dt>Avisar si quedan menos de</dt><dd>{cuantos(p.stockMinimo)}</dd></div>}
            </dl>
            {p.descripcion && <p>{p.descripcion}</p>}
            {editar && (
              <div className="opciones juntas">
                <button type="button" onClick={() => setVentana('editar')}>Editar</button>
                {puede('INVENTARIO:PRECIOS') && <button type="button" onClick={() => setVentana('precio')}>{p.sinPrecio ? 'Poner precio' : 'Costo y precio'}</button>}
                <button type="button" onClick={() => setVentana('vender')}>{p.activo ? 'Dejar de vender' : 'Volver a vender'}</button>
              </div>
            )}
          </section>
        </div>
        <div className="hojas">
          <section className="panel vidrio formulario" aria-label="Dónde está">
            <h2>Dónde está</h2>
            {d.lugares.lugares.length
              ? <ul className="filas quietas">{d.lugares.lugares.map((l) => <li key={l.clave}><span>{l.nombre}</span><b className="monto">{cuantos(l.cantidad)}</b></li>)}</ul>
              : <p>No hay en {sede.nombre}.</p>}
            {enTienda <= 0 && hay > 0 && <p className="poco">No hay en la tienda para vender.</p>}
            {enEstante.length > 0 && <p className="nota">Lo que está en {enEstante.map((l) => l.nombre.replace('Tienda, ', '')).join(' y ')} no se puede vender desde ahí. Pásalo a la tienda.</p>}
            {d.lugares.otrasSedes.length > 0 && <p className="tenue">En otras sedes: {d.lugares.otrasSedes.map((s) => `${cuantos(s.cantidad)} en ${s.sede}`).join(', ')}.</p>}
            {d.lugares.enCamino.length > 0 && <p className="tenue">En camino: {d.lugares.enCamino.map((t) => `${cuantos(t.cantidad)} a ${t.sedeDestino}`).join(', ')}.</p>}
            <div className="opciones juntas">
              {puede('INVENTARIO:INGRESAR') && p.activo && <Link to={`/inventario/ingresar?producto=${id}${nuevo ? '&motivo=INVENTARIO_INICIAL' : ''}`}>Ingresar</Link>}
              {puede('INVENTARIO:TRANSFERIR') && fuera && <Link to={`/inventario/pasar?producto=${id}`}>Pasar a la tienda</Link>}
              {puede('INVENTARIO:AJUSTAR') && <Link to={`/inventario/contar?producto=${id}`}>Contar</Link>}
            </div>
          </section>
          <section className="panel vidrio formulario" aria-label="Movimientos">
            <h2>{puede('ALMACENES:VER') ? 'Movimientos' : 'Movimientos en tus sedes'}</h2>
            <Movimientos productoId={id} vuelta={vuelta} alCambiar={() => setVuelta((n) => n + 1)} />
          </section>
        </div>
      </div>
      {ventana === 'editar' && <Editar de={p} alGuardar={cerrar} alCerrar={() => setVentana('')} />}
      {ventana === 'precio' && <PonerPrecio de={p} alGuardar={cerrar} alCerrar={() => setVentana('')} />}
      {ventana === 'vender' && <DejarDeVender de={p} hay={hay} alGuardar={cerrar} alCerrar={() => setVentana('')} />}
    </section>
  )
}

export function Precio({ de }: { de: Producto | Modelo }) {
  if (!de.activo) return <p className="poco">Ya no se vende.</p>
  if (de.sinPrecio) return <p className="poco">Espera precio: todavía no se vende.</p>
  const precio = aCentimos(de.precio ?? 0)
  const costo = de.costo ? aCentimos(de.costo) : null
  return (
    <div><p className="grande">{texto(precio)}</p>
      {costo !== null && <p className={precio < costo ? 'poco' : 'tenue'}>Cuesta {texto(costo)}. {precio < costo ? `Pierdes ${texto(costo - precio)}` : `Ganas ${texto(precio - costo)}`} en cada uno.</p>}</div>
  )
}

export function DejarDeVender({ de, hay, alGuardar, alCerrar }: { de: Producto | Modelo; hay: number; alGuardar: () => void; alCerrar: () => void }) {
  const [error, setError] = useState('')
  const [ocupado, setOcupado] = useState(false)
  async function guardar() {
    setOcupado(true)
    setError('')
    try {
      await ('cantidadVariantes' in de ? venderModelo(de as Modelo, !de.activo) : vender(de, !de.activo))
      alGuardar()
    } catch (e) {
      setError(mensajeDe(e))
      setOcupado(false)
    }
  }
  return (
    <Dialogo titulo={de.activo ? 'Dejar de vender' : 'Volver a vender'} alCerrar={alCerrar}>
      <p>{de.activo ? `${de.nombre} ya no aparecerá al vender. Su historia se conserva.` : `${de.nombre} volverá a aparecer al vender.`}</p>
      {de.activo && hay > 0 && <p className="nota">Todavía quedan {cuantos(hay)} en esta sede.</p>}
      <p className="error" role="alert">{error}</p>
      <div className="acciones">
        <button type="button" className="boton" disabled={ocupado} onClick={() => void guardar()}>{de.activo ? 'Dejar de vender' : 'Volver a vender'}</button>
        <button type="button" className="linea" onClick={alCerrar}>Cancelar</button>
      </div>
    </Dialogo>
  )
}
