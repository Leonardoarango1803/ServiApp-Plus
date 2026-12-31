const partes = new Intl.DateTimeFormat('es-PE', {
  weekday: 'long', day: 'numeric', month: 'long', hour: 'numeric', minute: '2-digit', hourCycle: 'h23', timeZone: 'America/Lima',
})

/** Igual que en el correo: «sábado 26 de diciembre a las 6:20 p. m.», en la hora de Lima. Ya termina en punto. */
export function cuando(fecha: string): string {
  const p = Object.fromEntries(partes.formatToParts(new Date(fecha)).map((x) => [x.type, x.value]))
  const hora = Number(p.hour)
  const doce = hora % 12 || 12
  return `${p.weekday} ${p.day} de ${p.month} a ${doce === 1 ? 'la' : 'las'} ${doce}:${p.minute}\u00a0${hora < 12 ? 'a' : 'p'}.\u00a0m.`
}
