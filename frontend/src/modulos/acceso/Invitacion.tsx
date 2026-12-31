import { useCallback, useEffect, useRef, useState, type FormEvent } from 'react'
import { datos, publico } from '../../api/cliente'
import { ErrorApi, mensajeDe } from '../../api/errores'
import { useTitulo } from '../../base/Mensaje'
import { ClaveNueva } from './ClaveNueva'
import { cuando } from './cuando'
import { olvidarEnlace, sigueAbierto, useEnlace } from './enlace'
import { Portada } from './Portada'
import { VolverAEntrar } from './VolverAEntrar'

interface Vista { empresa: string; nombre: string; correo: string; roles: string[]; vence: string; requiereClave: boolean }

type Estado =
  | { en: 'cargando' }
  | { en: 'error'; texto: string }
  | { en: 'lista'; vista: Vista }
  /** `claveCreada` es falso si el correo se verificó mientras tanto: el sistema conserva la contraseña que tenía. */
  | { en: 'aceptada'; vista: Vista; claveCreada: boolean }
  /** `quizas`: un envío anterior quedó sin respuesta y pudo aceptarla. */
  | { en: 'nosirve'; quizas: boolean }

const SI_SE_CORTA = 'No pudimos confirmar si se aceptó. Revisa tu internet y vuelve a intentar.'
const enTexto = (roles: string[]) => new Intl.ListFormat('es', { type: 'conjunction' }).format(roles)
const noVigente = (e: unknown) => e instanceof ErrorApi && e.codigo === 'INVITACION_NO_VIGENTE'

