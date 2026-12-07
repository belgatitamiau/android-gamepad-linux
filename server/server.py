import asyncio
import json
import math
import struct
import time
import socket
import io
import base64
import hashlib
import threading
import os
import sys
import platform
import subprocess
import signal
import importlib
import ctypes
import errno

SYSTEM = platform.system()

def check_vigembus_installed() -> bool:
    if SYSTEM != "Windows":
        return True
    try:
        import winreg
        key = winreg.OpenKey(winreg.HKEY_LOCAL_MACHINE, r"System\CurrentControlSet\Services\ViGEmBus")
        winreg.CloseKey(key)
        return True
    except FileNotFoundError:
        return False

def install_vigembus_driver():
    import urllib.request
    import tempfile
    import ctypes
    
    url = "https://github.com/nefarius/ViGEmBus/releases/download/v1.22.0/ViGEmBus_Setup_1.22.0.exe"
    temp_dir = tempfile.gettempdir()
    installer_path = os.path.join(temp_dir, "ViGEmBus_Setup_1.22.0.exe")
    
    print("[*] ViGEmBus driver not found. Downloading installer...")
    try:
        urllib.request.urlretrieve(url, installer_path)
        print(f"[*] Downloaded installer to {installer_path}")
        print("[*] Launching installer with Admin privileges. Please approve the UAC prompt...")
        
        ret = ctypes.windll.shell32.ShellExecuteW(
            None, "runas", installer_path, "/passive /norestart", None, 1
        )
        if ret <= 32:
            print("[!] UAC elevation failed or was denied by the user. ViGEmBus driver is required on Windows.")
            sys.exit(1)
        else:
            print("[*] ViGEmBus installer launched. Please complete the installation.")
            print("[*] Once installed, restart this server script.")
            sys.exit(0)
    except Exception as e:
        print(f"[!] Error downloading or installing ViGEmBus: {e}")
        sys.exit(1)

def _missing_deps():
    """Return the pip specs for dependencies that are not importable yet."""
    missing = []
    try:
        globals()["qrcode"] = __import__("qrcode")
        __import__("PIL")  # qrcode's PNG output needs Pillow
    except ImportError:
        missing.append("qrcode[pil]")
    if SYSTEM == "Linux":
        try:
            globals()["evdev"] = __import__("evdev")
        except ImportError:
            missing.append("evdev")
    elif SYSTEM == "Windows":
        try:
            globals()["vgamepad"] = __import__("vgamepad")
        except ImportError:
            missing.append("vgamepad")
    return missing


def auto_install_dependencies():
    missing = _missing_deps()
    if not missing:
        return
    print(f"[*] Missing dependencies for {SYSTEM}: {missing}. Installing...")
    try:
        subprocess.check_call([sys.executable, "-m", "pip", "install"] + missing)
        print("[*] Successfully installed dependencies.")
    except Exception as e:
        print(f"[!] Error installing dependencies: {e}. Trying with --user...")
        try:
            subprocess.check_call([sys.executable, "-m", "pip", "install", "--user"] + missing)
            print("[*] Successfully installed dependencies with --user.")
        except Exception as e2:
            print(f"[!] Error installing dependencies with --user: {e2}")
            if SYSTEM == "Linux" and "evdev" in missing:
                print("[!] evdev needs a C compiler and Python headers to build:")
                print("    Debian/Ubuntu: sudo apt install build-essential python3-dev")
                print("    Fedora:        sudo dnf install gcc python3-devel")
            sys.exit(1)
    importlib.invalidate_caches()
    still_missing = _missing_deps()
    if still_missing:
        print(f"[!] Dependencies still missing after install: {still_missing}")
        sys.exit(1)


auto_install_dependencies()

# evdev is imported only after dependency installation, so a fresh machine
# can bootstrap it instead of crashing at import time.
if SYSTEM == "Linux":
    import fcntl
    from evdev import UInput, ecodes as e, AbsInfo, InputDevice, ff  # noqa: E402

# -------------------------------------------------------------------
# Force feedback ioctls
# -------------------------------------------------------------------
# For uinput devices the kernel forwards force feedback to the userspace
# driver through the uinput fd:
#   * effect uploads arrive as EV_UINPUT / UI_FF_UPLOAD events and must be
#     answered with UI_BEGIN_FF_UPLOAD + UI_END_FF_UPLOAD, otherwise the
#     kernel blocks the caller for 30s and fails with -ETIMEDOUT.
#   * playback arrives as EV_FF events (code = effect id, value = repeat
#     count, 0 = stop).
# evdev 2.0.0's UInput.begin_upload/end_upload are unusable (they assign a
# non-existent ``effect_id`` attribute and call a missing ``.dll``), so the
# ioctl numbers are built here. Values mirror include/uapi/linux/uinput.h.

