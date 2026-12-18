#!/usr/bin/env bash
set -euo pipefail
PROJECT="${1:-/workspaces/mens-store/mens-store}"
cd /workspaces/mens-store
git fetch origin main
DEST=/tmp/mens-stock-v6
mkdir -p "$DEST/src/main/java/com/example/mens_store/controller" "$DEST/src/main/resources/static/assets/css" "$DEST/sql"
PREFIX=nang-cap-kho-chi-tiet-v6
git show "FETCH_HEAD:$PREFIX/install.py.gz" | gzip -dc > "$DEST/install.py"
git show "FETCH_HEAD:$PREFIX/rollback.py.gz" | gzip -dc > "$DEST/rollback.py"
git show "FETCH_HEAD:$PREFIX/verify_codespace.py.gz" | gzip -dc > "$DEST/verify_codespace.py"
git show "FETCH_HEAD:$PREFIX/MensStockCsvController.java.gz" | gzip -dc > "$DEST/src/main/java/com/example/mens_store/controller/MensStockCsvController.java"
git show "FETCH_HEAD:$PREFIX/stock-visibility-v6.css.gz" | gzip -dc > "$DEST/src/main/resources/static/assets/css/stock-visibility-v6.css"
git show "FETCH_HEAD:$PREFIX/kiem-tra-kho-theo-size.sql" > "$DEST/sql/kiem-tra-kho-theo-size.sql"
python3 "$DEST/verify_codespace.py" "$PROJECT"
python3 "$DEST/install.py" "$PROJECT" --check
echo 'PRECHECK COMPLETED. CHUA SUA TEP HAY MYSQL.'
echo 'Neu CHECK OK va MySQL da sao luu: python3 /tmp/mens-stock-v6/install.py /workspaces/mens-store/mens-store --apply'