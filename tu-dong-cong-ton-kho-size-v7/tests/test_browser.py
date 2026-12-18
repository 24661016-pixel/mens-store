from pathlib import Path
import tempfile
from playwright.sync_api import sync_playwright

bundle=Path(__file__).resolve().parents[1]
js=bundle/'src/main/resources/static/assets/js/stock-intake-v7.js'

def form(managed,total,sizes,id):
    html=f'<article id="product-{id}" class="msiv5-item" data-msiv5-name="Polo" data-msiv5-sku="SP{id}" data-msiv5-managed="{str(managed).lower()}" data-msiv5-mismatch="false"><details><summary>SP</summary><form class="msiv5-form" data-msiv5-managed="{str(managed).lower()}" data-msiv5-current="{total}">'
    if managed:html+='<select data-msiv7-mode><option value="add">Nhập thêm</option><option value="set">Kiểm kê</option></select>'
    html+='<span data-msiv7-hint></span><span data-msiv7-total-caption></span><b data-msiv5-sum></b><div data-msiv5-status></div>'
    for code,amount in sizes.items():
        html+=f'<input name="snapshot_{code}" type="hidden" value="{amount}"><input name="size_{code}" type="hidden" value="{amount}" data-msiv7-target><input data-msiv5-quantity data-msiv7-size="{code}" type="number" value="{amount if managed else ""}">'
    html+='<input data-msiv5-reason name="reason"><button data-msiv5-save disabled>Save</button></form></details></article>'
    return html

with tempfile.TemporaryDirectory() as td:
    p=Path(td)/'test.html'
    size={'S':4,'M':8,'L':10,'XL':7,'XXL':2}
    zero={'S':0,'M':0,'L':0,'XL':0,'XXL':0}
    html='<!doctype html><html><body>'+form(True,31,size,8)+form(False,0,zero,9)+'<script>'+js.read_text(encoding='utf-8')+'</script></body></html>'
    p.write_text(html,encoding='utf-8')
    with sync_playwright() as pw:
        browser=pw.chromium.launch(headless=True,executable_path='/usr/bin/chromium',args=['--no-sandbox','--disable-dev-shm-usage'])
        page=browser.new_page()
        page.on('pageerror', lambda exc: print('JS ERROR',str(exc)))
        page.set_content(html,wait_until='load',timeout=10000)
        page.locator('#product-8 details').evaluate('(el) => el.open = true')
        page.locator('#product-9 details').evaluate('(el) => el.open = true')
        managed=page.locator('#product-8')
        assert managed.locator('[data-msiv5-sum]').text_content()=='31'
        assert managed.locator('[data-msiv5-save]').is_disabled()
        managed.locator('[data-msiv7-size="L"]').fill('5')
        assert managed.locator('[data-msiv5-sum]').text_content()=='36'
        assert managed.locator('input[name="size_L"]').input_value()=='15'
        assert managed.locator('[data-msiv5-save]').is_disabled()
        managed.locator('[data-msiv5-reason]').fill('Nhập thêm hàng')
        assert managed.locator('[data-msiv5-save]').is_enabled()
        managed.locator('[data-msiv7-mode]').select_option('set')
        assert managed.locator('[data-msiv7-size="L"]').input_value()=='10'
        managed.locator('[data-msiv7-size="L"]').fill('12')
        assert managed.locator('[data-msiv5-sum]').text_content()=='33'
        assert managed.locator('input[name="size_L"]').input_value()=='12'
        unmanaged=page.locator('#product-9')
        assert unmanaged.locator('[data-msiv5-save]').is_disabled()
        for code in zero:unmanaged.locator(f'[data-msiv7-size="{code}"]').fill('0')
        unmanaged.locator('[data-msiv7-size="S"]').fill('3')
        assert unmanaged.locator('[data-msiv5-sum]').text_content()=='3'
        assert unmanaged.locator('[data-msiv5-save]').is_disabled()
        unmanaged.locator('[data-msiv5-reason]').fill('Nhập kho lần đầu')
        assert unmanaged.locator('[data-msiv5-save]').is_enabled()
        browser.close()
    print('PASS: browser preview sums sizes live, adds only deltas, retains absolute field on submit, first receipt requires reason')
