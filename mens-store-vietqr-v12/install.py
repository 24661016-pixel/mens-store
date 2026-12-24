#!/usr/bin/env python3
"""Upgrade V11 QR receipts in the existing Spring Boot checkout. No bank writes."""
import argparse
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys
import tempfile
import time
import urllib.request
import urllib.error

HERE = Path(__file__).resolve().parent
JAVA = 'src/main/java/com/example/mens_store/'
SVC = JAVA+'service/'
BANK = SVC+'BankTransferService.java'
QR = SVC+'VietQrLocalRenderer.java'
CTRL = JAVA+'controller/CustomerOrderController.java'
MEMO = SVC+'MensTransferMemo.java'
T = 'src/main/resources/templates/'
PAGE = T+'success.html'
CHECKOUT = T+'checkout.html'
JS = 'src/main/resources/static/assets/js/mens-qr-v12.js'
ADMIN = [T+'admin/order.html', T+'admin/mens-order-detail.html']
BRAND = "mens-store"


def require(ok, msg):
    if not ok:
        raise ValueError(msg)


def once(source, old, new, where):
    if new in source and source.count(new) == 1:
        return source
    require(source.count(old) == 1, 'Không nhận ra phần '+where+'. Chưa ghi thay đổi.')
    return source.replace(old, new, 1)


def renderer(src):
    require('QRIBFTTA' in src and '"A000000727"' in src and 'crc16(msg)' in src,
            'Cần bộ tạo VietQR cục bộ của V11.')
    src = once(src, '    public static String buildPayload(String bankBin, String account, long amount, String orderCode) {',
'''    public static String buildPayload(String bankBin, String account, long amount, String orderCode) {
        return buildPayload(bankBin, account, amount, orderCode, null);
    }

    // MENS_NAMED_QR_V12. Extended memo for compatible banking apps. A null
    // memo keeps the original 25-character order code mode byte for byte.
    static String buildPayload(String bankBin, String account, long amount, String orderCode, String memo) {''', 'buildPayload')
    src = src.replace('// Additional data ID 08 (purpose) is at most 25 ASCII characters.',
                      '// The order reference and legacy memo stay within 25 characters.')
    src = once(src, '        String beneficiary = tlv("00", bankBin) + tlv("01", account);',
'''        if (memo != null && !memo.matches("[A-Z ]{1,50}")) {
            throw new IllegalArgumentException("Nội dung chuyển khoản không hợp lệ.");
        }
        // 03 is a store label, never a bank account holder. 05 carries the
        // order reference separately; not all apps display it on statements.
        String additional = memo == null ? tlv("08", orderCode)
                : tlv("03", "mens-store") + tlv("05", orderCode) + tlv("08", memo);
        String beneficiary = tlv("00", bankBin) + tlv("01", account);''', 'nội dung QR')
    src = once(src, 'tlv("62", tlv("08", orderCode))', 'tlv("62", additional)', 'trường 62')
    src = once(src, '        String payload = buildPayload(bankBin, account, amount, orderCode);',
'''        return createDataUri(bankBin, account, amount, orderCode, null);
    }

    static String createDataUri(String bankBin, String account, long amount, String orderCode, String memo) {
        String payload = buildPayload(bankBin, account, amount, orderCode, memo);''', 'ảnh VietQR')
    return src


def bank(src):
    require(all(x in src for x in ('"970436".equals(bankCode)', '"Vietcombank".equalsIgnoreCase(bankName)',
                                     'VietQrLocalRenderer.createDataUri(bankCode, bankAccount, amount, orderCode)',
                                     'if (!isConfigured())')), 'Cần cấu hình Vietcombank và VietQR cục bộ V11.')
    return once(src, '    public String createQrUrl(long amount, String orderCode) {',
'''    public String createNamedQrUrl(long amount, String orderCode, String memo) {
        if (!isConfigured()) throw new IllegalStateException("Chưa có tài khoản Vietcombank nhận tiền.");
        if (memo == null || memo.isBlank()) throw new IllegalArgumentException("Thiếu nội dung chuyển khoản.");
        return VietQrLocalRenderer.createDataUri(bankCode, bankAccount, amount, orderCode, memo);
    }

    public String createQrUrl(long amount, String orderCode) {''', 'BankTransferService')


