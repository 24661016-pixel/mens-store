#!/usr/bin/env bash
# MENS STORE: verify/activate existing V3 + V5 + V7 size-aware stock logic.
# Read-only by default. --apply writes source and rebuilds ONLY after a verified DB backup.
set -Eeuo pipefail

MODE="${1:---check}"
APP="${2:-/workspaces/mens-store/mens-store}"
case "$MODE" in --check|--apply) ;; *) echo 'Cach dung: bash kich-hoat-dong-bo-kho.sh --check|--apply [app_path]' >&2; exit 2;; esac
if [[ ! -f "$APP/pom.xml" || ! -f "$APP/compose.yaml" ]]; then
  echo "LOI: Khong tim thay du an Maven/Compose tai: $APP" >&2; exit 2
fi
APP="$(cd "$APP" && pwd)"
ROOT="$(git -C "$APP" rev-parse --show-toplevel 2>/dev/null || true)"
if [[ -z "$ROOT" ]]; then echo 'LOI: Thu muc ung dung chua thuoc Git repository.' >&2; exit 2; fi
cd "$APP"
echo "UNG DUNG: $APP"

audit_code() {
  local java='src/main/java/com/example/mens_store'
  local bad=0
  local file
  for file in \
    "$java/service/MensSizeInventory.java" \
    "$java/service/MensStockIntakeGuard.java" \
    "$java/repository/OrderRepository.java" \
    "$java/repository/ShopRepository.java" \
    "$java/service/OrderService.java" \
    'src/main/resources/templates/admin/stock-intake.html'; do
    if [[ ! -f "$file" ]]; then echo "THIEU: $file"; bad=1; fi
  done
  if (( bad )); then
    echo 'Can co V3 va V5 truoc khi kich hoat V7. KHONG tu chay migration SQL.' >&2
    return 1
  fi
  grep -Fq 'sizeInventory.reserveForLine' "$java/repository/OrderRepository.java" || { echo 'THIEU: tru size luc tao don'; return 1; }
  grep -Fq 'sizeInventory.restoreForCanceledOrder' "$java/repository/OrderRepository.java" || { echo 'THIEU: hoan size khi huy'; return 1; }
  grep -Fq 'orders.decrementStock(' "$java/service/OrderService.java" || { echo 'THIEU: tru tong luc dat hang'; return 1; }
  grep -Fq '@Transactional' "$java/service/OrderService.java" || { echo 'THIEU: giao dich khi dat hang'; return 1; }
  grep -Fq 'UPDATE san_pham SET so_luong_ton=?' "$java/service/MensSizeInventory.java" || { echo 'THIEU: cap nhat tong theo size khi nhap kho'; return 1; }
  grep -Fq 'UPDATE mens_size_stock SET quantity=quantity-?' "$java/service/MensSizeInventory.java" || { echo 'THIEU: tru ton size khi dat hang'; return 1; }
  grep -Fq 'UPDATE mens_size_stock SET quantity=quantity+?' "$java/service/MensSizeInventory.java" || { echo 'THIEU: hoan ton size khi huy'; return 1; }
  grep -Fq 'snapshot_total' "$java/service/MensStockIntakeGuard.java" || { echo 'THIEU: bao ve snapshot'; return 1; }
  grep -Fq 'managedSizes' "$java/repository/ShopRepository.java" || { echo 'THIEU: khoa sua tong kho thu cong trong Admin'; return 1; }
  echo 'MA NGUON V3/V5: co logic nhap size -> tong va dat/huy don -> tru/hoan size.'
}

