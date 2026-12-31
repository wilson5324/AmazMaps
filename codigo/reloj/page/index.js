import { createWidget, widget, prop, event, align, text_style } from '@zos/ui'
import { Screen, Vibrator } from '@zos/sensor'
import { setPageBrightTime, resetPageBrightTime, pauseDropWristScreenOff, resetDropWristScreenOff, setWakeUpRelaunch } from '@zos/display'
import { connectStatus } from '@zos/ble'
import { BasePage } from '@zeppos/zml/base-page'

const VERDE = 0x00e676
const ROJO = 0xff5252
const AMBAR = 0xffc107
const BLANCO = 0xffffff
const TENUE = 0xc4c7cf
const PUNTO = 56
const FRANJA = 108 // alto de la franja de indicaciones
const FRANJA_PIE = 378 // donde empieza la franja del viaje
const X_MAPA = 276 // boton de terminar: junto a los datos del viaje
const X_TARJETA = 208 // o en el centro, debajo de la tarjeta
const CADA_MAPA = 5000
const SIN_SENAL = 3000
const PREGUNTA = 6000 // la pregunta de terminar se cierra sola para no tapar el mapa
const CUATRO_HORAS = 4 * 3600000
const ACENTO = -1 // color principal del tema
// Mismos temas y mismo id que en Tema.java. dir: carpeta de sus imagenes
const TEMAS = {
  clasico: { dir: '', fondo: 0, calle: 0x3c404a, via: 0x787e8a, borde: 0, ruta: VERDE, franja: 0, linea: 0x3c404a, tarjeta: 0x2b2e35 },
  vice: { dir: 'vice/', fondo: 0x1a1430, calle: 0x4a3f72, via: 0xa698d6, borde: 0x0b0816, ruta: 0xff4fa3, franja: 0x0b0816, linea: 0x6b3fa0, tarjeta: 0x332852 }
}
const PANTALLA = 15 // segundos encendida mientras el telefono no diga otra cosa

const ABRE = ['Abre AmazMaps en el teléfono', 'Elige un destino e inicia el viaje para ver la ruta aquí.', BLANCO]
const ESPERA = {
  sin_ruta: ['Elige un destino', 'Búscalo en el teléfono e inicia el viaje.', BLANCO],
  gps: ['Buscando GPS', 'Sal a cielo abierto. La ruta aparece en cuanto haya señal.', AMBAR],
  calculando: ['Calculando la ruta', 'Espera un momento.', BLANCO],
  sin_internet: ['Sin internet', 'El teléfono vuelve a intentarlo cada 10 segundos.', AMBAR],
  llego: ['Llegaste', 'Toca la X para terminar el viaje.', ACENTO]
}

