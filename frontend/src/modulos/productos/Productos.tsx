import { Navigate, Route, Routes } from 'react-router'
import { Mensaje } from '../../base/Mensaje'
import { Barra, type Pestana } from '../../base/Piezas'
import { useTrabajo } from '../../marco/trabajo'
import { Contar } from './Contar'
import { Ficha } from './Ficha'
import { FichaModelo } from './FichaModelo'
import { Ingresar } from './Ingresar'
import { Lista } from './Lista'
import { Nuevo } from './Nuevo'
import { Pasar } from './Pasar'

const PARTES: [permiso: string, ...Pestana][] = [
  ['INVENTARIO:VER', '/inventario', 'Productos', 'producto'],
  ['INVENTARIO:INGRESAR', '/inventario/ingresar', 'Ingresar', 'entra'],
  ['INVENTARIO:TRANSFERIR', '/inventario/pasar', 'Pasar', 'tienda'],
  ['INVENTARIO:AJUSTAR', '/inventario/contar', 'Contar', 'planilla'],
]

export default function Productos() {
  const { puede } = useTrabajo()
  if (!puede('INVENTARIO:VER')) {
    return <Mensaje titulo="No tienes acceso a Productos">Si lo necesitas para tu trabajo, pídelo a quien administra la empresa.</Mensaje>
  }
  return (
    <>
      <Barra etiqueta="Productos" hijasDe="/inventario"
        partes={PARTES.filter(([permiso]) => puede(permiso)).map(([, ...parte]) => parte)} />
      <Routes>
        <Route index element={<Lista />} />
        <Route path="productos/:id" element={<Ficha />} />
        <Route path="modelos/:id" element={<FichaModelo />} />
        {puede('INVENTARIO:EDITAR') && <Route path="nuevo" element={<Nuevo />} />}
        {puede('INVENTARIO:INGRESAR') && <Route path="ingresar" element={<Ingresar />} />}
        {puede('INVENTARIO:TRANSFERIR') && <Route path="pasar" element={<Pasar />} />}
        {puede('INVENTARIO:AJUSTAR') && <Route path="contar" element={<Contar />} />}
        <Route path="*" element={<Navigate to="/inventario" replace />} />
      </Routes>
    </>
  )
}
