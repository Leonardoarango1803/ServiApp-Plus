export type Momento = 'manana' | 'tarde' | 'atardecer' | 'noche'

export function momentoDe(hora: number): Momento {
  if (hora >= 5 && hora < 12) return 'manana'
  if (hora >= 12 && hora < 17) return 'tarde'
  if (hora >= 17 && hora < 19) return 'atardecer'
  return 'noche'
}

export const SALUDO: Record<Momento, string> = {
  manana: 'Buenos días', tarde: 'Buenas tardes', atardecer: 'Buenas tardes', noche: 'Buenas noches',
}

export const momentoActual = () => momentoDe(new Date().getHours())

/** Pone el tema según la hora del equipo y lo cambia solo, sin recargar. */
export function seguirLaHora() {
  const pon = () => { document.documentElement.dataset.m = momentoActual() }
  pon()
  setInterval(pon, 60_000)
}
