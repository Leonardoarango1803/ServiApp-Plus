import { Link } from 'react-router'
import { Icono } from '../base/Icono'
import type { Area } from './menu'

export const Fichas = ({ areas, alAbrir }: { areas: Area[]; alAbrir?: () => void }) => (
  <ul className="fichas">
    {areas.flatMap((a) => a.modulos).map((m) => (
      <li key={m.codigo}><Link to={m.ruta} onClick={alAbrir}><Icono nombre={m.icono} />{m.nombre}</Link></li>
    ))}
  </ul>
)