def controller(src):
    require(all(x in src for x in ('findOwnedByCode(', 'waitingForTransfer', 'CHUYEN_KHOAN', 'DA_THANH_TOAN',
                                  'DA_HUY', 'if (waiting && transfers.isConfigured())')),
            'Thiếu điều kiện kiểm tra đơn hàng hoặc thanh toán.')
    if 'findGuestByCode(' in src:
        require('CheckoutSupport.owns(' in src, 'Không xác nhận được quyền truy cập đơn vãng lai.')
    src = once(src, 'import com.example.mens_store.service.BankTransferService;',
               'import com.example.mens_store.service.BankTransferService;\nimport com.example.mens_store.service.MensTransferMemo;', 'import')
    src = once(src, '    private final BankTransferService transfers;',
               '    private final BankTransferService transfers;\n    private final MensTransferMemo transferMemo;', 'dịch vụ')
    src = once(src, 'BankTransferService transfers) {',
               'BankTransferService transfers, MensTransferMemo transferMemo) {\n        this.transferMemo = transferMemo;', 'hàm khởi tạo')
    src = once(src, '            model.addAttribute("qrUrl", transfers.createQrUrl(order.total(), order.code()));',
'''            String memo = transferMemo.content(order.id(), order.code(), order.customerName());
            model.addAttribute("transferContent", memo);
            model.addAttribute("qrUrl", transfers.createNamedQrUrl(order.total(), order.code(), memo));
            model.addAttribute("compactQrUrl", transfers.createQrUrl(order.total(), order.code()));''', 'nội dung biên nhận')
    require(src.index('if (waiting && transfers.isConfigured())') < src.index('transfers.createNamedQrUrl('),
            'Lệnh tạo QR phải ở trong phần chờ thanh toán.')
    return src


def receipt(src):
    require(all(k in src for k in ('waitingForTransfer and transferConfigured','${bankAccountName}',
          'data-copy="transferContent"', 'id="transferAccount"', '${order.code()}', 'id="copyStatus"')),
          'Mẫu biên nhận thiếu thông tin người nhận hoặc quyền thanh toán.')
    src = once(src, '<h2>Chuyển khoản Vietcombank cho đơn này</h2>',
               '<h2>Chuyển khoản cho <span style="text-transform:none">mens-store</span></h2>', 'tên cửa hàng')
    src = once(src, '<img th:src="${qrUrl}"',
'''<img id="mensQrImage" th:src="${qrUrl}"
             th:attr="data-compact-src=${compactQrUrl},data-order-code=${order.code()}"''', 'QR trên trang')
    src = once(src, '<span id="transferContent" th:text="${order.code()}"></span>',
               '<span id="transferContent" aria-live="polite" style="overflow-wrap:anywhere" th:text="${transferContent}"></span>',
               'nút sao chép')
    src = once(src, '<p id="qrUnavailable"',
'''<button id="mensQrSwitch" hidden type="button" class="btn btn-small" style="display:none;max-width:100%;white-space:normal">Không quét được? Dùng QR theo mã đơn</button>
        <p id="qrUnavailable"''', 'QR dự phòng')
    src = src.replace('Mở ứng dụng ngân hàng, quét mã QR và đối chiếu người nhận, số tiền cùng mã đơn trước khi xác nhận.',
                      'Quét mã bằng ứng dụng ngân hàng. Kiểm tra chủ tài khoản, số tiền và nội dung trước khi xác nhận.')
    src = re.sub(r'<p class="note">Giữ đúng mã đơn trong nội dung chuyển khoản[^<]*</p>',
                 '<p class="note">Giữ nguyên nội dung hiển thị. Cửa hàng sẽ xác nhận sau khi nhận tiền. Nếu đã chuyển, vui lòng không thanh toán lại.</p>', src)
    src = once(src, '</body>', '<script defer th:src="@{/assets/js/mens-qr-v12.js}"></script>\n</body>', 'script QR')
    return src.replace("MENS STORE", BRAND)


def checkout(src):
    require('value="CHUYEN_KHOAN"' in src and 'transferConfigured' in src, 'Thiếu lựa chọn chuyển khoản.')
    src = once(src, 'Chuyển khoản Vietcombank bằng VietQR',
               'Chuyển khoản cho mens-store qua VietQR (Vietcombank)', 'phương thức thanh toán')
    src = src.replace('Sau khi đặt hàng, bạn sẽ thấy mã QR có số tiền và mã đơn.',
                      'Mã QR sẽ điền sẵn số tiền và nội dung theo tên tài khoản hoặc tên khách khi đặt hàng.')
    return src.replace("MENS STORE", BRAND)


