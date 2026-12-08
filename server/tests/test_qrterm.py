"""Structure tests for the terminal pairing QR.

A QR with no quiet zone, or with cells that a console cannot encode, looks
fine in a diff and fails on the phone. Keep these cheap checks.
"""
import pathlib
import sys

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parents[1]))

from tools.qrterm import LIGHT, render, render_raw  # noqa: E402


def test_rows_are_rectangular_ascii():
    lines = render('192.168.1.65:60001')
    assert lines
    assert len({len(line) for line in lines}) == 1
    assert all(set(line) <= set(LIGHT + '#') for line in lines)
    assert any('#' in line for line in lines)


def test_quiet_zone_surrounds_the_code():
    lines = render('192.168.1.65:60001', border=2)
    assert lines[0].strip() == ''
    assert lines[1].strip() == ''
    assert lines[-1].strip() == ''
    assert lines[-2].strip() == ''
    # the border is also on the sides
    assert lines[2].startswith(LIGHT * 2)
    assert lines[2].endswith(LIGHT * 2)


def test_raw_rows_are_binary_and_rectangular():
    rows = render_raw('192.168.1.65:60001')
    assert rows
    assert len({len(row) for row in rows}) == 1
    assert all(set(row) <= {'0', '1'} for row in rows)
    assert rows[0].strip('0') == ''
    assert rows[-1].strip('0') == ''


def test_art_and_raw_agree():
    rows = render_raw('192.168.1.65:60001')
    lines = render('192.168.1.65:60001')
    assert len(rows) == len(lines)
    for bits, line in zip(rows, lines):
        assert line == ''.join('##' if b == '1' else '  ' for b in bits)


def test_different_addresses_render_differently():
    assert render('10.0.0.2:60001') != render('10.0.0.99:60001')
