#!/usr/bin/env python3
"""Pulse the rumble motors of a GamepadBridge virtual pad.

Useful to test the server -> phone vibration path without a game.

    python server/tools/fftest.py            # pad 0, five 600ms pulses
    python server/tools/fftest.py -s 2       # pad 2
    python server/tools/fftest.py -n 3 -d 1000
"""
import argparse
import sys
import time

from evdev import InputDevice, ecodes as e, ff, list_devices


def find_pad(slot: int) -> InputDevice:
    wanted = f"GamepadBridge Gamepad {slot}"
    for path in list_devices():
        dev = InputDevice(path)
        if dev.name == wanted:
            return dev
        dev.close()
    raise SystemExit(f"virtual pad not found: {wanted}")


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("-s", "--slot", type=int, default=0, help="pad slot (0-3)")
    parser.add_argument("-n", "--pulses", type=int, default=5)
    parser.add_argument("-d", "--duration", type=int, default=600, help="pulse length in ms")
    args = parser.parse_args()

    pad = find_pad(args.slot)
    effect = ff.Effect(
        type=e.FF_RUMBLE,
        id=-1,
        direction=0,
        ff_trigger=ff.Trigger(0, 0),
        ff_replay=ff.Replay(args.duration, 0),
        u=ff.EffectType(ff_rumble_effect=ff.Rumble(0xFFFF, 0x8000)),
    )
    pad.upload_effect(effect)
    print(f"{args.pulses} pulses of {args.duration}ms on {pad.path}")
    try:
        for _ in range(args.pulses):
            pad.write(e.EV_FF, effect.id, 1)
            time.sleep(args.duration / 1000 + 0.2)
            pad.write(e.EV_FF, effect.id, 0)
            time.sleep(0.4)
    except KeyboardInterrupt:
        pass
    finally:
        pad.erase_effect(effect.id)
        pad.close()
    return 0


if __name__ == "__main__":
    sys.exit(main())
