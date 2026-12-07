<p align="right">
  <strong>EN</strong> | <a href="./docs/README.es.md">ES</a> | <a href="./docs/README.pt-BR.md">PT</a> | <a href="./docs/README.ja.md">JA</a> | <a href="./docs/README.zh-CN.md">简</a> | <a href="./docs/README.zh-TW.md">繁</a> | <a href="./docs/README.ru.md">RU</a> | <a href="./docs/README.ko.md">KO</a>
</p>

<div align="center">
  <img src=".github/assets/logo.png" alt="KairoPad" width="120">
  <h1>KairoPad</h1>
</div>

<p align="center">
  <em>Use your Android phone as a wireless Xbox 360 gamepad for your PC — plug in any controller: GameSir, Xbox, DualShock or 8BitDo.</em>
</p>

<p align="center">
  <a href="https://github.com/belgatitamiau/kairopad-wifi/releases"><img src=".github/assets/badges/release.svg" alt="Release 1.3.1"></a>
  <img src=".github/assets/badges/android.svg" alt="Android 7.0+">
  <img src=".github/assets/badges/linux.svg" alt="Linux (uinput)">
  <img src=".github/assets/badges/python.svg" alt="Python 3.11+">
  <img src=".github/assets/badges/players.svg" alt="Up to 4 players">
  <img src=".github/assets/badges/rumble.svg" alt="Rumble support">
  <a href="LICENSE"><img src=".github/assets/badges/license.svg" alt="MIT License"></a>
</p>

<div align="center">
  <img src=".github/assets/dashboard.png" alt="KairoPad dashboard with two connected players">
</div>

## What is KairoPad?

KairoPad turns the controller you already own into a **real Xbox 360 gamepad** on your PC. The phone streams input over Wi-Fi to a small Python server, which injects it through Linux `uinput` — so Steam and every other game or emulator pick it up natively, with no drivers to install and no root.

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

## Supported controllers

Any controller your Android phone can see works, because the phone does the reading:

| Controller | Connection | Status |
|---|---|---|
| GameSir X5 Lite | USB-C | tested |
| Xbox / Xbox Elite | Bluetooth | expected |
| DualShock 4 / DualSense | Bluetooth | expected |
| 8BitDo | Bluetooth | expected |
| Switch Pro | Bluetooth | expected |

## Quick start

1. **Phone** — download the APK from [Releases](https://github.com/belgatitamiau/kairopad-wifi/releases) and install it.
2. **PC** — download the source zip from the same release, extract it and run the server:

   ```bash
   bash server/start.sh
   ```

   (or double-click `KairoPad.desktop`). The first run installs its Python dependencies and opens the dashboard.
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

### Dashboard dev mode

Designing the dashboard is easier when you can point at things:

```bash
pnpm dev      # http://127.0.0.1:8090, notes overlay + live reload
pnpm notes    # list the notes in the terminal
```

Press **Anotar** (or `Alt+N`), click any element and write what should change. Notes are saved to `notes/dashboard-notes.json` and stay out of git.

Requires JDK 17 (Gradle 8.11.1 does not run on Java 25+) and Android SDK 34.

## FAQ

**Can I use my GameSir controller on my PC?**
Yes: connect it to the phone, open KairoPad and scan the dashboard QR. The PC receives it as a normal Xbox 360 pad.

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
