#!/usr/bin/env python3
"""Safe V9 patch: QR images become locally generated inline SVG data URIs.

Usage: python3 install.py /workspaces/mens-store/mens-store --check|--apply
Leaves payment status, order, MySQL, .env, admin permissions and shipping unchanged.
"""
from __future__ import annotations
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import sys
import tempfile
from datetime import datetime, timezone

VERSION = "MENS_VIETQR_LOCAL_V9"
BANK = Path("src/main/java/com/example/mens_store/service/BankTransferService.java")
RENDERER = Path("src/main/java/com/example/mens_store/service/VietQrLocalRenderer.java")
POM = Path("pom.xml")
SOURCE = Path(__file__).resolve().parent / RENDERER
DEPENDENCY = """    <!-- MENS_VIETQR_LOCAL_V9: generate scannable QR without external image services -->
    <dependency>
      <groupId>com.google.zxing</groupId>
      <artifactId>core</artifactId>
      <version>3.5.3</version>
    </dependency>
"""
REPLACEMENT = "return VietQrLocalRenderer.createDataUri(bankCode, bankAccount, amount, orderCode); // MENS_VIETQR_LOCAL_V9"


def plan(root: Path):
    if not (root / POM).is_file() or not (root / BANK).is_file():
        raise ValueError("Không tìm thấy mã nguồn Maven hoặc BankTransferService trong dự án.")
    if not SOURCE.is_file():
        raise ValueError("Bản vá thiếu mã nguồn tạo QR cục bộ.")
    java = (root / BANK).read_text(encoding="utf-8")
    pom = (root / POM).read_text(encoding="utf-8")
    if "createQrUrl(long amount, String orderCode)" not in java or any(
        s not in java for s in ("bankCode", "bankAccount", "isConfigured()", "getBankAccountName()")
    ):
        raise ValueError("Phiên bản BankTransferService khác; không ghi đè mã thanh toán đã tùy chỉnh.")
    if "MENS_VIETQR_LOCAL_V9" in java:
        if REPLACEMENT not in java or not (root / RENDERER).is_file():
            raise ValueError("Đã có marker V9 nhưng thiếu file hỗ trợ; dừng an toàn.")
        if (root / RENDERER).read_bytes() != SOURCE.read_bytes():
            raise ValueError("Mã tạo QR V9 đã được thay đổi; từ chối ghi đè.")
        if not re.search(r"<groupId>com\.google\.zxing</groupId>\s*<artifactId>core</artifactId>", pom):
            raise ValueError("Thiếu thư viện ZXing trong pom.xml.")
        return {}
    # Strictly match the known VietQR Quick Link creation, leaving the business validation intact.
    pat = re.compile(
        r'return\s+UriComponentsBuilder\.fromUriString\("https://img\.vietqr\.io/image/"[\s\S]*?\.build\(\)\.encode\(\)\.toUriString\(\);'
    )
    matches = list(pat.finditer(java))
    if len(matches) != 1 or "compact2.svg" not in matches[0].group(0) or "accountName" not in matches[0].group(0):
        raise ValueError("Không xác định duy nhất được đường dẫn QR cũ; không sửa bừa phiên bản khác.")
    updated = java[:matches[0].start()] + REPLACEMENT + java[matches[0].end():]
    pending = {str(BANK): updated.encode("utf-8")}
    if re.search(r"<groupId>com\.google\.zxing</groupId>\s*<artifactId>core</artifactId>", pom):
        pass  # Existing compatible dependency already managed by this project.
    elif pom.count("</dependencies>") == 1:
        pending[str(POM)] = pom.replace("</dependencies>", DEPENDENCY + "  </dependencies>", 1).encode("utf-8")
    else:
        raise ValueError("Không xác nhận được vị trí dependencies trong pom.xml.")
    dest = root / RENDERER
    if dest.is_file():
        if dest.read_bytes() != SOURCE.read_bytes():
            raise ValueError("Tên file VietQrLocalRenderer đã được sử dụng với nội dung khác.")
    elif dest.exists():
        raise ValueError("Đường dẫn VietQrLocalRenderer không phải tệp.")
    else:
        pending[str(RENDERER)] = SOURCE.read_bytes()
    return pending


def write(root: Path, pending):
    if not pending:
        print("ALREADY APPLIED - VietQR V9 đã có đủ mã và thư viện.")
        return
    backup = Path.home() / ("mens-vietqr-v9-backup-" + datetime.now(timezone.utc).strftime("%Y%m%d-%H%M%S-%f"))
    backup.mkdir(mode=0o700)
    modified, created, digests, done = [], [], {}, []
    try:
        for name in pending:
            old = root / name
            if old.is_file():
                target = backup / name
                target.parent.mkdir(parents=True, exist_ok=True)
                shutil.copy2(old, target)
                modified.append(name)
            else:
                created.append(name)
        for name, contents in pending.items():
            target = root / name
            target.parent.mkdir(parents=True, exist_ok=True)
            with tempfile.NamedTemporaryFile(prefix=".vietqr-v9-", dir=target.parent, delete=False) as f:
                f.write(contents)
                tmp = Path(f.name)
            os.chmod(tmp, target.stat().st_mode & 0o777 if target.exists() else 0o644)
            os.replace(tmp, target)
            done.append(name)
            digests[name] = hashlib.sha256(contents).hexdigest()
        (backup / "manifest.json").write_text(json.dumps({
            "project": str(root), "version": VERSION, "modified": modified,
            "created": created, "hashes": digests,
        }, ensure_ascii=False, indent=2), encoding="utf-8")
    except Exception:
        for name in reversed(done):
            old = backup / name
            target = root / name
            if old.is_file(): shutil.copy2(old, target)
            else: target.unlink(missing_ok=True)
        raise
    print("APPLY OK - sao lưu tại:", backup)
    print("Chưa thay đổi MySQL, .env hoặc dữ liệu đơn hàng. Cần build lại web sau khi Maven thành công.")


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("project", type=Path)
    group = parser.add_mutually_exclusive_group(required=True)
    group.add_argument("--check", action="store_true")
    group.add_argument("--apply", action="store_true")
    args = parser.parse_args()
    root = args.project.resolve()
    pending = plan(root)
    print(VERSION, "| project:", root)
    print("Các tệp cần cập nhật:", *pending.keys(), sep="\n - ")
    if args.check:
        print("CHECK OK - không sửa file hoặc database.")
    else:
        write(root, pending)


if __name__ == "__main__":
    try: main()
    except (ValueError, OSError) as ex:
        print("DUNG AN TOAN:", ex, file=sys.stderr)
        sys.exit(1)
