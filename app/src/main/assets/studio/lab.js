(function(){
'use strict';
const initial=()=>({schema:1,credits:0,hits:0,reward:10,price:40,level:1,speed:1});
const speeds=[0,.5,1,2,4];
function validate(g){
 const out=initial();
 for(const k of Object.keys(out)){
  if(!g||!(k in g)||!Number.isFinite(g[k]))throw Error('Неполное сохранение');
  const v=g[k];
  if(k==='speed'?!speeds.includes(v):!Number.isInteger(v)||v<0||v>1000000)throw Error('Проверьте диапазон');
  out[k]=v
 }
 if(out.schema!==1||out.price<1||out.reward<1||out.level<1||out.level>100)throw Error('Неверная версия или параметры');
 return out
}
let game;try{game=validate(db.sim)}catch(e){game=initial()}
let root,tab=0,raf=0,timer,angle=0,stamp=0,paintTime=0,lastSample=0,lastStats={},sum=0,count=0,slow=0,ring=[];
let tag='Тест 1',limit=50,trace='',caption='',lastPreview='';
const log=db.sessions||(db.sessions=[]);
function persist(){db.sim=Object.assign({},game);changed()}
function el(parent,kind,cls,t){
 const n=document.createElement(kind);n.className=cls||'';if(t!==undefined)n.textContent=t;parent.appendChild(n);return n
}
function btn(p,t,fn,cls){
 const b=el(p,'button',cls,t);b.onclick=fn;return b
}
function notify(text){
 if(!root)return;
 let n=$('notice');n.hidden=false;n.textContent=text;
 clearTimeout(timer);timer=setTimeout(()=>{n.hidden=true},3800)
}
function val(x,s){return Number.isFinite(x)?x+s:'—'}
function stat(k,v){if($(k))$(k).textContent=v}
function card(parent,title){
 const c=el(parent,'div','card');el(c,'div','label',title);return c
}
function fields(p,arr){
 const row=el(p,'div','stats');
 arr.forEach(([id,name])=>{let x=el(row,'div','num');el(x,'small','',name);el(x,'b','', '—').id=id})
}
function data(){
 let samples=ring.slice().sort((a,b)=>a-b);
 return {kind:'simulation',seconds:+(sum/1000).toFixed(1),frames:count,fps:sum?+(1000*count/sum).toFixed(1):0,
 p95:samples.length?+samples[Math.ceil(.95*samples.length)-1].toFixed(1):0,slow,limit,stats:lastStats,speed:game.speed}
}
function reset(){ring=[];sum=count=slow=stamp=lastSample=0;lastStats={}}
function record(obj,name){
 if(!obj||!obj.frames)return notify('Недостаточно данных для замера');
 obj.name=(name||tag).slice(0,70);obj.date=new Date().toISOString();log.unshift(obj);log.splice(20);
 tag='Тест '+(log.length+1);changed();save();notify('Замер сохранён')
}
function restore(obj){
 try{
  const safe=validate(obj);menu('Загрузить сохранение?');
  add('p','Уровень '+safe.level+' · баланс '+safe.credits+' · попаданий '+safe.hits+'. Текущее состояние будет заменено.');
  button('Восстановить',()=>{game=safe;persist();save();drawTab(0)},null,true);button('Отмена',()=>{})
 }catch(e){notify('Некорректное сохранение. Данные не изменены.')}
}
function chart(c){
 const w=c.width,h=c.height,x=c.getContext('2d');x.clearRect(0,0,w,h);
 const top=Math.max(60,limit*1.2),y=n=>h-4-Math.min(n/top,1)*(h-8);
 for(const a of [16.7,33.3,limit]){
  x.strokeStyle=a===limit?'#d58468':'#52678955';x.beginPath();x.moveTo(0,y(a));x.lineTo(w,y(a));x.stroke()
 }
 x.strokeStyle='#34b69e';x.lineWidth=2;x.beginPath();
 ring.slice(-120).forEach((v,i)=>x.lineTo(i*w/119,y(v)));x.stroke();
}
function frame(t){
 if(!root||document.hidden)return;
 if(stamp){
  const delta=t-stamp;
  if(delta>0){
   count++;sum+=delta;if(delta>limit)slow++;
   ring.push(delta);if(ring.length>600)ring.shift();
   angle=(angle+Math.min(100,delta)*game.speed*.0014)%(Math.PI*2)
  }
 }
 stamp=t;
 if($('arena'))scene($('arena'));
 if(t-paintTime>350){
  const v=data();paintTime=t;
  stat('fps',v.fps);stat('p95',v.p95+' мс');stat('slow',slow);
  stat('badge',v.fps+' FPS  /  ×'+game.speed);
  stat('details',v.seconds+' с  ·  '+count+' интервалов');
  if($('graph'))chart($('graph'));
 }
 if(t-lastSample>2000){
  lastSample=t;
  try{lastStats=JSON.parse(A.metrics())}catch(e){lastStats={}}
  stat('heap',val(lastStats.heap,' МБ'));stat('cpu',val(lastStats.cpu,'%'));stat('temperature',val(lastStats.temperature,' °C'));stat('watts',val(lastStats.watts,' Вт'))
 }
 raf=requestAnimationFrame(frame)
}
function target(c){return [c.width*(.5+.32*Math.cos(angle)),c.height*(.55+.26*Math.sin(angle))]}
function scene(c){
 let w=c.width,h=c.height,x=c.getContext('2d');
 x.fillStyle='#10172c';x.fillRect(0,0,w,h);
 for(let j=1;j<70;j++){
  x.fillStyle=j%6?'#4d637e':'#acf9fe';x.fillRect((j*139)%w,(j*j*93)%h,2,2)
 }
 const circle=(a,b,r,color)=>{x.beginPath();x.arc(a,b,r,0,7);x.fillStyle=color;x.fill()};
 let cx=w*.5,cy=h*.55;
 x.strokeStyle='#506890';x.lineWidth=2;x.beginPath();x.ellipse(cx,cy,w*.32,h*.26,0,0,7);x.stroke();
 const glow=x.createRadialGradient(cx-17,cy-24,2,cx,cy,55);glow.addColorStop(0,'#adeae8');glow.addColorStop(.55,'#558acc');glow.addColorStop(1,'#333c83');
 circle(cx,cy,54,glow);x.strokeStyle='#a2ceff';x.lineWidth=5;x.beginPath();x.ellipse(cx,cy,80,18,-.32,0,Math.PI);x.stroke();
 const [a,b]=target(c);
 circle(a,b,45,'#ffc96526');circle(a,b,31,'#ffe7a5');circle(a,b,24,'#ffba4a');circle(a,b,11,'#fff0ba')
}
function summary(){
 stat('score','◆  '+game.credits);stat('level','Уровень '+game.level);
 stat('hits','Попаданий '+game.hits+'  ·  '+(game.hits>=10?'★ Точный глаз':'До награды '+(10-game.hits)));
 stat('buy','Улучшить · '+game.price+' ◆')
}
function gamePage(a,b){
 const top=el(a,'div','stage'),c=el(top,'canvas');c.id='arena';c.width=700;c.height=420;
 c.setAttribute('aria-label','Орбита. Коснитесь золотой мишени');
 const badge=el(top,'div','','— FPS');badge.id='badge';el(top,'span').id='score';
 badge.onpointerdown=e=>{badge.setPointerCapture(e.pointerId)};
 badge.onpointermove=e=>{
 if(!badge.hasPointerCapture(e.pointerId))return;
 const rect=top.getBoundingClientRect();
 badge.style.left=Math.max(0,Math.min(top.clientWidth-badge.offsetWidth,e.clientX-rect.left-42))+'px';
 badge.style.top=Math.max(0,Math.min(top.clientHeight-badge.offsetHeight,e.clientY-rect.top-18))+'px'
 };
 c.onclick=e=>{
 let rect=c.getBoundingClientRect(),[x,y]=target(c);
 if(Math.hypot((e.clientX-rect.left)*c.width/rect.width-x,(e.clientY-rect.top)*c.height/rect.height-y)<56){
 game.hits=Math.min(1000000,game.hits+1);game.credits=Math.min(1000000,game.credits+game.reward);summary();persist()
 }};
 fields(a,[['fps','Кадр/с'],['p95','P95'],['slow','>'+limit+' мс']]);
 const ctl=card(a,'СКОРОСТЬ СИМУЛЯЦИИ'),speed=el(ctl,'div','speed');
 speeds.forEach(v=>btn(speed,v?'×'+v:'Пауза',()=>{game.speed=v;persist();Array.from(speed.children).forEach((n,i)=>n.classList.toggle('active',speeds[i]===v))},game.speed===v?'active':''));
 el(ctl,'p','','Коснитесь золотой мишени. Перетащите счётчик FPS в удобное место.');
 const box=card(b,'ОРБИТА   /   ТЕСТОВАЯ ЭКОНОМИКА');
 el(box,'b').id='level';el(box,'p').id='hits';
 const row=el(box,'div','actions');
 btn(row,'',()=>{
 if(game.credits<game.price)return notify('Недостаточно очков');
 if(game.level>=100)return notify('Максимальный уровень');
 game.credits-=game.price;game.level++;game.reward=Math.min(1000000,game.reward+2);persist();gamePageRefresh()
 },'accent').id='buy';
 btn(row,'Сброс',()=>{menu('Сбросить симуляцию?');button('Сбросить',()=>{game=initial();persist();drawTab(0)});button('Отмена',()=>{})});
 const inputs={};
 for(const [key,label] of [['credits','Баланс'],['reward','За попадание'],['price','Цена улучшения']]){
 let line=el(box,'label','line',label),n=el(line,'input');n.type='number';n.min=key==='credits'?0:1;n.max=1000000;n.value=game[key];inputs[key]=n
 }
 function gamePageRefresh(){summary();for(const k in inputs)inputs[k].value=game[k]}
 c.addEventListener('click',gamePageRefresh);
 btn(box,'Применить параметры',()=>{
 try{let next=Object.assign({},game);Object.keys(inputs).forEach(k=>next[k]=inputs[k].valueAsNumber);
 game=validate(next);persist();summary();notify('Параметры сохранены')}catch(e){notify('Нужны целые числа до 1 000 000. Цена и награда от 1.')}
 },'active');
 summary();
 const pay=card(b,'ИМИТАЦИЯ ПОКУПКИ   /   БЕЗ ОПЛАТЫ');
 const line=el(pay,'div','actions');
 btn(line,'Успех +100',()=>{game.credits=Math.min(1000000,game.credits+100);persist();gamePageRefresh();notify('Тестовая покупка зачислена')});
 btn(line,'Отказ',()=>notify('Платёж отклонён. Баланс прежний.'));
 btn(line,'Отмена',()=>notify('Пользователь отменил покупку.'));
 el(pay,'p','','Локальная модель. Соединения с Google Play нет.')
}
function reports(a,b){
 fields(a,[['fps','Кадр/с'],['p95','P95'],['slow','>'+limit+' мс']]);
 const chartBox=card(a,'ИНТЕРВАЛЫ КАДРОВ   /   МС');
 let c=el(chartBox,'canvas');c.id='graph';c.width=600;c.height=160;
 el(chartBox,'small').id='details';
 el(chartBox,'p','','График последних 120 интервалов. P95 для последних 600. Порог задержки отмечен оранжевым.');
 const row=el(chartBox,'div','actions');
 [33,50,100].forEach(v=>btn(row,v+' мс',()=>{if(v!==limit){limit=v;reset();drawTab(1)}},v===limit?'accent':''));
 const perf=card(a,'ПРОЦЕСС АТЛАСА И БАТАРЕЯ');
 for(const [k,n] of [['cpu','CPU · 100% на ядро'],['heap','Java-память'],['temperature','Батарея'],['watts','Батарея · заряд + / расход −']]){
 el(el(perf,'div','line',n),'b','','—').id=k
 }
 el(perf,'p','','Показания батареи относятся ко всему устройству. Доступность зависит от датчиков.');
 const saveBox=card(b,'ЗАМЕРЫ   /   ДО 20 ЗАПИСЕЙ');
 let name=el(saveBox,'input');name.id='reportName';name.value=tag;name.maxLength=45;name.oninput=()=>{tag=name.value};
 const controls=el(saveBox,'div','actions');
 btn(controls,'Сохранить замер',()=>{record(data());drawTab(1)},'accent');
 btn(controls,'Начать заново',()=>{reset();drawTab(1)});
 btn(controls,'Измерить веб-проект',()=>{
 if(!['html','css','js'].includes(ext()))return notify('Выберите HTML, CSS или JS в Студии');
 lastPreview=tag+' · '+current().name;stop();run(true)
 });
 el(saveBox,'p','','В лаборатории измеряются интервалы анимации. Для проекта измеряется время отрисовки окна Android. Возврат из предпросмотра сохраняет замер.');
 const list=card(b,'ИСТОРИЯ И СРАВНЕНИЕ');
 if(!log.length)el(list,'p','','Сохраните два замера одного типа, чтобы увидеть разницу.');
 if(log.length>=2){
 let recent=log[0],before=log.slice(1).find(i=>i.kind===recent.kind);
 if(before){
 const diff=k=>{let d=+(recent[k]-before[k]).toFixed(1);return (d>0?'+':'')+d};
 el(list,'p','',recent.name+' относительно '+before.name+' · '+diff('fps')+' кадр/с · P95 '+diff('p95')+' мс')
 }}
 log.forEach(item=>{
 const r=el(list,'div','record');el(r,'strong','',item.name);
 el(r,'p','',(item.kind==='preview'?'Окно':'Лаборатория')+' · '+item.seconds+' с · '+item.fps+' кадр/с · P95 '+item.p95+' мс · >'+(item.limit||50)+' мс × '+item.slow);
 el(r,'small','',new Date(item.date).toLocaleString())
 });
 if(log.length)btn(list,'Экспорт JSON',()=>A.exportFile('atlas-metrics.json',JSON.stringify(log,null,2),false),'active')
}
function reportFile(text){
 leave();imported('lab-'+Date.now()+'.txt',text);
}
function storage(a,b){
 const backups=card(a,'СОХРАНЕНИЯ ОРБИТЫ');
 let row=el(backups,'div','actions');
 btn(row,'Резервная копия',()=>{db.labBackup=Object.assign({},game);persist();if(save())notify('Копия сохранена')},'accent');
 btn(row,'Восстановить',()=>db.labBackup?restore(db.labBackup):notify('Создайте копию'));
 btn(row,'Экспорт JSON',()=>A.exportFile('orbit.json',JSON.stringify(game,null,2),false));
 btn(row,'Из файла',()=>A.labFile(false));
 btn(row,'Редактировать копию',()=>{leave();imported('orbit-'+Date.now()+'.json',JSON.stringify(game,null,2))});
 el(backups,'p','','Восстановление принимает только состояние симуляции «Орбита». Для правок откройте JSON в Студии, сохраните отдельный файл и загрузите его здесь.');
 const inspect=card(a,'ФАЙЛЫ И ДИАГНОСТИКА');
 row=el(inspect,'div','actions');
 btn(row,'JSON / XML',()=>{leave();A.open()});btn(row,'SQLite',()=>A.labFile(true));
 btn(row,'Сбои и ANR',()=>A.events());
 el(inspect,'p','','Выбирайте собственные файлы. SQLite открывается в режиме чтения до 16 МиБ. История завершений «Атласа» доступна с Android 11.');
 const notes=card(b,caption||'ОТЧЁТ');
 el(notes,'pre','result',trace||'Выберите данные или посмотрите замеры на вкладке «Метрики».');
 btn(notes,'Открыть отчёт в Студии',()=>reportFile(JSON.stringify({sessions:log,notes:trace},null,2)),'active');
 el(notes,'p','','Для анализа откройте отчёт и нажмите «ИИ». Проверьте содержимое перед отправкой. Автоматической передачи нет.')
}
function drawTab(n){
 tab=n;const m=$('labBody');m.textContent='';
 const a=el(m,'div'),b=el(m,'div');
 Array.from($('labTabs').children).forEach((k,i)=>k.classList.toggle('active',n===i));
 [gamePage,reports,storage][n](a,b);root.scrollTop=0
}
function stop(){cancelAnimationFrame(raf);stamp=0}
function start(){stop();if(root&&!document.hidden)raf=requestAnimationFrame(frame)}
function leave(){
 stop();if(root)root.remove();root=null;save();cm.refresh()
}
window.showLab=function(){
 if(root||locked)return;
 dismiss();reset();root=el(document.body,'div');root.id='lab';
 const shell=el(root,'div','shell'),head=el(shell,'div','bar');
 btn(head,'‹ Код',leave);el(head,'h1','','Игровая лаборатория');
 btn(head,'Тема',()=>{db.theme=document.body.classList.contains('light')?0:1;paint();changed()});
 let nav=el(shell,'div','strip');nav.id='labTabs';
 ['Орбита','Метрики','Данные'].forEach((v,i)=>btn(nav,v,()=>drawTab(i)));
 const notice=el(shell,'div');notice.id='notice';notice.hidden=true;
 el(shell,'div','cols').id='labBody';drawTab(0);start()
};
const previous=window.back;
window.back=()=>{if(root&&$('veil').hidden)leave();else previous()};
window.labReceive=(type,s)=>{
 if(!root)return false;
 if(type==='profile'){
  start();try{record(JSON.parse(s),lastPreview);drawTab(1)}catch(e){notify('Замер недоступен')}
 }else if(type==='restore'){try{restore(JSON.parse(s))}catch(e){notify('Ошибка чтения JSON')}}
 else if(type==='events'||type==='sqlite'){caption=type==='events'?'СБОИ И ANR':'SQLITE';trace=s;drawTab(2)}
 else if(type==='error'||type==='info')notify(s);
 else return false;
 return true
};
document.addEventListener('visibilitychange',()=>{if(root){if(document.hidden)stop();else start()}});
if(A.startLab&&A.startLab())window.showLab();
})();