def admin(src):
    if 'mensTransferMemo.content(' in src: return src
    if not all(s in src for s in ('order.code()', 'order.id()', 'order.customerName()', 'xac-nhan-thanh-toan')):
        return src
    src = src.replace('đối chiếu số tiền và mã đơn trước khi xác nhận đã thu.',
                      'đối chiếu số tiền, nội dung và mã giao dịch trước khi xác nhận đã thu.')
    pattern = r'(?m)^([ \t]*)<form\b[^>]*?/xac-nhan-thanh-toan[^>]*>'
    if len(re.findall(pattern, src)) != 1: return src
    insert = '''<p class="note" th:if="${order.paymentMethod() == 'CHUYEN_KHOAN' and order.status() != 'DA_HUY' and order.paymentStatus() != 'DA_THANH_TOAN'}">
          Nội dung dự kiến <strong th:text="${@mensTransferMemo.content(order.id(), order.code(), order.customerName())}"></strong>.
          QR dự phòng dùng mã đơn <strong th:text="${order.code()}"></strong>. Nếu trùng tên và số tiền, hãy kiểm tra mã giao dịch.
        </p>'''
    return re.sub(pattern, lambda m: m.group(1)+insert+'\n'+m.group(0), src)


def plan(root):
    require((root/'pom.xml').is_file() and (root/'compose.yaml').is_file(), 'Thiếu dự án Maven/Compose.')
    edits = {}
    def stage(rel, source=None, transform=None):
        path = root / rel
        require(path.resolve() == path and not path.is_symlink(), 'Đường dẫn không an toàn '+rel)
        before = path.read_bytes() if path.is_file() else None
        if source:
            after = (HERE/source).read_bytes()
            require(before is None or before == after, 'Đã có tệp tùy chỉnh '+rel)
        else:
            require(before is not None, 'Thiếu tệp '+rel)
            text = before.decode('utf-8')
            crlf = '\r\n' in text
            result = transform(text.replace('\r\n','\n'))
            if crlf: result = result.replace('\n','\r\n')
            after = result.encode('utf-8')
        if after != before: edits[rel] = (before, after)
    stage(MEMO, 'MensTransferMemo.java')
    stage(JS, 'qr-toggle.js')
    for rel, fn in [(BANK,bank), (QR,renderer), (CTRL,controller), (PAGE,receipt), (CHECKOUT,checkout)]:
        stage(rel, transform=fn)
    for rel in ADMIN:
        if (root/rel).is_file(): stage(rel, transform=admin)
    return edits


