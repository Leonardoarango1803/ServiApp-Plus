export const correoValido = (correo: string) => /^\S+@\S+\.\S+$/.test(correo.trim())
