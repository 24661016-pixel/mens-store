from pathlib import Path
import subprocess, tempfile, shutil, sys, os, hashlib

bundle=Path(__file__).resolve().parents[1]
source=Path('/mnt/data/work_stock_request/base')
v3=Path('/mnt/data/work_stock_request/v3')
v5=Path('/mnt/data/inventory_v5_bundle')
v6=Path('/mnt/data/mens_stock_v6')

def write(root,relative,src):
    p=root/relative;p.parent.mkdir(parents=True, exist_ok=True);shutil.copy2(src,p);return p

def run(path,root,mode,check=True):
    p=subprocess.run([sys.executable,str(path),str(root),mode],capture_output=True,text=True)
    if check and p.returncode!=0:raise AssertionError(f'{p.stdout}\n{p.stderr}')
    if not check and p.returncode==0:raise AssertionError('Expected failure')
    return p

with tempfile.TemporaryDirectory(prefix='mens-v7-installer-') as tmp:
    root=Path(tmp)/'project';root.mkdir()
    for rel in ('pom.xml','src/main/java/com/example/mens_store/config/SecurityConfig.java',
                'src/main/java/com/example/mens_store/repository/OrderRepository.java',
                'src/main/java/com/example/mens_store/repository/ShopRepository.java'):
        write(root,rel,source/rel)
    for rel in ('src/main/java/com/example/mens_store/service/MensSizeInventory.java',
                'src/main/java/com/example/mens_store/controller/MensSizeInventoryApiController.java'):
        write(root,rel,v3/rel)
    for rel in ('src/main/java/com/example/mens_store/service/MensStockIntakeGuard.java',
                'src/main/java/com/example/mens_store/controller/MensStockIntakeController.java',
                'src/main/resources/templates/admin/stock-intake.html',
                'src/main/resources/static/assets/js/stock-intake-v5.js'):
        write(root,rel,v5/rel)
    order=root/'src/main/java/com/example/mens_store/repository/OrderRepository.java'
    shop=root/'src/main/java/com/example/mens_store/repository/ShopRepository.java'
    order.write_text(order.read_text(encoding='utf-8')+'\n// sizeInventory.reserveForLine sizeInventory.restoreForCanceledOrder\n',encoding='utf-8')
    shop.write_text(shop.read_text(encoding='utf-8')+'\n// managedSizes\n',encoding='utf-8')
    def snapshot():return {str(p.relative_to(root)):hashlib.sha256(p.read_bytes()).hexdigest() for p in root.rglob('*') if p.is_file()}
    before=snapshot()
    check=run(bundle/'install.py',root,'--check')
    assert 'CHECK OK' in check.stdout and snapshot()==before
    applied=run(bundle/'install.py',root,'--apply')
    assert 'APPLY OK' in applied.stdout
    backup=Path(applied.stdout.split('APPLY OK - sao lưu mã nguồn:')[1].splitlines()[0].strip())
    after=snapshot(); assert after!=before
    html=(root/'src/main/resources/templates/admin/stock-intake.html').read_text(encoding='utf-8')
    assert html.count('MSIV7_AUTO_AGGREGATE')==1
    assert html.count('data-msiv7-target')==1  # each Thymeleaf iteration contains this attr once
    assert 'data-msiv7-mode' in html
    assert 'stock-intake-v7.js' in html and 'stock-intake-v5.js' not in html
    assert 'th:name="${\'size_\' + s.code()}"' in html
    assert 'th:attr="data-msiv7-size=${s.code()}"' in html
    assert 'firstReceipt' in (root/'src/main/java/com/example/mens_store/service/MensSizeInventory.java').read_text()
    check=run(bundle/'install.py',root,'--check');assert '0' in check.stdout.split('Số file cần cập nhật:')[1].splitlines()[0]
    assert after==snapshot()
    # Already-customized markup must be rejected without any file writes.
    root_file=root/'src/main/resources/templates/admin/stock-intake.html'
    good_html=root_file.read_bytes()
    root_file.write_text('<!-- custom -->',encoding='utf-8')
    fail=run(bundle/'install.py',root,'--apply',check=False)
    assert 'không đầy đủ' in fail.stderr.lower() or 'không xác định' in fail.stderr.lower()
    assert root_file.read_text()=='<!-- custom -->'
    root_file.write_bytes(good_html)
    rollback_check=run(bundle/'rollback.py',backup,'--check')
    assert 'ROLLBACK CHECK OK' in rollback_check.stdout
    rollback=run(bundle/'rollback.py',backup,'--apply')
    assert 'ROLLBACK OK' in rollback.stdout
    assert snapshot()==before
    shutil.rmtree(backup)
print('PASS: safe preflight, additive mode installed, idempotence, custom file protection, rollback')
