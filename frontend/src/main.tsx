import '@fontsource-variable/figtree'
import './base/estilos.css'
import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { Aplicacion } from './Aplicacion'
import { Barrera } from './base/Barrera'
import { seguirLaHora } from './base/tema'
import { tomarEnlace } from './modulos/acceso/enlace'

tomarEnlace()
seguirLaHora()
createRoot(document.getElementById('raiz')!).render(
  <StrictMode><Barrera><Aplicacion /></Barrera></StrictMode>,
)
