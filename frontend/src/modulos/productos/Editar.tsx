import { useRef, useState, type FormEvent } from 'react'
import { api, datos } from '../../api/cliente'
import { mensajeDe } from '../../api/errores'
import { Dialogo } from '../../base/Dialogo'
import { CampoMonto, Fallo } from '../../base/Piezas'
import { aCentimos, aSoles, leerMonto } from '../../base/dinero'
import { useCarga } from '../../base/useCarga'
import { pedirCategorias, pedirUnidades, type Categoria, type Modelo, type Producto } from './catalogo'
import { Barras, Campo, conSuelto, ElegirCategoria, Unidad } from './Datos'
import { Cambiada, comprobar, guardarModelo, guardarProducto } from './guardar'
import { leer } from './Renglones'

/** Guardar una vez a la vez, y decir qué pasó. Si otra persona cambió la ficha, se empieza de nuevo con la suya. */
function useGuardar<T>(alGuardar: () => void, alCambiada: (ahora: T, aviso: string) => void) {
  const enCurso = useRef(false)
  const [ocupado, setOcupado] = useState(false)
  const [error, setError] = useState('')
  async function guardar(hacer: () => Promise<unknown>) {
    if (enCurso.current) return
    enCurso.current = true
    setOcupado(true)
    setError('')
    try {
      await hacer()
      alGuardar()
    } catch (e) {
      if (e instanceof Cambiada) alCambiada(e.ahora as T, e.message)
      else setError(mensajeDe(e))
    } finally {
      enCurso.current = false
      setOcupado(false)
    }
  }
  return { guardar, ocupado, error }
}

interface Comun { alGuardar: () => void; alCerrar: () => void }

/** Se vuelve a montar cuando otra persona cambió la ficha, con sus datos a la vista. */
function conRevision<T extends Producto | Modelo>(Formulario: (x: Comun & { de: T; aviso: string; alCambiada: (ahora: T, aviso: string) => void }) => React.ReactNode, titulo: string) {
  return function Ventana({ de, ...comun }: Comun & { de: T }) {
    const [abierta, setAbierta] = useState({ de, aviso: '', vez: 0 })
    return (
      <Dialogo titulo={titulo} alCerrar={comun.alCerrar}>
        <Formulario key={abierta.vez} {...comun} de={abierta.de} aviso={abierta.aviso}
          alCambiada={(ahora, aviso) => setAbierta((a) => ({ de: ahora, aviso, vez: a.vez + 1 }))} />
      </Dialogo>
    )
  }
}

const esModelo = (x: Producto | Modelo): x is Modelo => 'cantidadVariantes' in x

function Ficha({ de, aviso, alGuardar, alCambiada }: Comun & { de: Producto | Modelo; aviso: string; alCambiada: (ahora: Producto | Modelo, aviso: string) => void }) {
  const producto = esModelo(de) ? null : de
  const variante = !!producto?.modeloId
  const { datos: d, error: sinDatos, otra } = useCarga('editar', async () => {
    const [categorias, unidades] = await Promise.all([pedirCategorias(), pedirUnidades()])
    return { categorias, ...unidades }
  })
  const [creadas, setCreadas] = useState<Categoria[]>([])
  const [nombre, setNombre] = useState(de.nombre ?? '')
  const [descripcion, setDescripcion] = useState(de.descripcion ?? '')
  const [categoriaId, setCategoriaId] = useState(de.categoriaId ?? '')
  const [unidad, setUnidad] = useState(de.unidad ?? '')
  const [minimo, setMinimo] = useState(producto?.stockMinimo ? String(producto.stockMinimo) : '')
  const [barras, setBarras] = useState<string[]>(producto?.codigosBarras ?? [])
  const [suelto, setSuelto] = useState('')
  const { guardar, ocupado, error } = useGuardar(alGuardar, alCambiada)
  if (sinDatos) return <Fallo error={sinDatos} otra={() => void otra()} />
  if (!d) return <p role="status" className="tenue">Abriendo…</p>
  const suMinimo = minimo.trim() ? leer(minimo, d.medidas.has(unidad), true) : 0
  const bien = !!nombre.trim() && suMinimo !== null

  function enviar(e: FormEvent) {
    e.preventDefault()
    if (!bien) return
    const comunes = variante ? {} : { nombre: nombre.trim(), descripcion: descripcion.trim() || undefined, categoriaId: categoriaId || undefined, unidad }
    void guardar(() => (esModelo(de) ? guardarModelo(de, comunes)
      : guardarProducto(de, { ...comunes, stockMinimo: suMinimo!, codigosBarras: conSuelto(barras, suelto) })))
  }
  return (
    <form className="formulario" onSubmit={enviar}>
      {aviso && <p className="nota" role="alert">{aviso}</p>}
      {variante ? <p className="tenue">El nombre, la categoría y la descripción se cambian en el producto completo.</p> : (
        <>
          <Campo etiqueta="Nombre" valor={nombre} alCambiar={setNombre} maximo={esModelo(de) ? 160 : 200} obligatorio />
          <Unidad valor={unidad} unidades={d.unidades} alCambiar={setUnidad} />
          <ElegirCategoria valor={categoriaId} todas={[...d.categorias, ...creadas]} alCambiar={setCategoriaId} alCrear={(c) => setCreadas((x) => [...x, c])} />
          <Campo etiqueta="Descripción" valor={descripcion} alCambiar={setDescripcion} maximo={1000} />
        </>
      )}
      {producto && (
        <>
          <Campo etiqueta="Avisar si quedan menos de" valor={minimo} alCambiar={setMinimo} numero />
          <Barras codigos={barras} suelto={suelto} alEscribir={setSuelto} alCambiar={setBarras} />
        </>
      )}
      <p className="error" role="alert">{error}</p>
      <button type="submit" className="boton" disabled={!bien || ocupado}>{ocupado ? 'Guardando…' : 'Guardar'}</button>
    </form>
  )
}
export const Editar = conRevision<Producto | Modelo>(Ficha, 'Editar producto')

