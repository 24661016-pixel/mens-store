#!/usr/bin/env python3
"""Repair a partly applied MENS STORE commerce add-on (add missing module files only).

Run within GitHub Codespaces:
    python3 repair_missing.py /workspaces/mens-store/mens-store /tmp/mens-commerce-addon --check
    python3 repair_missing.py /workspaces/mens-store/mens-store /tmp/mens-commerce-addon --apply

No modification of SQL, original application files, existing customizations or Docker.
"""
from __future__ import annotations

import os
import shutil
import sys
from pathlib import Path

MANIFEST = (
    'src/main/java/com/example/mens_store/service/MensCommerce.java',
    'src/main/java/com/example/mens_store/config/MensCommerceSchema.java',
    'src/main/java/com/example/mens_store/controller/MensTrackingController.java',
    'src/main/java/com/example/mens_store/controller/MensShippingAdminController.java',
    'src/main/java/com/example/mens_store/controller/MensLoyaltyController.java',
    'src/main/resources/templates/mens/tracking-search.html',
    'src/main/resources/templates/mens/tracking-detail.html',
    'src/main/resources/templates/mens/loyalty-wallet.html',
    'src/main/resources/static/assets/css/mens-commerce.css',
)


def main():
    if len(sys.argv) not in (3, 4):
        raise RuntimeError('Dung: python3 repair_missing.py <thu-muc-ung-dung> <thu-muc-giai-nen-goi> [--check|--apply]')
    target = Path(sys.argv[1]).resolve()
    addon = Path(sys.argv[2]).resolve()
    mode = sys.argv[3] if len(sys.argv) == 4 else '--check'
    if mode not in ('--check', '--apply'):
        raise RuntimeError('Chi chap nhan --check hoac --apply')
    if not (target / 'pom.xml').is_file():
        raise RuntimeError('Sai thu muc ung dung: thieu pom.xml')
    repository = target / 'src/main/java/com/example/mens_store/repository/OrderRepository.java'
    if not repository.is_file():
        raise RuntimeError('Khong tim thay OrderRepository.java trong du an')
    repo_source = repository.read_text(encoding='utf-8')
    if 'com.example.mens_store.service.MensCommerce' not in repo_source:
        raise RuntimeError('OrderRepository chua tham chieu MensCommerce; khong duoc them module vao mot du an khac phien ban.')

    src_root = addon if (addon / 'src').is_dir() else addon / 'extension'
    if not (src_root / 'src').is_dir():
        raise RuntimeError('Khong tim thay cac file bo nang cap tai ' + str(addon) + '. Can giai nen lai goi tar.gz truoc.')

    missing = []
    existing = []
    for relative in MANIFEST:
        src = src_root / relative
        dst = target / relative
        if not src.is_file():
            raise RuntimeError('Goi nang cap thieu file nguon: ' + relative)
        contents = src.read_text(encoding='utf-8')
        if not contents.strip():
            raise RuntimeError('File bo nang cap rong: ' + relative)
        if relative.endswith('MensCommerce.java'):
            if 'package com.example.mens_store.service;' not in contents or 'public class MensCommerce' not in contents:
                raise RuntimeError('MensCommerce.java sai package hoac sai ten lop')
        if dst.is_file():
            existing.append(relative)
            # A customized file is preserved; do not overwrite it.
        elif dst.exists():
            raise RuntimeError('Duong dan file dang bi chiem boi thu muc hoac loai khac: ' + relative)
        else:
            missing.append(relative)

    print('DU AN:', target)
    print('GOI:', src_root)
    print('DA CO:', len(existing), 'file')
    print('CON THIEU:', len(missing), 'file')
    for relative in missing:
        print('  +', relative)
    if not missing:
        print('Khong co file module bi thieu. Neu Maven van loi, kiem tra package va noi dung lop.');return
    if mode == '--check':
        print('KIEM TRA THANH CONG: Chua ghi bat ky file nao.')
        return

    written = []
    try:
        for relative in missing:
            src, dst = src_root / relative, target / relative
            dst.parent.mkdir(parents=True, exist_ok=True)
            # Exclusive create: never overwrite a file added concurrently.
            with src.open('rb') as source, dst.open('xb') as output:
                shutil.copyfileobj(source, output)
            written.append(dst)
        print('DA BO SUNG', len(written), 'FILE. Khong doi cac file cu, SQL, .env hoac Docker.')
        print('TIEP THEO: cd', target, '&& mvn -DskipTests compile')
    except Exception:
        for dst in reversed(written):
            dst.unlink(missing_ok=True)
        raise


if __name__ == '__main__':
    try:
        main()
    except Exception as exc:
        print('CHUA SUA:', exc, file=sys.stderr)
        sys.exit(1)
