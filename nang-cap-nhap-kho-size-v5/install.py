#!/usr/bin/env python3
"""MENS STORE V5: guarded, reversible integration of per-product size intake."""
import hashlib
import json
import os
import re
import shutil
import sys
from datetime import datetime
from pathlib import Path

VERSION = 'MS-INVENTORY-INTAKE-V5-2026-12'
J = Path('src/main/java/com/example/mens_store')
T = Path('src/main/resources/templates')


def fail(message):
    raise RuntimeError(message)


def sha(data):
    return hashlib.sha256(data).hexdigest()


def read_text(p):
    return p.read_text(encoding='utf-8')


def safe_link_update(text, label):
    if VERSION in text:
        return text
    # Known page contains admin product h1. Insert only in a uniquely identified context.
    old = re.search(r'<h1\b[^>]*class="[^"]*admin-title[^"]*"[^>]*>.*?</h1>', text, re.S)
    if label == 'size':
        old = re.search(r'<h1\b[^>]*>\s*Quản lý tồn kho\s*</h1>', text, re.S)
    if not old:
        print('CHÚ Ý: không chèn menu tự động vào một trang đã được tùy chỉnh; sử dụng /quan-tri/nhap-kho')
        return text
    anchor = old.group(0)
    if text.count(anchor) != 1:
        print('CHÚ Ý: tiêu đề xuất hiện nhiều lần, bỏ qua chèn liên kết để bảo vệ giao diện cũ.')
        return text
    note = ('\n<div class="msiv5-entry"><!-- ' + VERSION + ' -->'
            '<a style="display:inline-block;margin:12px 0;padding:10px 14px;border-radius:10px;background:#a85d37;color:#fff;text-decoration:none;font-weight:700"'
            ' th:href="@{/quan-tri/nhap-kho}">Nhập kho chi tiết từng sản phẩm / size</a></div>')
    return text.replace(anchor, anchor + note, 1)


def plan(root, package):
    if not (root/'pom.xml').is_file():
        fail('Không tìm thấy pom.xml. Cần trỏ đến /workspaces/mens-store/mens-store')
    security = root/J/'config/SecurityConfig.java'
    service = root/J/'service/MensSizeInventory.java'
    order = root/J/'repository/OrderRepository.java'
    shop = root/J/'repository/ShopRepository.java'
    for f in (security, service, order, shop):
        if not f.is_file():
            fail('Thiếu tệp bắt buộc: ' + str(f.relative_to(root)) +
                 '. Bản V5 yêu cầu hệ thống kho V3 đã được cài.')
    sec = read_text(security)
    if not re.search(r'\.requestMatchers\(\s*"/quan-tri"[^;]{0,250}?\.hasRole\(\s*"ADMIN"\s*\)', sec, re.S):
        fail('Không xác nhận được quyền ROLE_ADMIN trên /quan-tri. Dừng để bảo vệ dữ liệu kho.')
    v3 = read_text(service)
    for anchor in ('sizeOverview(', 'sizesFor(', 'void update(', 'class MensSizeInventory'):
        if anchor not in v3:
            fail('Mô-đun kho size hiện tại chưa tương thích: thiếu ' + anchor)
    if ('sizeInventory.reserveForLine' not in read_text(order)
            or 'sizeInventory.restoreForCanceledOrder' not in read_text(order)
            or 'managedSizes' not in read_text(shop)):
        fail('Chưa tìm thấy cơ chế trừ/hoàn đúng size hoặc khóa sửa tổng kho. '
             'Không cài giao diện nhập kho trước khi hoàn thiện V3.')
    files = {}
    for file in (package/'src').rglob('*'):
        if not file.is_file():
            continue
        rel = file.relative_to(package)
        target = root/rel
        desired = file.read_bytes()
        if target.is_file():
            if target.read_bytes() != desired:
                fail('Đã có file chỉnh sửa riêng, không ghi đè: ' + str(rel))
        elif target.exists():
            fail('Đường dẫn đích không phải file: ' + str(rel))
        else:
            files[str(rel)] = desired
    for rel,label in (('src/main/resources/templates/admin/products.html','products'),
                      ('src/main/resources/templates/admin/size-inventory.html','size')):
        p = root/rel
        if not p.is_file():
            print('CHÚ Ý: không tìm thấy trang menu ' + rel + ', bỏ qua (tính năng vẫn truy cập bằng URL).')
            continue
        old = read_text(p)
        new = safe_link_update(old,label)
        if old != new:
            files[rel] = new.encode('utf-8')
    return files


def apply(root, planned):
    if not planned:
        print('ALREADY APPLIED - không có file cần thay đổi.')
        return
    backup = Path.home() / ('mens-stock-v5-backup-' + datetime.now().strftime('%Y%m%d-%H%M%S-%f'))
    backup.mkdir(parents=True)
    modified, created, fingerprints = [], [], {}
    for rel in planned:
        target = root/rel
        if target.is_file():
            dest = backup/rel
            dest.parent.mkdir(parents=True,exist_ok=True)
            shutil.copy2(target,dest)
            modified.append(rel)
        else:
            created.append(rel)
    written = []
    try:
        for rel, data in planned.items():
            target = root/rel
            target.parent.mkdir(parents=True,exist_ok=True)
            tmp = target.with_name(target.name+'.mens-v5-tmp')
            tmp.write_bytes(data)
            if target.exists(): shutil.copymode(target,tmp)
            os.replace(tmp,target)
            fingerprints[rel] = sha(data)
            written.append(rel)
        (backup/'manifest.json').write_text(json.dumps({
            'project': str(root), 'modified':modified, 'created':created,
            'hashes':fingerprints,'version':VERSION
        },ensure_ascii=False,indent=2),encoding='utf-8')
    except Exception:
        for rel in reversed(written):
            target = root/rel
            if (backup/rel).is_file(): shutil.copy2(backup/rel,target)
            else: target.unlink(missing_ok=True)
        raise
    print('APPLY OK - Đã sao lưu file trong:',backup)
    print('Chưa ghi một dòng dữ liệu nào vào MySQL. Admin cần nhập số lượng theo kiểm kê thực tế.')


def main():
    if len(sys.argv) != 3 or sys.argv[2] not in ('--check','--apply'):
        fail('Dùng: python3 install.py /workspaces/mens-store/mens-store --check|--apply')
    root = Path(sys.argv[1]).resolve()
    package = Path(__file__).resolve().parent
    planned = plan(root,package)
    print('DỰ ÁN:',root)
    print('SỐ FILE DỰ KIẾN THAY ĐỔI:',len(planned))
    for f in planned: print(' ',f)
    if sys.argv[2] == '--check':
        print('CHECK OK - CHƯA SỬA FILE / MYSQL')
    else:
        apply(root,planned)

if __name__=='__main__':
    try:
        main()
    except Exception as ex:
        print('DỪNG AN TOÀN:',ex,file=sys.stderr)
        sys.exit(1)
