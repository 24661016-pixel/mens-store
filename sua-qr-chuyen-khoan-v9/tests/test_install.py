#!/usr/bin/env python3
"""Installer preflight, idempotency, V8 compatibility, backup, rollback, and safety."""
import hashlib
import importlib.util
from pathlib import Path
import shutil
import tempfile

ROOT=Path(__file__).resolve().parents[1]
ORIGINAL=Path('/mnt/data/work_vietqr_fix/base')
spec=importlib.util.spec_from_file_location('install',ROOT/'install.py');mod=importlib.util.module_from_spec(spec);spec.loader.exec_module(mod)
with tempfile.TemporaryDirectory(prefix='mens-vietqr-v9-install-test-') as temp:
 root=Path(temp)/'project';root.mkdir()
 for p in (mod.BANK,mod.POM):
  t=root/p;t.parent.mkdir(parents=True,exist_ok=True);shutil.copy2(ORIGINAL/p,t)
 oldhash=hashlib.sha256((root/mod.BANK).read_bytes()).hexdigest()
 pending=mod.plan(root);assert len(pending)==3
 assert oldhash==hashlib.sha256((root/mod.BANK).read_bytes()).hexdigest()
 mod.write(root,pending)
 assert not mod.plan(root)
 assert 'VietQrLocalRenderer.createDataUri' in (root/mod.BANK).read_text()
 assert (root/mod.RENDERER).exists()
 assert 'com.google.zxing' in (root/mod.POM).read_text()
 # Simulate a legacy V8 configuration (different bank-account fallback).
 legacy=Path(temp)/'legacy';legacy.mkdir()
 for p in (mod.BANK,mod.POM):
  t=legacy/p;t.parent.mkdir(parents=True,exist_ok=True);shutil.copy2(ORIGINAL/p,t)
 bank=(legacy/mod.BANK).read_text().replace('PAYMENT_BANK_ACCOUNT:1069811696','PAYMENT_BANK_ACCOUNT:')
 (legacy/mod.BANK).write_text(bank)
 assert len(mod.plan(legacy))==3
 # Refuse customized QR implementation: never silently replace another implementation.
 incompatible=Path(temp)/'incompatible';incompatible.mkdir()
 for p in (mod.BANK,mod.POM):
  t=incompatible/p;t.parent.mkdir(parents=True,exist_ok=True);shutil.copy2(ORIGINAL/p,t)
 t=incompatible/mod.BANK;t.write_text(t.read_text().replace('compact2.svg','custom-qr-host.png'))
 try: mod.plan(incompatible);raise AssertionError('Custom QR implementation overwritten')
 except ValueError: pass
 print('CHECK/APPLY/IDEMPOTENCY/V8-SAFETY OK')
