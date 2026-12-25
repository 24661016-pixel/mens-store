"""Add inline stock management to stores with the V14 inventory and AI modules."""

def prepare(root,changes,here,java,res):
    if not all((root/java/'service'/name).is_file() for name in ('StoreIntelligence.java','MensStockIntakeGuard.java')):
        return
    view=res+'templates/admin/'
    assets=res+'static/assets/'
    def read(key):
        path=root/key
        if path.resolve()!=path or not (key in changes or path.is_file()):
            raise ValueError('Thiếu tệp quản lý sản phẩm '+key)
        return (changes[key] if key in changes else path.read_bytes()).decode()
    def stage(key,text):
        path=root/key
        if path.resolve()!=path or (path.exists() and not path.is_file()):
            raise ValueError('Đường dẫn không an toàn '+key)
        data=text.encode()
        if path.is_file() and data==path.read_bytes():changes.pop(key,None)
        else:changes[key]=data
    def change(key,marker,*edits):
        s=read(key)
        if marker in s:return
        for old,new in edits:
            if s.count(old)!=1:
                raise ValueError('Chưa nhận diện được '+key+' tại '+old[:48])
            s=s.replace(old,new,1)
        if marker not in s:raise ValueError('Thiếu phần cập nhật trong '+key)
        stage(key,s)
    for prefix,name in ((view,'products.html'),(view,'stock-watch.html'),(assets+'studio/','stock-watch.js'),
                        (assets+'studio/','stock-watch.css'),(java+'service/','StockAdvisor.java'),
                        (java+'controller/','StockWatchController.java'),
                        ('src/test/java/com/example/mens_store/service/','StockAdvisorTest.java')):
        stage(prefix+name,(here/'inventory'/name).read_text())

    cls='com.example.mens_store.service.'
    change(java+'controller/AdminController.java','stockAdvisor.browse(',
        ('private final '+cls+'CollectionService collection;', 'private final '+cls+'StockAdvisor stockAdvisor;'),
        ('public AdminController('+cls+'CollectionService collection,','public AdminController('+cls+'StockAdvisor stockAdvisor,'),
        ('this.collection=collection;', 'this.stockAdvisor=stockAdvisor;'),
        ('@RequestParam(defaultValue="moi",name="sap_xep") String sort, Model m) {',
         '''@RequestParam(defaultValue="all",name="stock") String scope,
            @RequestParam(defaultValue="priority",name="sap_xep") String sort, Model m) {'''),
        ('var result=collection.browse(true,q,category,minPrice,maxPrice,sort,page);',
         '''var board=stockAdvisor.browse(q,category,minPrice,maxPrice,sort,scope,page,12);
        var result=board.result();
        m.addAttribute("stockBoard",board);'''),
        ('        m.addAttribute("products",result.getContent());\n',''))
    link='  <link rel="stylesheet" th:href="@{/assets/studio/stock-watch.css(v=1310)}">\n'
    change(view+'studio-layout.html','stock-watch.js',
        ('</head>',link+'  <script defer th:src="@{/assets/studio/stock-watch.js(v=1310)}"></script>\n</head>'),
        ('<form th:action="@{${url}}" method="get">','''<form th:action="@{${url}}" method="get">
    <input th:if="${stockBoard != null}" type="hidden" name="stock" th:value="${stockBoard.filter()}">'''),
        ('<option value="moi">Mới nhất</option>', '''<option th:if="${stockBoard != null}" value="priority" th:selected="${sort=='priority'}">Ưu tiên sắp hết</option>
      <option value="moi" th:selected="${sort=='moi'}">Mới nhất</option>'''))
    change(view+'studio-nav.html','</i>Quản lý sản phẩm</a>',('</i>Sản phẩm</a>','</i>Quản lý sản phẩm</a>'))
    block='<section th:replace="~{admin/stock-watch :: preview}"></section>'
    change(view+'ai.html',block,('<h1>Báo cáo AI</h1>','<h1>Báo cáo AI</h1>\n  '+block))
    anchor='<div th:replace="~{fragments :: alerts}"></div>'
    change(view+'dashboard.html',block,(anchor,anchor+'\n  '+block),('''  <div class="ops-tabs"><a th:href="@{/quan-tri/san-pham}">Còn hàng <b th:text="${report.stock().selling()}"></b></a>
  <a th:href="@{/quan-tri/san-pham}">Sắp hết <b th:text="${report.stock().low()}"></b></a>
  <a th:href="@{/quan-tri/san-pham}">Hết hàng <b th:text="${report.stock().out()}"></b></a></div>''',''))
    change(view+'product-form.html','dùng nút Chia size',('Tồn kho được quản lý chung theo mẫu. Nếu có nhiều size hoặc màu, ghi rõ lựa chọn có sẵn trong phần mô tả để cửa hàng xác nhận khi nhận đơn.',
        'Sau khi tạo mẫu, dùng nút Chia size trong Quản lý sản phẩm. Khi đã chia size, chọn Sửa tồn để cập nhật số lượng.'))
    for key in ('service/AiAnalysisService.java','repository/AdminAnalyticsRepository.java'):
        change(java+key,'so_luong_ton BETWEEN 1 AND 9',('so_luong_ton BETWEEN 1 AND 10','so_luong_ton BETWEEN 1 AND 9'))
    change(java+'controller/MensSizeInventoryController.java','"lowIds"',
        ('model.addAttribute("stockBySize", inventory.sizeOverview());','''var bySize=inventory.sizeOverview();
        var lowIds=products.stream().filter(p -> p.total()<10 ||
            bySize.getOrDefault(p.id(),java.util.List.of()).stream().anyMatch(size -> size.quantity()<10))
            .map(MensSizeInventory.ProductRow::id).collect(java.util.stream.Collectors.toSet());
        model.addAttribute("lowIds",lowIds);
        model.addAttribute("stockBySize",bySize);'''),
        ('products.stream().filter(p -> p.total() <= 10).count()', 'lowIds.size()'))
    css=('</head>',link+'</head>')
    cache=('js/size-inventory.js}', 'js/size-inventory.js(v=1310)}')
    change(view+'size-inventory.html','iw-low-card',css,cache,
        ('data-inventory-open','''data-inventory-open th:classappend="${lowIds.contains(p.id())?'iw-low-card':''}"'''),
        ('Sắp hết hàng · ≤ 10','Tổng hoặc size dưới 10'),
        ('s.quantity() <= 5','s.quantity() lt 10'),('p.total() <= 10','p.total() lt 10'))
    change(view+'size-inventory-edit.html','size.quantity() lt 10',css,cache,('size.quantity() <= 5','size.quantity() lt 10'))
    change(view+'stock-intake.html','s.quantity() lt 10',css,('s.quantity() <= 3','s.quantity() lt 10'))
    change(assets+'js/size-inventory.js','iw-low-card',('stock <= 10',"card.classList.contains('iw-low-card')"),('qty <= 5','qty < 10'))