def _ioc(direction: int, nr: int, size: int) -> int:
    # Linux asm-generic _IOC(): dir << 30 | size << 16 | type << 8 | nr
    return (direction << 30) | (size << 16) | (ord('U') << 8) | nr


if SYSTEM == "Linux":
    _IOC_WRITE = 1
    _IOC_READ = 2
    UI_BEGIN_FF_UPLOAD = _ioc(_IOC_READ | _IOC_WRITE, 200, ctypes.sizeof(ff.UInputUpload))
    UI_END_FF_UPLOAD = _ioc(_IOC_WRITE, 201, ctypes.sizeof(ff.UInputUpload))
    UI_BEGIN_FF_ERASE = _ioc(_IOC_READ | _IOC_WRITE, 202, ctypes.sizeof(ff.UInputErase))
    UI_END_FF_ERASE = _ioc(_IOC_WRITE, 203, ctypes.sizeof(ff.UInputErase))


def _ff_amplitude(magnitude: int) -> int:
    """Map a 16-bit FF magnitude to the 0..255 amplitude phones accept."""
    return min(255, round(magnitude * 255 / 65535))

# -------------------------------------------------------------------
# Button bit definitions
# -------------------------------------------------------------------
BIT_MAP = {
    'A':      1 << 0,
    'B':      1 << 1,
    'X':      1 << 2,
    'Y':      1 << 3,
    'LB':     1 << 4,
    'RB':     1 << 5,
    'LT(d)':  1 << 6,
    'RT(d)':  1 << 7,
    'SELECT': 1 << 8,
    'START':  1 << 9,
    'L3':     1 << 10,
    'R3':     1 << 11,
    'DPAD_UP':    1 << 12,
    'DPAD_DOWN':  1 << 13,
    'DPAD_LEFT':  1 << 14,
    'DPAD_RIGHT': 1 << 15,
    'HOME':   1 << 16,
}

if SYSTEM == "Linux":
    # evdev capabilities including FF_RUMBLE for force feedback
    XBOX_CAPS = {
        e.EV_KEY: [
            e.BTN_A, e.BTN_B, e.BTN_X, e.BTN_Y,
            e.BTN_TL, e.BTN_TR, e.BTN_SELECT, e.BTN_START,
            e.BTN_MODE, e.BTN_THUMBL, e.BTN_THUMBR,
        ],
        e.EV_ABS: [
            (e.ABS_X, AbsInfo(value=0, min=-32768, max=32767, fuzz=0, flat=0, resolution=0)),
            (e.ABS_Y, AbsInfo(value=0, min=-32768, max=32767, fuzz=0, flat=0, resolution=0)),
            (e.ABS_RX, AbsInfo(value=0, min=-32768, max=32767, fuzz=0, flat=0, resolution=0)),
            (e.ABS_RY, AbsInfo(value=0, min=-32768, max=32767, fuzz=0, flat=0, resolution=0)),
            (e.ABS_Z,  AbsInfo(value=0, min=0, max=255, fuzz=0, flat=0, resolution=0)),
            (e.ABS_RZ, AbsInfo(value=0, min=0, max=255, fuzz=0, flat=0, resolution=0)),
            (e.ABS_HAT0X, AbsInfo(value=0, min=-1, max=1, fuzz=0, flat=0, resolution=0)),
            (e.ABS_HAT0Y, AbsInfo(value=0, min=-1, max=1, fuzz=0, flat=0, resolution=0)),
        ],
        e.EV_FF: [e.FF_RUMBLE],
    }
else:
    XBOX_CAPS = {}


