"""python3 test_update.py /path/to/mens-store (all tests run on a temporary copy)."""
import hashlib
from pathlib import Path
import shutil, sys, tempfile, unittest
from unittest.mock import patch
import install
import re

APP=Path(sys.argv.pop(1)).resolve()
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

    def test_install_twice(self):
        with patch.object(Path,'home',return_value=self.home):
            install.install(self.app,install.plan(self.app))
        self.assertEqual(install.plan(self.app),{})
        after=fingerprint(self.app)
        for path,digest in self.before.items():
            if path in ('.env','compose.yaml') or path.endswith(('VietQrLocalRenderer.java','BankTransferService.java','MensTransferMemo.java','OrderService.java')):
                self.assertEqual(after[path],digest)
        tmpl=self.app/install.T
        for page in (tmpl/'admin').glob('*.html'):
            if page.name in ('nav.html','studio-nav.html'): continue
            if '<body' in page.read_text():
                self.assertEqual(page.read_text().count('admin/studio-nav :: shell'),1,page.name)
        sec=(self.app/install.JAVA/'config/SecurityConfig.java').read_text()
        self.assertIn('"/api/v1/**").hasRole("ADMIN")',sec)
        self.assertIn('"/quan-tri/**"',sec)
        self.assertTrue((self.app/install.A/'chart.js').stat().st_size>100000)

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
