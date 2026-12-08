<p align="right">
  <a href="../README.md">EN</a> | <strong>ES</strong> | <a href="./README.pt-BR.md">PT</a> | <a href="./README.ja.md">JA</a> | <a href="./README.zh-CN.md">简</a> | <a href="./README.zh-TW.md">繁</a> | <a href="./README.ru.md">RU</a> | <a href="./README.ko.md">KO</a>
</p>

<div align="center">
  <img src="../.github/assets/logo.png" alt="KairoPad" width="120">
  <h1>KairoPad</h1>
</div>

<p align="center">
  <em>Usa tu teléfono Android como un gamepad Xbox 360 inalámbrico para tu PC: conectá cualquier control, GameSir, Xbox, DualShock u 8BitDo.</em>
</p>

<p align="center">
  <a href="https://github.com/belgatitamiau/kairopad-wifi/releases"><img src="../.github/assets/badges/release.svg" alt="Versión 1.3.1"></a>
  <img src="../.github/assets/badges/android.svg" alt="Android 7.0+">
  <img src="../.github/assets/badges/linux.svg" alt="Linux (uinput)">
  <img src="../.github/assets/badges/windows.svg" alt="Windows (ViGEmBus)">
  <img src="../.github/assets/badges/python.svg" alt="Python 3.11+">
  <img src="../.github/assets/badges/players.svg" alt="Hasta 4 jugadores">
  <img src="../.github/assets/badges/rumble.svg" alt="Soporte de vibración">
  <a href="LICENSE"><img src="../.github/assets/badges/license.svg" alt="Licencia MIT"></a>
</p>

<div align="center">
  <img src="../.github/assets/dashboard.png?v=2" alt="Panel de KairoPad con dos jugadores conectados">
</div>

## ¿Qué es KairoPad?

KairoPad convierte el control que ya tenés en un **gamepad Xbox 360 real** en tu PC. El teléfono envía la entrada por Wi-Fi a un pequeño servidor en Python, que la inyecta a través de `uinput` de Linux (o ViGEmBus en Windows): Steam y cualquier otro juego o emulador la detectan de forma nativa, sin root.

Pensado para jugar desde el sillón: un control telescópico enganchado al teléfono, o cualquier control Bluetooth / USB-OTG que el teléfono reconozca.

## Capturas

<table>
  <tr>
    <td width="50%"><img src="../.github/assets/phone-connect.png" alt="Pantalla de conexión con emparejamiento por QR"></td>
    <td width="50%"><img src="../.github/assets/phone-player.png" alt="Pantalla de jugador con la barra de batería"></td>
  </tr>
  <tr>
    <td><img src="../.github/assets/phone-options.png" alt="Panel de opciones con skins e interruptores"></td>
    <td><img src="../.github/assets/phone-color.png" alt="Selector de color personalizado"></td>
  </tr>
</table>

## Funciones

**Jugar**
- Hasta **4 jugadores**, un teléfono cada uno; cada teléfono obtiene su propio control virtual.
- Funciona con **cualquier control que el teléfono soporte**: Bluetooth, USB-OTG o telescópico (probado con un GameSir X5 Lite).
- Los juegos ven un **gamepad Xbox 360 real** a través de `uinput` en Linux y ViGEmBus en Windows: Steam Input, juegos XInput, emuladores, lo que sea.
- **Se reconecta solo** después de un corte de Wi-Fi (tres intentos con espera creciente) y conserva tu número de jugador.

**Sensación**
- **Fuerza de retorno**: la vibración del juego se envía al motor del teléfono con su amplitud y duración reales.
- **Baja latencia**: TCP_NODELAY, hasta ~120 Hz de reportes, imperceptible en una red local.

**Personalización**
- Cinco skins más un **selector de color personalizado**; toda la paleta se deriva del tono que elijas.
- **Barra de batería** en el color de la skin, visible incluso con la pantalla apagada.
- **Modo pantalla apagada**: doble toque para poner la pantalla en negro manteniendo la entrada activa.
- Interruptores de batería y vibración, guardados entre sesiones.

**Panel**
- Vista en vivo por jugador: sticks, cruceta, botones, gatillos e indicador de vibración.
- Frecuencia de reportes y nodo del dispositivo virtual (`/dev/input/eventXX`) de cada jugador.
- Registro de eventos de conexión y desconexión, emparejamiento por QR y dirección copiable.

## Controles compatibles

Funciona cualquier control que tu teléfono Android pueda ver, porque es el teléfono quien lo lee:

| Control | Conexión | Estado |
|---|---|---|
| GameSir X5 Lite | USB-C | probado |
| Xbox / Xbox Elite | Bluetooth | esperado |
| DualShock 4 / DualSense | Bluetooth | esperado |
| 8BitDo | Bluetooth | esperado |
| Switch Pro | Bluetooth | esperado |

## Inicio rápido

