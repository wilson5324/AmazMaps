// Prueba completa del Bip 5: app y puente reales, con Bluetooth, pantalla y telefono simulados.
// Uso (desde reloj-bip5): node ../herramientas/probar_bip5.mjs bip0.jsonl salida.json
import { createRequire } from 'module'
import { existsSync, readFileSync, writeFileSync } from 'fs'
const req = createRequire(process.cwd() + '/x.js'), { rollup } = req('rollup'), { nodeResolve } = (() => { try { return { nodeResolve: req('@rollup/plugin-node-resolve').nodeResolve } } catch { return {} } })()
const zml = { name: 'zml', resolveId: (s) => s.startsWith('@zeppos/zml/') ? process.cwd() + '/node_modules/@zeppos/zml/dist/' + s.slice(12) + '.js' : null }
const armar = async (f) => (await (await rollup({ input: f, external: /^@zos/, plugins: [zml, nodeResolve && nodeResolve()].filter(Boolean), onwarn() {} })).generate({ format: 'cjs', exports: 'auto' })).output[0].code
let salto = 0, ajustes = { s: 15, m: 'clasico' }; const X = 25, t0 = Date.now(), ahora = () => t0 + (Date.now() - t0) * X + salto, esperar = (ms) => new Promise((r) => setTimeout(r, ms / X))
const Fecha = class extends Date { static now() { return ahora() } }, timeout = (f, ms = 0, ...a) => setTimeout(f, ms / X, ...a)
const copia = (b) => { const u = b instanceof ArrayBuffer ? new Uint8Array(b) : new Uint8Array(b.buffer, b.byteOffset, b.byteLength); return u.slice().buffer }

// Telefono
const datos = readFileSync(process.argv[2], 'utf8').trim().split('\n').map((l) => JSON.parse(l)).filter((d) => d.pos.e === 'ok'); let modo = 'sin_ruta', n = 0, id = 0, k = 't1'; const urls = new Set()
const fetch = async ({ url }) => {
  if (modo === 'cerrada') throw Error('conexion rechazada')
  const u = new URL(url); urls.add(u.pathname + (u.pathname === '/mapa' ? u.search : '')); if (u.host !== '127.0.0.1:27466') throw Error('host')
  const d = datos[n % datos.length]; let r
  if (u.pathname === '/terminar') { if (u.searchParams.get('k') !== k) throw Error('clave'); modo = 'sin_ruta'; r = { ok: 1 } }
  else if (u.pathname === '/musica') r = ordenar(u.searchParams.get('a'))
  else if (modo === 'sin_ruta') r = u.pathname === '/mapa' ? { id: -1 } : { e: 'sin_ruta' }
  else if (u.pathname === '/mapa') { if (u.searchParams.get('reloj') !== 'bip5') throw Error('mapa de otro reloj'); n++; r = { ...datos[n % datos.length].mapa, id: ++id } }
  else r = { ...d.pos, e: modo === 'ok' ? d.pos.e : modo, k, ...(sinCruces && { av: 0 }), n: +u.searchParams.get('v') === id ? 0 : 1 }
  return { status: 200, body: JSON.stringify(u.pathname === '/pos' ? { ...r, ...ajustes, ...(u.searchParams.get('mu') === '1' ? { mu: ordenar('') } : {}) } : r) }
}
let sinCruces = false, sonido = { p: 0, t: '', a: '', v: 40 }, ordenes = []
const ordenar = (a) => { if (a) ordenes.push(a); if (a === 'play') sonido.p = 1 - sonido.p; if (a === 'mas') sonido.v += 10; return { ...sonido } }
const luz = { nivel: 55, auto: true }; let gesto = null
// Bluetooth
let alReloj, alTel = [], cortado = false, envios = 0, estados = []
const ble = { createConnect: (f) => { alReloj = f }, disConnect() {}, addListener: (f) => estados.push(f), removeListener() {}, connectStatus: () => !cortado,
  send(d, size) { if (cortado) return false; envios++; const b = copia(d).slice(0, size), tipo = new DataView(b).getUint16(2, true)
    // Zepp responde el saludo (tipo 1) y quita o pone la cabecera de 16 bytes en los datos (tipo 4)
    if (tipo === 1) setTimeout(() => alReloj(0, cabecera(1, new Uint8Array(4)), 20), 100 / X)
    else if (tipo === 4) setTimeout(() => alTel.forEach((f) => f(b.slice(16))), 100 / X)
    return true } }
