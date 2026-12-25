#!/usr/bin/env python3
"""Upgrade an extracted mens-store workspace. No env, customer data or payments in this package."""
from pathlib import Path
import argparse, gzip, html, json, os, re, shutil, subprocess, tempfile, time, urllib.request, zipfile

HERE=Path(__file__).resolve().parent
JAVA="src/main/java/com/example/mens_store/"
RES="src/main/resources/"
T=RES+"templates/"
A=RES+"static/assets/studio/"
V="MS_STUDIO_V13"
def once(s,a,b):
    if s.count(a)!=1:
        raise ValueError("Không tìm thấy đúng một vị trí cần sửa cho "+a[:70])
    return s.replace(a,b,1)

def patch_java(path,s):
    security=path.endswith("/SecurityConfig.java")
    # V13.1 keeps the original four-parameter login API, including in email-based installations.
    if security and 'MS_LOGIN_V13_1' not in s:
        if V in s:
            s=once(s,'UserDetailsService userDetailsService(\n            com.example.mens_store.repository.StaffRepository staff,',
                   'UserDetailsService userDetailsService(')
            s=once(s,'new CustomerPrincipal(member, staff.existsById(member.id()))',
                   'new CustomerPrincipal(member, hasStaffGrant.test(member.id()))')
        s=once(s,'public class SecurityConfig {','''public class SecurityConfig {
    // MS_LOGIN_V13_1
    private final java.util.function.LongPredicate hasStaffGrant;

    // Direct construction keeps ordinary customer sessions unprivileged.
    public SecurityConfig() { this.hasStaffGrant = id -> false; }

    @org.springframework.beans.factory.annotation.Autowired
    public SecurityConfig(com.example.mens_store.repository.StaffRepository staff) {
        this.hasStaffGrant = staff::existsById;
    }
''')
    if V in s:
        return s
    if path.endswith("/CustomerPrincipal.java"):
        s=once(s,"public CustomerPrincipal(CustomerAccount account) {","""public CustomerPrincipal(CustomerAccount account) { this(account,false); }

    public CustomerPrincipal(CustomerAccount account, boolean staff) {""")
        s=once(s,'AuthorityUtils.createAuthorityList("ROLE_CUSTOMER")','''AuthorityUtils.createAuthorityList(staff
                ? new String[]{"ROLE_CUSTOMER","ROLE_USER","ROLE_ADMIN"}
                : new String[]{"ROLE_CUSTOMER","ROLE_USER"})''')
    if security:
        s=once(s,'.map(CustomerPrincipal::new)', '.map(member -> new CustomerPrincipal(member, hasStaffGrant.test(member.id())))')
        s=once(s,'authorizeHttpRequests(auth -> auth','''authorizeHttpRequests(auth -> auth
                    .requestMatchers("/admin","/admin/**","/api/v1/**").hasRole("ADMIN")''')
        s=s.replace('path.startsWith("/quan-tri") ?', '(path.startsWith("/quan-tri") || path.startsWith("/admin")) ?')
        s=s.replace('if (path.startsWith("/api/")) {','''if (path.startsWith("/api/v1/")) {
                            response.setStatus(401);
                            response.setContentType("application/json;charset=UTF-8");
                            response.getWriter().write("{\\"error\\":\\"Cần đăng nhập quản trị.\\"}");
                        } else if (path.startsWith("/api/")) {''')
        if '"/quan-tri/**"' not in s or '.hasRole("ADMIN")' not in s or '.csrf(csrf -> csrf.disable' in s:
            raise ValueError('Kiểm tra SecurityConfig trước khi cập nhật.')
    if path.endswith(("/ShopController.java","/AdminController.java")):
        name=Path(path).stem
        s=once(s,'public class '+name+' {','public class '+name+' {\n    private final com.example.mens_store.service.CollectionService collection;')
        s,n=re.subn(r'(public '+name+r'\s*\()([^)]*)(\)\s*\{)',r'\1com.example.mens_store.service.CollectionService collection,\n            \2\3\n        this.collection=collection;',s)
        if n!=1: raise ValueError("Kiểm tra constructor "+name)
        params='''@RequestParam(required=false,name="min") Long minPrice,
            @RequestParam(required=false,name="max") Long maxPrice,
            @RequestParam(defaultValue="0",name="page") int page, '''
        shared='''%s.addAttribute("result",result);
        %s.addAttribute("products",result.getContent());
        %s.addAttribute("minPrice",minPrice);
        %s.addAttribute("maxPrice",maxPrice);'''
        if name=="ShopController":
            s=once(s,'model.addAttribute("sanPhams", shop.allActive());','model.addAttribute("highlights",collection.browse(false,"",null,null,null,"noi-bat",0).stream().limit(8).toList());')
            s=once(s,'String products(', 'String products('+params)
            s=once(s,'model.addAttribute("products", shop.search(category, q, sort));',
                'var result=collection.browse(false,q,category,minPrice,maxPrice,sort,page);\n        '+shared%(('model',)*4))
            s=once(s,'return "detail";','''var current=(com.example.mens_store.model.Product)model.getAttribute("product");
        model.addAttribute("relatedItems",collection.related(current.categoryId(),id));
        return "detail";''')
        else:
            s=once(s,'String products(Model m)', 'String products('+params+'''
            @RequestParam(required=false,name="danh_muc") Integer category,
            @RequestParam(defaultValue="",name="q") String q,
            @RequestParam(defaultValue="moi",name="sap_xep") String sort, Model m)''')
            s=once(s,'m.addAttribute("products", products.allAdmin());',
                '''var result=collection.browse(true,q,category,minPrice,maxPrice,sort,page);
        m.addAttribute("selectedCategory",category);
        m.addAttribute("query",q);
        m.addAttribute("sort",sort);
        '''+shared%(('m',)*4))
    return s.rstrip()+'\n// '+V+'\n'

