import { useLayoutEffect, useRef, type ReactNode } from 'react'

/** 0: la hoja va a la izquierda. 1: a la derecha. En el celular siempre va abajo. */
export type Lado = 0 | 1
/** Bordes de la hoja: izquierdo y derecho en escritorio; en el celular, solo la altura a la que empieza. */
type Bordes = [number, number]

const DURA_MS = 1000
const esMovil = () => innerWidth <= 860
const quieto = () => matchMedia('(prefers-reduced-motion: reduce)').matches
const suave = (k: number) => (k <= 0 ? 0 : k >= 1 ? 1 : k * k * k * (k * (k * 6 - 15) + 10))
const anchoHoja = () => Math.max(500, Math.min(innerWidth * 0.46, 740))

function meta(lado: Lado): Bordes {
  if (esMovil()) return [Math.round(Math.max(170, Math.min(innerHeight * 0.3, 250))), 0]
  const ancho = anchoHoja()
  return lado ? [innerWidth - ancho, innerWidth + 90] : [-90, ancho]
}

function onda(largo: number, amplitud: number, fase: number, base: number): [number, number][] {
  return Array.from({ length: 37 }, (_, i) => {
    const k = i / 36
    return [base + Math.sin(k * 5.2 + fase) * amplitud + Math.sin(k * 9 + fase * 1.7) * amplitud * 0.35, k * largo]
  })
}

/** Borde ondulado. Se agita con la velocidad. */
function forma(alto: number, [a, b]: Bordes, velocidad: number, fase: number, capa: 0 | 1): string {
  const x = capa ? 1.25 : 1
  const puntos: [number, number][] = esMovil()
    ? [...onda(innerWidth, (9 + velocidad * 26) * x, fase + capa, a - capa * 16).map(([y, k]): [number, number] => [k, y]),
        [innerWidth, alto], [0, alto]]
    : [...onda(alto, (13 + velocidad * 60) * x, fase + capa, a - capa * 20),
        ...onda(alto, (13 + velocidad * 60) * x, fase + capa + 0.6, b + capa * 20).reverse()]
  return `path("M${puntos.map(([px, py]) => `${px.toFixed(1)} ${py.toFixed(1)}`).join('L')}Z")`
}

/** Bordes en el momento `k`, de 0 a 1. En escritorio la hoja se estira y se recoge; en el celular sube y baja. */
function enCamino(a: Bordes, z: Bordes, k: number): Bordes {
  if (esMovil()) {
    const sube = k < 0.45 ? suave(k / 0.45) : 1 - suave((k - 0.45) / 0.55)
    return [a[0] + (z[0] - a[0]) * k - (z[0] + 50) * sube, 0]
  }
  const primero = suave(k / 0.62)
  const segundo = suave((k - 0.38) / 0.62)
  const derecha = z[0] > a[0]
  return [a[0] + (z[0] - a[0]) * (derecha ? segundo : primero), a[1] + (z[1] - a[1]) * (derecha ? primero : segundo)]
}

/** Paisaje a pantalla completa con la hoja que lleva el contenido. Al cambiar de lado, la hoja se desliza. */
export function HojaLiquida({ paisaje, lado, children }: { paisaje: ReactNode; lado: Lado | null; children: ReactNode }) {
  const todo = useRef<HTMLDivElement>(null)
  const hoja = useRef<HTMLDivElement>(null)
  const agua = useRef<HTMLDivElement>(null)
  const contenido = useRef<HTMLElement>(null)
  const bordes = useRef<Bordes | null>(null)

  useLayoutEffect(() => {
    if (lado === null) return
    let cuadro = 0
    let reloj = 0

    const traza = (b: Bordes, velocidad = 0, fase = 1) => {
      bordes.current = b
      const alto = todo.current!.offsetHeight
      hoja.current!.style.clipPath = forma(alto, b, velocidad, fase, 0)
      agua.current!.style.clipPath = forma(alto, b, velocidad, fase, 1)
    }
    const muestra = () => contenido.current!.removeAttribute('data-fluye')
    const termina = () => {
      cancelAnimationFrame(cuadro)
      clearTimeout(reloj)
      cuadro = reloj = 0
      const movil = esMovil()
      todo.current!.style.setProperty(movil ? '--tope' : '--ancho', `${movil ? meta(lado)[0] : anchoHoja()}px`)
      traza(meta(lado))
      muestra()
    }

    const desde = bordes.current
    if (!desde || quieto()) termina()
    else {
      const hasta = meta(lado)
      const inicio = performance.now()
      contenido.current!.setAttribute('data-fluye', '')
      const paso = (t: number) => {
        const k = Math.min(1, Math.max(0, (t - inicio) / DURA_MS))
        if (k === 1) return termina()
        traza(enCamino(desde, hasta, k), Math.sin(Math.PI * k), 1 + k * Math.PI * 2)
        if (k >= 0.45) muestra()
        cuadro = requestAnimationFrame(paso)
      }
      cuadro = requestAnimationFrame(paso)
      // Con la ventana oculta no hay cuadros: la hoja termina igual en su sitio.
      reloj = window.setTimeout(termina, DURA_MS + 500)
    }

    const mira = new ResizeObserver(() => { if (!cuadro) traza(meta(lado)) })
    mira.observe(todo.current!)
    addEventListener('resize', termina)
    return () => {
      cancelAnimationFrame(cuadro)
      clearTimeout(reloj)
      mira.disconnect()
      removeEventListener('resize', termina)
    }
  }, [lado])

  return (
    <div className={lado ? 'portada der' : 'portada'} ref={todo}>
      {paisaje}
      <div className="agua" ref={agua} />
      <div className="hoja" ref={hoja} />
      <main className="lado" ref={contenido}>{children}</main>
    </div>
  )
}
