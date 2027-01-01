import { useEffect, useState } from 'react'

/** El valor, cuando deja de cambiar. */
export function useDemora<T>(valor: T, ms: number): T {
  const [quieto, setQuieto] = useState(valor)
  useEffect(() => {
    const t = setTimeout(() => setQuieto(valor), ms)
    return () => clearTimeout(t)
  }, [valor, ms])
  return quieto
}