def _generate(root, *, admin_only):
    """Only the backup matcher asks for a reconstruction of the former storefront."""
    def read(path): return (root/path).read_text(encoding="utf-8")
    changes={}
    def stage(path,value):
        target=root/path
        if target.is_symlink() or root not in target.resolve().parents:
            raise ValueError("Đường dẫn không an toàn "+path)
        data=value.encode() if isinstance(value,str) else value
        if not target.is_file() or target.read_bytes()!=data: changes[path]=data
    pom=read('pom.xml')
    if not re.search(r'<artifactId>spring-boot-starter-parent</artifactId>\s*<version>3\.',pom):
        raise ValueError("Cần kiểm tra phiên bản Spring Boot. Bản cập nhật dành cho dự án 3.x có trong kho.")
    if 'spring-boot-starter-data-jpa' not in pom:
        pom=once(pom,'<dependencies>','''<dependencies>
    <dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-data-jpa</artifactId></dependency>''')
    stage("pom.xml",pom)
    prop=read(RES+'application.properties')
    if V not in prop:
        if re.search(r'(?m)^spring.jpa.hibernate.ddl-auto\s*=\s*(create|create-drop)',prop):
            raise ValueError('Cấu hình tạo lại CSDL không an toàn.')
        prop+='\n# '+V+'\nspring.jpa.hibernate.ddl-auto=none\nspring.jpa.open-in-view=false\n'
    stage(RES+'application.properties',prop)
    stage(RES+'reports/store.xlsx',(HERE/'report.xlsx').read_bytes())
    for name in ('profit.xlsx','profit-sample.tsv'):
        stage(RES+'reports/'+name,(HERE/name).read_bytes())
    for p in (HERE/'assets').iterdir():
        if admin_only and p.suffix=='.webp': continue
        if admin_only and p.name=='studio.js':
            js=p.read_text()
            stage(A+p.name,js[:js.index('  // The only replacements')]+js[js.index("  document.addEventListener('submit'"):])
            continue
        if p.name=='chart.js.gz': stage(A+'chart.js',gzip.decompress(p.read_bytes()))
        elif p.is_file(): stage(A+p.name,p.read_bytes())
    care=all((root/key).is_file() for key in [JAVA+'controller/MensAdminCareController.java',JAVA+'config/MensCareSchema.java',T+'admin/mens-customer-care.html'])
    for p in (HERE/'java').rglob('*.java'):
        if p.name=='RefundController.java' and not care: continue
        text=p.read_text()
        if p.name=='PurchaseStock.java':
            text=text.replace('/*SIZES*/false',str((root/JAVA/'service/MensSizeInventory.java').is_file()).lower())
        if p.name in ("RevenueRepository.java" ,"ReceiptRepository.java"):
            sized=(root/JAVA/'config/SizeSchema.java').is_file() or 'kich_co' in read(JAVA+'repository/OrderRepository.java')
            text=text.replace('/*SIZE_COLUMN*/','l.kich_co' if sized else "''")
            text=text.replace('/*RECEIPT_SIZE*/','l.kich_co' if sized else "''")
            for token,schema in [('EVENTS','MensCommerceSchema'),('TRACKING','MensInternalTrackingSchema')]:
                enabled=(root/JAVA/('config/'+schema+'.java')).is_file()
                text=text.replace('/*'+token+'*/false',str(enabled).lower())
        stage(JAVA+p.relative_to(HERE/'java').as_posix(),text)
    test='src/test/java/com/example/mens_store/service/DirectOrderTest.java'
    if (root/test).is_file() and 'orders.totalDue(' in read(JAVA+'service/OrderService.java'):
        code=read(test)
        if 'orders.totalDue(' not in code and 'orders = mock(OrderRepository.class)' in code:
            # Capture the persisted total after the loyalty extension. Preserve all original assertions.
            capture="""        long[] insertedTotal={0L};
        doAnswer(call->{ insertedTotal[0]=call.getArgument(3,Long.class); return 22L; })
            .when(orders).insertOrder(eq(11L),anyString(),eq(form),anyLong(),eq("COD"),nullable(Long.class));
        when(orders.totalDue(22L)).thenAnswer(call->insertedTotal[0]);"""
            old='        when(orders.insertOrder(eq(11L), anyString(), eq(form), anyLong(), eq("COD"), eq(42L))).thenReturn(22L);'
            if code.count(old)==1:
                code=code.replace(old,capture).replace('        when(orders.insertOrder(eq(11L),anyString(),eq(form),anyLong(),eq("COD"),isNull())).thenReturn(22L);','')
                stage(test,code)
    for name in ['service/AdminAnalyticsService.java','controller/AdminAnalyticsController.java']:
        code=read(JAVA+name)
        if name.endswith('Service.java') and 'record Operations(' not in code:
            code=once(code,'    public Report report(Filter f)',"""    public record Operations(Overview overview, StockTotals stock, List<OrderRow> orders) {}
    public Operations operations(Filter f){
        return new Operations(repository.overview(f.from(),f.to(),f.category()),repository.stock(f.category()),
            repository.orders(f.from(),f.to(),f.category()));
    }
    public Report report(Filter f)""")
        if name.endswith('Controller.java'):
            code=code.replace('model.addAttribute("report",analytics.report(f));','model.addAttribute("report",analytics.operations(f));')
        stage(JAVA+name,code)
    stage('src/test/java/com/example/mens_store/service/PurchaseServiceTest.java',(HERE/'tests/PurchaseServiceTest.java').read_bytes())
    stage('src/test/java/com/example/mens_store/service/ProfitServiceTest.java',(HERE/'tests/ProfitServiceTest.java').read_bytes())
    stage('src/test/java/com/example/mens_store/service/ProductSearchTest.java',(HERE/'tests/ProductSearchTest.java').read_bytes())
    stage('src/test/java/com/example/mens_store/service/RevenueServiceTest.java',(HERE/'tests/RevenueServiceTest.java').read_bytes())
    for path in ['config/CustomerPrincipal.java','config/SecurityConfig.java','controller/ShopController.java','controller/AdminController.java']:
        if admin_only and path=='controller/ShopController.java': continue
        stage(JAVA+path,patch_java(path,read(JAVA+path)))
    commerce=JAVA+"service/MensCommerce.java"
    if (root/commerce).is_file():
        # Early shipping builds used findFirst() with a nullable carrier/tracking column.
        code=read(commerce)
        code=code.replace('(rs,n)->rs.getString(1),id).stream().findFirst().orElse("")',
                          '(rs,n)->java.util.Objects.toString(rs.getString(1),""),id).stream().findFirst().orElse("")')
        stage(commerce,code)
    tracking_service=JAVA+"service/MensInternalTrackingService.java"
    if (root/tracking_service).is_file():
        code=read(tracking_service)
        if '@Transactional' in code:
            stage(tracking_service,code.replace("public final class MensInternalTrackingService","public class MensInternalTrackingService"))
    sec=read(JAVA+'config/SecurityConfig.java')
    email='findByEmail(' in sec or 'findByLogin(' in sec
    user_param=re.search(r'\.usernameParameter\("([\w]+)"\)',sec)
    pwd_param=re.search(r'\.passwordParameter\("([\w]+)"\)',sec)
    param=user_param.group(1) if user_param else 'username'
    pwd=pwd_param.group(1) if pwd_param else 'password'
    routes='\n'.join(p.read_text() for p in (root/JAVA/'controller').glob('*.java'))
    tracking=next((p for p in ('/tra-cuu-don','/theo-doi') if '"'+p+'"' in routes),None)
    track='<a th:href="@{'+tracking+'}">Tra cứu đơn</a>' if tracking else ''
    rewards='<a th:if="${customerLoggedIn}" th:href="@{/tai-khoan/diem-thuong}">Điểm thưởng</a>' if '/tai-khoan/diem-thuong' in routes else ''
    avatar='<img class="ms-avatar" alt="Tài khoản" th:src="@{/tai-khoan/anh-dai-dien.png}">' if '/tai-khoan/anh-dai-dien.png' in routes else '<i class="bi bi-person-circle"></i>'
    queue='"/quan-tri/don-hang"' in routes or (root/T/'admin/order-queue.html').is_file()
    orderlink='/quan-tri/don-hang' if queue else '/quan-tri#ms-orders'
    nav=[('/quan-tri','Tổng quan','grid'),('/quan-tri/doanh-thu','Doanh thu','bar-chart-line'),('/quan-tri/bao-cao','Báo cáo','file-earmark-bar-graph'),(orderlink,'Đơn hàng','bag-check'),
        ('/quan-tri/san-pham','Sản phẩm','box-seam'),('/quan-tri/nhap-hang','Nhập hàng','box-arrow-in-down'),('/quan-tri/danh-muc','Danh mục','collection')]
    for route,title,icon in [('/quan-tri/kho-hang','Kho hàng','boxes'),('/quan-tri/ton-kho-size','Tồn theo size','rulers'),
            ('/quan-tri/nhap-kho','Nhập kho','box-arrow-in-down'),('/quan-tri/ho-tro-khach-hang','Đổi trả & đánh giá','arrow-repeat')]:
        if '"'+route+'"' in routes: nav.append((route,title,icon))
    nav.extend([('/quan-tri/tai-khoan','Khách hàng','people'),('/quan-tri/khuyen-mai','Khuyến mãi','tag'),
         ('/quan-tri/binh-luan','Bình luận','chat-left-text'),('/quan-tri/lien-he','Liên hệ','envelope'),('/quan-tri/ai','Báo cáo AI','stars')])
    menu='\n'.join('<a th:href="@{'+route+'}"><i class="bi bi-'+icon+'"></i>'+html.escape(title)+'</a>' for route,title,icon in nav)
    for p in (HERE/'templates').rglob('*.html'):
        k=p.relative_to(HERE/'templates').as_posix()
        if admin_only and not k.startswith('admin/'): continue
        s=p.read_text().replace('<!--LINKS-->',menu).replace('<!--ORDERLINK-->',orderlink).replace('<!--TRACK-->',track).replace('<!--REWARDS-->',rewards).replace('<!--AVATAR-->',avatar)
        if k=='admin/dashboard.html':
            for status in ['CHO_XAC_NHAN','DA_XAC_NHAN','DANG_GIAO','HOAN_TAT','DA_HUY']:
                s=s.replace('<!--'+status+'-->', "/quan-tri/don-hang(status='"+status+"')" if queue else '/quan-tri#ms-orders')
        if k=='studio.html':
            s=s.replace('name="soDienThoai"','name="'+param+'"').replace('name="matKhau"','name="'+pwd+'"')
            s=s.replace("Email hoặc số điện thoại","Email" if email else "Số điện thoại")
        stage(T+k,s)
    common='''<link rel="stylesheet" th:href="@{/vendor/bootstrap-icons/bootstrap-icons.min.css}">
<link rel="stylesheet" th:href="@{/assets/studio/studio.css}">
<script defer th:src="@{/assets/studio/studio.js}"></script>'''
    for p in (root/T).rglob('*.html'):
        k=p.relative_to(root/T).as_posix()
        if admin_only and not k.startswith('admin/'): continue
        if (HERE/'templates'/k).exists() or k=='admin/nav.html': continue
        s=original=p.read_text()
        if '<!-- '+V+' -->' in s: continue
        if k=='fragments.html':
            for tag in ['header','footer']:
                s,n=re.subn('<'+tag+r'\b[^>]*th:fragment="'+tag+r'"[^>]*>.*?</'+tag+'>',
                    '<th:block th:fragment="'+tag+'"><div th:replace="~{studio :: '+tag+'}"></div></th:block>',s,flags=re.S)
                if n!=1: raise ValueError('Không nhận diện fragment '+tag)
            s=s.replace('MENS STORE','mens-store')
        if k in ('cart.html','checkout.html','detail.html','customer/profile.html','customer/login.html','customer/register.html'):
            s=re.sub(r'<p(?: class="(?:note|muted)")?>(?:Bấm ảnh hoặc tên để xem chi tiết|Mỗi size là một dòng riêng|Kiểm tra các món đồ đã chọn|Xem lại áo, quần|Các mục có dấu|Hãy kiểm tra tên mẫu|Thanh toán cho nhân viên|Tiếp tục chọn trang phục|Khi đăng xuất, giỏ hàng|Thông tin người nhận có thể thay đổi|Tiếp tục với những món đồ)[^<]*</p>','',s)
            s=s.replace('Hoàn thiện đơn hàng của bạn','Thanh toán').replace('Những món đồ trong đơn','Tóm tắt đơn hàng')
            s=s.replace('Đăng nhập MENS STORE','Đăng nhập').replace('Giỏ hàng của bạn</h1>','Giỏ hàng</h1>')
            s=s.replace('MENS STORE / GIỎ HÀNG','mens-store').replace('MENS STORE / KHÔNG GIAN CỦA BẠN','mens-store')
        if k=='success.html' and 'MENS_CARE_V1_RECEIPT_LINK' in s:
            s=s.replace('class="panel mens-care-cta" th:if="${order != null}"','class="panel mens-care-cta" th:if="${order != null and customerLoggedIn}"')
        if k=='detail.html':
            s=re.sub(r'<p class="note">(?:Thêm vào giỏ chỉ lưu|Đối chiếu mô tả với phom|Giỏ hàng được lưu trong tài khoản)[^<]+</p>','',s)
            s=s.replace("Chất liệu, phom dáng và màu sắc","Thông tin sản phẩm")
        if k=='detail.html' and 'studio :: related' not in s:
            s=once(s,'<footer th:replace=', '<section th:replace="~{studio :: related}"></section>\n<footer th:replace=')
        if k=='customer/profile.html':
            s=once(s,'</h1>','''</h1><a class="btn btn-dark block" th:href="@{/tai-khoan/cai-dat}">Sửa hồ sơ và mật khẩu</a>''')
            s=s.replace("Tài khoản MENS STORE","Tài khoản của tôi")
            if rewards and '/tai-khoan/diem-thuong' not in s:
                s=s.replace('</h1>', '</h1>'+rewards.replace('<a ','<a class="btn btn-outline block" '),1)
        if k.startswith('admin/') and '<body' in s:
            s=re.sub(r'<(?:header|footer|div|nav|th:block)\b[^>]*th:replace="~\{(?:fragments\s*::\s*(?:header|footer)|admin/nav\s*::\s*adminnav)\}"[^>]*>\s*</(?:header|footer|div|nav|th:block)>','',s)
            s=re.sub(r'<body\b[^>]*>',lambda m:m.group(0)+'\n<div th:replace="~{admin/studio-nav :: shell}"></div>',s,count=1)
            s=re.sub(r'<(?:link|script)\b[^>]*admin-clean\.(?:css|js)[^>]*>(?:</script>)?','',s)
            s=re.sub(r'(<h1[^>]*>[^<]*</h1>)\s*<p class="muted">[^<]*</p>',r'\1',s)
            if k=='admin/products.html':
                s=re.sub(r'<p class="(?:note|muted)">(?:Quản lý áo thun|Ngừng kinh doanh sẽ)[^<]*</p>','',s)
                if 'msw-product-link' in s:
                    s=re.sub(r'<p><a [^>]*>Quản lý tồn kho theo từng size</a></p>','',s)
                    s=s.replace('Mở bảng kho &amp; đối chiếu đơn hàng','Đối chiếu kho').replace('Nhập hàng theo từng size','Tồn theo size')
                    s=s.replace('Quản lý sản phẩm &amp; tồn kho','Sản phẩm và tồn kho')
                    if 'wh.nonCanceledOrdered()' in s and 'wh.processing()' in s and 'wh.canceled()' in s:
                        s=s.replace('<th>Tổng đã đặt (SP)</th><th>Đang xử lý (SP)</th><th>Đã hoàn tất (SP)</th><th>Đã hủy (SP)</th>','')
                        s=re.sub(r'<td><strong th:text="[^"]*wh\.nonCanceledOrdered\(\)[^"]*">.*?<td th:text="[^"]*wh\.canceled\(\)[^"]*">0</td>','',s,flags=re.S)
                        s=s.replace('colspan="13"','colspan="9"')
                s=s.replace('Cửa hàng chưa có sản phẩm. Chọn “Thêm mẫu mới” để nhập tên trang phục, ảnh, giá bán và tồn kho.','Chưa có sản phẩm phù hợp.')
                s=once(s,'</h1>','''</h1><section th:replace="~{studio :: filters('/quan-tri/san-pham')}"></section>''')
                s=once(s,'</main>', '''<nav th:replace="~{studio :: pages('/quan-tri/san-pham')}"></nav></main>''')
                s=s.replace('Tủ đồ của cửa hàng','Sản phẩm').replace('Danh sách sản phẩm thời trang','Danh sách sản phẩm').replace('Sửa thông tin mẫu','Chỉnh sửa')
            if k=='admin/ai.html':
                s=s.replace('Hoạt động bán hàng thời trang nam','Tổng quan').replace('Xuất báo cáo bán hàng (.csv)','Xuất CSV')
                s=s.replace('Hiểu hoạt động bán hàng của MENS STORE','Báo cáo AI').replace('AI chưa được kết nối','Chưa bật phân tích AI trực tuyến')
                anchor='<form class="panel report-filters"' if k=='admin/dashboard.html' else '<div class="panel" th:unless="${aiConfigured}"'
                summary='<section th:replace="~{admin/studio-nav :: summary}"></section>\n'
                if anchor in s: s=s.replace(anchor,summary+anchor,1)
                else: s=once(s,'</h1>','</h1>'+summary)
                s=s.replace('<h2>Đơn mua hàng cần theo dõi','<h2 id="ms-orders">Đơn hàng')
                s=s.replace('Doanh thu bán trang phục theo kỳ','Chi tiết doanh thu theo bộ lọc')
                s=s.replace('Kỳ bán hàng cần xem','Kỳ báo cáo').replace('Ngày đại diện cho kỳ','Ngày mốc').replace('Xem số liệu cửa hàng','Áp dụng bộ lọc')
                s=s.replace('Từ ngày — dùng cho khoảng riêng','Từ ngày').replace('Đến ngày — dùng cho khoảng riêng','Đến ngày')
        if k.startswith('admin/') and '<title>' in s:
            s=re.sub(r'<title>[^<]*</title>', lambda m:m.group().replace('MENS STORE','mens-store'),s)
        if '</head>' in s and not re.search('<head[^>]*th:replace',s) and '/assets/studio/studio.css' not in s:
            s=s.replace('</head>',common+'\n</head>',1)
            if k=='fragments.html' and 'bootstrap.min.css' not in s:
                s=s.replace('<link rel="stylesheet"', '<link rel="stylesheet" th:href="@{/vendor/bootstrap/bootstrap.min.css}">\n    <link rel="stylesheet"',1)
        if s!=original: stage(T+k,s.rstrip()+'\n<!-- '+V+' -->\n')
    if admin_only:
        layout='admin/studio-layout'
        paths={T+p.relative_to(root/T).as_posix() for p in (root/T/'admin').rglob('*.html')}
        paths.update(k for k in changes if k.startswith(T+'admin/'))
        for path in paths:
            if path==T+layout+'.html': continue
            source=changes[path].decode() if path in changes else read(path)
            text=re.sub(r'~\{fragments\s*::\s*head\(', '~{'+layout+' :: head(',source)
            text=re.sub(r'~\{studio\s*::\s*(filters|pages)\(',r'~{'+layout+r' :: \1(',text)
            if care and path==T+'admin/mens-customer-care.html' and 'admin/refund-form :: settle' not in text:
                text=text.replace('th:text="${r.reason()}"', 'th:text="${r.kind()==\'RETURN\' ? (returnReasons[r.reason()] ?: r.reason()) : r.reason()}"')
                anchor='<span th:text="${r.status()}"></span>' 
                text=once(text,anchor,'''<span th:switch="${r.status()}">
              <span th:case="'MOI'">Mới</span>
              <span th:case="'DANG_XU_LY'">Đang kiểm tra</span>
              <span th:case="'CHAP_NHAN'">Đã chấp nhận</span>
              <span th:case="'TU_CHOI'">Đã từ chối</span>
              <span th:case="'HOAN_THANH'">Đã xử lý</span>
              <span th:case="*" th:text="${r.status()}"></span>
            </span>
            <th:block th:if="${r.kind()=='RETURN' and r.status()=='HOAN_THANH'}">
              <div th:replace="~{admin/refund-form :: settle}"></div>
            </th:block>''')
                text=text.replace('Hoàn tất xử lý thủ công','Xác nhận đã nhận hàng trả')
                text=re.sub(r'<p class="mens-small">Chấp nhận trả hàng.*?</p>', '<p class="mens-small">Sau khi nhận lại hàng và trả tiền cho khách, chọn Ghi nhận hoàn tiền. Cửa hàng thực hiện chuyển tiền và nhập kho riêng.</p>',text,count=1)
            if path==T+'admin/order-queue.html':
                text=text.replace('/assets/studio/studio.css}', '/assets/studio/studio.css(v=134)}')
            changes.pop(path,None)
            stage(path,text)
    else:
        style=RES+'static/assets/css/style.css'
        stage(style,re.sub(r"@import url\(['\"]https://fonts.googleapis.com/[^\n]+",'',read(style)))
    return changes

