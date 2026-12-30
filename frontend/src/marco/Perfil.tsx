import { useState } from 'react'
import { useNavigate } from 'react-router'
import { gestor } from '../api/cliente'
import { mensajeDe } from '../api/errores'
import type { Sesion } from '../api/sesion'
import { Dialogo } from '../base/Dialogo'
import { Icono } from '../base/Icono'
import { ListaEmpresas } from '../modulos/acceso/ListaEmpresas'

export function Perfil({ sesion }: { sesion: Sesion }) {
  const [abierto, setAbierto] = useState(false)
  const [ocupado, setOcupado] = useState(false)
  const [error, setError] = useState('')
  const navegar = useNavigate()

  async function cambiar(id: string) {
    setOcupado(true)
    setError('')
    try {
      await gestor.elegirEmpresa(id)
      void navegar('/')
    } catch (e) {
      setError(mensajeDe(e))
      setOcupado(false)
    }
  }

  return (
    <div className="pastilla vidrio">
      <button type="button" className="redondo" aria-label="Tu cuenta" aria-haspopup="dialog" onClick={() => setAbierto(true)}>
        {sesion.correo.slice(0, 2).toUpperCase()}
      </button>
      {abierto && (
        <Dialogo titulo="Tu cuenta" alCerrar={() => setAbierto(false)}>
          <p className="tenue correo">{sesion.correo}</p>
          {sesion.empresas.length > 1 && (
            <>
              <ListaEmpresas empresas={sesion.empresas} actual={sesion.empresaId} ocupado={ocupado}
                alElegir={(id) => void cambiar(id)} />
              <p className="tenue chico" style={{ marginTop: 10 }}>
                Al cambiar de empresa también cambian las otras pestañas que tengas abiertas.
              </p>
            </>
          )}
          <p className="error" role="alert">{error}</p>
          <div className="acciones">
            <button type="button" className="linea" disabled={ocupado} onClick={() => void gestor.salir()}>
              <Icono nombre="salir" />Salir
            </button>
          </div>
        </Dialogo>
      )}
    </div>
  )
}
