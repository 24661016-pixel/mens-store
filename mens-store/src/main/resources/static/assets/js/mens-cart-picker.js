/* MENS CART PICKER V1 — view/edit existing cart quantity, check size availability.
 * Intentionally does not fabricate color-SKU variants or modify checkout APIs.
 */
(() => {
  'use strict';
  const MARK = 'mensCartPickerV1';
  if (window[MARK]) return;
  window[MARK] = true;

  const $ = (s, p=document) => p.querySelector(s);
  const $all = (s, p=document) => [...p.querySelectorAll(s)];
  const make = (tag, cls, txt) => {
    const e = document.createElement(tag);
    if (cls) e.className = cls;
    if (txt !== undefined) e.textContent = String(txt);
    return e;
  };
  const safeInt = v => {
    const n = Number(v);
    return Number.isSafeInteger(n) && n >= 0 ? n : null;
  };
  const limitQty = (q, max) => Math.min(Math.max(safeInt(q) || 1, 1), Math.max(1, max));
  const detectColor = name => {
    const m = (name || '').match(/xanh\s*navy|xanh\s*denim|trắng|đen|xám|ghi|nâu|be|kem|xanh|đỏ/i);
    return m ? m[0] : 'Theo mẫu';
  };
  // Page may be the original cart page or an offcanvas rendered on the storefront.
  const cartContexts = () => {
    const list = [];
    if (/^\/gio-hang\/?$/.test(location.pathname)) list.push(document);
    $all('#cartOffcanvas, [data-cart-drawer], .cart-offcanvas, #cartDrawer').forEach(x => list.push(x));
    return list;
  };
  const findRows = () => {
    const found = new Set();
    cartContexts().forEach(root => {
      $all('.cart-row, .cart-item, .cart-line, [data-cart-line]', root).forEach(row => found.add(row));
    });
    return [...found];
  };
  const getProductId = row => {
    const v = $('input[name="id"], input[name="productId"], [data-product-id]', row);
    if (v) {
      const n = safeInt(v.value || v.dataset.productId);
      if (n > 0) return n;
    }
    const link = $('a[href*="/san-pham/"]', row);
    const m = link?.getAttribute('href')?.match(/\/san-pham\/(\d+)(?:[?#/]|$)/);
    return m ? Number(m[1]) : null;
  };
  const description = row => {
    const link = $('a.product-name, a[href*="/san-pham/"]', row);
    const id = getProductId(row);
    const image = $('img', row);
    const sizeInput = $('input[name="size"],input[name="kichCo"],input[name="kich_co"]', row);
    const sizeText = $('[data-cart-size], .cart-size, .size-label', row);
    const quantityInput = $('form[action*="cap-nhat"] input[name="quantity"], .cart-actions input[name="quantity"], input[name="quantity"]', row);
    const url = link?.getAttribute('href') || (id ? '/san-pham/' + id : '/san-pham');
    const quantity = safeInt(quantityInput?.value) || 1;
    return {
      id, row, title: link?.textContent.trim() || row.dataset.productName || 'Sản phẩm MENS STORE',
      image: image?.getAttribute('src') || '', url,
      price: $('.price, [data-unit-price], .cart-price', row)?.textContent.trim() || '',
      currentSize: sizeInput?.value?.trim() || sizeText?.textContent?.replace(/^size\s*:?/i, '').trim() || '',
      quantityInput, quantity,
      updateForm: $('form[action*="cap-nhat"]',row),
      originalStock: (() => { const m=row.textContent.match(/(?:Kho|Còn)\s*:?\s*(\d+)/i); return m ? safeInt(m[1]) : null; })()
    };
  };

  let dialog, panel, closingFocus;
  let current, stock, selectedSize, qty;
  let pendingRequest = 0;
  function modal() {
    if (dialog) return;
    dialog = make('div', 'mscp-backdrop');
    dialog.hidden = true;
    dialog.innerHTML = `
      <div class="mscp-panel" role="dialog" aria-modal="true" aria-labelledby="mscp-title">
        <button type="button" class="mscp-close" aria-label="Đóng bảng chọn">×</button>
        <div class="mscp-product">
          <img class="mscp-photo" alt="" />
          <div class="mscp-overview"><h2 id="mscp-title"></h2>
            <strong class="mscp-price"></strong><p class="mscp-stock"></p>
          </div>
        </div>
        <div class="mscp-scroll">
          <div class="mscp-field"><h3>Màu sắc</h3><div class="mscp-colors"></div>
            <p class="mscp-note">Màu được xác định theo mẫu sản phẩm. MENS STORE chưa quản lý nhiều màu chung một mã mẫu.</p>
          </div>
          <div class="mscp-field"><h3>Kích cỡ <span class="mscp-size-label"></span></h3>
            <div class="mscp-sizes" aria-live="polite"></div></div>
          <div class="mscp-field"><h3>Số lượng</h3><div class="mscp-qty">
            <button type="button" data-step="-1" aria-label="Giảm số lượng">−</button>
            <input type="number" min="1" max="99" step="1" inputmode="numeric" aria-label="Số lượng mua" />
            <button type="button" data-step="1" aria-label="Tăng số lượng">+</button>
            <span class="mscp-available"></span>
          </div></div>
        </div>
        <div class="mscp-footer">
          <p class="mscp-notice" role="status" aria-live="polite"></p>
          <div class="mscp-actions">
            <button type="button" class="mscp-update">Cập nhật số lượng</button>
            <button type="button" class="mscp-buy">Mua ngay</button>
          </div>
        </div>
      </div>`;
    panel = $('.mscp-panel', dialog);
    document.body.appendChild(dialog);
    $('.mscp-close',dialog).addEventListener('click', close);
    dialog.addEventListener('click', e=>{if(e.target===dialog) close();});
    document.addEventListener('keydown', e => {
      if(dialog.hidden) return;
      if(e.key==='Escape') { e.preventDefault(); close(); }
      if(e.key==='Tab') {
        const targets=$all('button:not(:disabled),input:not(:disabled),a[href]',panel).filter(el=>el.offsetParent!==null);
        if(!targets.length) return;
        const first=targets[0],last=targets[targets.length-1];
        if(e.shiftKey && document.activeElement===first){e.preventDefault();last.focus();}
        else if(!e.shiftKey && document.activeElement===last){e.preventDefault();first.focus();}
      }
    });
    $all('.mscp-qty button',dialog).forEach(b=>b.addEventListener('click',()=>{
      const d=Number(b.dataset.step)||0;
      const inp=$('.mscp-qty input',dialog);qty=limitQty(qty+d,maxQuantity());inp.value=qty;refresh();
    }));
    $('.mscp-qty input',dialog).addEventListener('change',e=>{qty=limitQty(e.target.value,maxQuantity());e.target.value=qty;refresh();});
    $('.mscp-update',dialog).addEventListener('click',update);
    $('.mscp-buy',dialog).addEventListener('click',buy);
  }
  function notice(text){$('.mscp-notice',dialog).textContent=text||'';}
  function close(){ if(!dialog||dialog.hidden)return;dialog.hidden=true;document.body.classList.remove('mscp-open');closingFocus?.focus?.(); }
  function maxQuantity(){
    if(!stock?.managed || !selectedSize) return 99;
    const line=stock.sizes.find(s=>s.code===selectedSize);
    // Existing cart quantity can be changed but the server will validate the actual stock.
    return line ? Math.max(1,Math.min(99,line.quantity)) : 1;
  }
  function chooseSize(s){selectedSize=s;qty=limitQty(qty,maxQuantity());$('.mscp-qty input',dialog).value=qty;refresh();}
  function refresh(){
    const rows=$all('.mscp-size',dialog);rows.forEach(el=>{
      const active=el.dataset.size===selectedSize;
      el.classList.toggle('active',active);
      el.setAttribute('aria-pressed',String(active));
    });
    $('.mscp-size-label',dialog).textContent=selectedSize?`· ${selectedSize}`:'';
    const line=stock?.sizes.find(x=>x.code===selectedSize);
    $('.mscp-available',dialog).textContent=stock?.managed&&line?`Còn ${line.quantity}`:'';
    const same=(selectedSize || '')===(current?.currentSize || '');
    const canUpdate=!!current?.updateForm&&!!current?.quantityInput&&(!stock?.managed||!line||line.quantity>0)&&same;
    const update=$('.mscp-update',dialog);
    update.disabled=same && !canUpdate;
    update.textContent=canUpdate?'Cập nhật số lượng':'Đổi size ở trang sản phẩm';
    // Never pretend a cart-size replacement is supported by the current backend.
    if(!same) notice('Để đổi size, mở trang sản phẩm và thêm lựa chọn mới; giỏ cũ sẽ được giữ nguyên.');
    else if(stock?.managed&&line?.quantity===0) notice('Size này đang hết hàng. Vui lòng chọn size còn hàng.');
    else notice('');
    $('.mscp-buy',dialog).disabled=stock?.managed&&line?.quantity===0;
  }
  async function show(row,trigger){
    modal();current=description(row);if(!current.id)return;
    stock=null;selectedSize=current.currentSize||'';qty=current.quantity;
    closingFocus=trigger||document.activeElement;
    $('.mscp-photo',dialog).src=current.image;
    $('.mscp-photo',dialog).alt=current.title;
    $('#mscp-title',dialog).textContent=current.title;
    $('.mscp-price',dialog).textContent=current.price||'Xem giá tại trang sản phẩm';
    $('.mscp-stock',dialog).textContent=current.originalStock!==null?`Kho tổng: ${current.originalStock}`:'Xem số lượng trong từng size';
    const colors=$('.mscp-colors',dialog);colors.replaceChildren();
    const color=make('span','mscp-color selected',detectColor(current.title));colors.appendChild(color);
    const sizes=$('.mscp-sizes',dialog);sizes.replaceChildren(make('p','mscp-note','Đang kiểm tra tồn kho theo size...'));
    $('.mscp-qty input',dialog).value=qty;
    $('.mscp-update',dialog).disabled=true;
    dialog.hidden=false;document.body.classList.add('mscp-open');$('.mscp-close',dialog).focus();
    const myRequest=++pendingRequest;
    try {
      const res=await fetch('/gio-hang/ton-kho/'+encodeURIComponent(current.id),{
        method:'GET',credentials:'same-origin',headers:{'Accept':'application/json'}
      });
      if(!res.ok) throw new Error('API chưa sẵn sàng');
      const obj=await res.json();
      if(myRequest!==pendingRequest||dialog.hidden)return;
      const entries=Array.isArray(obj?.sizes)?obj.sizes:[];
      stock={managed:obj.managed===true,sizes:entries.filter(v=>v&&typeof v.code==='string'&&safeInt(v.quantity)!==null).map(v=>({code:v.code,label:String(v.label||v.code),quantity:safeInt(v.quantity)}))};
      if(safeInt(obj.total)!==null) $('.mscp-stock',dialog).textContent='Kho tổng: '+obj.total;
      renderSizes();
    }catch(e){
      if(myRequest!==pendingRequest||dialog.hidden)return;
      stock={managed:false,sizes:[]};renderSizes();
      notice('Chưa tải được tồn kho từng size. Bạn vẫn có thể mở trang sản phẩm để chọn size.');
    }
  }
  function renderSizes(){
    const target=$('.mscp-sizes',dialog);target.replaceChildren();
    if(!stock.sizes.length){
      const p=make('p','mscp-note','Chưa có dữ liệu tồn kho theo size. Không hiển thị số lượng ước đoán.');target.appendChild(p);
      if(current.currentSize) {const b=make('button','mscp-size',current.currentSize);b.type='button';b.dataset.size=current.currentSize;b.addEventListener('click',()=>chooseSize(current.currentSize));target.appendChild(b);}
    }else{
      stock.sizes.forEach(s=>{
        const b=make('button','mscp-size',s.label);b.type='button';b.dataset.size=s.code;
        if(stock.managed){
          const badge=make('small','',s.quantity===0?'Hết hàng':'Còn '+s.quantity);b.appendChild(badge);
          b.disabled=s.quantity<=0;
        }else b.appendChild(make('small','','Chưa phân bổ'));
        b.addEventListener('click',()=>chooseSize(s.code));target.appendChild(b);
      });
      if(!stock.sizes.some(s=>s.code===selectedSize)) {
        selectedSize=stock.sizes.find(s=>!stock.managed||s.quantity>0)?.code||'';
      }
    }
    qty=limitQty(qty,maxQuantity());$('.mscp-qty input',dialog).value=qty;
    refresh();
  }
  function update(){
    if(!current) return;
    if(!current.updateForm||!current.quantityInput){
      notice('Biểu mẫu giỏ hàng hiện tại không hỗ trợ cập nhật nhanh.');return;
    }
    if((selectedSize||'')!==(current.currentSize||'')){
      // Existing CartService uses CartKey(productId,size); quantity update must not mutate a different size row.
      location.href=current.url;return;
    }
    if(stock?.managed){const line=stock.sizes.find(s=>s.code===selectedSize);if(line&&line.quantity<qty){notice('Không đủ hàng ở size đã chọn.');return;}}
    current.quantityInput.value=String(qty);
    if(typeof current.updateForm.requestSubmit==='function') current.updateForm.requestSubmit();
    else current.updateForm.submit();
  }
  function buy(){
    if(!current)return;
    // Only use an existing buy-now form; do not invent checkout semantics or modify the saved cart.
    const form=$('form[action*="mua-ngay"],form[action*="mua_ngay"]',current.row);
    if(form && (!selectedSize || selectedSize===current.currentSize)){
      const q=$('input[name="quantity"]',form);if(q)q.value=String(qty);
      if(typeof form.requestSubmit==='function')form.requestSubmit();else form.submit();return;
    }
    const u=new URL(current.url,location.href);
    if(selectedSize)u.searchParams.set('chon-size',selectedSize);
    location.href=u.href;
  }
  function decorate(){
    for(const row of findRows()){
      if(row.dataset.mscpAdded==='1')continue;
      const id=getProductId(row);if(!id)continue;
      row.dataset.mscpAdded='1';
      const button=make('button','mscp-launch','Chọn size / Xem kho');
      button.type='button';button.addEventListener('click',()=>show(row,button));
      const target=$('.cart-actions',row)||$('.product-name',row)?.parentElement||row;
      target.appendChild(button);
      const productLink=$('a.product-name',row);
      if(productLink){productLink.addEventListener('click',e=>{if(e.button!==0||e.ctrlKey||e.metaKey||e.shiftKey||e.altKey)return;e.preventDefault();show(row,productLink);});}
    }
  }
  decorate();
  // Cart drawer is often refreshed by the original home-store.js after AJAX updates.
  let scheduled=false;
  const observer=new MutationObserver(()=>{if(scheduled)return;scheduled=true;requestAnimationFrame(()=>{scheduled=false;decorate();});});
  observer.observe(document.body,{subtree:true,childList:true});
})();
