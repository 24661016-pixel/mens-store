#!/usr/bin/env python3
"""Restore only the unchanged V9-patched source files from its backup."""
from pathlib import Path
import argparse
import hashlib
import json
import shutil
import sys

ap=argparse.ArgumentParser();ap.add_argument("backup",type=Path)
g=ap.add_mutually_exclusive_group(required=True);g.add_argument("--check",action="store_true");g.add_argument("--apply",action="store_true")
a=ap.parse_args();b=a.backup.resolve();m=json.loads((b/"manifest.json").read_text(encoding="utf-8"))
if m["version"]!="MENS_VIETQR_LOCAL_V9":sys.exit("Không phải backup V9")
root=Path(m["project"])
for name, sha in m["hashes"].items():
 p=root/name
 if not p.is_file() or hashlib.sha256(p.read_bytes()).hexdigest()!=sha:
  sys.exit("DUNG: tệp đã thay đổi hoặc bị xóa sau V9: "+name)
if a.check:print("ROLLBACK CHECK OK - chưa sửa tệp nào")
else:
 for name in m["modified"]:
  shutil.copy2(b/name,root/name)
 for name in m["created"]:
  (root/name).unlink()
 print("ROLLBACK OK - mã nguồn trước V9 đã phục hồi; không thay đổi MySQL")
