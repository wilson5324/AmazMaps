// Corre en el telefono, dentro de Zepp: pide los datos a la app AmazMaps del mismo telefono.
const BASE = 'http://127.0.0.1:27466'

async function pedir(traer, ruta) {
  const r = await traer({ url: BASE + ruta, method: 'GET', timeout: 2500 })
  if (r.status !== undefined && r.status !== 200) throw new Error('HTTP ' + r.status)
  return typeof r.body === 'string' ? JSON.parse(r.body) : r.body
}

export const pedirPosicion = (traer, { v = -1, viaje = -1, cruce = -1, mu = 0 }) =>
  pedir(traer, `/pos?v=${v}&viaje=${Math.round(viaje)}&cruce=${Math.round(cruce)}&mu=${mu}`)
export const pedirMapa = (traer) => pedir(traer, '/mapa?reloj=bip5')
export const musica = (traer, { a = '' }) => pedir(traer, `/musica?a=${encodeURIComponent(a)}`)
export const terminar = (traer, { k = '' }) => pedir(traer, `/terminar?k=${encodeURIComponent(k)}`)
