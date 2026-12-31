import { useId, useState, type ComponentProps, type ReactNode } from 'react'

/** Contraseña con el botón para verla. */
export function CampoClave({ etiqueta, ayuda, ...campo }: { etiqueta: string; ayuda?: ReactNode } & ComponentProps<'input'>) {
  const id = useId()
  const [visible, setVisible] = useState(false)
  return (
    <div className="campo">
      <label htmlFor={id}>{etiqueta}</label>
      <span className="clave">
        <input {...campo} id={id} type={visible ? 'text' : 'password'} />
        <button type="button" aria-label={visible ? 'Ocultar la contraseña' : 'Mostrar la contraseña'}
          onClick={() => setVisible(!visible)}>{visible ? 'Ocultar' : 'Ver'}</button>
      </span>
      {ayuda && <small className="tenue">{ayuda}</small>}
    </div>
  )
}
