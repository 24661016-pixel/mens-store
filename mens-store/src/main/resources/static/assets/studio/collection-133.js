(() => {
  const title = document.querySelector('#product-list .section-title');
  const reset = document.getElementById('show-all-133');
  if (!title || !reset) return;
  const initial = title.textContent;
  const links = document.querySelectorAll('[data-search-category]');
  // The shop script owns product filtering, basket and favorites.
  links.forEach(link => link.addEventListener('click', () => {
    const category = link.dataset.searchCategory;
    links.forEach(other => other.removeAttribute('aria-current'));
    if (category) link.setAttribute('aria-current', 'true');
    title.textContent = link.querySelector('h3')?.textContent || initial;
    reset.hidden = !category;
  }));
})();
