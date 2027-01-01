import { useEffect, useRef, useState } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router'
import { mensajeDe } from '../../api/errores'
import { cuantos } from '../../base/cantidad'
import { aCentimos, texto } from '../../base/dinero'
import { cuando } from '../../base/fechas'
import { Foto } from '../../base/Foto'
import { Icono } from '../../base/Icono'
import { useTitulo } from '../../base/Mensaje'
import { Fallo, useAviso } from '../../base/Piezas'
import { useCarga } from '../../base/useCarga'
import { useDemora } from '../../base/useDemora'
import { useLector } from '../../base/useLector'
import { useTrabajo } from '../../marco/trabajo'
import { pedirCategorias } from './catalogo'
import { FiltroCategorias } from './Categorias'
import { enlace, pedirExistencias, type Filtro, type Tarjeta } from './existencias'

const VISTAS: [clave: string, nombre: string, filtro: Filtro, nadie: string][] = [
  ['', 'Se venden', {}, 'Todavía no hay productos.'],
  ['reponer', 'Por reponer', { porReponer: true }, 'Nada por reponer.'],
  ['precio', 'Esperan precio', { sinPrecio: true }, 'Todos los productos tienen precio.'],
  ['antes', 'Ya no se venden', { estado: 'INACTIVOS' }, 'No hay productos que hayas dejado de vender.'],
]

export function Lista() {
  useTitulo('Productos')
  const { sede, puede } = useTrabajo()
  const ir = useNavigate()
  // Los filtros van en la dirección: al volver de una ficha, la lista sigue igual.
  const [consulta, setConsulta] = useSearchParams()
  const [q, setQ] = useState(consulta.get('q') ?? '')
  const categoria = consulta.get('categoria') ?? ''
  const vista = VISTAS.find((v) => v[0] === (consulta.get('ver') ?? '')) ?? VISTAS[0]!
  const buscado = useDemora(q.trim(), 250)
  const poner = (clave: string, valor: string) => setConsulta((c) => {
    if (valor) c.set(clave, valor)
    else c.delete(clave)
    return c
  }, { replace: true })
  useEffect(() => poner('q', buscado), [buscado]) // eslint-disable-line
  const { aviso, avisar } = useAviso()
  const { datos: categorias } = useCarga('categorias', pedirCategorias)
  const { buscador, leer } = useLector(async (codigo) => {
    try {
      const r = await pedirExistencias(sede.id, { q: codigo })
      if (r.exacto && r.contenido[0]) return void ir(enlace(r.contenido[0]))
      if (r.total) return
      // Un producto que ya no se vende también tiene ficha, y su código sigue ocupado.
      const antes = await pedirExistencias(sede.id, { q: codigo, estado: 'INACTIVOS' })
      if (antes.exacto && antes.contenido[0]) void ir(enlace(antes.contenido[0]))
      else avisar(`No encontramos ${codigo}.`)
    } catch (e) {
      avisar(mensajeDe(e))
    }
  }, () => {})
  return (
    <section className="hojas">
      <div className="cabeza ancha">
        <h1 className="titular">Productos</h1>
        {puede('INVENTARIO:EDITAR') && <Link className="boton" to="/inventario/nuevo">Producto nuevo</Link>}
      </div>
      <form className="buscador vidrio" role="search" onSubmit={(e) => { e.preventDefault(); if (q.trim()) leer(q.trim()) }}>
        <Icono nombre="buscar" />
        <input ref={buscador} type="search" aria-label="Buscar productos" placeholder="Nombre, código o código de barras"
          autoComplete="off" enterKeyHint="search" value={q} onChange={(e) => setQ(e.target.value)} />
      </form>
      <div className="listado">
        <div className="opciones" role="group" aria-label="Ver">
          {VISTAS.map(([clave, nombre]) => (
            <button key={clave} type="button" aria-pressed={clave === vista[0]} onClick={() => poner('ver', clave)}>{nombre}</button>
          ))}
        </div>
        <FiltroCategorias todas={categorias ?? []} elegida={categoria} alElegir={(id) => poner('categoria', id)} />
        <Tarjetas q={buscado} categoria={categoria} vista={vista} />
      </div>
      {aviso}
    </section>
  )
}

function Tarjetas({ q, categoria, vista }: { q: string; categoria: string; vista: (typeof VISTAS)[number] }) {
  const { sede } = useTrabajo()
  const llave = `${q}|${categoria}|${vista[0]}`
  const pedir = (pagina = 0) => pedirExistencias(sede.id, { q, categoriaId: categoria, ...vista[2], pagina })
  const { datos: primera, error, otra } = useCarga(llave, async () => ({ llave, ...await pedir() }))
  const [mas, setMas] = useState<{ llave: string; tarjetas: Tarjeta[]; pagina: number }>({ llave: '', tarjetas: [], pagina: 0 })
  const [falloMas, setFalloMas] = useState('')
  const pidiendo = useRef('')
  if (error) return <Fallo error={error} otra={() => void otra()} />
  if (!primera) return <p role="status" className="tenue espera">Buscando productos…</p>
  const extra = mas.llave === llave ? mas : { llave, tarjetas: [], pagina: 0 }
  const vistos = new Set<string>()
  // Si alguien crea un producto entre una página y otra, uno se repetiría.
  const tarjetas = [...primera.contenido, ...extra.tarjetas].filter((t) => !vistos.has(t.id) && vistos.add(t.id))
  const faltan = primera.contenido.length + extra.tarjetas.length < primera.total

  async function traerMas() {
    const pagina = extra.pagina + 1
    const turno = `${llave}|${pagina}`
    if (pidiendo.current === turno) return
    pidiendo.current = turno
    setFalloMas('')
    try {
      const r = await pedir(pagina)
      if (pidiendo.current === turno) setMas({ llave, tarjetas: [...extra.tarjetas, ...r.contenido], pagina })
    } catch (e) {
      if (pidiendo.current === turno) setFalloMas(mensajeDe(e))
    } finally {
      if (pidiendo.current === turno) pidiendo.current = ''
    }
  }
  if (!tarjetas.length) return <p role="status" className="espera">{q || categoria ? 'No hay productos con esa búsqueda.' : vista[3]}</p>
  return (
    <div className={primera.llave === llave ? undefined : 'viejo'}>
      <ul className="estante">{tarjetas.map((t) => <li key={t.id}><Una t={t} /></li>)}</ul>
      {falloMas && <p className="error" role="alert">{falloMas}</p>}
      {faltan && <button type="button" className="linea ver-mas" onClick={() => void traerMas()}>Ver más</button>}
    </div>
  )
}

const Una = ({ t }: { t: Tarjeta }) => (
  <Link className={`producto vidrio${t.stockTienda > 0 ? '' : ' apagado'}`} to={enlace(t)}>
    <Foto productoId={t.fotoProductoId} fotoId={t.fotoId} nombre={t.nombre} />
    <span>{t.nombre}</span>
    {t.sinPrecio ? <small className="poco">Espera precio</small>
      : <b>{t.tipo === 'MODELO' ? 'Desde ' : ''}{texto(aCentimos(t.precio ?? 0))}</b>}
    <small className={t.porReponer ? 'poco' : 'tenue'}>
      {cuantos(t.stockTienda)} en tienda{t.stockSede !== t.stockTienda && `, ${cuantos(t.stockSede)} en la sede`}
    </small>
    {t.sinPrecio && t.creadoEn && (
      <small className="tenue">{t.creadoPor?.nombre ? `${t.creadoPor.nombre}, ` : ''}{cuando(t.creadoEn)}</small>
    )}
  </Link>
)
