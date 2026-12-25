/* MENS_STORE_DETAIL_SIZE_QUICK_V1
 * Convert size chart radios into compact size chips. Keep original inputs and
 * the original form submission behavior; no inventory claims are invented.
 */
(() => {
  'use strict';
  const MARK = 'MENS_STORE_DETAIL_SIZE_QUICK_V1';
  const clean = s => (s || '').normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLowerCase().replace(/\s+/g, ' ').trim();
  const trSize = tr => {
    const cell = tr.querySelector('td,th');
    if (!cell) return null;
    const text = clean(cell.textContent);
    const m = text.match(/(?:^|\s)(2[8-9]|3[0-9]|4[0-4]|xs|s|m|l|xl|xxl|2xl|3xl|4xl|freesize|free size)(?:\s|$)/i);
    return m ? m[1].toUpperCase().replace(/FREE SIZE/, 'FREE') : null;
  };
  function enhance(table) {
    if (table.dataset.mensQuickSizeDone === '1') return false;
    const rows = [...table.querySelectorAll('tr')];
    const options = rows.map(tr => {
      const radio = tr.querySelector('input[type="radio"]');
      return radio ? {radio, label:trSize(tr), tr} : null;
    }).filter(x => x && x.label);
    if (!options.length) return false;
    const labels = new Set();
    const unique = options.filter(o => {if(labels.has(o.label))return false;labels.add(o.label);return true;});
    const section = document.createElement('section');
    section.className='mens-quick-size';
    section.dataset.mensQuickSize=MARK;
    section.setAttribute('aria-label', 'Ch\u1ecdn k\u00edch c\u1ee1');
    const heading = document.createElement('div');
    heading.className='mens-quick-size-title';
    const title = document.createElement('strong');
    title.textContent='Ch\u1ecdn size';
    const chosen = document.createElement('span');
    chosen.className='mens-quick-size-chosen';
    chosen.setAttribute('aria-live','polite');
    heading.append(title,chosen);
    const grid=document.createElement('div');
    grid.className='mens-quick-size-grid';
    const chips = [];
    function refresh(){
      const selected=unique.find(o=>o.radio.checked);
      chosen.textContent=selected ? 'Size ' + selected.label : 'Ch\u01b0a ch\u1ecdn';
      chips.forEach((btn,i)=>{
        const selected=unique[i].radio.checked;
        btn.classList.toggle('is-selected',selected);
        btn.setAttribute('aria-pressed',selected?'true':'false');
      });
    }
    for(const o of unique){
      const btn=document.createElement('button');
      btn.type='button';
      btn.className='mens-quick-size-chip';
      btn.textContent=o.label;
      btn.disabled=o.radio.disabled;
      btn.setAttribute('aria-label','Ch\u1ecdn size '+o.label);
      btn.addEventListener('click',()=>{
        o.radio.checked=true;
        o.radio.dispatchEvent(new Event('change',{bubbles:true}));
        refresh();
      });
      o.radio.addEventListener('change',refresh);
      chips.push(btn);grid.append(btn);
    }
    const toggle=document.createElement('button');
    toggle.type='button';toggle.className='mens-quick-size-toggle';
    toggle.textContent='Xem b\u1ea3ng s\u1ed1 \u0111o v\u00e0 c\u00e1ch ch\u1ecdn size';
    toggle.setAttribute('aria-expanded','false');
    const chartId='mens-quick-original-table-'+Math.random().toString(36).slice(2);
    table.id=table.id||chartId;
    toggle.setAttribute('aria-controls',table.id);
    section.append(heading,grid,toggle);
    table.before(section);
    table.classList.add('mens-original-size-table','is-collapsed');
    toggle.addEventListener('click',()=>{
      const show=table.classList.toggle('is-collapsed')===false;
      toggle.setAttribute('aria-expanded',show?'true':'false');
      toggle.textContent=show?'\u1ea8n b\u1ea3ng s\u1ed1 \u0111o':'Xem b\u1ea3ng s\u1ed1 \u0111o v\u00e0 c\u00e1ch ch\u1ecdn size';
    });
    table.dataset.mensQuickSizeDone='1';
    refresh();
    return true;
  }
  function init(){
    const tables=[...document.querySelectorAll('table')];
    for(const table of tables){
      if(table.dataset.mensQuickSizeDone==='1')continue;
      const heads=clean([...table.querySelectorAll('thead th, tr:first-child th')].map(n=>n.textContent).join(' '));
      if(!heads.includes('chon size'))continue;
      if(!heads.includes('vong eo')&&!heads.includes('vong mong')&&!heads.includes('kich co'))continue;
      enhance(table);
    }
  }
  if(document.readyState==='loading')document.addEventListener('DOMContentLoaded',init,{once:true});else init();
  const observer=new MutationObserver(()=>init());
  observer.observe(document.documentElement,{childList:true,subtree:true});
})();
