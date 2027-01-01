export interface Sede { id: string; nombre: string; porDefecto: boolean }

type Almacen = Pick<Storage, 'getItem' | 'setItem'>
const llave = (personaId: string, empresaId: string) => `serviapp.sede/${personaId}/${empresaId}`

/** La que eligió en este navegador, si todavía tiene acceso; si no, su sede por defecto. */
export function sedeInicial(sedes: readonly Sede[], almacen: Almacen, personaId: string, empresaId: string): Sede | null {
  const recordada = almacen.getItem(llave(personaId, empresaId))
  return sedes.find((s) => s.id === recordada) ?? sedes.find((s) => s.porDefecto) ?? sedes[0] ?? null
}

export const recordarSede = (almacen: Almacen, personaId: string, empresaId: string, sedeId: string) =>
  almacen.setItem(llave(personaId, empresaId), sedeId)
