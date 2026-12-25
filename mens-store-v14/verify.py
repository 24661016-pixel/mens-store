"""Integration test for a packaged store. Creates only a temporary loopback test app and an isolated MySQL container."""
from contextlib import contextmanager
from pathlib import Path
import html, json, os, re, secrets, socket, subprocess as sp, sys, time, tempfile
import urllib.request as http
from urllib.error import HTTPError
from urllib.parse import urlencode

app=Path(sys.argv[1]).resolve()
jar=app/'target/mens-store.jar'
if not jar.exists():raise SystemExit('First run mvn package')
java=str(Path(os.environ['JAVA_HOME'])/'bin/java')
name='ms14-test-'+secrets.token_hex(5)
admin='admin'+secrets.token_hex(6)
secret=secrets.token_hex(18)
dbpass=secrets.token_hex(20)
with socket.socket() as sock:
    sock.bind(('127.0.0.1',0))
    port=sock.getsockname()[1]
base='http://127.0.0.1:'+str(port)
def docker(*args, **options):
    if args[0]=='exec':
        args=('exec','--env','MYSQL_PWD',*args[1:])
        options['env']={**os.environ,'MYSQL_PWD':dbpass}
    return sp.check_output(['docker',*args],**options)
def sql(query):
    return docker('exec','-i',name,'mysql','--default-character-set=utf8mb4','-N','-ums14','-D','trial',input=query.encode()).decode().strip()

@contextmanager
def server(work, env):
    print('Starting test application...',flush=True)
    log=work/'web-test.log'
    with log.open('wb') as out:
        proc=sp.Popen([java,'-Xmx448m','-jar',str(jar),'--server.address=127.0.0.1','--server.port='+str(port)],
                     cwd=work,env=env,stdout=out,stderr=sp.STDOUT)
    try:
        for i in range(125):
            if proc.poll() is not None:raise RuntimeError("App stopped")
            try:
                with socket.create_connection(('127.0.0.1',port),timeout=1):pass
                if 'Started MensStoreApplication' in log.read_text():break
            except OSError:pass
            time.sleep(0.8)
        else:raise RuntimeError("App timeout")
        # Spring logs Started before CommandLineRunner commits the initial catalog.
        for attempt in range(40):
            if proc.poll() is not None: raise RuntimeError("App stopped during initialization")
            count = int(sql("SELECT COUNT(*) FROM san_pham"))
            if count: break
            if not attempt: print("Waiting for initial catalog commit",flush=True)
            time.sleep(0.4)
        else: raise RuntimeError("The product catalog was not seeded")
        yield
    except Exception:
        lines=[x[:200] for x in log.read_text().splitlines() if 'Caused by:' in x or 'ERROR ' in x]
        print('\n'.join(lines[-7:]).replace(secret,'***').replace(dbpass,'***'))
        raise
    finally:
        if proc.poll() is None:proc.terminate()
        proc.wait(timeout=25)

def client():
    return http.build_opener(http.ProxyHandler({}),http.HTTPCookieProcessor())
def get(c,path,data=None,status=200):
    try:
        resp=c.open(http.Request(base+path,headers={"Accept":"application/json" if path.startswith("/api/") else "text/html"}), None if data is None else urlencode(data).encode(),timeout=18)
    except HTTPError as e:resp=e
    text=resp.read().decode()
    assert resp.status==status,(path,resp.status,status);print(path,resp.status,flush=True)
    return text
def send(c,path,form=None,**data):
    doc=get(c,form or path)
    token=re.search(r'name="_csrf"[^>]*value="([^"]+)"',doc)
    assert token,('missing csrf',form or path)
    return get(c,path,dict(data,_csrf=html.unescape(token[1])))