const cabecera = (tipo, d) => { const b = new Uint8Array(16 + d.byteLength), v = new DataView(b.buffer); b[0] = 1; b[1] = 1; v.setUint16(2, tipo, true); v.setUint16(4, 20, true); v.setUint16(6, 1, true); v.setUint32(8, 1099906, true); b.set(new Uint8Array(d.buffer || d), 16); return b.buffer }
const peerSocket = { addListener: (e, f) => { if (e === 'message') alTel.push(f) }, removeListener() {}, send(d) { if (cortado) return; const b = cabecera(4, copia(d)); setTimeout(() => alReloj && alReloj(0, b, b.byteLength), 100 / X) }, sendShake() {}, sendClose() {} }
// Pantalla
let brillo = [], vivos = [], vibra = 0, tope = Infinity, muertos = 0; const nombre = new Proxy({}, { get: (_, p) => p })
const deleteWidget = (w) => { if (!vivos.includes(w)) throw Error('ya borrado'); vivos = vivos.filter((x) => x !== w); Object.defineProperty(w, 'borrado', { value: true }) }
const createWidget = (t, o) => { if (vivos.length >= tope) throw Error('sin memoria simulada'); const w = { t, ...o, visible: true }; vivos.push(w)
  Object.defineProperties(w, { setProperty: { value: (p, v) => { if (w.borrado) { muertos++; throw Error('usa algo borrado') } if (p === 'VISIBLE') { w.visible = v; return } for (const q of Object.values(v)) if (q === undefined || (typeof q === 'number' && !Number.isFinite(q))) throw Error('valor invalido ' + JSON.stringify(v)); if (v.src && !existsSync('assets/bip5/' + v.src)) throw Error('falta ' + v.src); Object.assign(w, v) } }, addEventListener: { value: (e, f) => { Object.defineProperty(w, 'toque', { value: f }) } } })
  if (o.src && !existsSync('assets/bip5/' + o.src)) throw Error('falta ' + o.src); return w }
const log = { getLogger: () => new Proxy({}, { get: () => () => {} }) }, mod = {
  '@zos/ui': { createWidget, deleteWidget, setStatusBarVisible() {}, widget: nombre, prop: nombre, event: nombre, align: nombre, text_style: nombre },
  '@zos/sensor': { VIBRATOR_SCENE_SHORT_STRONG: 24, Vibrator: class { start(o) { if (o.mode !== 24) throw Error('vibra'); vibra++ } stop() {} } },
  '@zos/display': new Proxy({}, { get: (_, f) => (o) => { if (f === 'setPageBrightTime') brillo.push(o.brightTime); if (f === 'getBrightness') return luz.nivel; if (f === 'getAutoBrightness') return luz.auto; if (f === 'setBrightness') luz.nivel = o.brightness; if (f === 'setAutoBrightness') luz.auto = o.autoBright } }),
  '@zos/interaction': { GESTURE_LEFT: 'GESTURE_LEFT', GESTURE_RIGHT: 'GESTURE_RIGHT', onGesture: (o) => { gesto = o.callback }, offGesture() { gesto = null } }, '@zos/ble': ble, '@zos/utils': { log, px: (v) => v }, '@zos/app': { getPackageInfo: () => ({ appId: 1099906 }) }, '@zos/device': { getDeviceInfo: () => ({}) }, '@zos/i18n': { getText: (s) => s }, '@zos/router': { push() {} }, '@zos/settings': {}, '@zos/timer': null }
