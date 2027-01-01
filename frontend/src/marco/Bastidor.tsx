import { useEffect, useRef, type ReactNode } from 'react'
import { useLocation } from 'react-router'
import type { Sesion } from '../api/sesion'
import { Paisaje } from '../base/Paisaje'
import { Menu } from './Menu'
import type { Area } from './menu'
import { Perfil } from './Perfil'

export interface Entrada { nombre: string; ruta: string }

/** Paisaje, menú y cabecera alrededor de cualquier pantalla. */
export function Bastidor({ areas, inicio, todo, marca, sede, sesion, aviso, pie, children }: {
  areas: Area[]
  inicio: Entrada
  /** Título de la ventana que muestra todo el menú en el celular. */
  todo: string
  marca: ReactNode
  sede?: ReactNode
  sesion: Sesion
  aviso?: ReactNode
  pie?: ReactNode
  children: ReactNode
}) {
  const { pathname, state } = useLocation()
  const contenido = useRef<HTMLElement>(null)
  // Al llegar desde «Tu cuenta» se dibuja todo de nuevo, y el foco también debe pasar al contenido.
  const primera = useRef(!(state as { desdeCuenta?: boolean } | null)?.desdeCuenta)
  // Al cambiar de pantalla, el teclado y los lectores de pantalla siguen desde el contenido nuevo.
  useEffect(() => {
    if (primera.current) { primera.current = false; return }
    contenido.current?.focus({ preventScroll: true })
    scrollTo(0, 0)
  }, [pathname])

  return (
    <div className="marco">
      <Paisaje abiertos={6} />
      <div className="charco" />
      <Menu areas={areas} inicio={inicio} todo={todo} />
      <div className="contenido">
        <header className="arriba">
          {sede}
          <div className="marca">{marca}</div>
          <Perfil sesion={sesion} />
        </header>
        {aviso}
        <main ref={contenido} tabIndex={-1}>{children}</main>
        {pie}
      </div>
    </div>
  )
}
