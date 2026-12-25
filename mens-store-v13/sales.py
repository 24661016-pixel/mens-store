"""Upgrade the order-care module where it is installed. Preserve the other V14 screens."""


def prepare(root,changes,here,java,res):
    care=java+'service/MensCustomerCare.java'
    if not (root/care).is_file():
        return  # The original starter project has no order-care or guest tracking module.
    templates=res+'templates/'
    files=here/'sales'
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
        if marker in s or (key in (templates+'admin/mens-customer-care.html',templates+'customer/orders.html')
                            and 'order-sections :: rows' in s):return
        for old,new in edits:
            if not s.count(old)==1:
                raise ValueError('Chưa nhận diện được '+key+' tại '+old[:48])
            s=s.replace(old,new,1)
        if marker not in s:raise ValueError('Thiếu phần cập nhật trong '+key)
        stage(key,s)
    def source(name):return (files/name).read_text()
    sized=(root/java/'config/SizeSchema.java').is_file() or 'kich_co' in read(java+'repository/OrderRepository.java')
    size='l.kich_co' if sized else "''"
    repository=source('ReceiptRepository.java').replace('/*RECEIPT_SIZE*/',size)
    repository=repository.replace('/*EVENTS*/false','true')
    stage(java+'repository/ReceiptRepository.java',repository)
    stage(java+'service/ReturnItems.java',source('ReturnItems.java').replace('l.kich_co',size))
    stage('src/test/java/com/example/mens_store/service/ReturnItemsTest.java',source('ReturnItemsTest.java'))
    stage(java+'controller/InvoiceController.java',source('InvoiceController.java').replace('l.kich_co',size))
    stage(templates+'admin/receipts.html',source('receipts.html'))
    stage(templates+'mens/invoice.html',source('invoice.html'))
    stage(templates+'mens/return-lines.html',source('return-lines.html'))
    stage(res+'static/assets/studio/sales.css',source('sales.css'))
    stage(res+'static/assets/js/invoice.js',source('invoice.js'))
    change(templates+'admin/studio-layout.html','studio/sales.css',('</head>','  <link rel="stylesheet" th:href="@{/assets/studio/sales.css(v=139)}">\n</head>'))
    ledger='<section th:replace="~{admin/receipts :: ledger}"></section>'
    key=templates+'admin/revenue.html'
    change(key,'href="#receipts"',(ledger,''),('<div class="rev-main">',ledger+'\n    <div class="rev-main">'),
        ('<a class="btn" th:href="@{${window.purchases()}}"','<a class="btn" href="#receipts">Theo khách hàng</a>\n      <a class="btn" th:href="@{${window.purchases()}}"'),
        ('Số lượng bán giữ nguyên vì yêu cầu trả hàng chỉ lưu ở cấp đơn.', 'Số lượng bán là số món trước khi trả. Xem từng món khách yêu cầu trả trong bảng doanh thu theo khách hàng.'))
    key=templates+'admin/customers.html'
    s=read(key)
    if 'doanh-thu#receipts' not in s:
        start=s.index('<details class="panel member-fold"><summary>10 khách mua nhiều nhất')
        end=s.index('</details>',start)+len('</details>')
        stage(key,s[:start]+'''<p><a class="link" th:href="@{/quan-tri/doanh-thu#receipts(type='month',month=${memberMonth})}">Doanh thu theo khách hàng trong tháng →</a></p>'''+s[end:])

    form='org.springframework.util.MultiValueMap<String,String> form'
    change(care,'ReturnItems.record(',('public boolean canReturn(CareOrder o) {\n        if (!"HOAN_TAT".equals(o.status())) return false;',
        'public LocalDateTime delivery(CareOrder o) {\n        if (!"HOAN_TAT".equals(o.status())) return null;'),
        ('''        LocalDateTime delivered=deliveredRows.isEmpty()?null:deliveredRows.get(0);
        return delivered!=null && !delivered.isAfter(now()) && !delivered.plusDays(7).isBefore(now())''',
         '''        return deliveredRows.isEmpty()?null:deliveredRows.get(0);
    }
    public LocalDateTime deadline(CareOrder o) {
        var delivered=delivery(o);
        return delivered==null?null:delivered.plusDays(ReturnItems.DAYS);
    }
    public boolean canReturn(CareOrder o) {
        return ReturnItems.eligible(delivery(o),now())'''),
        ('requestReturn(String code,Long accountId,String token,String reason,String details)',
         'requestReturn(String code,Long accountId,String token,String reason,String details,'+form+')'),
        ('trong 7 ngày','trong 3 ngày'),
        ("'RETURN',?,?,'MOI',?)\",order.id(),reason,detail,now());",
         "'RETURN',?,?,'MOI',?)\",order.id(),reason,detail,now());\n        ReturnItems.record(jdbc,order.id(),form);"))
    controller=java+'controller/MensCustomerCareController.java'
    s=read(controller)
    if 'care.deadline(order)' not in s:
        s=s.replace('model.addAttribute("canReturn",care.canReturn(order));','''model.addAttribute("canReturn",care.canReturn(order));
            model.addAttribute("deadline",care.deadline(order));''')
        s=s.replace('long productId,int rating){','long productId,int rating,'+form+'){')
        s=s.replace('requestReturn(code,account,token,reason,details);','requestReturn(code,account,token,reason,details,form);')
        s=s.replace('int rating,RedirectAttributes flash){','int rating,@RequestParam '+form+',RedirectAttributes flash){')
        s=s.replace('reason,details,productId,rating);','reason,details,productId,rating,form);')
        if s.count(form)!=3 or s.count('rating,form);')!=2 or 'details,form);' not in s:raise ValueError('Thiếu biểu mẫu trả hàng')
        stage(controller,s)
    history='''<th:block th:if="${r.kind()=='RETURN'}"><div th:replace="~{mens/return-lines :: list(${@returnItems.forOrder(r.orderId())})}"></div></th:block>'''
    change(templates+'mens/customer-care.html','return-lines :: choices',
        ('<p th:if="${!canReturn}" class="muted">Tạo yêu cầu trong 7 ngày kể từ khi giao thành công; mỗi đơn một yêu cầu. Đơn chưa giao hoặc quá hạn chưa đủ điều kiện.</p>',
         '''<p class="muted">Trả hàng trong 3 ngày từ lúc giao thành công. Mỗi đơn được gửi một yêu cầu.</p>
      <p th:if="${deadline!=null}" th:text="${'Hạn gửi: '+#temporals.format(deadline,'dd/MM/yyyy HH:mm:ss')}"></p>'''),
        ('<label>Lý do trả hàng','''<div th:replace="~{mens/return-lines :: choices}"></div>
        <label>Lý do trả hàng'''),
        ('<b th:text="${r.status()}"></b>',history+'''
      <b th:text="${r.status()=='MOI'?'Chờ kiểm tra':(r.status()=='DANG_XU_LY'?'Đang xử lý':(r.status()=='CHAP_NHAN'?'Đã duyệt':(r.status()=='TU_CHOI'?'Đã từ chối':'Đã xử lý')))}"></b>'''))
    change(templates+'admin/mens-customer-care.html','return-lines :: list',
        ('<tbody><tr th:each="r : ${requests}">','<tbody th:with="itemsByOrder=${@returnItems.forOrders(requests.![orderId()])}"><tr th:each="r : ${requests}">'),
        ('<td th:text="${r.details()}"></td>','''<td><span th:text="${r.details()}"></span><th:block th:if="${r.kind()=='RETURN'}"><div th:replace="~{mens/return-lines :: list(${itemsByOrder[r.orderId()]})}"></div></th:block></td>'''))
    active="order.paymentStatus()=='DA_THANH_TOAN' and order.status()!='DA_HUY'"
    change(templates+'admin/mens-order-detail.html','return-lines :: list',
        ('<span class="mens-state"', '''<a class="sl-export" th:if="${'''+active+'''}" th:href="@{/quan-tri/hoa-don/{code}(code=${order.code()})}">Xuất hóa đơn</a>
    <span class="mens-state"'''),
        ('''<p th:text="${'Lý do: ' + r.reason()}"></p>''',history+'''<p th:text="${'Lý do: ' + r.reason()}"></p>'''))
    needle='Hủy / Trả hàng / Đánh giá</a>'
    change(templates+'customer/orders.html','/hoa-don', (needle,needle+'''
          <a class="link" style="display:block;margin-top:8px" th:if="${o.paymentStatus()=='DA_THANH_TOAN' and o.status()!='DA_HUY'}" th:href="@{/tai-khoan/don-hang/{code}/hoa-don(code=${o.code()})}">Xuất hóa đơn</a>'''))
    change(templates+'success.html','/hoa-don',('<h2>Theo dõi vận chuyển</h2>', '''<a class="btn btn-outline" th:if="${'''+active+'''}" th:href="@{/theo-doi/{code}/{key}/hoa-don(code=${order.code()},key=${@mensCommerce.trackingToken(order.code())})}">Xuất hóa đơn</a>
    <h2>Theo dõi vận chuyển</h2>'''))
    change(templates+'success.html','guest-care-entry',
            ('<a class="btn btn-outline" th:href="@{/tai-khoan/don-hang/{code}/cham-soc', '''<a class="btn btn-outline guest-care-entry" th:unless="${customerLoggedIn}" th:href="@{/theo-doi/{code}/{key}/cham-soc(code=${order.code()},key=${@mensCommerce.trackingToken(order.code())})}">Quản lý yêu cầu đơn hàng</a>
    <a class="btn btn-outline" th:if="${customerLoggedIn}" th:href="@{/tai-khoan/don-hang/{code}/cham-soc'''))
    change(templates+'mens/tracking-detail.html','/hoa-don',('</main>', '''  <a class="btn btn-outline" th:if="${@invoiceController.available(shipment.code())}" th:href="@{/theo-doi/{code}/{key}/hoa-don(code=${shipment.code()},key=${trackingKey})}">Xuất hóa đơn</a>
</main>'''))
