"""Offline tests for interactive mail configuration. No connection to Gmail."""
from pathlib import Path
import importlib.util
import tempfile
import unittest
from unittest.mock import patch

spec=importlib.util.spec_from_file_location("setup",Path(__file__).parent/'recovery'/'cau-hinh-gmail.py')
setup=importlib.util.module_from_spec(spec)
spec.loader.exec_module(setup)

class SetupTest(unittest.TestCase):
    def setUp(self):
        temp=tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.dir=Path(temp.name)
        self.env=self.dir/'.env'
        self.old=b'# keep\nPAYMENT_BANK_CODE=example\nMAIL_PORT=25\nDB_URL=example\nMAIL_PORT=465\n'
        self.env.write_bytes(self.old)
        self.settings=setup.gmail_settings('shop@example.com','abcd efgh ijkl mnop')
        for name,value in [('APP',self.dir),('ENV',self.env)]:
            patcher=patch.object(setup,name,value)
            patcher.start()
            self.addCleanup(patcher.stop)

    def test_update(self):
        updated=setup.replace_mail(self.old,self.settings)
        self.assertTrue(updated.startswith(b'# keep\nPAYMENT_BANK_CODE=example\nDB_URL=example\n'))
        self.assertEqual(1,updated.count(b'MAIL_PORT='))
        self.assertEqual(updated,setup.replace_mail(updated,self.settings))
        self.assertEqual('true',self.settings['MAIL_STARTTLS'])
        with patch.object(setup,'config',return_value=self.settings),patch.object(setup,'restart') as restart,patch.object(setup,'check_web',return_value=True):
            setup.apply(self.settings,{})
            restart.assert_called_once()
        self.assertEqual(updated,self.env.read_bytes())
        self.assertEqual(0o600,self.env.stat().st_mode&0o777)
        self.assertEqual([self.env],list(self.dir.iterdir()))

    def test_rollback(self):
        with patch.object(setup,'config',return_value=self.settings),patch.object(setup,'restart') as restart,patch.object(setup,'check_web',return_value=False):
            with self.assertRaises(RuntimeError):setup.apply(self.settings,{})
            self.assertEqual(2,restart.call_count)
        self.assertEqual(self.old,self.env.read_bytes())

    def test_no_other_settings_can_change(self):
        with patch.object(setup,'config',return_value={**self.settings,'DB_URL':'changed'}),patch.object(setup,'restart') as restart:
            with self.assertRaises(RuntimeError):setup.apply(self.settings,{'DB_URL':'original'})
            restart.assert_not_called()
        self.assertEqual(self.old,self.env.read_bytes())

    def test_reject_invalid(self):
        with self.assertRaises(ValueError):setup.gmail_settings('x@example.com\nX=y','a'*16)
        with self.assertRaises(ValueError):setup.gmail_settings('shop@example.com','invalid')

if __name__=='__main__':unittest.main()
