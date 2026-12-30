import { useLayoutEffect, useRef, type ReactNode } from 'react'

const esMovil = () => innerWidth <= 860

function onda(largo: number, amplitud: number, fase: number, base: number): [number, number][] {
  return Array.from({ length: 37 }, (_, i) => {
    const k = i / 36
    return [base + Math.sin(k * 5.2 + fase) * amplitud + Math.sin(k * 9 + fase * 1.7) * amplitud * 0.35, k * largo]
  })
}

/** Borde ondulado: a la derecha del formulario en escritorio y por arriba en el celular. */
function forma(alto: number, ancho: number, capa: 0 | 1): string {
  const fase = 1 + capa
  const puntos: [number, number][] = esMovil()
    ? [...onda(innerWidth, capa ? 11.25 : 9, fase, ancho - capa * 16).map(([y, x]): [number, number] => [x, y]),
        [innerWidth, alto], [0, alto]]
    : [[-90, 0], ...onda(alto, capa ? 16.25 : 13, fase + 0.6, ancho + capa * 20), [-90, alto]]
  return `path("M${puntos.map(([x, y]) => `${x.toFixed(1)} ${y.toFixed(1)}`).join('L')}Z")`
}

/** Paisaje a pantalla completa con la hoja que lleva el contenido. */
export function HojaLiquida({ paisaje, children }: { paisaje: ReactNode; children: ReactNode }) {
  const todo = useRef<HTMLDivElement>(null)
  const hoja = useRef<HTMLDivElement>(null)
  const agua = useRef<HTMLDivElement>(null)

  useLayoutEffect(() => {
    const dibuja = () => {
      const e = todo.current
      if (!e || !hoja.current || !agua.current) return
      // En escritorio es el ancho de la hoja; en el celular, la altura a la que empieza.
      const medida = esMovil()
        ? Math.round(Math.max(170, Math.min(innerHeight * 0.3, 250)))
        : Math.max(500, Math.min(innerWidth * 0.46, 740))
      e.style.setProperty(esMovil() ? '--tope' : '--ancho', `${medida}px`)
      const alto = e.offsetHeight
      hoja.current.style.clipPath = forma(alto, medida, 0)
      agua.current.style.clipPath = forma(alto, medida, 1)
    }
    dibuja()
    const mira = new ResizeObserver(dibuja)
    mira.observe(todo.current!)
    addEventListener('resize', dibuja)
    return () => {
      mira.disconnect()
      removeEventListener('resize', dibuja)
    }
  }, [])

  return (
    <div className="portada" ref={todo}>
      {paisaje}
      <div className="agua" ref={agua} />
      <div className="hoja" ref={hoja} />
      <main className="lado">{children}</main>
    </div>
  )
}
