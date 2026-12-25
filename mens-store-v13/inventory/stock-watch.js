(() => {
  'use strict';
  const panel = document.querySelector('#stock-watch');
  if (!panel) return;
  const notice = panel.querySelector('.iw-notice');
  const active = () => panel.querySelector('.iw-edit:not([hidden])');
  const url = panel.classList.contains('iw-full') ? location.href : panel.dataset.preview;
  let timer, saving = false, revision = 0, loading = false;

  function notify(text, bad=false) {
    clearTimeout(timer);
    notice.classList.toggle('iw-bad',bad);
    notice.textContent = text;
    notice.hidden = false;
    timer = setTimeout(() => { notice.hidden = true; },bad ? 9000 : 5000);
  }
  function showError(form, text) {
    const error = form.querySelector('.iw-error');
    error.textContent = text;
    error.hidden = !text;
  }
  function preview(form) {
    const inputs = [...form.querySelectorAll('input[type=number]')];
    const sum = inputs.reduce((n,e)=>n+Number(e.value),0);
    const before = Number(form.elements.snapshot_total.value);
    const alloc = form.elements.snapshot_managed.value === 'false' && before>0;
    form.querySelector('output').textContent = Number.isInteger(sum) ? sum : '—';
    const message = sum>1000000 ? 'Tổng tồn tối đa 1.000.000.' :
        alloc && sum!==before ? 'Cần chia đủ '+before+' sản phẩm. Hiện đã chia '+sum+'.' : '';
    showError(form, message);
    return !message;
  }
  function close(form) {
    form.reset();
    form.hidden = true;
    const button = form.closest('.iw-row').querySelector('[data-iw-edit]');
    button.setAttribute('aria-expanded','false');
    button.focus({preventScroll:true});
  }
  function busy() {
    return active() || saving || panel.querySelector('.iw-more[open]');
  }
  async function refresh(mode='auto') {
    const afterSave = mode==='saved';
    if (!afterSave && (busy() || loading)) return;
    const id = ++revision;
    loading = true;
    try {
      const res = await fetch(url,{cache:'no-store',redirect:'error',signal:AbortSignal.timeout(15000)});
      if (!res.ok) throw new Error();
      const doc = new DOMParser().parseFromString(await res.text(),'text/html');
      const view = doc.querySelector('#stock-watch .iw-live');
      if (!view) throw new Error();
      if (id!==revision || (!afterSave && busy())) return;
      if (mode==='auto' && (panel.contains(document.activeElement) || document.hidden)) return;
      panel.querySelector('.iw-live').replaceWith(view);
      const count = doc.querySelector('.iw-catalog .ms-count span');
      if (count) document.querySelector('.iw-catalog .ms-count span')?.replaceWith(count);
      if (mode==='manual') notify('Đã cập nhật số lượng mới nhất.');
      return true;
    } catch {
      if (!afterSave && id===revision) notify('Chưa thể cập nhật kho. Hãy tải lại trang và kiểm tra phiên đăng nhập.',true);
      return false;
    } finally {if (id===revision) loading=false;}
  }
  document.addEventListener('click', e=>{
    panel.querySelectorAll('details.iw-more[open]').forEach(d=>{if (!d.contains(e.target)) d.open=false;});
    const btn = e.target.closest('[data-iw-sync],[data-iw-edit],[data-iw-cancel]');
    if (!btn || !panel.contains(btn) || saving) return;
    const open = active();
    if (btn.hasAttribute('data-iw-cancel')) {close(open);return;}
    if (open) {
      notify('Lưu hoặc hủy thay đổi trước khi tiếp tục.',true);
      open.scrollIntoView({block:'center'});
      return;
    }
    if (btn.hasAttribute('data-iw-sync')) {refresh('manual');return;}
    const form = btn.closest('.iw-row').querySelector('.iw-edit');
    form.hidden=false;
    btn.setAttribute('aria-expanded','true');
    preview(form);
    const input = form.querySelector('.iw-urgent input[type=number]') || form.querySelector('input[type=number]');
    input.focus({preventScroll:true});
    input.select();
    form.scrollIntoView({block:'nearest'});
  });
  panel.addEventListener('input', e=>{
    if (e.target.matches('.iw-fields input[type=number]')) preview(e.target.form);
  });
  panel.addEventListener('submit', async e=>{
    const form = e.target;
    if (!form.matches('.iw-edit')) return;
    e.preventDefault();
    if (saving || !preview(form)) return;
    if (!form.elements.reason.value.trim()) {showError(form,'Hãy ghi lý do điều chỉnh.');return;}
    saving=true;
    revision++;
    loading=false;
    const sku = form.closest('.iw-row').dataset.sku;
    const data = new FormData(form);
    const elements = [...form.querySelectorAll('input,button')];
    elements.forEach(el=>el.disabled=true);
    try {
      const response = await fetch(form.action,{method:'POST',body:data,headers:{'X-Stock-Edit':'1'},
          redirect:'error',signal:AbortSignal.timeout(20000)});
      const result = await response.json();
      if (!response.ok || !result.saved) {
        showError(form,result.message || 'Chưa lưu được. Kiểm tra số lượng hoặc tải lại trang.');
        return;
      }
      const ok = await refresh('saved');
      if (ok) notify('Đã lưu '+sku+' · Tổng tồn mới '+form.querySelector('output').textContent+'.');
      else {close(form);notify('Đã lưu '+sku+'. Hãy tải lại trang để xem tồn kho mới.',true);}
    } catch {
      showError(form,'Chưa xác nhận được kết quả. Hãy tải lại để kiểm tra trước khi lưu tiếp.');
    } finally {
      saving=false;
      elements.forEach(el=>el.disabled=false);
    }
  });
  setInterval(()=>{if (!document.hidden) refresh();},60000);
  document.addEventListener('visibilitychange',()=>{if (!document.hidden) refresh();});
})();
