export const MAX_BYTES = 2 * 1024 * 1024
const LADO = 1600
const MINIMO = 200

/** Medidas de la foto reducida. Nulo si es muy pequeña para verse bien. */
export function medidas(ancho: number, alto: number): { ancho: number; alto: number } | null {
  const escala = Math.min(1, LADO / Math.max(ancho, alto))
  const r = { ancho: Math.round(ancho * escala), alto: Math.round(alto * escala) }
  return Math.min(r.ancho, r.alto) < MINIMO ? null : r
}

/** Vuelve a dibujar la foto: queda derecha, liviana y sin los datos que guarda la cámara, como la ubicación. */
export async function reducir(archivo: Blob): Promise<Blob> {
  const foto = await createImageBitmap(archivo, { imageOrientation: 'from-image' })
    .catch(() => { throw new Error('No pudimos abrir esa foto. Prueba con una JPG o PNG.') })
  try {
    const m = medidas(foto.width, foto.height)
    if (!m) throw new Error('La foto es muy pequeña o muy alargada. Usa una de al menos 200 puntos por lado.')
    const lienzo = document.createElement('canvas')
    lienzo.width = m.ancho
    lienzo.height = m.alto
    const c = lienzo.getContext('2d')!
    c.fillStyle = '#fff'
    c.fillRect(0, 0, m.ancho, m.alto)
    c.drawImage(foto, 0, 0, m.ancho, m.alto)
    for (const calidad of [0.85, 0.7, 0.5]) {
      const b = await new Promise<Blob | null>((ok) => lienzo.toBlob(ok, 'image/jpeg', calidad))
      if (b && b.size <= MAX_BYTES) return b
    }
    throw new Error('No pudimos reducir esa foto. Prueba con otra.')
  } finally {
    foto.close()
  }
}
