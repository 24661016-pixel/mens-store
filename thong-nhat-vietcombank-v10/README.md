# MENS STORE: Vietcombank-only receiving bank (V10)

This update sets Vietcombank (VCB, VietQR/NAPAS BIN **970436**) as the **only supported transfer destination** for MENS STORE. All bank-transfer instructions and receipt headings use Vietcombank; COD and manual payment reconciliation are unchanged.

**IMPORTANT: The actual Vietcombank receiving account number and account-holder name are not known. Do NOT reuse a Sacombank account number or the old unverified fallback.** This patch does not create any real QR for receiving funds until the merchant enters and confirms their actual Vietcombank details in the Codespaces `.env` file.

## Changed by install.py

- `BankTransferService.java`: only `bankCode=970436` and `bankName=Vietcombank` may be used to issue QR transfer instructions. The old unverified fallback account number is removed.
- `application.properties`, `compose.yaml`: no account, bank code, or bank name is silently filled in at runtime; all four values must be explicitly configured in `.env`. This prevents an account from a previous bank from being paired with Vietcombank accidentally.
- `.env.example`: bank code and bank name show the new Vietcombank policy; the account number and account holder remain blank.
- `checkout.html`, `success.html`: show Vietcombank in the transfer choice and transfer instructions while retaining existing `transferConfigured` gates.
- `configure_vietcombank.py`: prompts for a verified Vietcombank account and owner, backs up `.env` with restricted permissions, atomically replaces only the four payment settings and keeps unrelated database/admin/SMTP secrets.

All other order and inventory logic remains unchanged. This patch does not backfill any earlier order, create a transfer, mark orders paid, edit MySQL, or touch Docker volumes.

## Install in the actual Codespace

```bash
cd /workspaces/mens-store
git fetch origin main
git show FETCH_HEAD:thong-nhat-vietcombank-v10/vcb-v10.zip > /tmp/mens-vcb-v10.zip
mkdir -p /tmp/mens-vcb-v10
unzip -oq /tmp/mens-vcb-v10.zip -d /tmp/mens-vcb-v10
APP=/workspaces/mens-store/mens-store
python3 /tmp/mens-vcb-v10/install.py "$APP" --check
```

Only if you see `CHECK OK`, run the source patch:

```bash
python3 /tmp/mens-vcb-v10/install.py "$APP" --apply
```

You **must** configure your actual Vietcombank receiving account in the Codespace (not in ChatGPT, and never in a git commit). Review unresolved Sacombank payment requests before changing recipient details for previously pending orders:

```bash
python3 /tmp/mens-vcb-v10/configure_vietcombank.py "$APP" --configure
python3 /tmp/mens-vcb-v10/configure_vietcombank.py "$APP" --check
```

During `--configure`, enter the account number and account holder exactly as confirmed in Vietcombank. It will always enforce code 970436 and name Vietcombank. No bank password or OTP is required. The script asks for an explicit `DONG Y` confirmation before updating `.env`; it will NOT preserve old Sacombank fields.

After `.env` is confirmed, check database/Compose, make a database backup if existing transactions might be affected, then compile and deploy. **Do not deploy while Docker reports `RWLayer` or `lease not found`:**

```bash
cd "$APP"
docker compose ps -a
mvn -DskipTests compile
# ONLY if BUILD SUCCESS, database healthy and Docker storage errors resolved:
docker compose up -d --build web
```

## Verify safely

1. Checkout with COD must still work.
2. Choose bank transfer: it must say **Vietcombank**. If bank info is still missing, the option must remain disabled rather than showing another bank.
3. Open the receipt for a non-paid, non-canceled test order (without transferring money). QR instructions must use BIN `970436`, your verified Vietcombank account, the server-side order total, and the order code.
4. Scan using a banking app **without submitting a real transfer** and compare the bank, beneficiary name, account number, amount and order code.
5. Only Admin may reconcile payment after seeing funds in the bank statement; scanning or opening QR never marks a payment complete.

If QR imagery is still broken in a deployment that has not installed the local QR renderer, inspect the V9 update in `sua-qr-chuyen-khoan-v9`. V10 changes the bank policy; it does not pretend to repair an independently broken QR renderer.

**Warning about old orders:** receipt pages may dynamically read today's recipient settings. Before changing `.env`, review all old pending Sacombank transfers to avoid asking customers to pay twice. Reconcile already-paid orders against the original destination. Do not rewrite order or bank history automatically.

**Rollback:** `install.py --apply` prints a restricted source-backup directory under `$HOME/mens-vcb-v10-backup-*`. `.env` changes separately create `.env.before-vcb-*`. Keep those copies private.

## Test scope

Tests include Python preflight, installation/idempotence, configuration changes, preservation of unrelated .env values, and Java 21 compilation with Spring stubs showing VCB accepted and Sacombank rejected. Install was also exercised on an MENS STORE reference copy with previous V8/V9 patches. Neither the live Codespace nor its MySQL can be accessed through the GitHub repository connector.