def plan(root):
    import finder, member, sales, inventory_watch, recovery_update, order_sections
    # V14 already has its own admin, AI, contact and security implementation.
    # A search upgrade must never re-apply the V13 overlay to that project.
    if finder.paged_store(root,JAVA):
        if 'hasStaffGrant' not in (root/JAVA/'config/SecurityConfig.java').read_text():
            raise ValueError('Chưa nhận diện được cấu hình đăng nhập V14. Đã giữ nguyên nguồn.')
        changes={}
        finder.prepare(root,changes,HERE,JAVA,RES)
        member.prepare(root,changes,HERE,JAVA,RES)
        sales.prepare(root,changes,HERE,JAVA,RES)
        inventory_watch.prepare(root,changes,HERE,JAVA,RES)
        recovery_update.prepare(root,changes,HERE,JAVA,RES)
        order_sections.prepare(root,changes,HERE,JAVA,RES)
        return changes
    from storefront import restore
    changes=_generate(root,admin_only=True)
    client=restore(root, HERE, JAVA, RES, V, _generate)
    if changes.keys() & client.keys():
        raise ValueError('Tệp giao diện cửa hàng bị đưa vào phần quản trị.')
    changes.update(client)
    from refresh import prepare
    prepare(root,changes,HERE,JAVA,T)
    finder.prepare(root,changes,HERE,JAVA,RES)
    member.prepare(root,changes,HERE,JAVA,RES)
    sales.prepare(root,changes,HERE,JAVA,RES)
    inventory_watch.prepare(root,changes,HERE,JAVA,RES)
    recovery_update.prepare(root,changes,HERE,JAVA,RES)
    order_sections.prepare(root,changes,HERE,JAVA,RES)
    return changes