class GamepadState:
    def __init__(self):
        self.buttons = 0
        self.lx = 0
        self.ly = 0
        self.rx = 0
        self.ry = 0
        self.lt = 0
        self.rt = 0
        self.gamepad_id = 0
        self.last_seen = 0.0

    def apply_android_report(self, data: bytes):
        if len(data) < 16:
            return
        self.gamepad_id = data[1]
        self.buttons = struct.unpack_from('<I', data, 2)[0]
        self.lx = struct.unpack_from('<h', data, 6)[0]
        self.ly = struct.unpack_from('<h', data, 8)[0]
        self.rx = struct.unpack_from('<h', data, 10)[0]
        self.ry = struct.unpack_from('<h', data, 12)[0]
        self.lt = data[14]
        self.rt = data[15]
        self.last_seen = time.time()

    def as_dict(self):
        pressed = [k for k, v in BIT_MAP.items() if self.buttons & v]
        connected = (time.time() - self.last_seen) < 2.0
        dpad = self._dpad_str()
        mag_left = min(math.hypot(self.lx / 32767, self.ly / 32767), 1.0)
        mag_right = min(math.hypot(self.rx / 32767, self.ry / 32767), 1.0)
        angle_left = (math.degrees(math.atan2(-self.ly, self.lx)) % 360) if mag_left > 0.001 else 0.0
        angle_right = (math.degrees(math.atan2(-self.ry, self.rx)) % 360) if mag_right > 0.001 else 0.0
        return {
            'lx': self.lx, 'ly': self.ly,
            'rx': self.rx, 'ry': self.ry,
            'left_angle': round(angle_left, 1),
            'left_mag': round(mag_left, 3),
            'right_angle': round(angle_right, 1),
            'right_mag': round(mag_right, 3),
            'lt': self.lt, 'rt': self.rt,
            'dpad': dpad,
            'buttons': pressed,
            'gamepad_id': self.gamepad_id,
            'connected': connected,
        }

    def _dpad_str(self):
        if self.buttons & BIT_MAP['DPAD_UP']:
            if self.buttons & BIT_MAP['DPAD_RIGHT']: return 'up-right'
            if self.buttons & BIT_MAP['DPAD_LEFT']: return 'up-left'
            return 'up'
        if self.buttons & BIT_MAP['DPAD_DOWN']:
            if self.buttons & BIT_MAP['DPAD_RIGHT']: return 'down-right'
            if self.buttons & BIT_MAP['DPAD_LEFT']: return 'down-left'
            return 'down'
        if self.buttons & BIT_MAP['DPAD_LEFT']: return 'left'
        if self.buttons & BIT_MAP['DPAD_RIGHT']: return 'right'
        return 'neutral'


# -------------------------------------------------------------------
# Virtual Gamepad (runs in its own thread)
# -------------------------------------------------------------------

