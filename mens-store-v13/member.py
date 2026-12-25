"""Customer landing page, purchase shortcuts and personal details for the V13/V14 shop."""
import re


def prepare(root,changes,here,java,res):
    templates=res+'templates/'
    files=here/'member'
    def read(key):
        path=root/key
        if path.resolve()!=path or not path.is_file():
            raise ValueError('Thiếu tệp giao diện tài khoản '+key)
        return changes.get(key,path.read_bytes()).decode()
    def stage(key,s):
        path=root/key
        if path.resolve()!=path or (path.exists() and not path.is_file()):
            raise ValueError('Đường dẫn không an toàn '+key)
        data=s.encode()
        if path.is_file() and data==path.read_bytes():changes.pop(key,None)
        else:changes[key]=data
    def replace(s,old,new):
        if s.count(old)!=1:raise ValueError('Chưa nhận diện được phần tài khoản '+old[:52])
        return s.replace(old,new,1)
    def sub(s,pattern,replacement):
        s,n=re.subn(pattern,lambda match:replacement,s,flags=re.S)
        if n!=1:raise ValueError('Chưa nhận diện được đoạn giao diện '+pattern[:48])
        return s

    # Change only the two landing URLs. Keep role checks, session handling and CSRF intact.
    sec=java+'config/SecurityConfig.java'
    s=read(sec)
    target='admin ? "/quan-tri" : "/"'
    if target not in s:
        s=sub(s,r'admin\s*\?\s*"/quan-tri"\s*:\s*"/tai-khoan"',target)
        stage(sec,s)
    def parameter(kind,default):
        m=re.search(r'\.'+kind+r'Parameter\(\s*"(\w+)"\s*\)',s)
        return m.group(1) if m else default
    user=parameter('username','username')
    password=parameter('password','password')
    phone=user.lower() in ('sodienthoai','phone')
    controller=java+'controller/CustomerAccountController.java'
    c=read(controller)
    landing='isCustomer(authentication) ? "redirect:/" : "customer/login"'
    if landing not in c:
        stage(controller,replace(c,'isCustomer(authentication) ? "redirect:/tai-khoan" : "customer/login"',landing))

    routes=''.join(p.read_text() for p in (root/java/'controller').glob('*.java'))
    avatar='"/tai-khoan/anh-dai-dien.png"' in routes
    rewards='"/tai-khoan/diem-thuong"' in routes
    edit=(root/java/'controller/AccountEditController.java').is_file()
    for name in ['ContactMail','ContactCodes','ContactChangeService','ContactChangeController']:
        folder='controller/' if name.endswith('Controller') else 'service/'
        stage(java+folder+name+'.java',(files/(name+'.java')).read_text())
    stage(templates+'customer/contact-change.html',(files/'contact-change.html').read_text())
    stage('src/test/java/com/example/mens_store/service/ContactCodesTest.java',(files/'ContactCodesTest.java').read_text())
    for ext in ('css','js'):
        stage(res+'static/assets/'+ext+'/member.'+ext,(files/('member.'+ext)).read_text())
    shared=(files/'member.html').read_text()
    shared=shared.replace('<!--AVATAR-->','''<img th:src="@{/tai-khoan/anh-dai-dien.png}" alt="" onerror="this.remove()">''' if avatar else '')
    shared=shared.replace('<!--REWARDS-->','''<a th:href="@{/tai-khoan/diem-thuong}"><svg th:replace="~{member :: icon('gift')}"></svg>Điểm thưởng</a>''' if rewards else '')
    stage(templates+'member.html',shared)
    profile=(files/'profile.html').read_text()
    profile=profile.replace('<!--EDIT-->','''<a class="mc-edit" th:href="@{/tai-khoan/chinh-sua}"><svg th:replace="~{member :: icon('pen')}"></svg>Chỉnh sửa</a>''' if edit else '')
    profile=profile.replace('<!--PHOTO-->','''<a th:href="@{/tai-khoan/anh-dai-dien}" aria-label="Đổi ảnh đại diện" title="Đổi ảnh đại diện"><svg th:replace="~{member :: icon('photo')}"></svg></a>''' if avatar else '')
    change='/tai-khoan/doi-mat-khau' if edit else '/tai-khoan/quen-mat-khau'
    profile=profile.replace('<!--PASSWORD-->','''<a class="mc-lock" th:href="@{CHANGE}"><svg th:replace="~{member :: icon('lock')}"></svg>Đổi mật khẩu<svg th:replace="~{member :: icon('right')}"></svg></a>'''.replace('CHANGE',change))
    stage(templates+'customer/profile.html',profile)
    login=(files/'login.html').read_text().replace('LOGIN_FIELD',user).replace('PASSWORD_FIELD',password)
    login=login.replace('LOGIN_LABEL','Số điện thoại' if phone else 'Email').replace('LOGIN_TYPE','tel' if phone else 'email')
    stage(templates+'customer/login.html',login.replace('LOGIN_HINT','Số điện thoại đã đăng ký' if phone else 'ban@example.com'))

    common=templates+'fragments.html'
    home=templates+'home.mens.html'
    assets='<th:block th:replace="~{member :: assets}"></th:block>'
    signed='${customerLoggedIn and !adminLoggedIn}'
    s=read(common)
    if 'member :: bar' not in s:
        s=replace(s,'</head>','    '+assets+'\n</head>')
        s=replace(s,'<header th:fragment="header" class="store-header">','''<header th:fragment="header" class="store-header">
    <th:block th:if="SIGNED"><div th:replace="~{member :: bar}"></div></th:block>
    <th:block th:unless="SIGNED">'''.replace('SIGNED',signed))
        s=replace(s,'</header>','    </th:block>\n</header>')
        stage(common,s)

    # On V14 the navbar is a shared fragment. V13 keeps it directly on the homepage.
    key=common if 'fragments :: homeHeader' in read(home) else home
    s=read(key)
    if 'member :: tools(true)' not in s:
        s=sub(s,r'<a class="account-open"\s+th:if="\$\{customerLoggedIn\}"[^>]*>.*?</a>',
              '<th:block th:if="'+signed+'"><div th:replace="~{member :: tools(true)}"></div></th:block>')
        s=replace(s,'<button type="button" class="cart-open" id="openCartButton"',
                  '<button th:unless="'+signed+'" type="button" class="cart-open" id="openCartButton"')
        s=s.replace('id="accountButtonLabel">Tài khoản','id="accountButtonLabel">Đăng nhập')
        s=re.sub(r'(<li class="nav-item")>(?=\s*<a class="nav-link"[^>]*>Sản phẩm</a>)',
                 lambda m:m.group(1)+' th:unless="'+signed+'">',s)
        stage(key,s)

    s=read(home)
    if 'member :: assets' not in s:
        s=replace(s,'</head>','    '+assets+'\n</head>')
        s=replace(s,'<div class="account-modal" id="accountModal"','<div th:unless="${customerLoggedIn or adminLoggedIn}" class="account-modal" id="accountModal"')
        s=sub(s,r'<h5 [^>]*id="accountModalTitle"[^>]*>.*?</h5>\s*<p>.*?</p>',
              '<h2 id="accountModalTitle">Đăng nhập</h2>')
        s=sub(s,r'<div class="account-switch"[^>]*>.*?</div>','')
        s=replace(s,'>ĐĂNG NHẬP</button>','''>Đăng nhập</button>
                    <p class="mc-switch">Chưa có tài khoản? <button type="button" data-account-view="register">Đăng ký</button></p>''')
        s=replace(s,'>TẠO TÀI KHOẢN</button>','''>Tạo tài khoản</button>
                    <p class="mc-switch">Đã có tài khoản? <button type="button" data-account-view="login">Đăng nhập</button></p>''')
        s=s.replace('Email (Gmail)','Email').replace('Nhập email đã đăng ký','ban@example.com')
        if phone and 'id="loginEmail"' in s:
            s=sub(s,r'<label [^>]*for="loginEmail".*?<input [^>]*id="loginEmail"[^>]*>',
                  '<label class="form-label" for="loginEmail">Số điện thoại</label>\n                        <input class="form-control" id="loginEmail" type="tel" name="'+user+'" autocomplete="username" required>')
        s=sub(s,r"document\.querySelectorAll\('\[data-account-view\]'\)\.forEach\(button => \{.*?\}\);",
              """document.getElementById('accountModalTitle').textContent = view === 'register' ? 'Tạo tài khoản' : 'Đăng nhập';""")
        s=replace(s,"button.addEventListener('click', () => setView(button.dataset.accountView));",
                  """button.addEventListener('click', () => {
            hideNotices();
            setView(button.dataset.accountView);
            modal.scrollTop = 0;
            modal.querySelector('form:not([hidden]) input:not([type=hidden])')?.focus({preventScroll:true});
        });""")
        s=s.replace('if (pendingNotice) {\n        openModal();','''if (pendingNotice?.id === 'logoutFeedback') {
        url.searchParams.delete('logout');
        window.history.replaceState({}, document.title, url.pathname + url.search + url.hash);
        pendingNotice = null;
    } else if (pendingNotice) {
        openModal();''')
        stage(home,s)
