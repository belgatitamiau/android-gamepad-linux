<div align="center">
  <img src=".github/assets/logo.png" alt="GamepadBridge" width="120">
  <h1>GamepadBridge</h1>
</div>

<p align="center">
  <em>Turn your Android phone into a wireless Xbox 360 controller for your PC.</em>
</p>

<p align="center">
  <a href="https://github.com/belgatitamiau/android-gamepad-linux/releases"><img src="https://img.shields.io/github/v/release/belgatitamiau/android-gamepad-linux?style=flat&label=Release&labelColor=0b0d10&color=a3e635" alt="Latest release"></a>
  <a href="https://github.com/belgatitamiau/android-gamepad-linux/releases"><img src="https://img.shields.io/github/downloads/belgatitamiau/android-gamepad-linux/total?style=flat&label=Downloads&labelColor=0b0d10&color=a3e635" alt="Downloads"></a>
  <img src="https://img.shields.io/badge/Android-7.0%2B-3ddc84?style=flat&logo=android&logoColor=white&labelColor=0b0d10" alt="Android 7.0+">
  <img src="https://img.shields.io/badge/Linux-uinput-a3e635?style=flat&logo=linux&logoColor=white&labelColor=0b0d10" alt="Linux">
  <img src="https://img.shields.io/badge/Python-3.11%2B-3776ab?style=flat&logo=python&logoColor=white&labelColor=0b0d10" alt="Python 3.11+">
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-MIT-8b98a5?style=flat&labelColor=0b0d10" alt="MIT License"></a>
  <a href="https://github.com/belgatitamiau/android-gamepad-linux/stargazers"><img src="https://img.shields.io/github/stars/belgatitamiau/android-gamepad-linux?style=flat&label=Stars&labelColor=0b0d10&color=a3e635" alt="GitHub Stars"></a>
</p>

<div align="center">
  <img src=".github/assets/dashboard.png" alt="GamepadBridge dashboard with two connected players">
</div>

## What is GamepadBridge?

Plug the controller you already own into your phone and your PC sees a **real Xbox 360 gamepad**. The phone streams input over Wi-Fi to a small Python server, which injects it through Linux `uinput` — so Steam and every other game or emulator pick it up natively, with no drivers to install and no root.

Made for couch setups: a telescopic controller clipped to the phone, or any Bluetooth / USB-OTG pad your phone can see.

## Showcase

<table>
  <tr>
    <td width="50%"><img src=".github/assets/phone-connect.png" alt="Connect screen with QR pairing"></td>
    <td width="50%"><img src=".github/assets/phone-player.png" alt="Player screen with the battery bar"></td>
  </tr>
  <tr>
    <td><img src=".github/assets/phone-options.png" alt="Options panel with skins and switches"></td>
    <td><img src=".github/assets/phone-color.png" alt="Custom colour picker"></td>
  </tr>
</table>

## Features

**Play**
- Up to **4 players**, one phone each; every phone gets its own virtual controller.
- Works with **any controller the phone supports**: Bluetooth, USB-OTG or telescopic (tested with a GameSir X5 Lite).
- Games see a **real Xbox 360 pad** through `uinput`: Steam Input, XInput titles, emulators, anything.
- **Reconnects by itself** after a Wi-Fi blip (three attempts with backoff) and keeps your player number.

**Feel**
- **Force feedback**: rumble from the game is forwarded to the phone's vibration motor with its real amplitude and duration.
- **Low latency**: TCP_NODELAY, up to ~120 Hz reporting, unnoticeable on a local network.

**Make it yours**
- Five skins plus a **custom colour picker**; the whole palette derives from the hue you choose.
- **Battery bar** in the skin colour that stays visible in the screen-off blackout.
- **Screen-off mode**: double-tap to black the screen while keeping input alive.
- Battery and vibration toggles, saved across launches.

**Dashboard**
- Live per-player view: sticks, d-pad, buttons, triggers and a rumble indicator.
- Report rate and the virtual device node (`/dev/input/eventXX`) for each player.
- Event log for connects and disconnects, QR pairing and a copyable address.

## Quick start

1. **Phone** — download the APK from [Releases](https://github.com/belgatitamiau/android-gamepad-linux/releases) and install it.
2. **PC** — download the source zip from the same release, extract it and run the server:

   ```bash
   bash server/start.sh
   ```

   (or double-click `GamepadBridge.desktop`). The first run installs its Python dependencies and opens the dashboard.
3. **Pair** — open the app on your phone, scan the QR from the dashboard, connect your controller to the phone and play.

## Requirements

**PC**: Linux and Python 3.11 or newer. `evdev` is built on first run, so you may need a compiler and the Python headers (`gcc` + `python3-devel` on Fedora, `build-essential` + `python3-dev` on Debian/Ubuntu).

Writing to `/dev/uinput` needs a one-time udev rule:

```bash
echo 'KERNEL=="uinput", MODE="0666"' | sudo tee /etc/udev/rules.d/99-uinput.rules
sudo udevadm control --reload-rules && sudo udevadm trigger
```

**Phone**: Android 7.0 or newer. Keep the app in the foreground while playing: Android does not deliver gamepad input to background apps, and the screen-off mode is there to keep it awake while blacked out.

**Ports**: `60001/tcp` for gamepad data, `8080/tcp` for the dashboard (falls back to a free port if it is taken).

## How it works

```mermaid
flowchart LR
    C[Controller] --> P[Android app]
    P -- "20-byte reports · TCP 60001" --> S[Python server]
    S -- uinput --> V[Virtual Xbox 360 pad]
    V --> G[Game / Steam]
    G -- force feedback --> V
    V -- "EV_FF playback" --> S
    S -- "'V' messages" --> P
    P --> H[Phone vibration]
    S -- "live state · HTTP" --> D[Web dashboard]
```

The app captures controller events, packs the full pad state into a fixed 20-byte report and sends about 60 a second. The server writes each report into a virtual Xbox 360 device through `uinput`. The reverse path carries rumble commands, and a keepalive byte lets the phone notice when the PC goes away instead of pretending it is still connected.

## Development

```bash
# server
server/.venv/bin/python -m pytest server/tests     # wire format
server/.venv/bin/python server/tools/fftest.py     # pulse the rumble of pad 0

# android
cd android && ./gradlew testDebugUnitTest           # wire format
cd android && ./gradlew assembleDebug
```

Requires JDK 17 (Gradle 8.11.1 does not run on Java 25+) and Android SDK 34.

## FAQ

**Does it work with Steam?**
Yes. It shows up as an Xbox 360 controller, so Steam Input, Big Picture and every game treat it like a wired pad.

**Do I need root?**
No. The server runs as your user; only the one-time udev rule for `/dev/uinput` needs sudo.

**Why does the phone have to stay on?**
Android only delivers gamepad input to the focused app. Screen-off mode keeps the app focused while painting the screen black.

**Can I use more than one phone?**
Yes, up to four, each as a separate player.

**Windows?**
Planned through `vgamepad` / ViGEmBus; the current release targets Linux.

## Privacy

Everything stays on your local network. The app and the server do not talk to any external service, there is no telemetry and the dashboard loads nothing from the internet.

## Credits

- **Press Start 2P** font by CodeMan38, SIL Open Font License.
- Connection sound effects from a free *retro sounds FX* pack.
- Everything else in this repository is original work.

## License

[MIT](LICENSE) for the code. Bundled assets (font, sound effects) keep their own licenses.
