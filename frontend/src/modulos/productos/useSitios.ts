import { useEffect, useRef, useState } from 'react'
import { mensajeDe } from '../../api/errores'
import { useCarga } from '../../base/useCarga'
import { useTrabajo } from '../../marco/trabajo'
import { nombrar, nombreAlmacen, pedirAlmacenes, pedirLugares } from './catalogo'

type Sitio = Awaited<ReturnType<typeof pedirLugares>>

/** Los lugares de la sede, y dónde están esos productos. Sin permiso para ver almacenes, los que se sabe por los productos. */
export function useSitios(ids: readonly string[]) {
  const { sede, puede } = useTrabajo()
  const ver = puede('ALMACENES:VER')
  const { datos: almacenes, error: sinAlmacenes, otra } = useCarga(sede.id, async () => (ver ? pedirAlmacenes(sede.id) : []))
  const [sitios, setSitios] = useState<ReadonlyMap<string, Sitio>>(new Map())
  const [error, setError] = useState('')
  const pidiendo = useRef(new Set<string>())
  const montado = useRef(true)
  useEffect(() => { montado.current = true; return () => { montado.current = false } }, [])
  const faltan = ids.filter((id) => !sitios.has(id))
  useEffect(() => {
    if (error) return
    for (const id of faltan) {
      if (pidiendo.current.has(id)) continue
      pidiendo.current.add(id)
      pedirLugares(id, sede.id).then(
        (s) => { if (montado.current) setSitios((m) => new Map(m).set(id, s)) },
        (e: unknown) => { if (montado.current) setError(mensajeDe(e)) },
      ).finally(() => pidiendo.current.delete(id))
    }
  }, [faltan.join(), error]) // eslint-disable-line

  const opciones = new Map<string, { clave: string; nombre: string; tienda: boolean }>()
  for (const a of almacenes ?? []) opciones.set(a.id!, { clave: a.id!, nombre: nombreAlmacen(a), tienda: a.tipo === 'TIENDA' })
  const tiendaId = (almacenes ?? []).find((a) => a.tipo === 'TIENDA')?.id ?? [...sitios.values()].find((s) => s.tiendaId)?.tiendaId
  if (tiendaId && !opciones.has(tiendaId)) opciones.set(tiendaId, { clave: tiendaId, nombre: 'Tienda', tienda: true })
  for (const id of ids) {
    for (const l of nombrar(sitios.get(id)?.lugares ?? [], almacenes ?? [])) {
      if (!opciones.has(l.clave)) opciones.set(l.clave, { clave: l.clave, nombre: l.nombre, tienda: l.tienda })
    }
  }
  return {
    sitios, tiendaId, opciones: [...opciones.values()],
    listo: almacenes !== null && faltan.length === 0,
    error: sinAlmacenes || error,
    /** Vuelve a leer todo: lo que había pudo cambiar. */
    otra: () => { setError(''); setSitios(new Map()); void otra() },
    hay: (id: string, clave: string) => sitios.get(id)?.lugares.find((l) => l.clave === clave)?.cantidad ?? 0,
  }
}