def put(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    fd, tmp = tempfile.mkstemp(prefix='.qr12-', dir=path.parent)
    try:
        with os.fdopen(fd,'wb') as f: f.write(data)
        os.chmod(tmp, path.stat().st_mode & 0o777 if path.exists() else 0o644)
        os.replace(tmp, path)
    finally:
        Path(tmp).unlink(missing_ok=True)


def apply(root, edits, pre_launch=None):
    backup = None
    if edits:
        backup = Path(tempfile.mkdtemp(prefix='mens-qr-v12-backup-',dir=Path.home()))
        for rel, (old, new) in edits.items():
            if old is not None:
                target = backup/rel
                target.parent.mkdir(parents=True, exist_ok=True)
                target.write_bytes(old)
        (backup/'created.json').write_text(json.dumps([rel for rel,(old,_) in edits.items() if old is None]))
        print('Bản sao lưu riêng tại', backup, flush=True)
    changed = []
    try:
        for rel, (old, new) in edits.items():
            p = root/rel
            require(p.resolve() == p and (p.read_bytes() if p.exists() else None) == old,
                    'Tệp vừa thay đổi ngoài bộ cài '+rel)
            put(p, new)
            changed.append(rel)
        require(not plan(root), 'Kiểm tra mã sau khi ghi chưa đạt.')
        if pre_launch: pre_launch()
    except BaseException:
        for rel in reversed(changed):
            p = root/rel
            old, new = edits[rel]
            if not p.is_file() or p.read_bytes()!=new:
                print('Tệp đã được chỉnh riêng, không ghi đè', rel, file=sys.stderr)
                continue
            if old is None: p.unlink()
            else: put(p, old)
        raise
    return backup


KEYS = ('PAYMENT_BANK_NAME','PAYMENT_BANK_CODE','PAYMENT_BANK_ACCOUNT','PAYMENT_BANK_ACCOUNT_NAME')


def compose(root, *args, capture=False):
    env = dict(os.environ)
    for key in KEYS: env.pop(key, None)
    result = subprocess.run(['docker','compose','--env-file','.env',*args],cwd=root,
                            env=env, check=True, stdout=subprocess.PIPE if capture else None,
                            stderr=subprocess.PIPE if capture else None)
    return result.stdout


def container(root, service):
    ids = compose(root,'ps','-q',service,capture=True).decode().split()
    if not ids: return None
    require(len(ids)==1, 'Không xác định được container '+service)
    return json.loads(subprocess.check_output(['docker','inspect',ids[0]],cwd=root))[0]


def same_bank(obj, wanted):
    env = dict(line.split('=',1) for line in obj['Config']['Env'] if '=' in line)
    return all(env.get(k) == wanted[k] for k in KEYS)


def preflight(root):
    require((root/'.env').is_file(), 'Thiếu .env hiện có của website.')
    cfg = json.loads(compose(root,'config','--format','json',capture=True))
    env = cfg['services']['web']['environment']
    wanted = {k: str(env.get(k) or '') for k in KEYS}
    require(wanted['PAYMENT_BANK_CODE']=='970436' and wanted['PAYMENT_BANK_NAME'].lower()=='vietcombank'
            and re.fullmatch('[0-9]{6,19}',wanted['PAYMENT_BANK_ACCOUNT'])
            and wanted['PAYMENT_BANK_ACCOUNT_NAME'].strip(), 'Cấu hình nhận tiền Vietcombank chưa đầy đủ.')
    old = container(root, 'web')
    require(not old or same_bank(old, wanted),
            'Thông tin ngân hàng trong Compose khác web đang chạy. Dừng để giữ nguyên tài khoản đang nhận tiền.')
    db = container(root,'db')
    require(db and db['State']['Running'] and db['State'].get('Health',{}).get('Status','healthy')=='healthy',
            'Dịch vụ db chưa sẵn sàng. Các tệp chưa thay đổi.')
    return wanted


def launch(root, wanted):
    compose(root,'up','-d','--no-deps','--no-build','--force-recreate','web')
    current = container(root, 'web')
    require(current and same_bank(current, wanted), 'Không xác minh được cấu hình nhận tiền trên container mới.')
    expected = (root/JS).read_bytes()
    opener = urllib.request.build_opener(urllib.request.ProxyHandler({}))
    for _ in range(60):
        try:
            with opener.open('http://127.0.0.1:8080/assets/js/mens-qr-v12.js',timeout=2) as rsp:
                if rsp.status == 200 and rsp.read(len(expected)+1) == expected:
                    print('V12 OK | mens-store | Web đã chạy bản mới và giữ nguyên tài khoản Vietcombank.')
                    return
        except (OSError,urllib.error.URLError):
            pass
        time.sleep(2)
    raise ValueError('Đã tạo lại web nhưng chưa xác minh được V12 ở cổng 8080. Kiểm tra docker compose logs --tail=60 web.')


def main():
    p = argparse.ArgumentParser()
    p.add_argument('app',type=Path)
    mode = p.add_mutually_exclusive_group(required=True)
    for flag in ('--check','--apply','--deploy'): mode.add_argument(flag,action='store_true')
    args = p.parse_args()
    root = args.app.resolve()
    changes = plan(root)
    print('V12 | Tệp cần cập nhật',len(changes),flush=True)
    for rel in changes: print(' -',rel)
    if args.check:
        print('CHECK OK | Chưa ghi tệp.')
        return
    if args.deploy:
        wanted = preflight(root)
        apply(root, changes, lambda: compose(root,'build','web'))
        launch(root, wanted)
    else:
        apply(root, changes)
        print('APPLY OK | Chưa chạy lại web.')


if __name__ == '__main__':
    try:
        main()
    except (OSError, ValueError, KeyError, subprocess.CalledProcessError) as e:
        print('DỪNG |',str(e) if isinstance(e, (OSError, ValueError)) else 'Kiểm tra Docker Compose và nhật ký build.',file=sys.stderr)
        sys.exit(1)

