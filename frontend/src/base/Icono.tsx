const TRAZOS = {
  inicio: 'M4 11l8-7 8 7v8a1 1 0 0 1-1 1h-4v-6H9v6H5a1 1 0 0 1-1-1z',
  ventas: 'M3 4h2l2.5 11h10l2-8H6.2M9 19.5h.01M16 19.5h.01',
  caja: 'M5 10h14v9H5zM8 10V5h8v5M9 14h6',
  tienda: 'M4 9l1.5-5h13L20 9M5 9v11h14V9M4 9h16M10 20v-6h4v6',
  pagos: 'M8 7h8a5 5 0 0 1 0 10H8A5 5 0 0 1 8 7M9 7v10M15 7v10',
  factura: 'M6 3h12v18l-3-2-3 2-3-2-3 2zM9 8h6M9 12h6',
  producto: 'M4 8l8-4 8 4v8l-8 4-8-4zM4 8l8 4 8-4M12 12v8',
  almacen: 'M3 20V9l9-5 9 5v11M7 20v-8h10v8M7 16h10',
  compras: 'M3 6h11v10H3zM14 10h4l3 3v3h-7M7 18.5h.01M17 18.5h.01',
  precio: 'M4 4h8l8 8-8 8-8-8zM8.5 8.5h.01',
  clientes: 'M4 5h16v11H10l-5 4v-4H4zM8 10h8',
  dinero: 'M12 4a8 8 0 1 0 0 16 8 8 0 0 0 0-16M14.5 9.5c-1-1.2-5-1-5 .8 0 2 5 1.2 5 3.4 0 1.8-4 2-5 .6M12 7.5v9',
  personal: 'M9 11a3.5 3.5 0 1 0 0-7 3.5 3.5 0 0 0 0 7M2.5 20c.3-4 3-6 6.5-6s6.2 2 6.5 6M16 4.5a3.5 3.5 0 0 1 0 6M18 14.5c2 .8 3.2 2.7 3.5 5.5',
  planilla: 'M5 4h14v16H5zM9 9h6M9 13h3M15 16h.01',
  reportes: 'M4 20h16M7 16v-5M12 16V6M17 16v-8',
  simulador: 'M12 4v16M7 20h10M5 7h14M5 7l-3 7h6zM19 7l-3 7h6z',
  ajustes: 'M12 9a3 3 0 1 0 0 6 3 3 0 0 0 0-6M12 3v3M12 18v3M3 12h3M18 12h3M5.6 5.6l2.2 2.2M16.2 16.2l2.2 2.2M18.4 5.6l-2.2 2.2M7.8 16.2l-2.2 2.2',
  mas: 'M4 4h6v6H4zM14 4h6v6h-6zM4 14h6v6H4zM14 14h6v6h-6z',
  buscar: 'M11 5a6 6 0 1 0 0 12 6 6 0 0 0 0-12M15.5 15.5L20 20',
  entra: 'M12 19V5M6 11l6-6 6 6',
  sale: 'M12 5v14M6 13l6 6 6-6',
  guardar: 'M6 11h12v9H6zM8.5 11V8a3.5 3.5 0 0 1 7 0v3',
  siguiente: 'M10 6l6 6-6 6',
  cerrar: 'M6 6l12 12M18 6L6 18',
  listo: 'M5 12.5l4.5 4.5L19 7.5',
  salir: 'M10 4H5v16h5M14 8l4 4-4 4M18 12H9',
  planes: 'M4 7l8-4 8 4-8 4zM4 12l8 4 8-4M4 17l8 4 8-4',
  respaldo: 'M9 9h11v11H9zM5 15H4V4h11v1',
  empresa: 'M4 21V5l8-2v18M12 8h8v13M3 21h18M7 8h2M7 12h2M7 16h2M15 12h2M15 16h2',
}

export type NombreIcono = keyof typeof TRAZOS

/** Dibujo que acompaña a un texto: los lectores de pantalla lo ignoran. */
export const Icono = ({ nombre }: { nombre: NombreIcono }) => (
  <svg className="i" viewBox="0 0 24 24" aria-hidden="true"><path d={TRAZOS[nombre]} /></svg>
)
