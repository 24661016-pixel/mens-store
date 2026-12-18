#!/usr/bin/env python3
from pathlib import Path
import hashlib, os, shutil, subprocess, sys, tempfile

base = Path(__file__).resolve().parents[1]
original = Path(os.environ['MENS_TEST_SOURCE'])
v3 = Path(os.environ['MENS_TEST_V3'])

with tempfile.TemporaryDirectory() as td:
    root = Path(td)/'app'
    root.mkdir()
    def copy(src, dst):
        p = root/dst
        p.parent.mkdir(parents=True,exist_ok=True)
        shutil.copy2(src,p)
    copy(original/'pom.xml', 'pom.xml')
    copy(original/'src/main/java/com/example/mens_store/config/SecurityConfig.java', 'src/main/java/com/example/mens_store/config/SecurityConfig.java')
    copy(v3/'src/main/java/com/example/mens_store/service/MensSizeInventory.java', 'src/main/java/com/example/mens_store/service/MensSizeInventory.java')
    copy(original/'src/main/java/com/example/mens_store/repository/OrderRepository.java','src/main/java/com/example/mens_store/repository/OrderRepository.java')
    copy(original/'src/main/java/com/example/mens_store/repository/ShopRepository.java','src/main/java/com/example/mens_store/repository/ShopRepository.java')
    copy(original/'src/main/resources/templates/admin/products.html','src/main/resources/templates/admin/products.html')
    copy(v3/'src/main/resources/templates/admin/size-inventory.html','src/main/resources/templates/admin/size-inventory.html')
    order = root/'src/main/java/com/example/mens_store/repository/OrderRepository.java'
    shop = root/'src/main/java/com/example/mens_store/repository/ShopRepository.java'
    order.write_text(order.read_text(encoding='utf-8')+'\n// sizeInventory.reserveForLine sizeInventory.restoreForCanceledOrder\n',encoding='utf-8')
    shop.write_text(shop.read_text(encoding='utf-8')+'\n// managedSizes guard present\n',encoding='utf-8')
    def fingerprint():
        return {str(p.relative_to(root)):hashlib.sha256(p.read_bytes()).hexdigest() for p in root.rglob('*') if p.is_file()}
    before = fingerprint()
    def run(which, mode, ok=True):
        p=subprocess.run([sys.executable,str(base/which),str(root),mode],capture_output=True,text=True)
        if ok and p.returncode:
            raise AssertionError(p.stdout+'\n'+p.stderr)
        if not ok and p.returncode==0:
            raise AssertionError('Expected validation failure')
        return p
    report = run('install.py','--check')
    assert 'CHECK OK' in report.stdout
    assert before==fingerprint(), '--check modified files'
    report = run('install.py','--apply')
    assert 'APPLY OK' in report.stdout
    backup=Path(report.stdout.split('APPLY OK - Đã sao lưu file trong:',1)[1].splitlines()[0].strip())
    after=fingerprint()
    assert len(after)>len(before)
    assert 'MS-INVENTORY-INTAKE-V5' in (root/'src/main/resources/templates/admin/products.html').read_text()
    assert 'MensStockIntakeGuard' in (root/'src/main/java/com/example/mens_store/controller/MensStockIntakeController.java').read_text()
    report=run('install.py','--check')
    assert '0' in report.stdout.split('SỐ FILE DỰ KIẾN THAY ĐỔI:')[1].splitlines()[0]
    assert after==fingerprint(), 'idempotency failed'
    # Safety: preexisting custom controller must never be overwritten.
    controller=root/'src/main/java/com/example/mens_store/controller/MensStockIntakeController.java'
    controller.write_text('// custom modifications',encoding='utf-8')
    report=run('install.py','--apply',ok=False)
    assert 'không ghi đè' in report.stderr
    # Restore installed original to enable rollback.
    shutil.copy2(base/'src/main/java/com/example/mens_store/controller/MensStockIntakeController.java',controller)
    assert 'ROLLBACK CHECK OK' in subprocess.check_output([sys.executable, str(base/'rollback.py'), str(backup), '--check'],text=True)
    assert 'ROLLBACK OK' in subprocess.check_output([sys.executable, str(base/'rollback.py'), str(backup), '--apply'],text=True)
    assert fingerprint()==before, 'rollback did not restore originals'
    shutil.rmtree(backup)
    print('PASS: check has zero writes, apply, idempotent, overwrite blocked, rollback matches originals')
