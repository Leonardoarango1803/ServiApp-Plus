import type { ReactNode } from 'react'
import { HojaLiquida } from '../../base/HojaLiquida'
import { Logo } from '../../base/Logo'
import { Paisaje } from '../../base/Paisaje'

/** Fondo común de las pantallas anteriores al inicio. */
export const Portada = ({ abiertos, children }: { abiertos: number; children: ReactNode }) => (
  <HojaLiquida paisaje={<Paisaje abiertos={abiertos} />}>
    <div className="firma"><Logo />ServiApp Plus</div>
    <section>{children}</section>
  </HojaLiquida>
)