def atomic(path,data):
    path.parent.mkdir(parents=True,exist_ok=True)
    mode=path.stat().st_mode & 0o777 if path.is_file() else 0o644
    f=tempfile.NamedTemporaryFile(dir=path.parent,delete=False)
    try:
        with f:
            f.write(data)
        os.chmod(f.name,mode)
        os.replace(f.name,path)
    finally:
        Path(f.name).unlink(missing_ok=True)

BANK_KEYS=('PAYMENT_BANK_CODE','PAYMENT_BANK_NAME','PAYMENT_BANK_ACCOUNT','PAYMENT_BANK_ACCOUNT_NAME')
def compose(root,*args,capture=False):
    env={k:v for k,v in os.environ.items() if k not in BANK_KEYS}
    result=subprocess.run(['docker','compose','--env-file','.env',*args],cwd=root,env=env,check=True,
        stdout=subprocess.PIPE if capture else None)
    return result.stdout

def running(root,service,all_containers=False):
    ids=compose(root,'ps',*(['-a'] if all_containers else []),'-q',service,capture=True).decode().split()
    if not ids: return None
    if len(ids)!=1: raise ValueError('Có nhiều container '+service+'. Chưa thể tự chọn.')
    return json.loads(subprocess.check_output(['docker','inspect',ids[0]],cwd=root))[0]