function Precio({ de, aviso, alGuardar, alCambiada }: Comun & { de: Producto | Modelo; aviso: string; alCambiada: (ahora: Producto | Modelo, aviso: string) => void }) {
  const escrito = (n?: number) => (n === undefined ? '' : aSoles(aCentimos(n)).toFixed(2))
  // Un costo 0 significa que todavía no se sabe.
  const [costo, setCosto] = useState(de.costo ? escrito(de.costo) : '')
  const [precio, setPrecio] = useState(escrito(de.precio))
  const { guardar, ocupado, error } = useGuardar(alGuardar, alCambiada)
  const variante = !esModelo(de) && de.modeloId ? de : null
  const propias = esModelo(de) ? (de.variantes ?? []).filter((v) => v.precioPropio) : []
  const monto = (t: string) => (t.trim() ? leerMonto(t) : undefined)
  const [suCosto, suPrecio] = [monto(costo), monto(precio)]
  // Un costo de más de dos decimales viene de un promedio: si no se toca, no se envía redondeado.
  const cambio = {
    ...(suCosto != null && costo !== (de.costo ? escrito(de.costo) : '') ? { costo: aSoles(suCosto) } : {}),
    ...(suPrecio != null && precio !== escrito(de.precio) ? { precio: aSoles(suPrecio) } : {}),
  }
  const bien = suCosto !== null && suPrecio !== null && Object.keys(cambio).length > 0
  const ruta = { params: { path: { modeloId: variante?.modeloId ?? '', varianteId: de.id! } } }

  function enviar(e: FormEvent) {
    e.preventDefault()
    if (!bien) return
    void guardar(async () => {
      if (esModelo(de)) return guardarModelo(de, cambio)
      if (!variante) return guardarProducto(de, cambio)
      if ('costo' in cambio) await guardarProducto(de, { costo: cambio.costo })
      else await comprobar(de)
      if ('precio' in cambio) await datos(api.PUT('/api/v1/modelos-producto/{modeloId}/variantes/{varianteId}/precio-propio', { ...ruta, body: { precio: cambio.precio! } }))
    })
  }
  return (
    <form className="formulario" onSubmit={enviar}>
      {aviso && <p className="nota" role="alert">{aviso}</p>}
      <p>{de.nombre}</p>
      <CampoMonto etiqueta="Costo" valor={costo} alCambiar={setCosto} error={suCosto === null ? 'Escribe un monto.' : undefined}
        ayuda={esModelo(de) ? 'Se pone en las tallas y colores que todavía no tienen costo.' : undefined} />
      <CampoMonto etiqueta="Precio de venta" valor={precio} alCambiar={setPrecio} enfocar error={suPrecio === null ? 'Escribe un monto.' : undefined}
        ayuda={suCosto != null && suPrecio != null && suPrecio < suCosto ? <span className="poco">Es menos de lo que cuesta.</span>
          : variante ? 'Solo para esta talla y color.' : undefined} />
      {propias.length > 0 && <p className="nota">{propias.length === 1 ? `${propias[0]!.nombre} tiene su propio precio y no cambia.` : `${propias.length} tienen su propio precio y no cambian.`}</p>}
      <p className="error" role="alert">{error}</p>
      <button type="submit" className="boton" disabled={!bien || ocupado}>{ocupado ? 'Guardando…' : 'Guardar'}</button>
      {variante?.precioPropio && (
        <button type="button" className="linea" disabled={ocupado} onClick={() => void guardar(async () => {
          await comprobar(variante)
          await datos(api.DELETE('/api/v1/modelos-producto/{modeloId}/variantes/{varianteId}/precio-propio', ruta))
        })}>Usar el precio de todos</button>
      )}
    </form>
  )
}
export const PonerPrecio = conRevision<Producto | Modelo>(Precio, 'Costo y precio')
