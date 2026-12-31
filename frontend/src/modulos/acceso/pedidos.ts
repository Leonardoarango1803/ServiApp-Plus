const ESPERA_MS = 60_000

/** Cuándo se pidió el último enlace para cada correo. Dura lo que dure la página abierta. */
const pedidos = new Map<string, number>()
const llave = (correo: string) => correo.trim().toLowerCase()

export const anotarPedido = (correo: string) => void pedidos.set(llave(correo), Date.now())

/** Momento desde el que se puede volver a pedir. Cero si no se pidió. */
export const otroDesde = (correo: string) => {
  const cuando = pedidos.get(llave(correo))
  return cuando === undefined ? 0 : cuando + ESPERA_MS
}