def bank(container):
    cfg=dict(x.split('=',1) for x in container['Config']['Env'] if '=' in x)
    return [cfg.get(key,'') for key in BANK_KEYS]

def preflight(root):
    if not (root/'.env').is_file(): raise ValueError('Thiếu .env. Không thay cấu hình nhận tiền.')
    cfg=json.loads(compose(root,'config','--format','json',capture=True))
    web=cfg['services']['web']
    wanted=[str(web['environment'].get(k) or '') for k in BANK_KEYS]
    prev=running(root,'web',True)
    if prev and bank(prev)!=wanted:
        raise ValueError('Thông tin ngân hàng trên web và .env khác nhau. Đã dừng trước khi thay đổi.')
    if (not all(wanted) or wanted[0]!='970436' or wanted[1].lower()!='vietcombank'
            or not re.fullmatch('[0-9]{6,19}',wanted[2]) or not wanted[3].strip()):
        raise ValueError('Chưa xác nhận được cấu hình Vietcombank hiện tại. Không thay đổi dữ liệu.')
    db=running(root,'db',True)
    if db and not db['State']['Running']:
        compose(root,'start','db')
    elif not db:
        compose(root,'up','-d','--no-deps','db')
    for _ in range(45):
        db=running(root,'db')
        if db and db['State'].get('Health',{}).get('Status','healthy')=='healthy':break
        time.sleep(2)
    else: raise ValueError('Dịch vụ db chưa sẵn sàng.')
    return prev,wanted