class VirtualGamepad:
    def __init__(self, gamepad_id: int, on_rumble=None):
        self.gamepad_id = gamepad_id
        self.device = None
        self._lock = threading.Lock()
        self._effects = {}           # effect id -> (strong, weak, length_ms)
        self._on_rumble = on_rumble  # callback: (gamepad_id, strong, weak, duration_ms)
        self._create()
        if SYSTEM == "Linux" and self.device is not None:
            self._start_ff_monitor()

    def _create(self):
        try:
            if SYSTEM == "Linux":
                # evdev.UInput is used for FF_RUMBLE support
                self.device = UInput(
                    XBOX_CAPS,
                    name=f'GamepadBridge Gamepad {self.gamepad_id}',
                    vendor=0x045e, product=0x028e, version=0x110,
                )
                print(f'[uinput] Created virtual gamepad #{self.gamepad_id} with FF_RUMBLE')
            elif SYSTEM == "Windows":
                self.device = vgamepad.VX360Gamepad()
                print(f'[vgamepad] Created virtual gamepad #{self.gamepad_id}')
        except Exception as e:
            tag = "uinput" if SYSTEM == "Linux" else "vgamepad"
            print(f'[{tag}] Failed to create gamepad #{self.gamepad_id}: {e}')
            self.device = None

    def _start_ff_monitor(self):
        """Background thread: answer FF requests and forward playback."""
        def _monitor():
            try:
                for event in self.device.read_loop():
                    if event.type == e.EV_UINPUT:
                        if event.code == e.UI_FF_UPLOAD:
                            self._handle_ff_upload(event.value)
                        elif event.code == e.UI_FF_ERASE:
                            self._handle_ff_erase(event.value)
                    elif event.type == e.EV_FF:
                        self._handle_ff_playback(event.code, event.value)
            except Exception:
                # device closed or removed — expected on shutdown
                pass
        threading.Thread(target=_monitor, daemon=True, name=f'ff-{self.gamepad_id}').start()

    def _handle_ff_upload(self, request_id: int):
        upload = ff.UInputUpload()
        upload.request_id = request_id
        try:
            fcntl.ioctl(self.device.fd, UI_BEGIN_FF_UPLOAD, upload)
            effect = upload.effect
            if effect.type == e.FF_RUMBLE:
                rumble = effect.u.ff_rumble_effect
                self._effects[effect.id] = (
                    rumble.strong_magnitude,
                    rumble.weak_magnitude,
                    effect.ff_replay.length,
                )
                upload.retval = 0
            else:
                # Only FF_RUMBLE is advertised, so anything else is a bug.
                upload.retval = -errno.EINVAL
        except OSError as ex:
            print(f'[ff] Upload request {request_id} failed: {ex}')
        try:
            fcntl.ioctl(self.device.fd, UI_END_FF_UPLOAD, upload)
        except OSError:
            pass

    def _handle_ff_erase(self, request_id: int):
        erase = ff.UInputErase()
        erase.request_id = request_id
        try:
            fcntl.ioctl(self.device.fd, UI_BEGIN_FF_ERASE, erase)
            self._effects.pop(erase.effect_id, None)
            erase.retval = 0
        except OSError as ex:
            print(f'[ff] Erase request {request_id} failed: {ex}')
        try:
            fcntl.ioctl(self.device.fd, UI_END_FF_ERASE, erase)
        except OSError:
            pass

    def _handle_ff_playback(self, effect_id: int, value: int):
        if value <= 0:
            self._send_rumble(0, 0, 0)
            return
        effect = self._effects.get(effect_id)
        if effect is None:
            return
        strong, weak, length = effect
        # length 0 means "until stopped"; the phone needs a finite duration.
        duration = length if length > 0 else 60000
        self._send_rumble(_ff_amplitude(strong), _ff_amplitude(weak), duration)

    def _send_rumble(self, strong: int, weak: int, duration_ms: int):
        if self._on_rumble:
            self._on_rumble(self.gamepad_id, strong, weak, duration_ms)

    def update(self, state: GamepadState):
        if self.device is None:
            return
        with self._lock:
            try:
                if SYSTEM == "Linux":
                    d = self.device
                    d.write(e.EV_KEY, e.BTN_A, 1 if state.buttons & BIT_MAP['A'] else 0)
                    d.write(e.EV_KEY, e.BTN_B, 1 if state.buttons & BIT_MAP['B'] else 0)
                    d.write(e.EV_KEY, e.BTN_X, 1 if state.buttons & BIT_MAP['X'] else 0)
                    d.write(e.EV_KEY, e.BTN_Y, 1 if state.buttons & BIT_MAP['Y'] else 0)
                    d.write(e.EV_KEY, e.BTN_TL, 1 if state.buttons & BIT_MAP['LB'] else 0)
                    d.write(e.EV_KEY, e.BTN_TR, 1 if state.buttons & BIT_MAP['RB'] else 0)
                    d.write(e.EV_KEY, e.BTN_SELECT, 1 if state.buttons & BIT_MAP['SELECT'] else 0)
                    d.write(e.EV_KEY, e.BTN_START, 1 if state.buttons & BIT_MAP['START'] else 0)
                    d.write(e.EV_KEY, e.BTN_MODE, 1 if state.buttons & BIT_MAP['HOME'] else 0)
                    d.write(e.EV_KEY, e.BTN_THUMBL, 1 if state.buttons & BIT_MAP['L3'] else 0)
                    d.write(e.EV_KEY, e.BTN_THUMBR, 1 if state.buttons & BIT_MAP['R3'] else 0)
                    d.write(e.EV_ABS, e.ABS_X, state.lx)
                    d.write(e.EV_ABS, e.ABS_Y, state.ly)
                    d.write(e.EV_ABS, e.ABS_RX, state.rx)
                    d.write(e.EV_ABS, e.ABS_RY, state.ry)
                    d.write(e.EV_ABS, e.ABS_Z, state.lt)
                    d.write(e.EV_ABS, e.ABS_RZ, state.rt)
                    hx, hy = 0, 0
                    if state.buttons & BIT_MAP['DPAD_LEFT']: hx = -1
                    elif state.buttons & BIT_MAP['DPAD_RIGHT']: hx = 1
                    if state.buttons & BIT_MAP['DPAD_UP']: hy = -1
                    elif state.buttons & BIT_MAP['DPAD_DOWN']: hy = 1
                    d.write(e.EV_ABS, e.ABS_HAT0X, hx)
                    d.write(e.EV_ABS, e.ABS_HAT0Y, hy)
                    d.syn()
                elif SYSTEM == "Windows":
                    d = self.device
                    
                    mapping = {
                        'A': vgamepad.XUSB_BUTTON.XUSB_GAMEPAD_A,
                        'B': vgamepad.XUSB_BUTTON.XUSB_GAMEPAD_B,
                        'X': vgamepad.XUSB_BUTTON.XUSB_GAMEPAD_X,
                        'Y': vgamepad.XUSB_BUTTON.XUSB_GAMEPAD_Y,
                        'LB': vgamepad.XUSB_BUTTON.XUSB_GAMEPAD_LEFT_SHOULDER,
                        'RB': vgamepad.XUSB_BUTTON.XUSB_GAMEPAD_RIGHT_SHOULDER,
                        'SELECT': vgamepad.XUSB_BUTTON.XUSB_GAMEPAD_BACK,
                        'START': vgamepad.XUSB_BUTTON.XUSB_GAMEPAD_START,
                        'HOME': vgamepad.XUSB_BUTTON.XUSB_GAMEPAD_GUIDE,
                        'L3': vgamepad.XUSB_BUTTON.XUSB_GAMEPAD_LEFT_THUMB,
                        'R3': vgamepad.XUSB_BUTTON.XUSB_GAMEPAD_RIGHT_THUMB,
                        'DPAD_UP': vgamepad.XUSB_BUTTON.XUSB_GAMEPAD_DPAD_UP,
                        'DPAD_DOWN': vgamepad.XUSB_BUTTON.XUSB_GAMEPAD_DPAD_DOWN,
                        'DPAD_LEFT': vgamepad.XUSB_BUTTON.XUSB_GAMEPAD_DPAD_LEFT,
                        'DPAD_RIGHT': vgamepad.XUSB_BUTTON.XUSB_GAMEPAD_DPAD_RIGHT,
                    }
                    
                    for name, button_val in mapping.items():
                        if state.buttons & BIT_MAP[name]:
                            d.press_button(button=button_val)
                        else:
                            d.release_button(button=button_val)
                    
                    d.left_joystick(x_value=state.lx, y_value=-state.ly)
                    d.right_joystick(x_value=state.rx, y_value=-state.ry)
                    
                    d.left_trigger(value=state.lt)
                    d.right_trigger(value=state.rt)
                    
                    d.update()
            except Exception:
                pass



