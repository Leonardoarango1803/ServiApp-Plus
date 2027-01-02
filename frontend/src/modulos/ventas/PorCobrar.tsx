import { useState } from 'react'
import { Link } from 'react-router'
import { api, datos } from '../../api/cliente'
import { useTitulo } from '../../base/Mensaje'
import { Icono } from '../../base/Icono'
import { Fallo } from '../../base/Piezas'
import { aCentimos, texto } from '../../base/dinero'
import { useCarga } from '../../base/useCarga'
import { useDemora } from '../../base/useDemora'
import { useTrabajo } from '../../marco/trabajo'
import { vencido } from './deuda'

const PAGINA = 200
const sinTildes = (s: string) => s.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase()

interface Deudor { id: string; nombre: string; documento: string; debe: number; vencido: number }

export function PorCobrar() {
  useTitulo('Por cobrar')
  const { puede } = useTrabajo()
  const [q, setQ] = useState('')
  return (
    <section className="hojas">
      <h1 className="titular">Por cobrar</h1>
      <form className="buscador vidrio" role="search" onSubmit={(e) => e.preventDefault()}>
        <Icono nombre="buscar" />
        <input type="search" aria-label="Buscar cliente" placeholder="Nombre o documento" autoComplete="off"
          value={q} onChange={(e) => setQ(e.target.value)} />
      </form>
      {puede('VENTAS:CUENTAS') ? <DeLaSede q={q.trim()} /> : <DeQuienCobra q={q.trim()} />}
    </section>
  )
}

/** Con permiso para ver las cuentas: todos los que deben en la sede. */
function DeLaSede({ q }: { q: string }) {
  const { sede } = useTrabajo()
  const [paginas, setPaginas] = useState(1)
  const { datos: d, error, cargando, otra } = useCarga(`${sede.id}|${paginas}`, async () => {
    const todas = await Promise.all(Array.from({ length: paginas }, (_, pagina) =>
      datos(api.GET('/api/v1/cuentas-por-cobrar/antiguedad', { params: { query: { sedeId: sede.id, pagina, tamano: PAGINA } } }))))
    return { totales: todas[0]!.totales, cuantos: todas[0]!.totalClientes ?? 0,
      clientes: todas.flatMap((t) => t.clientes ?? []).map((c): Deudor => ({ id: c.clienteId!, nombre: c.cliente ?? '',
        documento: c.numeroDocumento ?? '', debe: aCentimos(c.tramos?.total ?? 0), vencido: vencido(c.tramos) })) }
  })
  if (error) return <Fallo error={error} otra={() => void otra()} />
  if (!d) return <p role="status" className="tenue espera">Buscando deudas…</p>
  if (!d.cuantos) return <p role="status" className="panel vidrio">Nadie debe en {sede.nombre}.</p>
  const buscado = sinTildes(q)
  const lista = d.clientes.filter((c) => sinTildes(`${c.nombre} ${c.documento}`).includes(buscado))
  const atrasado = vencido(d.totales)
  return (
    <div className="panel vidrio">
      <p className="tenue">Te deben en {sede.nombre}</p>
      <p className="grande">{texto(aCentimos(d.totales?.total ?? 0))}</p>
      {atrasado > 0 && <p className="poco">{texto(atrasado)} ya vencieron</p>}
      <Deudores lista={lista} />
      {!lista.length && <p role="status">{d.cuantos > d.clientes.length ? 'No está entre los que se ven. Toca «Ver más».' : 'Nadie con ese nombre o documento debe aquí.'}</p>}
      {d.cuantos > d.clientes.length && <button type="button" className="linea ver-mas" disabled={cargando} onClick={() => setPaginas(paginas + 1)}>Ver más</button>}
    </div>
  )
}

/** Sin ese permiso, quien cobra busca al cliente y ve cuánto debe. */
function DeQuienCobra({ q }: { q: string }) {
  const { puede } = useTrabajo()
  const buscado = useDemora(q, 300)
  const { datos: lista, error, otra } = useCarga(buscado, async () => (!buscado || !puede('VENTAS:VER') ? null
    : (await datos(api.GET('/api/v1/clientes', { params: { query: { q: buscado } } }))).filter((c) => (c.saldo ?? 0) > 0)
      .map((c): Deudor => ({ id: c.id!, nombre: c.nombre ?? '', documento: c.numeroDocumento ?? '', debe: aCentimos(c.saldo ?? 0), vencido: 0 }))))
  if (error) return <Fallo error={error} otra={() => void otra()} />
  return (
    <div className="panel vidrio">
      {!lista && <p className="tenue">Busca al cliente que viene a pagar.</p>}
      {lista && !lista.length && <p role="status">Nadie con ese nombre o documento debe algo.</p>}
      <Deudores lista={lista ?? []} />
    </div>
  )
}

const Deudores = ({ lista }: { lista: Deudor[] }) => (
  <ul className="filas" aria-label="Clientes que deben">
    {lista.map((c) => (
      <li key={c.id}>
        <Link to={`/ventas/por-cobrar/${c.id}`}>
          <span><b>{c.nombre}</b><small className="tenue">{c.documento}</small>
            {c.vencido > 0 && <small className="poco">{c.vencido === c.debe ? 'Todo ya venció' : `${texto(c.vencido)} ya vencieron`}</small>}</span>
          <b className="monto">{texto(c.debe)}</b>
        </Link>
      </li>
    ))}
  </ul>
)
