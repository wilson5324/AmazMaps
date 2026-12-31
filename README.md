# AmazMaps

Mapa de cruces y rotondas en el reloj, para ir en moto.

![Vista previa en el Active Max](imagenes/vista_previa.png)

La app del teléfono calcula la ruta y prepara el mapa; la app del reloj lo pide y lo dibuja, con la salida resaltada. Antes se llamaba Cruces.

## Opciones

En el teléfono, en **Configuración**:

- **Tema:** Clásico o Vice, inspirado en el mapa de GTA 6. Cambia los colores del teléfono y del reloj.
- **Ajustes del reloj:** tiempo de pantalla encendida (15 segundos, 30 segundos, 1 minuto, 5 minutos o siempre), brillo y permiso para ver el nombre de la canción. Los cambios llegan al reloj en un segundo.
- **Trayectos:** velocidad promedio y máxima de cada viaje.
- **Modo desarrollador:** muestra un menú con la prueba de voz, la simulación del recorrido, los datos del viaje y los ajustes de batería.

Al girar la muñeca, el reloj vuelve al mapa. Encender la pantalla con ese gesto lo hace el propio reloj, así que debe estar activado en sus ajustes. Con la pantalla apagada, el reloj puede no vibrar en los cruces; la guía por voz del teléfono sigue sonando.

## Música

En el reloj, desliza a la derecha para controlar la música del teléfono: pausa, canción anterior o siguiente y volumen. Desliza a la izquierda para volver al mapa; al acercarte a un cruce vuelve solo.

Funciona con AmazMaps abierta en el teléfono o con un viaje en marcha. Para ver el nombre de la canción, Android exige dar acceso a las notificaciones; es opcional, y la app no las lee ni las guarda.

![Temas en el Active Max](imagenes/vista_previa_temas.png)

## Carpetas

| Ruta | Contenido |
| --- | --- |
| `codigo/android/` | App del teléfono (Android 8.1 o superior, arm64) |
| `codigo/reloj/` | App del Amazfit Active Max |
| `codigo/reloj-bip5/` | App del Amazfit Bip 5 |
| `codigo/herramientas/` | Iconos, vistas previas y pruebas simuladas de los relojes |
| `imagenes/` | Cómo se ven |
| `instaladores/` | APK del teléfono (0.7.0, anterior a los temas) y respaldo de los paquetes de los relojes |

## Requisitos

- Node.js (probado con la versión 24)
- Para la app del teléfono: JDK 17 y las herramientas de Android con la plataforma 35
- Para instalar en el reloj: cuenta de Zepp y modo de desarrollador activo en la app Zepp
- Para los iconos y vistas previas: Python con Pillow (`pip install pillow`)

Gradle busca Android en la variable `ANDROID_HOME`, o en `sdk.dir` dentro de `codigo/android/local.properties`.

## App del teléfono

Las opciones de arriba necesitan la 0.9.0, que hay que compilar. Para usar la 0.7.0 sin compilar, copia el APK de `instaladores/` al teléfono, ábrelo y acepta la ubicación precisa y las notificaciones.

Para compilarla y pasar las pruebas, desde `codigo/android`:

```powershell
.\gradlew.bat testDebugUnitTest assembleDebug
```

El resultado queda en `app/build/outputs/apk/debug/app-debug.apk`.

Para actualizar una instalación existente sin desinstalarla, hay que compilar con la misma clave de firma (`.android\debug.keystore`, en la carpeta de usuario). No compartas esa clave ni la subas al repositorio.

## Apps de los relojes

Desde `codigo/reloj` (Active Max) o `codigo/reloj-bip5` (Bip 5):

```powershell
npm ci
npx zeus build
```

Para instalar, inicia sesión y escanea el QR con la app Zepp del teléfono vinculado al reloj:

```powershell
npx zeus login
npx zeus preview -t "Amazfit Active Max"
```

Para el otro reloj usa `-t "Amazfit Bip 5"`. Los `.zab` no se abren en el teléfono ni en el reloj.

## Pruebas sin reloj

Desde `codigo/android` (usa internet):

```powershell
$env:CRUCES_SALIDA="C:\temp\rutas"
.\gradlew.bat testDebugUnitTest --tests "*RecorridoTest"
```

Desde `codigo/reloj-bip5`:

```powershell
node ..\herramientas\probar_bip5.mjs C:\temp\rutas\bip0.jsonl C:\temp\salida.json
```

Desde `codigo/reloj`:

```powershell
node ..\herramientas\probar_reloj.mjs C:\temp\rutas\r0.jsonl C:\temp\salida.json
```

## Servicios que usa

OpenFreeMap (mapa y calles), Valhalla (rutas) y Photon (direcciones).
