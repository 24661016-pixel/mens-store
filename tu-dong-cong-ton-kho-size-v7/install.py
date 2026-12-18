#!/usr/bin/env python3
"""MENS STORE V7: safe opt-in incremental per-size intake.

Usage: python3 install.py /workspaces/mens-store/mens-store --check|--apply
Does not touch MySQL, order records, secrets, or Docker volumes.
"""
from pathlib import Path
from datetime import datetime
import hashlib
import json
import os
import re
import shutil
import sys

MARK = 'MSIV7_AUTO_AGGREGATE'
TEMPLATE = Path('src/main/resources/templates/admin/stock-intake.html')
JS_V5 = Path('src/main/resources/static/assets/js/stock-intake-v5.js')
JS_V7 = Path('src/main/resources/static/assets/js/stock-intake-v7.js')
CSS_V7 = Path('src/main/resources/static/assets/css/stock-intake-v7.css')
SERVICE = Path('src/main/java/com/example/mens_store/service/MensSizeInventory.java')
GUARD = Path('src/main/java/com/example/mens_store/service/MensStockIntakeGuard.java')
ORDER = Path('src/main/java/com/example/mens_store/repository/OrderRepository.java')
SHOP = Path('src/main/java/com/example/mens_store/repository/ShopRepository.java')
SECURITY = Path('src/main/java/com/example/mens_store/config/SecurityConfig.java')


def fail(message):
    raise ValueError(message)


def once(text, old, new, desc):
    if old == new:
        return text
    if text.count(old) != 1:
        fail('Không xác định được duy nhất ' + desc + '; từ chối ghi đè file đã tùy chỉnh.')
    return text.replace(old, new, 1)


def plan(root, bundle):
    if not (root/'pom.xml').is_file():
        fail('Không tìm thấy pom.xml trong ' + str(root))
    for path in (TEMPLATE, JS_V5, SERVICE, GUARD, ORDER, SHOP, SECURITY):
        if not (root/path).is_file():
            fail('Thiếu ' + str(path) + '; cần cài V3 + V5 + V6 trước khi nâng cấp V7.')
    sec = (root/SECURITY).read_text(encoding='utf-8')
    if not re.search(r'\.requestMatchers\(\s*"/quan-tri"[^;]{0,350}?\.hasRole\(\s*"ADMIN"\s*\)', sec, re.S):
        fail('Không xác minh được quyền ADMIN của /quan-tri.')
    order = (root/ORDER).read_text(encoding='utf-8')
    shop = (root/SHOP).read_text(encoding='utf-8')
    guard = (root/GUARD).read_text(encoding='utf-8')
    if any(x not in order for x in ('sizeInventory.reserveForLine', 'sizeInventory.restoreForCanceledOrder')):
        fail('Chưa có cơ chế trừ/hoàn size V3 trong OrderRepository.')
    if 'managedSizes' not in shop or 'snapshot_total' not in guard or 'FOR UPDATE' not in guard:
        fail('Cơ chế chống ghi đè tồn kho đang thiếu hoặc khác phiên bản.')
    updated = {}

    html = (root/TEMPLATE).read_text(encoding='utf-8')
    if MARK in html:
        required = ['data-msiv7-mode', 'data-msiv7-target', 'stock-intake-v7.js', 'stock-intake-v7.css']
        if any(v not in html for v in required):
            fail('Mã V7 trong trang nhập kho không đầy đủ; không thể áp dụng lặp.')
    else:
        html = once(html,
            '<link rel="stylesheet" th:href="@{/assets/css/stock-intake-v5.css}">',
            '<link rel="stylesheet" th:href="@{/assets/css/stock-intake-v5.css}">\n'
            '  <link rel="stylesheet" th:href="@{/assets/css/stock-intake-v7.css}">',
            'liên kết stylesheet V5')
        html = once(html,
            '<legend>Nhập số lượng theo size</legend>',
            '<legend>Nhập số lượng theo size</legend>\n'
            '              <!-- ' + MARK + ': cộng dồn hoặc kiểm kê -->\n'
            '              <div class="msiv7-mode" th:if="${item.managed()}">\n'
            '                <label>Thao tác kho\n'
            '                  <select data-msiv7-mode>\n'
            '                    <option value="add">Nhập thêm hàng (cộng dồn)</option>\n'
            '                    <option value="set">Kiểm kê / đặt lại số còn</option>\n'
            '                  </select>\n'
            '                </label>\n'
            '                <p class="msiv7-hint" data-msiv7-hint>Nhập số chiếc bổ sung vào từng size.</p>\n'
            '              </div>\n'
            '              <p class="msiv7-notice" th:unless="${item.managed()}">'
            'Lần đầu: phân bổ đủ số hàng đang có; nếu tổng hiện tại bằng 0 thì nhập hàng mới và ghi lý do.</p>',
            'bộ chọn chế độ kho')
        html = once(html,
            'th:name="${\'size_\' + s.code()}" th:value="${item.managed() ? s.quantity() : \'\'}"',
            'th:attr="data-msiv7-size=${s.code()}" th:value="${item.managed() ? s.quantity() : \'\'}"',
            'tên input size hiển thị')
        html = once(html,
            '<input type="hidden" th:name="${\'snapshot_\' + s.code()}" th:value="${s.quantity()}">',
            '<input type="hidden" th:name="${\'size_\' + s.code()}" '
            'th:value="${s.quantity()}" data-msiv7-target>\n'
            '                  <input type="hidden" th:name="${\'snapshot_\' + s.code()}" th:value="${s.quantity()}">',
            'field gửi số lượng tuyệt đối đến backend')
        html = once(html,
            'Tổng size vừa nhập: <b data-msiv5-sum>—</b>',
            '<span data-msiv7-total-caption>Tổng tồn sau khi lưu:</span> '
            '<b class="msiv7-aggregate" data-msiv5-sum>—</b>',
            'phần xem trước tổng tồn')
        html = once(html,
            '<script th:src="@{/assets/js/stock-intake-v5.js}" defer></script>',
            '<script th:src="@{/assets/js/stock-intake-v7.js}" defer></script>',
            'script nhập kho V5')
        updated[str(TEMPLATE)] = html.encode('utf-8')

    service = (root/SERVICE).read_text(encoding='utf-8')
    if MARK in service:
        for key in ('firstReceipt', 'previousTotal == 0', 'reason.trim()'):
            if key not in service:
                fail('Service có marker V7 nhưng thiếu kiểm tra nhập kho lần đầu.')
    else:
        service = once(service,
            '''        if (before.isEmpty() && total != previousTotal)
            throw new IllegalArgumentException("Lần đầu phân bổ phải đủ " + previousTotal +
                " sản phẩm đang có. Nếu tồn thực tế khác, hãy kiểm kê tổng tồn trước.");
        if (!before.isEmpty() && total != previousTotal && (reason == null || reason.isBlank()))
            throw new IllegalArgumentException("Nhập lý do nhập hàng/kiểm kê khi thay đổi tổng tồn kho.");
        String why = before.isEmpty() ? "Phân bổ tồn kho ban đầu" :
            ((reason == null || reason.isBlank()) ? "Điều chỉnh phân bố giữa các size" : reason.trim());''',
            '''        // MSIV7_AUTO_AGGREGATE: a truly empty product may receive its first stock receipt.
        // Nonempty legacy aggregates MUST be reconciled before creating size rows.
        boolean firstReceipt = before.isEmpty() && previousTotal == 0 && total > 0;
        if (before.isEmpty() && total != previousTotal && !firstReceipt)
            throw new IllegalArgumentException("Lần đầu phân bổ phải đủ " + previousTotal +
                " sản phẩm đang có. Nếu tồn thực tế khác, hãy kiểm kê tổng tồn trước.");
        if ((firstReceipt || (!before.isEmpty() && total != previousTotal)) &&
                (reason == null || reason.isBlank()))
            throw new IllegalArgumentException("Nhập lý do nhập hàng/kiểm kê khi thay đổi tổng tồn kho.");
        String why = before.isEmpty() ? (firstReceipt ? reason.trim() : "Phân bổ tồn kho ban đầu") :
            ((reason == null || reason.isBlank()) ? "Điều chỉnh phân bố giữa các size" : reason.trim());''',
            'quy tắc nhập kho lần đầu trong V3')
        updated[str(SERVICE)] = service.encode('utf-8')

    for src in (JS_V7, CSS_V7):
        content = (bundle/src).read_bytes()
        target = root/src
        if target.is_file() and target.read_bytes() != content:
            fail('Asset đã tồn tại và khác bản V7: ' + str(src))
        elif target.exists() and not target.is_file():
            fail('Đích không phải tệp: ' + str(src))
        elif not target.is_file():
            updated[str(src)] = content
    return updated


