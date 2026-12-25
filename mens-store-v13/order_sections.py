"""Separate orders, cancellations, exchanges, returns and review moderation on the V14 store."""

def prepare(root,changes,here,java,res):
    if not all((root/java/p).is_file() for p in ("controller/MensAdminCareController.java","service/StoreIntelligence.java")):
        return
    templates=res+'templates/'
    files=here/'orders'
    def read(key):
        path=root/key
        if path.resolve()!=path or not (key in changes or path.is_file()):
            raise ValueError('Thiếu tệp quản lý đơn '+key)
        return (changes[key] if key in changes else path.read_bytes()).decode()
    def stage(key,s):
        path=root/key
        if path.resolve()!=path or (path.exists() and not path.is_file()):
            raise ValueError('Đường dẫn không an toàn '+key)
        data=s.encode()
        if path.is_file() and data==path.read_bytes():changes.pop(key,None)
        else:changes[key]=data
    def change(key,marker,*edits):
        s=read(key)
        if marker in s:return
        for old,new in edits:
            if not s.count(old)==1:
                raise ValueError('Chưa nhận diện được '+key+' tại '+old[:48])
            s=s.replace(old,new,1)
        if marker not in s:raise ValueError('Thiếu phần cập nhật trong '+key)
        stage(key,s)
    def source(name):return (files/name).read_text()

    controller=java+'controller/'
    admin=templates+'admin/'
    stage(java+'service/OrderDesk.java',source('OrderDesk.java'))
    stage(res+'static/assets/css/order-sections.css',source('order-sections.css'))
    stage(templates+'order-sections.html',source('order-sections.html'))
    stage(templates+'customer/orders.html',source('orders.html'))
    key=admin+'mens-customer-care.html'
    original=read(key)
    if 'order-sections :: rows' not in original:
        title='<h2>Đánh giá khách hàng</h2>'
        if original.count(title)!=1 or 'admin/refund-form :: settle' not in original:
            raise ValueError('Không nhận diện được trang đánh giá và đổi trả.')
        reviews=original.split('<section class="panel">',1)[0].replace('Đánh giá và trả hàng','Đánh giá khách hàng').replace('Đánh giá và đổi trả','Đánh giá khách hàng')
        reviews+='<section class="panel">'+original.split(title,1)[1]
        stage(admin+'reviews.html',reviews)
    elif 'moderate' not in read(controller+'MensAdminCareController.java') or 'danh-gia/' not in read(admin+'reviews.html'):
        raise ValueError('Thiếu trang quản lý đánh giá.')
    stage(key,source('mens-customer-care.html'))

    change(java+'service/MensCustomerCare.java','form.getFirst("resolution")',
        ('!hasRequest(o.id(),"RETURN");','!hasRequest(o.id(),"RETURN") && !hasRequest(o.id(),"EXCHANGE");'),
        ('if(reason==null || !RETURN_REASONS.containsKey(reason)) throw new IllegalArgumentException("Vui lòng chọn lý do trả hàng");',
         '''if(reason==null || !RETURN_REASONS.containsKey(reason)) throw new IllegalArgumentException("Vui lòng chọn lý do đổi trả");
        String kind=form.getFirst("resolution");
        if(kind==null) kind="RETURN";
        if(!"RETURN".equals(kind) && !"EXCHANGE".equals(kind))
            throw new IllegalArgumentException("Hình thức đổi trả không hợp lệ");'''),
        ('Chỉ yêu cầu trả hàng trong 3 ngày','Chỉ yêu cầu đổi trả trong 3 ngày'),
        ('''VALUES(?,'RETURN',?,?,'MOI',?)",order.id(),reason,detail,now());''',
         '''VALUES(?,?,?,?,'MOI',?)",order.id(),kind,reason,detail,now());'''),
        ('''var existing=jdbc.query("SELECT status FROM mens_care_requests WHERE id=? AND kind='RETURN' FOR UPDATE",
            (rs,n)->rs.getString(1),requestId);''',
         '''record State(String status,String kind) {}
        var existing=jdbc.query("SELECT status,kind FROM mens_care_requests WHERE id=? AND kind IN ('RETURN','EXCHANGE') FOR UPDATE",
            (rs,n)->new State(rs.getString(1),rs.getString(2)),requestId);'''),
        ('String current=existing.get(0);','''String current=existing.get(0).status();
        boolean exchange="EXCHANGE".equals(existing.get(0).kind());'''),
        ('case "CHAP_NHAN" -> "HOAN_THANH".equals(status);',
         '''case "CHAP_NHAN" -> (exchange?"DA_NHAN_HANG":"HOAN_THANH").equals(status);
            case "DA_NHAN_HANG" -> exchange && "HOAN_THANH".equals(status);'''),
        ("WHERE id=? AND kind='RETURN' AND status=?","WHERE id=? AND kind IN ('RETURN','EXCHANGE') AND status=?"),
        ('Không tìm thấy yêu cầu trả hàng','Không tìm thấy yêu cầu đổi trả'),
        ('Chuyển trạng thái trả hàng','Chuyển trạng thái đổi trả'))
    change(controller+'MensCustomerCareController.java','Đã ghi nhận yêu cầu đổi trả',
        ('Đã ghi nhận yêu cầu trả hàng','Đã ghi nhận yêu cầu đổi trả'))

    change(controller+'CustomerOrderController.java','desk.forCustomer(',
        ('public CustomerOrderController(CustomerAccountService','''private final com.example.mens_store.service.OrderDesk desk;
    public CustomerOrderController(com.example.mens_store.service.OrderDesk desk, CustomerAccountService'''),
        ('this.transferMemo = transferMemo;', 'this.desk = desk;\n        this.transferMemo = transferMemo;'),
        ('''public String list(Authentication auth, Model model) {
        model.addAttribute("orders", orders.forAccount(accountId(auth)));''',
         '''public String list(Authentication auth, Model model,
            @org.springframework.web.bind.annotation.RequestParam(defaultValue="mua") String nhom,
            @org.springframework.web.bind.annotation.RequestParam(defaultValue="1") int page) {
        model.addAttribute("desk",desk.forCustomer(accountId(auth),nhom,page));'''))

    change(controller+'MensAdminCareController.java','desk.forAdmin(',
        ('public MensAdminCareController(MensCustomerCare care){this.care=care;}',
         '''private final com.example.mens_store.service.OrderDesk desk;
    public MensAdminCareController(MensCustomerCare care,com.example.mens_store.service.OrderDesk desk){
        this.care=care;
        this.desk=desk;
    }

    @GetMapping({"/quan-tri/don-da-huy","/quan-tri/doi-tra"})
    public String list(jakarta.servlet.http.HttpServletRequest request,Model model,
                       @RequestParam(defaultValue="") String q,
                       @RequestParam(defaultValue="") String status,
                       @RequestParam(defaultValue="") String loai,
                       @RequestParam(defaultValue="1") int page){
        boolean cancelled=request.getServletPath().endsWith("/don-da-huy");
        model.addAttribute("base",cancelled?"/quan-tri/don-da-huy":"/quan-tri/doi-tra");
        model.addAttribute("heading",cancelled?"Đơn đã hủy":"Đổi trả");
        model.addAttribute("desk",desk.forAdmin(cancelled,q,status,loai,page));
        return "admin/mens-customer-care";
    }
    @GetMapping("/quan-tri/danh-gia")
    public String reviews(Model model){
        model.addAttribute("reviews",care.allReviews());
        return "admin/reviews";
    }'''),
        ('''public String index(Model model){
        model.addAttribute("requests",care.allRequests());
        model.addAttribute("reviews",care.allReviews());
        return "admin/mens-customer-care";''','''public String index(){
        return "redirect:/quan-tri/doi-tra";'''),
        ('Đã cập nhật yêu cầu trả hàng','Đã cập nhật yêu cầu đổi trả'),
        ('return "redirect:/quan-tri/ho-tro-khach-hang";\n    }\n    @PostMapping','return "redirect:/quan-tri/doi-tra";\n    }\n    @PostMapping'),
        ('return "redirect:/quan-tri/ho-tro-khach-hang";','return "redirect:/quan-tri/danh-gia";'))
    change(controller+'RefundController.java','redirect:/quan-tri/doi-tra',
        ('if("GET".equals(request.getMethod()))','if("GET".equals(request.getMethod()) && request.getServletPath().endsWith("/doi-tra"))'),
        ('redirect:/quan-tri/ho-tro-khach-hang','redirect:/quan-tri/doi-tra'))
    change(controller+'AdminOrderQueueController.java','PURCHASE_FILTER',
        ('        STATUSES.put("DA_HUY", "Đã hủy");',''),
        ('private final JdbcTemplate jdbc;', '''private static final String PURCHASE_FILTER=" WHERE trang_thai<>'DA_HUY' AND NOT EXISTS "
        +"(SELECT 1 FROM mens_care_requests req WHERE req.order_id=don_hang.don_hang_id AND req.kind IN ('RETURN','EXCHANGE'))";
    private final JdbcTemplate jdbc;'''),
        ('String active = STATUSES.containsKey(rawStatus)', '''if("DA_HUY".equals(rawStatus)){
            return "redirect:/quan-tri/don-da-huy?q="+org.springframework.web.util.UriUtils.encode(rawKeyword,java.nio.charset.StandardCharsets.UTF_8);
        }
        String active = STATUSES.containsKey(rawStatus)'''),
        ('AS total FROM don_hang GROUP BY trang_thai','AS total FROM don_hang"+PURCHASE_FILTER+" GROUP BY trang_thai'),
        ('new StringBuilder(" WHERE 1=1")','new StringBuilder(PURCHASE_FILTER)'))
    change(admin+'studio-nav.html','/quan-tri/don-da-huy',
        ('</i>Đơn hàng</a>','''</i>Đơn hàng</a>
<a th:href="@{/quan-tri/don-da-huy}"><i class="bi bi-x-circle"></i>Đơn đã hủy</a>
<a th:href="@{/quan-tri/doi-tra}"><i class="bi bi-arrow-repeat"></i>Đổi trả</a>'''),
        ('/quan-tri/ho-tro-khach-hang}"><i class="bi bi-arrow-repeat"></i>Đổi trả &amp; đánh giá',
         '/quan-tri/danh-gia}"><i class="bi bi-star"></i>Đánh giá'))
    change(admin+'order-queue.html','order-sections :: tabs',
        ('<div th:replace="~{fragments :: alerts}"></div>', '''<div th:replace="~{fragments :: alerts}"></div>
  <nav th:replace="~{order-sections :: tabs('mua',${@orderDesk.adminTotals()},true)}"></nav>'''))
    change(admin+'dashboard.html','/quan-tri/don-da-huy',
        ('''<a th:href="@{/quan-tri/don-hang(status='DA_HUY')}">''','''<a th:href="@{/quan-tri/doi-tra}">Đổi trả ↗</a>
    <a th:href="@{/quan-tri/don-da-huy}">'''))


    change(admin+'mens-order-detail.html','@orderDesk.kindName',
        ("r.kind() == 'RETURN' ? 'Yêu cầu trả hàng' : 'Khách đã hủy đơn'","@orderDesk.kindName(r.kind())"),
        ("r.kind()=='RETURN'","r.kind()!='CANCEL'"),
        ("'Lý do: ' + r.reason()","'Lý do: ' + @orderDesk.reasonName(r.kind(),r.reason())"),
        ("'Trạng thái xử lý: ' + r.status()","'Trạng thái xử lý: ' + @orderDesk.statusName(r.kind(),r.status())"),
        ('''<a class="link" th:href="@{/quan-tri/ho-tro-khach-hang}">Quản lý yêu cầu trả hàng</a>''',
         '''<a class="link" th:if="${order.status()=='DA_HUY'}" th:href="@{/quan-tri/don-da-huy(q=${order.code()})}">Xem đơn đã hủy</a>
        <a class="link" th:unless="${order.status()=='DA_HUY'}" th:href="@{/quan-tri/doi-tra(q=${order.code()})}">Xử lý đổi trả</a>'''))
    key=templates+'mens/customer-care.html'
    text=read(key)
    if 'name="resolution"' not in text:
        text=text.replace('trả hàng','đổi trả').replace('Trả hàng trong','Đổi trả trong')
        text=text.replace('<div th:replace="~{mens/return-lines :: choices}"></div>','''<label>Hình thức<select class="input" name="resolution" required>
          <option value="RETURN">Trả hàng</option>
          <option value="EXCHANGE">Đổi hàng</option>
        </select></label>
        <div th:replace="~{mens/return-lines :: choices}"></div>''')
        text=text.replace('Ghi rõ vấn đề với size, mẫu, màu hoặc tình trạng sản phẩm','Nêu vấn đề. Nếu muốn đổi, ghi rõ mẫu, màu và size cần đổi.')
        text=text.replace("r.kind() == 'RETURN' ? 'Trả hàng' : 'Hủy đơn'","@orderDesk.kindName(r.kind())")
        text=text.replace("r.kind()=='RETURN'","r.kind()!='CANCEL'")
        old=next(line for line in text.splitlines() if '<b th:text="${r.status()' in line)
        text=text.replace(old,'''      <b th:text="${@orderDesk.statusName(r.kind(),r.status())}"></b>
      <p th:text="${@orderDesk.reasonName(r.kind(),r.reason())}"></p>''')
        text=text.replace('Yêu cầu đổi trả phải được cửa hàng kiểm tra và xác nhận; gửi yêu cầu không đồng nghĩa đã hoàn tiền.', 'Cửa hàng sẽ kiểm tra yêu cầu trước khi đổi hàng hoặc hoàn tiền.')
        if 'name="resolution"' not in text or '@orderDesk.kindName' not in text:raise ValueError('Thiếu lựa chọn đổi trả')
        stage(key,text)
    for name in ('success.html','mens/tracking-detail.html'):
        key=templates+name
        stage(key,read(key).replace('yêu cầu trả hàng sau khi nhận','yêu cầu đổi trả sau khi nhận').replace('Hủy đơn / Trả hàng / Đánh giá','Hủy đơn / Đổi trả / Đánh giá'))


    # Show history first and only offer actions that apply to this order.
    key=templates+'mens/customer-care.html'
    text=read(key)
    if 'oc-care' not in text:
        intro=text.index('  <p class="muted">Bạn có thể yêu cầu')
        start=text.index('  <div th:replace="~{fragments :: alerts}',intro)
        history=text.index('  <section class="panel" th:if="${!careRequests.isEmpty()}">')
        end=text.index('</main>',history)
        cards=text[text.index('  <div class="mens-care-cards">',start):history]
        cards=cards.replace('class="mens-care-cards"','class="mens-care-cards oc-care"')
        for condition in ('canCancel',"careOrder.status()=='HOAN_TAT' and careRequests.isEmpty()","careOrder.status()=='HOAN_TAT'"):
            cards=cards.replace('<section class="panel">','<section class="panel" th:if="${'+condition+'}">',1)
        cards=cards.replace('<p class="mens-small">Cửa hàng sẽ kiểm tra', '''<p th:unless="${canReturn}" class="muted">Đơn này hiện không đủ điều kiện gửi yêu cầu đổi trả.</p>
      <p th:if="${canReturn}" class="mens-small">Cửa hàng sẽ kiểm tra''')
        stage(key,text[:intro]+'''  <link rel="stylesheet" th:href="@{/assets/css/order-sections.css(v=1312)}">
  <p class="muted" th:text="${orderStatusText}"></p>
  <a th:unless="${guestCare}" class="oc-button" th:href="@{/tai-khoan/don-hang(nhom=${careOrder.status()=='DA_HUY'?'huy':(careRequests.isEmpty()?'mua':'doi-tra')})}">Đơn hàng của tôi</a>
  <div th:replace="~{fragments :: alerts}"></div>
'''+text[history:end]+cards+text[end:])

