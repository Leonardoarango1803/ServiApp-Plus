import { useRef, useState, type ReactNode } from 'react'
import { Link } from 'react-router'
import { api, datos } from '../../api/cliente'
import { ErrorApi, mensajeDe } from '../../api/errores'
import type { components } from '../../api/esquema'
import { CampoMonto, Fallo } from '../../base/Piezas'
import { aCentimos, aSoles, falta, leerMonto, repartir, texto, vuelto, type Centimos, type Parte } from '../../base/dinero'
import { useCarga } from '../../base/useCarga'
import { useTrabajo } from '../../marco/trabajo'
import { atributo, pedirCajas, pedirLista } from '../caja/caja'
import { destino, type Destino } from '../caja/destino'
import { claveNueva, intentar, parecePendiente, rechazada, seSabeQueNo, VACIA, type Hecha, type Venta } from './venta'

type Cuerpo = components['schemas']['pe.gestion.ventas.web.VentasController.VentaSolicitud']

const enviar = (clave: string, cuerpo: unknown) => datos(api.POST('/api/v1/ventas', {
  params: { header: { 'Idempotency-Key': clave } }, body: cuerpo as Cuerpo }))

const ESPERA_OTRA_MS = 3000

/**
 * Repite un cobro del que no llegó la respuesta. Si se rechaza, la primera pudo estar registrándose todavía: se pregunta
 * otra vez antes de darla por no registrada.
 */
async function repetir(clave: string, cuerpo: unknown) {
  try {
    return await enviar(clave, cuerpo)
  } catch (e) {
    if (!(e instanceof ErrorApi) || parecePendiente(e.estado, e.codigo)) throw e
    await new Promise((r) => setTimeout(r, ESPERA_OTRA_MS))
    return enviar(clave, cuerpo)
  }
}

/** Envía el cobro guardado, el mismo las veces que haga falta, y dice en qué quedó. */
function useEnvio(cambiar: (f: (v: Venta) => Venta) => void, alTerminar: (h: Hecha) => void, comprobando = false) {
  const { sede, puede, codigos } = useTrabajo()
  const enCurso = useRef(false)
  const [ocupado, setOcupado] = useState(false)
  async function mandar(intento: { clave: string; cuerpo: unknown }, cambio: Centimos | null, alFallar: (e: unknown, seSabe: boolean) => void) {
    if (enCurso.current) return
    enCurso.current = true
    setOcupado(true)
    const pedido = (intento.cuerpo as Cuerpo).comprobante
    try {
      const v = await (comprobando ? repetir : enviar)(intento.clave, intento.cuerpo)
      let comprobante: string | undefined
      let sinEmitir: string | undefined
      if (codigos.includes('FACTURACION') && puede('VENTAS:VER')) {
        // La venta ya está hecha: si esto falla, solo no se ve el número del comprobante.
        const fila = await datos(api.GET('/api/v1/ventas/busqueda', { params: { query: { numero: String(v.numero), sedeId: sede.id } } }))
          .catch(() => null)
        comprobante = fila?.comprobante
        if (fila && !comprobante && pedido && pedido !== 'NINGUNO') sinEmitir = pedido.toLowerCase()
      }
      alTerminar({ numero: v.numero ?? 0, total: aCentimos(v.total ?? 0), vuelto: cambio, aviso: v.aviso, comprobante, sinEmitir })
    } catch (e) {
      const seSabe = e instanceof ErrorApi && (comprobando ? !parecePendiente(e.estado, e.codigo) : seSabeQueNo(e.estado, e.codigo))
      if (seSabe) cambiar(rechazada)
      alFallar(e, seSabe)
    } finally {
      enCurso.current = false
      setOcupado(false)
    }
  }
  return { mandar, ocupado }
}

const DEL_CLIENTE = new Set(['CLIENTE_SIN_RUC', 'COMPRADOR_REQUERIDO', 'FACTURA_NO_PERMITIDA', 'CLIENTE_OBLIGATORIO', 'LIMITE_CREDITO'])
const CAMBIO_EL_TOTAL = new Set(['PAGO_INCOMPLETO', 'PAGO_EXCEDE_TOTAL', 'PRECIOS_CAMBIARON'])
const COMPROBANTES = [['BOLETA', 'Boleta'], ['FACTURA', 'Factura'], ['NINGUNO', 'Sin comprobante']] as const
const BILLETES = [1000, 2000, 5000, 10000, 20000]