def apply(root, pending):
    if not pending:
        print('ALREADY APPLIED - bộ cộng tồn kho đã có, không thay đổi file.')
        return
    backup = Path.home() / ('mens-stock-v7-backup-' + datetime.now().strftime('%Y%m%d-%H%M%S-%f'))
    backup.mkdir(parents=True)
    modified, created, hashes, applied = [], [], {}, []
    for path in pending:
        destination = root/path
        if destination.is_file():
            snapshot = backup/path
            snapshot.parent.mkdir(parents=True, exist_ok=True)
            shutil.copy2(destination, snapshot)
            modified.append(path)
        else:
            created.append(path)
    try:
        for path, payload in pending.items():
            destination = root/path
            destination.parent.mkdir(parents=True, exist_ok=True)
            temp = destination.with_name(destination.name+'.msiv7-tmp')
            temp.write_bytes(payload)
            if destination.is_file():
                shutil.copymode(destination, temp)
            os.replace(temp, destination)
            hashes[path] = hashlib.sha256(payload).hexdigest()
            applied.append(path)
        (backup/'manifest.json').write_text(json.dumps({
            'project': str(root), 'modified': modified, 'created': created,
            'hashes': hashes, 'version': MARK
        }, ensure_ascii=False, indent=2), encoding='utf-8')
    except Exception:
        for path in reversed(applied):
            target = root/path
            if (backup/path).is_file():
                shutil.copy2(backup/path,target)
            else:
                target.unlink(missing_ok=True)
        raise
    print('APPLY OK - sao lưu mã nguồn:', backup)
    print('Chưa thay đổi dữ liệu MySQL. Chỉ khi Admin bấm Lưu thì tồn từng size và tổng mới cập nhật.')


def main():
    if len(sys.argv) != 3 or sys.argv[2] not in ('--check', '--apply'):
        fail('Sử dụng: python3 install.py /workspaces/mens-store/mens-store --check|--apply')
    project = Path(sys.argv[1]).resolve()
    planned = plan(project, Path(__file__).resolve().parent)
    print('MENS STORE V7 - DỰ ÁN:', project)
    print('Số file cần cập nhật:', len(planned))
    for path in planned:
        print(' ', path)
    if sys.argv[2] == '--check':
        print('CHECK OK - KHÔNG SỬA FILE HOẶC DATABASE')
    else:
        apply(project, planned)


if __name__ == '__main__':
    try:
        main()
    except Exception as exc:
        print('DỪNG AN TOÀN:', exc, file=sys.stderr)
        sys.exit(1)
