#!/usr/bin/env python3
"""Print the phone pairing address as a scannable ASCII QR.

Dark modules are '##' and light modules are spaces, so the code reads
correctly when printed on a light background (the Windows launcher paints
one). Pure ASCII on purpose: a Windows console re-encodes anything else.

    python server/tools/qrterm.py 192.168.1.65:60001
"""
import sys

import qrcode

DARK = '##'
LIGHT = '  '


def matrix(addr: str, border: int = 2) -> list[list[bool]]:
    """QR modules with a quiet zone added (qrcode's itself has none)."""
    qr = qrcode.QRCode(
        border=0,
        box_size=1,
        error_correction=qrcode.constants.ERROR_CORRECT_M,
    )
    qr.add_data(addr)
    qr.make(fit=True)

    width = len(qr.modules) + 2 * border
    rows = [[False] * width for _ in range(border)]
    for row in qr.modules:
        rows.append([False] * border + list(row) + [False] * border)
    rows.extend([[False] * width for _ in range(border)])
    return rows


def render(addr: str, border: int = 2) -> list[str]:
    """One string per QR row; '##' is dark, two spaces are light."""
    return [
        ''.join(DARK if module else LIGHT for module in row)
        for row in matrix(addr, border)
    ]


def render_raw(addr: str, border: int = 2) -> list[str]:
    """One string of '0'/'1' per row, for callers that draw the blocks."""
    return [
        ''.join('1' if module else '0' for module in row)
        for row in matrix(addr, border)
    ]


def main(argv=None) -> int:
    argv = sys.argv[1:] if argv is None else argv
    raw = '--raw' in argv
    addresses = [arg for arg in argv if arg != '--raw']
    if not addresses:
        print('usage: qrterm.py [--raw] <host:port>', file=sys.stderr)
        return 2
    lines = render_raw(addresses[0]) if raw else render(addresses[0])
    for line in lines:
        print(line)
    return 0


if __name__ == '__main__':
    sys.exit(main())
