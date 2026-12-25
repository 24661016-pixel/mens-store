"""Assemble V14 separately, preserving custom pages and private configuration."""
from pathlib import Path
import re, sys, shutil, hashlib

here=Path(__file__).resolve().parent
src=Path(sys.argv[1]).resolve()
root=Path(sys.argv[2]).resolve()
if root.exists() or not (src/'pom.xml').is_file() or root.is_relative_to(src):sys.exit('Use a new destination outside the application.')
root.mkdir(mode=0o700)
for key in ['src','sql','.mvn','pom.xml','Dockerfile','compose.yaml','.gitignore','.dockerignore','mvnw','mvnw.cmd']:
    p=src/key
    if p.is_symlink() or any(x.is_symlink() for x in p.rglob('*')):sys.exit('Symlink: '+key)
    if p.is_dir():shutil.copytree(p,root/key)
    elif p.is_file():shutil.copy2(p,root/key)
J='src/main/java/com/example/mens_store/'
T='src/main/resources/templates/'
known={J+'controller/ShopController.java':'ec6ea005',J+'controller/AiController.java':'1f6da988',
       J+'controller/ContactController.java':'46d8e696',J+'repository/OrderRepository.java':'587e4864',
       T+'products.html':'7448c89c',T+'admin/ai.html':'78773b06'}
for p in (here/'src').rglob('*'):
    if not p.is_file():continue
    path=p.relative_to(here)
    out=root/path
    if out.exists() and not (out.read_bytes()==p.read_bytes() or
      hashlib.md5(out.read_bytes()).hexdigest().startswith(known.get(str(path),'?'))):
        sys.exit('Existing customization: '+str(path))
    out.parent.mkdir(exist_ok=True,parents=True)
    shutil.copyfile(p,out)
for name in ['mens-store.postman_collection.json','DEMO.md']:
    if (here/name).is_file():shutil.copy2(here/name,root/name)

def once(text,old,new):
    if text.count(old)!=1:raise ValueError('Expected one occurrence: '+old)
    return text.replace(old,new)

home=root/T/'home.mens.html'
f=root/T/'fragments.html'
h=home.read_text()
s=f.read_text()
s=once(s,'</head>','    <link rel="stylesheet" th:href="@{/assets/css/storefront14.css}">\n</head>')
a=h.index('<nav class="navbar ')
b=h.index('</nav>',a)+6
nav=h[a:b]
h=h[:a]+'<header th:replace="~{fragments :: homeHeader}"></header>'+h[b:]
a=nav.index('<ul class="navbar-nav')
b=nav.index('</ul>',a)+5
menu=nav[a:b].replace('<ul ','<ul th:fragment="homeMenu" ',1)
menu=menu.replace('href="#product-list"','th:href="@{/san-pham}"',1)
menu=menu.replace('</ul>','''    <li class="nav-item"><a class="nav-link" th:href="@{/lien-he}">Liên hệ</a></li>
            </ul>''')
nav=(nav[:a]+'<ul th:replace="~{fragments :: homeMenu}"></ul>'+nav[b:]).replace('<nav ','<nav th:fragment="homeHeader" ',1)
a=h.index('<footer class="footer"')
b=h.index('</footer>',a)+9
footer=h[a:b].replace('<footer ','<footer th:fragment="homeFooter" ',1)
h=h[:a]+'<footer th:replace="~{fragments :: homeFooter}"></footer>'+h[b:]
common='''<a th:fragment="support" th:href="@{/lien-he}">Liên hệ cửa hàng</a>'''
support='<a th:replace="~{fragments :: support}"></a>'
footer=once(footer,'<div class="footer-bottom">','<div class="footer-bottom">'+support)
s=once(s,'<div class="container footer-bottom">','<div class="container footer-bottom">'+support)
s=once(s,'</nav>','    <a th:href="@{/lien-he}">Liên hệ</a>\n        </nav>')
s=once(s,'</body>','\n'.join([common,nav,menu,footer,'</body>']))
home.write_text(h)
f.write_text(s)
p=root/T/'detail.html'
p.write_text(once(p.read_text(),'<footer th:replace=', '''<section class="container ms-related" th:if="${related != null and !related.isEmpty()}">
    <h2>Sản phẩm liên quan</h2>
    <div class="product-grid">
        <th:block th:each="suggestion : ${related}">
            <article th:replace="~{fragments :: card(${suggestion})}"></article>
        </th:block>
    </div>
</section>
<footer th:replace='''))
p=root/T/'customer/profile.html'
s=p.read_text()
s=once(s,'<a class="btn btn-outline block" th:href="@{/tai-khoan/anh-dai-dien}"','''<div class="ms-profile-actions">
      <a class="btn btn-dark" th:href="@{/tai-khoan/chinh-sua}">Chỉnh sửa hồ sơ</a>
      <a class="btn btn-outline" th:href="@{/tai-khoan/doi-mat-khau}">Đổi mật khẩu</a>
    </div>
    <a class="btn btn-outline block" th:href="@{/tai-khoan/anh-dai-dien}"''')
