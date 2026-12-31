import { BaseSideService } from '@zeppos/zml/base/base-side'
import { messagingPlugin } from '@zeppos/zml/2.0/module/messaging/plugin/side'
import { musica, pedirMapa, pedirPosicion, terminar } from '../lib/puente'

BaseSideService.use(messagingPlugin)
AppSideService(BaseSideService({
  onInit() {},
  onRequest(pedido, responder) {
    const accion = { pos: pedirPosicion, mapa: pedirMapa, musica, terminar }[pedido.method]
    if (!accion) return responder('metodo desconocido', null)
    accion((opciones) => fetch(opciones), pedido.params || {})
      .then((r) => responder(null, r), (e) => responder(null, { error: String((e && e.message) || e).slice(0, 80) }))
  },
  onDestroy() {}
}))
