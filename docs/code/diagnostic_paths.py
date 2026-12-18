"""Common arguments for the standalone graphics experiments."""
import argparse
import os
import sys
from pathlib import Path


# Resolve the repository's independent Python decoder even when the command
# is invoked by absolute path from outside the checkout.
sys.path.insert(0, str(Path(__file__).resolve().parents[2] / "parity"))
from lz5_oracle import decode_lz5


def decompress_lz5(rom, start_pc):
    return decode_lz5(rom, start_pc).data


def diagnostic_paths():
    parser = argparse.ArgumentParser()
    parser.add_argument("rom", type=Path, nargs="?", default=os.getenv("SMEDIT_TEST_ROM"))
    parser.add_argument("--output-dir", type=Path,
                        default=Path(__file__).resolve().parents[2] / "shared/build/test-output")
    args = parser.parse_args()
    if not args.rom or not args.rom.is_file():
        parser.error("Pass a ROM path or set SMEDIT_TEST_ROM")
    return args.rom, args.output_dir
