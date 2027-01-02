import { useState } from 'react'
import { useLocation, useNavigate } from 'react-router'
import { gestor } from '../api/cliente'
import { mensajeDe } from '../api/errores'
import { enGestion, GESTION } from '../api/gestion'
import type { Sesion } from '../api/sesion'
import { Dialogo } from '../base/Dialogo'
import { Icono } from '../base/Icono'
import { hayPendiente } from '../base/envio'
import { ListaEmpresas } from '../modulos/acceso/ListaEmpresas'

const DESDE_CUENTA = { state: { desdeCuenta: true } }

export function Perfil({ sesion }: { sesion: Sesion }) {
  const [abierto, setAbierto] = useState(false)
  const [ocupado, setOcupado] = useState(false)
  const [error, setError] = useState('')
  const [pendiente, setPendiente] = useState(false)
  const navegar = useNavigate()
  const gestion = enGestion(useLocation().pathname) && sesion.equipo !== null

  async function cambiar(id: string) {
    // Desde Gestión de empresas se vuelve a la que ya estaba elegida sin pedir nada.
    if (id === sesion.empresaId) return void navegar('/', DESDE_CUENTA)
    setOcupado(true)
    setError('')
    try {
      await gestor.elegirEmpresa(id)
      void navegar('/', DESDE_CUENTA)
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
        <Dialogo titulo="Tu cuenta" alCerrar={() => { setAbierto(false); setPendiente(false) }}>
          <p className="tenue correo">{sesion.correo}</p>
          {sesion.empresas.length > (sesion.equipo ? 0 : 1) && (
            <>
              <ListaEmpresas empresas={sesion.empresas} actual={gestion ? GESTION : sesion.empresaId} ocupado={ocupado}
                alElegir={(id) => void cambiar(id)}
                alGestion={sesion.equipo ? () => void navegar(GESTION, DESDE_CUENTA) : undefined} />
              {sesion.empresas.length > 1 && (
                <p className="tenue chico" style={{ marginTop: 10 }}>
                  Al cambiar de empresa también cambian las otras pestañas{sesion.equipo ? ' que no estén en Gestión de empresas' : ' que tengas abiertas'}.
                </p>
              )}
            </>
          )}
          <p className="error" role="alert">{error}</p>
          {pendiente && <p className="nota" role="alert">Hay una venta sin respuesta, o un cobro, una devolución o mercadería que no sabemos si se registró. Compruébala antes de salir. Si sales, solo tú podrás comprobarla, en esta misma pestaña.</p>}
          <div className="acciones">
            <button type="button" className="linea" disabled={ocupado}
              onClick={() => { if (!pendiente && hayPendiente(sessionStorage, sesion.personaId)) setPendiente(true); else void gestor.salir() }}>
              <Icono nombre="salir" />{pendiente ? 'Salir de todos modos' : 'Salir'}
            </button>
          </div>
        </Dialogo>
      )}
    </div>
  )
}
