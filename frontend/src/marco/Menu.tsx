import { useEffect, useRef, useState } from 'react'
import { NavLink, useLocation } from 'react-router'
import { Dialogo } from '../base/Dialogo'
import { Icono } from '../base/Icono'
import type { Entrada } from './Bastidor'
import { Fichas } from './Fichas'
import { esDe, type Area } from './menu'

/** En el celular caben dos áreas; el resto se abre con «Más». */
const EN_CELULAR = 2
const clase = ({ isActive }: { isActive: boolean }) => (isActive ? 'aqui' : '')

export function Menu({ areas, inicio, todo }: { areas: Area[]; inicio: Entrada; todo: string }) {
  const { pathname } = useLocation()
  const [abierta, setAbierta] = useState<{ nombre: string; arriba: number } | null>(null)
  const [mas, setMas] = useState(false)
  const nav = useRef<HTMLElement>(null)
  const boton = useRef<HTMLButtonElement | null>(null)

  useEffect(() => setAbierta(null), [pathname])
  useEffect(() => {
    if (!abierta) return
    const fuera = (e: Event) => { if (!nav.current?.contains(e.target as Node)) setAbierta(null) }
    const tecla = (e: KeyboardEvent) => {
      if (e.key !== 'Escape') return
      setAbierta(null)
      boton.current?.focus()
    }
    document.addEventListener('pointerdown', fuera)
    document.addEventListener('focusin', fuera)
    document.addEventListener('keydown', tecla)
    return () => {
      document.removeEventListener('pointerdown', fuera)
      document.removeEventListener('focusin', fuera)
      document.removeEventListener('keydown', tecla)
    }
  }, [abierta])

  return (
    <nav ref={nav} aria-label="Menú principal">
      <div className="menu vidrio">
        <ul>
          <li><NavLink to={inicio.ruta} end className={clase}><Icono nombre="inicio" />{inicio.nombre}</NavLink></li>
          {areas.map((a, i) => (
            <li key={a.nombre} className={i < EN_CELULAR ? '' : 'solo-escritorio'}>
              {a.modulos.length === 1
                ? <NavLink to={a.modulos[0]!.ruta} className={clase}><Icono nombre={a.icono} />{a.nombre}</NavLink>
                : <>
                    <button type="button" aria-expanded={abierta?.nombre === a.nombre}
                      className={a.modulos.some((m) => esDe(m, pathname)) ? 'aqui' : ''}
                      onClick={(e) => {
                        boton.current = e.currentTarget
                        // Junto a su botón, sin salirse de la ventana. En el celular va encima de la barra.
                        const alto = a.modulos.length * 50 + 22
                        const tope = e.currentTarget.getBoundingClientRect().top - 6
                        const arriba = Math.max(16, Math.min(tope, innerHeight - alto - 16))
                          - e.currentTarget.closest('.menu')!.getBoundingClientRect().top
                        setAbierta(abierta?.nombre === a.nombre ? null : { nombre: a.nombre, arriba })
                      }}><Icono nombre={a.icono} />{a.nombre}</button>
                    {abierta?.nombre === a.nombre && <Submenu area={a} arriba={abierta.arriba} />}
                  </>}
            </li>
          ))}
          {areas.length > EN_CELULAR && (
            <li className="solo-movil">
              <button type="button" aria-haspopup="dialog" onClick={() => setMas(true)}><Icono nombre="mas" />Más</button>
            </li>
          )}
        </ul>
      </div>
      {mas && (
        <Dialogo titulo={todo} alCerrar={() => setMas(false)}>
          <Fichas areas={areas} alAbrir={() => setMas(false)} />
        </Dialogo>
      )}
    </nav>
  )
}

const Submenu = ({ area, arriba }: { area: Area; arriba: number }) => (
  <ul className="area" style={{ top: arriba }} aria-label={area.nombre}>
    {area.modulos.map((m) => (
      <li key={m.codigo}><NavLink to={m.ruta} className={clase}><Icono nombre={m.icono} />{m.nombre}</NavLink></li>
    ))}
  </ul>
)
