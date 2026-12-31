import './lib/promesa'
import { BaseApp } from '@zeppos/zml/base/base-app'
import { appPlugin } from '@zeppos/zml/2.0/module/messaging/plugin/app'

// La entrada normal de zml pide un sistema 3.0; el Bip 5 usa 2.1
BaseApp.use(appPlugin)
App(BaseApp({ onCreate() {}, onDestroy() {} }))
