// El sistema 2.1 del Bip 5 puede no atender las promesas propias del motor. Al quitarlas, zml instala las suyas,
// que funcionan con temporizadores. Debe importarse antes que zml. Por lo mismo, en el reloj no se usa async/await.
globalThis.Promise = undefined