audit_db() {
  echo 'KIEM TRA MYSQL (chi doc):'
  if ! docker compose ps --services --status running | grep -Fxq db; then
    echo 'MYSQL CHUA CHAY. Khong co bang chung tong/size khop thuc te.' >&2; return 1
  fi
  local tables
  tables="$(docker compose exec -T db sh -c 'exec mysql -u"$MYSQL_USER" -p"$MYSQL_PASSWORD" "$MYSQL_DATABASE" -N -B -e "SHOW TABLES"' 2>/dev/null)" || {
    echo 'KHONG KET NOI DUOC MYSQL. Dung va kiem tra Docker/credentials.' >&2; return 1;
  }
  for table in mens_size_stock mens_size_reservation mens_size_stock_audit; do
    if ! printf '%s\n' "$tables" | grep -Fxq "$table"; then
      echo "THIEU BANG: $table. Can khoi phuc hoac cai V3 sau khi backup." >&2; return 1;
    fi
  done
  local diff
  diff="$(docker compose exec -T db sh -c 'exec mysql -u"$MYSQL_USER" -p"$MYSQL_PASSWORD" "$MYSQL_DATABASE" --batch --skip-column-names -e "SELECT p.san_pham_id,p.so_luong_ton,COALESCE(SUM(s.quantity),0) FROM san_pham p JOIN mens_size_stock s ON s.san_pham_id=p.san_pham_id GROUP BY p.san_pham_id,p.so_luong_ton HAVING p.so_luong_ton<>SUM(s.quantity) ORDER BY p.san_pham_id LIMIT 25"' )" || { echo 'KHONG DOC DUOC MYSQL, KHONG DUOC TU SUA DU LIEU.' >&2; return 1; }
  if [[ -n "$diff" ]]; then
    echo 'CANH BAO: tong ton va tong size dang LECH (ma_san_pham, tong, tong_size):'
    printf '%s\n' "$diff"
    echo 'Can kiem ke va doi chieu don hang; KHONG tu cap nhat tong.' >&2
    return 1
  fi
  echo 'MYSQL: khong thay sai lech o cac san pham DA PHAN BO size.'
  echo 'Luu y: san pham CHUA PHAN BO size khong duoc phep tu chia theo tong.'
}

audit_code || exit 3
if [[ "$MODE" == '--check' ]]; then
  if grep -Fq 'MSIV7_AUTO_AGGREGATE' src/main/resources/templates/admin/stock-intake.html && \
     [[ -f src/main/resources/static/assets/js/stock-intake-v7.js ]]; then
    echo 'GIAO DIEN V7: da co che do nhap them size + tu tinh tong.'
  else
    echo 'GIAO DIEN V7: CHUA XAC NHAN; can cai V7 trong Codespace.'
  fi
  audit_db || echo 'CAN KIEM TRA MYSQL/DOCKER truoc khi trien khai.'
  exit 0
fi

# --apply: only turn on the already-reviewed V7 package; no automatic migration.
audit_db || { echo 'TU CHOI: MySQL chua an toan, chua ap dung gi.' >&2; exit 4; }
echo 'Tai goi V7 tu chinh repo...'
git -C "$ROOT" fetch --quiet origin main
TMP="$(mktemp -d)"
trap 'rm -rf "$TMP"' EXIT
if ! git -C "$ROOT" show 'FETCH_HEAD:tu-dong-cong-ton-kho-size-v7/mens-stock-auto-sum-v7.zip' > "$TMP/v7.zip"; then
  echo 'LOI: khong tim thay ban V7 tren GitHub.' >&2; exit 4
fi
unzip -tq "$TMP/v7.zip" >/dev/null
mkdir -p "$TMP/v7"
unzip -oq "$TMP/v7.zip" -d "$TMP/v7"
python3 "$TMP/v7/install.py" "$APP" --check
mkdir -p "$APP/backups"
B="$APP/backups/before-auto-size-$(date +%Y%m%d-%H%M%S).sql"
echo "SAO LUU MYSQL: $B"
if ! docker compose exec -T db sh -c 'exec mysqldump -u"$MYSQL_USER" -p"$MYSQL_PASSWORD" --no-tablespaces --single-transaction "$MYSQL_DATABASE"' > "$B.tmp"; then
  rm -f "$B.tmp"; echo 'SAO LUU THAT BAI: khong sua source.' >&2; exit 5
fi
if [[ ! -s "$B.tmp" ]]; then
  rm -f "$B.tmp"; echo 'FILE BACKUP RONG: khong sua source.' >&2; exit 5
fi
mv "$B.tmp" "$B"
python3 "$TMP/v7/install.py" "$APP" --apply
if [[ -x ./mvnw ]]; then ./mvnw -DskipTests compile; else mvn -DskipTests compile; fi
# Build separately: on failure keep DB/containers untouched, don't destroy volumes.
docker compose build web
docker compose up -d --no-build web
echo 'DA CAI VA KHOI DONG WEB. KIEM TRA KET QUA:'
docker compose ps
curl -I --max-time 8 http://localhost:8080 || true
audit_db || echo 'CAN DOI CHIEU MYSQL SAU DEPLOY'
echo 'TRANG ADMIN: /quan-tri/nhap-kho. Ghi lai duong dan BACKUP neu can hoan tac.'