# -------------------------------------------------------------------
# Server
# -------------------------------------------------------------------

class GamepadBridgeServer:
    MAX_GAMEPADS = 4
    ACK_INTERVAL = 0.25  # seconds between keepalive bytes to the phone

    def __init__(self):
        self.states = [GamepadState() for _ in range(self.MAX_GAMEPADS)]
        self.virtual = [VirtualGamepad(i, on_rumble=self._on_rumble) for i in range(self.MAX_GAMEPADS)]
        self.ws_clients: set[asyncio.StreamWriter] = set()
        self._ws_lock = threading.Lock()
        self._tcp_slots: dict[str, int] = {}  # addr -> server slot
        self._tcp_lock = threading.Lock()
        self._slot_writers: dict[int, tuple[asyncio.StreamWriter, asyncio.AbstractEventLoop]] = {}

    def _claim_slot(self, ip: str, addr_key: str):
        """Allocate a slot, reclaiming stale sessions from the same phone.

        A phone that reconnects comes back with a new source port. If the old
        socket has not timed out yet, the new connection takes over its slot so
        the player keeps the same number. Returns (slot, stale) where stale is
        a list of (slot, writer_info) belonging to the previous connection.
        """
        stale = []
        with self._tcp_lock:
            for key in list(self._tcp_slots):
                if key == addr_key or key.rsplit(':', 1)[0] != ip:
                    continue
                old_slot = self._tcp_slots.pop(key)
                stale.append((old_slot, self._slot_writers.pop(old_slot, None)))
            used = set(self._tcp_slots.values())
            slot = None
            if stale:
                slot = min(s for s, _ in stale)
            if slot is None or slot in used:
                slot = next((s for s in range(self.MAX_GAMEPADS) if s not in used), None)
            if slot is None:
                return None, stale
            self._tcp_slots[addr_key] = slot
            self.states[slot] = GamepadState()
            self.states[slot].gamepad_id = slot
            return slot, stale

    def _free_tcp_slot(self, addr: str):
        with self._tcp_lock:
            slot = self._tcp_slots.pop(addr, None)
            if slot is not None and self._slot_writers.get(slot) is None:
                self.states[slot] = GamepadState()
                self.states[slot].gamepad_id = slot

    # -- Force feedback / rumble ------------------------------------

    def _on_rumble(self, gamepad_id: int, strong: int, weak: int, duration_ms: int):
        """Called from the FF monitor thread — forward vibration to Android."""
        if gamepad_id >= self.MAX_GAMEPADS:
            return
        writer_info = self._slot_writers.get(gamepad_id)
        if writer_info is None:
            return
        writer, loop = writer_info
        asyncio.run_coroutine_threadsafe(
            self._send_vibrate_cmd(writer, strong, weak, duration_ms), loop
        )

    async def _send_vibrate_cmd(self, writer, strong: int, weak: int, duration_ms: int):
        """Send 'V' + strong + weak + duration(LE u16); all zero means stop."""
        try:
            writer.write(b'V' + bytes([strong, weak]) + struct.pack('<H', duration_ms))
            await writer.drain()
        except Exception:
            pass

    # -- uinput thread worker ---------------------------------------

    def _uinput_worker(self, gid: int):
        vgp = self.virtual[gid]
        vgp.update(self.states[gid])

    # -- TCP gamepad data handler (port 60001) -----------------------

    async def handle_gamepad_client(self, reader: asyncio.StreamReader, writer: asyncio.StreamWriter):
        addr = writer.get_extra_info('peername')
        ip = addr[0]
        addr_key = f'{ip}:{addr[1]}'
        print(f'[tcp] Gamepad client connected: {addr_key}')
        slot, stale = self._claim_slot(ip, addr_key)
        for old_slot, info in stale:
            print(f'[tcp] Reclaiming slot {old_slot} from a stale session of {ip}')
            if info is not None:
                old_writer, _ = info
                try:
                    old_writer.close()
                except Exception:
                    pass
        if slot is None:
            print(f'[tcp] No free slots for {addr_key}, rejecting')
            writer.close()
            return
        print(f'[tcp] Assigned slot {slot} to {addr_key}')
        player_num = slot + 1
        writer.write(bytes([player_num]))
        await writer.drain()
        loop = asyncio.get_running_loop()
        self._slot_writers[slot] = (writer, loop)
        last_ack = 0.0
        try:
            while True:
                data = await asyncio.wait_for(reader.readexactly(20), timeout=5)
                if len(data) < 20:
                    break
                self.states[slot].apply_android_report(data)
                loop.run_in_executor(None, self._uinput_worker, slot)
                # Application-level keepalive: a successful local write() does
                # not prove the peer is alive, so the phone needs bytes back.
                now = time.monotonic()
                if now - last_ack >= self.ACK_INTERVAL:
                    writer.write(b'A')
                    await writer.drain()
                    last_ack = now
        except (asyncio.IncompleteReadError, asyncio.TimeoutError, ConnectionResetError, EOFError):
            pass
        finally:
            print(f'[tcp] Gamepad client disconnected: {addr_key} (slot {slot})')
            current = self._slot_writers.get(slot)
            if current is not None and current[0] is writer:
                self._slot_writers.pop(slot, None)
                # Stop any vibration still running on the phone.
                try:
                    await self._send_vibrate_cmd(writer, 0, 0, 0)
                except Exception:
                    pass
            self._free_tcp_slot(addr_key)
            try:
                writer.close()
                await writer.wait_closed()
            except Exception:
                pass

    # -- HTTP / WebSocket handler (port 8080) ------------------------

    async def handle_http(self, reader: asyncio.StreamReader, writer: asyncio.StreamWriter):
        try:
            request_line = await asyncio.wait_for(reader.readline(), timeout=10)
            if not request_line:
                return
            method, path, _ = request_line.decode('ascii', errors='replace').strip().split(' ', 2)
            headers = {}
            while True:
                line = (await reader.readline()).decode('ascii', errors='replace').strip()
                if not line:
                    break
                if ':' in line:
                    k, v = line.split(':', 1)
                    headers[k.strip().lower()] = v.strip()

            if path in ('/dashboard', '/'):
                await self._serve_dashboard(writer)
            elif path == '/ws':
                await self._handle_ws(reader, writer, headers)
            elif path == '/api/state':
                await self._serve_api_state(writer)
            else:
                writer.write(b'HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\n\r\n')
                await writer.drain()
        except Exception as e:
            print(f'[http] Error: {e}')
        finally:
            try:
                writer.close()
                await writer.wait_closed()
            except Exception:
                pass

    async def _serve_dashboard(self, writer):
        local_ip = _detect_local_ip()
        qr_text = f'{local_ip}:60001'
        qr = qrcode.QRCode(border=1, box_size=10)
        qr.add_data(qr_text)
        qr.make(fit=True)
        qr_img = qr.make_image()
        buf = io.BytesIO()
        qr_img.save(buf, format='PNG')
        qr_b64 = base64.b64encode(buf.getvalue()).decode()
        qr_data_uri = f'data:image/png;base64,{qr_b64}'

        html = _dashboard_html().replace('{qr_data_uri}', qr_data_uri).replace('{qr_text}', qr_text)
        body = html.encode('utf-8')
        resp = (
            'HTTP/1.1 200 OK\r\n'
            'Content-Type: text/html; charset=utf-8\r\n'
            f'Content-Length: {len(body)}\r\n'
            'Cache-Control: no-cache, no-store, must-revalidate\r\n'
            '\r\n'
        ).encode() + body
        writer.write(resp)
        await writer.drain()

    async def _serve_api_state(self, writer):
        states_list = [s.as_dict() for s in self.states]
        data = json.dumps({'gamepads': states_list}).encode('utf-8')
        resp = (
            'HTTP/1.1 200 OK\r\n'
            'Content-Type: application/json\r\n'
            f'Content-Length: {len(data)}\r\n'
            '\r\n'
        ).encode() + data
        writer.write(resp)
        await writer.drain()

    async def _handle_ws(self, reader, writer, headers):
        key = headers.get('sec-websocket-key', '')
        accept = self._ws_accept(key)
        resp = (
            'HTTP/1.1 101 Switching Protocols\r\n'
            'Upgrade: websocket\r\n'
            'Connection: Upgrade\r\n'
            f'Sec-WebSocket-Accept: {accept}\r\n'
            '\r\n'
        ).encode()
        try:
            writer.write(resp)
            await writer.drain()
        except Exception:
            return
        self.ws_clients.add(writer)
        print(f'[ws] Dashboard client connected ({len(self.ws_clients)} total)')
        try:
            while True:
                frame = await asyncio.wait_for(self._read_ws_frame(reader), timeout=120)
                if frame is None:
                    break
                opcode = frame['opcode']
                payload = frame['payload']
                if opcode == 0x8:
                    break
                if payload == 'ping':
                    await self._send_ws(writer, 'pong')
        except (asyncio.TimeoutError, ConnectionResetError, EOFError, asyncio.IncompleteReadError):
            pass
        finally:
            self.ws_clients.discard(writer)
            print(f'[ws] Dashboard client disconnected ({len(self.ws_clients)} total)')

    # -- Broadcast timer (runs every 50ms in event loop) ------------

    async def _broadcast_loop(self):
        while True:
            await asyncio.sleep(0.05)
            if not self.ws_clients:
                continue
            states_list = [s.as_dict() for s in self.states]
            payload = json.dumps({'gamepads': states_list})
            tasks = [asyncio.create_task(self._send_ws(ws, payload)) for ws in list(self.ws_clients)]
            if tasks:
                await asyncio.wait(tasks, return_when=asyncio.ALL_COMPLETED)

    @staticmethod
    def _ws_accept(key: str) -> str:
        GUID = '258EAFA5-E914-47DA-95CA-5AB5DC11B735'
        sha1 = hashlib.sha1(key.encode() + GUID.encode()).digest()
        return base64.b64encode(sha1).decode()

    @staticmethod
    async def _read_ws_frame(reader):
        try:
            b0, b1 = await reader.readexactly(2)
        except asyncio.IncompleteReadError:
            return None
        opcode = b0 & 0x0F
        masked = b1 & 0x80
        length = b1 & 0x7F
        if length == 126:
            length = struct.unpack('>H', await reader.readexactly(2))[0]
        elif length == 127:
            length = struct.unpack('>Q', await reader.readexactly(8))[0]
        mask = await reader.readexactly(4) if masked else b'\x00\x00\x00\x00'
        payload = await reader.readexactly(length)
        if masked:
            payload = bytes(b ^ mask[i % 4] for i, b in enumerate(payload))
        return {'opcode': opcode, 'payload': payload.decode('utf-8', errors='replace')}

    @staticmethod
    async def _send_ws(writer, text):
        try:
            data = text.encode('utf-8')
            length = len(data)
            if length < 126:
                header = bytes([0x81, length])
            elif length < 65536:
                header = bytes([0x81, 126]) + struct.pack('>H', length)
            else:
                header = bytes([0x81, 127]) + struct.pack('>Q', length)
            writer.write(header + data)
            await writer.drain()
        except Exception:
            pass


