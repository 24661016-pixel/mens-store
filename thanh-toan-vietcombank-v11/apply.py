#!/usr/bin/env python3
"""MENS STORE V11: replace receiving-bank config in a live Codespace.

No account defaults in this public patch. User passes verified receiving account
and account holder locally. No database/order mutation and no Docker volume deletion.
"""
from __future__ import annotations
import argparse
import importlib.util
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys
import tempfile
from datetime import datetime, timezone

KEYS = ('PAYMENT_BANK_CODE', 'PAYMENT_BANK_NAME', 'PAYMENT_BANK_ACCOUNT', 'PAYMENT_BANK_ACCOUNT_NAME')
ASSIGNMENT = re.compile(r'^\s*(?:#\s*)?(?:export\s+)?(' + '|'.join(KEYS) + r')\s*=(.*)$')
BASE_V9 = 'sua-qr-chuyen-khoan-v9'
BASE_V10 = 'thong-nhat-vietcombank-v10'
RENDERER = 'src/main/java/com/example/mens_store/service/VietQrLocalRenderer.java'
SERVICE = 'src/main/java/com/example/mens_store/service/BankTransferService.java'


def values(account, holder):
    if not re.fullmatch(r'[0-9]{6,19}', account):
        raise ValueError('Số tài khoản không đúng định dạng.')
    if not re.fullmatch(r'[A-Z][A-Z .-]{1,99}', holder) or holder != holder.strip():
        raise ValueError('Tên chủ tài khoản cần là chữ in hoa không dấu, đúng như ngân hàng.')
    return dict(zip(KEYS, ('970436', 'Vietcombank', account, holder)))


def new_env(text, wanted):
    """Drop all active/commented versions of the four keys, then append one set."""
    keep=[]
    for line in text.splitlines(keepends=True):
        m=ASSIGNMENT.match(line.rstrip('\r\n'))
        if not m:
            keep.append(line)
            continue
        raw=m.group(2).strip()
        if raw.startswith(('"', "'")) and raw.count(raw[0]) == 1:
            raise ValueError('Có cấu hình ngân hàng nhiều dòng; dừng để tránh làm mất dữ liệu.')
    result=''.join(keep)
    if result and not result.endswith('\n'):
        result+='\n'
    return result + ''.join(f'{k}={wanted[k]}\n' for k in KEYS)


def run_git(repo, *args):
    return subprocess.check_output(['git','-C',str(repo),*args])


def import_file(name, path):
    spec=importlib.util.spec_from_file_location(name,path)
    mod=importlib.util.module_from_spec(spec)
    spec.loader.exec_module(mod)
    return mod


def get_installers(repo, ref, directory):
    # Use the reviewed, existing (V9/V10) repository sources instead of
    # reimplementing business or payment rules.
    for rel in (BASE_V9+'/install.py', BASE_V9+'/'+RENDERER, BASE_V10+'/install.py'):
        f=directory/rel
        f.parent.mkdir(parents=True,exist_ok=True)
        f.write_bytes(run_git(repo,'show',ref+':'+rel))
    return import_file('mens_v9',directory/BASE_V9/'install.py'), import_file('mens_v10',directory/BASE_V10/'install.py')