/** Página del enlace de una invitación: a qué empresa entra la persona y con qué rol, antes de aceptar. */
export function Invitacion() {
  useTitulo('Invitación')
  const [estado, setEstado] = useState<Estado>({ en: 'cargando' })
  const dudoso = useRef(false)
  const enlace = useEnlace('invitacion', () => {
    dudoso.current = false
    setEstado({ en: 'cargando' })
  })

  const ver = useCallback(async () => {
    if (!enlace) return
    setEstado({ en: 'cargando' })
    let nuevo: Estado
    try {
      const v = await datos(publico.POST('/api/v1/auth/invitaciones/consulta', { body: { token: enlace.token } }))
      nuevo = { en: 'lista', vista: {
        empresa: v.empresa ?? '', nombre: v.nombre ?? '', correo: v.correo ?? '', roles: v.roles ?? [],
        vence: v.vence ?? '', requiereClave: v.requiereClave ?? false,
      } }
    } catch (e) {
      nuevo = noVigente(e) ? { en: 'nosirve', quizas: false } : { en: 'error', texto: mensajeDe(e) }
    }
    // Se pudo abrir otra invitación en esta pestaña mientras se esperaba.
    if (sigueAbierto(enlace)) setEstado(nuevo)
  }, [enlace])
  useEffect(() => void ver(), [ver])

  async function aceptar(vista: Vista, clave?: string) {
    if (!enlace) return
    let claveCreada: boolean
    try {
      const a = await datos(publico.POST('/api/v1/auth/invitaciones/aceptacion', { body: { token: enlace.token, ...(clave ? { clave } : {}) } }))
      claveCreada = a.claveCreada ?? false
    } catch (e) {
      if (!sigueAbierto(enlace)) return
      if (noVigente(e)) {
        olvidarEnlace()
        return setEstado({ en: 'nosirve', quizas: dudoso.current })
      }
      if (e instanceof ErrorApi && (e.estado === 0 || e.estado >= 500)) dudoso.current = true
      throw e
    }
    if (!sigueAbierto(enlace)) return
    olvidarEnlace()
    setEstado({ en: 'aceptada', vista, claveCreada })
  }

  if (!enlace || estado.en === 'nosirve') {
    const [titulo, texto] = !enlace
      ? ['Abre otra vez tu invitación', 'Vuelve a tu correo y ábrela desde ahí. Si no la encuentras, pide otra a quien te invitó.']
      : estado.en === 'nosirve' && estado.quizas
        ? ['Prueba a iniciar sesión', 'Es posible que tu invitación ya esté aceptada. Si no puedes entrar, pide otra a quien te invitó.']
        : ['Esta invitación ya no sirve', 'Venció, ya se usó o la cancelaron. Pide otra a quien te invitó.']
    return (
      <Portada key="sin" abiertos={0}>
        <h1 tabIndex={-1}>{titulo}</h1>
        <p>{texto}</p>
        <div className="formulario"><VolverAEntrar principal /></div>
      </Portada>
    )
  }
  if (estado.en === 'cargando') {
    return <Portada key="cargando" abiertos={1}><h1 tabIndex={-1}>Tu invitación</h1><p role="status">Abriendo…</p></Portada>
  }
  if (estado.en === 'error') {
    return (
      <Portada key="error" abiertos={0}>
        <h1 tabIndex={-1}>No pudimos abrir tu invitación</h1>
        <p role="alert">{estado.texto}</p>
        <div className="formulario">
          <button type="button" className="boton" onClick={() => void ver()}>Intentar otra vez</button>
        </div>
      </Portada>
    )
  }

  const { vista } = estado
  const rol = enTexto(vista.roles)
  const fotocheck = { nombre: vista.nombre || vista.correo, rol, empresa: vista.empresa, impreso: estado.en === 'aceptada' }
  if (estado.en === 'aceptada') {
    return (
      <Portada key="aceptada" abiertos={6} fotocheck={fotocheck}>
        <h1 tabIndex={-1} className="correo">Ya eres parte de {vista.empresa}</h1>
        <p>Inicia sesión con <b className="correo">{vista.correo}</b> y {estado.claveCreada ? 'la contraseña que acabas de crear' : 'tu contraseña de siempre'}.</p>
        <div className="formulario"><VolverAEntrar principal /></div>
      </Portada>
    )
  }
  return (
    <Portada key={enlace.token} abiertos={3} fotocheck={fotocheck}>
      <h1 tabIndex={-1} className="correo">Únete a {vista.empresa}</h1>
      <p>
        {rol ? <>Te invitaron como <b>{rol}</b>.</> : 'Te invitaron a trabajar en esta empresa.'}
        {vista.vence && ` Puedes aceptar hasta el ${cuando(vista.vence)}`}
      </p>
      {vista.requiereClave
        ? <>
            <p className="nota correo">
              Entrarás con el correo {vista.correo}. Si ya usabas una contraseña con él, la nueva la reemplaza y se cierran tus sesiones abiertas.
            </p>
            <ClaveNueva boton="Aceptar invitación" etiqueta="Crea tu contraseña" correo={vista.correo} siSeCorta={SI_SE_CORTA}
              alGuardar={(clave) => aceptar(vista, clave)} />
          </>
        : <ConCuenta correo={vista.correo} alAceptar={() => aceptar(vista)} />}
    </Portada>
  )
}

function ConCuenta({ correo, alAceptar }: { correo: string; alAceptar: () => Promise<void> }) {
  const [enviando, setEnviando] = useState(false)
  const [error, setError] = useState('')
  async function enviar(e: FormEvent) {
    e.preventDefault()
    if (enviando) return
    setEnviando(true)
    setError('')
    try {
      await alAceptar()
    } catch (x) {
      setError(x instanceof ErrorApi && x.estado === 0 ? SI_SE_CORTA : mensajeDe(x))
      setEnviando(false)
    }
  }
  return (
    <form className="formulario" onSubmit={(e) => void enviar(e)}>
      <p className="nota correo">Ya tienes una cuenta con {correo}. Seguirás usando tu misma contraseña.</p>
      <p className="error" role="alert">{error}</p>
      <button className="boton" disabled={enviando}>{enviando ? 'Aceptando…' : 'Aceptar invitación'}</button>
    </form>
  )
}