# -------------------------------------------------------------------
# Dashboard HTML loader
# -------------------------------------------------------------------

_dash_mtime = 0
_dash_cache = ''

def _dashboard_html():
    global _dash_mtime, _dash_cache
    path = os.path.join(os.path.dirname(__file__), 'dashboard.html')
    try:
        st = os.stat(path)
        if st.st_mtime != _dash_mtime:
            with open(path, 'r', encoding='utf-8') as f:
                _dash_cache = f.read()
            _dash_mtime = st.st_mtime
            print(f'[server] Reloaded dashboard.html from disk')
        return _dash_cache
    except (FileNotFoundError, OSError) as e:
        print(f'[server] ERROR: dashboard.html not found at {path}: {e}')
        return '<html><body><h1>Error: dashboard.html not found</h1></body></html>'

def _detect_local_ip() -> str:
    s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    s.settimeout(0.5)
    try:
        s.connect(('10.0.0.1', 9))
        ip = s.getsockname()[0] if s.getsockname()[0] != '0.0.0.0' else '127.0.0.1'
    except Exception:
        ip = '127.0.0.1'
    finally:
        s.close()
    return ip

# -------------------------------------------------------------------
# MAIN
# -------------------------------------------------------------------

async def main():
    # try 8080, fall back to random free port
    with socket.socket(socket.AF_INET, socket.SOCK_STREAM) as stmp:
        try:
            stmp.bind(('0.0.0.0', 8080))
            http_port = 8080
        except OSError:
            stmp.bind(('0.0.0.0', 0))
            http_port = stmp.getsockname()[1]

    # ensure port 60001 is free before binding (blocking, no asyncio)
    for _ in range(30):
        try:
            with socket.socket(socket.AF_INET, socket.SOCK_STREAM) as s:
                s.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
                s.bind(('0.0.0.0', 60001))
            break
        except OSError:
            if _ == 0:
                print('[server] Port 60001 busy, waiting for it to free up...')
            time.sleep(1)
    else:
        print('[server] ERROR: could not bind port 60001 after 30s')
        return

    srv = GamepadBridgeServer()
    reuse_port_opt = (SYSTEM == 'Linux')
    tcp_server = await asyncio.start_server(srv.handle_gamepad_client, '0.0.0.0', 60001, reuse_port=reuse_port_opt)
    http_server = await asyncio.start_server(srv.handle_http, '0.0.0.0', http_port, reuse_port=reuse_port_opt)
    local_ip = _detect_local_ip()
    print(f'[server] TCP gamepad listener on :60001')
    print(f'[server] HTTP dashboard on :{http_port}')
    print(f'[server] Open http://{local_ip}:{http_port}/ in a browser')
    try:
        with open('/tmp/gamepad-bridge-port', 'w') as f:
            f.write(str(http_port))
    except OSError:
        pass

    shutdown_event = asyncio.Event()

    def _signal_handler():
        print(f'[server] Shutting down...')
        shutdown_event.set()

    loop = asyncio.get_running_loop()
    for sig in (signal.SIGINT, signal.SIGTERM):
        try:
            loop.add_signal_handler(sig, _signal_handler)
        except NotImplementedError:
            pass

    async def _waiter():
        await shutdown_event.wait()
        tcp_server.close()
        http_server.close()
        await tcp_server.wait_closed()
        await http_server.wait_closed()

    try:
        async with asyncio.TaskGroup() as tg:
            tg.create_task(tcp_server.serve_forever())
            tg.create_task(http_server.serve_forever())
            tg.create_task(srv._broadcast_loop())
            tg.create_task(_waiter())
    except BaseException:
        pass
    print(f'[server] Goodbye')


if __name__ == '__main__':
    asyncio.run(main())
