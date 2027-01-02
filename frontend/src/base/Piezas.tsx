import { useEffect, useId, useState, type ReactNode } from 'react'
import { NavLink } from 'react-router'
import { useTrabajo } from '../marco/trabajo'
import { Icono, type NombreIcono } from './Icono'

/** Campo de un monto en soles. */
export function CampoMonto({ etiqueta, valor, alCambiar, ayuda, error, enfocar }: {
  etiqueta: string; valor: string; alCambiar: (v: string) => void; ayuda?: ReactNode; error?: string; enfocar?: boolean
}) {
  const id = useId()
  return (
    <div className="campo">
      <label htmlFor={id}>{etiqueta}</label>
      <input id={id} inputMode="decimal" autoComplete="off" autoFocus={enfocar} data-enfocar={enfocar || undefined} placeholder="0.00" value={valor}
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

export type Pestana = [ruta: string, nombre: string, icono: NombreIcono]

/** Partes de un módulo. En el celular reemplazan al menú de abajo. Con una sola no hace falta. */
export function Barra({ etiqueta, partes, hijasDe }: { etiqueta: string; partes: Pestana[]; hijasDe?: string }) {
  if (partes.length < 2) return null
  return (
    <nav className="pestanas vidrio" aria-label={etiqueta}>
      <NavLink className="solo-chico" to="/" end><Icono nombre="inicio" />Inicio</NavLink>
      {partes.map(([ruta, nombre, icono]) => <NavLink key={ruta} to={ruta} end={ruta === hijasDe}><Icono nombre={icono} />{nombre}</NavLink>)}
    </nav>
  )
}

export function Pestanas() {
  const { codigos, puede } = useTrabajo()
  const partes: (Pestana | false)[] = [
    codigos.includes('VENTAS') && puede('VENTAS:CREAR') && ['/ventas', 'Vender', 'ventas'],
    codigos.includes('VENTAS') && puede('VENTAS:VER') && ['/ventas/lista', 'Ventas', 'factura'],
    codigos.includes('VENTAS') && (puede('VENTAS:CUENTAS') || puede('VENTAS:COBRAR')) && ['/ventas/por-cobrar', 'Por cobrar', 'dinero'],
    codigos.includes('CAJA') && puede('CAJA:VER') && ['/caja', 'Caja', 'caja'],
  ]
  return <Barra etiqueta="Ventas y caja" hijasDe="/ventas" partes={partes.filter((x) => x !== false)} />
}
