import { useRef, useState, type ChangeEvent } from 'react'
import { api, datos } from '../../api/cliente'
import { ErrorApi, mensajeDe } from '../../api/errores'
import { Foto } from '../../base/Foto'
import { Fallo } from '../../base/Piezas'
import { useCarga } from '../../base/useCarga'
import { reducir } from './imagen'

const MAXIMO = 5

export function Fotos({ productoId, nombre, editar }: { productoId: string; nombre: string; editar: boolean }) {
  const params = { path: { productoId } }
  const { datos: fotos, error: sinFotos, otra } = useCarga(productoId, () => datos(api.GET('/api/v1/productos/{productoId}/fotos', { params })))
  const [elegida, setElegida] = useState('')
  const [error, setError] = useState('')
  const [ocupado, setOcupado] = useState('')
  const campo = useRef<HTMLInputElement>(null)
  if (sinFotos) return <Fallo error={sinFotos} otra={() => void otra()} />
  const todas = fotos ?? []
  const actual = todas.find((f) => f.id === elegida) ?? todas[0]

  async function hacer(que: string, tarea: () => Promise<unknown>) {
    if (ocupado) return
    setOcupado(que)
    setError('')
    let fallo = ''
    try {
      await tarea()
    } catch (e) {
      fallo = e instanceof ErrorApi || !(e instanceof Error) ? mensajeDe(e) : e.message
    }
    // También si falló: la respuesta pudo perderse con la foto ya guardada.
    await otra()
    setError(fallo)
    setOcupado('')
  }
  function subir(e: ChangeEvent<HTMLInputElement>) {
    const archivos = [...(e.target.files ?? [])].slice(0, MAXIMO - todas.length)
    e.target.value = ''
    if (!archivos.length) return
    void hacer('Subiendo…', async () => {
      for (const archivo of archivos) {
        const foto = await reducir(archivo)
        await datos(api.POST('/api/v1/productos/{productoId}/fotos', { params, body: { archivo: '' },
          bodySerializer: () => { const f = new FormData(); f.append('archivo', foto, 'foto.jpg'); return f } }))
      }
    })
  }
  return (
    <div className="fotos">
      <Foto productoId={productoId} fotoId={actual?.id} nombre={nombre} />
      {todas.length > 1 && (
        <div className="opciones" role="group" aria-label="Fotos">
          {todas.map((f, i) => (
            <button key={f.id} type="button" className="mini" aria-pressed={f === actual} aria-label={`Foto ${i + 1}`} onClick={() => setElegida(f.id!)}>
              <Foto productoId={productoId} fotoId={f.id} nombre={nombre} /></button>
          ))}
        </div>
      )}
      {editar && (
        <div className="opciones juntas">
          {todas.length < MAXIMO && <button type="button" disabled={!!ocupado} onClick={() => campo.current!.click()}>{ocupado || 'Agregar foto'}</button>}
          {actual && actual !== todas[0] && (
            <button type="button" disabled={!!ocupado} onClick={() => void hacer('Guardando…', () => datos(api.PUT('/api/v1/productos/{productoId}/fotos/orden',
              { params, body: { fotos: [actual.id!, ...todas.filter((f) => f !== actual).map((f) => f.id!)] } })))}>Poner primero</button>
          )}
          {actual && (
            <button type="button" disabled={!!ocupado} onClick={() => void hacer('Quitando…', () => datos(api.DELETE('/api/v1/productos/{productoId}/fotos/{fotoId}',
              { params: { path: { productoId, fotoId: actual.id! } } })))}>Quitar foto</button>
          )}
          <input ref={campo} type="file" accept="image/*" multiple hidden aria-label="Elegir fotos" onChange={subir} />
        </div>
      )}
      <p className="error" role="alert">{error}</p>
    </div>
  )
}
