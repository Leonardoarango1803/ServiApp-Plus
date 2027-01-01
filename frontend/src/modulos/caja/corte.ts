export interface Movimiento { id: string; tipo: string; categoria: string; monto: number; motivo?: string; usuarioId: string }

/** Tras un corte: el movimiento propio que no estaba antes de enviar y es igual al enviado. Nulo si no llegó. */
export const registrado = (antes: readonly string[], ahora: readonly Movimiento[], enviado: Omit<Movimiento, 'id'>) =>
  ahora.find((m) => !antes.includes(m.id) && m.usuarioId === enviado.usuarioId && m.tipo === enviado.tipo
    && m.categoria === enviado.categoria && Math.round(m.monto * 100) === Math.round(enviado.monto * 100)
    && (m.motivo ?? '').trim() === (enviado.motivo ?? '').trim()) ?? null
