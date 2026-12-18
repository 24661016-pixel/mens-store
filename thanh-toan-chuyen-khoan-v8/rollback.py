#!/usr/bin/env python3
"""Restore source files backed up by the MENS STORE bank-transfer V8 installer."""
from pathlib import Path
import argparse
import hashlib
import json
import shutil
import sys

def run(backup, mode):
    meta = json.loads((backup / "manifest.json").read_text(encoding="utf-8"))
    if meta.get("version") != "MENS_BANK_TRANSFER_V8":
        raise ValueError("Khong phai ban sao luu V8.")
    root = Path(meta["project"]).resolve()
    for name, expected in meta["updated"].items():
        file = root / name
        if not file.is_file() or hashlib.sha256(file.read_bytes()).hexdigest() != expected:
            raise ValueError("File da thay doi sau khi cai: " + name + ". Khong tu hoan tac.")
    if mode == "--check":
        print("ROLLBACK CHECK OK - chua sua file.")
        return
    for name in meta["updated"]:
        shutil.copy2(backup / name, root / name)
    print("ROLLBACK OK - chi phuc hoi ma nguon; .env va MySQL khong thay doi.")

if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("backup", type=Path)
    modes = parser.add_mutually_exclusive_group(required=True)
    modes.add_argument("--check", action="store_true")
    modes.add_argument("--apply", action="store_true")
    args = parser.parse_args()
    try:
        run(args.backup.resolve(), "--check" if args.check else "--apply")
    except (OSError, ValueError) as ex:
        print("DUNG:", ex, file=sys.stderr)
        sys.exit(1)
