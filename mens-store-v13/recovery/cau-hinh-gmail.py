#!/usr/bin/env python3
"""Interactive setup for Gmail on the store server. Never accepts a password on the command line."""
import argparse
import getpass
import json
import os
from pathlib import Path
import re
import smtplib
import ssl
import subprocess
import sys
import tempfile
import time
import urllib.request
import warnings

APP=Path(__file__).resolve().parent
ENV=APP/'.env'
HOST='smtp.gmail.com'
PORT=587
MAIL_KEYS=('MAIL_HOST','MAIL_PORT','MAIL_FROM','MAIL_USERNAME','MAIL_PASSWORD','MAIL_SMTP_AUTH','MAIL_STARTTLS')
BANK_KEYS=('PAYMENT_BANK_CODE','PAYMENT_BANK_NAME','PAYMENT_BANK_ACCOUNT','PAYMENT_BANK_ACCOUNT_NAME')

def gmail_settings(address,secret):
    address=address.strip().lower()
    password=''.join(secret.split())
    if not re.fullmatch(r'[a-z0-9._%+\-]+@[a-z0-9.\-]+\.[a-z]{2,}',address) or len(address)>150:
        raise ValueError('Địa chỉ gửi không hợp lệ.')
    if not re.fullmatch(r'[A-Za-z0-9]{16}',password):
        raise ValueError('Nhập mật khẩu ứng dụng Google gồm 16 ký tự, có thể giữ khoảng trắng giữa các nhóm.')
    return dict(zip(MAIL_KEYS,(HOST,str(PORT),address,address,password,'true','true'),strict=True))

def replace_mail(data,settings):
    if set(settings)!=set(MAIL_KEYS):raise ValueError('Thiếu cấu hình gửi thư.')
    pattern=r'^\s*(?:export\s+)?(?:'+'|'.join(MAIL_KEYS)+r')\s*='
    lines=[line for line in data.decode().splitlines(keepends=True) if not re.match(pattern,line)]
    body=''.join(lines)
    if body and not body.endswith('\n'):body+='\n'
    return (body+''.join(key+'='+settings[key]+'\n' for key in MAIL_KEYS)).encode()

def write_private(content):
    # Temporary and final files readable only by the owner. No separate plaintext backup.
    with tempfile.NamedTemporaryFile(dir=APP,prefix='.env-',delete=False) as f:
        tmp=Path(f.name)
        try:
            f.write(content)
            f.flush()
            os.fsync(f.fileno())
            os.replace(tmp,ENV)
        finally:tmp.unlink(missing_ok=True)

def smtp(settings=None):
    with smtplib.SMTP(HOST,PORT,timeout=12) as client:
        client.ehlo()
        client.starttls(context=ssl.create_default_context())
        client.ehlo()
        if settings:client.login(settings['MAIL_USERNAME'],settings['MAIL_PASSWORD'])

def command(*args,env=None):
    result=subprocess.run(args,cwd=APP,env=env,capture_output=True,timeout=120)
    if result.returncode:raise RuntimeError('Không thực hiện được lệnh quản lý ứng dụng.')
    return result.stdout

def compose(*args):
    env={k:v for k,v in os.environ.items() if k not in MAIL_KEYS+BANK_KEYS}
    return command('docker','compose','--env-file','.env',*args,env=env)

def config():
    return json.loads(compose('config','--format','json'))['services']['web']['environment']

def restart():
    compose('up','-d','--no-deps','--no-build','--force-recreate','web')

def check_web():
    opener=urllib.request.build_opener(urllib.request.ProxyHandler({}))
    for _ in range(60):
        try:
            with opener.open('http://127.0.0.1:8080/tai-khoan/quen-mat-khau',timeout=4) as res:
                html=res.read(300000)
            if b'recovery.css' in html and b'disabled' not in html:return True
        except OSError:pass
        time.sleep(2)
    return False

