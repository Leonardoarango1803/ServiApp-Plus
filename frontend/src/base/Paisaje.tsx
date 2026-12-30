/** Locales de la calle: posición, alto y color de cada uno. */
const LOCALES = [
  [8, 92, '#e8684a'], [112, 122, '#f2b544'], [216, 80, '#4fa883'],
  [320, 136, '#5b8fe0'], [424, 98, '#e27c98'], [528, 116, '#9a83dc'],
] as const

const ESTRELLAS = Array.from({ length: 46 }, (_, i) =>
  <circle key={i} cx={(i * 311) % 1440} cy={(i * 67) % 150} r={1 + (i % 3) * 0.5} />)

function Local({ x, alto, color, abierto }: { x: number; alto: number; color: string; abierto: boolean }) {
  const y = 234 - alto
  const muro = abierto ? '#fff6e8' : 'var(--off)'
  const vidrio = abierto ? '#ffd978' : 'var(--off2)'
  const acento = abierto ? color : 'var(--off2)'
  return (
    <g className="local">
      <rect x={x} y={y} width="98" height={alto} rx="5" fill={muro} />
      <path d={`M${x + 80} ${y}h13a5 5 0 0 1 5 5v${alto - 5}h-18z`} fill={abierto ? '#ecd9c0' : 'var(--off2)'} />
      <rect x={x - 3} y={y - 5} width="104" height="9" rx="4" fill={acento} />
      {alto > 95 && [14, 48].map((dx) =>
        <rect key={dx} x={x + dx} y={y + 16} width="22" height={alto - 86} rx="3" fill={vidrio} />)}
      <rect x={x + 10} y="192" width="40" height="26" rx="3" fill={vidrio} />
      <rect x={x + 58} y="190" width="20" height="44" rx="3" fill={acento} />
      {abierto
        ? <>
            {[0, 1, 2, 3, 4, 5].map((k) =>
              <path key={k} d={`M${x - 2 + k * 17} 172h17v11a8.5 8.5 0 0 1-17 0z`} fill={k % 2 ? '#fff' : color} />)}
            <path d={`M${x + 10} 234l-8 9h56l-8-9z`} fill="#ffd978" opacity=".35" />
          </>
        : <rect x={x} y="172" width="98" height="5" fill="var(--off2)" />}
    </g>
  )
}

/** Cielo, cerros, sol y calle. Los colores los pone el momento del día. */
export const Paisaje = ({ abiertos }: { abiertos: number }) => (
  <div className="escena" aria-hidden="true">
    <svg className="lejos" viewBox="0 0 1440 340" preserveAspectRatio="none">
      <g className="estrellas" fill="#fff">{ESTRELLAS}</g>
      <path d="M0 150C170 70 300 90 450 150S760 40 960 110s330 30 480-20v250H0z" fill="var(--h1)" />
    </svg>
    <svg className="cerca" viewBox="0 0 1440 260" preserveAspectRatio="none">
      <path d="M0 90C220 10 420 40 640 100s500-70 800-20v180H0z" fill="var(--h2)" />
      <path d="M0 170c300-70 560-50 820-20s420 0 620-40v150H0z" fill="var(--h3)" />
    </svg>
    <div className="sol" />
    <svg className="calle" viewBox="0 0 640 250">
      {LOCALES.map(([x, alto, color], i) =>
        <Local key={x} x={x} alto={alto} color={color} abierto={i < abiertos} />)}
      <rect y="234" width="640" height="3" rx="1.5" fill="var(--off2)" />
    </svg>
  </div>
)
