import '../lib/promesa'
import { createWidget, deleteWidget, setStatusBarVisible, widget, prop, event, align, text_style } from '@zos/ui'
import { Vibrator, VIBRATOR_SCENE_SHORT_STRONG } from '@zos/sensor'
import {
  setPageBrightTime, resetPageBrightTime, pauseDropWristScreenOff, resetDropWristScreenOff, setWakeUpRelaunch,
  getBrightness, setBrightness, getAutoBrightness, setAutoBrightness
} from '@zos/display'
import { onGesture, offGesture, GESTURE_LEFT, GESTURE_RIGHT } from '@zos/interaction'
import { connectStatus } from '@zos/ble'
import { BasePage } from '@zeppos/zml/base/base-page'
import { pagePlugin } from '@zeppos/zml/2.0/module/messaging/plugin/page'

const VERDE = 0x00e676
const ROJO = 0xff5252
const AMBAR = 0xffc107
const BLANCO = 0xffffff
const TENUE = 0xc4c7cf
const PUNTO = 44
const FRANJA = 70 // alto de la franja de indicaciones
const FRANJA_PIE = 320 // donde empieza la franja del viaje
const X_MAPA = 182 // boton de terminar: junto a los datos del viaje
const X_TARJETA = 104 // o en el centro, debajo de la tarjeta
// Piezas del mapa: calle, via, via grande, tu ruta y borde oscuro de los puentes
const ANCHO = [5, 8, 11, 10, 15]
const ALTO = [8, 12, 14, 14, 18]
const MAX_PIEZAS = 96
const LOTE = 16 // piezas que se crean de una vez
const QUITAR = 16 // piezas que se sacrifican si el reloj no puede crear el resto de la pantalla
const CADA_MAPA = 5000
const SIN_SENAL = 3000
const PAUSA = 9000 // mas que la peticion mas lenta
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

