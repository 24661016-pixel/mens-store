(() => {
  'use strict';
  const $ = (selector,root=document) => root.querySelector(selector);
  const all = (selector,root=document) => Array.from(root.querySelectorAll(selector));

  // The only replacements are the twenty factory SVGs. Customer uploads retain their original URL.
  function sample(img) {
    const path = img.getAttribute('src') || '';
    const match = path.match(/^((?:\/[^/?#]+)*)\/images\/products\/sp([1-9]|1\d|20)\.svg$/);
    if (!match || img.dataset.msImage) return;
    img.dataset.msImage = '1';
    img.addEventListener('error', () => { img.src = path; }, { once: true });
    img.src = match[1] + '/assets/studio/sp' + match[2] + '.webp';
  }
  all('img').forEach(sample);
  document.addEventListener('click', e => {
    const opener = e.target.closest('[data-open]');
    const dialog = opener && document.getElementById(opener.dataset.open);
    if (dialog?.showModal && !e.ctrlKey && !e.metaKey) {
      e.preventDefault();
      dialog.showModal();
    }
    if (e.target.closest('[data-close]')) e.target.closest('dialog')?.close();
    if (e.target.matches('dialog.ms-dialog')) {
      const b = e.target.getBoundingClientRect();
      if (e.clientX < b.left || e.clientX > b.right || e.clientY < b.top || e.clientY > b.bottom) e.target.close();
    }
  });
  document.addEventListener('submit', e => {
    const f = e.target;
    let message = e.submitter?.dataset.confirm || f.dataset.confirm;
    const action = new URL(f.action).pathname;
    if (!message && /\/(xoa|delete)\/?$/.test(action)) message = 'Bạn muốn xóa mục này?';
    if (!message && /\/quan-tri\/.+\/trang-thai$/.test(action) && $('input[name="active"][value="false"]',f))
      message = 'Bạn muốn ngừng kích hoạt mục này?';
    if (message && !f.hasAttribute('onsubmit') && !window.confirm(message)) e.preventDefault();
  },true);

  const shell = $('.ops');
  if (!shell) return;
  const toggle = $('#ops-toggle');
  function openMenu(open) {
    shell.classList.toggle('show',open);
    toggle?.setAttribute('aria-expanded',String(open));
  }
  toggle?.addEventListener('click',()=>openMenu(!shell.classList.contains('show')));
  document.addEventListener('click', e=>{ if(!shell.contains(e.target) || e.target.closest('.ops-side a')) openMenu(false); });
  document.addEventListener('keydown', e=>{ if(e.key==='Escape') openMenu(false); });
  const path = location.pathname.replace(/\/$/,'');
  const active = all('.ops-side nav a').filter(a=>!a.hash && (path===a.pathname || path.startsWith(a.pathname+'/')))
     .sort((x,y)=>y.pathname.length-x.pathname.length)[0];
  if (active) {
    active.setAttribute('aria-current','page');
    $('#ops-title').textContent=active.textContent.trim();
  }
  for(const section of all('.report-section')) {
    const title = $('h2',section)?.textContent.trim() || '';
    if (!/Sinh nhật|Chi tiết doanh thu|Tình hình hàng/i.test(title)) continue;
    const details=document.createElement('details'), summary=document.createElement('summary');
    details.className='ops-fold';
    summary.textContent=title;
    section.before(details);
    details.append(summary,section);
    $('h2',section).hidden=true;
  }
  document.addEventListener('DOMContentLoaded',()=>{
    const canvas=$('#ms-chart');
    if (!canvas) return;
    const rows=all('#ms-data tbody tr');
    const labels=rows.map(row=>row.cells[0].textContent);
    const values=rows.map(row=>Number(row.dataset.revenue));
    if(!window.Chart || !values.some(v=>v>0)){
      const empty=document.createElement('div');
      empty.className='ops-empty';
      empty.textContent=window.Chart?'Chưa có doanh thu từ đơn hoàn tất trong kỳ.':'Xem doanh thu trong bảng số liệu bên dưới.';
      canvas.parentElement.replaceWith(empty);
      if(!window.Chart) $('#ms-data').open=true;
      return;
    }
    const vnd = n=>Number(n).toLocaleString('vi-VN')+' ₫';
    new window.Chart(canvas, {
      type:'bar',
      data:{labels,datasets:[{label:'Doanh thu',data:values,backgroundColor:'#34705b',hoverBackgroundColor:'#193d32',borderRadius:6,maxBarThickness:46}]},
      options:{responsive:true,maintainAspectRatio:false,animation:false,
        plugins:{legend:{display:false},tooltip:{callbacks:{label:c=>vnd(c.parsed.y)}}},
        scales:{x:{grid:{display:false}},y:{beginAtZero:true,ticks:{maxTicksLimit:6,callback:n=>Number(n).toLocaleString('vi-VN',{notation:'compact'})},grid:{color:'#e7ede9'}}}}
    });
  });
})();
