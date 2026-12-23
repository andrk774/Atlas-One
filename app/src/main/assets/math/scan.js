/* Crop first, then segment a single line. All inference is local. */
(function(g){
'use strict';
function classify(img,w,box){
 let a=new Float32Array(324);
 let scale=16/Math.max(box.w,box.h),dw=Math.max(1,Math.round(box.w*scale)),dh=Math.max(1,Math.round(box.h*scale));
 for(let y=0;y<dh;y++)for(let x=0;x<dw;x++){
  let x0=Math.floor(x*box.w/dw),x1=Math.ceil((x+1)*box.w/dw);
  let y0=Math.floor(y*box.h/dh),y1=Math.ceil((y+1)*box.h/dh),sum=0;
  for(let j=y0;j<y1;j++)for(let k=x0;k<x1;k++)sum+=img[(box.y+j)*w+box.x+k];
  a[(y+((18-dh)>>1))*18+x+((18-dw)>>1)]=sum/((x1-x0)*(y1-y0));
 }
 const layers=g.glyphs[1];
 layers.forEach(([n,scale,weights,bias],idx)=>{
  let b=bias.slice();
  for(let i=0;i<a.length;i++)if(a[i])for(let j=0;j<n;j++)b[j]+=scale*weights[i*n+j]*a[i];
  a=idx===layers.length-1?b:b.map(x=>Math.max(0,x));
 });
 const max=Math.max(...a),confidence=1/a.reduce((s,x)=>s+Math.exp(x-max),0);
 return [g.glyphs[0][a.indexOf(max)],confidence]
}
function read(rgba,w,h,ink=false){
 if(!Number.isInteger(w)||!Number.isInteger(h)||w*h>3240000||h<10||w<10||!rgba||rgba.length!==w*h*4)throw Error('Выберите область с одной строкой.');
 let pix=new Uint8Array(w*h),sum=new Float64Array((w+1)*(h+1));
 let avg=0;
 for(let y=0;y<h;y++){
  let s=0;
  for(let x=0;x<w;x++){
   let i=y*w+x,j=i*4;
   let z=rgba[j+3]<90?255:(rgba[j]*3+rgba[j+1]*6+rgba[j+2])/10;
   avg+=z;pix[i]=z;s+=z;sum[(y+1)*(w+1)+x+1]=s+sum[y*(w+1)+x+1]
  }
 }
 let dark=avg/(w*h)<112;
 const radius=Math.max(7,Math.round(Math.min(w,h)*.10)),step=w+1;
 let cols=new Int32Array(w),topY=new Int32Array(w).fill(h),bottomY=new Int32Array(w).fill(-1);
 for(let y=0;y<h;y++)for(let x=0;x<w;x++){
  let l=Math.max(0,x-radius),r=Math.min(w,x+radius+1),u=Math.max(0,y-radius),b=Math.min(h,y+radius+1);
  let mean=(sum[b*step+r]-sum[b*step+l]-sum[u*step+r]+sum[u*step+l])/((b-u)*(r-l));
  let k=y*w+x,z=pix[k];pix[k]=ink?+(z<155):+(dark?z>mean+26:z<mean-27);
  if(pix[k]){cols[x]++;topY[x]=Math.min(topY[x],y);bottomY[x]=y}
 }
 let boxes=[],start=-1;
 function span(end){
  let top=h,bot=-1,n=0;
  for(let j=0;j<h;j++)for(let i=start;i<end;i++)if(pix[j*w+i]){
    top=Math.min(top,j);bot=j;n++
  }
  if(n>=Math.max(4,w*h/120000)&&bot>=top)boxes.push({x:start,y:top,w:end-start,h:bot-top+1})
 }
 for(let i=0;i<=w;i++){
  if(cols[i]>=Math.max(1,Math.floor(h/450))){
   // A superscript can touch the next column without touching the base glyph.
   // Only split across a vertical gap, never through a diagonal stroke.
   if(start>=0&&i-start>=3&&topY[i-1]-bottomY[i]>2){span(i);start=i}
   if(start<0)start=i
  }
  else if(start>=0){span(i);start=-1}
 }
 if(!boxes.length||boxes.length>54)throw Error('Выделите одну строку на ровном фоне. Пишите крупно, с промежутками.');
 const tops=boxes.map(b=>b.h).sort((a,b)=>b-a);
 const tall=tops[Math.floor(tops.length*.25)];
 if(tall<8)throw Error('Символы слишком мелкие. Придвиньте камеру.');
 boxes=boxes.filter(b=>Math.max(b.w,b.h)>tall*.055);
 if(!boxes.length||boxes.length>42)throw Error('Выберите короткий пример до 42 знаков.');
 let lows=boxes.filter(b=>b.h>tall*.76).map(b=>b.y+b.h).sort((a,b)=>a-b);
 let floor=lows[Math.floor(lows.length/2)],text='',weak=0,above=false;
 for(let b of boxes){
  // An unavailable font glyph is often drawn as a hollow rectangle. A
  // digit guessed from that rectangle can silently change the arithmetic.
  if(b.w>=7&&b.h>b.w&&b.h<2.6*b.w){
   const at=(x,y)=>pix[(b.y+y)*w+b.x+x];
   let border=0,center=0;
   for(let i=0;i<b.w;i++)border+=(at(i,0)||at(i,1))+(at(i,b.h-1)||at(i,b.h-2));
   for(let i=0;i<b.h;i++)border+=(at(0,i)||at(1,i))+(at(b.w-1,i)||at(b.w-2,i));
   if(border>=1.94*(b.w+b.h)){
    for(let y=Math.ceil(b.h/4);y<.75*b.h;y++)
     for(let x=Math.ceil(b.w/4);x<.75*b.w;x++)center+=at(x,y);
    if(!center)throw Error('Вместо знака виден прямоугольник. Проверьте шрифт или введите пример вручную.')
   }
  }
  let [c,p]=classify(pix,w,b);
  if(b.h/b.w<.27){c='-';p=.99}
  if(b.h<tall*.32&&b.w<tall*.33&&b.y+b.h>floor-tall*.25){c='.';p=.85}
  if(b.h>3*b.w&&c!=='('&&c!==')')c='1';
  let up=b.h<.82*tall&&b.y+b.h<=Math.round(floor-.39*tall)&&/\d/.test(c)&&/[xy0-9)]$/.test(text);
  if(up&&!above)text+='^';
  above=up;
  if(p<.84)weak++;
  text+=c;
  b.char=c;b.p=p
 }
 return {text,weak,boxes}
}
g.readEquation=read;
})(typeof self!=='undefined'?self:globalThis);
