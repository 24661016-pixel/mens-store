"""Install product lookup in the original shop after any V13 storefront restore."""
import re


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
    controller=java+'controller/ShopController.java'
    s=current(controller)
    if 'ProductSearch.filter(' not in s:
        s=once(s,'model.addAttribute("products", shop.search(category, q, sort));','''var choices = shop.search(category, null, sort);
        model.addAttribute("searchChoices", choices);
        model.addAttribute("products", com.example.mens_store.service.ProductSearch.filter(choices, q));''')
        stage(controller,s)

    key=templates+'home.mens.html'
    s=current(key)
    if 'class="ms-quick-search"' not in s:
        # This form must be outside the collapsed mobile menu.
        s,n=re.subn(r'<div class="search-box">\s*<input\b[^>]*id="productSearch"[^>]*>\s*<i class="bi bi-search"></i>\s*</div>', '',s)
        if n!=1:raise ValueError('Không tìm thấy ô tìm kiếm gốc trên trang chủ.')
        s=once(s,'<div class="nav-tools">','''<form class="ms-quick-search" role="search" method="get" th:action="@{/san-pham}">
            <div th:replace="~{product-search :: field(${sanPhams},'')}"></div>
        </form>
        <div class="nav-tools">''')
        s=re.sub(r'@\{/assets/js/home-store\.js(?:\([^}]*\))?\}',"@{/assets/js/home-store.js(v='search-137')}",s)
        stage(key,s)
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
        s=once(s,'<form class="toolbar"','<form class="toolbar ms-search-filter" role="search"')
        s,n=re.subn(r'<input\b[^>]*type="search"[^>]*name="q"[^>]*>', '''<div th:replace="~{product-search :: field(${searchChoices},${query})}"></div>''',s)
        if n!=1:raise ValueError('Không nhận diện được thanh tìm kiếm ở Bộ sưu tập.')
        s=once(s,'<button class="btn btn-dark" type="submit">Tìm mẫu</button>',
               '<button class="btn btn-dark ms-search-go" type="submit">Tìm kiếm</button>')
        s=once(s,'<a th:href="@{/san-pham}" th:classappend=',
               '<a th:href="@{/san-pham(q=${query},sap_xep=${sort})}" th:classappend=')
        s=once(s,'@{/san-pham(danh_muc=${c.id()})}','@{/san-pham(danh_muc=${c.id()},q=${query},sap_xep=${sort})}')
        s,n=re.subn(r'<p class="results"[^>]*>[^<]*</p>','''<div class="results ms-search-summary">
      <span aria-live="polite"><span th:text="${products.size()+' sản phẩm'}"></span><th:block th:if="${!#strings.isEmpty(#strings.trim(query))}"> cho “<b th:text="${query}"></b>”</th:block></span>
      <a th:if="${!#strings.isEmpty(query)}" th:href="@{/san-pham(danh_muc=${selectedCategory},sap_xep=${sort})}">Xóa từ khóa</a>
    </div>''',s)
        if n!=1:raise ValueError('Thiếu phần đếm kết quả trên trang sản phẩm.')
        stage(key,s)
