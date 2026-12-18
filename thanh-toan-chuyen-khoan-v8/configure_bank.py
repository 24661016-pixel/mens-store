#!/usr/bin/env python3
"""MENS STORE: configure the beneficiary for the existing manual VietQR bank-transfer flow.

Run in GitHub Codespaces: python3 configure_bank.py /workspaces/mens-store/mens-store --configure
Never uploads bank passwords, OTPs or merchant database data.
"""
from __future__ import annotations
import argparse
from datetime import datetime, timezone
from pathlib import Path
import os
import re
import shutil
import sys
import tempfile

FIELDS = (
    "PAYMENT_BANK_CODE",
    "PAYMENT_BANK_NAME",
    "PAYMENT_BANK_ACCOUNT",
    "PAYMENT_BANK_ACCOUNT_NAME",
)

def error(message):
    raise ValueError(message)

def load(path):
    if not path.is_file() or path.is_symlink():
        error("Khong tim thay tep .env hop le. Hay tao .env tu .env.example truoc.")
    lines = path.read_text(encoding="utf-8").splitlines(keepends=True)
    found = {}
    for line in lines:
        m = re.match(r"^([A-Za-z_][A-Za-z_0-9]*)=(.*?)(?:\r?\n)?$", line)
        if not m or m.group(1) not in FIELDS:
            continue
        key = m.group(1)
        if key in found:
            error("Co bien .env bi trung: " + key)
        found[key] = m.group(2).strip().strip('"').strip("'")
    return lines, found

def validate(values):
    code, bank, account, holder = (values.get(k, "").strip() for k in FIELDS)
    if not re.fullmatch(r"[0-9]{6}", code):
        error("Ma BIN ngan hang phai la 6 chu so.")
    if not re.fullmatch(r"[0-9]{6,19}", account):
        error("So tai khoan nhan tien phai la 6-19 chu so.")
    for label, value in (("Ten ngan hang", bank), ("Ten chu tai khoan", holder)):
        if not (3 <= len(value) <= 100):
            error(label + " phai co 3-100 ky tu.")
        if any(c in value for c in ("#", '"', "'", chr(96), "$", "\\", "<", ">", "\n", "\r", "\x00")):
            error(label + " chua ky tu khong an toan cho .env.")
    return code, bank, account, holder

def save(env, lines, values):
    out = []
    seen = set()
    for line in lines:
        m = re.match(r"^([A-Za-z_][A-Za-z_0-9]*)=", line)
        if m and m.group(1) in values:
            key = m.group(1)
            if key in seen:
                error("Bien .env bi trung: " + key)
            out.append(key + "=" + values[key] + "\n")
            seen.add(key)
        else:
            out.append(line)
    for key in FIELDS:
        if key not in seen:
            out.append(key + "=" + values[key] + "\n")
    changed = "".join(out)
    if changed == "".join(lines):
        print("Cau hinh da dung, khong can sua.")
        return
    backup = env.with_name(".env.bankbackup-" +
        datetime.now(timezone.utc).strftime("%Y%m%d-%H%M%S-%f"))
    shutil.copy2(env, backup)
    os.chmod(backup, 0o600)
    tmp = None
    try:
        with tempfile.NamedTemporaryFile(
                mode="w", encoding="utf-8", dir=env.parent,
                prefix=".env.bank-", delete=False) as output:
            tmp = Path(output.name)
            output.write(changed)
        os.chmod(tmp, 0o600)
        os.replace(tmp, env)
    finally:
        if tmp is not None and tmp.exists():
            tmp.unlink()
    print("DA LUU. Ban sao luu .env (chi o Codespaces):", backup.name)

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("project", type=Path)
    choice = parser.add_mutually_exclusive_group(required=True)
    choice.add_argument("--check", action="store_true")
    choice.add_argument("--configure", action="store_true")
    args = parser.parse_args()
    project = args.project.resolve()
    if not (project / "pom.xml").is_file() or not (project / "compose.yaml").is_file():
        error("Hay chi dung duong dan thu muc MENS STORE chua pom.xml va compose.yaml.")
    # No direct MySQL or order mutations. Existing application provides the QR flow.
    bank_source = project / "src/main/java/com/example/mens_store/service/BankTransferService.java"
    checkout = project / "src/main/resources/templates/checkout.html"
    if not bank_source.is_file() or not checkout.is_file():
        error("Ma nguon chua co chuc nang chuyen khoan; khong sua .env khi chua du luong thanh toan.")
    if "createQrUrl" not in bank_source.read_text(encoding="utf-8") or \
       'value="CHUYEN_KHOAN"' not in checkout.read_text(encoding="utf-8"):
        error("Phien ban checkout khac. Can kiem tra source, khong ep cap nhat.")
    env = project / ".env"
    lines, current = load(env)
    if args.check:
        try:
            code, bank, account, holder = validate(current)
        except ValueError as exc:
            print("CHUA KICH HOAT CHUYEN KHOAN:", exc)
            return 1
        print("BANK CONFIG OK:", bank, "| BIN", code, "| STK *****" + account[-4:])
        print("Chu tai khoan:", holder)
        return 0
    print("Khai bao tai khoan NHAN TIEN cho MENS STORE. Khong nhap mat khau hay OTP.")
    answers = {}
    for key, prompt in (
        (FIELDS[0], "Ma BIN ngan hang (6 chu so)"),
        (FIELDS[1], "Ten ngan hang"),
        (FIELDS[2], "So tai khoan nhan"),
        (FIELDS[3], "Ten chu tai khoan")):
        answers[key] = input(prompt + ": ").strip()
    code, bank, account, holder = validate(answers)
    print("Xac nhan:", bank, "|", code, "| STK", account, "|", holder)
    if input("Neu dung, go DONG Y: ").strip() != "DONG Y":
        print("Da huy. Khong thay doi .env.")
        return 1
    save(env, lines, answers)
    print("Hay kiem tra lai QR trong app ngan hang truoc khi nhan don that.")
    return 0

if __name__ == "__main__":
    try:
        sys.exit(main())
    except (OSError, ValueError, KeyboardInterrupt, EOFError) as exc:
        print("DUNG AN TOAN:", exc, file=sys.stderr)
        sys.exit(1)
