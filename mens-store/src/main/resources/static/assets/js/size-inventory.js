/* MENS STORE inventory details: accessible dialog + fallback link, no business logic changes. */
(() => {
  'use strict';
  const form = document.querySelector('[data-mens-size-form]');
  if (form) {
    const fields = Array.from(form.querySelectorAll('input[name^="size_"]'));
    const totalEl = form.querySelector('[data-mens-size-total]');
    const oldTotal = Number(form.dataset.currentTotal || 0);
    const managed = form.dataset.managed === 'true';
    const reason = form.querySelector('input[name="reason"]');
    const summary = form.querySelector('.inventory-v2__edit-summary');
    const update = () => {
      const total = fields.reduce((sum, el) => sum + (Number(el.value) || 0), 0);
      if (totalEl) totalEl.textContent = total.toLocaleString('vi-VN');
      if (summary) summary.classList.toggle('is-warning', !managed && total !== oldTotal);
      if (reason) reason.required = managed && total !== oldTotal;
    };
    fields.forEach(el => el.addEventListener('input', update));
    const validation = form.querySelector('[data-size-validation]');
    const check = () => {
      const values = fields.map(field => Number(field.value));
      const invalid = values.some(n => !Number.isSafeInteger(n) || n < 0 || n > 1000000);
      const total = values.reduce((sum, n) => sum + n, 0);
      if (validation) {
        validation.textContent = invalid ? 'Mỗi size phải có số nguyên từ 0 đến 1.000.000.' :
          (!managed && total !== oldTotal ?
           `Lần phân bổ đầu: tổng các size phải bằng ${oldTotal.toLocaleString('vi-VN')} sản phẩm. Đang nhập ${total.toLocaleString('vi-VN')}.` :
           'Số lượng từng size sẽ được lưu riêng; tổng kho được đồng bộ tự động.');
        validation.classList.toggle('is-warning', invalid || (!managed && total !== oldTotal));
      }
      return !invalid && (managed || total === oldTotal) && total <= 1000000;
    };
    fields.forEach(field => field.addEventListener('input', check));
    form.addEventListener('submit', event => {
      if (!check()) {
        event.preventDefault();
        fields.find(field => !field.checkValidity())?.focus();
      }
    });
    update();
    check();
  }

  const cards = Array.from(document.querySelectorAll('[data-inventory-open]'));
  const search = document.querySelector('[data-inventory-search]');
  const filter = document.querySelector('[data-inventory-filter]');
  const empty = document.querySelector('[data-inventory-empty]');
  const refreshList = () => {
    const query = (search?.value || '').trim().toLocaleLowerCase('vi-VN');
    const mode = filter?.value || 'all';
    let visible = 0;
    for (const card of cards) {
      const text = `${card.dataset.name || ''} ${card.dataset.sku || ''} ${card.dataset.category || ''}`.toLocaleLowerCase('vi-VN');
      const stock = Number(card.dataset.total || 0);
      const show = text.includes(query) && (mode === 'all' || (mode === 'low' && stock <= 10) || (mode === 'active' && card.dataset.active === 'true'));
      card.hidden = !show;
      if (show) visible++;
    }
    if (empty) empty.hidden = visible > 0 || cards.length === 0;
  };
  search?.addEventListener('input', refreshList);
  filter?.addEventListener('change', refreshList);

  const dialog = document.querySelector('[data-inventory-dialog]');
  if (!dialog || typeof dialog.showModal !== 'function') return;
  let returnFocus = null;
  let serial = 0;
  const sel = attr => dialog.querySelector(`[data-inventory-${attr}]`);
  const money = amount => (Number(amount) || 0).toLocaleString('vi-VN') + ' ₫';
  const fallbackImg = '/images/products/default.svg';
  const close = () => { if (dialog.open) dialog.close(); };
  sel('close')?.addEventListener('click', close);
  dialog.addEventListener('close', () => { returnFocus?.focus(); });
  dialog.addEventListener('click', event => { if (event.target === dialog) close(); });

  for (const card of cards) {
    card.addEventListener('click', async event => {
      if (event.metaKey || event.ctrlKey || event.shiftKey || event.altKey || event.button !== 0) return;
      const id = Number(card.dataset.id);
      if (!Number.isSafeInteger(id) || id <= 0) return;
      event.preventDefault();
      serial++;
      const thisRequest = serial;
      returnFocus = card;
      sel('name').textContent = card.dataset.name || 'Sản phẩm';
      sel('sku').textContent = (card.dataset.sku || '') + ' · ' + (card.dataset.category || '');
      sel('color').textContent = card.dataset.color || 'Theo mẫu';
      sel('price').textContent = money(card.dataset.price);
      sel('total').textContent = 'Tổng kho: ' + Number(card.dataset.total || 0).toLocaleString('vi-VN');
      const img = sel('image');
      img.src = (card.dataset.image || '').startsWith('/') ? card.dataset.image : fallbackImg;
      img.alt = card.dataset.name || 'Sản phẩm';
      const options = sel('options');
      options.replaceChildren();
      sel('selected').textContent = 'Đang tải tồn kho theo size...';
      sel('edit').href = card.href;
      if (!dialog.open) dialog.showModal();
      try {
        const response = await fetch('/quan-tri/ton-kho-size/' + id + '/du-lieu', { credentials: 'same-origin', headers: { 'Accept': 'application/json' } });
        if (!response.ok) throw new Error('status ' + response.status);
        const data = await response.json();
        if (thisRequest !== serial || !dialog.open) return;
        if (!data.managed || !Array.isArray(data.sizes)) {
          sel('selected').textContent = 'Mẫu chưa phân bổ số lượng theo size. Mở “Điều chỉnh tồn kho” để kiểm kê.';
          return;
        }
        sel('selected').textContent = 'Chọn size để xem số lượng còn trong kho.';
        for (const size of data.sizes) {
          const qty = Number(size.quantity) || 0;
          const option = document.createElement('button');
          option.type = 'button';
          option.className = 'inventory-v2__option' + (qty === 0 ? ' is-out' : (qty <= 5 ? ' is-low' : ''));
          option.disabled = qty === 0;
          option.setAttribute('aria-pressed', 'false');
          const label = document.createElement('b');
          label.textContent = 'Size ' + size.label;
          const count = document.createElement('small');
          count.textContent = qty === 0 ? 'Hết hàng' : ('Còn ' + qty);
          option.append(label, count);
          if (qty > 0) option.addEventListener('click', () => {
            options.querySelectorAll('.inventory-v2__option').forEach(o => {
              o.classList.remove('is-selected'); o.setAttribute('aria-pressed', 'false');
            });
            option.classList.add('is-selected'); option.setAttribute('aria-pressed', 'true');
            sel('selected').textContent = 'Size ' + size.label + ': còn ' + qty + ' sản phẩm.';
          });
          options.append(option);
        }
      } catch (error) {
        if (thisRequest === serial && dialog.open) sel('selected').textContent = 'Chưa tải được số lượng theo size. Vẫn có thể mở trang chi tiết để kiểm tra.';
      }
    });
  }
})();
