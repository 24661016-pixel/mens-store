# MENS STORE - Avatar trong nut Tai khoan khi dang nhap

Ban va giao dien cho Spring Boot MENS STORE. Khach dang nhap se thay avatar da tai tai /tai-khoan/anh-dai-dien trong nut Tai khoan (ca trang chu va header tren cac trang con). Neu chua co anh, hien bieu tuong mac dinh. Khi chua dang nhap, nut mo modal dang nhap khong doi. Nut khi dang nhap van mo /tai-khoan.

Chi cap nhat src/main/resources/templates/home.mens.html, src/main/resources/templates/fragments.html, src/main/resources/static/assets/css/style.css. Khong sua DB, backend, don hang, dang nhap, admin hoac upload avatar. Su dung anh tu endpoint da co /tai-khoan/anh-dai-dien.png, chi danh cho nguoi dung da dang nhap. Chinh anh tai /tai-khoan/anh-dai-dien.

## Cai trong Codespaces (DAN VAO TERMINAL, KHONG DAN VAO FILE JAVA)

```bash
cd /workspaces/mens-store
git fetch origin main
git show FETCH_HEAD:cap-nhat-avatar-header/apply.py.gz > /tmp/mens-avatar-header.py.gz
gzip -dc /tmp/mens-avatar-header.py.gz > /tmp/mens-avatar-header.py
python3 /tmp/mens-avatar-header.py /workspaces/mens-store/mens-store --check
# Neu CHECK OK:
python3 /tmp/mens-avatar-header.py /workspaces/mens-store/mens-store --apply
cd /workspaces/mens-store/mens-store
docker compose up -d --build web
```

Sau khi build, dang nhap vao tai khoan khach va tai lai trang (Ctrl+F5). Neu chua co anh, vao /tai-khoan/anh-dai-dien upload JPEG/PNG (toi da 1MB).

Script --check khong sua file. --apply sao luu file cu vao HOME, khong ghi lai neu da ap dung. Da kiem tra voi ma nguon goc MENS STORE 2.1.1, HTML parser, Python syntax, idempotency, va tinh huong avatar controller thieu. Chua the kiem chung truc tiep tren Codespace dang chay; neu file giao dien da duoc tuy bien, script se tu choi khi khong khop, khong ghi de.
