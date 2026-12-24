(() => {
  const main=document.querySelector('.profit-page');
  if(!main)return;
  const period=main.querySelector('.buy-period');
  const updatePeriod=()=>{
    const type=period.elements.type.value;
    period.querySelectorAll('[data-kind]').forEach(label=>{
      label.hidden=label.dataset.kind!==type;
      const input=label.querySelector('input');
      input.disabled=label.hidden;
      input.required=!label.hidden;
    });
    period.elements.to.min=period.elements.from.value||'2000-01-01';
  };
  period.addEventListener('change',updatePeriod);
  updatePeriod();
  const search=main.querySelector('#profit-filter');
  if(!search)return;
  const tabs=main.querySelectorAll('[data-view]');
  const panels=main.querySelectorAll('.profit-view');
  const norm=s=>s.toLowerCase().normalize('NFD').replace(/[\u0300-\u036f]/g,'').replaceAll('đ','d').trim();
  const filter=()=>{
    const q=norm(search.value);
    const rows=main.querySelectorAll('.profit-view:not([hidden]) [data-key]');
    let shown=0;
    rows.forEach(r=>{r.hidden=!norm(r.dataset.key).includes(q);if(!r.hidden)shown++;});
    main.querySelector('#profit-none').hidden=shown>0||!rows.length;
  };
  tabs.forEach(t=>t.addEventListener('click',()=>{
    tabs.forEach(other=>other.setAttribute('aria-pressed',String(other===t)));
    panels.forEach(p=>p.hidden=p.id!==t.dataset.view);
    filter();
  }));
  search.addEventListener('input',filter);
})();