def verify_archive(root,archive):
    with zipfile.ZipFile(archive) as jar:
        prefix='BOOT-INF/classes/'
        for path in ['templates/member.html','static/assets/css/member.css','static/assets/js/member.js',
                     'templates/customer/login.html','templates/customer/profile.html','templates/customer/contact-change.html','templates/product-search.html','static/assets/css/product-search.css','static/assets/js/product-search.js','static/assets/js/home-store.js',
                     'reports/profit.xlsx','reports/profit-sample.tsv','templates/admin/profit.html','static/assets/studio/profit.js','static/assets/studio/profit.css',
                     'reports/store.xlsx','templates/admin/purchases.html','static/assets/studio/purchases.js','static/assets/studio/purchases.css','templates/admin/revenue.html','templates/admin/studio-nav.html',
                     'templates/admin/studio-layout.html','static/assets/studio/revenue.js',
                     'templates/admin/receipts.html','templates/admin/refund-form.html','templates/login.html','static/assets/studio/access-133.css',
                     'static/assets/studio/collection-133.css','static/assets/studio/receipts.css',
                     'templates/home.mens.html','templates/products.html','templates/fragments.html',
                     'templates/cart.html','templates/checkout.html','templates/detail.html']:
            if jar.read(prefix+path)!=(root/RES/path).read_bytes():
                raise ValueError('Gói web chưa cập nhật '+path)
            if path not in ('templates/home.mens.html','templates/login.html') and path.startswith('templates/') and not path.startswith('templates/admin/') and b'/assets/studio/' in jar.read(prefix+path):
                raise ValueError('Cửa hàng vẫn đang tải giao diện quản trị '+path)
        app=prefix+'com/example/mens_store/'
        if (root/JAVA/'service/OrderDesk.java').is_file():
            if app+'service/OrderDesk.class' not in jar.namelist():
                raise ValueError('Thiếu chức năng phân nhóm đơn hàng.')
            for path in ('templates/order-sections.html','templates/customer/orders.html','templates/admin/reviews.html',
                         'templates/admin/order-queue.html','static/assets/css/order-sections.css'):
                if jar.read(prefix+path)!=(root/RES/path).read_bytes():
                    raise ValueError('Gói web thiếu '+path)
        for path in ('templates/customer/forgot-password.html','templates/customer/reset-code.html',
                     'templates/customer/reset-password.html','static/assets/css/recovery.css'):
            if jar.read(prefix+path)!=(root/RES/path).read_bytes():
                raise ValueError('Gói web thiếu giao diện khôi phục '+path)
        if app+'service/PasswordResetService$Ticket.class' not in jar.namelist():
            raise ValueError('Gói web chưa có xác minh bằng mã email.')
        if (root/JAVA/'service/StockAdvisor.java').is_file():
            for path in ('templates/admin/products.html','templates/admin/stock-watch.html','templates/admin/ai.html',
                         'templates/admin/dashboard.html','static/assets/studio/stock-watch.css','static/assets/studio/stock-watch.js'):
                if jar.read(prefix+path)!=(root/RES/path).read_bytes():
                    raise ValueError('Gói web chưa cập nhật '+path)
            if any(app+part+'.class' not in jar.namelist() for part in ('controller/StockWatchController','service/StockAdvisor')):
                raise ValueError('Thiếu trợ lý tồn kho.')
        if (root/JAVA/'service/MensCustomerCare.java').is_file():
            for path in ('templates/mens/invoice.html','templates/mens/return-lines.html','templates/mens/customer-care.html',
                         'templates/admin/mens-order-detail.html','templates/admin/mens-customer-care.html',
                         'templates/admin/customers.html','templates/customer/orders.html','static/assets/studio/sales.css',
                         'static/assets/js/invoice.js','templates/mens/tracking-detail.html','templates/success.html'):
                if jar.read(prefix+path)!=(root/RES/path).read_bytes():
                    raise ValueError('Gói web chưa cập nhật '+path)
            if app+'controller/InvoiceController.class' not in jar.namelist() or app+'service/ReturnItems.class' not in jar.namelist():
                raise ValueError('Thiếu chức năng hóa đơn và trả hàng.')
        if (app+'service/ContactChangeService.class' not in jar.namelist() or
            app+'controller/ContactChangeController.class' not in jar.namelist() or
            b'/tai-khoan' not in jar.read(app+'controller/CustomerAccountController.class') or
            app+'service/ProductSearch.class' not in jar.namelist() or
            app+'controller/ProfitController.class' not in jar.namelist() or
            app+'controller/ExcelController.class' not in jar.namelist() or
            app+'controller/PurchaseController.class' not in jar.namelist() or
            app+'service/RefundService.class' not in jar.namelist() or
            app+'repository/ReceiptRepository.class' not in jar.namelist() or
            b'hasStaffGrant' not in jar.read(app+'config/SecurityConfig.class') or
            b'/doanh-thu' not in jar.read(app+'controller/RevenueController.class')):
            raise ValueError('Gói web thiếu bản sửa đăng nhập hoặc chức năng doanh thu.')

