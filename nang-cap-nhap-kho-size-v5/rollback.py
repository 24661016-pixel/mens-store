#!/usr/bin/env python3
"""Only restore files still identical to the installer outputs (safe rollback)."""
import hashlib,json,sys,shutil
from pathlib import Path

if len(sys.argv)!=3 or sys.argv[2] not in ('--check','--apply'):
    raise SystemExit('Dùng: python3 rollback.py /home/.../mens-stock-v5-backup-... --check|--apply')
backup=Path(sys.argv[1]).resolve(); meta=json.loads((backup/'manifest.json').read_text(encoding='utf-8'))
root=Path(meta['project']).resolve()
for rel,digest in meta['hashes'].items():
    p=root/rel
    if not p.is_file() or hashlib.sha256(p.read_bytes()).hexdigest()!=digest:
        raise SystemExit('Không hoàn tác: '+rel+' đã được chỉnh tiếp hoặc bị mất. Dừng an toàn.')
print('Số file có thể hoàn tác:',len(meta['hashes']))
if sys.argv[2]=='--check': print('ROLLBACK CHECK OK');sys.exit(0)
for rel in meta['created']:(root/rel).unlink()
for rel in meta['modified']:shutil.copy2(backup/rel,root/rel)
print('ROLLBACK OK - Chỉ hoàn tác mã nguồn V5, không tác động MySQL.')