def preflight(dry=False):
    if ENV.is_symlink() or not ENV.is_file() or not (APP/'compose.yaml').is_file():
        raise ValueError('Không tìm thấy cấu hình của cửa hàng.')
    if command('git','ls-files','--','.env').strip():
        raise ValueError('Git đang theo dõi .env. Dừng để bảo vệ mật khẩu.')
    if not dry and subprocess.run(['git','check-ignore','-q','--','.env'],cwd=APP).returncode:
        exclude=APP/command('git','rev-parse','--git-path','info/exclude').decode().strip()
        exclude.parent.mkdir(parents=True,exist_ok=True)
        with exclude.open('a') as f:f.write('\n.env\n')
        command('git','check-ignore','-q','--','.env')
    live=compose('ps','-q','web').decode().split()
    if len(live)!=1:raise ValueError('Hãy bật dịch vụ web trước khi cấu hình.')
    raw=json.loads(command('docker','inspect',live[0]))[0]['Config']['Env']
    running=dict(e.split('=',1) for e in raw if '=' in e)
    old=config()
    if any(str(val or '')!=running.get(k,'') for k,val in old.items() if k not in MAIL_KEYS):
        raise ValueError('Cấu hình web đang chạy khác với .env. Dừng để giữ nguyên các thiết lập khác.')
    return old

def apply(settings,before):
    original=ENV.read_bytes()
    updated=replace_mail(original,settings)
    if ENV.read_bytes()!=original:raise ValueError('Cấu hình vừa thay đổi. Hãy chạy lại.')
    restarted=False
    try:
        write_private(updated)
        if config()!={**before,**settings}:raise RuntimeError('Cấu hình Compose không khớp.')
        restarted=True
        restart()
        if not check_web():raise RuntimeError('Chưa xác nhận được dịch vụ web.')
    except BaseException:
        if ENV.read_bytes()==updated:
            write_private(original)
            if restarted:restart()
            print('Đã khôi phục cấu hình cũ.')
        raise

def main():
    parser=argparse.ArgumentParser()
    parser.add_argument('--kiem-tra',action='store_true',help='Chỉ kiểm tra máy chủ và kết nối TLS, không đăng nhập.')
    opts=parser.parse_args()
    if opts.kiem_tra:
        cfg=preflight(dry=True)
        print('Cấu hình SMTP hiện tại:', 'đã có' if all(cfg.get(k) for k in ('MAIL_HOST','MAIL_FROM','MAIL_USERNAME','MAIL_PASSWORD')) else 'chưa đủ',flush=True)
        smtp()
        print('Đã kết nối Gmail qua TLS. Chưa đăng nhập và chưa gửi thư.')
        return
    if not sys.stdin.isatty():raise ValueError('Hãy chạy trực tiếp trong Terminal của Codespaces.')
    before=preflight()
    print('MENS STORE · Cài Gmail gửi mã xác nhận')
    print('Sau khi Gmail xác thực thành công, chương trình sẽ cập nhật các mục MAIL_ trong .env và khởi động lại dịch vụ web.')
    print('Tạo mật khẩu ứng dụng tại https://myaccount.google.com/apppasswords sau khi bật Xác minh 2 bước.')
    address=input('Địa chỉ Gmail gửi mã của cửa hàng: ')
    warnings.simplefilter('error', getpass.GetPassWarning)
    secret=getpass.getpass('Mật khẩu ứng dụng 16 ký tự (ẩn khi nhập): ')
    settings=gmail_settings(address,secret)
    print('Đang kiểm tra đăng nhập Gmail qua TLS...',flush=True)
    smtp(settings)
    print('Gmail đã xác thực. Đang cập nhật dịch vụ web...',flush=True)
    apply(settings,before)
    print('GMAIL OK · Đã bật gửi mã. Hãy chọn Quên mật khẩu trên một tài khoản thử đã đăng ký để kiểm tra hộp thư.')

if __name__=='__main__':
    try:main()
    except smtplib.SMTPAuthenticationError:
        sys.exit('Gmail chưa xác thực. Kiểm tra địa chỉ và mật khẩu ứng dụng, không dùng mật khẩu đăng nhập Google.')
    except (smtplib.SMTPException,ssl.SSLError,TimeoutError,ConnectionError):
        sys.exit('Không kết nối được SMTP của Gmail qua TLS. Kiểm tra mạng và thử lại.')
    except (KeyboardInterrupt,EOFError):sys.exit('Đã dừng cấu hình.')
    except ValueError as error:
        if type(error) is ValueError:sys.exit(str(error))
        sys.exit('Không đọc được cấu hình. Hãy kiểm tra ứng dụng.')
    except Exception:sys.exit('Chưa hoàn thành cấu hình. Hãy kiểm tra dịch vụ web và Docker. Không chia sẻ nội dung .env.')
