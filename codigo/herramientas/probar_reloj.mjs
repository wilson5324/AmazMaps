// Prueba de la pagina del Active Max con pantalla, sensores y telefono simulados. No prueba el Bluetooth.
// Uso (desde reloj): node ../herramientas/probar_reloj.mjs r0.jsonl salida.json   (r0.jsonl lo crea RecorridoTest)
import { existsSync, readFileSync, writeFileSync } from 'fs'
const X = 25, t0 = Date.now(); let salto = 0
const ahora = () => t0 + (Date.now() - t0) * X + salto, esperar = (ms) => new Promise((r) => setTimeout(r, ms / X))
const Fecha = class extends Date { static now() { return ahora() } }, tiempo = (f, ms = 0) => setTimeout(f, ms / X)
const exige = (c, m) => { if (!c) throw Error(m) }

// Telefono
const lineas = readFileSync(process.argv[2], 'utf8').trim().split('\n').map((l) => JSON.parse(l)), datos = lineas.filter((l) => l.mapa && l.pos.e === 'ok')
let modo = 'sin_ruta', ajustes = { s: 15, m: 'clasico' }, id = 0, n = 0, clave = 't1'
const request = async ({ method, params }) => {
  await new Promise((r) => setTimeout(r, 200 / X))
  if (modo === 'cortado') throw Error('sin bluetooth')
  if (method === 'terminar') { exige(params.k === clave, 'clave'); modo = 'sin_ruta'; return { ok: 1 } }
  if (method === 'mapa') { if (modo !== 'ok') return { id: -1 }; n++; return { ...datos[n % datos.length].mapa, id: ++id } }
  if (modo !== 'ok') return { e: modo, ...ajustes }
  return { ...datos[n % datos.length].pos, k: clave, n: params.v === id ? 0 : 1, ...ajustes }
}

// Reloj
const nombre = new Proxy({}, { get: (_, p) => p }), A = 'assets/default.r/'
let vivos = [], trazos = [], brillo = [], bajar = [], alCambiar = null, encendida = 1, vibra = 0
const mirar = (o) => { if (o.src) exige(existsSync(A + o.src), 'falta ' + o.src); for (const v of Object.values(o)) exige(v !== undefined && !Number.isNaN(v), 'valor invalido ' + JSON.stringify(o)) }
const createWidget = (t, o) => { mirar(o); const w = { t, ...o, visible: true }; vivos.push(w)
  const f = { setProperty: (p, v) => { if (p === 'VISIBLE') w.visible = v; else { mirar(v); Object.assign(w, v) } }, addEventListener: (e, g) => { Object.defineProperty(w, 'toque', { value: g }) } }
  if (t === 'CANVAS') { let p = {}
    f.setPaint = (v) => { p = v }; f.drawRect = (v) => { mirar(v); if (v.y1 === 0 && v.y2 === 480) trazos = []; trazos.push({ q: 'rect', ...v }) }
    f.drawLine = (v) => { mirar(v); trazos.push({ q: 'linea', w: p.line_width, ...v }) }; f.drawCircle = (v) => { mirar(v); trazos.push({ q: 'circulo', ...v }) }; f.drawPoly = (v) => trazos.push({ q: 'poli', ...v }) }
  for (const k in f) Object.defineProperty(w, k, { value: f[k] }); return w }
const mundo = { createWidget, widget: nombre, prop: nombre, event: nombre, align: nombre, text_style: nombre, connectStatus: () => modo !== 'cortado', BasePage: (p) => p,
  Vibrator: class { getType() { return { STRONG_SHORT: 1, PAUSE: 2 } } start() { vibra++ } stop() {} },
  Screen: class { getStatus() { return encendida } onChange(f) { alCambiar = f } offChange(f) { exige(f === alCambiar, 'offChange'); alCambiar = null } },
  setPageBrightTime: (o) => brillo.push(o.brightTime), pauseDropWristScreenOff: (o) => bajar.push(o.duration), resetPageBrightTime() { brillo.push('fin') }, resetDropWristScreenOff() {}, setWakeUpRelaunch: (o) => exige(o.relaunch, 'relaunch'),
  Date: Fecha, setTimeout: tiempo, clearTimeout }
