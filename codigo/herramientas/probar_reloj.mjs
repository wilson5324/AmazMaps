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
  if (method === 'musica') return ordenar(params.a)
  if (method === 'mapa') { if (modo !== 'ok') return { id: -1 }; n++; return { ...datos[n % datos.length].mapa, id: ++id } }
  const mu = params.mu ? { mu: ordenar('') } : {}
  if (modo !== 'ok') return { e: modo, ...ajustes, ...mu }
  return { ...datos[n % datos.length].pos, k: clave, ...(sinCruces && { av: 0 }), n: params.v === id ? 0 : 1, ...ajustes, ...mu }
}

let sinCruces = false, sonido = { p: 0, t: '', a: '', v: 40 }, ordenes = []
const ordenar = (a) => { if (a) ordenes.push(a); if (a === 'play') sonido.p = 1 - sonido.p; if (a === 'mas') sonido.v += 10; return { ...sonido } }

// Reloj
const luz = { nivel: 55, auto: true }; let gesto = null
const nombre = new Proxy({}, { get: (_, p) => p }), A = 'assets/default.r/'
let vivos = [], trazos = [], brillo = [], bajar = [], alCambiar = null, encendida = 1, vibra = 0
const mirar = (o) => { if (o.src) exige(existsSync(A + o.src), 'falta ' + o.src); for (const v of Object.values(o)) exige(v !== undefined && !Number.isNaN(v), 'valor invalido ' + JSON.stringify(o)) }
const createWidget = (t, o) => { mirar(o); const w = { t, ...o, visible: true }; vivos.push(w)
  const f = { setProperty: (p, v) => { if (p === 'VISIBLE') w.visible = v; else { mirar(v); Object.assign(w, v) } }, addEventListener: (e, g) => { Object.defineProperty(w, 'toque', { value: g }) } }
  if (t === 'CANVAS') { let p = {}
    f.setPaint = (v) => { p = v }; f.drawRect = (v) => { mirar(v); if (v.y1 === 0 && v.y2 === 480) trazos = []; trazos.push({ q: 'rect', ...v }) }
    f.drawLine = (v) => { mirar(v); trazos.push({ q: 'linea', w: p.line_width, ...v }) }; f.drawCircle = (v) => { mirar(v); trazos.push({ q: 'circulo', ...v }) }; f.drawPoly = (v) => trazos.push({ q: 'poli', ...v }) }
  for (const k in f) Object.defineProperty(w, k, { value: f[k] }); return w }
const deleteWidget = (w) => { exige(vivos.includes(w), 'ya borrado'); vivos = vivos.filter((x) => x !== w) }
const mundo = { createWidget, deleteWidget, GESTURE_LEFT: 'GESTURE_LEFT', GESTURE_RIGHT: 'GESTURE_RIGHT', onGesture: (o) => { gesto = o.callback }, offGesture() { gesto = null },
  getBrightness: () => luz.nivel, setBrightness: (o) => { luz.nivel = o.brightness }, getAutoBrightness: () => luz.auto, setAutoBrightness: (o) => { luz.auto = o.autoBright }, widget: nombre, prop: nombre, event: nombre, align: nombre, text_style: nombre, connectStatus: () => modo !== 'cortado', BasePage: (p) => p,
  Vibrator: class { getType() { return { STRONG_SHORT: 1, PAUSE: 2 } } start() { vibra++ } stop() {} },
  Screen: class { getStatus() { return encendida } onChange(f) { alCambiar = f } offChange(f) { exige(f === alCambiar, 'offChange'); alCambiar = null } },
  setPageBrightTime: (o) => brillo.push(o.brightTime), pauseDropWristScreenOff: (o) => bajar.push(o.duration), resetPageBrightTime() { brillo.push('fin') }, resetDropWristScreenOff() {}, setWakeUpRelaunch: (o) => exige(o.relaunch, 'relaunch'),
  Date: Fecha, setTimeout: tiempo, clearTimeout }
