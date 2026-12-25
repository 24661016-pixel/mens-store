"""python3 test_update.py /path/to/mens-store (all tests run on a temporary copy)."""
import hashlib
from pathlib import Path
import shutil, sys, tempfile, unittest
from unittest.mock import patch
import install
import finder as lookup
import re

APP=Path(sys.argv.pop(1)).resolve()
MEMBER_FILES={install.T+n for n in ('fragments.html','home.mens.html','customer/profile.html','customer/login.html','member.html')}
MEMBER_FILES.update(install.RES+'static/assets/'+n for n in ('js/member.js','css/member.css'))
MEMBER_FILES.update(install.JAVA+n for n in ('config/SecurityConfig.java','controller/CustomerAccountController.java'))
MEMBER_FILES.update(install.JAVA+n for n in ('service/ContactChangeService.java','service/ContactCodes.java',
        'service/ContactMail.java','controller/ContactChangeController.java','service/ReturnItems.java',
        'controller/InvoiceController.java','repository/ReceiptRepository.java','service/MensCustomerCare.java',
        'controller/MensCustomerCareController.java'))
MEMBER_FILES.update(install.T+n for n in ('customer/contact-change.html','customer/orders.html','success.html',
        'admin/mens-customer-care.html','admin/mens-order-detail.html','admin/receipts.html','admin/revenue.html',
        'admin/studio-layout.html','admin/customers.html','mens/return-lines.html','mens/customer-care.html',
        'mens/tracking-detail.html','mens/invoice.html'))
MEMBER_FILES.update(install.RES+'static/assets/'+n for n in ('js/invoice.js','studio/sales.css'))
MEMBER_FILES.update('src/test/java/com/example/mens_store/service/'+n for n in ('ContactCodesTest.java','ReturnItemsTest.java'))

MEMBER_FILES.update(install.JAVA+n for n in ('controller/AdminController.java','controller/MensSizeInventoryController.java',
        'controller/StockWatchController.java','service/AiAnalysisService.java','service/StockAdvisor.java',
        'repository/AdminAnalyticsRepository.java'))
MEMBER_FILES.update(install.T+'admin/'+n+'.html' for n in ('ai','dashboard','product-form','products',
        'size-inventory-edit','size-inventory','stock-intake','stock-watch','studio-nav'))
MEMBER_FILES.update(install.RES+'static/assets/'+n for n in ('studio/stock-watch.css','studio/stock-watch.js','js/size-inventory.js'))
MEMBER_FILES.add('src/test/java/com/example/mens_store/service/StockAdvisorTest.java')

MEMBER_FILES.update(install.JAVA+n for n in ('controller/PasswordResetController.java','model/ResetPasswordForm.java',
        'service/PasswordResetService.java','service/PasswordResetMailer.java','service/PasswordResetRateLimiter.java'))
MEMBER_FILES.update(install.T+'customer/'+n+'.html' for n in ('forgot-password','reset-code','reset-password','register'))
MEMBER_FILES.update((install.RES+'static/assets/css/recovery.css',install.RES+'application.properties',
                    'src/test/java/com/example/mens_store/service/PasswordResetServiceTest.java','cau-hinh-gmail.py'))

MEMBER_FILES.update(install.JAVA+n for n in ('service/OrderDesk.java','controller/AdminOrderQueueController.java',
        'controller/CustomerOrderController.java','controller/MensAdminCareController.java','controller/RefundController.java'))
MEMBER_FILES.update(install.T+n for n in ('admin/reviews.html','admin/order-queue.html','admin/studio-nav.html','order-sections.html'))
MEMBER_FILES.add(install.RES+'static/assets/css/order-sections.css')

def fingerprint(app):
    return {str(p.relative_to(app)):hashlib.sha256(p.read_bytes()).hexdigest()
        for p in app.rglob('*') if p.is_file()}

