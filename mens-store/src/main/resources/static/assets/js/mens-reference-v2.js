(() => {
  const root = document.querySelector('[data-mens-internal-order-id]');
  if (!root) return;
  const id = root.getAttribute('data-mens-internal-order-id');
  if (!/^\d{1,18}$/.test(id)) return;
  const status = root.querySelector('[data-mens-reference-status]');
  const output = root.querySelector('[data-mens-reference-value]');
  const form = root.querySelector('[data-mens-reference-form]');
  fetch(`/quan-tri/don-hang/${id}/ma-noi-bo-v2`, {
    method: 'GET', credentials: 'same-origin', cache: 'no-store',
    headers: {'Accept': 'application/json'}
  }).then(resp => {
    if (!resp.ok) throw new Error('Không lấy được thông tin mã');
    return resp.json();
  }).then(data => {
    if (data.hasCode && typeof data.code === 'string') {
      if (status) status.textContent = 'Mã theo dõi nội bộ đã tạo';
      if (output) output.textContent = data.code;
      if (form) form.hidden = true;
    } else if (status) {
      status.textContent = data.unavailable
        ? 'Dữ liệu theo dõi chưa khả dụng. Vui lòng kiểm tra lại.'
        : 'Đơn chưa có mã theo dõi nội bộ';
    }
  }).catch(() => {
    if (status) status.textContent = 'Không tải được mã. Vui lòng thử lại.';
  });
})();