const llaveCaja = (sedeId: string) => `serviapp.caja/${sedeId}/${new Date().toDateString()}`

export function Cobro({ venta, total, alDia, error, recalcular, cambiar, cliente, alEnviar, alTerminar, alVolver }: {
  venta: Venta; total: Centimos; alDia: boolean; error?: string; recalcular: () => void
  cambiar: (f: (v: Venta) => Venta) => void; cliente: (bloqueado?: boolean) => ReactNode
  /** Mientras espera la respuesta la venta no se toca, pero todavía no es una venta sin respuesta. */
  alEnviar: (enviando: boolean) => void; alTerminar: (h: Hecha) => void; alVolver: () => void
}) {
  const { sesion, sede, puede, codigos } = useTrabajo()
  const [partes, setPartes] = useState<Parte[]>([])
  const [recibido, setRecibido] = useState('')
  const [comprobante, setComprobante] = useState('')
  const [elegida, setElegida] = useState(() => sessionStorage.getItem(llaveCaja(sede.id)))
  const [fallo, setFallo] = useState<{ codigo: string; mensaje: string } | null>(null)
  const { mandar, ocupado } = useEnvio(cambiar, alTerminar)
  const verCaja = codigos.includes('CAJA') && puede('CAJA:VER')
  const { datos: listos, error: sinMedios, otra } = useCarga(sede.id, async () => {
    const [medios, cajas] = await Promise.all([pedirLista('MEDIO_PAGO'), verCaja ? pedirCajas(sede.id) : null])
    // El descuento por planilla necesita elegir al empleado, y el pago en línea no es de la tienda.
    return { medios: medios.filter((m) => !atributo(m, 'planilla') && !atributo(m, 'enLinea')), cajas }
  })
  if (sinMedios) return <Fallo error={sinMedios} otra={() => void otra()} />
  if (!listos) return <p role="status" className="tenue">Abriendo…</p>

  const donde: Destino = listos.cajas ? destino(listos.cajas, sesion.personaId, elegida) : { tipo: 'caja' }
  const medio = (codigo: string) => listos.medios.find((m) => m.codigo === codigo)!
  const pagos = repartir(total, partes)
  const pendiente = falta(total, pagos)
  const efectivo = pagos.filter((p) => atributo(medio(p.medio), 'efectivo')).reduce((s, p) => s + p.monto, 0)
  const entregado = recibido.trim() ? leerMonto(recibido) : null
  const cambio = entregado === null ? null : vuelto(efectivo, entregado)
  const malRecibido = efectivo > 0 && recibido.trim() !== '' && cambio === null
  const sinCliente = !venta.cliente && pagos.some((p) => p.monto > 0 && atributo(medio(p.medio), 'aCuenta'))
  const sinCaja = efectivo > 0 && (donde.tipo === 'elegir' || donde.tipo === 'ninguna')
  const malEscrito = (p: Parte) => !!p.escrito?.trim() && leerMonto(p.escrito) === null
  const puedeConfirmar = alDia && !ocupado && partes.length > 0 && !partes.some(malEscrito) && pendiente === 0 && !malRecibido && !sinCliente && !sinCaja

  function alternar(codigo: string) {
    setFallo(null)
    setPartes(partes.some((p) => p.medio === codigo)
      ? partes.filter((p) => p.medio !== codigo).map((p, _, x) => (x.length === 1 ? { ...p, escrito: null } : p))
      : [...partes, { medio: codigo, escrito: null }])
  }

  function confirmar() {
    if (!puedeConfirmar) return
    setFallo(null)
    const cuerpo: Cuerpo = {
      sedeId: sede.id,
      lineas: venta.lineas.map(({ productoId, cantidad }) => ({ productoId, cantidad })),
      // Una promoción puede dejar el total en 0, y el backend pide al menos un medio.
      pagos: (total === 0 ? pagos.slice(0, 1) : pagos.filter((p) => p.monto > 0)).map((p) => ({ medioPago: p.medio, monto: aSoles(p.monto) })),
      ...(venta.cliente ? { clienteId: venta.cliente.id } : {}),
      ...(efectivo > 0 && donde.tipo === 'caja' && donde.cajaId ? { cajaId: donde.cajaId } : {}),
      ...(comprobante ? { comprobante } : {}),
    }
    // Queda guardado antes de enviarlo: si se corta o se recarga, se repite este mismo.
    const intento = { clave: claveNueva(), cuerpo }
    cambiar((v) => intentar(v, intento.cuerpo, intento.clave))
    alEnviar(true)
    void mandar(intento, efectivo > 0 ? cambio : null, (e, seSabe) => {
      alEnviar(false)
      if (!seSabe) return
      const codigo = e instanceof ErrorApi ? e.codigo : ''
      const nuevo = CAMBIO_EL_TOTAL.has(codigo)
      setFallo({ codigo, mensaje: nuevo ? 'Cambió un precio o una promoción. Este es el total nuevo: revísalo y confirma otra vez.' : mensajeDe(e) })
      if (nuevo) { setPartes(partes.map((p) => ({ ...p, escrito: null }))); setRecibido('') }
      recalcular()
      void otra()
    })
  }

  return (
    <div className="cobro">
      {cliente(ocupado)}
      {fallo && DEL_CLIENTE.has(fallo.codigo) && <p className="error" role="alert">{fallo.mensaje}</p>}
      {sinCliente && <p className="error" role="status">Para dejar una parte a cuenta, elige al cliente.</p>}
      <p className={`grande${alDia ? '' : ' viejo'}`} aria-live="polite">{texto(total)}</p>
      {error && <Fallo error={error} otra={recalcular} />}
      <div className="opciones juntas" role="group" aria-label="Medios de pago">
        {listos.medios.map((m) => (
          <button key={m.codigo} type="button" aria-pressed={partes.some((p) => p.medio === m.codigo)}
            disabled={ocupado || (atributo(m, 'efectivo') && donde.tipo === 'ninguna')} onClick={() => alternar(m.codigo!)}>{m.nombre}</button>
        ))}
      </div>
      {donde.tipo === 'ninguna' && (
        <p className="nota">Para cobrar en efectivo hace falta una caja abierta.{' '}
          {puede('CAJA:OPERAR') && <Link className="enlace" to="/caja">Abrir una caja</Link>}</p>
      )}
      {donde.tipo === 'aparte' && efectivo > 0 && <p className="nota">No tienes una caja abierta. El efectivo quedará anotado fuera de caja.</p>}
      {donde.tipo === 'elegir' && efectivo > 0 && (
        <div className="opciones juntas" role="group" aria-label="¿A qué caja va el efectivo?">
          <p>¿A qué caja va el efectivo?</p>
          {donde.cajas.map((c) => (
            <button key={c.id} type="button" onClick={() => { sessionStorage.setItem(llaveCaja(sede.id), c.id!); setElegida(c.id!) }}>{c.nombre}</button>
          ))}
        </div>
      )}
      {partes.length > 1 && partes.map((p, i) => (
        <CampoMonto key={p.medio} etiqueta={medio(p.medio).nombre ?? p.medio}
          valor={p.escrito ?? aSoles(pagos[i]!.monto).toFixed(2)}
          error={malEscrito(p) ? 'Escríbelo sin separar los miles, por ejemplo 1000.50.' : undefined}
          alCambiar={(v) => setPartes(partes.map((x) => (x.medio === p.medio ? { ...x, escrito: v } : x)))} />
      ))}
      {efectivo > 0 && !sinCaja && (
        <>
          <CampoMonto etiqueta="Recibido en efectivo" valor={recibido} alCambiar={setRecibido}
            ayuda={malRecibido ? `Tiene que ser al menos ${texto(efectivo)}.` : 'Opcional. Sirve para calcular el vuelto.'} />
          <div className="opciones juntas" role="group" aria-label="Billetes">
            {BILLETES.filter((b) => b > efectivo).slice(0, 3).map((b) => (
              <button key={b} type="button" onClick={() => setRecibido(aSoles(b).toFixed(2))}>{texto(b)}</button>
            ))}
          </div>
          {cambio !== null && cambio > 0 && <p className="vuelto" role="status"><span>Vuelto</span><b>{texto(cambio)}</b></p>}
        </>
      )}
      {codigos.includes('FACTURACION') && (
        <div className="opciones juntas" role="group" aria-label="Comprobante">
          {COMPROBANTES.map(([c, nombre]) => (
            <button key={c} type="button" aria-pressed={comprobante === c} disabled={ocupado}
              onClick={() => { setComprobante(comprobante === c ? '' : c); setFallo(null) }}>{nombre}</button>
          ))}
        </div>
      )}
      {fallo && !DEL_CLIENTE.has(fallo.codigo) && <p className="error" role="alert">{fallo.mensaje}</p>}
      <div className="total">
        {pendiente !== 0 && <p role="status"><span>{pendiente > 0 ? 'Falta' : 'Sobra'}</span><b>{texto(Math.abs(pendiente))}</b></p>}
        <button type="button" className="boton" disabled={!puedeConfirmar} onClick={confirmar}>{ocupado ? 'Registrando…' : 'Confirmar'}</button>
        <button type="button" className="linea" disabled={ocupado} onClick={alVolver}>Volver a la venta</button>
      </div>
    </div>
  )
}

