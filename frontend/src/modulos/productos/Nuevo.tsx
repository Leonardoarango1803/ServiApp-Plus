import { useRef, useState, type FormEvent } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router'
import { api, datos } from '../../api/cliente'
import { ErrorApi, mensajeDe } from '../../api/errores'
import { useTitulo } from '../../base/Mensaje'
import { CampoMonto, Fallo } from '../../base/Piezas'
import { aSoles, leerMonto } from '../../base/dinero'
import { useCarga } from '../../base/useCarga'
import { useTrabajo } from '../../marco/trabajo'
import { buscarCodigo, pedirAtributos, pedirCategorias, pedirUnidades, type Atributo, type Categoria } from './catalogo'
import { sugerirCodigo } from './combinaciones'
import { Combinar, completa, elegidas, type Eleccion } from './Combinar'
import { Barras, Campo, conSuelto, ElegirCategoria, Unidad } from './Datos'
import { anotar, generar, olvidar } from './generar'
import { leer } from './Renglones'

/** El envío pudo llegar o no: se cortó, o falló el sistema. */
const enDuda = (e: unknown) => !(e instanceof ErrorApi) || e.estado < 400 || e.estado >= 500

export function Nuevo() {
  useTitulo('Producto nuevo')
  const { datos: d, error, otra } = useCarga('nuevo', async () => {
    const [categorias, { unidades, medidas }, atributos] = await Promise.all([pedirCategorias(), pedirUnidades(), pedirAtributos()])
    return { categorias, unidades, medidas, atributos }
  })
  if (error) return <Fallo error={error} otra={() => void otra()} />
  if (!d) return <p role="status" className="tenue espera">Abriendo…</p>
  return <Formulario {...d} />
}

type Base = Awaited<ReturnType<typeof pedirUnidades>> & { categorias: Categoria[]; atributos: Atributo[] }

