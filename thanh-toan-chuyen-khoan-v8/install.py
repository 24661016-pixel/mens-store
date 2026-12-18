#!/usr/bin/env python3
"""Safe bank-transfer activation patch for MENS STORE 2.1.1 variants.

Requires existing COD/CHUYEN_KHOAN, VietQR, authenticated ownership of receipt,
admin manual confirmation and database payment columns. Never overwrites live .env,
never creates fake bank info or marks orders paid. Refuses missing prerequisites.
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

BANK = 'src/main/java/com/example/mens_store/service/BankTransferService.java'
CHECKOUT = 'src/main/java/com/example/mens_store/controller/CheckoutController.java'
ADMIN = 'src/main/java/com/example/mens_store/controller/AdminController.java'
REPO = 'src/main/java/com/example/mens_store/repository/OrderRepository.java'
SERVICE = 'src/main/java/com/example/mens_store/service/OrderService.java'
CUSTOMER = 'src/main/java/com/example/mens_store/controller/CustomerOrderController.java'
FORM = 'src/main/java/com/example/mens_store/model/CheckoutForm.java'
CHECKOUT_HTML = 'src/main/resources/templates/checkout.html'
RECEIPT_HTML = 'src/main/resources/templates/success.html'
ADMIN_HTML = 'src/main/resources/templates/admin/order.html'
PROPERTIES = 'src/main/resources/application.properties'
COMPOSE = 'compose.yaml'
EXAMPLE = '.env.example'
VERSION = 'MENS_BANK_TRANSFER_V8'


def fail(msg):
    raise ValueError(msg)


def ensure_support(root):
    paths = [BANK,CHECKOUT,ADMIN,REPO,SERVICE,CUSTOMER,FORM,CHECKOUT_HTML,RECEIPT_HTML,ADMIN_HTML,PROPERTIES,COMPOSE]
    if not (root/'pom.xml').is_file(): fail('Khong tim thay pom.xml.')
    for name in paths:
        if not (root/name).is_file():
            fail('Chua co ho tro chuyen khoan tai ' + name + '. Khong ghi de source cua phien ban khac.')
    bank = (root/BANK).read_text(encoding='utf-8')
    checkout = (root/CHECKOUT).read_text(encoding='utf-8')
    service = (root/SERVICE).read_text(encoding='utf-8')
    repo = (root/REPO).read_text(encoding='utf-8')
    customer = (root/CUSTOMER).read_text(encoding='utf-8')
    form = (root/FORM).read_text(encoding='utf-8')
    checkout_html = (root/CHECKOUT_HTML).read_text(encoding='utf-8')
    receipt = (root/RECEIPT_HTML).read_text(encoding='utf-8')
    admin_html = (root/ADMIN_HTML).read_text(encoding='utf-8')
    admin = (root/ADMIN).read_text(encoding='utf-8')
    requirements = [
      (bank, ('isConfigured','createQrUrl','img.vietqr.io'),BANK),
      (checkout, ('CHUYEN_KHOAN','transfers.isConfigured'),CHECKOUT),
      (service, ('CHUYEN_KHOAN','confirmTransferPayment','isTransferPaymentPending'),SERVICE),
      (repo, ('CHO_KIEM_TRA','DA_THANH_TOAN','confirmTransferPayment'),REPO),
      (customer, ('createQrUrl','findOwnedByCode','waitingForTransfer'),CUSTOMER),
      (form, ('CHUYEN_KHOAN','paymentMethod'),FORM),
      (checkout_html, ('value="COD"','value="CHUYEN_KHOAN"','transferConfigured'),CHECKOUT_HTML),
      (receipt, ('qrUrl','waitingForTransfer','transferAccount'),RECEIPT_HTML),
      (admin_html, ('xac-nhan-thanh-toan','transactionCode'),ADMIN_HTML),
      (admin, ('confirmTransferPayment','@RequestMapping("/quan-tri")'),ADMIN),
    ]
    for content, tokens, name in requirements:
        if any(t not in content for t in tokens):
            fail('Thieu luong chuyen khoan an toan tai ' + name + '. Khong ep ghi de.')
    if 'hasRole("ADMIN")' not in (root/'src/main/java/com/example/mens_store/config/SecurityConfig.java').read_text(encoding='utf-8'):
        fail('Khong xac nhan duoc quyen Admin. Dung de bao ve trang xac nhan thanh toan.')
    return {name:(root/name).read_text(encoding='utf-8') for name in paths + ([EXAMPLE] if (root/EXAMPLE).is_file() else [])}


def change_once(content, old, new, key):
    if old == new: return content
    if content.count(old) == 1: return content.replace(old, new, 1)
    if new in content: return content
    fail('Phien ban khac tai ' + key + '; dung lai khong ghi de.')


def patch(root):
    before = ensure_support(root)
    changed = dict(before)
    # Never ship someone else's account number as a receiver fallback.
    fallbacks = [
       (PROPERTIES, 'payment.bank-account=${PAYMENT_BANK_ACCOUNT:1069811696}', 'payment.bank-account=${PAYMENT_BANK_ACCOUNT:}'),
       (COMPOSE, 'PAYMENT_BANK_ACCOUNT: ${PAYMENT_BANK_ACCOUNT:-1069811696}', 'PAYMENT_BANK_ACCOUNT: ${PAYMENT_BANK_ACCOUNT:-}'),
       (BANK, '@Value("${payment.bank-account:${PAYMENT_BANK_ACCOUNT:1069811696}}")', '@Value("${payment.bank-account:${PAYMENT_BANK_ACCOUNT:}}")'),
    ]
    if EXAMPLE in before:
        fallbacks.append((EXAMPLE, 'PAYMENT_BANK_ACCOUNT=1069811696', 'PAYMENT_BANK_ACCOUNT='))
    for name, old, new in fallbacks:
        if old in changed[name]:
            changed[name] = change_once(changed[name], old, new, name)
        elif new in changed[name]: pass
        else:
            # Another version can already configure the bank without fallback.
            if name in (BANK,PROPERTIES,COMPOSE) and 'PAYMENT_BANK_ACCOUNT' not in changed[name]:
                fail('Khong tim thay cau hinh tai khoan trong ' + name)
    # Ensure the beneficiary is visible on checkout before placing an order.
    target = 'model.addAttribute("bankAccountName", transfers.getBankAccountName());'
    if target not in changed[CHECKOUT]:
        anchor = 'model.addAttribute("bankName", transfers.getBankName());'
        changed[CHECKOUT] = change_once(changed[CHECKOUT],anchor,anchor+'\n        '+target,CHECKOUT)
    if 'bankAccountName' not in changed[CHECKOUT_HTML]:
        anchor = 'số tài khoản <strong th:text="${bankAccount}"></strong>.'
        update = 'số tài khoản <strong th:text="${bankAccount}"></strong>, chủ tài khoản <strong th:text="${bankAccountName}"></strong>.'
        changed[CHECKOUT_HTML] = change_once(changed[CHECKOUT_HTML], anchor, update, CHECKOUT_HTML)
    # Important: deliberate manual reconciliation, no client-provided 'paid' flag.
    pending = {name:text.encode('utf-8') for name,text in changed.items() if text != before[name]}
    return pending


def install(root, pending):
    if not pending:
        print('ALREADY APPLIED. Co san CHUYEN KHOAN / VietQR; khong doi source.')
        return
    backup = Path.home()/('mens-bank-v8-backup-'+datetime.now(timezone.utc).strftime('%Y%m%d-%H%M%S-%f'))
    backup.mkdir(mode=0o700, parents=False, exist_ok=False)
    hashes={}
    try:
        for name,content in pending.items():
            original=root/name
            dest=backup/name
            dest.parent.mkdir(parents=True, exist_ok=True)
            shutil.copy2(original,dest)
        for name,content in pending.items():
            original=root/name
            with tempfile.NamedTemporaryFile(dir=original.parent, prefix='.bankv8-', delete=False) as tf:
                tf.write(content)
                temp=tf.name
            os.chmod(temp, original.stat().st_mode & 0o777)
            os.replace(temp,original)
            hashes[name]=hashlib.sha256(content).hexdigest()
        (backup/'manifest.json').write_text(json.dumps({'project':str(root),'version':VERSION,'updated':hashes},indent=2), encoding='utf-8')
    except Exception:
        for name in pending:
            saved=backup/name
            if saved.is_file(): shutil.copy2(saved,root/name)
        raise
    print('APPLY OK. Sao luu source:',backup)
    print('CHUA THAY DOI .env HOAC DATABASE. Chay configure_bank.py --configure de nhap ngan hang nhan.')


def main():
    ap=argparse.ArgumentParser()
    ap.add_argument('project',type=Path)
    mode=ap.add_mutually_exclusive_group(required=True)
    mode.add_argument('--check',action='store_true')
    mode.add_argument('--apply',action='store_true')
    args=ap.parse_args()
    root=args.project.resolve()
    pending=patch(root)
    print(VERSION, 'OK. So file source can chinh:',len(pending))
    for x in pending: print(' -',x)
    if args.check: print('CHECK OK - chi doc source, chua sua DB / .env')
    else: install(root,pending)

if __name__ == '__main__':
    try:main()
    except (ValueError,OSError) as e:
        print('DUNG AN TOAN:',e,file=sys.stderr);sys.exit(1)
