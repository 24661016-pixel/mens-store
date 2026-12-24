#!/usr/bin/env python3
"""MENS STORE V10 - unify future bank-transfer checkout with Vietcombank.

Safe source-only migration: requires compatible existing bank-transfer services,
refuses unknown configurations and never touches a live .env or database.
"""
from __future__ import annotations
import argparse
from datetime import datetime, timezone
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import sys
import tempfile

VERSION = 'MENS_VIETCOMBANK_V10'
CODE = '970436'
BANK = 'Vietcombank'
SERVICE = 'src/main/java/com/example/mens_store/service/BankTransferService.java'
APP = 'src/main/resources/application.properties'
COMPOSE = 'compose.yaml'
EXAMPLE = '.env.example'
CHECKOUT = 'src/main/resources/templates/checkout.html'
SUCCESS = 'src/main/resources/templates/success.html'
ROOT_FILES = (SERVICE, APP, COMPOSE, EXAMPLE, CHECKOUT, SUCCESS)


def fail(message):
    raise ValueError(message)


def replace_one(source, old, new, description):
    if new in source and old not in source:
        return source
    if source.count(old) != 1:
        fail('Unexpected version near ' + description + ', nothing changed.')
    return source.replace(old, new, 1)


def replace_re(source, pattern, replacement, desc):
    out, count = re.subn(pattern, replacement, source, flags=re.M)
    if count != 1:
        fail('Unrecognized configuration for ' + desc + '; nothing changed.')
    return out


def check_and_plan(root):
    if not (root / 'pom.xml').is_file():
        fail('pom.xml not found; run inside the Maven app directory.')
    for rel in ROOT_FILES:
        if not (root / rel).is_file() or (root / rel).is_symlink():
            fail('Missing or unsafe project file: ' + rel)
    data = {path: (root / path).read_text(encoding='utf-8') for path in ROOT_FILES}
    pending = {}

    service = data[SERVICE]
    required = ('class BankTransferService', 'createQrUrl(', 'isConfigured()',
                'bankCode', 'bankName', 'bankAccount', 'bankAccountName')
    if any(s not in service for s in required):
        fail('BankTransferService differs from the supported checkout code.')
    if VERSION not in service:
        source = ('return bankCode.matches("[0-9]{6}") && !bankName.isBlank() && bankName.length() <= 100')
        target = ('return "970436".equals(bankCode) && "Vietcombank".equalsIgnoreCase(bankName) '
                  '&& bankName.length() <= 100 /* MENS_VIETCOMBANK_V10 */')
        service = replace_one(service, source, target, SERVICE + ' isConfigured')
    else:
        if '"970436".equals(bankCode)' not in service or '"Vietcombank".equalsIgnoreCase(bankName)' not in service:
            fail('V10 marker is incomplete.')
    # Never permit unverified original sample account fallback.
    if 'PAYMENT_BANK_ACCOUNT:1069811696' in service:
        service = service.replace('PAYMENT_BANK_ACCOUNT:1069811696', 'PAYMENT_BANK_ACCOUNT:')
    if re.search(r'PAYMENT_BANK_ACCOUNT:(?![}])[^}]+', service):
        fail('Unknown account fallback in BankTransferService. Manual review needed.')
    if service != data[SERVICE]:
        pending[SERVICE] = service

    app = data[APP]
    for key, wanted in (
        ('payment.bank-code', '${PAYMENT_BANK_CODE:}'),
        ('payment.bank-name', '${PAYMENT_BANK_NAME:}'),
        ('payment.bank-account', '${PAYMENT_BANK_ACCOUNT:}'),
        ('payment.bank-account-name', '${PAYMENT_BANK_ACCOUNT_NAME:}'),
    ):
        app = replace_re(app, r'^' + re.escape(key) + r'[ \t]*=[ \t]*[^\r\n]*$',
                         lambda _: key + '=' + wanted, APP + ' ' + key)
    if app != data[APP]:
        pending[APP] = app

    compose = data[COMPOSE]
    for key, wanted in (
        ('PAYMENT_BANK_CODE', '${PAYMENT_BANK_CODE:-}'),
        ('PAYMENT_BANK_NAME', '${PAYMENT_BANK_NAME:-}'),
        ('PAYMENT_BANK_ACCOUNT', '${PAYMENT_BANK_ACCOUNT:-}'),
        ('PAYMENT_BANK_ACCOUNT_NAME', '${PAYMENT_BANK_ACCOUNT_NAME:-}'),
    ):
        pattern = (r'^(\s*' + key + r'\s*:\s*)\$\{PAYMENT_BANK_[A-Z_]+:-[^}]*\}(\s*(?:#.*)?)$')
        compose = replace_re(compose, pattern, lambda m: m.group(1)+wanted+m.group(2),
                             COMPOSE + ' ' + key)
    if compose != data[COMPOSE]:
        pending[COMPOSE] = compose

    env = data[EXAMPLE]
    for key, value in (
        ('PAYMENT_BANK_CODE','970436'),
        ('PAYMENT_BANK_NAME','Vietcombank'),
        ('PAYMENT_BANK_ACCOUNT',''),
        ('PAYMENT_BANK_ACCOUNT_NAME',''),
    ):
        env = replace_re(env, r'^' + key + r'[ \t]*=[ \t]*[^\r\n]*$',
                         lambda _: key + '=' + value, EXAMPLE + ' ' + key)
    if env != data[EXAMPLE]:
        pending[EXAMPLE] = env

    checkout = data[CHECKOUT]
    # Make the customer-facing choice explicit. Backend still disables it until
    # a verified VCB account is configured; never force-enable the radio input.
    if 'value="CHUYEN_KHOAN"' not in checkout or 'transferConfigured' not in checkout:
        fail('Checkout form lacks the protected bank-transfer option.')
    checkout = replace_one(checkout, 'Chuy\u1ec3n kho\u1ea3n b\u1eb1ng m\u00e3 QR',
                           'Chuy\u1ec3n kho\u1ea3n Vietcombank b\u1eb1ng VietQR', 'checkout bank label')
    if checkout != data[CHECKOUT]:
        pending[CHECKOUT] = checkout
    success = data[SUCCESS]
    if 'waitingForTransfer' not in success or 'transferConfigured' not in success or 'qrUrl' not in success:
        fail('Transfer receipt template missing the QR and payment-state protection.')
    success = replace_one(success, '<h2>Chuy\u1ec3n kho\u1ea3n cho \u0111\u01a1n n\u00e0y</h2>',
                          '<h2>Chuy\u1ec3n kho\u1ea3n Vietcombank cho \u0111\u01a1n n\u00e0y</h2>',
                          'receipt bank label')
    if success != data[SUCCESS]:
        pending[SUCCESS] = success

    # All requirements validated before any changes.
    return {name: value.encode('utf-8') for name, value in pending.items()}