1. **Teléfono** — descargá el APK desde [Releases](https://github.com/belgatitamiau/kairopad-wifi/releases) e instalalo.
2. **PC** — descargá el zip del código fuente desde el mismo release y extraelo.

   **Windows**: hacé doble clic en `KairoPad.bat`. La primera ejecución crea el entorno virtual, instala las dependencias de Python, ofrece instalar ViGEmBus y abre el panel. La consola muestra un QR escaneable y cuántos gamepads hay conectados (`n/4`), y deja el log del servidor en `%TEMP%\kairopad-server.log`. Si el teléfono no llega a la PC, corré `KairoPad.bat -Firewall`.

   **Linux**:

   ```bash
   bash server/start.sh
   ```

   (o hacé doble clic en `KairoPad.desktop`). La primera ejecución instala sus dependencias de Python y abre el panel.
3. **Emparejar** — abrí la app en el teléfono, escaneá el QR del panel, conectá el control al teléfono y jugá.

## Requisitos

**PC**: Linux o Windows 10/11, y Python 3.11 o superior.

En Linux, `evdev` se compila en la primera ejecución, así que puede que necesites un compilador y las cabeceras de Python (`gcc` + `python3-devel` en Fedora, `build-essential` + `python3-dev` en Debian/Ubuntu). Escribir en `/dev/uinput` requiere una regla udev, una sola vez:

```bash
echo 'KERNEL=="uinput", MODE="0666"' | sudo tee /etc/udev/rules.d/99-uinput.rules
sudo udevadm control --reload-rules && sudo udevadm trigger
```

En Windows los gamepads pasan por [ViGEmBus](https://github.com/nefarius/ViGEmBus): el servidor ofrece descargarlo e instalarlo la primera vez que falta. Windows puede pedir permiso de firewall la primera vez que Python escucha; si el teléfono no llega a la PC, corré `KairoPad.bat -Firewall` para agregar la regla de entrada.

**Teléfono**: Android 7.0 o superior. Mantené la app en primer plano mientras jugás: Android no entrega la entrada de gamepad a apps en segundo plano, y el modo pantalla apagada existe para mantenerla despierta con la pantalla en negro.

**Puertos**: `60001/tcp` para los datos del gamepad, `8080/tcp` para el panel (si está ocupado, usa un puerto libre).

## Cómo funciona

```mermaid
flowchart LR
    C[Control] --> P[App Android]
    P -- "reportes de 20 bytes · TCP 60001" --> S[Servidor Python]
    S -- "uinput · ViGEmBus" --> V[Gamepad Xbox 360 virtual]
    V --> G[Juego / Steam]
    G -- fuerza de retorno --> V
    V -- "reproducción EV_FF" --> S
    S -- "mensajes 'V'" --> P
    P --> H[Vibración del teléfono]
    S -- "estado en vivo · HTTP" --> D[Panel web]
```

La app captura los eventos del control, empaqueta el estado completo en un reporte fijo de 20 bytes y envía unos 60 por segundo. El servidor escribe cada reporte en un dispositivo Xbox 360 virtual a través de `uinput` en Linux o ViGEmBus en Windows. El camino inverso lleva los comandos de vibración, y un byte de keepalive permite que el teléfono detecte que la PC desapareció en lugar de creer que sigue conectado.

## Desarrollo

```bash
# servidor (Linux)
server/.venv/bin/python -m pytest server/tests     # formato del paquete
server/.venv/bin/python server/tools/fftest.py     # pulsa la vibración del pad 0

# servidor (Windows)
server\.venv\Scripts\python -m pytest server/tests

# android
cd android && ./gradlew testDebugUnitTest           # formato del paquete
cd android && ./gradlew assembleDebug
```

Requiere JDK 17 (Gradle 8.11.1 no funciona en Java 25+) y Android SDK 34.

## Preguntas frecuentes

**¿Puedo usar mi control GameSir en la PC?**
Sí: conectalo al teléfono, abrí KairoPad y escaneá el QR del panel. La PC lo recibe como un gamepad Xbox 360 normal.

**¿Funciona con Steam?**
Sí. Aparece como un control Xbox 360, así que Steam Input, Big Picture y cualquier juego lo tratan como un gamepad con cable.

**¿Necesito root?**
No. El servidor corre con tu usuario; solo la regla udev de `/dev/uinput` necesita sudo, una vez.

**¿Por qué el teléfono tiene que quedar prendido?**
Android solo entrega la entrada de gamepad a la app en foco. El modo pantalla apagada la mantiene en foco mientras pinta la pantalla de negro.

**¿Puedo usar más de un teléfono?**
Sí, hasta cuatro, cada uno como un jugador separado.

**¿Windows?**
Sí: en Windows 10/11 los gamepads se crean a través de ViGEmBus, que el lanzador ofrece instalar. La vibración también funciona: la velocidad de los motores del juego se reenvía al teléfono.

## Privacidad

Todo queda en tu red local. La app y el servidor no se comunican con ningún servicio externo, no hay telemetría y el panel no carga nada de internet.

## Créditos

- Fuente **Press Start 2P** de CodeMan38, SIL Open Font License.
- Efectos de sonido de conexión de un pack gratuito *retro sounds FX*.
- Todo lo demás en este repositorio es trabajo original.

## Licencia

[MIT](../LICENSE) para el código. Los recursos incluidos (fuente, efectos de sonido) mantienen sus propias licencias.