def deploy(root,prev,wanted):
    compose(root,'build','web')
    compose(root,'up','-d','--no-deps','--no-build','--force-recreate','web')
    current=running(root,'web')
    if not current or bank(current)!=wanted: raise ValueError('Không xác minh được web và tài khoản nhận tiền.')
    with tempfile.TemporaryDirectory() as temp:
        archive=Path(temp)/'web.jar'
        subprocess.run(['docker','cp',current['Id']+':/app/app.jar',str(archive)],check=True,cwd=root)
        verify_archive(root,archive)
    print('Đã kiểm tra chức năng đăng nhập, nhập hàng và báo cáo Excel trong gói web.',flush=True)
    opener=urllib.request.build_opener(urllib.request.ProxyHandler({}))
    expected=(root/A/'studio.css').read_bytes()
    script=(root/A/'revenue.js').read_bytes()
    def get(path):
        with opener.open('http://127.0.0.1:8080'+path,timeout=4) as r:
            return r.read(2000000)
    for i in range(65):
        try:
            shop=[get('/san-pham?q=SP001')]
            if (all(b'<html' in page.lower() and b'/assets/studio/' not in page and
                    b'ms-hero' not in page and b'ms-filter' not in page for page in shop) and
                get('/assets/studio/studio.css')==expected and get('/assets/studio/revenue.js')==script and
                b'/dang-nhap' in get('/quan-tri/doanh-thu') and
                b'/dang-nhap' in get('/quan-tri/nhap-hang') and
                b'/dang-nhap' in get('/quan-tri/bao-cao') and
                get('/assets/studio/profit.js')==(root/A/'profit.js').read_bytes() and
                get('/assets/studio/purchases.js')==(root/A/'purchases.js').read_bytes() and
                get('/assets/studio/purchases.css')==(root/A/'purchases.css').read_bytes() and
                b'product-search.js' in shop[0] and b'ms-quick-search' in get('/') and
                get('/assets/js/product-search.js')==(root/RES/'static/assets/js/product-search.js').read_bytes() and
                get('/assets/css/product-search.css')==(root/RES/'static/assets/css/product-search.css').read_bytes() and
                b'member.css' in get('/') and b'mc-login' in get('/tai-khoan/dang-nhap') and
                get('/assets/css/member.css')==(root/RES/'static/assets/css/member.css').read_bytes() and
                get('/assets/js/member.js')==(root/RES/'static/assets/js/member.js').read_bytes() and
                b'collection-133.css' in get('/') and b'access-133.css' in get('/dang-nhap') and
                (not (root/A/'stock-watch.js').is_file() or
                    (get('/assets/studio/stock-watch.js')==(root/A/'stock-watch.js').read_bytes() and
                     get('/assets/studio/stock-watch.css')==(root/A/'stock-watch.css').read_bytes())) and
                (not (root/JAVA/'service/OrderDesk.java').is_file() or
                    (b'/dang-nhap' in get('/quan-tri/doi-tra') and b'/dang-nhap' in get('/quan-tri/don-da-huy') and
                     get('/assets/css/order-sections.css')==(root/RES/'static/assets/css/order-sections.css').read_bytes())) and
                b'recovery.css' in get('/tai-khoan/quen-mat-khau') and
                get('/assets/css/recovery.css')==(root/RES/'static/assets/css/recovery.css').read_bytes() and
                get('/assets/studio/receipts.css')==(root/A/'receipts.css').read_bytes()):
                print('V13.12 OK | Đã tách đơn mua, đơn đã hủy, đổi trả và đánh giá.' if
                      (root/JAVA/'service/OrderDesk.java').is_file() else 'V13.12 OK | Đã cập nhật bản cơ sở.')
                return
        except OSError: pass
        time.sleep(2)
    raise ValueError('Chưa xác minh được bản mới trên cổng 8080.')

