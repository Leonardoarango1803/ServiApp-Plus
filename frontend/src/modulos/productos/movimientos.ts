const INGRESO: Record<string, string> = {
  COMPRA: 'Llegó una compra', DEVOLUCION_CLIENTE: 'Devolvió un cliente', INVENTARIO_INICIAL: 'Inventario inicial',
  DEVOLUCION_VENTA: 'Devolución de una venta', TRASLADO_RECEPCION: 'Llegó de otra sede', TRASLADO_ANULACION: 'Volvió de un traslado',
}
const SALIDA: Record<string, string> = {
  VENTA: 'Se vendió', MERMA: 'Se dañó o venció', CONSUMO_INTERNO: 'Lo usó la tienda', DEVOLUCION_PROVEEDOR: 'Se devolvió al proveedor',
  TRASLADO_ENVIO: 'Salió a otra sede',
}

/** Qué pasó, en palabras. */
export function quePaso(tipo = '', motivo = '', cantidad = 0): string {
  if (tipo === 'REVERSION') return 'Se corrigió un movimiento'
  if (tipo === 'AJUSTE') return motivo === 'DETERIORO' ? 'Se contó: había dañados' : 'Se contó'
  if (tipo === 'TRANSFERENCIA') return cantidad < 0 ? 'Salió a otro lugar de la sede' : 'Llegó de otro lugar de la sede'
  if (tipo === 'SALIDA') return SALIDA[motivo] ?? 'Salió'
  return INGRESO[motivo] ?? 'Ingresó'
}

const DE_DOCUMENTO = new Set(['VENTA', 'DEVOLUCION_VENTA', 'TRASLADO_ENVIO', 'TRASLADO_RECEPCION', 'TRASLADO_ANULACION'])
/** Lo de una venta o un traslado se corrige desde ahí. */
export const seRevierte = (tipo = '', motivo = '') => tipo !== 'REVERSION' && !DE_DOCUMENTO.has(motivo)
