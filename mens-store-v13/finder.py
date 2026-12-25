"""Install product lookup in the original shop after any V13 storefront restore."""
import re


def paged_store(root,java):
    code=(root/java/'controller/ShopController.java').read_text()
    return bool(re.search(r'\bcatalog\s*\.\s*browse\s*\(',code))


def prepare(root,changes,here,java,res):
    templates=res+'templates/'
    assets=res+'static/assets/'
    def current(key):
        path=root/key
        if path.resolve()!=path or not path.is_file():
            raise ValueError('Kiểm tra lại đường dẫn tìm kiếm '+key)
        return changes.get(key,path.read_bytes()).decode()
    def stage(key,content):
        path=root/key
        if path.resolve()!=path or path.exists() and not path.is_file():
            raise ValueError('Đường dẫn không an toàn '+key)
        data=content.encode()
        if path.is_file() and data==path.read_bytes():changes.pop(key,None)
        else:changes[key]=data
    def once(text,old,new):
        if text.count(old)!=1:
            raise ValueError('Không nhận diện được vị trí tìm kiếm '+old[:55]+'. Đã giữ nguyên ứng dụng.')
        return text.replace(old,new,1)

    for name,where in [('product-search.html',templates),('product-search.css',assets+'css/'),('product-search.js',assets+'js/')]:
        stage(where+name,(here/'search'/name).read_text())
    stage(java+'service/ProductSearch.java',(here/'java/service/ProductSearch.java').read_text())
    stage('src/test/java/com/example/mens_store/service/ProductSearchTest.java',(here/'tests/ProductSearchTest.java').read_text())
    controller=java+'controller/ShopController.java'
    s=current(controller)
    paged=bool(re.search(r'\bcatalog\s*\.\s*browse\s*\(',s))
    if paged and 'ProductSearch.page(' not in s:
        # Preserve V14's original blank-query JPA paging, validation and related products.
        s,n=re.subn(r'Page\s*<Product>\s+result\s*=\s*invalid\s*\?\s*Page\.empty\(\)\s*:\s*'
                    r'catalog\s*\.\s*browse\(\s*false\s*,\s*term\s*,\s*category\s*,\s*min\s*,\s*max\s*,\s*order\s*,\s*page\s*\)\s*;',
                    '''var choices = shop.search(category, null, order);
        model.addAttribute("searchChoices", choices);
        Page<Product> result = invalid ? Page.empty()
                : term.isBlank() ? catalog.browse(false, term, category, min, max, order, page)
                : com.example.mens_store.service.ProductSearch.page(choices, term, min, max, order, page);''',s)
        if n!=1:raise ValueError('Không nhận diện được truy vấn phân trang trong ShopController. Đã giữ nguyên nguồn.')
        stage(controller,s)
    elif not paged and 'ProductSearch.filter(' not in s:
        s,n=re.subn(r'model\s*\.\s*addAttribute\(\s*"products"\s*,\s*shop\s*\.\s*search\(\s*category\s*,\s*q\s*,\s*sort\s*\)\s*\)\s*;',
                    '''var choices = shop.search(category, null, sort);
        model.addAttribute("searchChoices", choices);
        model.addAttribute("products", com.example.mens_store.service.ProductSearch.filter(choices, q));''',s)
        if n!=1:raise ValueError('Không nhận diện được truy vấn sản phẩm trong ShopController. Đã giữ nguyên nguồn.')
        stage(controller,s)

    home=templates+'home.mens.html'
    key=templates+'fragments.html' if 'fragments :: homeHeader' in current(home) else home
    s=current(key)
    if 'class="ms-quick-search"' not in s:
        # This form must be outside the collapsed mobile menu.
        s,n=re.subn(r'<div class="search-box">\s*<input\b[^>]*id="productSearch"[^>]*>\s*<i class="bi bi-search"></i>\s*</div>', '',s)
        if n!=1:raise ValueError('Không tìm thấy ô tìm kiếm gốc trên trang chủ.')
        s=once(s,'<div class="nav-tools">','''<form class="ms-quick-search" role="search" method="get" th:action="@{/san-pham}">
            <div th:replace="~{product-search :: field(${sanPhams},'')}"></div>
        </form>
        <div class="nav-tools">''')
        stage(key,s)
    stage(home,re.sub(r'@\{/assets/js/home-store\.js(?:\([^}]*\))?\}',"@{/assets/js/home-store.js(v='search-1371')}",current(home)))
    key=assets+'js/home-store.js'
    s=current(key)
    if 'matchesProduct?.(' not in s:
        s=once(s,'const textMatch = !query || name.includes(query);',"""const textMatch = !query || (document.getElementById('productSearch')?.matchesProduct?.(card.dataset.productId) ?? name.includes(query));""")
        stage(key,s)
    if "const catalogTitle =" not in s:
        # Typing in the site-wide search resets an earlier home category selection.
        s=once(s,"document.getElementById('productSearch')?.addEventListener('input', filterProducts);",
               """const catalogTitle = document.querySelector('#product-list .section-title');
    const catalogLabel = catalogTitle?.textContent;
    document.getElementById('productSearch')?.addEventListener('input', function () {
        if (selectedCategory && this.value.trim()) {
            selectedCategory = '';
            document.querySelectorAll('[data-search-category][aria-current]').forEach(a => a.removeAttribute('aria-current'));
            if (catalogTitle) catalogTitle.textContent = catalogLabel;
            const reset = document.getElementById('show-all-133');
            if (reset) reset.hidden = true;
        }
        filterProducts();
    });""")
        stage(key,s)
    key=templates+'products.html'
    s=current(key)
    if 'ms-search-filter' not in s:
        toolbar='toolbar ms-search' if paged else 'toolbar'
        s=once(s,'<form class="'+toolbar+'"','<form class="'+toolbar+' ms-search-filter" role="search"')
        s,n=re.subn(r'<input\b[^>]*type="search"[^>]*name="q"[^>]*>', '''<div th:replace="~{product-search :: field(${searchChoices},${query})}"></div>''',s)
        if n!=1:raise ValueError('Không nhận diện được thanh tìm kiếm ở Bộ sưu tập.')
        s=once(s,'<button class="btn btn-dark" type="submit">Tìm mẫu</button>',
               '<button class="btn btn-dark ms-search-go" type="submit">Tìm kiếm</button>')
        if not paged:
            s=once(s,'<a th:href="@{/san-pham}" th:classappend=',
                   '<a th:href="@{/san-pham(q=${query},sap_xep=${sort})}" th:classappend=')
            s=once(s,'@{/san-pham(danh_muc=${c.id()})}','@{/san-pham(danh_muc=${c.id()},q=${query},sap_xep=${sort})}')
        total='result.totalElements' if paged else 'products.size()'
        prices=',min=${min},max=${max}' if paged else ''
        summary='''<div class="results ms-search-summary">
      <span aria-live="polite"><span th:text="${TOTAL+' sản phẩm'}"></span><th:block th:if="${!#strings.isEmpty(#strings.trim(query))}"> cho “<b th:text="${query}"></b>”</th:block></span>
      <a th:if="${!#strings.isEmpty(query)}" th:href="@{/san-pham(danh_muc=${selectedCategory},sap_xep=${sort}PRICES)}">Xóa từ khóa</a>
    </div>'''.replace('TOTAL',total).replace('PRICES',prices)
        s,n=re.subn(r'<p class="results"[^>]*>[^<]*</p>',summary,s)
        if n!=1:raise ValueError('Thiếu phần đếm kết quả trên trang sản phẩm.')
        stage(key,s)
