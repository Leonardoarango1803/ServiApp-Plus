import { createContext, useContext, useEffect, useLayoutEffect, useRef, useState, type ReactNode } from 'react'
import { Outlet } from 'react-router'
import { Fotocheck, type DatosFotocheck } from '../../base/Fotocheck'
import { HojaLiquida, type Lado } from '../../base/HojaLiquida'
import { Logo } from '../../base/Logo'
import { Paisaje } from '../../base/Paisaje'

interface Escena { abiertos: number; lado: Lado; fotocheck?: DatosFotocheck | undefined }

const igual = (a: Escena | null, b: Escena) => JSON.stringify(a) === JSON.stringify(b)

const Cambiar = createContext<(e: Escena) => boolean>(() => false)

/** Fondo común de las pantallas anteriores al inicio. No se rehace al pasar de una a otra: la hoja se desliza. */
export function Escenario() {
  const [escena, setEscena] = useState<Escena | null>(null)
  const iniciada = useRef(false)
  // Dice si ya había otra pantalla antes.
  const [cambiar] = useState(() => (e: Escena) => {
    const antes = iniciada.current
    iniciada.current = true
    setEscena((a) => (igual(a, e) ? a : e))
    return antes
  })
  return (
    <Cambiar value={cambiar}>
      <HojaLiquida lado={escena?.lado ?? null} paisaje={<>
        <Paisaje abiertos={escena?.abiertos ?? 0} />
        {escena?.fotocheck && <Fotocheck {...escena.fotocheck} />}
      </>}>
        <div className="firma"><Logo />ServiApp Plus</div>
        <Outlet />
      </HojaLiquida>
    </Cambiar>
  )
}

/** Contenido de una pantalla: cuántos locales están abiertos, de qué lado va la hoja y qué cuelga del cielo. */
export function Portada({ abiertos, lado = 0, fotocheck, children }: {
  abiertos: number; lado?: Lado; fotocheck?: DatosFotocheck; children: ReactNode
}) {
  const cambiar = useContext(Cambiar)
  const seccion = useRef<HTMLElement>(null)
  const habiaOtra = useRef(false)
  // Sin lista de dependencias: el fotocheck es un objeto nuevo cada vez, y la escena solo cambia si cambia lo que dice.
  useLayoutEffect(() => { habiaOtra.current = cambiar({ abiertos, lado, fotocheck }) || habiaOtra.current })
  // Al pasar de una pantalla a otra, el foco va al título para que el teclado y el lector sigan desde ahí.
  useEffect(() => {
    if (habiaOtra.current) seccion.current?.querySelector('h1')?.focus({ preventScroll: true })
  }, [])
  return <section ref={seccion}>{children}</section>
}
