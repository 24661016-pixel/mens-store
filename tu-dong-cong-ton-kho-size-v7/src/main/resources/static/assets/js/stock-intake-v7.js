/* MENS STORE V7: incremental stock receipts; server holds the authoritative lock/validation. */
(() => {
  'use strict';
  const cards = Array.from(document.querySelectorAll('.msiv5-item'));
  const search = document.querySelector('[data-msiv5-search]');
  const filter = document.querySelector('[data-msiv5-filter]');
  const empty = document.querySelector('[data-msiv5-empty]');

  const parseQuantity = raw => {
    if (!/^(0|[1-9]\d*)$/.test(String(raw).trim())) return null;
    const quantity = Number(raw);
    return Number.isSafeInteger(quantity) && quantity >= 0 && quantity <= 1000000 ? quantity : null;
  };

  function updateVisibility() {
    const query = (search?.value || '').normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLowerCase().trim();
    const wanted = filter?.value || 'all';
    let shown = 0;
    for (const card of cards) {
      const name = ((card.dataset.msiv5Name || '') + ' ' + (card.dataset.msiv5Sku || ''))
        .normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLowerCase();
      const managed = card.dataset.msiv5Managed === 'true';
      const mismatch = card.dataset.msiv5Mismatch === 'true';
      const match = name.includes(query) && (wanted === 'all' ||
        (wanted === 'managed' && managed) ||
        (wanted === 'unallocated' && !managed) ||
        (wanted === 'mismatch' && mismatch));
      card.hidden = !match;
      if (match) shown++;
    }
    if (empty) empty.hidden = shown !== 0;
  }
  search?.addEventListener('input', updateVisibility);
  filter?.addEventListener('change', updateVisibility);

  for (const form of document.querySelectorAll('.msiv5-form')) {
    const managed = form.dataset.msiv5Managed === 'true';
    const currentTotal = parseQuantity(form.dataset.msiv5Current);
    const modeSelect = form.querySelector('[data-msiv7-mode]');
    const reason = form.querySelector('[data-msiv5-reason]');
    const sumLabel = form.querySelector('[data-msiv5-sum]');
    const status = form.querySelector('[data-msiv5-status]');
    const save = form.querySelector('[data-msiv5-save]');
    const heading = form.querySelector('[data-msiv7-total-caption]');
    const hint = form.querySelector('[data-msiv7-hint]');
    const rows = Array.from(form.querySelectorAll('[data-msiv5-quantity]')).map(input => {
      const code = input.dataset.msiv7Size;
      const existing = form.querySelector('input[name="snapshot_' + code + '"]');
      const target = form.querySelector('input[name="size_' + code + '"][data-msiv7-target]');
      if (!code || !existing || !target) return null;
      return {input, existing, target, before: parseQuantity(existing.value)};
    });
    if (!rows.length || rows.some(row => !row || row.before === null) || currentTotal === null) {
      if (status) status.textContent = 'Thiếu dữ liệu xác nhận tồn kho. Không thể lưu. Hãy tải lại trang.';
      if (save) save.disabled = true;
      continue;
    }
    const beforeSum = rows.reduce((sum, row) => sum + row.before, 0);
    let mode = managed ? 'add' : 'allocate';
    if (managed) rows.forEach(row => { row.input.value = '0'; });

    function refresh() {
      let valid = true;
      let nextTotal = 0;
      let added = 0;
      let modified = false;
      for (const row of rows) {
        const raw = parseQuantity(row.input.value);
        if (raw === null) { valid = false; row.target.value = ''; continue; }
        const next = mode === 'add' ? row.before + raw : raw;
        if (next > 1000000) { valid = false; row.target.value = ''; continue; }
        row.target.value = String(next);
        nextTotal += next;
        if (mode === 'add') added += raw;
        if (next !== row.before) modified = true;
      }
      if (nextTotal > 1000000) valid = false;
      const reasonFilled = (reason?.value || '').trim().length > 0;
      const firstReceipt = !managed && currentTotal === 0 && nextTotal > 0;
      const initialMismatch = !managed && currentTotal > 0 && nextTotal !== currentTotal;
      const needReason = firstReceipt || (managed && nextTotal !== currentTotal);
      const staleAggregate = managed && beforeSum !== currentTotal && mode === 'add';
      const emptyAddition = managed && mode === 'add' && added === 0;
      const emptyInitial = !managed && nextTotal === 0;
      const canSave = valid && !initialMismatch && !staleAggregate && !emptyAddition && !emptyInitial &&
        (!needReason || reasonFilled) && (managed ? modified : true);

      if (sumLabel) sumLabel.textContent = valid ? nextTotal.toLocaleString('vi-VN') : '—';
      if (heading) heading.textContent = mode === 'add' ? 'Tổng tồn sau khi nhập thêm:' : 'Tổng tồn sau khi lưu:';
      if (hint) hint.textContent = mode === 'add'
        ? 'Nhập số chiếc bổ sung. Ví dụ size L còn 10, nhập 5 thì sau khi lưu sẽ còn 15.'
        : (!managed ? 'Phân bổ toàn bộ số hàng đang có cho từng size.' : 'Nhập số lượng còn thực tế cho từng size (đặt lại tồn).');
      let message = '';
      if (!valid) message = 'Mỗi size cần số nguyên từ 0 đến 1.000.000; tổng tối đa 1.000.000.';
      else if (staleAggregate) message = 'Tổng size đang lệch tổng kho. Vui lòng chọn Kiểm kê để đối chiếu, không nhập thêm khi kho đang lệch.';
      else if (initialMismatch) message = 'Lần đầu phân bổ phải đủ ' + currentTotal + ' chiếc đang có; không cộng đè lên số hàng cũ.';
      else if (emptyInitial) message = 'Nhập số lượng thực tế cho các size trước khi lưu.';
      else if (emptyAddition) message = 'Nhập số hàng bổ sung ở ít nhất một size.';
      else if (needReason && !reasonFilled) message = 'Vui lòng ghi lý do nhập thêm hàng hoặc kiểm kê.';
      else if (mode === 'add') message = 'Sau khi lưu, tổng tồn sẽ tăng từ ' + currentTotal + ' lên ' + nextTotal + ' chiếc.';
      else if (firstReceipt) message = 'Nhập kho lần đầu: tổng sẽ tăng từ 0 lên ' + nextTotal + ' chiếc.';
      else if (!managed) message = 'Đã phân bổ đủ ' + currentTotal + ' chiếc theo từng size.';
      else message = 'Tổng tồn sau khi lưu: ' + nextTotal + ' chiếc.';
      if (status) {
        status.textContent = message;
        status.classList.toggle('msiv5-invalid', !canSave);
      }
      if (save) {
        save.disabled = !canSave;
        save.textContent = mode === 'add' ? 'Nhập thêm vào kho' : 'Lưu tồn kho sản phẩm';
      }
    }

    modeSelect?.addEventListener('change', () => {
      mode = modeSelect.value === 'set' ? 'set' : 'add';
      rows.forEach(row => { row.input.value = mode === 'add' ? '0' : String(row.before); });
      refresh();
    });
    rows.forEach(row => row.input.addEventListener('input', refresh));
    reason?.addEventListener('input', refresh);
    form.addEventListener('submit', event => {
      refresh();
      if (!save || save.disabled) event.preventDefault();
      // size_* hidden controls already contain absolute quantities. All previous
      // snapshot_* fields remain unchanged, so the Spring guard rejects stale stock.
    });
    refresh();
  }
  const focus = new URLSearchParams(location.search).get('focus');
  if (/^\d+$/.test(focus || '')) {
    const product = document.getElementById('product-' + focus);
    const details = product?.querySelector('details');
    if (details) { details.open = true; product.scrollIntoView({block: 'center'}); }
  }
  updateVisibility();
})();