Page(BasePage({
  build() {
    this.viva = true
    this.tema = TEMAS.clasico
    this.mapaId = -1
    this.viaje = -1
    this.tiempoMapa = -1
    this.recibido = Date.now()
    this.proximoMapa = 0
    this.pidiendoMapa = false
    this.aviso = null
    this.clave = null // identifica el viaje en curso
    this.terminado = null
    this.vibrador = new Vibrator()
    setWakeUpRelaunch({ relaunch: true })
    this.encender(PANTALLA)

    const texto = (x, y, w, h, tam, color, extra) => createWidget(widget.TEXT, {
      x, y, w, h, text: '', text_size: tam, color, align_h: align.CENTER_H, align_v: align.CENTER_V, ...extra
    })
    const caja = (x, y, w, h, radius, color) => createWidget(widget.FILL_RECT, { x, y, w, h, radius, color })

    this.lienzo = createWidget(widget.CANVAS, { x: 0, y: 0, w: 480, h: 480 })
    // Empieza fuera de la pantalla, hasta tener una posicion
    this.punto = createWidget(widget.IMG, { x: -100, y: -100, w: PUNTO, h: PUNTO, src: 'moto.png' })

    this.distancia = texto(84, 12, 240, 50, 42, VERDE)
    this.titulo = texto(64, 62, 280, 40, 27, VERDE)
    this.flecha = createWidget(widget.IMG, { x: 346, y: 46, w: 56, h: 56, src: 'f_recto.png' })
    this.tiempo = texto(140, 390, 124, 34, 26, BLANCO)
    this.falta = texto(140, 422, 124, 34, 26, BLANCO)
    this.navegar = [this.distancia, this.titulo, this.flecha, this.tiempo, this.falta]

    const izquierda = { align_h: align.LEFT }
    this.fondo = caja(52, 158, 376, 154, 34, this.tema.tarjeta)
    this.icono = createWidget(widget.IMG, { x: 196, y: 54, w: 88, h: 88, src: 'cruces.png' })
    this.avisoTitulo = texto(78, 172, 324, 44, 27, BLANCO, izquierda)
    this.avisoTexto = texto(78, 214, 324, 84, 24, TENUE, { ...izquierda, align_v: align.TOP, text_style: text_style.WRAP })
    this.conexionTexto = texto(168, 326, 240, 40, 22, TENUE, izquierda)
    this.tarjeta = [this.fondo, this.icono, this.avisoTitulo, this.avisoTexto, this.conexionTexto]
    // Visible siempre: junto a la tarjeta o en la franja del viaje
    this.conexion = createWidget(widget.IMG, { x: 124, y: 328, w: 36, h: 36, src: 'telefono_no.png' })

    const equis = createWidget(widget.IMG, { x: X_MAPA, y: 392, w: 64, h: 64, src: 'terminar.png' })
    // Zona de toque mas grande que el boton, para usarlo con guantes
    const zona = createWidget(widget.FILL_RECT, { x: X_MAPA - 28, y: 376, w: 120, h: 104, color: 0, alpha: 0 })
    zona.addEventListener(event.CLICK_UP, () => this.preguntar())
    this.boton = [equis, zona]

    const opcion = (x, text, normal, press, accion) => createWidget(widget.BUTTON, {
      x, y: 238, w: 166, h: 92, radius: 46, text, text_size: 28, color: BLANCO, normal_color: normal, press_color: press, click_func: accion
    })
    this.velo = caja(40, 130, 400, 226, 40, this.tema.tarjeta)
    const pregunta = texto(60, 152, 360, 64, 31, BLANCO)
    pregunta.setProperty(prop.MORE, { text: '¿Terminar el viaje?', color: BLANCO })
    this.dialogo = [this.velo, pregunta,
      opcion(68, 'Terminar', 0xd32f2f, 0x8e1c1c, () => this.terminar()),
      opcion(246, 'Seguir', 0x4a4f5a, 0x33363f, () => this.cerrarPregunta())]

    this.ver(this.dialogo, false)
    this.ver(this.boton, false)
    this.avisar(['Conectando', 'Buscando la app del teléfono.', BLANCO])
    // Si la app sigue viva al volver a encenderse la pantalla, empieza a contar otra vez y pide un mapa nuevo
    this.pantalla = new Screen()
    this.alEncender = () => {
      if (!this.viva || this.pantalla.getStatus() !== 1) return
      this.encender(this.segundos)
      this.recibido = Date.now()
      this.proximoMapa = 0
    }
    this.pantalla.onChange(this.alEncender)
    this.ciclo()
  },

  // Lo que elegiste en el telefono: s, segundos de pantalla (0: siempre); m, tema. La app anterior no los envia
  ajustar({ s = 0, m }) {
    if (s !== this.segundos) this.encender(s)
    const tema = TEMAS[m] || TEMAS.clasico
    if (tema !== this.tema) this.ponerTema(tema)
  },

  // Bajar la muñeca no la apaga antes de tiempo. Al levantarla, el sistema la enciende y vuelve a esta pagina
  encender(s) {
    this.segundos = s
    const ms = s > 0 ? s * 1000 : CUATRO_HORAS
    setPageBrightTime({ brightTime: ms })
    pauseDropWristScreenOff({ duration: ms })
  },

  ponerTema(tema) {
    this.tema = tema
    this.fondo.setProperty(prop.MORE, { x: 52, y: 158, w: 376, h: 154, radius: 34, color: tema.tarjeta })
    this.velo.setProperty(prop.MORE, { x: 40, y: 130, w: 400, h: 226, radius: 40, color: tema.tarjeta })
    this.icono.setProperty(prop.MORE, { src: tema.dir + 'cruces.png' })
    this.limpiar()
    this.proximoMapa = 0
  },

  limpiar() {
    this.lienzo.drawRect({ x1: 0, y1: 0, x2: 480, y2: 480, color: this.tema.franja })
    this.punto.setProperty(prop.MORE, { x: -100, y: -100 })
    this.mapaId = -1
  },

  // Canal Bluetooth directo. this.request() de zml 0.0.50 deja de funcionar tras unos 2 minutos
  // ("Request event delivery failed"): registra dos avisos nuevos por peticion y el reloj los agota.
  pedir(datos, opciones) {
    return this.messaging.request(datos, opciones)
  },

  ver(grupo, si) {
    if (grupo.visible === si) return
    grupo.visible = si
    for (const w of grupo) w.setProperty(prop.VISIBLE, si)
  },

  escribir(w, text, color) {
    if (color === ACENTO) color = this.tema.ruta
    const clave = text + color
    if (w.ultimo === clave) return
    w.ultimo = clave
    w.setProperty(prop.MORE, { text, color })
  },

  // Tarjeta al estilo de las notificaciones de Android. Borra el mapa: uno congelado podria
  // indicarte una salida que ya paso
  avisar([titulo, detalle, color]) {
    if (this.tarjeta.visible !== true || this.mapaId >= 0) this.limpiar()
    this.ver(this.navegar, false)
    this.ver(this.tarjeta, true)
    this.ubicarX(X_TARJETA)
    this.escribir(this.avisoTitulo, titulo, color)
    this.escribir(this.avisoTexto, detalle, TENUE)
  },

  ubicarX(x) {
    if (this.lugarX === x) return
    this.lugarX = x
    this.boton[0].setProperty(prop.MORE, { x, y: 392 })
    this.boton[1].setProperty(prop.MORE, { x: x - 28, y: 376, w: 120, h: 104 })
    this.conexion.setProperty(prop.MORE, x === X_MAPA ? { x: 106, y: 406 } : { x: 124, y: 328 })
  },

  // Bluetooth entre el reloj y el telefono, aunque AmazMaps no este abierta en el telefono
  verConexion() {
    const si = !!connectStatus()
    this.escribir(this.conexionTexto, si ? 'Teléfono conectado' : 'Teléfono desconectado', si ? VERDE : ROJO)
    if (si === this.conectado) return
    this.conectado = si
    this.conexion.setProperty(prop.MORE, { src: si ? 'telefono_si.png' : 'telefono_no.png' })
  },

  // Una peticion a la vez; la siguiente sale un segundo despues de la anterior
  async ciclo() {
    const salida = Date.now()
    this.verConexion()
    const cruce = this.tiempoMapa
    const v = this.mapaId
    try {
      const r = await this.pedir({ method: 'pos', params: { v, viaje: this.viaje, cruce } }, { timeout: 4000 })
      if (!this.viva) return
      if (!r || r.error || !r.e) throw new Error('telefono')
      this.viaje = Date.now() - salida
      if (cruce === this.tiempoMapa) this.tiempoMapa = -1
      this.recibido = Date.now()
      this.pintar(r, v)
    } catch (e) {
      if (!this.viva) return
      this.viaje = -1
      const cerrada = e && e.message === 'telefono'
      if (Date.now() - this.recibido > SIN_SENAL) {
        this.sinViaje()
        this.avisar(cerrada ? ABRE : ['SIN SEÑAL', 'Reconectando con el teléfono.', ROJO])
      }
    }
    this.espera = setTimeout(() => { if (this.viva) this.ciclo() }, Math.max(50, 1000 - (Date.now() - salida)))
  },

  sinViaje() {
    this.clave = null
    this.cerrarPregunta()
    this.ver(this.boton, false)
  },

  pintar(r, v) {
    this.ajustar(r)
    if (r.k && r.k === this.terminado) return // respuesta atrasada del viaje que acabas de terminar
    this.terminado = null
    this.clave = r.k
    if (!r.k) this.sinViaje()
    else if (this.dialogo.visible !== true) this.ver(this.boton, true)
    if (r.e === 'llego' && this.aviso !== 'llego') {
      this.aviso = 'llego'
      this.vibrar()
    }
    if (ESPERA[r.e]) return this.avisar(ESPERA[r.e])
    if (typeof this.aviso === 'number' && r.av > this.aviso) this.vibrar()
    this.aviso = r.av

    this.ver(this.tarjeta, false)
    this.ver(this.navegar, true)
    this.ubicarX(X_MAPA)
    // Si el mapa cambio mientras llegaba la respuesta, esas coordenadas son del mapa anterior
    if (v === this.mapaId) this.mover(r)
    const alerta = r.e === 'fuera' ? ['Recalculando', AMBAR] : r.e === 'gps_debil' ? ['GPS débil', ROJO] : null
    this.escribir(this.distancia, alerta ? '' : r.d < 1000 ? `${r.d} m` : `${(r.d / 1000).toFixed(1).replace('.', ',')} km`, ACENTO)
    this.escribir(this.titulo, alerta ? alerta[0] : r.t, alerta ? alerta[1] : ACENTO)
    const flecha = alerta || !r.f ? null : `${this.tema.dir}f_${r.f}.png`
    if (flecha !== this.flechaActual) {
      this.flechaActual = flecha
      this.flecha.setProperty(prop.MORE, flecha ? { x: 346, y: 46, src: flecha } : { x: -100, y: -100 })
    }
    const [tiempo, falta] = r.pie.split('  ')
    this.escribir(this.tiempo, tiempo, BLANCO)
    this.escribir(this.falta, falta, BLANCO)
    if (!this.pidiendoMapa && (r.n === 1 || Date.now() >= this.proximoMapa)) this.pedirMapa()
  },

  // Centro del punto blanco
  mover({ x, y }) {
    if (x !== undefined) this.punto.setProperty(prop.MORE, { x: x - PUNTO / 2, y: y - PUNTO / 2 })
  },

  async pedirMapa() {
    this.pidiendoMapa = true
    const salida = Date.now()
    const clave = this.clave
    try {
      const m = await this.pedir({ method: 'mapa' }, { timeout: 5000 })
      if (!this.viva) return
      if (m && m.vias && m.id >= 0 && this.clave === clave && this.tarjeta.visible !== true) {
        this.dibujar(m)
        this.mapaId = m.id
        this.mover(m)
        this.tiempoMapa = Date.now() - salida
        this.proximoMapa = salida + CADA_MAPA
      }
    } catch (e) {
      // Se reintenta con la siguiente posicion
    }
    this.pidiendoMapa = false
  },

  preguntar() {
    if (!this.clave || this.dialogo.visible === true) return
    this.ver(this.boton, false)
    this.ver(this.dialogo, true)
    this.cierre = setTimeout(() => { if (this.viva) this.cerrarPregunta() }, PREGUNTA)
  },

  cerrarPregunta() {
    clearTimeout(this.cierre)
    this.ver(this.dialogo, false)
    if (this.clave) this.ver(this.boton, true)
  },

  async terminar() {
    const k = this.clave
    this.cerrarPregunta()
    if (!k) return
    try {
      const r = await this.pedir({ method: 'terminar', params: { k } }, { timeout: 4000 })
      if (!this.viva || !r || r.ok !== 1) return
      this.terminado = k
      this.aviso = null
      this.sinViaje()
      this.avisar(['Viaje terminado', 'Inicia otro desde AmazMaps en el teléfono.', BLANCO])
    } catch (e) {
      // El viaje sigue y la X queda visible para intentarlo otra vez
    }
  },

  // Un circulo en cada punto redondea las uniones de las lineas gruesas
  linea(puntos, desde, ancho, color) {
    const c = this.lienzo
    c.setPaint({ color, line_width: ancho })
    for (let i = desde; i + 1 < puntos.length; i += 2) {
      if (ancho > 8) c.drawCircle({ center_x: puntos[i], center_y: puntos[i + 1], radius: Math.floor(ancho / 2), color })
      if (i + 3 < puntos.length) c.drawLine({ x1: puntos[i], y1: puntos[i + 1], x2: puntos[i + 2], y2: puntos[i + 3], color })
    }
  },

  dibujar({ vias, ruta, punta }) {
    const c = this.lienzo
    const t = this.tema
    c.drawRect({ x1: 0, y1: 0, x2: 480, y2: 480, color: t.fondo })
    for (const v of vias) {
      if (v[1] & 2) this.linea(v, 2, v[0] + 6, t.borde) // borde oscuro: el puente pasa por encima
      this.linea(v, 2, v[0], v[1] & 1 ? t.via : t.calle)
    }
    this.linea(ruta, 0, 19, t.borde)
    this.linea(ruta, 0, 13, t.ruta)
    if (punta.length === 6) {
      c.drawPoly({ data_array: [0, 2, 4, 0].map((k) => ({ x: punta[k], y: punta[k + 1] })), color: t.ruta })
    }
    c.drawRect({ x1: 0, y1: 0, x2: 480, y2: FRANJA, color: t.franja })
    c.drawRect({ x1: 0, y1: FRANJA, x2: 480, y2: FRANJA + 3, color: t.linea })
    c.drawRect({ x1: 0, y1: FRANJA_PIE, x2: 480, y2: 479, color: t.franja })
    c.drawRect({ x1: 0, y1: FRANJA_PIE, x2: 480, y2: FRANJA_PIE + 3, color: t.linea })
  },

  // Cuatro pulsos cortos seguidos
  vibrar() {
    const { STRONG_SHORT, PAUSE } = this.vibrador.getType()
    const pulso = { type: STRONG_SHORT }
    const pausa = { type: PAUSE, duration: 200 }
    this.vibrador.stop()
    this.vibrador.start([pulso, pausa, pulso, pausa, pulso, pausa, pulso])
  },

  onDestroy() {
    this.viva = false
    clearTimeout(this.espera)
    clearTimeout(this.cierre)
    this.vibrador.stop()
    this.pantalla.offChange(this.alEncender)
    resetPageBrightTime()
    resetDropWristScreenOff()
  }
}))
