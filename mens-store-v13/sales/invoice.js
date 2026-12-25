// Offline A4 export. Draw only receipt fields, never the guest URL or browser chrome.
(() => {
  const el = s => document.querySelector(s);
  el('#print').onclick = () => window.print();
  el('#save').onclick = () => {
    try {
      const number=el('#number').textContent, pages=[];
      const canvas=document.createElement('canvas');
      canvas.width=1588; canvas.height=2246;
      const ctx=canvas.getContext('2d');
      ctx.scale(2,2);
      let y;
      const font=(size=15,bold=false)=>{ctx.font=(bold?'bold ':'')+size+'px Arial, sans-serif'};
      function text(value,x,align='left',color='#153d32'){
        ctx.textAlign=align;ctx.fillStyle=color;ctx.fillText(value,x,y);
      }
      function rule(color='#dde7e2'){ctx.fillStyle=color;ctx.fillRect(54,y,686,1);}
      function start(){
        ctx.fillStyle='#fff';ctx.fillRect(0,0,794,1123);
        y=75;font(26,true);text('MENS STORE',54);font(15,true);text(number,740,'right');
        y+=18;rule('#145d48');y+=48;font(30,true);text(el('h1').textContent,54);y+=42;
      }
      function end(){
        y=1050;rule();y+=26;font(12);text(el('footer').textContent,54);text('Trang '+(pages.length+1),740,'right');
        const raw=atob(canvas.toDataURL('image/jpeg',.96).split(',')[1]);
        pages.push(Uint8Array.from(raw,c=>c.charCodeAt(0)));
      }
      function fit(height,repeat=false){
        if(y+height>1036){end();start();if(repeat) heading();}
      }
      function wrap(value,max){
        const rows=[];let line='';
        for(const c of value){
          if(ctx.measureText(line+c).width>max){
            const pos=line.lastIndexOf(' ')+1 || line.length;
            rows.push(line.slice(0,pos).trim());line=line.slice(pos);
          }
          line+=c;
        }
        return [...rows,line.trim()];
      }
      function fields(selector){
        for(const line of document.querySelectorAll(selector+' div')){
          const large=line.classList.contains('net'),size=large?20:15;
          font(size,true);
          const rows=wrap(line.querySelector('dd').textContent,450);
          fit(31*rows.length+12);
          font(size,large);text(line.querySelector('dt').textContent,54,'left',large?'#145d48':'#4a655e');
          font(size,true);
          for(const row of rows){text(row,740,'right');y+=24;}
          y+=10;
        }
      }
      function heading(){
        ctx.fillStyle='#e6f3ed';ctx.fillRect(54,y-24,686,36);font(14,true);
        text('Sản phẩm',62);text('SL',432,'right');text('Đơn giá',578,'right');text('Thành tiền',732,'right');y+=42;
      }
      start();fields('#buyer');y+=18;fit(140);heading();
      for(const tr of document.querySelectorAll('tbody tr')){
        const cells=Array.from(tr.cells,c=>c.textContent);
        font();const rows=wrap(cells[0],330);
        fit(rows.length*22+24,true);font();
        text(cells[1],432,'right');text(cells[2],578,'right');text(cells[3],732,'right');
        for(const row of rows){text(row,62);y+=22;}
        rule();y+=28;
      }
      y+=12;fit(180);fields('.sums');end();
      const url=URL.createObjectURL(documentFile(pages,canvas.width,canvas.height));
      const link=document.createElement('a');link.href=url;link.download='MENS-STORE-'+number+'.pdf';link.click();
      setTimeout(()=>URL.revokeObjectURL(url),60000);
    } catch(e) {window.print();}
  };

  // One JPEG per page preserves Vietnamese glyphs without remote fonts or PDF services.
  function documentFile(pages,w,h){
    const parts=[],offsets=[0],encoder=new TextEncoder();
    let size=0;
    function put(value){
      const data=typeof value==='string'?encoder.encode(value):value;
      parts.push(data);size+=data.length;
    }
    function obj(id,contents){
      offsets[id]=size;put(id+' 0 obj\n');for(const chunk of contents)put(chunk);put('\nendobj\n');
    }
    put('%PDF-1.4\n');
    obj(1,['<< /Type /Catalog /Pages 2 0 R >>']);
    obj(2,['<< /Type /Pages /Count '+pages.length+' /Kids ['+pages.map((_,i)=>(3+i*3)+' 0 R').join(' ')+'] >>']);
    pages.forEach((image,i)=>{
      const id=3+i*3,draw='q 595 0 0 842 0 0 cm /Im Do Q';
      obj(id,['<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Resources << /XObject << /Im '+(id+1)+' 0 R >> >> /Contents '+(id+2)+' 0 R >>']);
      obj(id+1,['<< /Type /XObject /Subtype /Image /Width '+w+' /Height '+h+' /ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode /Length '+image.length+' >>\nstream\n',image,'\nendstream']);
      obj(id+2,['<< /Length '+draw.length+' >>\nstream\n',draw,'\nendstream']);
    });
    const start=size;
    put('xref\n0 '+offsets.length+'\n0000000000 65535 f \n');
    for(const offset of offsets.slice(1))put(String(offset).padStart(10,'0')+' 00000 n \n');
    put('trailer\n<< /Root 1 0 R /Size '+offsets.length+' >>\nstartxref\n'+start+'\n%%EOF\n');
    return new Blob(parts,{type:'application/pdf'});
  }
})();
