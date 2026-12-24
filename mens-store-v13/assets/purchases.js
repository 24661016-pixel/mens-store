(() => {
  'use strict';
  const page=document.querySelector('.buying');
  if(!page) return;
  const one=(q,el=page)=>el.querySelector(q);
  const period=one('.buy-period');
  const periods=()=>{
    const type=period.elements.type.value;
    period.querySelectorAll('[data-kind]').forEach(label=>{
      label.hidden=label.dataset.kind!==type;
      const input=one('input',label);
      input.disabled=label.hidden;
      input.required=!label.hidden;
    });
    period.elements.to.min=period.elements.from.value||'2000-01-01';
  };
  period.addEventListener('change',periods);
  periods();
  const form=one('#purchase-form'), rows=one('#buy-rows'), tpl=one('#buy-template');
  const add=one('#add-line'), show=one('#new-purchase');
  const money=v=>v.toLocaleString('vi-VN')+' ₫';
  const text=(el,value,negative=false)=>{
    el.textContent=value;
    el.classList.toggle('loss',negative);
  };
  const showForm=on=>{
    form.hidden=!on;
    show.setAttribute('aria-expanded',String(on));
    if(on)form.scrollIntoView({block:'start'});
  };
  show.setAttribute('aria-expanded',String(!form.hidden));
  show.addEventListener('click',()=>{showForm(true);form.elements.supplier.focus({preventScroll:true});});
  one('#close-purchase').addEventListener('click',()=>showForm(false));
  let losing=false;
  function calculate(){
    losing=false;
    let amount=0n,gross=0n,vat=0n,units=0n,valid=true;
    const seen=new Set(),prices=new Map();
    for(const row of rows.children){
      const input=k=>one('[name="'+k+'"]',row);
      const size=input('size'),product=input('product'),sale=input('sale');
      const key=product.value+'/'+size.value;
      size.setCustomValidity(product.value&&seen.has(key)?'Sản phẩm và size đã có, hãy gộp số lượng.':'');
      sale.setCustomValidity(form.elements.publish.checked&&prices.has(product.value)&&prices.get(product.value)!==sale.value?'Mỗi mẫu chỉ có một giá trên website.':'');
      seen.add(key);prices.set(product.value,sale.value);
      one('.remove',row).disabled=rows.children.length===1;
      if(['product','size','qty','base','rate','sale'].some(k=>!input(k).validity.valid)){
        row.querySelectorAll('[data-out]').forEach(el=>text(el,'—'));
        valid=false;continue;
      }
      const base=BigInt(input('base').valueAsNumber),q=BigInt(input('qty').valueAsNumber),price=BigInt(sale.valueAsNumber);
      const rate=BigInt(Math.round(input('rate').valueAsNumber*100));
      const tax=(base*rate+5000n)/10000n,cost=base+tax,profit=price-cost;
      const values={tax,cost,profit,total:cost*q,gain:profit*q};
      for(const [key,v] of Object.entries(values))text(one('[data-out="'+key+'"]',row),money(v),v<0n);
      text(one('[data-out="margin"]',row),(Number(profit)*100/Number(price)).toLocaleString('vi-VN',{maximumFractionDigits:1})+'%',profit<0n);
      units+=q;vat+=q*tax;amount+=cost*q;gross+=profit*q;
      if(profit<0n)losing=true;
    }
    text(one('#buy-count'),valid?units.toLocaleString('vi-VN'):'—');
    text(one('#buy-tax'),valid?money(vat):'—');
    text(one('#buy-cost'),valid?money(amount):'—');
    text(one('#buy-profit'),valid?money(gross):'—',valid&&gross<0n);
    add.disabled=rows.children.length>=100;
  }
  function line(draft={},i=0){
    const row=tpl.content.firstElementChild.cloneNode(true);
    const input=k=>one('[name="'+k+'"]',row);
    const product=input('product'), size=input('size'), stock=one('.buy-stock',row);
    const link=one('a',stock), path=link.getAttribute('href');
    const update=()=>{
      const data=product.selectedOptions[0]?.dataset||{};
      const sizes=data.sizes?.split(',')||[];
      size.replaceChildren(...sizes.map(k=>new Option(k==='ALL'?'Tổng kho':k==='THEO_MAU'?'Freesize':k,k)));
      if(!sizes.length)size.add(new Option('—',''));
      stock.hidden=!data.price;
      link.hidden=data.allocate!=='true';
      link.href=path+'/'+product.value;
      one('span',stock).textContent='Tồn hiện tại '+data.available+' SP'+(data.allocate==='true'?' · Chưa phân size, phiếu này chỉ cộng tổng kho.':'');
      input('sale').value=data.price||'';
    };
    if(draft.product)product.value=draft.product[i]||'';
    update();
    for(const k of ['size','qty','base','rate','sale'])if(draft[k]?.[i]!=null)input(k).value=draft[k][i];
    product.addEventListener('change',()=>{update();calculate()});
    one('.remove',row).addEventListener('click',()=>{if(rows.children.length>1)row.remove();calculate();});
    rows.append(row);
  }
  const draft=JSON.parse(one('#buy-draft')?.textContent||'{}');
  for(let i=0;i<Math.min(100,draft.product?.length||1);i++)line(draft,i);
  add.addEventListener('click',()=>{if(rows.children.length<100){line();calculate();one('select',rows.lastElementChild).focus();}});
  form.addEventListener('input',calculate);
  form.addEventListener('change',calculate);
  form.addEventListener('submit',e=>{
    calculate();
    if(!form.reportValidity()){e.preventDefault();return;}
    const caution=losing?'Có dòng bán dưới giá vốn. ':'';
    const price=form.elements.publish.checked?' Giá bán trên website cũng sẽ thay đổi.':'';
    if(!confirm(caution+'Lưu phiếu và cộng '+one('#buy-count').textContent+' sản phẩm vào kho với tổng vốn '+one('#buy-cost').textContent+'?'+price))e.preventDefault();
  });
  calculate();
  const normalize=s=>s.toLowerCase().normalize('NFD').replace(/[\u0300-\u036f]/g,'').replaceAll('đ','d');
  one('#buy-search')?.addEventListener('input',e=>{
    const q=normalize(e.target.value.trim());
    let qty=0n,cost=0n,profit=0n;
    page.querySelectorAll('.buy-table tbody tr').forEach(row=>{
      row.hidden=!normalize(row.textContent).includes(q);
      if(row.hidden)return;
      qty+=BigInt(row.dataset.units);cost+=BigInt(row.dataset.cost);profit+=BigInt(row.dataset.profit);
    });
    if(one('#sum-qty')){
      text(one('#sum-qty'),qty.toLocaleString('vi-VN'));
      text(one('#sum-cost'),cost.toLocaleString('vi-VN'));
      text(one('#sum-profit'),profit.toLocaleString('vi-VN'),profit<0n);
    }
  });
})();
