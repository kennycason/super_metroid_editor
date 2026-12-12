#!/usr/bin/env python3
"""Assemble and verify the bundled GT Code patch against the vanilla NTSC ROM."""

import argparse
import hashlib
import shutil
import subprocess
import tempfile
from pathlib import Path

from build_hyper_beam_item_patch import BASE_ROM, ROOT, apply_ips, lorom_pc, make_ips


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--rom", type=Path, default=BASE_ROM)
    parser.add_argument("--asar", default=shutil.which("asar"))
    args = parser.parse_args()
    if not args.asar:
        parser.error("Install Asar or specify --asar.")

    base = args.rom.read_bytes()
    expected_hash = "12b77c4bc9c1832cee8881244659065ee1d84c70c3d29e6eaf92e6798cc2ca72"
    if hashlib.sha256(base).hexdigest() != expected_hash:
        parser.error("Use the vanilla Super Metroid (Japan, USA) ROM.")

    with tempfile.TemporaryDirectory(prefix="smedit-gt-code-") as directory:
        target = Path(directory) / "gt-code.sfc"
        target.write_bytes(base)
        subprocess.run([args.asar, "--fix-checksum=off", ROOT / "tools/asm/gt_code.asm", target], check=True)
        patched = target.read_bytes()

    records = []
    for address, expected in ((0xAAC91E, bytes.fromhex("A9 BC 02")), (0xAAFA00, b"\xff" * 0x80),
                              (0xAAFA80, b"\xff" * 18)):
        start = lorom_pc(address >> 16, address & 0xFFFF)
        end = start + len(expected)
        if base[start:end] != expected:
            raise ValueError(f"Unexpected base bytes at ${address:06X}.")
        records.append((start, patched[start:end]))

    ips = make_ips(records)
    verified = bytearray(base)
    apply_ips(verified, ips)
    if verified != patched:
        raise ValueError("GT Code assembled outside its declared ranges.")
    output = ROOT / "shared/src/commonMain/resources/patches/gt_code.ips"
    output.write_bytes(ips)
    print(f"Wrote {output.name}")


if __name__ == "__main__":
    main()