p.write_text(s)
for name in ['profile','login']:
    p=root/T/('customer/'+name+'.html')
    s=p.read_text()
    if 'fragments :: alerts' not in s and 'th:text="${message}"' not in s:
        s=once(s,'</header>','</header>\n<div class="container" th:if="${message}"><p class="alert good" role="status" th:text="${message}"></p></div>')
    p.write_text(s)

p=root/J/'service/AiAnalysisService.java'
s=p.read_text()
s=once(s,'    private final AiClient ai;', '''    private final StoreIntelligence analysis;
    private final AiClient ai;''')
s=once(s,'public AiAnalysisService(AiClient ai,','public AiAnalysisService(StoreIntelligence analysis, AiClient ai,')
s=once(s,'this.ai = ai;', 'this.analysis = analysis;\n        this.ai = ai;')
a=s.index('        data.put("quy_uoc"')
b=s.index('        data.put("dang_kinh_doanh"',a)
s=s[:a]+'''        data.put("quy_uoc", "Doanh thu thuần bằng tổng tiền các đơn HOAN_TAT đã DA_THANH_TOAN theo ngày đặt trừ tiền hoàn theo ngày hoàn. Ngày không có dữ liệu tính bằng 0. Khoảng thời gian 60 ngày, gồm hôm nay.");
        data.put("doanh_thu_theo_ngay", analysis.dailyTotals(today));
        data.put("so_luong_ban_truoc_tra_hang", jdbc.queryForList("""
            SELECT d.ten_danh_muc AS danh_muc, SUM(ct.so_luong) AS so_luong
            FROM chi_tiet_don_hang ct JOIN don_hang dh ON dh.don_hang_id=ct.don_hang_id
            JOIN san_pham p ON p.san_pham_id=ct.san_pham_id JOIN danh_muc d ON d.danh_muc_id=p.danh_muc_id
            WHERE dh.trang_thai='HOAN_TAT' AND dh.trang_thai_thanh_toan='DA_THANH_TOAN'
              AND dh.thoi_gian_dat>=? AND dh.thoi_gian_dat<?
            GROUP BY d.danh_muc_id,d.ten_danh_muc ORDER BY so_luong DESC LIMIT 30
            """,first.atStartOfDay(),today.plusDays(1).atStartOfDay()));
'''+s[b:]
s=once(s,'    private void saveReport(', '''    public void saveLocalReport(String report) { saveReport("K-Means", report); }

    private void saveReport(''')
p.write_text(s.replace('doanh thu đơn hoàn tất','doanh thu thuần'))

p=root/J/'exception/ItemApiErrors.java'
p.write_text(once(p.read_text(),'@RestControllerAdvice','@org.springframework.core.annotation.Order(0)\n@RestControllerAdvice'))
p=root/'sql/mens_store.sql'
s=p.read_text()
a=s.index('INSERT IGNORE INTO danh_muc')
b=s.index('CREATE OR REPLACE VIEW',a)
sample='\n'.join(x for x in s[a:b].splitlines() if not x.startswith('--')).replace('INSERT IGNORE INTO','INSERT INTO').strip()
assert sample.count("('SP0")==20 and sample.count('INSERT INTO')==2
(root/'src/main/resources/data.sql').write_text(sample+'\n')
size=(root/'sql/upgrade_size_inventory.sql').read_text()
ddl=re.findall(r'CREATE TABLE IF NOT EXISTS mens_size_\w+\s*\([^;]+;',size,re.I)
assert len(ddl)>=3
p.write_text(s[:a]+'-- CatalogSeed loads data.sql for a new empty shop.\n'+'\n'.join(ddl)+'\n\n'+s[b:])
p=root/'src/main/resources/application.properties'
p.write_text(p.read_text().rstrip()+'\n# Only CatalogSeed runs data.sql, once on a fresh store.\nspring.sql.init.mode=never\n')
for key in ['.gitignore','.dockerignore']:
    p=root/key
    p.write_text(p.read_text().rstrip()+'\n.env*\n!.env.example\nbackups/\n*.bak\n*.pem\n*.key\n')
print('Prepared',root)
