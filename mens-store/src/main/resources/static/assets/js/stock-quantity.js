(() => {
    "use strict";
    const input = document.getElementById("msPurchaseQuantity");
    if (!input) return;
    const wrapper = input.closest(".ms-quantity");
    const subtotal = document.getElementById("msPurchaseSubtotal");
    const error = document.getElementById("msQuantityError");
    const minus = wrapper.querySelector('[data-step="-1"]');
    const plus = wrapper.querySelector('[data-step="1"]');
    const max = Number(input.max);
    const price = Number(wrapper.dataset.unitPrice);
    const format = new Intl.NumberFormat("vi-VN", { maximumFractionDigits: 0 });
    function sync() {
        const n = input.valueAsNumber;
        const unavailable = input.disabled || max < 1;
        const valid = !unavailable && Number.isInteger(n) && n >= 1 && n <= max;
        minus.disabled = unavailable || !valid || n <= 1;
        plus.disabled = unavailable || !valid || n >= max;
        subtotal.textContent = unavailable ? "0 ₫" : valid ? format.format(price * n) + " ₫" : "—";
        error.hidden = unavailable || valid;
        error.textContent = unavailable || valid ? "" : "Vui lòng nhập số nguyên từ 1 đến " + max + ".";
    }
    function step(delta) {
        if (input.disabled || max < 1) return;
        const n = input.valueAsNumber;
        if (!Number.isInteger(n) || n < 1 || n > max) return;
        input.value = String(Math.min(max, Math.max(1, n + delta)));
        sync();
    }
    minus.addEventListener("click", () => step(-1));
    plus.addEventListener("click", () => step(1));
    input.addEventListener("input", sync);
    input.addEventListener("change", sync);
    sync();
})();