function Formulario(d: Base) {
  const { puede } = useTrabajo()
  const conPrecio = puede('INVENTARIO:PRECIOS')
  const ir = useNavigate()
  const barras = useSearchParams()[0].get('barras')
  const [varias, setVarias] = useState(false)
  const [nombre, setNombre] = useState('')
  const [codigo, setCodigo] = useState<string | null>(null)
  const [codigosBarras, setCodigosBarras] = useState<string[]>(barras ? [barras] : [])
  const [suelto, setSuelto] = useState('')
  const [unidad, setUnidad] = useState(d.unidades.find((u) => u.codigo === 'UND')?.codigo ?? d.unidades[0]?.codigo ?? '')
  const [categorias, setCategorias] = useState(d.categorias)
  const [categoriaId, setCategoriaId] = useState('')
  const [descripcion, setDescripcion] = useState('')
  const [minimo, setMinimo] = useState('')
  const [costo, setCosto] = useState('')
  const [precio, setPrecio] = useState('')
  const [atributos, setAtributos] = useState(d.atributos)
  const [eleccion, setEleccion] = useState<Eleccion>({ ejes: [], quitadas: [] })
  const [error, setError] = useState('')
  const [repetido, setRepetido] = useState<{ id: string; nombre: string } | null>(null)
  const [duda, setDuda] = useState(false)
  const [ocupado, setOcupado] = useState(false)
  const enCurso = useRef(false)
  /** Lo último que se envió: si queda en duda y la persona cambia algo, se busca eso y no lo que dice ahora la pantalla. */
  const enviado = useRef({ codigo: '', nombre: '', varias: false })
  const suCodigo = (codigo ?? sugerirCodigo(nombre)).trim()
  const monto = (t: string) => (t.trim() ? leerMonto(t) : undefined)
  const [suCosto, suPrecio] = [monto(costo), monto(precio)]
  const suMinimo = minimo.trim() ? leer(minimo, d.medidas.has(unidad), true) : undefined
  const bien = !!nombre.trim() && !!suCodigo && !!unidad && suCosto !== null && suPrecio !== null && suMinimo !== null
    && (!varias || completa(eleccion))

  const abrir = (id: string) => ir(`/inventario/productos/${id}?nuevo=1`, { replace: true })

  /** Con el producto ya creado, faltan sus combinaciones. Si se corta, la ficha permite terminarlas. */
  async function combinar(id: string) {
    const combos = elegidas(eleccion)
    anotar(id, combos)
    try {
      const omitidas = await generar(id, eleccion.ejes.map((e) => e.codigo), combos)
      olvidar(id)
      void ir(`/inventario/modelos/${id}?nuevo=1`, { replace: true, state: { omitidas } })
    } catch {
      void ir(`/inventario/modelos/${id}`, { replace: true })
    }
  }
  /** ¿Ya está ese código? Si el envío quedó en duda y el nombre es el mismo, es el que se acaba de crear. */
  async function revisar(mio: boolean): Promise<boolean> {
    const fue = enviado.current
    const ya = await buscarCodigo(fue.codigo, fue.varias)
    if (!ya) return false
    if (mio && ya.nombre === fue.nombre) await (fue.varias ? combinar(ya.id) : abrir(ya.id))
    else setRepetido(ya)
    return true
  }

  async function crear(e: FormEvent) {
    e.preventDefault()
    if (!bien || enCurso.current) return
    enCurso.current = true
    setOcupado(true)
    setError('')
    setRepetido(null)
    try {
      if (duda) {
        if (await revisar(true)) return
        setDuda(false)
      }
      const barrasTodas = conSuelto(codigosBarras, suelto)
      enviado.current = { codigo: suCodigo, nombre: nombre.trim(), varias }
      const comunes = { codigo: suCodigo, nombre: nombre.trim(), unidad, ...(descripcion.trim() ? { descripcion: descripcion.trim() } : {}),
        ...(categoriaId ? { categoriaId } : {}), ...(suCosto !== undefined ? { costo: aSoles(suCosto!) } : {}),
        ...(suPrecio !== undefined ? { precio: aSoles(suPrecio!) } : {}) }
      if (varias) {
        const m = await datos(api.POST('/api/v1/modelos-producto', { body: { ...comunes, atributos: eleccion.ejes.map((x) => x.codigo) } }))
        await combinar(m.id!)
      } else {
        const p = await datos(api.POST('/api/v1/productos', { body: { ...comunes, ...(suMinimo !== undefined ? { stockMinimo: suMinimo! } : {}),
          ...(barrasTodas.length ? { codigosBarras: barrasTodas } : {}) } }))
        await abrir(p.id!)
      }
    } catch (x) {
      if (enDuda(x)) {
        // Su código dice si llegó a crearse.
        const visto = await revisar(true).catch(() => null)
        if (visto) return
        setDuda(visto === null)
        setError(visto === null ? 'No llegó la respuesta. Al volver a tocar, veremos primero si ya se creó.' : mensajeDe(x))
      } else {
        setError(mensajeDe(x))
        if (x instanceof ErrorApi && x.estado === 409) await revisar(false).catch(() => false)
      }
    } finally {
      enCurso.current = false
      setOcupado(false)
    }
  }

  return (
    <section className="hojas angosto">
      <Link className="enlace" to="/inventario">Volver a Productos</Link>
      <h1 className="titular">Producto nuevo</h1>
      <form className="panel vidrio solido formulario" onSubmit={(e) => void crear(e)}>
        <div className="opciones juntas" role="group" aria-label="Tipo de producto">
          <button type="button" aria-pressed={!varias} disabled={duda} onClick={() => setVarias(false)}>Un solo producto</button>
          <button type="button" aria-pressed={varias} disabled={duda} onClick={() => setVarias(true)}>Con tallas, colores u otra</button>
        </div>
        <Campo etiqueta="Nombre" valor={nombre} alCambiar={setNombre} maximo={varias ? 160 : 200} obligatorio />
        <Campo etiqueta="Código" valor={codigo ?? sugerirCodigo(nombre)} alCambiar={(v) => { setCodigo(v); setRepetido(null) }} maximo={varias ? 40 : 60}
          obligatorio ayuda="Para encontrarlo rápido. Después no se puede cambiar." />
        {repetido && <p className="nota">Ese código ya es de <b>{repetido.nombre}</b>.{' '}
          <Link className="enlace" to={`/inventario/${varias ? 'modelos' : 'productos'}/${repetido.id}`}>Abrirlo</Link></p>}
        {!varias && <Barras codigos={codigosBarras} suelto={suelto} alEscribir={setSuelto} alCambiar={setCodigosBarras} />}
        <div className="dos">
          <Unidad valor={unidad} unidades={d.unidades} alCambiar={setUnidad} />
          {!varias && <Campo etiqueta="Avisar si quedan menos de" valor={minimo} alCambiar={setMinimo} numero />}
        </div>
        <ElegirCategoria valor={categoriaId} todas={categorias} alCambiar={setCategoriaId} alCrear={(c) => setCategorias((x) => [...x, c])} />
        <Campo etiqueta="Descripción" valor={descripcion} alCambiar={setDescripcion} maximo={1000} />
        {varias && <Combinar atributos={atributos} eleccion={eleccion} alCambiar={setEleccion} alCrear={setAtributos} />}
        {conPrecio
          ? (
            <div className="dos">
              <CampoMonto etiqueta="Costo" valor={costo} alCambiar={setCosto} error={suCosto === null ? 'Escribe un monto.' : undefined} />
              <CampoMonto etiqueta="Precio de venta" valor={precio} alCambiar={setPrecio} error={suPrecio === null ? 'Escribe un monto.' : undefined}
                ayuda={suCosto != null && suPrecio != null && suPrecio < suCosto ? <span className="poco">Es menos de lo que cuesta.</span> : undefined} />
            </div>
          )
          : <p className="tenue">El precio lo pone quien administra. Mientras tanto no se vende.</p>}
        <p className="error" role="alert">{error}</p>
        <button type="submit" className="boton" disabled={!bien || ocupado}>{ocupado ? 'Creando…' : 'Crear producto'}</button>
      </form>
    </section>
  )
}