const codigo = readFileSync('page/index.js', 'utf8').replace(/^import [^']*'.*$/gm, '')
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
// Icono del telefono, brillo y musica. Sin avisos de cruce, que cierran la musica a proposito
sinCruces = true
ajustes = { s: 15, m: 'vice', b: 70 }; await esperar(8000); exige(pagina.conexion.src === 'vice/telefono_si.png', 'icono del telefono en vice'); exige(luz.nivel === 70 && !luz.auto, 'brillo 70')
exige(pagina.deslizar('GESTURE_UP') === false && gesto('GESTURE_RIGHT') === true && pagina.musica, 'abre la musica'); { const c = pagina.musica; gesto('GESTURE_RIGHT'); exige(pagina.musica === c, 'no se abre dos veces') }
await esperar(3000); exige(pagina.musica.titulo.text === 'Música del teléfono' && pagina.musica.artista.text === 'En pausa', 'sin permiso para la cancion')
sonido.t = 'Una canción con un nombre bastante largo'; sonido.a = 'Artista'; pagina.musica.play.toque(); await esperar(3000); foto('musica')
exige(pagina.musica.play.src === 'vice/m_pausa.png' && pagina.musica.titulo.text === sonido.t && pagina.musica.volumen.text === '40%', 'suena')
for (const s of ['m_sig.png', 'm_ant.png', 'm_mas.png', 'm_menos.png']) vivos.find((w) => w.src === s).toque()
await esperar(2500); exige(ordenes.join() === 'play,sig,ant,mas,menos', 'ordenes ' + ordenes)
ajustes = { s: 15, m: 'clasico', b: -1 }; await esperar(4000); foto('musica2'); exige(pagina.musica.play.src === 'm_pausa.png' && pagina.conexion.src === 'telefono_si.png', 'cambia de tema con la musica'); exige(luz.nivel === 55 && luz.auto, 'devuelve el brillo')
{ const n = vivos.length; gesto('GESTURE_LEFT'); exige(!pagina.musica && vivos.length === n - 11, 'vuelve al mapa') }
gesto('GESTURE_RIGHT'); vivos.find((w) => w.text === 'Volver al mapa').toque(); exige(!pagina.musica, 'boton de volver')
gesto('GESTURE_RIGHT'); pagina.aviso = -5; await esperar(3000); exige(!pagina.musica, 'en el cruce vuelve el mapa'); sinCruces = false
ajustes = { s: 15, m: 'vice', b: 30 }; await esperar(5000); exige(luz.nivel === 30, 'brillo 30')
// El sistema la cerro y la vuelve a abrir en el mapa
pagina.onDestroy(); exige(brillo.at(-1) === 'fin' && alCambiar === null, 'cierre'); exige(luz.nivel === 55 && luz.auto && !gesto, 'al salir devuelve el brillo'); abrir(); await esperar(6000); foto('vuelve'); exige(pagina.mapaId > 0 && usa(VICE), 'vuelve al mapa')

modo = 'llego'; await esperar(3000); foto('vice_llego'); exige(pagina.avisoTitulo.text === 'Llegaste' && pagina.avisoTitulo.color === VICE, 'llego')
modo = 'cortado'; await esperar(8000); foto('sin_senal'); exige(pagina.avisoTitulo.text === 'SIN SEÑAL', 'corte')
modo = 'ok'; ajustes = {}; await esperar(8000); exige(usa(CLASICO) && brillo.at(-1) === 4 * 3600000, 'telefono sin actualizar: como antes')
pagina.boton[1].toque(); vivos.find((w) => w.text === 'Terminar').click_func(); await esperar(600); exige(/Viaje terminado|Elige/.test(pagina.avisoTitulo.text), 'terminar')
pagina.onDestroy(); console.log('todo bien | mapas', id, '| vibraciones', vibra); writeFileSync(process.argv[3], JSON.stringify(fotos)); process.exit(0)
