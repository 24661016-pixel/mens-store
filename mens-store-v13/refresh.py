"""Small, isolated changes to the original home page and the admin sign-in screen."""
import re

TAG='MENS_HOME_133'

def home(source):
    if TAG in source:
        return source.replace('collection-133.css}', 'collection-133.css(v=134)}')
    if 'id="categories"' not in source or 'id="product-list"' not in source or 'danhMucs' not in source:
        raise ValueError('Trang chủ không khớp phiên bản có lưới danh mục. Giữ nguyên nguồn.')
    def replace_block(text,start,stop,new):
        a=text.index(start)
        b=text.index(stop,a)
        return text[:a]+new+text[b:]
    if '<div class="topline">' in source:
        source=replace_block(source,'<div class="topline">','<nav class="navbar','')
    source=source.replace('</head>','''    <!-- MENS_HOME_133 -->
    <link rel="stylesheet" th:href="@{/assets/studio/collection-133.css(v=134)}">
    <script defer th:src="@{/assets/studio/collection-133.js}"></script>
</head>''',1)
    # Leave the original navbar, account modal, live basket and product actions intact.
    source=replace_block(source,'<div class="hero-copy">','<div class="hero-visual">','''<div class="hero-copy">
            <div class="edit-mark">MENS STORE</div>
            <h1>Phong cách<br><span>nam hiện đại.</span></h1>
            <div class="hero-actions"><a href="#product-list" data-search-category="" class="btn-shop">Mua sắm ngay <i class="bi bi-arrow-up-right"></i></a></div>
        </div>
        ''')
    source=re.sub(r'<div class="hero-photo-tag">.*?</div>','',source,count=1,flags=re.S)
    for css,label in [('edit-shirt','Sơ mi'),('edit-denim','Quần jeans')]:
        source=re.sub(r'(<a class="edit-tile '+css+r'"[^>]*>.*?<img[^>]+>)\s*<div>.*?</div>',
                      r'\1<div><h2>'+label+r'</h2><i class="bi bi-arrow-up-right"></i></div>',source,count=1,flags=re.S)
    match=re.search(r'th:href="@\{(/(?:tra-cuu-don|theo-doi))\}"',source)
    lookup=match.group(1) if match else None
    if '<section class="service-grid"' in source[:source.index('id="categories"')]:
        source=replace_block(source,'<section class="service-grid"','<section class="section" id="categories">','')
    source=replace_block(source,'<section class="section" id="categories">','<section class="section" id="product-list">','''<section class="section" id="categories">
        <div class="section-heading">
            <h2 class="section-title">Danh mục</h2>
            <a class="view-all" href="#product-list" data-search-category="">Tất cả sản phẩm <i class="bi bi-arrow-up-right"></i></a>
        </div>
        <div class="category-grid">
            <a class="category-card" th:each="dm, pos : ${danhMucs}" th:classappend="${'category-' + dm.code()}"
               href="#product-list" th:attr="data-search-category=${dm.id()}">
                <span class="category-number" th:text="${#numbers.formatInteger(pos.count,2)}"></span>
                <h3 th:text="${dm.name()}"></h3>
                <span class="category-arrow"><i class="bi bi-arrow-up-right"></i></span>
            </a>
        </div>
    </section>
    ''')
    source=re.sub(r'<p class="section-kicker">[^<]*</p>','',source)
    source=source.replace('Bộ sưu tập dành cho bạn','Sản phẩm').replace('Lựa chọn thời trang nam','Tất cả sản phẩm')
    source=re.sub(r'<p class="section-subtitle">.*?</p>','',source,flags=re.S)
    source=source.replace('<span class="product-count">Tất cả sản phẩm</span>','''<a id="show-all-133" href="#product-list" data-search-category="" hidden>Xem tất cả <i class="bi bi-x-lg"></i></a>''')
    source=re.sub(r'<section class="style-edit"[^>]*>.*?</section>', '', source, count=1,flags=re.S)
    if '<section class="section" id="contact">' in source:
        find_order='''<a id="shipping" th:href="@{'''+lookup+'''}"><i class="bi bi-truck"></i> Tra cứu đơn</a>''' if lookup else '''<a id="shipping" th:href="@{/tai-khoan/don-hang}">Đơn hàng</a>'''
        source=replace_block(source,'<section class="section" id="contact">','</main>','''<section id="contact" class="home-help">
        <span id="size-guide"><i class="bi bi-rulers"></i> Bảng size có tại từng sản phẩm</span>
        '''+find_order+'''
        <a th:href="@{/tro-ly}"><i class="bi bi-stars"></i> Gợi ý phối đồ</a>
    </section>
''')
    source=source.replace('Trang phục dành cho bạn','Sản phẩm')
    return source

def prepare(root,changes,here,java,templates):
    security=(root/java/'config/SecurityConfig.java').read_text()
    login=(here/'access.html').read_text()
    for key,default,label in [('username','username','LOGIN_FIELD'),('password','password','PASSWORD_FIELD')]:
        setting=re.search(r'\.'+key+r'Parameter\(\s*"([\w.-]+)"\s*\)',security)
        login=login.replace(label,setting.group(1) if setting else default)
    for filename in ['home.mens.html','login.html']:
        key=templates+filename
        path=root/key
        if path.is_symlink() or path.resolve()!=path: raise ValueError('Đường dẫn không an toàn '+key)
        current=path.read_bytes()
        text=changes.get(key,current).decode()
        value=(home(text) if filename.startswith('home') else login).encode()
        if value!=current:changes[key]=value
        else:changes.pop(key,None)