const codigo = readFileSync('page/index.js', 'utf8').replace(/^import .*$/gm, '')
let pagina; const abrir = () => { vivos = []; trazos = []; new Function(...Object.keys(mundo), 'Page', codigo)(...Object.values(mundo), (p) => { pagina = p }); pagina.messaging = { request }; pagina.build() }
const fotos = {}, foto = (k) => { fotos[k] = JSON.parse(JSON.stringify({ trazos, vivos: vivos.filter((w) => w.visible && w.t !== 'CANVAS') })) }
const usa = (c) => trazos.some((t) => t.color === c), CLASICO = 0x00e676, VICE = 0xff4fa3
process.on('unhandledRejection', (e) => { console.error(e); process.exit(1) })

abrir(); exige(brillo[0] === 15000 && bajar[0] === 15000, 'al abrir dura 15 s')
await esperar(3000); foto('espera'); exige(pagina.avisoTitulo.text === 'Elige un destino', 'espera'); exige(brillo.length === 1, 'no repite el tiempo si no cambia')
modo = 'ok'; await esperar(8000); foto('viaje'); exige(pagina.mapaId > 0 && usa(CLASICO) && !usa(VICE), 'mapa clasico')

ajustes = { s: 15, m: 'vice' }; await esperar(8000); foto('vice'); exige(usa(VICE) && !usa(CLASICO), 'mapa vice'); exige(pagina.distancia.color === VICE, 'texto vice'); exige(pagina.flecha.src.startsWith('vice/'), 'flecha vice')
pagina.boton[1].toque(); foto('vice_pregunta'); pagina.cerrarPregunta()
await esperar(60000); foto('vice2')
ajustes = { s: 60, m: 'vice' }; await esperar(3000); exige(brillo.at(-1) === 60000 && bajar.at(-1) === 60000, 'un minuto')
ajustes = { s: 0, m: 'vice' }; await esperar(3000); exige(brillo.at(-1) === 4 * 3600000, 'siempre')
ajustes = { s: 15, m: 'vice' }; await esperar(3000); exige(brillo.at(-1) === 15000, 'vuelve a 15 s')

// La pantalla se apaga y se enciende con la app viva: cuenta otra vez y pide un mapa nuevo, sin mostrar "sin señal"
let c = brillo.length; const antes = id; encendida = 2; alCambiar(); exige(brillo.length === c, 'al apagar no la enciende'); salto += 60000; encendida = 1; alCambiar()
exige(brillo.length === c + 1 && brillo.at(-1) === 15000, 'al encender cuenta otra vez'); await esperar(3000); exige(id > antes && pagina.tarjeta.visible === false, 'mapa nuevo al encender')
// El sistema la cerro y la vuelve a abrir en el mapa
pagina.onDestroy(); exige(brillo.at(-1) === 'fin' && alCambiar === null, 'cierre'); abrir(); await esperar(6000); foto('vuelve'); exige(pagina.mapaId > 0 && usa(VICE), 'vuelve al mapa')

modo = 'llego'; await esperar(3000); foto('vice_llego'); exige(pagina.avisoTitulo.text === 'Llegaste' && pagina.avisoTitulo.color === VICE, 'llego')
modo = 'cortado'; await esperar(8000); foto('sin_senal'); exige(pagina.avisoTitulo.text === 'SIN SEÑAL', 'corte')
modo = 'ok'; ajustes = {}; await esperar(8000); exige(usa(CLASICO) && brillo.at(-1) === 4 * 3600000, 'telefono sin actualizar: como antes')
pagina.boton[1].toque(); vivos.find((w) => w.text === 'Terminar').click_func(); await esperar(600); exige(/Viaje terminado|Elige/.test(pagina.avisoTitulo.text), 'terminar')
pagina.onDestroy(); console.log('todo bien | mapas', id, '| vibraciones', vibra); writeFileSync(process.argv[3], JSON.stringify(fotos)); process.exit(0)
