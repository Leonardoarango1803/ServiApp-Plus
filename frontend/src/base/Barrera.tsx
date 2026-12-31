import { Component, type ReactNode } from 'react'

/** Si una pantalla falla al dibujarse, lo dice en vez de dejar la página en blanco. */
export class Barrera extends Component<{ children: ReactNode }, { fallo: boolean }> {
  override state = { fallo: false }

  static getDerivedStateFromError() {
    return { fallo: true }
  }

  override render() {
    if (!this.state.fallo) return this.props.children
    return (
      <main className="centro" role="alert">
        <section className="mensaje vidrio">
          <h1>Algo salió mal</h1>
          <p className="tenue">La pantalla no se pudo mostrar. Vuelve a cargarla para continuar.</p>
          <button type="button" className="boton" onClick={() => location.reload()}>Cargar otra vez</button>
        </section>
      </main>
    )
  }
}