def source_plan(root, v9, v10, stage):
    needed=set(v10.ROOT_FILES) | {'pom.xml', RENDERER}
    # Both preflights run on a disposable staging copy. No live edits until
    # both known source versions are accepted.
    for rel in needed:
        old=root/rel
        if old.is_symlink():
            raise ValueError('Tệp nguồn là symlink: '+rel)
        if not old.exists() and rel==RENDERER:
            continue
        if not old.is_file():
            raise ValueError('Thiếu tệp dự án: '+rel)
        dst=stage/rel
        dst.parent.mkdir(parents=True,exist_ok=True)
        shutil.copy2(old,dst)
    for rel,data in v9.plan(stage).items():
        dst=stage/rel;dst.parent.mkdir(parents=True,exist_ok=True);dst.write_bytes(data)
    # Clear any legacy Java environment fallbacks before V10 checks.
    service=stage/SERVICE
    s=service.read_text(encoding='utf-8')
    for key in KEYS:
        s=re.sub(r'\$\{'+key+r':[^}]*\}', '${'+key+':}', s)
    service.write_text(s,encoding='utf-8')
    for rel,data in v10.check_and_plan(stage).items():
        (stage/rel).write_bytes(data)
    s=service.read_text(encoding='utf-8')
    if ('"970436".equals(bankCode)' not in s or
        '"Vietcombank".equalsIgnoreCase(bankName)' not in s or
        'VietQrLocalRenderer.createDataUri(bankCode, bankAccount, amount, orderCode)' not in s):
        raise ValueError('Không xác nhận được Vietcombank và VietQR cục bộ.')
    service.write_text(s,encoding='utf-8')
    # Revalidate the combined patch. V10 checks config and V9 verifies renderer.
    if v9.plan(stage) or v10.check_and_plan(stage):
        raise ValueError('Bản vá không ổn định; không thay đổi dự án.')
    return {rel:(stage/rel).read_bytes() for rel in needed
            if (stage/rel).is_file() and (not (root/rel).is_file() or
                (stage/rel).read_bytes()!=(root/rel).read_bytes())}


def atomic_write(path, data, mode):
    path.parent.mkdir(parents=True,exist_ok=True)
    fd,tmp=tempfile.mkstemp(prefix='.mens-vcb-v11-',dir=path.parent)
    try:
        with os.fdopen(fd,'wb') as out:
            out.write(data)
        os.chmod(tmp,mode)
        os.replace(tmp,path)
    finally:
        if os.path.exists(tmp): os.unlink(tmp)


def apply(root, pending, validate):
    if not pending:
        validate()
        return None
    backup=Path.home()/('mens-vcb-v11-backup-'+datetime.now(timezone.utc).strftime('%Y%m%d-%H%M%S-%f'))
    backup.mkdir(mode=0o700)
    written=[]
    for rel in pending:
        src=root/rel
        if src.is_symlink(): raise ValueError('Đường dẫn không an toàn: '+rel)
        if src.is_file():
            dst=backup/rel;dst.parent.mkdir(parents=True,exist_ok=True)
            shutil.copy2(src,dst)
            if rel=='.env': os.chmod(dst,0o600)
    try:
        for rel, data in pending.items():
            dest=root/rel
            mode=0o600 if rel=='.env' else (dest.stat().st_mode & 0o777 if dest.exists() else 0o644)
            atomic_write(dest,data,mode)
            written.append(rel)
        validate()
    except Exception:
        for rel in reversed(written):
            old=backup/rel
            if old.is_file(): shutil.copy2(old,root/rel)
            else: (root/rel).unlink(missing_ok=True)
        raise
    print('BACKUP (private):',backup)
    return backup


def compose_env():
    env=dict(os.environ)
    for key in KEYS:
        env.pop(key,None)
    return env


def compose(root,*args,capture=False):
    cmd=['docker','compose','--env-file','.env',*args]
    return subprocess.run(cmd,cwd=root,env=compose_env(),check=True,
                          stdout=subprocess.PIPE if capture else None,
                          stderr=subprocess.PIPE if capture else None)


def verify_config(root,wanted):
    # Never print the full Compose config; it can contain other credentials.
    try:
        result=compose(root,'config','--format','json',capture=True)
        cfg=json.loads(result.stdout)
        env=cfg['services']['web']['environment']
        if any(str(env.get(k,'')) != wanted[k] for k in KEYS):
            raise ValueError('Docker Compose không dùng đúng bốn cấu hình Vietcombank mới.')
    except subprocess.CalledProcessError:
        raise ValueError('Docker Compose không đọc được cấu hình hiện tại.') from None
    except (KeyError,TypeError,json.JSONDecodeError):
        raise ValueError('Không xác nhận được cấu hình web trong Docker Compose.') from None
    print('COMPOSE OK: Vietcombank, bốn trường chính xác; không in thông tin nhạy cảm.')


