(() => {
  for (const menu of document.querySelectorAll('.mc-account')) {
    document.addEventListener('click', event => {
      if (menu.open && !menu.contains(event.target)) menu.open = false;
    });
    menu.addEventListener('focusout', event => {
      if (event.relatedTarget && !menu.contains(event.relatedTarget)) menu.open = false;
    });
    menu.addEventListener('keydown', event => {
      if (event.key === 'Escape' && menu.open) {
        menu.open = false;
        menu.querySelector('summary').focus();
      }
    });
    window.addEventListener('pageshow', () => { menu.open = false; });
  }
  const resend = document.querySelector('[data-resend]');
  if (resend) {
    const until = Date.now() + 1000 * Number(resend.dataset.resend);
    const label = resend.textContent;
    const refresh = () => {
      const seconds = Math.max(0, Math.ceil((until - Date.now()) / 1000));
      resend.disabled = seconds > 0;
      resend.textContent = seconds ? label + ' (' + seconds + 's)' : label;
      if (seconds) window.setTimeout(refresh, 1000);
    };
    refresh();
  }
  const toggle = document.querySelector('.mc-secret button');
  if (toggle) {
    toggle.hidden = false;
    toggle.addEventListener('click', () => {
      const input = document.getElementById(toggle.getAttribute('aria-controls'));
      input.type = input.type === 'text' ? 'password' : 'text';
      toggle.textContent = input.type === 'text' ? 'Ẩn' : 'Hiện';
    });
  }
  const modal = document.getElementById('accountModal');
  if (!modal) return;
  modal.addEventListener('keydown', event => {
    if (event.key !== 'Tab' || !modal.classList.contains('show')) return;
    const controls = Array.from(modal.querySelectorAll('input,button,a[href]'))
      .filter(el => !el.disabled && el.getClientRects().length);
    const first = controls[0], last = controls[controls.length - 1];
    if (event.shiftKey && document.activeElement === first) {
      event.preventDefault(); last.focus();
    } else if (!event.shiftKey && document.activeElement === last) {
      event.preventDefault(); first.focus();
    }
  });
})();
