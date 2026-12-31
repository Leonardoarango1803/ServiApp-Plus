export interface DatosFotocheck {
  nombre: string
  rol: string
  empresa: string
  /** En blanco hasta que la persona acepta. */
  impreso: boolean
}

const iniciales = (nombre: string) => nombre.trim().split(/\s+/).slice(0, 2).map((p) => p[0]?.toUpperCase()).join('')

/** Credencial que cuelga del cielo. Es adorno: lo que dice también está en el texto de la pantalla. */
export const Fotocheck = ({ nombre, rol, empresa, impreso }: DatosFotocheck) => (
  <div className={impreso ? 'fotocheck impreso' : 'fotocheck'} aria-hidden="true">
    <div key={impreso ? 'impreso' : 'blanco'}>
      <span className="retrato">{iniciales(nombre)}</span>
      <b>{nombre}</b>
      {rol && <span className="rol">{rol}</span>}
      <span className="empresa">{empresa}</span>
    </div>
  </div>
)
