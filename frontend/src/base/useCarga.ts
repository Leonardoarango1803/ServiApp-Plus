import { useCallback, useEffect, useRef, useState } from 'react'
import { mensajeDe } from '../api/errores'

/** Pide datos al abrir y cuando cambia la llave. Una respuesta vieja nunca reemplaza a una nueva. */
export function useCarga<T>(llave: string, pedir: () => Promise<T>) {
  const [datos, setDatos] = useState<T | null>(null)
  const [error, setError] = useState('')
  const [cargando, setCargando] = useState(true)
  const turno = useRef(0)
  const ultima = useRef(pedir)
  ultima.current = pedir
  const otra = useCallback(async () => {
    const mio = ++turno.current
    setCargando(true)
    try {
      const d = await ultima.current()
      if (mio !== turno.current) return
      setDatos(d)
      setError('')
    } catch (e) {
      if (mio === turno.current) setError(mensajeDe(e))
    } finally {
      if (mio === turno.current) setCargando(false)
    }
  }, [])
  useEffect(() => {
    void otra()
    return () => { turno.current++ }
  }, [llave, otra])
  return { datos, error, cargando, otra }
}
