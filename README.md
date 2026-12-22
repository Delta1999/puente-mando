# Puente Mando

App Android que convierte el mando de manillar **LIVALL BR80** (pensado solo para los cascos de la marca) en un mando para música, para la app NConnect de la moto o para mover la pantalla del móvil. Mini proyecto de domingo.

## Modos

El botón de cámara cambia de modo y la app recuerda el último. Al abrir NConnect pasa sola a modo moto y, si hace falta, reconecta el mando.

| Botón | Música | Moto (NConnect) | Dpad |
|---|---|---|---|
| Arriba / abajo | Volumen | Lo que aprenda NConnect | Mover |
| Izquierda / derecha | Pista anterior / siguiente | Lo que aprenda NConnect | Mover |
| Centro | Play / pausa | Lo que aprenda NConnect | Aceptar |
| Voz | Asistente | Lo que aprenda NConnect | Atrás |

El modo dpad actúa sobre la pantalla del móvil. No está comprobado con Android Auto.

## Protocolo del BR80V3

Bluetooth LE, sin emparejar.

1. Activar las notificaciones de `0xA2A4`. No activar `0xA6A4`: el mando puede pasar a ese canal, que omite arriba, abajo y centro.
2. Escribir `FF` sin respuesta en `0xA2A3`. El mando contesta `FF` y empieza a enviar los botones.

| Botón | Pulsar | Soltar |
|---|---|---|
| Arriba | `06` | `26` |
| Abajo | `05` | `25` |
| Izquierda | `07` | `27` |
| Derecha | `08` | `28` |
| Centro | `09` | `29` |
| Cámara | `02` | `22` |
| Voz | `1D` | `2D` |

## Compilar e instalar

Necesita JDK 17 y el SDK de Android (plataforma 34 y build-tools 34.0.0). No usa Gradle. Android 13 o posterior.

Antes, pon la dirección Bluetooth de tu mando en `ADDRESS`, en `src/es/puente/mando/BridgeService.java`.

```bash
./build.sh
adb install -r puente-mando.apk
```

Al abrir la app hay que dar cuatro permisos:

- **Bluetooth**, para conectar con el mando.
- **Notificaciones**, para que se vean los avisos de conexión y de modo.
- **Accesibilidad**, para enviar el dpad. No lee la pantalla.
- **Acceso a notificaciones**, que Android exige para elegir a qué reproductor van las órdenes. No lee las notificaciones.

Proyecto personal, sin relación con LIVALL ni con NConnect.
