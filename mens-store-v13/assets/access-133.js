(() => {
  const field = document.getElementById('admin-password');
  const button = document.getElementById('reveal');
  button.hidden = false;
  button.addEventListener('click', () => {
    const visible = field.type === 'password';
    field.type = visible ? 'text' : 'password';
    button.setAttribute('aria-label', visible ? 'Ẩn mật khẩu' : 'Hiện mật khẩu');
    button.firstElementChild.className = visible ? 'bi bi-eye-slash' : 'bi bi-eye';
  });
})();
