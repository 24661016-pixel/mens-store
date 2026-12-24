"""Match the storefront to its own pre-V13 backup without extracting an older shop ZIP."""
from pathlib import Path
import json
import shutil
import tempfile

def _regular(base,key):
    file=base/key
    if file.resolve()!=file or (file.exists() and not file.is_file()):
        raise ValueError('Đường dẫn không hợp lệ '+key)
    return file

def restore(root,here,java,res,marker,generate):
    templates=res+'templates/'
    assets=res+'static/assets/studio/'
    shop=java+'controller/ShopController.java'
    style=res+'static/assets/css/style.css'
    main=[shop,templates+'home.mens.html',templates+'products.html',templates+'fragments.html']
    if not (marker in (root/shop).read_text() or marker in (root/main[3]).read_text()
            or 'ms-hero' in (root/main[1]).read_text()):
        return {}
    known={templates+p.relative_to(here/'templates').as_posix()
           for p in (here/'templates').rglob('*.html') if 'admin' not in p.relative_to(here/'templates').parts}
    known.update(assets+p.name for p in (here/'assets').glob('*.webp'))
    candidates=[b for b in Path.home().glob('mens-store-v13-*')
                if b.is_dir() and not b.is_symlink() and (b/'new-files.json').is_file()
                and all((b/key).is_file() for key in main)]
    for backup in sorted(candidates,key=lambda b:(b/'new-files.json').stat().st_mtime_ns,reverse=True):
        if marker in _regular(backup,shop).read_text() or 'ms-hero' in _regular(backup,main[1]).read_text():
            continue
        try:
            added=json.loads(_regular(backup,'new-files.json').read_text())
        except (ValueError,OSError):
            continue
        if not isinstance(added,list) or not all(isinstance(k,str) for k in added):continue
        # Never take arbitrary paths from the manifest. Only the old installer’s public files qualify.
        keys={shop}
        for path in (backup/templates).rglob('*.html'):
            key=path.relative_to(backup).as_posix()
            if not key.startswith(templates+'admin/'):keys.add(key)
        if (backup/style).is_file():keys.add(style)
        keys.update(k for k in known if k in added or (backup/k).is_file())
        # Reconstruct the written bytes before considering any replacement. No commands
        # or scripts from a backup are executed, and no secrets or SQL files are copied.
        with tempfile.TemporaryDirectory() as work:
            sandbox=Path(work).resolve()
            shutil.copytree(root/java,sandbox/java,symlinks=True)
            for key in ['pom.xml',res+'application.properties',style]:
                (sandbox/key).parent.mkdir(parents=True,exist_ok=True)
                shutil.copyfile(_regular(root,key),sandbox/key)
            originals={}
            for key in sorted(keys):
                source=_regular(backup,key)
                if source.is_file():
                    originals[key]=source.read_bytes()
                    (sandbox/key).parent.mkdir(parents=True,exist_ok=True)
                    (sandbox/key).write_bytes(originals[key])
                else:
                    originals[key]=None
            old=generate(sandbox,admin_only=False)
            if not all(k in old for k in main): continue
            # A backup that lacks a currently patched shared page is not complete.
            missing=[p.name for p in (root/templates).rglob('*.html')
                     if not p.is_symlink() and 'admin' not in p.relative_to(root/templates).parts
                     and marker in p.read_text() and p.relative_to(root).as_posix() not in originals]
            if missing:continue
            restore_files={}
            for key,original in originals.items():
                target=_regular(root,key)
                current=target.read_bytes() if target.is_file() else None
                if current==original:continue
                if key not in old or current!=old[key]:
                    raise ValueError('Đã dừng để giữ thay đổi riêng ở '+key+'. Chưa ghi tệp nào.')
                restore_files[key]=original
            print('Đã đối chiếu giao diện trước V13 tại',backup,flush=True)
            return restore_files
    raise ValueError('Thiếu bản sao lưu cửa hàng trước V13 trong thư mục cá nhân. Giữ nguyên ứng dụng.')

