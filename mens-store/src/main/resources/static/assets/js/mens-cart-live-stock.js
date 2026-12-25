/* MENS CART LIVE STOCK V2: real database quantities, never mock fetch. */
(() => {
  'use strict';
  const FLAG = 'mensCartLiveStockV2';
  if (window[FLAG]) return;
  window[FLAG] = true;

  const one = (selector, root = document) => root.querySelector(selector);
  const all = (selector, root = document) => Array.from(root.querySelectorAll(selector));
  const element = (tag, cls, text) => {
    const node = document.createElement(tag);
    if (cls) node.className = cls;
    if (text !== undefined) node.textContent = String(text);
    return node;
  };
  const integer = (value) => {
    const n = Number(value);
    return Number.isSafeInteger(n) && n >= 0 ? n : null;
  };
  const normalizeSize = (value) => String(value || '').normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '').toUpperCase().replace(/[^A-Z0-9]/g, '');

  function cartRows() {
    const roots = [];
    if (/^\/gio-hang\/?$/.test(location.pathname)) roots.push(document);
    all('#cartOffcanvas, #cartDrawer, [data-cart-drawer], .cart-offcanvas').forEach(x => roots.push(x));
    return [...new Set(roots.flatMap(root => all('.cart-row, .cart-item, .cart-line, [data-cart-line]', root)))];
  }

  function productId(row) {
    const field = one('[data-product-id], input[name="id"], input[name="productId"]', row);
    const fromField = integer(field?.dataset?.productId || field?.value);
    if (fromField && fromField > 0) return fromField;
    const link = one('a[href*="/san-pham/"]', row);
    const match = link?.getAttribute('href')?.match(/\/san-pham\/(\d+)(?:[/?#]|$)/);
    return match ? Number(match[1]) : null;
  }

  function chosenSize(row) {
    const field = one('input[name="size"], input[name="kichCo"], input[name="kich_co"], [data-selected-size]', row);
    const value = field?.dataset?.selectedSize || field?.value;
    if (value) return normalizeSize(value);
    const label = one('.cart-size, .size-label, [data-cart-size]', row);
    const text = label?.textContent || row.textContent || '';
    const match = text.match(/(?:size|kích\s*cỡ)\s*:?\s*(THEO[_\s-]*MAU|FREESIZE|XXXL|XXL|XL|XS|S|M|L|2[89]|3[0-69])/i);
    return match ? normalizeSize(match[1]) : '';
  }

  function ensure(row) {
    if (row.dataset.mscsReady === '1') return false;
    const id = productId(row);
    if (!id) return false;
    row.dataset.mscsReady = '1';
    row.dataset.mscsProductId = String(id);
    const box = element('section', 'mscs-box');
    box.setAttribute('aria-label', 'Tồn kho hiện tại');
    const heading = element('div', 'mscs-top');
    const title = element('strong', '', 'Đang kiểm tra tồn kho...');
    const refresh = element('button', 'mscs-refresh', 'Làm mới');
    refresh.type = 'button';
    refresh.setAttribute('aria-label', 'Cập nhật số lượng tồn kho mới nhất');
    refresh.addEventListener('click', () => refreshOne(row));
    heading.append(title, refresh);
    const slots = element('div', 'mscs-sizes');
    const note = element('p', 'mscs-note');
    box.append(heading, slots, note);
    const place = one('.product-name', row)?.parentElement || one('.cart-info', row) || row;
    place.appendChild(box);
    row.__mscs = { box, title, slots, note, refresh, stock: null, updated: 0 };
    const input = one('input[name="quantity"]', row);
    input?.addEventListener('input', () => assess(row));
    input?.addEventListener('change', () => assess(row));
    refreshOne(row);
    return true;
  }

  function assess(row) {
    const widget = row.__mscs;
    const stock = widget?.stock;
    if (!stock) return;
    const size = chosenSize(row);
    const entry = stock.managed ? stock.sizes.find(x => normalizeSize(x.code) === size) : null;
    const capacity = stock.managed && size ? (entry?.quantity ?? 0) : stock.total;
    const qtyInput = one('input[name="quantity"]', row);
    const qty = integer(qtyInput?.value);
    if (qtyInput && capacity !== null) qtyInput.max = String(Math.max(0, Math.min(99, capacity)));
    const excessive = qty !== null && capacity !== null && qty > capacity;
    const summary = stock.managed && size
      ? `Kho size ${size}: ${capacity} · Trong giỏ: ${qty ?? '?'}`
      : `Kho tổng: ${stock.total} · Trong giỏ: ${qty ?? '?'}`;
    widget.note.textContent = excessive
      ? `${summary}. Số lượng muốn mua vượt tồn kho, vui lòng giảm số lượng.`
      : stock.managed && !size
        ? 'Chưa xác định size trong giỏ. Chọn size tại trang sản phẩm để kiểm tra chính xác.'
        : `${summary}. Số lượng có thể thay đổi trước khi thanh toán.`;
    widget.note.classList.toggle('mscs-warning', excessive || stock.consistent === false);
    if (stock.consistent === false) {
      widget.note.textContent += ' Dữ liệu tổng kho và các size chưa khớp, cửa hàng cần kiểm kê.';
    }
    widget.slots.querySelectorAll('[data-stock-size]').forEach(chip => {
      chip.classList.toggle('mscs-current', normalizeSize(chip.dataset.stockSize) === size);
    });
    // Never silently alter cart contents or submit a payment from a read-only stock widget.
  }

  function render(row, payload) {
    const widget = row.__mscs;
    if (!widget) return;
    const total = integer(payload.total);
    if (total === null) throw new Error('Số lượng tổng không hợp lệ');
    const list = Array.isArray(payload.sizes) ? payload.sizes : [];
    const sizes = list.map(s => ({
      code: typeof s.code === 'string' ? s.code : '',
      label: typeof s.label === 'string' ? s.label : String(s.code || ''),
      quantity: integer(s.quantity)
    })).filter(s => s.code && s.quantity !== null);
    const managed = payload.managed === true && sizes.length > 0;
    widget.stock = { total, sizes, managed, consistent: payload.consistent !== false };
    widget.title.textContent = `Kho hiện tại: ${total} sản phẩm`;
    widget.slots.replaceChildren();
    if (managed) {
      sizes.forEach(s => {
        const chip = element('span', 'mscs-size', `${s.label}: ${s.quantity}`);
        chip.dataset.stockSize = s.code;
        if (s.quantity === 0) chip.classList.add('mscs-empty');
        widget.slots.appendChild(chip);
      });
    } else {
      widget.slots.appendChild(element('span', 'mscs-unallocated', 'Chưa có số lượng riêng cho từng size'));
    }
    assess(row);
  }

  let sequence = 0;
  async function refreshOne(row) {
    const widget = row.__mscs;
    if (!widget) return;
    const id = Number(row.dataset.mscsProductId);
    const current = ++sequence;
    widget.updated = current;
    widget.refresh.disabled = true;
    widget.title.textContent = 'Đang lấy tồn kho mới nhất...';
    try {
      const response = await fetch(`/gio-hang/ton-kho/${encodeURIComponent(id)}`, {
        method: 'GET', credentials: 'same-origin', cache: 'no-store', headers: { Accept: 'application/json' }
      });
      if (!response.ok) throw new Error(`HTTP ${response.status}`);
      const data = await response.json();
      if (row.__mscs?.updated !== current) return;
      render(row, data);
    } catch (error) {
      if (row.__mscs?.updated !== current) return;
      widget.stock = null;
      widget.title.textContent = 'Chưa kiểm tra được tồn kho';
      widget.slots.replaceChildren();
      widget.note.textContent = 'Không thể đọc tồn kho từ MySQL. Hãy thử lại; website sẽ kiểm tra số lượng khi đặt hàng.';
      widget.note.classList.add('mscs-warning');
      // Do not substitute mock quantities when the database is unavailable.
    } finally {
      if (row.__mscs?.updated === current) widget.refresh.disabled = false;
    }
  }

  function attach() { cartRows().forEach(ensure); }
  function refreshAll() { cartRows().forEach(row => row.__mscs && refreshOne(row)); }
  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', attach);
  else attach();
  // AJAX cart drawers can replace the rows after edits.
  let pending = false;
  const observer = new MutationObserver(() => {
    if (pending) return;
    pending = true;
    requestAnimationFrame(() => { pending = false; attach(); });
  });
  observer.observe(document.body, { childList: true, subtree: true });
  document.addEventListener('visibilitychange', () => {
    if (!document.hidden) refreshAll();
  });
  document.addEventListener('shown.bs.offcanvas', refreshAll);
  window.addEventListener('pageshow', event => { if (event.persisted) refreshAll(); });
})();