def check():
    c=client()
    assert sql("select count(*) from san_pham")=='20'
    assert sql("select count(*) from san_pham p where so_luong_ton<>(select coalesce(sum(quantity),0) from mens_size_stock where san_pham_id=p.san_pham_id)")=='0'
    print('PASS initial seed, sum per size',flush=True)
    assert '/lien-he' in get(c,'/')
    for path,count in [('/san-pham',12),('/san-pham?page=1',8),('/san-pham?min=99999999',0),('/san-pham?danh_muc=2',3),('/san-pham?q=jeans',1)]:
        page=get(c,path)
        actual=page.count('class="product-card"')
        assert actual==count,(path,count,actual)
    link=get(c,'/san-pham?min=1&max=99999999&sap_xep=gia-tang')
    assert 'page=1' in link and 'min=1' in link and 'max=99999999' in link
    assert 'ms-field-error' in get(c,'/san-pham?min=1000&max=5')
    assert 'Sản phẩm liên quan' in get(c,'/san-pham/1')
    assert 'Không tìm thấy trang' in get(c,'/san-pham/999999',status=404)
    assert 'Không tìm thấy trang' in get(c,'/missing-demo',status=404)
    assert 'Yêu cầu chưa hoàn tất' in get(c,'/san-pham?min=wrong',status=400)
    print('PASS pages, filters, related, 400/404',flush=True)
    assert 'Email chưa đúng' in send(c,'/lien-he',name='An',email='bad',message='Demo')
    assert sql("select count(*) from ms_contact")=='0'
    assert 'đã nhận liên hệ' in send(c,'/lien-he',name='An',email='an@example.test',message='Kiem tra size M')
    assert sql("select count(*) from ms_contact")=='1'
    print('PASS contact validation and persistence',flush=True)
    user='guest'+secrets.token_hex(4)+'@example.test'
    pw='Aa1!'+secrets.token_hex(8)
    addr=dict(fullName='Nguyễn An',email=user,phone='0900123456',address='Địa chỉ dùng thử',birthday='2003-01-01')
    send(c,'/dang-ky',password=pw,confirmPassword=pw,**addr)
    def login(client,p):
        return send(client,'/dang-nhap','/tai-khoan/dang-nhap',username=user,matKhau=p,loginType='customer')
    assert '/tai-khoan/chinh-sua' in login(c,pw),'registration/login'
    assert 'Bạn chưa có quyền' in get(c,'/admin',status=403)
    assert 'Bạn chưa có quyền' in get(c,'/quan-tri',status=403)
    assert 'Trần An' in send(c,'/tai-khoan/chinh-sua',fullName='Trần An',address='Địa chỉ mới',birthday='2001-02-03')
    assert sql("select ho_ten from tai_khoan limit 1")=='Trần An'
    new='Bb1!'+secrets.token_hex(8)
    assert 'chưa đúng' in send(c,'/tai-khoan/doi-mat-khau',current='wrong',replacement=new,confirmation=new)
    assert 'Đổi mật khẩu thành công' in send(c,'/tai-khoan/doi-mat-khau',current=pw,replacement=new,confirmation=new)
    assert '/tai-khoan/chinh-sua' not in login(c,pw)
    assert '/tai-khoan/chinh-sua' in login(c,new)
    print('PASS profile, password change, authentication, 403',flush=True)
    send(c,'/gio-hang/them','/tai-khoan',id=1,size='M',quantity=1)
    checkout=get(c,'/dat-hang')
    token=re.search(r'name="checkoutToken"[^>]*value="([^"]+)"',checkout)
    csrf=re.search(r'name="_csrf"[^>]*value="([^"]+)"',checkout)
    assert token and csrf,'checkout'
    get(c,'/dat-hang',dict(addr,_csrf=csrf[1],checkoutToken=token[1],paymentMethod='COD'))
    assert sql("select count(*) from don_hang where trang_thai='CHO_XAC_NHAN'")=='1','COD'
    assert sql("select count(*) from chi_tiet_don_hang")=='1'
    print('PASS cart and COD',flush=True)
    a=client()
    send(a,'/dang-nhap',username=admin,matKhau=secret)
    assert 'Kiem tra size M' in get(a,'/quan-tri/lien-he')
    assert json.loads(get(a,'/api/v1/products'))['total']==20
    doc=send(a,'/quan-tri/ai/phan-tich','/quan-tri/ai',kind='local')
    assert 'PHÂN NHÓM SẢN PHẨM' in doc and '20 mẫu' in doc,'local analysis'
    link=re.search(r'href="(/quan-tri/ai/bao-cao/[^"]+)"',doc)
    assert link and 'PHÂN NHÓM SẢN PHẨM' in get(a,link[1]),'archive'
    print('PASS admin, REST, local AI, saved report',flush=True)


