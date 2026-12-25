/* MENS_DETAIL_LIVE_STOCK_V1: real MySQL aggregate and per-size stock on product detail. */
(() => {
  'use strict';
  if (window.__mensDetailLiveStockV1) return;
  window.__mensDetailLiveStockV1 = true;
  const match = location.pathname.match(/^\/san-pham\/(\d+)\/?$/);
  if (!match) return;
  const productId = Number(match[1]);
  const norm = value => String(value ?? '').normalize('NFD').replace(/[\u0300-\u036f]/g, '')
    .toUpperCase().replace(/[^A-Z0-9]/g, '').replace(/^SIZE/, '')
    .replace(/^2XL$/, 'XXL').replace(/^3XL$/, 'XXXL')
    .replace(/^(FREESIZE|FREE|ONESIZE|THEOMAU)$/, 'THEOMAU');
  const integer = value => {
    const n = Number(value);
    return Number.isSafeInteger(n) && n >= 0 ? n : null;
  };
  const create = (tag, cls, text) => {
    const node = document.createElement(tag);
    if (cls) node.className = cls;
    if (text !== undefined) node.textContent = String(text);
    return node;
  };
  let root, grid, message, reload, stock = null, loading = false;
  const sizeButtons = () => grid ? [...grid.querySelectorAll('.mens-quick-size-chip')] : [];
  const buttonCode = btn => {
    if (!btn.dataset.msdsCode) btn.dataset.msdsCode = norm(btn.firstChild?.textContent || btn.textContent);
    return btn.dataset.msdsCode;
  };
  const stockOf = code => stock?.managed ? stock.sizes.find(s => norm(s.code) === norm(code))?.quantity ?? 0 : null;
  const chosenCode = () => {
    const button = sizeButtons().find(b => b.classList.contains('is-selected'));
    if (button) return buttonCode(button);
    const radio = root?.querySelector('table input[type="radio"]:checked');
    return radio ? norm(radio.value) : '';
  };
  const forms = () => [...document.querySelectorAll('.detail-info form')]
    .filter(f => f.querySelector('input[name="quantity"]') || f.querySelector('input[name="size"]'));
  function updateSelection() {
    if (!stock || !root || !message) return;
    const choice = chosenCode();
    const remaining = choice ? stockOf(choice) : null;
    let note;
    if (!stock.managed) {
      note = `Kho tổng: ${stock.total}. Chưa phân bổ số lượng riêng cho từng size.`;
    } else if (!stock.consistent) {
      note = 'Tổng kho và tồn theo size không khớp. Cửa hàng cần kiểm kê trước khi bán.';
    } else if (!choice) {
      note = 'Vui lòng chọn size để kiểm tra số lượng còn hàng.';
    } else if (remaining === 0) {
      note = `Size ${choice} đã hết hàng. Vui lòng chọn size khác.`;
    } else {
      note = `Size ${choice}: còn ${remaining} sản phẩm trong kho (tổng ${stock.total}).`;
    }
    message.textContent = note;
    message.parentElement.classList.toggle('msds-warning', !stock.managed || !stock.consistent);
    message.parentElement.classList.toggle('msds-error', stock.managed && stock.consistent && remaining === 0);
    for (const form of forms()) {
      const qty = form.querySelector('input[name="quantity"]');
      if (!qty) continue;
      // Keep original form and CSRF untouched. The server must validate stock again at checkout.
      const limit = stock.managed && stock.consistent && remaining !== null ? remaining : stock.total;
      qty.max = String(Math.max(0, Math.min(99, limit)));
      if (stock.managed && stock.consistent && remaining !== null && remaining > 0) {
        if (Number(qty.value) > limit) {
          qty.value = String(Math.max(1, Math.min(99, limit)));
          qty.dispatchEvent(new Event('input', { bubbles: true }));
        }
      }
    }
  }
  function render(payload) {
    const total = integer(payload?.total);
    if (total === null) throw Error('Tổng kho không hợp lệ');
    const sizes = (Array.isArray(payload.sizes) ? payload.sizes : []).map(s => ({
      code: typeof s?.code === 'string' ? s.code : '',
      quantity: integer(s?.quantity)
    })).filter(s => s.code && s.quantity !== null);
    stock = { total, managed: payload.managed === true && sizes.length > 0,
      consistent: payload.consistent !== false, sizes };
    for (const btn of sizeButtons()) {
      const code = buttonCode(btn);
      let badge = btn.querySelector('.msds-count');
      if (!badge) { badge = create('small', 'msds-count'); btn.appendChild(badge); }
      btn.classList.add('msds-size');
      if (!btn.dataset.msdsInitialDisabled) {
        btn.dataset.msdsInitialDisabled = btn.disabled ? 'true' : 'false';
      }
      if (!stock.managed) {
        badge.textContent = 'Chưa phân bổ';
        btn.classList.remove('msds-sold-out', 'msds-low');
        btn.disabled = btn.dataset.msdsInitialDisabled === 'true';
        // Preserve any existing disabled state from the original form.
        continue;
      }
      const q = stockOf(code);
      badge.textContent = q === 0 ? 'Hết hàng' : `Còn ${q}`;
      btn.disabled = q === 0 || btn.dataset.msdsInitialDisabled === 'true';
      btn.classList.toggle('msds-sold-out', q === 0);
      btn.classList.toggle('msds-low', q > 0 && q <= 5);
      btn.title = q === 0 ? `Size ${code} đã hết` : `Size ${code}: còn ${q} sản phẩm`;
    }
    // Also annotate the original measurement table if expanded.
    root.querySelectorAll('table tr').forEach(tr => {
      const radio = tr.querySelector('input[type="radio"]');
      if (!radio) return;
      const code = norm(radio.value);
      let badge = tr.querySelector('.msds-legacy-size');
      if (!badge) {
        badge = create('span', 'msds-legacy-size');
        const cell = tr.querySelector('td,th');
        if (cell) cell.appendChild(badge);
      }
      if (!badge) return;
      if (!radio.dataset.msdsInitialDisabled) radio.dataset.msdsInitialDisabled = radio.disabled ? 'true' : 'false';
      if (!stock.managed) {
        badge.textContent = 'Chưa phân bổ';
        radio.disabled = radio.dataset.msdsInitialDisabled === 'true';
      }
      else {
        const q = stockOf(code);
        badge.textContent = q === 0 ? 'Hết hàng' : `Còn ${q}`;
        badge.classList.toggle('msds-sold-out', q === 0);
        radio.disabled = q === 0 || radio.dataset.msdsInitialDisabled === 'true';
      }
    });
    updateSelection();
  }
  async function loadStock() {
    if (loading || !root) return;
    loading = true;
    reload.disabled = true;
    message.textContent = 'Đang tải tồn kho từng size từ MySQL...';
    try {
      const response = await fetch(`/san-pham/${encodeURIComponent(productId)}/ton-kho-thuc-te`, {
        method: 'GET', headers: { Accept: 'application/json' }, cache: 'no-store', credentials: 'same-origin'
      });
      if (!response.ok) throw Error(`HTTP ${response.status}`);
      render(await response.json());
    } catch (error) {
      stock = null;
      message.textContent = 'Chưa lấy được tồn kho chi tiết. Hãy kiểm tra API và MySQL, rồi bấm Làm mới.';
      message.parentElement.classList.add('msds-error');
      for (const btn of sizeButtons()) btn.querySelector('.msds-count')?.remove();
    } finally {
      reload.disabled = false;
      loading = false;
    }
  }
  function blockIfInvalid(event) {
    if (!stock?.managed) return; // Legacy totals, not authorized to invent per-size stocks.
    const selection = chosenCode();
    const current = selection ? stockOf(selection) : 0;
    const qty = document.querySelector('.detail-info form input[name="quantity"]');
    const amount = qty ? Number(qty.value) : 1;
    if (!stock.consistent || current <= 0 || !Number.isSafeInteger(amount) || amount < 1 || amount > current) {
      event.preventDefault();
      event.stopImmediatePropagation();
      message.textContent = !stock.consistent
        ? 'Tồn kho chưa khớp tổng. Hãy liên hệ cửa hàng.'
        : current <= 0 ? 'Size này đã hết. Vui lòng chọn size còn hàng.'
          : `Size này chỉ còn ${current} sản phẩm. Hãy giảm số lượng mua.`;
      message.parentElement.classList.add('msds-error');
    }
  }
  function init() {
    if (root) return true;
    // The existing "mens-size-quick.js" renders this grid asynchronously.
    grid = document.querySelector('.detail-info .mens-quick-size-grid, .mens-quick-size-grid');
    const table = document.querySelector('.detail-info table input[type="radio"]');
    if (!grid && !table) return false;
    root = grid?.closest('.mens-quick-size')?.parentElement || table.closest('fieldset,section,.buy-form') || document.querySelector('.detail-info');
    if (!root) return false;
    const status = create('div', 'msds-status');
    message = create('p', '', 'Đang lấy tồn kho từng size...');
    reload = create('button', 'msds-refresh', 'Làm mới');
    reload.type = 'button';
    reload.addEventListener('click', loadStock);
    status.append(message, reload);
    const section = grid?.closest('.mens-quick-size');
    (section || table?.closest('table'))?.after(status);
    if (!status.parentElement) root.appendChild(status);
    grid?.addEventListener('click', () => requestAnimationFrame(updateSelection));
    document.addEventListener('change', e => {
      if (e.target.matches('input[type="radio"],input[name="quantity"]')) requestAnimationFrame(updateSelection);
    });
    document.addEventListener('submit', e => {
      if (e.target.closest('.detail-info') && e.target.querySelector('input[name="quantity"]')) blockIfInvalid(e);
    }, true);
    document.addEventListener('click', e => {
      const btn = e.target.closest('button, a');
      if (!btn || !btn.closest('.detail-info')) return;
      if (/^(mua ngay|thêm vào giỏ hàng)$/i.test(btn.textContent.trim())) blockIfInvalid(e);
    }, true);
    document.addEventListener('visibilitychange', () => { if (!document.hidden) loadStock(); });
    window.addEventListener('pageshow', e => { if (e.persisted) loadStock(); });
    loadStock();
    return true;
  }
  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', begin, { once: true });
  else begin();
  function begin() {
    if (init()) return;
    const observer = new MutationObserver(() => { if (init()) observer.disconnect(); });
    observer.observe(document.body, { subtree: true, childList: true });
    window.setTimeout(() => observer.disconnect(), 12000);
  }
})();
