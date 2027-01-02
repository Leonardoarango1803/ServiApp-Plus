const HORA = new Intl.DateTimeFormat('es-PE', { hour: '2-digit', minute: '2-digit', hour12: false })
const DIA = new Intl.DateTimeFormat('es-PE', { day: 'numeric', month: 'short' })

export const hora = (iso?: string) => (iso ? HORA.format(new Date(iso)) : '')
export const esDeHoy = (iso?: string) => !!iso && new Date(iso).toDateString() === new Date().toDateString()
/** Solo la hora si es de hoy; si no, también el día. */
export const cuando = (iso?: string) =>
  (!iso ? '' : esDeHoy(iso) ? hora(iso) : `${DIA.format(new Date(iso))}, ${hora(iso)}`)

/** Una fecha sin hora, `AAAA-MM-DD`. Con año si no es el de hoy. */
export const dia = (fecha?: string) => (!fecha ? '' : new Intl.DateTimeFormat('es-PE', { day: 'numeric', month: 'short', timeZone: 'UTC',
  ...(fecha.slice(0, 4) === hoyLima().slice(0, 4) ? {} : { year: 'numeric' }) }).format(new Date(`${fecha}T12:00:00Z`)))
/** El día de hoy en la tienda, `AAAA-MM-DD`. */
export const hoyLima = () => new Intl.DateTimeFormat('en-CA', { timeZone: 'America/Lima' }).format(new Date())