def product_photo():
    """Submit the real admin multipart form, then retrieve its PNG as a guest."""
    from base64 import b64decode
    a=client()
    send(a,'/dang-nhap',username=admin,matKhau=secret)
    form=get(a,'/quan-tri/san-pham/them')
    assert 'multipart/form-data' in form and 'name="file"' in form
    token=re.search(r'name="_csrf"[^>]*value="([^"]+)"',form)
    assert token
    fields=dict(_csrf=html.unescape(token[1]),sku='TRIALPNG14',name='Mẫu thử ảnh',
                price='135000',categoryId='1',stock='0',active='true',
                description='Dữ liệu thử',specifications='Cotton')
    png=b64decode('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=')
    boundary='MS'+secrets.token_hex(20)
    start='--'+boundary+'\r\nContent-Disposition: form-data; name='
    parts=[(start+'"'+k+'"\r\n\r\n'+v+'\r\n').encode() for k,v in fields.items()]
    parts.append((start+'"file"; filename="trial.png"\r\nContent-Type: image/png\r\n\r\n').encode())
    body=b''.join(parts)+png+('\r\n--'+boundary+'--\r\n').encode()
    request=http.Request(base+'/quan-tri/san-pham/luu',data=body,
            headers={'Content-Type':'multipart/form-data; boundary='+boundary,'Accept':'text/html'})
    with a.open(request,timeout=20) as response:
        assert response.status==200
    row=sql("select san_pham_id,hinh_anh from san_pham where ma_san_pham='TRIALPNG14'")
    assert row,'Admin did not save image'
    item,image=row.split('\t')
    assert re.fullmatch(r'uploads/[a-f0-9-]+\.png',image)
    guest=client()
    assert '/'+image in get(guest,'/san-pham/'+item)
    with guest.open(base+'/'+image,timeout=10) as response:
        assert response.headers.get_content_type()=='image/png' and response.read(8)==png[:8]
    print('PASS multipart image, product detail and public PNG',flush=True)

def postman(tmp):
    """Set NEWMAN to a local Newman executable to also run the collection."""
    if not os.environ.get('NEWMAN'):
        print('Postman skipped (set NEWMAN to run)')
        return
    collection=tmp/'suite.json'
    source=(app/'mens-store.postman_collection.json').read_text()
    collection.write_text(source.replace('http://localhost:8080',base))
    values=dict(baseUrl=base,adminLogin=admin,adminPassword=secret)
    envfile=tmp/'postman-temporary.json'
    envfile.write_text(json.dumps({'name':'isolated-test','values':[
        {'key':k,'value':v,'enabled':True} for k,v in values.items()]}))
    sp.run([os.environ['NEWMAN'],'run',str(collection),'-e',str(envfile),
        '--color','off','--reporters','cli','--reporter-cli-no-console'],check=True)

with tempfile.TemporaryDirectory(prefix='mens14-check-') as folder:
    tmp=Path(folder)
    dbvars=dict(MYSQL_ROOT_PASSWORD=secrets.token_hex(22),MYSQL_DATABASE='trial',MYSQL_USER='ms14',MYSQL_PASSWORD=dbpass)
    docker('run','--rm','-d','--name',name,'-p','127.0.0.1::3306',
           *sum((['-e',k] for k in dbvars),[]),'mysql:8.0','--innodb-buffer-pool-size=64M','--performance-schema=OFF',
           env={**os.environ,**dbvars})
    try:
        endpoint=docker('port',name,'3306/tcp').decode().strip()
        assert endpoint.startswith('127.0.0.1:')
        env=dict(PATH=os.environ['PATH'],HOME=folder,LANG='C.UTF-8',APP_ADMIN_USERNAME=admin,APP_ADMIN_PASSWORD=secret,
            DB_USER='ms14',DB_PASSWORD=dbpass,DB_URL='jdbc:mysql://'+endpoint+'/trial?useSSL=false&allowPublicKeyRetrieval=true&connectionTimeZone=Asia/Ho_Chi_Minh',
            SHOP_UPLOAD_DIR=str(tmp/'uploads'),AI_ENABLED='false')
        print('MySQL instance',name,flush=True)
        for _ in range(60):
            try:
                if docker('exec',name,'mysql','--protocol=TCP','-h127.0.0.1','-ums14','-N','trial','-e','select 1',stderr=sp.DEVNULL).strip()==b'1':break
            except sp.CalledProcessError:
                if not docker('ps','-q','--filter','name='+name).strip():raise RuntimeError('Temporary DB exited')
            time.sleep(1)
        else:raise RuntimeError("Test DB timeout")
        print('DB ready',flush=True)
        sql((app/'sql/mens_store.sql').read_text())
        with server(tmp,env):check()
        with server(tmp,env):
            assert sql('select count(*) from san_pham')=='20'
            assert sql('select count(*) from don_hang')=='1'
            assert sql('select count(*) from ms_contact')=='1'
            print('PASS restart with existing data',flush=True)
            postman(tmp)
            product_photo()
        print('ALL ENABLED CHECKS PASSED.')
    finally:
        if docker('ps','-q','--filter','name='+name).strip(): docker('stop','-t','8',name)