class UpdateTests(unittest.TestCase):
    def setUp(self):
        temp=tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.home=Path(temp.name)
        self.app=self.home/'app'
        shutil.copytree(APP/'src',self.app/'src')
        shutil.copy2(APP/'pom.xml',self.app/'pom.xml')
        (self.app/'.env').write_text('TEST_ONLY=unchanged\n')
        (self.app/'compose.yaml').write_text('services: {}\n')
        self.before=fingerprint(self.app)
        self.paged=lookup.paged_store(self.app,install.JAVA)

    def shop(self):
        paths=fingerprint(self.app)
        finder={install.T+'products.html',install.T+'product-search.html',
                install.RES+'static/assets/js/product-search.js',install.RES+'static/assets/css/product-search.css',
                install.RES+'static/assets/js/home-store.js',install.JAVA+'controller/ShopController.java'}
        finder.update(MEMBER_FILES)
        return {k:v for k,v in paths.items() if k not in finder and (
                (k.startswith(install.T) and not k.startswith(install.T+'admin/') and k not in (install.T+'login.html',install.T+'home.mens.html'))
                or (k.startswith(install.RES+'static/') and not k.startswith(install.A))
                or k.endswith(('/OrderService.java','/BankTransferService.java','/MensTransferMemo.java','/VietQrLocalRenderer.java')))}

    def test_product_search(self):
        with patch.object(Path,'home',return_value=self.home):
            install.install(self.app,install.plan(self.app))
        tmpl=self.app/install.T
        header=tmpl/('fragments.html' if self.paged else 'home.mens.html')
        self.assertEqual(1,header.read_text().count('class="ms-quick-search"'))
        catalog=(tmpl/'products.html').read_text()
        self.assertIn('product-search :: field(${searchChoices},${query})',catalog)
        self.assertIn('sap_xep=${sort}',catalog)
        self.assertIn('name="q"',(tmpl/'product-search.html').read_text())
        controller=(self.app/install.JAVA/'controller/ShopController.java').read_text()
        if self.paged:
            self.assertEqual(1,controller.count('ProductSearch.page(choices, term, min, max, order, page)'))
            self.assertIn('catalog.related(',controller)
            self.assertIn('catalog.browse(false, term, category, min, max, order, page)',controller)
            self.assertIn('result.totalElements',catalog)
            self.assertIn('result.hasNext()',catalog)
            self.assertIn('sap_xep=${sort},min=${min},max=${max}',catalog)
            self.assertIn('fragments :: homeHeader',(tmpl/'home.mens.html').read_text())
            self.assertIn('th:fragment="homeMenu"',header.read_text())
        else:
            self.assertEqual(1,controller.count('ProductSearch.filter(choices, q)'))
            self.assertIn('shop.search(category, null, sort)',controller)
        self.assertIn('shop.allActive()',controller)
        self.assertEqual((self.app/install.JAVA/'service/ProductSearch.java').read_bytes(),
                         (install.HERE/'java/service/ProductSearch.java').read_bytes())
        assets=self.app/install.RES/'static/assets'
        for ext in ('js','css'):
            file='product-search.'+ext
            self.assertEqual((assets/ext/file).read_bytes(),(install.HERE/'search'/file).read_bytes())
        self.assertEqual(1,(assets/'js/home-store.js').read_text().count('matchesProduct?.('))

    def test_customer_landing_and_shortcuts(self):
        changes=install.plan(self.app)
        with patch.object(Path,'home',return_value=self.home):
            install.install(self.app,changes)
        sec=(self.app/install.JAVA/'config/SecurityConfig.java').read_text()
        self.assertIn('admin ? "/quan-tri" : "/"',sec)
        self.assertIn('logoutUrl("/dang-xuat")',sec)
        controller=(self.app/install.JAVA/'controller/CustomerAccountController.java').read_text()
        self.assertIn('isCustomer(authentication) ? "redirect:/" : "customer/login"',controller)
        tmpl=self.app/install.T
        shared=(tmpl/'member.html').read_text()
        for path in ('/san-pham','/tai-khoan/don-hang','/gio-hang','/tai-khoan','/dang-xuat'):
            self.assertIn('@{'+path+'}',shared)
        self.assertIn('th:action="@{/dang-xuat}" method="post"',shared)
        self.assertIn('cartCountBadge',shared)
        home=(tmpl/'home.mens.html').read_text()
        self.assertNotIn('role="tablist"',home)
        self.assertIn('data-account-view="register"',home)
        self.assertEqual(1,(home+(tmpl/'fragments.html').read_text()).count('member :: tools(true)'))
        profile=(tmpl/'customer/profile.html').read_text()
        self.assertIn('class="mc-start" th:href="@{/}"',shared)
        self.assertIn('/tai-khoan/doi-email', profile)
        self.assertIn('/tai-khoan/doi-so-dien-thoai', profile)
        self.assertNotIn('/gio-hang',profile)
        self.assertNotIn('/don-hang',profile)
        if self.paged:
            self.assertIn('/tai-khoan/chinh-sua',profile)
            self.assertIn('/tai-khoan/doi-mat-khau',profile)
            self.assertIn('/tai-khoan/anh-dai-dien',profile)
            for name in ('config/SecurityConfig.java','controller/CustomerAccountController.java'):
                path=install.JAVA+name
                original=(APP/path).read_text()
                expected=original.replace('admin ? "/quan-tri" : "/tai-khoan"','admin ? "/quan-tri" : "/"').replace(
                  'isCustomer(authentication) ? "redirect:/tai-khoan" : "customer/login"', 'isCustomer(authentication) ? "redirect:/" : "customer/login"')
                self.assertEqual(expected,(self.app/path).read_text())

    def test_invoices_returns_and_customer_ledger(self):
        if not (self.app/install.JAVA/'service/MensCustomerCare.java').is_file():
            self.skipTest('Phiên bản chưa cài module hỗ trợ đơn hàng')
        with patch.object(Path,'home',return_value=self.home):
            install.install(self.app,install.plan(self.app))
        tmpl=self.app/install.T
        ledger=(tmpl/'admin/receipts.html').read_text()
        self.assertEqual(1,ledger.count('<table'))
        self.assertIn('Sản phẩm trả',ledger)
        self.assertIn('return-lines :: choices',(tmpl/'mens/customer-care.html').read_text())
        self.assertIn('trong 3 ngày',(tmpl/'mens/customer-care.html').read_text())
        self.assertIn('Tải PDF',(tmpl/'mens/invoice.html').read_text())
        self.assertIn('ReturnItems.record(', (self.app/install.JAVA/'service/MensCustomerCare.java').read_text())
        self.assertNotIn('plusDays(7)',(self.app/install.JAVA/'service/MensCustomerCare.java').read_text())
        for f in ('admin/mens-order-detail.html','customer/orders.html','success.html','mens/tracking-detail.html'):
            view=(tmpl/f).read_text()
            if 'order-sections :: rows' in view:view+=(tmpl/'order-sections.html').read_text()
            self.assertIn('/hoa-don',view)

    def test_order_sections(self):
        if not (self.app/install.JAVA/'service/StoreIntelligence.java').is_file():
            self.skipTest('Bản cơ sở không có V14')
        with patch.object(Path,'home',return_value=self.home):
            install.install(self.app,install.plan(self.app))
        views=self.app/install.T
        java=self.app/install.JAVA
        for path in ('/quan-tri/don-da-huy','/quan-tri/doi-tra','/quan-tri/danh-gia'):
            self.assertEqual(1,(views/'admin/studio-nav.html').read_text().count(path))
        self.assertIn('desk.forCustomer(accountId(auth)',(java/'controller/CustomerOrderController.java').read_text())
        self.assertIn('d.tai_khoan_id=:account',(java/'service/OrderDesk.java').read_text())
        self.assertIn('admin/refund-form :: settle',(views/'admin/mens-customer-care.html').read_text())
        self.assertIn('name="resolution"',(views/'mens/customer-care.html').read_text())
        self.assertIn('!hasRequest(o.id(),"EXCHANGE")',(java/'service/MensCustomerCare.java').read_text())
        self.assertIn("r.kind='RETURN'",(java/'service/RefundService.java').read_text())
        self.assertIn('danh-gia/',(views/'admin/reviews.html').read_text())
        self.assertNotIn('danh-gia/',(views/'admin/mens-customer-care.html').read_text())
        self.assertEqual({},install.plan(self.app))

    def test_stock_watch(self):
        if not (self.app/install.JAVA/'service/StoreIntelligence.java').is_file():
            self.skipTest('Starter project without the AI report')
        with patch.object(Path,'home',return_value=self.home):
            install.install(self.app,install.plan(self.app))
        views=self.app/install.T/'admin'
        for name in ('ai','dashboard','products'):
            self.assertEqual(1,(views/(name+'.html')).read_text().count('admin/stock-watch ::'))
        layout=(views/'studio-layout.html').read_text()
        for name in ('stock-watch.css','stock-watch.js'):
            self.assertEqual(1,layout.count(name))
        panel=(views/'stock-watch.html').read_text()
        self.assertNotIn('admin/studio-nav :: shell',panel)  # Embedded panel, uses the enclosing page menu.
        self.assertIn('snapshot_total',panel)
        self.assertIn('snapshot_managed',panel)
        self.assertIn("'snapshot_'+v.code()",panel)
        self.assertIn('th:action="@{/quan-tri/canh-bao-kho/{id}/luu',panel)
        self.assertIn('guard.apply(', (self.app/install.JAVA/'controller/StockWatchController.java').read_text())
        self.assertIn('stockAdvisor.browse(', (self.app/install.JAVA/'controller/AdminController.java').read_text())
        self.assertIn('s.quantity() lt 10',(views/'size-inventory.html').read_text())
        self.assertIn('iw-low-card',(self.app/install.RES/'static/assets/js/size-inventory.js').read_text())

    def test_recovery(self):
        with patch.object(Path,'home',return_value=self.home):
            install.install(self.app,install.plan(self.app))
        t=self.app/install.T/'customer'
        self.assertIn('/tai-khoan/quen-mat-khau',(t/'login.html').read_text())
        self.assertIn('Gửi mã xác nhận',(t/'forgot-password.html').read_text())
        self.assertIn('one-time-code',(t/'reset-code.html').read_text())
        self.assertNotIn('token',(t/'reset-password.html').read_text())
        self.assertIn('step=verify',(self.app/install.JAVA/'controller/PasswordResetController.java').read_text())
        self.assertIn('getpass.getpass(', (self.app/'cau-hinh-gmail.py').read_text())
        self.assertEqual((self.app/'.env').read_text(),'TEST_ONLY=unchanged\n')

    def test_install_twice(self):
        original=self.shop()
        with patch.object(Path,'home',return_value=self.home):
            install.install(self.app,install.plan(self.app))
        self.assertEqual(install.plan(self.app),{})
        self.assertEqual(original,self.shop())
        after=fingerprint(self.app)
        if self.paged:
            allowed={install.T+n for n in ('home.mens.html','products.html','fragments.html','product-search.html')}
            allowed.update(install.RES+'static/assets/'+n for n in ('js/home-store.js','js/product-search.js','css/product-search.css'))
            allowed.update([install.JAVA+'controller/ShopController.java',install.JAVA+'service/ProductSearch.java',
                            'src/test/java/com/example/mens_store/service/ProductSearchTest.java'])
            allowed.update(MEMBER_FILES)
            self.assertFalse({k for k in self.before.keys()|after.keys() if self.before.get(k)!=after.get(k)}-allowed)
        for path,digest in self.before.items():
            if path in ('.env','compose.yaml') or path.endswith(('VietQrLocalRenderer.java','BankTransferService.java','MensTransferMemo.java','OrderService.java')):
                self.assertEqual(after[path],digest)
        tmpl=self.app/install.T
        self.assertIn('collection-133.css(v=134)',(tmpl/'home.mens.html').read_text())
        if (tmpl/'admin/mens-customer-care.html').is_file():
            self.assertEqual(1,(tmpl/'admin/mens-customer-care.html').read_text().count('admin/refund-form :: settle'))
        self.assertIn('MENS_HOME_133' ,(tmpl/'home.mens.html').read_text())
        self.assertIn('access-133.css',(tmpl/'login.html').read_text())
        self.assertIn('admin/receipts :: ledger',(tmpl/'admin/revenue.html').read_text())
        self.assertIn('window.excel()', (tmpl/'admin/revenue.html').read_text())
        self.assertIn('window.excel()', (tmpl/'admin/purchases.html').read_text())
        self.assertIn('/quan-tri/nhap-hang', (tmpl/'admin/studio-nav.html').read_text())
        self.assertIn('/quan-tri/bao-cao', (tmpl/'admin/studio-nav.html').read_text())
        self.assertIn('profit.js', (tmpl/'admin/profit.html').read_text())
        for asset in ('profit.xlsx','profit-sample.tsv'):
            self.assertEqual((self.app/install.RES/'reports'/asset).read_bytes(),(install.HERE/asset).read_bytes())
            self.assertFalse((self.app/install.RES/'static/reports'/asset).exists())
        self.assertIn('purchases.css', (tmpl/'admin/studio-layout.html').read_text())
        self.assertIn('purchases.js', (tmpl/'admin/purchases.html').read_text())
        self.assertEqual((self.app/install.RES/'reports/store.xlsx').read_bytes(),(install.HERE/'report.xlsx').read_bytes())
        self.assertFalse((self.app/install.RES/'static/reports/store.xlsx').exists())
        for page in (tmpl/'admin').glob('*.html'):
            if page.name in ('nav.html','studio-nav.html','studio-layout.html','stock-watch.html'): continue
            if '<body' in page.read_text():
                self.assertEqual(page.read_text().count('admin/studio-nav :: shell'),1,page.name)
        sec=(self.app/install.JAVA/'config/SecurityConfig.java').read_text()
        self.assertIn('"/api/v1/**").hasRole("ADMIN")',sec)
        self.assertIn('"/quan-tri/**"',sec)
        self.assertTrue((self.app/install.A/'chart.js').stat().st_size>100000)

    def test_restore_and_rollback(self):
        original=self.shop()
        if self.paged:
            # Unknown V14 customizations must not silently drop price/pagination support.
            file=self.app/install.T/'products.html'
            file.write_text(file.read_text().replace('name="q"','name="custom"').replace('ms-search-filter','custom-filter'))
            before=fingerprint(self.app)
            with self.assertRaises(ValueError):install.plan(self.app)
            self.assertEqual(before,fingerprint(self.app))
            return
        # Emulate a V13 source backup and the previous generation of customer pages.
        if 'ProductSearch.filter(' in (self.app/install.JAVA/'controller/ShopController.java').read_text():
            self.skipTest('Cần nguồn trước khi cài chức năng tìm kiếm để mô phỏng V13 ban đầu.')
        old=install._generate(self.app,admin_only=False)
        if install.T+'home.mens.html' not in old:
            self.skipTest('Cần nguồn trước V13 để mô phỏng cài đặt ban đầu.')
        backup=self.home/'mens-store-v13-example'
        backup.mkdir()
        added=[]
        for k,v in old.items():
            p=self.app/k
            if p.is_file():
                (backup/k).parent.mkdir(parents=True,exist_ok=True)
                shutil.copy2(p,backup/k)
            else:
                added.append(k)
            install.atomic(p,v)
        (backup/'new-files.json').write_text(install.json.dumps(added))
        written=fingerprint(self.app)
        with patch.object(Path,'home',return_value=self.home):
            file=self.app/install.T/'products.html'
            old_data=file.read_bytes()
            file.write_bytes(old_data+b'<!-- local changes -->')
            with self.assertRaises(ValueError):install.plan(self.app)
            file.write_bytes(old_data)
            with patch.object(install,'preflight',return_value=(None,[])), \
                 patch.object(install,'deploy',side_effect=RuntimeError('test')):
                with self.assertRaises(RuntimeError):install.install(self.app,install.plan(self.app),True)
            self.assertEqual(fingerprint(self.app),written)
            install.install(self.app,install.plan(self.app))
        self.assertEqual(original,self.shop())
        self.assertEqual(install.plan(self.app),{})

    def test_failed_build_restores_source(self):
        with patch.object(Path,'home',return_value=self.home), \
             patch.object(install,'preflight',return_value=(None,[])), \
             patch.object(install,'deploy',side_effect=RuntimeError('test build failure')):
            with self.assertRaises(RuntimeError):
                install.install(self.app,install.plan(self.app),True)
        self.assertEqual(fingerprint(self.app),self.before)

    def test_unknown_security_config(self):
        file=self.app/install.JAVA/'config/SecurityConfig.java'
        file.write_text('class SecurityConfig {}')
        before=fingerprint(self.app)
        with self.assertRaises(ValueError): install.plan(self.app)
        self.assertEqual(fingerprint(self.app),before)

    def test_login_signature_and_staff_injection(self):
        path=install.JAVA+"config/SecurityConfig.java"
        test='src/test/java/com/example/mens_store/config/EmailLoginTest.java'
        planned=install.plan(self.app)
        self.assertNotIn(test,planned)
        current=(self.app/path).read_text()
        updated=planned[path].decode() if path in planned else current
        method=re.search(r'UserDetailsService\s+userDetailsService\s*\((.*?)\)\s*\{',updated,re.S)
        self.assertIsNotNone(method)
        self.assertEqual(method.group(1).count(','),3)
        self.assertNotIn('StaffRepository',method.group(1))
        self.assertIn('SecurityConfig(com.example.mens_store.repository.StaffRepository staff)',updated)
        self.assertIn('hasStaffGrant.test(member.id())',updated)
        self.assertEqual(install.patch_java(path,updated),updated)

if __name__=='__main__': unittest.main()