BasePage.use(pagePlugin)
Page(BasePage({
  build() {
    setStatusBarVisible(false) // la barra del sistema taparia las indicaciones
    this.viva = true
    this.tema = TEMAS.clasico
    this.cajas = [] // las que cambian de color con el tema
    this.ultimoCiclo = Date.now()
    this.mapaId = -1
    this.viaje = -1
    this.tiempoMapa = -1
    this.recibido = Date.now()
    this.proximoMapa = 0
    this.pidiendoMapa = false
    this.aviso = null
    this.clave = null // identifica el viaje en curso
    this.terminado = null
    this.botonSi = false
    this.esperas = []
    this.hechos = [] // todo lo creado, para borrarlo al salir
    this.piezas = []
    this.usadas = 0
    this.navegar = []
    this.xMapa = []
    this.dialogo = []
    this.vibrador = new Vibrator()
    this.brillo = -1
    this.brilloAntes = null
    this.musica = null // el control de musica, mientras se ve
    onGesture({ callback: (gesto) => this.deslizar(gesto) })

    setWakeUpRelaunch({ relaunch: true })
    this.encender(PANTALLA)
    this.empezar()
  },

  empezar() {
    try {
      this.armarTarjeta()
      this.luego(() => this.armar(0), 30)
    } catch (e) {
      this.borrar(0)
      this.luego(() => this.empezar(), 300)
    }
  },

  armarTarjeta() {
    // Primero lo indispensable. El mapa y lo demas se crean despues, por partes: si se crea todo de una vez,
    // al volver a abrir la app la pantalla puede quedar a medio armar
    this.cajas = []
    this.pintada(0, 0, 320, 380, 0, 'fondo')
    const izquierda = { align_h: align.LEFT }
    const fondo = this.pintada(14, 100, 292, 152, 26, 'tarjeta')
    this.avisoTitulo = this.texto(32, 110, 256, 36, 22, BLANCO, izquierda)
    this.avisoTexto = this.texto(32, 146, 256, 96, 20, TENUE, { ...izquierda, align_v: align.TOP, text_style: text_style.WRAP })
    this.conexionTexto = this.texto(84, 264, 220, 32, 18, TENUE, izquierda)
    this.icono = this.crear(widget.IMG, { x: 128, y: 24, w: 64, h: 64, src: 'cruces.png' })
    this.conexiones = [this.crear(widget.IMG, { x: 48, y: 266, w: 28, h: 28, src: 'telefono_no.png' })]
    this.tarjeta = [fondo, this.icono, this.avisoTitulo, this.avisoTexto, this.conexionTexto, ...this.conexiones]
    this.xTarjeta = [this.equis(X_TARJETA)]
    this.verX()
    this.avisar(['Conectando', 'Buscando la app del teléfono.', BLANCO])
    this.verConexion()
  },

  crear(tipo, opciones) {
    const w = createWidget(tipo, opciones)
    if (!w) throw new Error('sin memoria')
    this.hechos.push(w)
    return w
  },

  texto(x, y, w, h, tam, color, extra) {
    return this.crear(widget.TEXT, { x, y, w, h, text: '', text_size: tam, color, align_h: align.CENTER_H, align_v: align.CENTER_V, ...extra })
  },

  caja(x, y, w, h, radius, color) {
    return this.crear(widget.FILL_RECT, { x, y, w, h, radius, color })
  },

  // Caja con un color del tema
  pintada(x, y, w, h, radius, nombre) {
    const pieza = this.caja(x, y, w, h, radius, this.tema[nombre])
    this.cajas.push({ pieza, nombre, medidas: { x, y, w, h, radius } })
    return pieza
  },

  // Lo que elegiste en el telefono: s, segundos de pantalla (0: siempre); m, tema; b, brillo. La app anterior no los envia
  ajustar({ s = 0, m, b = -1 }) {
    if (s !== this.segundos) this.encender(s)
    if (b !== this.brillo) this.ponerBrillo(b)
    const tema = TEMAS[m] || TEMAS.clasico
    if (tema !== this.tema) this.ponerTema(tema)
  },

  // De 10 a 100, o -1 para usar el del reloj. Al salir se devuelve el que tenia
  ponerBrillo(b) {
    this.brillo = b
    if (b < 0) return this.devolverBrillo()
    if (!this.brilloAntes) this.brilloAntes = { auto: getAutoBrightness(), nivel: getBrightness() }
    setAutoBrightness({ autoBright: false })
    setBrightness({ brightness: b })
  },

  devolverBrillo() {
    const antes = this.brilloAntes
    if (!antes) return
    this.brilloAntes = null
    setBrightness({ brightness: antes.nivel })
    setAutoBrightness({ autoBright: antes.auto })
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
    for (const { pieza, nombre, medidas } of this.cajas) pieza.setProperty(prop.MORE, { ...medidas, color: tema[nombre] })
    this.icono.setProperty(prop.MORE, { src: tema.dir + 'cruces.png' })
    this.vaciar(0)
    this.punto.setProperty(prop.MORE, { x: -100, y: -100 })
    this.mapaId = -1
    this.proximoMapa = 0
    this.conectado = null // vuelve a pintar el icono del telefono con el color del tema
    this.verConexion()
    if (this.musica) {
      this.cerrarMusica()
      this.abrirMusica()
    }
  },

  // La imagen trae un borde transparente: zona de toque mas grande que el boton, para usarlo con guantes
  equis(x) {
    const w = this.crear(widget.IMG, { x, y: 312, w: 112, h: 68, src: 'terminar.png' })
    w.addEventListener(event.CLICK_UP, () => this.preguntar())
    return w
  },

  // Temporizador que nunca se ejecuta despues de cerrar la app
  luego(accion, ms) {
    const id = setTimeout(() => {
      this.esperas = this.esperas.filter((e) => e !== id)
      if (this.viva) accion()
    }, ms)
    this.esperas.push(id)
    return id
  },

  cancelar(id) {
    clearTimeout(id)
    this.esperas = this.esperas.filter((e) => e !== id)
  },

  // Borra lo creado desde esa posicion, empezando por lo ultimo
  borrar(desde) {
    while (this.hechos.length > desde) {
      const w = this.hechos.pop()
      try { deleteWidget(w) } catch (e) { /* el sistema ya lo borro */ }
    }
  },

  // Sin CANVAS en este reloj: cada tramo de calle es una imagen girada. Se crean por lotes, debajo de las franjas
  armar(fallos) {
    let lleno = fallos > 0
    if (!lleno) {
      try {
        for (let i = 0; i < LOTE && this.piezas.length < MAX_PIEZAS; i++) {
          this.piezas.push(this.crear(widget.IMG, { x: -500, y: -500, w: 16, h: 16, src: 'c/0_16.png' }))
        }
      } catch (e) {
        lleno = true // el mapa usa las que haya
        this.liberar()
      }
      if (!lleno && this.piezas.length < MAX_PIEZAS) return this.luego(() => this.armar(0), 15)
    }
    const base = this.hechos.length
    const cajas = this.cajas.length
    try {
      this.armarEncima()
    } catch (e) {
      this.borrar(base)
      this.cajas.length = cajas
      this.liberar()
      this.avisar(['Preparando el mapa', `Un momento. (${String((e && e.message) || e).slice(0, 40)})`, AMBAR])
      return this.luego(() => this.armar(fallos + 1), fallos < 5 ? 200 : 2000)
    }
    this.recibido = Date.now()
    this.ciclo()
  },

  liberar() {
    const n = Math.min(QUITAR, this.piezas.length)
    this.borrar(this.hechos.length - n)
    this.piezas.length -= n
  },

  // Lo que va encima del mapa: posicion, franjas, indicaciones y pregunta
  armarEncima() {
    const punto = this.crear(widget.IMG, { x: -100, y: -100, w: PUNTO, h: PUNTO, src: 'moto.png' })
    const franjas = [this.pintada(0, 0, 320, FRANJA, 0, 'franja'), this.pintada(0, FRANJA_PIE, 320, 380 - FRANJA_PIE, 0, 'franja'),
      this.pintada(0, FRANJA, 320, 2, 0, 'linea'), this.pintada(0, FRANJA_PIE, 320, 2, 0, 'linea')]
    this.ver(franjas, false) // taparian la tarjeta
    const distancia = this.texto(46, 4, 190, 36, 30, VERDE)
    const titulo = this.texto(22, 38, 216, 28, 20, VERDE)
    const flecha = this.crear(widget.IMG, { x: -100, y: -100, w: 48, h: 48, src: 'f_recto.png' })
    const tiempo = this.texto(88, 324, 110, 26, 20, BLANCO)
    const falta = this.texto(88, 349, 110, 26, 20, BLANCO)
    const conexion = this.crear(widget.IMG, { x: 56, y: 336, w: 28, h: 28, src: this.conectado ? this.tema.dir + 'telefono_si.png' : 'telefono_no.png' })
    const navegar = [...franjas, distancia, titulo, flecha, tiempo, falta, conexion]
    this.ver(navegar, false)
    const xMapa = [this.equis(X_MAPA)]
    this.ver(xMapa, false)

    const opcion = (x, text, normal, press, accion) => this.crear(widget.BUTTON, {
      x, y: 190, w: 128, h: 76, radius: 38, text, text_size: 22, color: BLANCO, normal_color: normal, press_color: press, click_func: accion
    })
    const velo = this.pintada(10, 100, 300, 184, 30, 'tarjeta')
    const pregunta = this.texto(20, 118, 280, 56, 24, BLANCO)
    pregunta.setProperty(prop.MORE, { text: '¿Terminar el viaje?', color: BLANCO })
    const dialogo = [velo, pregunta,
      opcion(26, 'Terminar', 0xd32f2f, 0x8e1c1c, () => this.terminar()),
      opcion(166, 'Seguir', 0x4a4f5a, 0x33363f, () => this.cerrarPregunta())]
    this.ver(dialogo, false)

    // Solo se usan cuando todo quedo creado
    Object.assign(this, { punto, distancia, titulo, flecha, tiempo, falta, navegar, xMapa, dialogo, flechaActual: null })
    this.conexiones = [this.conexiones[0], conexion]
  },

  // Canal Bluetooth directo. this.request() de zml 0.0.50 deja de funcionar tras unos 2 minutos
  // ("Request event delivery failed"): registra dos avisos nuevos por peticion y el reloj los agota.
  // Responde una sola vez, con (error, resultado), aunque el canal no conteste nunca.
  pedir(datos, espera, listo) {
    let pendiente = true
    const fin = (error, r) => {
      if (!pendiente) return
      pendiente = false
      this.cancelar(limite)
      if (this.viva) listo(error, r)
    }
    const limite = this.luego(() => fin(new Error('sin respuesta')), espera + 1500)
    try {
      if (!this.messaging) throw new Error('sin canal')
      this.messaging.request(datos, { timeout: espera }).then((r) => fin(null, r), (e) => fin(e || new Error('fallo')))
    } catch (e) {
      fin(e)
    }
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
    if (this.tarjeta.visible !== true || this.mapaId >= 0) {
      this.vaciar(0)
      if (this.punto) this.punto.setProperty(prop.MORE, { x: -100, y: -100 })
      this.mapaId = -1
    }
    this.ver(this.navegar, false)
    this.ver(this.tarjeta, true)
    this.verX()
    this.escribir(this.avisoTitulo, titulo, color)
    this.escribir(this.avisoTexto, detalle, TENUE)
  },

  // La X esta en la tarjeta o en la franja del viaje, y se esconde mientras se pregunta
  verX() {
    const si = this.botonSi && this.dialogo.visible !== true
    const mapa = this.navegar.visible === true
    this.ver(this.xTarjeta, si && !mapa)
    this.ver(this.xMapa, si && mapa)
  },

  // Bluetooth entre el reloj y el telefono, aunque AmazMaps no este abierta en el telefono
  verConexion() {
    const si = !!connectStatus()
    this.escribir(this.conexionTexto, si ? 'Teléfono conectado' : 'Teléfono desconectado', si ? ACENTO : ROJO)
    if (si === this.conectado) return
    this.conectado = si
    for (const w of this.conexiones) w.setProperty(prop.MORE, { src: si ? this.tema.dir + 'telefono_si.png' : 'telefono_no.png' })
  },

  // Una peticion a la vez; la siguiente sale un segundo despues de la anterior
  ciclo() {
    const salida = Date.now()
    // Una pausa asi de larga es la pantalla apagada: al volver, empieza a contar otra vez y pide un mapa nuevo
    if (salida - this.ultimoCiclo > PAUSA) {
      this.encender(this.segundos)
      this.recibido = salida
      this.proximoMapa = 0
    }
    this.ultimoCiclo = salida
    this.verConexion()
    const cruce = this.tiempoMapa
    const v = this.mapaId
    this.pedir({ method: 'pos', params: { v, viaje: this.viaje, cruce, mu: this.musica ? 1 : 0 } }, 5000, (error, r) => {
      const cerrada = !error && (!r || r.error || !r.e)
      if (error || cerrada) {
        this.viaje = -1
        if (Date.now() - this.recibido > SIN_SENAL) {
          this.verMusica(null)
          this.sinViaje()
          const motivo = String((error && error.message) || (r && r.error) || error || 'vacio').slice(0, 40)
          this.avisar(cerrada ? ABRE : ['SIN SEÑAL', `Reconectando con el teléfono. (${motivo})`, ROJO])
        }
      } else {
        this.viaje = Date.now() - salida
        if (cruce === this.tiempoMapa) this.tiempoMapa = -1
        this.recibido = Date.now()
        this.pintar(r, v)
      }
      this.luego(() => this.ciclo(), Math.max(50, 1000 - (Date.now() - salida)))
    })
  },

  sinViaje() {
    this.clave = null
    this.botonSi = false
    this.cerrarPregunta()
  },

  pintar(r, v) {
    this.ajustar(r)
    if (r.mu) this.verMusica(r.mu)
    if (r.k && r.k === this.terminado) return // respuesta atrasada del viaje que acabas de terminar
    this.terminado = null
    this.clave = r.k
    if (!r.k) this.sinViaje()
    else this.botonSi = true
    if (r.e === 'llego' && this.aviso !== 'llego') {
      this.aviso = 'llego'
      this.avisarCruce()
    }
    if (ESPERA[r.e]) return this.avisar(ESPERA[r.e])
    if (typeof this.aviso === 'number' && r.av > this.aviso) this.avisarCruce()
    this.aviso = r.av

    this.ver(this.tarjeta, false)
    this.ver(this.navegar, true)
    this.verX()
    // Si el mapa cambio mientras llegaba la respuesta, esas coordenadas son del mapa anterior
    if (v === this.mapaId) this.mover(r)
    const alerta = r.e === 'fuera' ? ['Recalculando', AMBAR] : r.e === 'gps_debil' ? ['GPS débil', ROJO] : null
    this.escribir(this.distancia, alerta ? '' : r.d < 1000 ? `${r.d} m` : `${(r.d / 1000).toFixed(1).replace('.', ',')} km`, ACENTO)
    this.escribir(this.titulo, alerta ? alerta[0] : r.t, alerta ? alerta[1] : ACENTO)
    const flecha = alerta || !r.f ? null : `${this.tema.dir}f_${r.f}.png`
    if (flecha !== this.flechaActual) {
      this.flechaActual = flecha
      this.flecha.setProperty(prop.MORE, flecha ? { x: 242, y: 14, src: flecha } : { x: -100, y: -100 })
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

  pedirMapa() {
    this.pidiendoMapa = true
    const salida = Date.now()
    const clave = this.clave
    this.pedir({ method: 'mapa' }, 5000, (error, m) => {
      this.pidiendoMapa = false // si fallo, se reintenta con la siguiente posicion
      if (error || !m || !m.vias || m.id < 0 || this.clave !== clave || this.tarjeta.visible === true) return
      this.dibujar(m)
      this.mapaId = m.id
      this.mover(m)
      this.tiempoMapa = Date.now() - salida
      this.proximoMapa = salida + CADA_MAPA
    })
  },

  preguntar() {
    if (!this.clave || this.dialogo.visible === true || this.musica) return
    this.ver(this.dialogo, true)
    this.verX()
    this.cierre = this.luego(() => this.cerrarPregunta(), PREGUNTA)
  },

  cerrarPregunta() {
    this.cancelar(this.cierre)
    this.ver(this.dialogo, false)
    this.verX()
  },

  terminar() {
    const k = this.clave
    this.cerrarPregunta()
    if (!k) return
    this.pedir({ method: 'terminar', params: { k } }, 4000, (error, r) => {
      if (error || !r || r.ok !== 1) return // el viaje sigue y la X queda visible para intentarlo otra vez
      this.terminado = k
      this.aviso = null
      this.sinViaje()
      this.avisar(['Viaje terminado', 'Inicia otro desde AmazMaps en el teléfono.', BLANCO])
    })
  },

  // Cada tramo es una imagen del largo justo, girada sobre su centro como la manecilla de un reloj
  pieza(i, tipo, x1, y1, x2, y2) {
    const l = Math.sqrt((x2 - x1) * (x2 - x1) + (y2 - y1) * (y2 - y1)) + ANCHO[tipo]
    const largo = l < 122 ? Math.max(16, Math.round(l / 4) * 4) : Math.min(440, Math.max(128, Math.round(l / 8) * 8))
    const lado = Math.ceil(largo / 16) * 16
    this.piezas[i].setProperty(prop.MORE, {
      x: Math.round((x1 + x2 - lado) / 2), y: Math.round((y1 + y2 - lado) / 2), w: lado, h: lado,
      pos_x: 0, pos_y: lado / 2 - ALTO[tipo] / 2, center_x: lado / 2, center_y: lado / 2,
      angle: Math.round(Math.atan2(y2 - y1, x2 - x1) * 180 / Math.PI + 360) % 360, src: `${this.tema.dir}c/${tipo}_${largo}.png`
    })
  },

  // Saca de la pantalla las piezas que sobran
  vaciar(desde) {
    for (let i = desde; i < this.usadas; i++) this.piezas[i].setProperty(prop.MORE, { x: -500, y: -500 })
    this.usadas = desde
  },

  dibujar({ vias, ruta }) {
    const t = []
    const tramos = (p, desde, tipo) => {
      for (let i = desde; i + 3 < p.length; i += 2) t.push([tipo, p[i], p[i + 1], p[i + 2], p[i + 3]])
    }
    for (const v of vias) {
      if (v[1] & 2) tramos(v, 2, 4) // borde oscuro: el puente pasa por encima
      tramos(v, 2, !(v[1] & 1) ? 0 : v[0] <= 8 ? 1 : 2)
    }
    tramos(ruta, 0, 3)
    const n = ruta.length
    if (n >= 4) {
      const x = ruta[n - 2]
      const y = ruta[n - 1]
      const g = Math.atan2(y - ruta[n - 3], x - ruta[n - 4])
      for (const a of [2.5, -2.5]) t.push([3, x, y, x + 20 * Math.cos(g + a), y + 20 * Math.sin(g + a)])
    }
    // Si no alcanzan las piezas se quitan las primeras, que son las calles menores mas lejanas
    const lista = t.slice(Math.max(0, t.length - this.piezas.length))
    lista.forEach((p, i) => this.pieza(i, ...p))
    this.vaciar(lista.length)
  },

  abrirMusica() {
    if (this.musica || !this.xMapa.length) return // aun se esta armando la pantalla
    this.cerrarPregunta()
    this.encender(this.segundos)
    const base = this.hechos.length
    const texto = (x, y, w, h, tam, color, text) => this.crear(widget.TEXT, {
      x, y, w, h, text, text_size: tam, color, align_h: align.CENTER_H, align_v: align.CENTER_V, text_style: text_style.ELLIPSIS
    })
    const boton = (x, y, src, accion) => {
      const b = this.crear(widget.IMG, { x, y, w: 84, h: 84, src })
      b.addEventListener(event.CLICK_UP, () => this.mandar(accion))
      return b
    }
    try {
      this.crear(widget.FILL_RECT, { x: 0, y: 0, w: 320, h: 380, radius: 0, color: this.tema.fondo })
      texto(20, 18, 280, 30, 19, this.tema.ruta, 'Música')
      const titulo = texto(20, 54, 280, 40, 25, BLANCO, 'Música del teléfono')
      const artista = texto(20, 94, 280, 32, 20, TENUE, 'Cargando')
      boton(14, 138, 'm_ant.png', 'ant')
      const src = this.tema.dir + 'm_play.png'
      const play = boton(118, 138, src, 'play')
      boton(222, 138, 'm_sig.png', 'sig')
      boton(46, 226, 'm_menos.png', 'menos')
      const volumen = texto(130, 226, 60, 84, 19, TENUE, '')
      boton(190, 226, 'm_mas.png', 'mas')
      const volver = texto(50, 316, 220, 48, 20, BLANCO, 'Volver al mapa')
      volver.addEventListener(event.CLICK_UP, () => this.cerrarMusica())
      this.musica = { base, titulo, artista, volumen, play, src }
    } catch (e) {
      this.borrar(base) // sin memoria: se queda el mapa
      return
    }
    this.mandar('')
  },

  cerrarMusica() {
    if (!this.musica) return
    const base = this.musica.base
    this.musica = null
    this.borrar(base)
  },

  // La orden vacia solo pregunta que suena
  mandar(a) {
    this.pedir({ method: 'musica', params: { a } }, 4000, (error, m) => this.verMusica(!error && m && m.v !== undefined ? m : null))
  },

  // m: p, si suena; t, cancion; a, artista; v, volumen. null: el telefono no responde
  verMusica(m) {
    const panel = this.musica
    if (!panel) return
    this.escribir(panel.titulo, !m ? 'Sin conexión' : m.t || 'Música del teléfono', BLANCO)
    this.escribir(panel.artista, !m ? 'Abre AmazMaps en el teléfono' : m.a || (m.p ? 'Sonando' : 'En pausa'), TENUE)
    this.escribir(panel.volumen, m ? `${m.v}%` : '', TENUE)
    const src = this.tema.dir + (m && m.p ? 'm_pausa.png' : 'm_play.png')
    if (src === panel.src) return
    panel.src = src
    panel.play.setProperty(prop.MORE, { src })
  },

  // A la derecha, la musica; a la izquierda, de vuelta al mapa. true: el sistema no cierra la app con ese gesto
  deslizar(gesto) {
    if (gesto === GESTURE_RIGHT) this.abrirMusica()
    else if (gesto === GESTURE_LEFT && this.musica) this.cerrarMusica()
    else return false
    return true
  },

  // Al acercarte a un cruce vuelve el mapa, aunque estes en la musica
  avisarCruce() {
    this.cerrarMusica()
    this.vibrar()
  },

  // Cuatro pulsos cortos, uno por uno: este reloj no admite secuencias
  vibrar(veces = 4) {
    this.cancelar(this.pulso)
    this.vibrador.stop()
    this.vibrador.start({ mode: VIBRATOR_SCENE_SHORT_STRONG })
    if (veces > 1) this.pulso = this.luego(() => this.vibrar(veces - 1), 250)
  },

  onDestroy() {
    this.viva = false
    for (const id of this.esperas) clearTimeout(id)
    this.esperas = []
    this.vibrador.stop()
    setStatusBarVisible(true)
    offGesture()
    this.devolverBrillo()
    resetPageBrightTime()
    resetDropWristScreenOff()
    this.borrar(0) // para que la proxima vez empiece con la memoria libre
  }
}))
