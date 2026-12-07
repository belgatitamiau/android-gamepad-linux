"""Wire-format tests for the phone -> server packet.

The 20-byte layout is the contract between the Android app
(GamepadState.toByteArray, little endian) and this server
(GamepadState.apply_android_report). Keep both tests in sync.
"""
import pathlib
import struct
import sys

import pytest

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parents[1]))

from server import BIT_MAP, GamepadState  # noqa: E402


def packet(buttons=0, lx=0, ly=0, rx=0, ry=0, lt=0, rt=0, gid=0):
    return struct.pack('<BBIhhhhBBI', 0, gid, buttons, lx, ly, rx, ry, lt, rt, 0)


def test_parses_every_field():
    state = GamepadState()
    state.apply_android_report(packet(
        buttons=BIT_MAP['A'] | BIT_MAP['DPAD_UP'],
        lx=-12000, ly=9000, rx=100, ry=-100, lt=90, rt=200, gid=2,
    ))
    assert state.gamepad_id == 2
    assert state.buttons == BIT_MAP['A'] | BIT_MAP['DPAD_UP']
    assert (state.lx, state.ly, state.rx, state.ry) == (-12000, 9000, 100, -100)
    assert (state.lt, state.rt) == (90, 200)


def test_as_dict_reports_pressed_and_dpad():
    state = GamepadState()
    state.apply_android_report(packet(buttons=BIT_MAP['A'] | BIT_MAP['DPAD_UP']))
    data = state.as_dict()
    assert data['buttons'] == ['A', 'DPAD_UP']
    assert data['dpad'] == 'up'
    assert data['connected'] is True
    assert data['rate'] == 1


def test_short_packet_is_ignored():
    state = GamepadState()
    state.apply_android_report(b'\x00' * 10)
    assert state.last_seen == 0.0
    assert state.buttons == 0


@pytest.mark.parametrize('bits,expected', [
    (BIT_MAP['DPAD_UP'] | BIT_MAP['DPAD_RIGHT'], 'up-right'),
    (BIT_MAP['DPAD_UP'] | BIT_MAP['DPAD_LEFT'], 'up-left'),
    (BIT_MAP['DPAD_DOWN'] | BIT_MAP['DPAD_LEFT'], 'down-left'),
    (BIT_MAP['DPAD_RIGHT'], 'right'),
    (0, 'neutral'),
])
def test_dpad_strings(bits, expected):
    state = GamepadState()
    state.buttons = bits
    assert state._dpad_str() == expected


def test_rate_counts_only_the_last_second():
    state = GamepadState()
    state.apply_android_report(packet())
    state.apply_android_report(packet())
    state.apply_android_report(packet())
    assert state.rate() == 3
    # age every sample past the one-second window
    state._report_times = [t - 2.0 for t in state._report_times]
    assert state.rate() == 0
    state.apply_android_report(packet())
    assert state.rate() == 1
