import { BaseSideService } from '@zeppos/zml/base-side'
import { musica, pedirMapa, pedirPosicion, terminar } from '../lib/puente'

AppSideService(BaseSideService({
  onInit() {},
  onRequest(pedido, responder) {
    const accion = { pos: pedirPosicion, mapa: pedirMapa, musica, terminar }[pedido.method]
    if (!accion) return responder('metodo desconocido', null)
    accion((opciones) => this.fetch(opciones), pedido.params || {})
      .then((r) => responder(null, r), (e) => responder(null, { error: String((e && e.message) || e).slice(0, 80) }))
  },
  onDestroy() {}
}))