def verify_running(root,wanted):
    # Read the effective container environment without echoing account details.
    # Inspect only the running container; do not print its environment.
    cid=compose(root,'ps','-q','web',capture=True).stdout.decode().strip()
    if not cid:
        raise ValueError('Không thấy container web đang chạy.')
    inspected=subprocess.check_output(['docker','inspect',cid],cwd=root,env=compose_env())
    obj=json.loads(inspected)[0]
    env=dict(item.split('=',1) for item in obj['Config']['Env'] if '=' in item)
    if not obj['State']['Running'] or any(env.get(k)!=wanted[k] for k in KEYS):
        raise ValueError('Container web chưa chạy với đúng cấu hình mới.')
    print('RUNTIME OK: container web nhận đủ cấu hình Vietcombank mới.')


def deploy(root,wanted):
    # Avoid rebuilding against a stopped or unhealthy database.
    dbid=compose(root,'ps','-q','db',capture=True).stdout.decode().strip()
    if not dbid: raise ValueError('DB chưa chạy; dừng triển khai web, không xóa volume.')
    db=json.loads(subprocess.check_output(['docker','inspect',dbid],cwd=root,env=compose_env()))[0]['State']
    if not db['Running'] or db.get('Health',{}).get('Status','healthy')!='healthy':
        raise ValueError('DB chưa sẵn sàng; không triển khai web.')
    subprocess.run(['mvn','-DskipTests','compile'],cwd=root,env=compose_env(),check=True)
    compose(root,'build','web')
    compose(root,'up','-d','--no-deps','--no-build','--force-recreate','web')
    verify_running(root,wanted)


def main():
    ap=argparse.ArgumentParser()
    ap.add_argument('repo',type=Path)
    ap.add_argument('app',type=Path)
    ap.add_argument('--ref',default='FETCH_HEAD')
    ap.add_argument('--account',required=True)
    ap.add_argument('--holder',required=True)
    ap.add_argument('--apply',action='store_true',required=True)
    ap.add_argument('--deploy',action='store_true')
    a=ap.parse_args()
    root=a.app.resolve(); repo=a.repo.resolve(); wanted=values(a.account,a.holder)
    if not (root/'pom.xml').is_file() or not (root/'compose.yaml').is_file():
        raise ValueError('Chạy với thư mục Maven chứa pom.xml và compose.yaml.')
    env=root/'.env'
    if not env.is_file() or env.is_symlink():
        raise ValueError('Không tìm thấy .env an toàn của dự án.')
    try:
        relative=str(env.relative_to(repo))
    except ValueError:
        raise ValueError('Thư mục ứng dụng không nằm trong repository chỉ định.') from None
    if run_git(repo,'ls-files','--',relative).strip():
        raise ValueError('.env đang được Git theo dõi; dừng để bảo vệ thông tin.')
    with tempfile.TemporaryDirectory(prefix='mens-vcb-v11-') as td:
        work=Path(td)
        v9,v10=get_installers(repo,a.ref,work/'upstream')
        stage=work/'stage';stage.mkdir()
        pending=source_plan(root,v9,v10,stage)
        # Read bytes to preserve any unrelated CRLF settings as well.
        updated=new_env(env.read_bytes().decode('utf-8'),wanted).encode('utf-8')
        if updated!=env.read_bytes(): pending['.env']=updated
        apply(root,pending,lambda:verify_config(root,wanted))
    print('APPLY OK: chỉ Vietcombank; các trường ngân hàng cũ đã bị thay thế.')
    if a.deploy:
        deploy(root,wanted)
        print('DEPLOY OK: kiểm tra lại giao diện và quét QR bằng app ngân hàng trước khi nhận tiền.')
    else:
        print('Chưa khởi động lại web. Dùng --deploy để build và tạo lại container web.')


if __name__=='__main__':
    try: main()
    except (ValueError,OSError,subprocess.CalledProcessError) as exc:
        # Do not dump subprocess command arguments, stdout or secrets.
        print('STOP SAFELY:', str(exc) if isinstance(exc,ValueError) else 'Lệnh hệ thống thất bại; kiểm tra log build/DB.',file=sys.stderr)
        sys.exit(1)
