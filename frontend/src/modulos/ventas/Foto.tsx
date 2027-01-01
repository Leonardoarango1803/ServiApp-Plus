import { useEffect, useRef, useState, type CSSProperties } from 'react'
import { gestor } from '../../api/cliente'

const MAXIMO = 200
/** Siempre el mismo color para el mismo producto. */
const tono = (nombre: string) => [...nombre].reduce((s, c) => (s * 31 + c.charCodeAt(0)) % 360, 7)
const guardadas = new Map<string, Blob>()

async function traer(productoId: string, fotoId: string): Promise<Blob | null> {
  const ya = guardadas.get(fotoId)
  if (ya) return ya
  const r = await gestor.pedir(new Request(new URL(`/api/v1/productos/${productoId}/fotos/${fotoId}`, location.origin))).catch(() => null)
  if (!r?.ok) return null
  const b = await r.blob()
  if (guardadas.size >= MAXIMO) guardadas.delete(guardadas.keys().next().value!)
  guardadas.set(fotoId, b)
  return b
}

/** Foto del producto, que se pide al acercarse a la pantalla. Sin foto, su inicial. */
export function Foto({ productoId, fotoId, nombre }: { productoId?: string; fotoId?: string; nombre: string }) {
  const ref = useRef<HTMLSpanElement>(null)
  const [url, setUrl] = useState('')
  useEffect(() => {
    if (!productoId || !fotoId) return
    let vigente = true
    let mia = ''
    const o = new IntersectionObserver((e) => {
      if (!e.some((x) => x.isIntersecting)) return
      o.disconnect()
      void traer(productoId, fotoId).then((b) => { if (b && vigente) setUrl(mia = URL.createObjectURL(b)) })
    }, { rootMargin: '200px' })
    o.observe(ref.current!)
    return () => { vigente = false; o.disconnect(); setUrl(''); if (mia) URL.revokeObjectURL(mia) }
  }, [productoId, fotoId])
  return <span ref={ref} className="foto" aria-hidden="true" style={{ '--tono': tono(nombre) } as CSSProperties}>{url ? <img src={url} alt="" /> : nombre.slice(0, 1).toUpperCase()}</span>
}