const pedir = (m) => { if (!mod[m]) throw Error('el Bip 5 no tiene ' + m); return mod[m] }
let app, pagina, lado
const sinAsync = (c) => { if (/\basync\b|\bawait\b/.test(c.replace(/^\s*\/\/.*$/gm, ''))) throw Error('usa async/await en el reloj'); return c }
const correr = (code, o) => new Function(...Object.keys(o), code)(...Object.values(o)), comun = { Date: Fecha, setTimeout: timeout, clearTimeout, module: {}, exports: {} }
// El sistema 2.1 puede no atender nunca las promesas propias del motor: la app no debe depender de ellas
class Muerta { then() { return new Muerta() } catch() { return new Muerta() } finally() { return new Muerta() } static resolve() { return new Muerta() } static reject() { return new Muerta() } static all() { return new Muerta() } static race() { return new Muerta() } }
const mundo = { Promise: Muerta }
const reloj = { ...comun, globalThis: mundo, Promise: Muerta, require: pedir, __$$R$$__: pedir, getApp: () => app, App: (a) => { app = a; a._options = a }, Page: (p) => { pagina = p }, messaging: undefined, hmApp: undefined }
correr(await armar('app-side/index.js'), { ...comun, require: undefined, __$$R$$__: undefined, messaging: { peerSocket }, Logger: log, sideService: { appInfo: { app: { appName: 'AmazMaps' } } }, getApp: () => ({ port2: 1 }), AppSideService: (s) => { lado = s }, fetch })
lado.onInit(); lado.onRun && lado.onRun()
const codApp = sinAsync(await armar('app.js')), codPag = sinAsync(await armar('page/index.js'))
const abrir = () => { correr(codApp, reloj); app.onCreate(); correr(codPag, reloj); pagina.onInit && pagina.onInit(); pagina.build() }
const cerrar = () => { pagina.onDestroy(); app.onDestroy() }
const fallas = []; process.on('unhandledRejection', (e) => fallas.push(e)); abrir()
const fotos = {}, foto = (f) => { fotos[f] = JSON.parse(JSON.stringify(vivos.filter((w) => w.visible))) }, ver = () => pagina.avisoTitulo.text, exige = (c, m) => { if (!c) throw Error(m + ' | ' + ver() + ' | ' + fallas) }
await esperar(12000); foto('espera'); exige(ver() === 'Elige un destino', 'espera')
modo = 'ok'; await esperar(5000); foto('viaje'); exige(pagina.mapaId > 0 && pagina.usadas > 10, 'mapa')
let max = 0; const vistas = new Set(); for (let i = 0; i < 400; i++) { await esperar(2500); max = Math.max(max, pagina.usadas); if (vistas.add(pagina.mapaId).size % 12 === 0) foto('m' + pagina.mapaId); exige(pagina.tarjeta.visible !== true, 'se cayo en ' + i) }
console.log('viaje de', Math.round(400 * 2.5 / 60), 'min: mapas', vistas.size, '| piezas max', max, '| vibraciones', vibra, '| mensajes', envios)
pagina.xMapa[0].toque(); foto('pregunta'); vivos.find((w) => w.text === 'Seguir').click_func(); exige(pagina.dialogo.visible === false && pagina.xMapa.visible, 'seguir')
// Tiempo de pantalla y temas
exige(brillo.length === 1 && brillo[0] === 15000, 'dura 15 s y no se repite ' + brillo)
const ruta = () => pagina.piezas.slice(0, pagina.usadas).map((w) => w.src), todas = (f, m) => exige(pagina.usadas > 10 && ruta().every(f), m)
ajustes = { s: 60, m: 'vice' }; await esperar(8000); foto('vice'); todas((s) => s.startsWith('vice/c/'), 'piezas vice'); exige(brillo.at(-1) === 60000, 'un minuto'); exige(pagina.distancia.color === 0xff4fa3, 'texto vice')
await esperar(60000); foto('vice2'); pagina.xMapa[0].toque(); foto('vice_pregunta'); pagina.cerrarPregunta()
modo = 'llego'; await esperar(3000); foto('vice_llego'); modo = 'ok'; await esperar(8000)
{ const c = brillo.length; salto += 60000; await esperar(8000); exige(brillo.length === c + 1 && pagina.tarjeta.visible === false, 'al volver a encenderse cuenta otra vez') }
// Icono del telefono, brillo y musica. Sin avisos de cruce, que cierran la musica a proposito
sinCruces = true
ajustes = { s: 15, m: 'vice', b: 70 }; await esperar(8000); exige(pagina.conexiones[1].src === 'vice/telefono_si.png', 'icono del telefono en vice'); exige(luz.nivel === 70 && !luz.auto, 'brillo 70')
exige(pagina.deslizar('GESTURE_UP') === false && gesto('GESTURE_RIGHT') === true && pagina.musica, 'abre la musica'); { const c = pagina.musica; gesto('GESTURE_RIGHT'); exige(pagina.musica === c, 'no se abre dos veces') }
await esperar(3000); exige(pagina.musica.titulo.text === 'Música del teléfono' && pagina.musica.artista.text === 'En pausa', 'sin permiso para la cancion')
sonido.t = 'Una canción con un nombre bastante largo'; sonido.a = 'Artista'; pagina.musica.play.toque(); await esperar(3000); foto('musica')
exige(pagina.musica.play.src === 'vice/m_pausa.png' && pagina.musica.titulo.text === sonido.t && pagina.musica.volumen.text === '40%', 'suena')
for (const s of ['m_sig.png', 'm_ant.png', 'm_mas.png', 'm_menos.png']) vivos.find((w) => w.src === s).toque()
await esperar(2500); exige(ordenes.join() === 'play,sig,ant,mas,menos', 'ordenes ' + ordenes)
ajustes = { s: 15, m: 'clasico', b: -1 }; await esperar(4000); foto('musica2'); exige(pagina.musica.play.src === 'm_pausa.png' && pagina.conexiones[1].src === 'telefono_si.png', 'cambia de tema con la musica'); exige(luz.nivel === 55 && luz.auto, 'devuelve el brillo')
{ const n = vivos.length; gesto('GESTURE_LEFT'); exige(!pagina.musica && vivos.length === n - 11, 'vuelve al mapa') }
gesto('GESTURE_RIGHT'); vivos.find((w) => w.text === 'Volver al mapa').toque(); exige(!pagina.musica, 'boton de volver')
gesto('GESTURE_RIGHT'); pagina.aviso = -5; await esperar(3000); exige(!pagina.musica, 'en el cruce vuelve el mapa'); sinCruces = false
ajustes = { s: 15, m: 'clasico', b: 30 }; await esperar(5000); exige(luz.nivel === 30, 'brillo 30')
ajustes = {}; await esperar(8000); exige(luz.nivel === 55 && luz.auto, 'sin brillo del telefono'); todas((s) => s.startsWith('c/'), 'vuelve al clasico'); exige(brillo.at(-1) === 4 * 3600000, 'telefono sin actualizar: como antes'); ajustes = { s: 15, m: 'clasico' }
cortado = true; await esperar(12000); foto('sin_senal'); exige(ver() === 'SIN SEÑAL' && pagina.usadas === 0, 'corte')
cortado = false; estados.forEach((f) => f(true)); await esperar(12000); exige(pagina.tarjeta.visible === false && pagina.mapaId > 0, 'reconexion')
modo = 'cerrada'; await esperar(6000); foto('cerrada'); exige(ver().startsWith('Abre AmazMaps'), 'cerrada')
modo = 'llego'; await esperar(3000); foto('llego'); exige(ver() === 'Llegaste', 'llego')
pagina.xTarjeta[0].toque(); vivos.find((w) => w.text === 'Terminar').click_func(); await esperar(2500); foto('fin'); exige(/Viaje terminado|Elige/.test(ver()), 'fin'); exige(modo === 'sin_ruta', 'no termino')
cerrar(); exige(vivos.length === 0, 'quedan sin borrar ' + vivos.length)
// Cerrar en cualquier momento y volver a abrir, con un viaje en marcha
modo = 'ok'
for (let i = 0; i < 60; i++) { abrir(); await esperar([5, 400, 900, 1500, 2500, 4000, 7000, 14000][i % 8]); cerrar(); exige(vivos.length === 0, 'reapertura ' + i + ' dejo ' + vivos.length) }
abrir(); await esperar(14000); foto('reabierta'); exige(pagina.tarjeta.visible === false && pagina.mapaId > 0 && pagina.usadas > 10 && pagina.esperas.length < 6, 'no volvio el mapa'); cerrar()
// El reloj no deja crear todo
for (const n of [125, 100, 70, 50, 40]) { tope = n; abrir(); await esperar(14000); exige(pagina.mapaId > 0 && pagina.xMapa.visible, 'con tope ' + n); console.log('tope', n, '-> mapa con', pagina.piezas.length, 'piezas'); cerrar() }
tope = 8; abrir(); await esperar(3000); tope = Infinity; await esperar(20000); exige(pagina.mapaId > 0, 'no se recupero'); cerrar()
exige(vivos.length === 0 && muertos === 0, 'uso de elementos borrados ' + muertos); console.log('60 reaperturas bien')
console.log('todo bien | rutas usadas:', [...urls].join(' '), '| errores sueltos:', fallas.length, String(fallas[0] || '')); writeFileSync(process.argv[3], JSON.stringify(fotos)); process.exit(0)
