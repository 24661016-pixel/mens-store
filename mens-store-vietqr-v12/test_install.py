"""Exercise a staged V11 or V12 checkout, without copying .env or invoking Docker."""
import importlib.util
from pathlib import Path
import shutil
import sys
import tempfile
import unittest
from unittest.mock import patch

HERE = Path(__file__).resolve().parent
spec = importlib.util.spec_from_file_location("installer", HERE/"install.py")
mod = importlib.util.module_from_spec(spec)
spec.loader.exec_module(mod)


class Upgrade(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name).resolve()/"app"
        self.root.mkdir()
        for rel in [mod.CTRL,mod.QR,mod.BANK,mod.CHECKOUT,mod.PAGE,mod.JS,mod.MEMO]+mod.ADMIN:
            if (APP/rel).is_file():
                (self.root/rel).parent.mkdir(parents=True,exist_ok=True)
                shutil.copyfile(APP/rel,self.root/rel)
        for rel in ['.env','compose.yaml','pom.xml']:
            (self.root/rel).write_text('SENTINEL')
        home = patch.dict('os.environ',{'HOME':temp.name})
        home.start()
        self.addCleanup(home.stop)

    def snapshot(self):
        return {str(p.relative_to(self.root)):p.read_bytes() for p in self.root.rglob('*') if p.is_file()}

    def test_plan_upgrade_and_repeat(self):
        original=self.snapshot()
        changes=mod.plan(self.root)
        self.assertEqual(original,self.snapshot())
        mod.apply(self.root,changes)
        self.assertEqual(mod.plan(self.root),{})
        now=self.snapshot()
        for name in ('.env','compose.yaml','pom.xml'):
            self.assertEqual(now[name],original[name])
        self.assertIn(b'createNamedQrUrl(order.total(), order.code(), memo)',now[mod.CTRL])
        self.assertIn(b'createQrUrl(order.total(), order.code())',now[mod.CTRL])
        self.assertIn(b'tlv("03", "mens-store") + tlv("05", orderCode) + tlv("08", memo)',now[mod.QR])
        self.assertIn(b'data-copy="transferContent"',now[mod.PAGE])
        self.assertIn(b'bankAccountName',now[mod.PAGE])
        self.assertIn(b'waitingForTransfer and transferConfigured',now[mod.PAGE])

    def test_refuse_modified_checkout(self):
        f=self.root/mod.CTRL
        f.write_text(f.read_text().replace('findOwnedByCode(', 'unknownLookup('))
        before=self.snapshot()
        with self.assertRaises(ValueError):
            mod.plan(self.root)
        self.assertEqual(before,self.snapshot())

    def test_build_failure_keeps_original(self):
        before=self.snapshot()
        def fail(): raise RuntimeError('Simulated build failure')
        with self.assertRaises(RuntimeError):
            mod.apply(self.root,mod.plan(self.root),fail)
        self.assertEqual(before,self.snapshot())

    def test_no_unexpected_bank_change(self):
        wanted=dict(zip(mod.KEYS,('Vietcombank','970436','0000000000','TEST HOLDER')))
        def instance(env):
            return {'Config':{'Env':[k+'='+v for k,v in env.items()]}}
        self.assertTrue(mod.same_bank(instance(wanted),wanted))
        other=instance({**wanted, 'PAYMENT_BANK_ACCOUNT':'2222222222'})
        self.assertFalse(mod.same_bank(other,wanted))


if __name__=='__main__':
    APP=Path(sys.argv.pop(1)).resolve()
    unittest.main(verbosity=2)
