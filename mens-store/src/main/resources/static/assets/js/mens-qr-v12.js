// Keep the visible memo, copy action and QR in sync. Never edit payment status.
(() => {
    const button = document.getElementById('mensQrSwitch');
    const image = document.getElementById('mensQrImage');
    const memo = document.getElementById('transferContent');
    const warning = document.getElementById('qrUnavailable');
    const status = document.getElementById('copyStatus');
    if (!button || !image || !memo) return;
    const full = {src: image.getAttribute('src'), text: memo.textContent};
    const compact = {src: image.dataset.compactSrc, text: image.dataset.orderCode};
    if (!full.src || !full.text || !compact.src || !compact.text) return;
    let usingCode = false;
    button.hidden = false;
    button.style.removeProperty('display');
    button.addEventListener('click', () => {
        usingCode = !usingCode;
        const next = usingCode ? compact : full;
        if (warning) warning.hidden = true;
        image.hidden = false;
        image.setAttribute('src', next.src);
        memo.textContent = next.text;
        button.textContent = usingCode ? 'Dùng QR theo tên khách' : 'Không quét được? Dùng QR theo mã đơn';
        if (status) status.textContent = usingCode
            ? 'Nội dung chuyển khoản đã đổi sang mã đơn. Chỉ thanh toán một lần.'
            : 'Nội dung chuyển khoản đã đổi sang tên khách.';
    });
})();
