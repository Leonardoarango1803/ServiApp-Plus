import { useEffect, useId, useState, type ReactNode } from 'react'
import { NavLink } from 'react-router'
import { useTrabajo } from '../marco/trabajo'
import { Icono } from './Icono'

/** Campo de un monto en soles. */
export function CampoMonto({ etiqueta, valor, alCambiar, ayuda, error, enfocar }: {
  etiqueta: string; valor: string; alCambiar: (v: string) => void; ayuda?: ReactNode; error?: string; enfocar?: boolean
}) {
  const id = useId()
  return (
    <div className="campo">
      <label htmlFor={id}>{etiqueta}</label>
      <input id={id} inputMode="decimal" autoComplete="off" autoFocus={enfocar} placeholder="0.00" value={valor}
        aria-invalid={error ? true : undefined} aria-describedby={ayuda || error ? `${id}a` : undefined} onChange={(e) => alCambiar(e.target.value)} />
      {(error || ayuda) && <small id={`${id}a`} className={error ? 'poco' : undefined}>{error ?? ayuda}</small>}
    </div>
  )
}

/** Error con un botón para volver a pedir. */
export const Fallo = ({ error, otra }: { error: string; otra: () => void }) => (
  <div className="nota" role="alert"><p>{error}</p>
    <button type="button" className="enlace" onClick={otra}>Intentar otra vez</button></div>
)

/** Aviso breve que se va solo. */
export function useAviso() {
  const [aviso, setAviso] = useState<{ texto: string; ms: number } | null>(null)
  useEffect(() => {
    if (!aviso) return
    const t = setTimeout(() => setAviso(null), aviso.ms)
    return () => clearTimeout(t)
  }, [aviso])
  return {
    avisar: (texto: string, ms = 6000) => setAviso({ texto, ms }),
    aviso: <div className="breve" role="status">{aviso && <p>{aviso.texto}</p>}</div>,
  }
}

export function Pestanas() {
  const { codigos, puede } = useTrabajo()
  const partes = [
    codigos.includes('VENTAS') && puede('VENTAS:CREAR') && ['/ventas', 'Vender', 'ventas'],
    codigos.includes('VENTAS') && puede('VENTAS:VER') && ['/ventas/lista', 'Ventas', 'factura'],
    codigos.includes('CAJA') && puede('CAJA:VER') && ['/caja', 'Caja', 'caja'],
  ].filter((x) => x !== false) as [string, string, 'ventas' | 'factura' | 'caja'][]
  if (partes.length < 2) return null
  return (
    <nav className="pestanas vidrio" aria-label="Ventas y caja">
      <NavLink className="solo-chico" to="/" end><Icono nombre="inicio" />Inicio</NavLink>
      {partes.map(([ruta, nombre, icono]) => <NavLink key={ruta} to={ruta} end={ruta === '/ventas'}><Icono nombre={icono} />{nombre}</NavLink>)}
    </nav>
  )
}
