(() => {
  'use strict';
  const form=document.querySelector('.rev-filter');
  if (!form) return;
  const group=form.elements.group;
  function refresh(reset){
    let type=form.elements.type.value;
    if (!type) { form.querySelector('[value="month"]').checked=true; type='month'; }
    for (const label of form.querySelectorAll('[data-period]')){
      const visible=label.dataset.period===type;
      const control=label.querySelector('input');
      label.hidden=!visible;
      control.disabled=!visible;
      control.required=visible;
    }
    const valid={day:['auto','hour','day'],month:['auto','day','month'],year:['auto','day','month','year'],custom:['auto','day','month','year']};
    if(type==='custom' && form.elements.from.value===form.elements.to.value) valid.custom.push('hour');
    for(const opt of group.options) opt.disabled=opt.hidden=!valid[type].includes(opt.value);
    if(reset || group.selectedOptions[0]?.disabled) group.value='auto';
    form.elements.to.min=form.elements.from.value || '2000-01-01';
  }
  form.addEventListener('change',event=>refresh(event.target.name==='type'));
  refresh(false);
  const table=document.getElementById('time-rows');
  if (!table) return;
  const periods=Array.from(table.querySelectorAll('tbody tr'));
  const selected=periods.findIndex(row=>row.classList.contains('rev-selected'));
  if(selected>0) table.parentElement.scrollTop=Math.max(0,periods[selected].offsetTop-90);
  const listing=document.querySelector('#sales-products tbody');
  document.querySelector('#sales-sort').addEventListener('change',e=>{
    const field=e.target.value;
    const rows=Array.from(listing.querySelectorAll('tr[data-money]'));
    rows.sort((a,b)=>field==='name'?a.dataset.name.localeCompare(b.dataset.name,'vi'):Number(b.dataset[field])-Number(a.dataset[field]));
    for(const row of rows) listing.append(row);
  });
  const canvas=document.getElementById('revenue-chart');
  const buttons=document.querySelectorAll('.rev-switch button');
  if (!window.Chart || !periods.some(row=>Number(row.dataset.money)||Number(row.dataset.units)||Number(row.dataset.returned))){
    const info=document.createElement('div');
    info.className='ops-empty';
    info.textContent=window.Chart?'Chưa có sản phẩm bán ra trong kỳ.':'Xem số liệu trong bảng chi tiết.';
    canvas.replaceWith(info); buttons.forEach(b=>b.disabled=true);
    return;
  }
  const format=(n,unit)=>Number(n).toLocaleString('vi-VN')+(unit==='money'?' ₫':' sản phẩm');
  let chart;
  function draw(metric){
    const money=metric==='money';
    buttons.forEach(b=>b.setAttribute('aria-pressed',String(b.dataset.series===metric)));
    if(chart)chart.destroy();
    chart=new Chart(canvas,{
      type:'bar',
      data:{
        labels:periods.map(row=>row.dataset.label),
        datasets:[{label:money?'Doanh thu thuần':'Số lượng bán',data:periods.map(row=>Number(row.dataset[metric])),
          backgroundColor:periods.map((row,i)=>money&&Number(row.dataset.money)<0?'#ab4837':i===selected?'#143d33':money?'#36775f':'#426c91'),
          hoverBackgroundColor:'#163d33',borderRadius:5,maxBarThickness:44}]
      },
      options:{
        animation:false,responsive:true,maintainAspectRatio:false,
        interaction:{mode:'index',intersect:false},
        onClick(e,points){ if(points.length)location.assign(periods[points[0].index].querySelector('a').href); },
        plugins:{legend:{display:false},tooltip:{callbacks:{
          title:items=>periods[items[0].dataIndex].cells[0].textContent,
          label:context=>{
            const d=periods[context.dataIndex].dataset;
            return ['Thuần · '+format(d.money,'money'),'Tiền mặt · '+format(d.cash,'money'),
              'Chuyển khoản · '+format(d.wire,'money'),'Trả hàng · '+format(d.returned,'money'),format(d.units,'units')];
          }
        }}},
        scales:{x:{grid:{display:false},ticks:{maxRotation:0,autoSkip:true,maxTicksLimit:8}},
                y:{beginAtZero:true,ticks:{maxTicksLimit:6,precision:0,callback:n=>Number(n).toLocaleString('vi-VN',{notation:'compact'})},grid:{color:'#eaf0ed'}}}
      }
    });
  }
  buttons.forEach(b=>b.addEventListener('click',()=>draw(b.dataset.series)));
  draw('money');
})();
