"""Stage only program files. Never copy any local credentials or backup archives."""
import os, re, sys, shutil
from pathlib import Path
src, dest=map(lambda s:Path(s).resolve(),sys.argv[1:])
if dest.exists() or not (src/'target/mens-store.jar').is_file():sys.exit('Check the application and use a new staging directory.')
dest.mkdir()
for p in sorted(src.rglob('*')):
    if not p.is_file() or p.is_symlink(): continue
    key=p.relative_to(src)
    suffix=p.suffix
    if key.parts[0]=='src':
        if suffix not in {'.java','.properties','.html','.css','.js','.svg','.woff','.woff2','.tsv','.sql','.xlsx'} and p.name not in ("LICENSE","Chart-LICENSE.md","Jakarta-LICENSE.txt"): continue
        if suffix=='.properties' and p.name!='application.properties': continue
        if suffix=='.sql' and p.name!='data.sql':continue
        if suffix=='.xlsx' and key.parts[3]!='reports':continue
    elif str(key) not in ['pom.xml','Dockerfile','compose.yaml','.dockerignore','.gitignore','mvnw','mvnw.cmd','.mvn/wrapper/maven-wrapper.properties','sql/mens_store.sql','sql/upgrade_size_inventory.sql','DEMO.md','mens-store.postman_collection.json']:continue
    out=dest/key
    out.parent.mkdir(parents=True,exist_ok=True)
    shutil.copy2(p,out)
# Never copy the actual .env. Create a blank, independent example.
(dest/'.env.example').write_text("""MYSQL_ROOT_PASSWORD=
MYSQL_PASSWORD=
APP_ADMIN_USERNAME=admin
APP_ADMIN_PASSWORD=
APP_PUBLIC_BASE_URL=http://localhost:8080
PAYMENT_BANK_CODE=970436
PAYMENT_BANK_NAME=Vietcombank
PAYMENT_BANK_ACCOUNT=
PAYMENT_BANK_ACCOUNT_NAME=
MAIL_HOST=
MAIL_PORT=587
MAIL_USERNAME=
MAIL_PASSWORD=
MAIL_FROM=
MAIL_SMTP_AUTH=true
MAIL_STARTTLS=true
AI_ENABLED=false
AI_MODEL=
AI_BASE_URL=
AI_API_KEY=
AI_REPORT_CRON=-
""")
(dest/'README.md').write_text('''# MENS STORE · Bản cuối kỳ

## Chạy bản mới

1. Trong thư mục có pom.xml, sao chép .env.example thành .env nếu chưa có cấu hình riêng.
2. Đặt ba mật khẩu riêng cho MYSQL_ROOT_PASSWORD, MYSQL_PASSWORD và APP_ADMIN_PASSWORD. Giữ nguyên thông tin kết nối khi dùng lại MySQL cũ. Không đưa .env vào Git.
3. Chạy **docker compose up -d --build** và chờ web khởi động. Dùng cổng 8080, mở /dang-nhap để quản trị và /tai-khoan/dang-nhap cho khách hàng.
4. Tạo báo cáo tại /quan-tri/ai. K-means chạy cục bộ ngay cả khi AI_ENABLED=false. Biến này chỉ bật dịch vụ trực tuyến khi đã cấu hình nhà cung cấp. COD sẵn dùng. Chuyển khoản và đặt lại mật khẩu qua email cần cấu hình riêng.
5. Chạy **mvn test** với Java 21. Xem [hướng dẫn demo](DEMO.md) và [bộ Postman](mens-store.postman_collection.json).
''')
# Flag embedded values without printing any part of the secret.
secrets=[]
for p in dest.rglob('*'):
    if not p.is_file() or p.suffix in ('.xlsx','.woff','.woff2'):continue
    data=p.read_text(errors='replace')
    for line in data.splitlines():
        if re.search(r'(?i)(?:@(?:gmail\.com|kthcm\.edu\.vn)|PRIVATE KEY-----|gh[pso]_[\w-]{18}|sk-[\w-]{24}|AKIA[A-Z0-9]{16})',line):
            secrets.append(str(p.relative_to(dest)))
        if p.name in ('compose.yaml','application.properties') and re.search(r'(?i)(password|bank.account|api.key|mail.username)\s*[:=]\s*(?:["\x27])?[a-z0-9]',line):
            secrets.append(str(p.relative_to(dest)))
print('Program files',sum(p.is_file() for p in dest.rglob('*')))
print('Review flags:', sorted(set(secrets)))
if secrets:sys.exit('Review flagged files before commit.')
