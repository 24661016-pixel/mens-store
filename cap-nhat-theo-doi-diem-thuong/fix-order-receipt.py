#!/usr/bin/env python3
"""Update only the add-on installer to accept MENS STORE's guest checkout variant.

Run: python3 fix-order-receipt.py /tmp/mens-commerce-addon/install.py
Never edits the live Spring Boot source, SQL, or Docker.
"""
from pathlib import Path
import os
import shutil
import sys
import tempfile

file = Path(sys.argv[1] if len(sys.argv) > 1 else '/tmp/mens-commerce-addon/install.py').resolve()
if not file.is_file() or file.name != 'install.py':
    raise SystemExit('KHONG SUA: Khong tim thay install.py cua goi nang cap.')
source = file.read_text(encoding='utf-8')
old_a = r"old_pat=r'return\s+new\s+OrderReceipt\(\s*code\s*,\s*total\s*,\s*paymentMethod\s*\);'"
new_a = r"old_pat=r'return\s+new\s+OrderReceipt\(\s*code\s*,\s*total\s*,\s*(paymentMethod|payment)\s*\)\s*;'"
old_b = "replacements.append((match.start(),match.end(),f'return new OrderReceipt(code, orders.totalDue({name}), paymentMethod);'))"
new_b = "payment_variable=match.group(1)\n        replacements.append((match.start(),match.end(),f'return new OrderReceipt(code, orders.totalDue({name}), {payment_variable});'))"
if new_a in source and new_b in source:
    print('DA SUA TU TRUOC: Bo cai da tuong thich voi bien payment.')
    raise SystemExit(0)
if source.count(old_a) != 1 or source.count(old_b) != 1:
    raise SystemExit('KHONG SUA: Bo cai khong dung phien ban du kien. Gui log cho ChatGPT.')
updated = source.replace(old_a, new_a, 1).replace(old_b, new_b, 1)
backup_dir = Path(tempfile.mkdtemp(prefix='mens-installer-backup-',dir=Path.home()))
shutil.copy2(file, backup_dir / 'install.py')
tmp = file.with_suffix('.tmp')
try:
    tmp.write_text(updated,encoding='utf-8')
    os.replace(tmp,file)
finally:
    tmp.unlink(missing_ok=True)
print('DA SUA BO CAI:', file)
print('SAO LUU:', backup_dir/'install.py')
print('TIEP THEO: Chay lai install.py --check. Chua thay doi ma nguon website.')
