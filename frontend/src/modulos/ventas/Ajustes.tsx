import { useId, useState, type FormEvent } from 'react'
import { Dialogo } from '../../base/Dialogo'
import { CampoMonto } from '../../base/Piezas'
import { aSoles, leerMonto, texto, type Centimos } from '../../base/dinero'

/** Descontar un monto de una línea. */
export function Rebajar({ nombre, importe, pierde, rebaja, alAplicar, alCerrar }: {
  nombre: string; importe: Centimos; pierde?: string; rebaja?: Centimos; alAplicar: (r: Centimos) => void; alCerrar: () => void
}) {
  const [escrito, setEscrito] = useState(rebaja ? aSoles(rebaja).toFixed(2) : '')
  const r = leerMonto(escrito)
  const mal = escrito.trim() && (r === null || r <= 0) ? 'Escríbelo sin separar los miles, por ejemplo 5.50.'
    : r !== null && r > importe ? `No puede pasar de ${texto(importe)}.` : ''
  const vale = r !== null && r > 0 && !mal
  return (
    <Dialogo titulo={`Rebajar ${nombre}`} alCerrar={alCerrar}>
      <form className="formulario" onSubmit={(e) => { e.preventDefault(); if (vale) alAplicar(r) }}>
        <CampoMonto etiqueta="¿Cuánto se descuenta?" valor={escrito} alCambiar={setEscrito} error={mal || undefined} enfocar />
        <div className="opciones juntas" role="group" aria-label="Porcentajes">
          {[5, 10, 20].map((p) => <button key={p} type="button" onClick={() => setEscrito(aSoles(Math.round(importe * p / 100)).toFixed(2))}>{p} %</button>)}
        </div>
        <p role="status">{texto(importe)} {vale && <>queda en <b>{texto(importe - r)}</b></>}</p>
        {pierde && <p className="nota">Esta rebaja reemplaza {pierde}. No se suman.</p>}
        <button className="boton" disabled={!vale}>Aplicar</button>
      </form>
    </Dialogo>
  )
}

const MOTIVOS: Record<string, string> = {
  NO_EXISTE: 'ese cupón no existe', INACTIVO: 'está desactivado', NO_VIGENTE: 'todavía no empieza', VENCIDO: 'ya venció',
  AGOTADO: 'ya se usó todas las veces', SIN_LINEAS_APLICABLES: 'solo sirve para productos sin promoción',
}
export const porQueNo = (motivo?: string, falta?: string) =>
  (motivo === 'MONTO_MINIMO' ? `faltan ${falta ?? ''} para poder usarlo` : MOTIVOS[motivo ?? ''] ?? 'no se puede usar en esta venta')

export function PonerCupon({ alAplicar, alCerrar }: { alAplicar: (codigo: string) => void; alCerrar: () => void }) {
  const id = useId()
  const [codigo, setCodigo] = useState('')
  const enviar = (e: FormEvent) => { e.preventDefault(); if (codigo.trim()) alAplicar(codigo.trim().toUpperCase()) }
  return (
    <Dialogo titulo="Agregar cupón" alCerrar={alCerrar}>
      <form className="formulario" onSubmit={enviar}>
        <div className="campo"><label htmlFor={id}>Código</label>
          <input id={id} data-enfocar autoComplete="off" autoCapitalize="characters" maxLength={40} value={codigo} onChange={(e) => setCodigo(e.target.value)} /></div>
        <button className="boton" disabled={!codigo.trim()}>Aplicar</button>
      </form>
    </Dialogo>
  )
}
