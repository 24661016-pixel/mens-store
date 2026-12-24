import importlib.util
from pathlib import Path
import os, tempfile, unittest
from unittest.mock import patch
import apply

HERE=Path(__file__).resolve().parent
UPSTREAM=HERE/'upstream' if (HERE/'upstream').is_dir() else HERE.parent

class V11(unittest.TestCase):
    def setUp(self):
        self.tmp=tempfile.TemporaryDirectory()
        self.app=Path(self.tmp.name)/'app';self.app.mkdir()
        self.val=apply.values('1234567890','TEST RECEIVER')
    def tearDown(self): self.tmp.cleanup()
    def put(self,rel,body):
        p=self.app/rel;p.parent.mkdir(parents=True,exist_ok=True);p.write_text(body)
    def test_reset_duplicates_and_preserve_other_settings(self):
        orig='MYSQL_PASSWORD=unchanged\r\nPAYMENT_BANK_CODE=970403\nexport PAYMENT_BANK_CODE=970403\n PAYMENT_BANK_NAME = "Sacombank"\nPAYMENT_BANK_ACCOUNT=88888888\n# PAYMENT_BANK_ACCOUNT=99999999\nPAYMENT_BANK_ACCOUNT_NAME=OLD OWNER\nPORT=8080'
        out=apply.new_env(orig,self.val)
        self.assertEqual(out,'MYSQL_PASSWORD=unchanged\r\nPORT=8080\n'+''.join(f'{k}={self.val[k]}\n' for k in apply.KEYS))
        self.assertEqual(apply.new_env(out,self.val),out)
        self.assertNotIn('Sacombank',out)
    def test_reject_unterminated_quote(self):
        with self.assertRaises(ValueError):
            apply.new_env('PAYMENT_BANK_ACCOUNT_NAME="OLD\nOWNER"',self.val)
    def test_account_validation(self):
        for a,n in [('invalid','TEST RECEIVER'),('1234567890',''),('1234567890','INJECT\nX=1')]:
            with self.assertRaises(ValueError): apply.values(a,n)
    def test_apply_and_rollback(self):
        self.put('.env','OTHER=1\nPAYMENT_BANK_NAME=OLD\n')
        original=(self.app/'.env').read_bytes()
        with patch.dict(os.environ,{'HOME':self.tmp.name}):
            with self.assertRaises(ValueError):
                apply.apply(self.app,{'.env':b'new','src/new':b'new'},lambda:(_ for _ in ()).throw(ValueError('config mismatch')))
            self.assertEqual((self.app/'.env').read_bytes(),original)
            self.assertFalse((self.app/'src/new').exists())
            apply.apply(self.app,{'.env':b'new'},lambda:None)
            self.assertEqual((self.app/'.env').read_bytes(),b'new')
            self.assertEqual((self.app/'.env').stat().st_mode&0o777,0o600)
    def test_source_plans_with_existing_installers(self):
        v9=apply.import_file('v9',UPSTREAM/apply.BASE_V9/'install.py')
        v10=apply.import_file('v10',UPSTREAM/apply.BASE_V10/'install.py')
        self.put(apply.SERVICE,'''class BankTransferService {
String bankCode,bankName,bankAccount,bankAccountName;
String getBankAccountName(){return bankAccountName;}
String old="${PAYMENT_BANK_ACCOUNT:7777777777}";
boolean isConfigured(){return bankCode.matches("[0-9]{6}") && !bankName.isBlank() && bankName.length() <= 100 && !bankAccount.isBlank();}
String createQrUrl(long amount, String orderCode){
return UriComponentsBuilder.fromUriString("https://img.vietqr.io/image/").path("compact2.svg").queryParam("accountName",bankAccountName).build().encode().toUriString();
}}''')
        self.put('pom.xml','<project><dependencies></dependencies></project>')
        self.put(v10.APP,''.join(f'{k}=old\n' for k in ['payment.bank-code','payment.bank-name','payment.bank-account','payment.bank-account-name']))
        self.put(v10.COMPOSE,''.join(f'      {k}: ${{{k}:-old}}\n' for k in apply.KEYS))
        self.put(v10.EXAMPLE,''.join(f'{k}=old\n' for k in apply.KEYS))
        self.put(v10.CHECKOUT,'<input value="CHUYEN_KHOAN"> transferConfigured Chuyển khoản bằng mã QR')
        self.put(v10.SUCCESS,'waitingForTransfer transferConfigured qrUrl <h2>Chuyển khoản cho đơn này</h2>')
        stage=Path(self.tmp.name)/'stage';stage.mkdir()
        pending=apply.source_plan(self.app,v9,v10,stage)
        self.assertIn(apply.RENDERER,pending)
        self.assertIn(b'VietQrLocalRenderer.createDataUri',pending[apply.SERVICE])
        self.assertIn(b'"970436".equals(bankCode)',pending[apply.SERVICE])
        self.assertNotIn(b'7777777777',pending[apply.SERVICE])
        # Idempotent combined plan after applying.
        for path,data in pending.items():
            p=self.app/path;p.parent.mkdir(parents=True,exist_ok=True);p.write_bytes(data)
        stage2=Path(self.tmp.name)/'stage2';stage2.mkdir()
        self.assertFalse(apply.source_plan(self.app,v9,v10,stage2))

if __name__=='__main__':unittest.main(verbosity=2)