def install(root, pending):
    if not pending:
        print('ALREADY APPLIED: V10 bank-source defaults are in place.')
        return
    backup = Path.home() / ('mens-vcb-v10-backup-' + datetime.now(timezone.utc).strftime('%Y%m%d-%H%M%S-%f'))
    backup.mkdir(mode=0o700)
    digests = {}
    written = []
    try:
        for rel in pending:
            to = backup / rel
            to.parent.mkdir(parents=True, exist_ok=True)
            shutil.copy2(root / rel, to)
        for rel, contents in pending.items():
            target = root / rel
            with tempfile.NamedTemporaryFile(dir=target.parent, prefix='.vcb-v10-', delete=False) as file:
                file.write(contents)
                temp = Path(file.name)
            os.chmod(temp, target.stat().st_mode & 0o777)
            os.replace(temp, target)
            written.append(rel)
            digests[rel] = hashlib.sha256(contents).hexdigest()
        (backup / 'manifest.json').write_text(json.dumps({'version': VERSION,'project':str(root),
            'modified':written,'digests':digests},indent=2),encoding='utf-8')
    except Exception:
        for rel in reversed(written):
            shutil.copy2(backup / rel, root / rel)
        raise
    print('APPLY OK: source backup at', backup)
    print('IMPORTANT: existing .env was NOT changed. Configure a verified VCB account before accepting payments.')


def main():
    p=argparse.ArgumentParser(description='Unify MENS STORE bank checkout with Vietcombank')
    p.add_argument('app',type=Path)
    mode=p.add_mutually_exclusive_group(required=True)
    mode.add_argument('--check',action='store_true')
    mode.add_argument('--apply',action='store_true')
    a=p.parse_args()
    root=a.app.resolve()
    pending=check_and_plan(root)
    print(VERSION, 'files to modify:', ', '.join(pending) if pending else '(none)')
    if a.check:
        print('CHECK OK - source only, no changes to database or .env.')
    else:
        install(root,pending)


if __name__ == '__main__':
    try: main()
    except (ValueError,OSError,UnicodeError) as error:
        print('STOP SAFELY:',error,file=sys.stderr)
        sys.exit(1)