/** El cobro se envió y no hubo respuesta. Solo se puede repetir el mismo. */
export function SinRespuesta({ venta, cambiar, alTerminar, alRechazo }: {
  venta: Venta; cambiar: (f: (v: Venta) => Venta) => void; alTerminar: (h: Hecha) => void; alRechazo: (mensaje: string) => void
}) {
  const { puede } = useTrabajo()
  const { mandar, ocupado } = useEnvio(cambiar, alTerminar, true)
  const [fallo, setFallo] = useState<{ mensaje: string; trabada: boolean } | null>(null)
  const [descartando, setDescartando] = useState(false)
  const respondidas = useRef(0)
  const comprobar = () => {
    setFallo(null)
    void mandar(venta.intento!, null, (e, seSabe) => {
      if (seSabe) alRechazo(`La venta no se registró. ${mensajeDe(e)}`)
      else {
        const respondio = e instanceof ErrorApi && e.estado >= 400
        if (respondio) respondidas.current++
        setFallo({ mensaje: mensajeDe(e), trabada: respondio && (e.codigo === 'ERROR_INTERNO' || respondidas.current >= 3) })
      }
    })
  }
  return (
    <div className="cobro">
      <p>No llegó la respuesta y no sabemos si la venta quedó registrada. Compruébala antes de seguir: no se registrará dos veces.</p>
      <ul className="lineas">
        {venta.lineas.map((l) => <li key={l.productoId}><b>{l.nombre}</b><span>{l.cantidad}</span></li>)}
      </ul>
      <p className="error" role="alert">{fallo?.mensaje}</p>
      <div className="total">
        <button type="button" className="boton" disabled={ocupado} onClick={comprobar}>{ocupado ? 'Comprobando…' : 'Comprobar la venta'}</button>
        {/* Si siempre falla con esta venta, la caja no puede quedar trabada. */}
        {fallo?.trabada && (
          <>
            <p className="tenue chico">Si sigue fallando, {puede('VENTAS:VER') ? 'mira en Ventas si aparece' : 'pregunta si aparece en Ventas'} y luego empieza otra.</p>
            {descartando
              ? <button type="button" className="linea" disabled={ocupado} onClick={() => cambiar(() => VACIA)}>Ya la busqué, descartar</button>
              : <button type="button" className="linea" disabled={ocupado} onClick={() => setDescartando(true)}>Descartar y empezar otra</button>}
          </>
        )}
      </div>
    </div>
  )
}

export const Registrada = ({ hecha, alSeguir }: { hecha: Hecha; alSeguir: () => void }) => (
  <div className="cobro">
    <p>Venta número <b>{hecha.numero}</b>{hecha.comprobante && <>, comprobante <b>{hecha.comprobante}</b></>}</p>
    <p className="grande">{texto(hecha.total)}</p>
    {hecha.vuelto !== null && hecha.vuelto > 0 && <p className="vuelto"><span>Vuelto</span><b>{texto(hecha.vuelto)}</b></p>}
    {hecha.sinEmitir && <p className="nota">La {hecha.sinEmitir} todavía no se emitió. Avisa a quien lleva la facturación.</p>}
    {hecha.aviso && <p className="nota">{hecha.aviso}</p>}
    <div className="total"><button type="button" className="boton" onClick={alSeguir}>Nueva venta</button></div>
  </div>
)
