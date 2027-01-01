const HORA = new Intl.DateTimeFormat('es-PE', { hour: '2-digit', minute: '2-digit', hour12: false })
const DIA = new Intl.DateTimeFormat('es-PE', { day: 'numeric', month: 'short' })

export const hora = (iso?: string) => (iso ? HORA.format(new Date(iso)) : '')
export const esDeHoy = (iso?: string) => !!iso && new Date(iso).toDateString() === new Date().toDateString()
/** Solo la hora si es de hoy; si no, también el día. */
export const cuando = (iso?: string) =>
  (!iso ? '' : esDeHoy(iso) ? hora(iso) : `${DIA.format(new Date(iso))}, ${hora(iso)}`)
