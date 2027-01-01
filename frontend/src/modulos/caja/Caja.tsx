import { Navigate, Route, Routes } from 'react-router'
import { Mensaje } from '../../base/Mensaje'
import { Pestanas } from '../../base/Piezas'
import { useTrabajo } from '../../marco/trabajo'
import { Cajon } from './Cajon'
import { Cierre } from './Cierre'

export default function Caja() {
  const { puede } = useTrabajo()
  if (!puede('CAJA:VER')) return <Mensaje titulo="No tienes acceso a Caja">Si lo necesitas para tu trabajo, pídelo a quien administra la empresa.</Mensaje>
  return (
    <>
      <Pestanas />
      <Routes>
        <Route index element={<Cajon />} />
        <Route path="cierre" element={puede('CAJA:OPERAR') ? <Cierre /> : <Navigate to="/caja" replace />} />
        <Route path="*" element={<Navigate to="/caja" replace />} />
      </Routes>
    </>
  )
}
