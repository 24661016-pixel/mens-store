/* MENS STORE V5: form preview only. Backend transaction and snapshot locks are authoritative. */
(() => {
  'use strict';
  const cards = [...document.querySelectorAll('.msiv5-item')];
  const search = document.querySelector('[data-msiv5-search]');
  const filter = document.querySelector('[data-msiv5-filter]');
  const empty = document.querySelector('[data-msiv5-empty]');

  function updateVisibility() {
    const q = (search?.value || '').normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLowerCase().trim();
    const wanted = filter?.value || 'all';
    let shown = 0;
    for (const card of cards) {
      const name = ((card.dataset.msiv5Name || '') + ' ' + (card.dataset.msiv5Sku || ''))
          .normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLowerCase();
      const managed = card.dataset.msiv5Managed === 'true';
      const mismatch = card.dataset.msiv5Mismatch === 'true';
      const matches = name.includes(q) && (wanted === 'all' ||
          (wanted === 'unallocated' && !managed) ||
          (wanted === 'mismatch' && mismatch) ||
          (wanted === 'managed' && managed));
      card.hidden = !matches;
      if (matches) shown++;
    }
    if (empty) empty.hidden = shown > 0;
  }
  search?.addEventListener('input', updateVisibility);
  filter?.addEventListener('change', updateVisibility);

  for (const form of document.querySelectorAll('.msiv5-form')) {
    const fields = [...form.querySelectorAll('[data-msiv5-quantity]')];
    const reason = form.querySelector('[data-msiv5-reason]');
    const sumLabel = form.querySelector('[data-msiv5-sum]');
    const status = form.querySelector('[data-msiv5-status]');
    const save = form.querySelector('[data-msiv5-save]');
    const total = Number(form.dataset.msiv5Current);
    const managed = form.dataset.msiv5Managed === 'true';

    function refresh() {
      let good = true, sum = 0;
      for (const input of fields) {
        const raw = input.value.trim();
        if (!/^(0|[1-9]\d*)$/.test(raw)) { good = false; continue; }
        const n = Number(raw);
        if (!Number.isSafeInteger(n) || n > 1000000) { good = false; continue; }
        sum += n;
      }
      if (sum > 1000000) good = false;
      if (sumLabel) sumLabel.textContent = good ? sum.toLocaleString('vi-VN') : '—';
      const changed = good && sum !== total;
      const requiresReason = managed && changed;
      if (status) {
        if (!good) status.textContent = 'Nhập số nguyên không âm cho tất cả các size.';
        else if (!managed && sum !== total) status.textContent = 'Phân bổ lần đầu phải đúng tổng ' + total + ' chiếc.';
        else if (requiresReason && !reason.value.trim()) status.textContent = 'Thay đổi tổng tồn cần ghi lý do nhập hàng hoặc kiểm kê.';
        else if (changed) status.textContent = 'Tổng tồn sẽ được cập nhật từ ' + total + ' thành ' + sum + '.';
        else status.textContent = managed ? 'Số lượng hợp lệ. Có thể lưu phân bổ size.' : 'Đã phân bổ đủ ' + total + ' chiếc.';
        status.classList.toggle('msiv5-invalid', !good || (!managed && sum !== total) || (requiresReason && !reason.value.trim()));
      }
      if (save) save.disabled = !good || (!managed && sum !== total) || (requiresReason && !reason.value.trim());
    }
    for (const field of fields) field.addEventListener('input', refresh);
    reason?.addEventListener('input', refresh);
    form.addEventListener('submit', e => { refresh(); if (save.disabled) e.preventDefault(); });
    refresh();
  }

  const hash = new URLSearchParams(location.search).get('focus');
  if (/^\d+$/.test(hash || '')) {
    const focus = document.getElementById('product-' + hash);
    const details = focus?.querySelector('details');
    if (details) { details.open = true; focus.scrollIntoView({block: 'center'}); }
  }
  updateVisibility();
})();
