from __future__ import annotations
import importlib.util
import os
from pathlib import Path
import shutil
import subprocess
import tempfile
import unittest
import zipfile

HERE = Path(__file__).resolve().parents[1]
BASE = Path(os.environ.get('MENS_BASE_ZIP', str(Path(__file__).resolve().parents[2] / 'mens-store-hoan-chinh.zip')))


def import_script(name, path):
    spec = importlib.util.spec_from_file_location(name, path)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module

installer = import_script('vcb_install', HERE/'install.py')
config = import_script('vcb_config', HERE/'configure_vietcombank.py')


class VCBTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory(prefix='mens-vcb-v10-test-')
        self.root = Path(self.temp.name) / 'app'
        self.root.mkdir()
        with zipfile.ZipFile(BASE) as z:
            z.extractall(self.root)

    def tearDown(self):
        self.temp.cleanup()

    def test_plan_and_apply_both_idempotent(self):
        paths = list(installer.ROOT_FILES)
        before = {p:(self.root/p).read_bytes() for p in paths}
        pending = installer.check_and_plan(self.root)
        self.assertGreaterEqual(len(pending), 5)
        self.assertEqual(before, {p:(self.root/p).read_bytes() for p in paths}, 'check mutated source')
        home = os.environ.get('HOME')
        os.environ['HOME'] = self.temp.name
        try:
            # Installer uses Path.home; patch environment is enough for this fixture.
            installer.install(self.root,pending)
        finally:
            if home is None: os.environ.pop('HOME',None)
            else:os.environ['HOME']=home
        self.assertFalse(installer.check_and_plan(self.root),'second install must do nothing')
        src=(self.root/installer.SERVICE).read_text()
        self.assertIn('"970436".equals(bankCode)',src)
        self.assertNotIn('1069811696',src)
        ex=(self.root/'.env.example').read_text()
        self.assertIn('PAYMENT_BANK_CODE=970436',ex)
        self.assertIn('PAYMENT_BANK_NAME=Vietcombank',ex)
        self.assertIn('PAYMENT_BANK_ACCOUNT=\n',ex)
        self.assertIn('Vietcombank', (self.root/installer.CHECKOUT).read_text())
        self.assertIn('Vietcombank', (self.root/installer.SUCCESS).read_text())
        self.assertNotIn('SACOMBANK', (self.root/installer.SUCCESS).read_text())

    def test_unsafe_source_refused_without_any_write(self):
        target=self.root/installer.CHECKOUT
        initial=target.read_text(encoding='utf-8').replace('transferConfigured','DELETED')
        target.write_text(initial,encoding='utf-8')
        before=(self.root/installer.SERVICE).read_bytes()
        with self.assertRaises(ValueError): installer.check_and_plan(self.root)
        self.assertEqual((self.root/installer.SERVICE).read_bytes(),before)

    def test_bank_validation_and_configure_replaces_all_fields(self):
        env=self.root/'.env'
        env.write_text('MYSQL_PASSWORD=SecretForTestOnly\n'
                       'PAYMENT_BANK_CODE=970403\nPAYMENT_BANK_NAME=Sacombank\n'
                       'PAYMENT_BANK_ACCOUNT=88888888\nPAYMENT_BANK_ACCOUNT_NAME=OLD OWNER\n')
        lines,old=config.parse_env(env)
        with self.assertRaises(ValueError):config.validate(old)
        values={**config.VCB, 'PAYMENT_BANK_ACCOUNT':'123456789012',
                'PAYMENT_BANK_ACCOUNT_NAME':'TEST RECEIVER'}
        config.write_config(env,lines,values)
        _, now=config.parse_env(env)
        self.assertTrue(config.validate(now))
        self.assertEqual(now['PAYMENT_BANK_CODE'],'970436')
        self.assertEqual(now['PAYMENT_BANK_ACCOUNT'],'123456789012')
        self.assertIn('MYSQL_PASSWORD=SecretForTestOnly',env.read_text())
        self.assertNotIn('Sacombank',env.read_text())
        self.assertNotIn('88888888',env.read_text())
        self.assertEqual(env.stat().st_mode & 0o777,0o600)
        with self.assertRaises(ValueError):config.validate({**values,'PAYMENT_BANK_CODE':'970403'})
        with self.assertRaises(ValueError):config.validate({**values,'PAYMENT_BANK_ACCOUNT':'not-an-account'})

    def test_java_service_fails_closed(self):
        installer.install(self.root,installer.check_and_plan(self.root))
        stubs=Path(self.temp.name)/'stubs'
        files={
          'org/springframework/beans/factory/annotation/Value.java':
            'package org.springframework.beans.factory.annotation; public @interface Value { String value(); }',
          'org/springframework/stereotype/Service.java':
            'package org.springframework.stereotype; public @interface Service {}',
          'org/springframework/web/util/UriComponentsBuilder.java':
            'package org.springframework.web.util; public class UriComponentsBuilder {'
            ' public static UriComponentsBuilder fromUriString(String s){return new UriComponentsBuilder();}'
            ' public UriComponentsBuilder queryParam(String s,Object v){return this;}'
            ' public UriComponentsBuilder build(){return this;} public UriComponentsBuilder encode(){return this;}'
            ' public String toUriString(){return "test";} }',
          'VcbGuardTest.java':
            'import com.example.mens_store.service.BankTransferService;'
            'public class VcbGuardTest {'
            'static void yes(boolean v){if(!v)throw new AssertionError();}'
            'public static void main(String[] x){'
            'yes(new BankTransferService("970436","Vietcombank","123456789012","TEST NAME").isConfigured());'
            'yes(!new BankTransferService("970403","Sacombank","123456789012","TEST NAME").isConfigured());'
            'yes(!new BankTransferService("970436","Sacombank","123456789012","TEST NAME").isConfigured());'
            'yes(!new BankTransferService("970436","Vietcombank","","TEST NAME").isConfigured());'
            'System.out.print("PASS: VCB only / old bank blocked / no account blocked");'
            '}}',
        }
        for p,s in files.items():
            f=stubs/p;f.parent.mkdir(parents=True,exist_ok=True);f.write_text(s)
        javac=['javac','-encoding','UTF-8','-d',str(stubs/'out')]
        javac+=list(map(str,stubs.rglob('*.java')))
        javac+=[str(self.root/installer.SERVICE)]
        result=subprocess.run(javac,capture_output=True,text=True)
        self.assertEqual(result.returncode,0,result.stderr)
        java=subprocess.run(['java','-cp',str(stubs/'out'),'VcbGuardTest'],capture_output=True,text=True)
        self.assertEqual(java.returncode,0,java.stderr)
        self.assertIn('PASS',java.stdout)


if __name__=='__main__':unittest.main(verbosity=2)
