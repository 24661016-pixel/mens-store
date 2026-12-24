#!/usr/bin/env python3
"""Configure verified Vietcombank receiving details in a Codespace-only .env.

Never commit .env; do not paste account numbers into chat. No bank credentials
or passwords are required. Refuse to silently keep any previous-bank account.
"""
from __future__ import annotations
import argparse
from datetime import datetime, timezone
import os
from pathlib import Path
import re
import shutil
import sys
import tempfile

KEYS = ('PAYMENT_BANK_CODE', 'PAYMENT_BANK_NAME',
        'PAYMENT_BANK_ACCOUNT', 'PAYMENT_BANK_ACCOUNT_NAME')
VCB = {'PAYMENT_BANK_CODE': '970436', 'PAYMENT_BANK_NAME': 'Vietcombank'}


def fail(message):
    raise ValueError(message)


def is_valid_name(value):
    return (2 <= len(value) <= 100 and value[0].isalpha()
            and all(char.isalnum() or char in ' .-' for char in value)
            and value.strip() == value)


def validate(data):
    if data.get('PAYMENT_BANK_CODE') != '970436' or data.get('PAYMENT_BANK_NAME') != 'Vietcombank':
        fail('Merchant bank is not Vietcombank (BIN 970436).')
    if not re.fullmatch(r'[0-9]{6,19}', data.get('PAYMENT_BANK_ACCOUNT', '')):
        fail('A verified Vietcombank account (6-19 digits) is required.')
    if not is_valid_name(data.get('PAYMENT_BANK_ACCOUNT_NAME','')):
        fail('Account holder name is required and must match Vietcombank.')
    return True


def parse_env(env_path):
    if not env_path.is_file() or env_path.is_symlink():
        fail('.env not found or unsafe. Create your Codespace .env first; never upload it.')
    lines = env_path.read_text(encoding='utf-8').splitlines(keepends=True)
    data = {}
    for line in lines:
        match = re.match(r'^([A-Za-z_][A-Za-z0-9_]*)=(.*?)(?:\r?\n)?$', line)
        if match and match.group(1) in KEYS:
            key = match.group(1)
            if key in data:
                fail('Duplicate .env setting: ' + key)
            data[key] = match.group(2).strip().strip('"\'')
    return lines, data


def changed_text(lines, values):
    changed = []
    written = set()
    for line in lines:
        match = re.match(r'^([A-Za-z_][A-Za-z0-9_]*)=', line)
        if match and match.group(1) in KEYS:
            key = match.group(1)
            if key in written:
                fail('Duplicate .env setting: ' + key)
            changed.append(key + '=' + values[key] + '\n')
            written.add(key)
        else:
            changed.append(line)
    if changed and not changed[-1].endswith('\n'):
        changed.append('\n')
    for key in KEYS:
        if key not in written:
            changed.append(key + '=' + values[key] + '\n')
    return ''.join(changed)


def write_config(path, original_lines, data):
    validate(data)
    new_text = changed_text(original_lines, data)
    if new_text == ''.join(original_lines):
        print('ALREADY CONFIGURED: Vietcombank settings unchanged.')
        return
    backup = path.with_name(path.name + '.before-vcb-' + datetime.now(timezone.utc).strftime('%Y%m%d-%H%M%S-%f'))
    shutil.copy2(path, backup)
    os.chmod(backup, 0o600)
    temp = None
    try:
        with tempfile.NamedTemporaryFile(mode='w', encoding='utf-8', dir=path.parent,
                                         prefix='.env.vcb-', delete=False) as file:
            temp = Path(file.name)
            file.write(new_text)
        os.chmod(temp, 0o600)
        os.replace(temp, path)
    finally:
        if temp is not None and temp.exists():
            temp.unlink()
    print('CONFIGURATION SAVED. Previous .env backed up locally:', backup.name)
    print('No database/order changes. Rebuild web only after prerequisites are healthy.')


def main():
    parser=argparse.ArgumentParser()
    parser.add_argument('app',type=Path)
    mode=parser.add_mutually_exclusive_group(required=True)
    mode.add_argument('--check',action='store_true')
    mode.add_argument('--configure',action='store_true')
    args=parser.parse_args()
    root=args.app.resolve()
    if not (root/'pom.xml').is_file() or not (root/'compose.yaml').is_file():
        fail('Run in the MENS STORE application folder containing pom.xml and compose.yaml.')
    env_path = root / '.env'
    lines, existing = parse_env(env_path)
    if args.check:
        validate(existing)
        print('VCB CONFIG OK: Vietcombank BIN 970436; receiving account and holder verified in .env.')
        return
    print('VIETCOMBANK ONLY (BIN 970436). Do not enter passwords or OTP.')
    print('IMPORTANT: check old pending bank-transfer orders before changing bank details.')
    account = input('Confirmed Vietcombank receiving account number: ').strip()
    holder = input('Account holder name exactly as in Vietcombank: ').strip()
    values = {**VCB,'PAYMENT_BANK_ACCOUNT':account,'PAYMENT_BANK_ACCOUNT_NAME':holder}
    validate(values)
    if input('Enter DONG Y to replace ALL four bank fields in Codespaces .env: ').strip() != 'DONG Y':
        print('Canceled. Existing .env not changed.')
        return
    write_config(env_path, lines, values)


if __name__ == '__main__':
    try: main()
    except (ValueError,UnicodeError,OSError,EOFError,KeyboardInterrupt) as error:
        print('STOP SAFELY:',error,file=sys.stderr)
        sys.exit(1)