def install(root,changes,live=False):
    prev,wanted=preflight(root) if live else (None,None)
    backup=Path(tempfile.mkdtemp(prefix='mens-store-1312-',dir=Path.home()))
    before={}
    for key in changes:
        p=root/key
        if p.resolve()!=p or root not in p.resolve().parents:
            raise ValueError('Đường dẫn không an toàn '+key)
        before[key]=p.read_bytes() if p.is_file() else None
        if before[key] is not None:
            dst=backup/key
            dst.parent.mkdir(exist_ok=True,parents=True)
            shutil.copy2(p,dst)
    (backup/'new-files.json').write_text(json.dumps([k for k in before if before[k] is None]))
    print('Thư mục sao lưu mã nguồn',backup,flush=True)
    written=[]
    try:
        for key,data in changes.items():
            p=root/key
            if (p.read_bytes() if p.is_file() else None)!=before[key]:
                raise ValueError('Tệp vừa được chỉnh sửa trong lúc cài '+key)
            if data is None: p.unlink()
            else: atomic(p,data)
            written.append(key)
        if plan(root):
            raise ValueError('Kiểm tra lại mã sau cập nhật chưa đạt.')
        if live: deploy(root,prev,wanted)
    except BaseException:
        for key in reversed(written):
            p=root/key
            if p.is_symlink() or (p.read_bytes() if p.is_file() else None)!=changes[key]:
                print('Giữ nguyên tệp đã chỉnh riêng',key)
                continue
            if before[key] is None: p.unlink()
            else: atomic(p,before[key])
        if live and prev:
            print('Khôi phục image web trước đó. Dữ liệu MySQL và .env được giữ nguyên.')
            subprocess.run(['docker','image','tag',prev['Image'],prev['Config']['Image']],check=True,cwd=root)
            current=running(root,'web')
            if prev['State']['Running'] and (not current or current['Id']!=prev['Id']):
                compose(root,'up','-d','--no-deps','--no-build','--force-recreate','web')
            elif not prev['State']['Running'] and current:
                compose(root,'stop','web')
        raise
    return backup

if __name__=='__main__':
    parser=argparse.ArgumentParser()
    parser.add_argument('app',type=Path)
    modes=parser.add_mutually_exclusive_group(required=True)
    for option in ('--check','--apply','--deploy'): modes.add_argument(option,action='store_true')
    args=parser.parse_args()
    root=args.app.resolve()
    changes=plan(root)
    import finder
    print('mens-store V13.12 | Quản lý đơn hàng |', 'V14' if finder.paged_store(root,JAVA) else 'V13',
          '|',len(changes),'tệp cần cập nhật |',root,flush=True)
    if not args.check:
        install(root,changes,args.deploy)
        if args.apply: print('Đã cập nhật mã nguồn. Chưa khởi động lại web.')

