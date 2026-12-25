(() => {
  'use strict';
  const box = document.querySelector('.ms-finder');
  if (!box) return;
  const $ = selector => box.querySelector(selector);
  const input = $('#productSearch'), clear = $('.ms-finder-clear');
  const panel = $('.ms-finder-panel'), status = $('.ms-finder-status');
  const list = $('#ms-finder-list'), all = $('.ms-finder-all');
  const fold = text => (text || '').toLowerCase().replaceAll('đ', 'd').normalize('NFD')
    .replace(/\p{M}+/gu, '').replace(/\s+/g, ' ').trim();
  const compact = text => text.replace(/[ -]/g, '');
  const products = Array.from($('.ms-finder-data').content.querySelectorAll('a'), link => {
    const item = link.dataset, sku = fold(item.sku);
    const group = fold(item.group);
    return {item, url:link.href, sku:compact(sku), fields:[sku,fold(item.name),group==='so mi' ? 'ao so mi' : group].join(' '),
            description:fold(item.description)};
  });
  const price = new Intl.NumberFormat('vi-VN');
  const minPrice = input.form.elements.namedItem('min');
  const maxPrice = input.form.elements.namedItem('max');
  const sort = input.form.elements.namedItem('sap_xep');
  let previous = null, matches = [], ids = new Set(), active = -1, composing = false;
  // One pass per new keyword, shared with the home grid.
  function find(raw) {
    const query = fold(raw);
    const min = minPrice?.value ? Number(minPrice.value) : 0;
    const max = maxPrice?.value ? Number(maxPrice.value) : Infinity;
    const key = JSON.stringify([query,min,max,sort?.value]);
    if (key === previous) return matches;
    previous = key;
    const scoped = minPrice ? products.filter(p => min>=0 && Number(p.item.price)>=min && Number(p.item.price)<=max) : products;
    const words = query.split(' '), code = compact(query);
    matches = scoped.filter(p => (code && p.sku.includes(code)) || words.every(word => p.fields.includes(word)));
    if (!matches.length) matches = scoped.filter(p => p.description.includes(query));
    if (sort?.value === 'moi') matches.sort((a,b) => Number(b.item.id)-Number(a.item.id));
    ids = new Set(matches.map(p => p.item.id));
    return matches;
  }
  input.matchesProduct = id => { find(input.value); return ids.has(String(id)); };
  input.setAttribute('role','combobox');
  input.setAttribute('aria-autocomplete','list');
  input.setAttribute('aria-controls',list.id);
  function close() {
    panel.hidden = true;
    active = -1;
    input.removeAttribute('aria-activedescendant');
    input.setAttribute('aria-expanded','false');
  }
  function option({item,url}) {
    const row = document.createElement('a');
    row.id = 'ms-match-' + item.id;
    row.href = url;
    row.tabIndex = -1;
    row.setAttribute('role','option');
    row.setAttribute('aria-selected','false');
    const image = document.createElement('img');
    image.alt = '';
    const src = item.picture || '';
    const fallback = '/images/products/default.svg';
    image.onerror = () => { image.onerror=null; image.src=fallback; };
    image.src = !src ? fallback : /^(https?:\/\/|\/)/i.test(src) ? src : '/' + src;
    const name = document.createElement('span'), code = document.createElement('small');
    name.textContent = item.name;
    code.textContent = item.sku + (Number(item.stock) < 1 ? ' · Tạm hết hàng' : ' · ' + item.group);
    name.append(code);
    const value = document.createElement('b');
    value.textContent = price.format(Number(item.price)) + ' ₫';
    row.append(image,name,value);
    return row;
  }
  function show() {
    close();
    clear.hidden = !input.value;
    if (composing || !fold(input.value)) return;
    const result = find(input.value);
    list.replaceChildren(...result.slice(0,5).map(option));
    status.textContent = result.length ? result.length + ' sản phẩm phù hợp' :
      'Không tìm thấy sản phẩm. Thử tên khác hoặc mã hàng.';
    all.hidden = result.length === 0;
    panel.hidden = false;
    input.setAttribute('aria-expanded','true');
  }
  input.addEventListener('input',show);
  input.addEventListener('focus',show);
  input.addEventListener('click',show);
  input.addEventListener('compositionstart',()=>{composing=true; close();});
  input.addEventListener('compositionend',()=>{composing=false; show();});
  input.addEventListener('keydown',event=>{
    if (composing || event.isComposing) return;
    if (event.key==='Escape' && !panel.hidden) {event.preventDefault();close();return;}
    if (event.key==='Enter' && active>=0 && !panel.hidden) {
      event.preventDefault();
      list.children[active].click();
      return;
    }
    if (!['ArrowDown','ArrowUp'].includes(event.key)) return;
    if (panel.hidden) show();
    const count = list.childElementCount;
    if (!count || panel.hidden) return;
    event.preventDefault();
    if (active>=0) list.children[active].setAttribute('aria-selected','false');
    active = event.key==='ArrowDown' ? (active+1)%count : (active<1 ? count-1 : active-1);
    const current = list.children[active];
    current.setAttribute('aria-selected','true');
    input.setAttribute('aria-activedescendant',current.id);
    current.scrollIntoView({block:'nearest'});
  });
  clear.addEventListener('click',()=>{
    input.value='';
    input.dispatchEvent(new Event('input',{bubbles:true}));
    input.focus();
  });
  input.form.addEventListener('submit',()=>{input.value=input.value.trim();close();});
  document.addEventListener('pointerdown',e=>{if(!box.contains(e.target))close();});
  box.addEventListener('focusout',e=>{if(e.relatedTarget && !box.contains(e.relatedTarget))close();});
  document.querySelectorAll('[data-search-category]').forEach(link=>link.addEventListener('click',()=>{
    close();clear.hidden=true;
  }));
  window.addEventListener('pageshow',()=>{
    close();clear.hidden=!input.value;
    if (document.getElementById('productGrid') && input.value) {
      input.dispatchEvent(new Event('input',{bubbles:true}));close();
    }
  });
  clear.hidden=!input.value;
  close();
})();
