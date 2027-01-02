import { Navigate, Route, Routes } from 'react-router'
import { Mensaje } from '../../base/Mensaje'
import { Pestanas } from '../../base/Piezas'
import { useTrabajo } from '../../marco/trabajo'
import { Lista } from './Lista'
import { Deudor } from './Deudor'
import { PorCobrar } from './PorCobrar'
import { Vender } from './Vender'

const SinPermiso = () => (
  <Mensaje titulo="No tienes acceso a Ventas">Si lo necesitas para tu trabajo, pídelo a quien administra la empresa.</Mensaje>
)

export default function Ventas() {
  const { puede } = useTrabajo()
  const ver = puede('VENTAS:VER')
  const cobra = puede('VENTAS:CUENTAS') || puede('VENTAS:COBRAR')
  return (
    <>
      <Pestanas />
      <Routes>
        <Route index element={puede('VENTAS:CREAR') ? <Vender /> : ver ? <Navigate to="/ventas/lista" replace /> : cobra ? <Navigate to="/ventas/por-cobrar" replace /> : <SinPermiso />} />
        <Route path="lista" element={ver ? <Lista /> : <SinPermiso />} />
        <Route path="por-cobrar" element={cobra ? <PorCobrar /> : <SinPermiso />} />
        <Route path="por-cobrar/:clienteId" element={cobra ? <Deudor /> : <SinPermiso />} />
        <Route path="*" element={<Navigate to="/ventas" replace />} />
      </Routes>
    </>
  )
}
