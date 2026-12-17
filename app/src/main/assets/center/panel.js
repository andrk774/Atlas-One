'use strict';
(function(){
const $=id=>document.getElementById(id);
function el(type,text,klass,parent){
  const node=document.createElement(type);
  if(text!==undefined)node.textContent=text;
  if(klass)node.className=klass;
  if(parent)parent.appendChild(node);
  return node;
}
const mobile=location.pathname==='/center';
const names={launch:'Запустить приложение',wait:'Пауза',check:'Проверить активное окно',stats:'Снять показатели',events:'Проверить журнал',shot:'Сохранить снимок',test:'Запустить Android-тесты',ocr:'Распознать текст на экране',reference:'Сохранить эталон экрана',compare:'Сравнить с эталоном'};
const labels={queued:'В очереди',active:'В работе',ok:'Готово',error:'Ошибка',warning:'Внимание',stopped:'Остановлено'};
const states={offline:'Нет связи',unauthorized:'Разрешите отладку на телефоне',old:'Обновите Platform Tools',bootloader:'Загрузчик',recovery:'Режим восстановления'};
let token='',admin=false,items=[],jobs=[],events=[],tab='board',chosen=new Set(),live=false,page=0,steps=[],modalEpoch=0;
let updateBusy=false,pendingSync=false,prevLayout='',lastFrames=0,lastStats=0,tipTimer,previousFocus;
const activeFrames=new Set(),metricsBusy=new Set();
function tell(msg){
  $('toast').textContent=msg;$('toast').hidden=false;
  clearTimeout(tipTimer);tipTimer=setTimeout(()=>$('toast').hidden=true,4300);
}
function fail(e){
  const msg=e.message||String(e);
  if(!$('shade').hidden)$('modalError').textContent=msg;
  else if(!$('entry').hidden)$('loginError').textContent=msg;
  else tell(msg);
}
function handle(fn){return async function(ev){try{await fn(ev);}catch(e){fail(e);}};}
function button(parent,title,fn,cls){
  const b=el('button',title,cls,parent);b.type='button';b.onclick=handle(fn);return b;
}
function field(parent,title,value){
  const f=el(value instanceof HTMLElement?'label':'div',undefined,'field',parent);
  el('span',title,'',f);
  if(value instanceof HTMLElement)f.appendChild(value);else el('span',String(value),'',f);
}
function line(parent,msg){return el('p',msg,'hint',parent);}
// Keep the native value and change handlers. Old WebViews use the system picker.
const picker=el('dialog',undefined,'choiceSheet',document.body);
const customPicker=typeof picker.showModal==='function';
picker.setAttribute('aria-labelledby','choiceTitle');
let opener=null;
function dismissPicker(){
  if(!picker.open)return;
  const prior=opener;opener=null;
  picker.close();picker.textContent='';
  if(prior&&prior.isConnected)prior.focus();
}
function openPicker(input){
  if(picker.open||!input.options.length||input.disabled)return;
  const field=input.closest('.field');
  const title=input.getAttribute('aria-label')||(field&&field.querySelector('span')||{}).textContent||'Выбор';
  const head=el('div',undefined,'modalhead',picker);
  el('h2',title,'',head).id='choiceTitle';
  const exit=button(head,'×',dismissPicker,'choiceClose');exit.setAttribute('aria-label','Закрыть');
  const body=el('div',undefined,'choiceScroll',picker);
  const index=input.selectedIndex;
  const choices=[];
  Array.from(input.options).forEach((option,i)=>{
    const value=option.value,label=option.label;
    const row=button(body,label,()=>{
      const next=input.options[i];
      dismissPicker();
      if(!input.isConnected||input.disabled||!next||next.value!==value||next.label!==label||next.disabled){
        tell('Список изменился. Откройте его ещё раз.');return;
      }
      if(input.selectedIndex===i)return;
      input.selectedIndex=i;
      input.dispatchEvent(new Event('input',{bubbles:true}));
      input.dispatchEvent(new Event('change',{bubbles:true}));
    },'choiceOption');
    row.setAttribute('aria-pressed',String(i===index));
    row.disabled=option.disabled;
    if(!row.disabled)choices.push(row);
  });
  body.onkeydown=e=>{
    const n=choices.indexOf(document.activeElement);
    if(n<0)return;
    const key={ArrowUp:n-1,ArrowDown:n+1,Home:0,End:choices.length-1}[e.key];
    if(typeof key==='number'){
      e.preventDefault();choices[(key+choices.length)%choices.length].focus();
    }
  };
  opener=input;picker.showModal();
  const active=body.children[index];
  ((active&&!active.disabled?active:choices[0])||exit).focus();
}
picker.oncancel=e=>{e.preventDefault();dismissPicker();};
picker.onclick=e=>{
  if(e.target!==picker)return;
  const rect=picker.getBoundingClientRect();
  if(e.clientX<rect.left||e.clientX>=rect.right||e.clientY<rect.top||e.clientY>=rect.bottom)dismissPicker();
};
function pickerInput(e){
  const target=e.target;
  return customPicker&&target instanceof HTMLSelectElement&&!target.multiple&&target.size<=1&&!target.disabled;
}
document.addEventListener('mousedown',e=>{
  if(e.button===0&&pickerInput(e)){e.preventDefault();e.target.focus();}
});
document.addEventListener('click',e=>{
  if(pickerInput(e)){e.preventDefault();openPicker(e.target);}
});

function close(){
  dismissPicker();
  modalEpoch++;
  $('shade').hidden=true;dispose($('body'));$('body').textContent='';$('choices').textContent='';
  $('modalError').textContent='';
  if(previousFocus&&previousFocus.isConnected)previousFocus.focus();
  previousFocus=null;
}
function modal(title){
  close();previousFocus=document.activeElement;
  $('heading').textContent=title;$('shade').hidden=false;$('modal').scrollTop=0;$('close').focus();
  return $('body');
}
function action(title,fn,style){
  const generation=modalEpoch;
  const b=button($('choices'),title,async function(){
    b.disabled=true;$('modalError').textContent='';
    try{await fn();if(generation===modalEpoch)close();}
    finally{b.disabled=false;}
  },style||'primary');
  return b;
}
$('close').onclick=close;
$('shade').onclick=e=>{if(e.target===$('shade'))close();};
window.atlasBack=function(){if(picker.open){dismissPicker();return true;}if(!$('shade').hidden){close();return true;}if(tab!=='board'){show('board');return true;}return false;};
document.addEventListener('keydown',e=>{
  if(picker.open)return;
  if(pickerInput(e)&&(e.key==='Enter'||e.key===' '||e.key==='F4'||(e.key==='ArrowDown'&&e.altKey))){
    e.preventDefault();openPicker(e.target);return;
  }
  if(e.key==='Escape')window.atlasBack();
  if(e.key!=='Tab'||$('shade').hidden)return;
  const controls=$('modal').querySelectorAll('button:not(:disabled),input,select');
  const first=controls[0],last=controls[controls.length-1];
  if(e.shiftKey&&document.activeElement===first){e.preventDefault();last.focus();}
  else if(!e.shiftKey&&document.activeElement===last){e.preventDefault();first.focus();}
});
async function api(op,params,file){
  const headers={'X-Atlas':'1','X-Session':token};
  let body;
  if(file){
    headers['X-Upload']=op;headers['X-Name']=encodeURIComponent(file.name);
    headers['X-Targets']=params.ids.join(',');body=file;
  }else{headers['Content-Type']='application/json';body=JSON.stringify(Object.assign({op:op},params||{}));}
  let r;
  try{r=await fetch('/api',{method:'POST',headers:headers,body:body,credentials:'omit',cache:'no-store'});}
  catch(e){throw Error(mobile?'Нет связи с ПК. Проверьте подключение и заново создайте код.':'Нет связи с программой на ПК. Проверьте, что она запущена.');}
  if(r.ok&&op==='frame')return r.blob();
  const data=await r.json();
  if(!r.ok){
    if(data.error&&data.error.indexOf('Войдите в Центр')===0)reset();
    throw Error(data.error||'Операция отклонена');
  }
  return data;
}
function reset(){
  token='';live=false;close();page=0;items=[];chosen.clear();prevLayout='';lastFrames=lastStats=0;
  $('panel').hidden=true;$('account').hidden=true;$('entry').hidden=false;
  dispose($('grid'));['grid','log','jobs','source','files'].forEach(id=>$(id).textContent='');
  $('file').value='';$('code').value='';jobs=[];events=[];
}
if(mobile){
  $('loginTitle').textContent='Управление с телефона';
  $('enterTitle').textContent='Подключение к компьютеру';$('keyLabel').textContent='Код с ПК';
  $('code').placeholder='8 цифр';$('code').setAttribute('inputmode','numeric');
  $('explain').textContent='На компьютере запустите панель «Атлас One». Она связывает ваши телефоны через Android Platform Tools.';
  $('tip').textContent='Код действует 3 минуты. Телефон получает доступ к устройствам, разрешённым на компьютере.';
}
(mobile?['Подключите этот телефон по USB или Wi-Fi и подтвердите отладку.','На ПК разрешите управление этим телефоном.','Нажмите «Телефон» в панели на ПК, выберите эту модель и запросите код.']:
['Убедитесь, что adb devices показывает ваши устройства.','Введите ключ из окна atlas_center.py.','Разрешите управление нужными телефонами.']).forEach(t=>el('div',t,'',$('guide')));
$('login').onsubmit=handle(async e=>{
  e.preventDefault();$('loginError').textContent='';
  const result=await api('login',{code:$('code').value.trim()});
  $('code').value='';token=result.token;admin=result.admin;
  $('panel').hidden=false;$('entry').hidden=true;$('account').hidden=false;
  $('wifi').hidden=!admin;$('pair').hidden=!admin;
  $('emptyText').textContent=admin?'Подтвердите отладку по USB на своём телефоне. Для уже сопряжённого Android 11 и новее выберите «＋ Wi-Fi».':'Разрешите доступ на компьютере. Здесь появятся доступные телефоны.';
  show('board');await sync();
});
$('exit').onclick=handle(async()=>{try{await api('logout');}finally{reset();}});
const video={fps:30,size:1280,rate:4,sound:false};
const alerts=new Set();
let notices=false;
function filtered(){
  const val=$('groups').value;
  return items.filter(d=>!val||(val==='*'?d.profile.star:('g'+d.profile.group)===val));
}
function grouped(){
  const gs=Array.from(new Set(items.map(d=>d.profile.group).filter(Boolean))).sort();
  const sel=$('groups'),before=sel.value;
  sel.textContent='';sel.appendChild(new Option('Все группы',''));
  sel.appendChild(new Option('★ Избранное','*'));
  gs.forEach(v=>sel.appendChild(new Option(v,'g'+v)));
  sel.value=before;if(sel.selectedIndex<0)sel.value='';
}
$('groups').onchange=()=>{chosen.clear();page=0;render();frames();};
function check(value){const c=el('input');c.type='checkbox';c.checked=!!value;return c;}
function opts(box,name,key,values){
  const input=el('select');
  values.forEach(v=>input.appendChild(new Option(v,v)));
  input.value=String(video[key]);field(box,name,input);
  return input;
}
$('videoOpts').onclick=()=>{
  const b=modal('Качество видео'),fps=opts(b,'Кадров/с · scrcpy','fps',[10,15,24,30,45,60]);
  const size=opts(b,'Длинная сторона, пикс.','size',[640,960,1280,1600,1920,2160]);
  const rate=opts(b,'Битрейт, Мбит/с','rate',[1,2,4,6,8,12,16,20]);
  const audio=check(video.sound);field(b,'Звук · scrcpy',audio);
  line(b,'Звук доступен в окне scrcpy на ПК с Android 11+. Для обычной записи действуют размер и битрейт. Запись без звука.');
  action('Сохранить',async()=>Object.assign(video,{fps:+fps.value,size:+size.value,rate:+rate.value,sound:audio.checked}));
};
$('clipboard').onclick=()=>{
  const b=modal('Буфер обмена'),t=el('textarea');t.rows=5;t.maxLength=4000;t.placeholder='Вставьте текст для второго экрана';
  b.appendChild(t);line(b,'Текст между панелью на ПК и управляющим телефоном. Удалится после получения или через 90 секунд. Не передавайте пароли.');
  button($('choices'),'Получить',async()=>{t.value=(await api('clipboard')).text;t.focus();t.select();});
  button($('choices'),'Копировать',async()=>{t.focus();t.select();if(!document.execCommand('copy'))throw Error('Скопируйте выделенный текст вручную');});
  action('Передать',async()=>{await api('clipboard',{text:t.value});tell('Передано в буфер');});
};
$('drop').ondragover=e=>{e.preventDefault();$('drop').classList.add('over');};
$('drop').ondragleave=()=>$('drop').classList.remove('over');
$('drop').ondrop=e=>{e.preventDefault();$('drop').ondragleave();if(e.dataTransfer.files.length!==1)return tell('Перетащите один файл');$('file').files=e.dataTransfer.files;};
$('backup').onclick=handle(async()=>{
  const source=$('source').value;if(!source)throw Error('Выберите устройство');
  const files=(await api('files',{id:source})).files,box=modal('Резервная копия ZIP');
  line(box,files.length?'Выберите файлы из Download/Atlas. Копия и список SHA-256 сохранятся на ПК.':'Нет доступных файлов');
  const controls=files.map(n=>{const c=check(false);field(box,n,c);return c;});
  if(files.length)action('Создать копию',async()=>{
    const names=files.filter((n,i)=>controls[i].checked);if(!names.length)throw Error('Выберите файлы');
    await api('backup',{ids:[source],names:names});show('journal');await sync();
  });
});
$('notices').onclick=handle(async()=>{
  notices=!notices;
  if(notices&&'Notification' in window&&Notification.permission==='default')await Notification.requestPermission();
  $('notices').textContent=notices?'Отключить уведомления':'Уведомления об ошибках';
  tell(notices?'Уведомления включены для этой вкладки':'Уведомления отключены');
});
$('cancelRetry').onclick=handle(async()=>{await api('cancelRetry');await sync();});
function spark(box,data){
  if(!data.length)return;
  const chart=el('canvas',undefined,'trend',box);chart.width=560;chart.height=128;
  const ctx=chart.getContext('2d');
  ctx.fillStyle='#f1f5fa';ctx.fillRect(0,0,560,128);
  for(let y=12;y<=116;y+=26){ctx.fillStyle='#d4deeb';ctx.fillRect(0,y,560,1);}
  const legend=el('div',undefined,'legend',box);
  [['cpu','CPU','#1762de'],['ram','RAM','#087b66'],['battery','Заряд','#904ac1'],['temp','°C','#bd500c']].forEach(pair=>{
    const k=pair[0];ctx.strokeStyle=ctx.fillStyle=pair[2];ctx.lineWidth=3;ctx.beginPath();
    data.forEach((m,i)=>{const v=k==='ram'?(m.total&&m.used!=null?m.used*100/m.total:null):m[k];if(v==null)return;
      const x=6+i*548/Math.max(1,data.length-1),y=116-Math.min(100,Math.max(0,v))*1.04;
      ctx.lineTo(x,y);ctx.fillRect(x-3,y-3,6,6);
    });ctx.stroke();el('span',pair[1],k,legend);
  });
  line(box,'Последние замеры · до 60 точек · шкала 0–100');
}
function available(){return items.filter(d=>d.enabled);}
function selected(){return filtered().filter(d=>d.enabled).filter(d=>chosen.has(d.id));}
function caption(d){return d.model+' · '+d.id.slice(0,4);}
function updateSelection(){
  $('selected').textContent='Выбрано '+selected().length+' из '+available().length;
  const count=filtered().filter(d=>d.enabled).length;
  $('all').textContent=chosen.size&&chosen.size>=Math.min(25,count)?'Снять выбор':count>25?'Выбрать первые 25':'Выбрать все';
  $('all').disabled=!available().length;
  items.forEach(d=>{
    const box=$('box'+d.id);if(!box)return;
    box.checked=chosen.has(d.id);$('card'+d.id).classList.toggle('chosen',box.checked);
  });
}
$('all').onclick=()=>{
  const eligible=filtered().filter(d=>d.enabled);
  if(chosen.size>=Math.min(25,eligible.length))chosen.clear();
  else{chosen.clear();eligible.slice(0,25).forEach(d=>chosen.add(d.id));}
  updateSelection();
};
function show(next){
  tab=next;$('timed').hidden=!admin||next!=='plans';
  Array.from($('tabs').children).forEach(b=>{
    const active=b.dataset.tab===next;$(b.dataset.tab).hidden=!active;b.classList.toggle('active',active);
  });
  $('viewOptions').hidden=next!=='board';
  if(next!=='board')hideFrames();
  if(next==='transfer')sources();
  if(next==='journal')renderLog();
}
Array.from($('tabs').children).forEach(b=>b.onclick=()=>show(b.dataset.tab));
function pick(select,devices){
  const v=select.value;select.textContent='';
  devices.forEach(d=>select.appendChild(new Option(caption(d),d.id)));
  if(devices.some(d=>d.id===v))select.value=v;
}
function authorize(d){
  if(d.state!=='device'){tell(states[d.state]);return;}
  const box=modal(d.enabled?'Отключить управление':'Разрешить управление');
  field(box,'Устройство',d.model);field(box,'Подключение',d.via);field(box,'Идентификатор',d.serial);
  line(box,d.enabled?'Следующие действия будут запрещены. Уже начатая команда может завершиться.':'Разрешайте доступ только к своим устройствам. Панель сможет показывать экран, выполнять жесты, передавать файлы и устанавливать выбранные APK. Подключённый телефон также получит доступ.');
  action(d.enabled?'Отключить':'Разрешить',async()=>{
    await api('allow',{id:d.id,enabled:!d.enabled});
    if(!d.enabled&&chosen.size<25)chosen.add(d.id);
    await sync();
  });
}
$('pair').onclick=()=>{
  const box=modal('Мобильная панель');
  if(available().length){
    const list=el('select');pick(list,available());field(box,'Телефон',list);
    line(box,'Откройте «Центр устройств» на выбранном телефоне. Новый код отключит прежнюю мобильную панель. Доступ распространяется на все разрешённые устройства.');
    action('Получить код',async()=>{
      const data=await api('pair',{id:list.value});
      const p=modal('Одноразовый код');
      field(p,'Устройство',list.options[list.selectedIndex].text);
      const qr=el('canvas',undefined,'qr',p);qr.width=qr.height=232;
      const g=qr.getContext('2d');g.fillStyle='#fff';g.fillRect(0,0,232,232);g.fillStyle='#000';
      data.matrix.forEach((row,y)=>row.forEach((bit,x)=>{if(bit)g.fillRect(32+8*x,32+8*y,8,8);}));
      el('h1',data.pin,'',p);line(p,'Введите этот код в «Атлас One» в течение трёх минут. Не сообщайте его другим.');
      action('Готово',sync);
    });
  }else line(box,'Сначала разрешите доступ к телефону на вкладке «Экраны».');
  action('Отозвать доступ',async()=>{await api('unpair');await sync();},'link');
};
$('wifi').onclick=()=>{
  const box=modal('Отладка по Wi-Fi');
  line(box,'Android 11 и новее. Включите беспроводную отладку. Сначала выполните сопряжение с этим ПК через Android Studio или adb pair на компьютере.');
  const host=el('input');host.placeholder='192.168.1.20:37001';
  field(box,'Адрес и порт',host);const retry=check(false);field(box,'Повторять подключение',retry);line(box,'Каждые 30 секунд до остановки программы. После разрыва снова подтвердите управление.');
  line(box,'Укажите адрес из основного окна беспроводной отладки. Порт сопряжения используется только на первом этапе.');
  action('Подключить',async()=>{await api('connect',{host:host.value.trim(),reconnect:retry.checked});await sync();});
};
function dispose(root){
  Array.from(root.querySelectorAll('img')).forEach(img=>{if(img.src)URL.revokeObjectURL(img.src);img.removeAttribute('src');});
}
function hideFrames(){
  live=false;dispose($('grid'));$('preview').textContent='Показать экраны';
  Array.from($('grid').querySelectorAll('.screen')).forEach(b=>{b.firstChild.hidden=false;b.lastChild.hidden=true;});
}
function metric(v,unit){return v==null?'—':String(v)+unit;}
function stats(d){
  const m=d.stats;
  if(!d.enabled)return states[d.state]||'Доступ выключен';
  if(!m)return 'Без замера';
  return 'CPU '+metric(m.cpu,'%')+' · '+metric(m.temp,' °C')+' · '+metric(m.battery,'% заряда');
}
function render(){
  const n=Number($('cols').value),size=n*n,count=Math.ceil(filtered().length/size);
  page=Math.max(0,Math.min(page,count-1));const grid=$('grid');
  const list=filtered().slice(page*size,(page+1)*size);
  const hash=n+'-'+page+'-'+list.map(d=>[d.id,d.enabled,d.state,d.control,d.profile.star,d.profile.group].join(':')).join('.');
  $('empty').hidden=items.length>0;$('noGroup').hidden=!items.length||!!list.length;
  $('media').hidden=available().length===0;
  $('preview').disabled=!available().length;
  $('count').textContent=items.length;
  $('status').textContent='Разрешено '+available().length+' · '+(admin?'На этом компьютере':'Подключено к ПК');
  if(hash!==prevLayout){
    prevLayout=hash;dispose(grid);grid.textContent='';grid.className='grid g'+n;
    list.forEach(d=>{
      const card=el('article',undefined,'card',grid);card.id='card'+d.id;
      const top=el('label',undefined,'cardtitle',card);
      const check=el('input',undefined,'',top);check.type='checkbox';check.id='box'+d.id;check.disabled=!d.enabled;
      check.onchange=()=>{
        if(check.checked&&chosen.size<25)chosen.add(d.id);
        else{chosen.delete(d.id);if(check.checked)tell('До 25 устройств за одну операцию');}
        updateSelection();
      };
      const title=el('span',(d.profile.star?'★ ':'')+d.model,'ellipsis',top);title.title=caption(d);
      el('span',d.via,'badge'+(d.enabled?'':' dim'),top);
      const frame=button(card,'',()=>d.enabled?details(d.id):authorize(d),'screen');
      frame.id='frame'+d.id;
      frame.setAttribute('aria-label','Открыть '+d.model);
      el('span',d.enabled?(d.control&&!admin?'Этот телефон':'Открыть экран'):states[d.state]||'Разрешить','',frame);
      const img=el('img',undefined,'',frame);img.hidden=true;img.alt='Экран '+d.model;
      el('div',stats(d),'stats',card).id='stat'+d.id;
      button(card,d.enabled?'Управление':states[d.state]||'Разрешить',()=>d.enabled?details(d.id):authorize(d),'link');
    });
    lastFrames=0;
  }
  $('pages').textContent='';
  if(count>1){
    button($('pages'),'‹',()=>{page--;render();frames();}).disabled=!page;
    el('span',(page+1)+' / '+count,'',$('pages'));
    button($('pages'),'›',()=>{page++;render();frames();}).disabled=page===count-1;
  }
  list.forEach(d=>{$('stat'+d.id).textContent=stats(d)+(d.busy?' · Задание':'');});
  updateSelection();
}
let pool=[];
async function pump(){
  while(activeFrames.size<4&&pool.length){
    const task=pool.shift();
    if(activeFrames.has(task.id)||!task.valid())continue;
    activeFrames.add(task.id);
    try{
      const data=await api('frame',{id:task.id,wide:task.wide});
      if(task.valid()){
        const img=task.img;
        if(img.src)URL.revokeObjectURL(img.src);
        img.src=URL.createObjectURL(data);img.hidden=false;
        task.label.hidden=true;
      }
    }catch(e){if(task.valid()){
      task.label.hidden=false;task.label.textContent=e.message;task.img.hidden=true;
    }}finally{activeFrames.delete(task.id);pump();}
  }
}
function enqueue(task){
  if(activeFrames.has(task.id)||pool.some(x=>x.id===task.id&&x.wide===task.wide&&x.valid()))return;
  if(task.wide)pool.unshift(task);else pool.push(task);
  pump();
}
function frames(){
  if(!live||tab!=='board'||document.hidden||!$('shade').hidden)return;
  lastFrames=Date.now();
  available().forEach(d=>{
    const f=$('frame'+d.id);if(!f||(d.control&&!admin))return;
    enqueue({id:d.id,wide:false,img:f.lastChild,label:f.firstChild,
      valid:()=>live&&tab==='board'&&f.isConnected&&!document.hidden&&$('shade').hidden});
  });
}
$('cols').onchange=()=>{page=0;render();frames();};
$('preview').onclick=()=>{
  if(live){hideFrames();return;}
  live=true;$('preview').textContent='Скрыть экраны';frames();
};
function details(id){
  const d=items.find(m=>m.id===id);if(!d||!d.enabled)return;
  const box=modal(d.model),gen=modalEpoch;
  if(!d.control||admin){
    const label=el('p','Получение кадра…','hint',box);
    const img=el('img',undefined,'',box);img.id='remote';img.dataset.device=id;img.hidden=true;img.draggable=false;img.alt='Экран устройства';
    let start=null;
    const refresh=()=>{
      if(gen!==modalEpoch||!token){clearInterval(timer);return;}
      if(!start&&!document.hidden)enqueue({id:id,wide:true,img:img,label:label,valid:()=>gen===modalEpoch&&!document.hidden});
    };
    const timer=setInterval(refresh,1800);refresh();
    const keys=el('div',undefined,'actions',box);keys.id='remoteBar';
    async function control(data){await api('input',Object.assign({id:id},data));setTimeout(refresh,310);}
    [['Назад','back'],['Домой','home'],['Недавние','recent']].forEach(pair=>button(keys,pair[0],()=>control({key:pair[1]})));
    function point(e){
      const r=img.getBoundingClientRect();
      return [(e.clientX-r.left)/r.width,(e.clientY-r.top)/r.height].map(n=>Math.min(10000,Math.max(0,Math.round(10000*n))));
    }
    img.onpointerdown=e=>{if(!e.isPrimary)return;img.setPointerCapture(e.pointerId);start=[point(e),Date.now()];};
    img.onpointercancel=()=>{start=null;};
    img.onpointerup=handle(async e=>{
      if(!start||!e.isPrimary)return;
      const a=start[0],b=point(e),ms=Math.max(80,Math.min(1500,Date.now()-start[1]));start=null;
      const tap=Math.abs(a[0]-b[0])+Math.abs(a[1]-b[1])<180&&ms<500;
      await control({key:tap?'tap':'swipe',points:tap?a:a.concat(b),ms:ms});
    });
    line(box,'Нажмите или проведите по кадру. Изображение обновляется с задержкой. Защищённые окна могут быть чёрными.');
  }else line(box,'Это управляющий телефон. Для просмотра его экрана используйте ПК.');
  field(box,'Подключение',d.via);if(admin)field(box,'Идентификатор',d.serial);
  const readings=el('div',undefined,'',box);
  function paint(m){
    readings.textContent='';spark(readings,d.history);
    field(readings,'Процессор',metric(m.cpu,' %'));
    field(readings,'Память',metric(m.used,'')+' / '+metric(m.total,' МиБ'));
    field(readings,'Батарея',metric(m.battery,' %'));
    field(readings,'Температура АКБ',metric(m.temp,' °C'));
    if(m.logMissing)line(readings,'Журнал Android недоступен.');
  }
  if(d.stats)paint(d.stats);
  const refresh=async()=>{const s=await measure(d);if(s&&gen===modalEpoch)paint(s);};
  refresh().catch(fail);
  button($('choices'),'Обновить',refresh,'link');
  if(admin){
    button($('choices'),'Отключить',()=>authorize(d),'link');
    const group=el('input');group.value=d.profile.group||'';group.maxLength=42;group.placeholder='Например, Гостиная';
    const star=check(d.profile.star);field(box,'Группа',group);field(box,'Избранное',star);
    button($('choices'),'Сохранить группу',async()=>{await api('profile',{id:id,group:group.value,star:star.checked});close();await sync();});
    button($('choices'),'Окно scrcpy',async()=>{await api('scrcpy',Object.assign({id:id},video));tell('Запрошено отдельное окно scrcpy на ПК');});
  }
}
async function measure(d){
  if(metricsBusy.has(d.id))return;
  metricsBusy.add(d.id);
  try{
    const m=await api('metrics',{id:d.id});d.stats=m;
    const v=$('stat'+d.id);if(v)v.textContent=stats(d);
    return m;
  }finally{metricsBusy.delete(d.id);}
}
async function measurements(list){
  lastStats=Date.now();
  let errors=0;
  for(let i=0;i<list.length&&token;i+=3){
    await Promise.all(list.slice(i,i+3).map(d=>measure(d).catch(()=>{errors++;})));
  }
  if(errors)tell('Нет данных для '+errors+' устр.');
}
$('refreshStats').onclick=handle(()=>measurements(selected().length?selected():available()));
async function sync(){
  if(!token)return;
  if(updateBusy){pendingSync=true;return;}
  updateBusy=true;const session=token;
  try{
    const s=await api('state');if(token!==session)return;
    const before=available().map(d=>d.id).join(',');
    items=s.items;jobs=s.jobs;events=s.events;grouped();
    $('cancelRetry').hidden=!s.retry;
    $('pending').textContent='';
    s.scheduled.forEach(j=>{const row=el('div',undefined,'line',$('pending'));el('span',new Date(j.at*1000).toLocaleString()+' · '+j.count,'',row);
      button(row,'Отменить',async()=>{await api('unschedule',{id:j.id});await sync();});});
    jobs.forEach(j=>{if(j.status==='error'&&!alerts.has(j.id)){alerts.add(j.id);
      if(notices){tell(j.model+' · '+j.detail);if('Notification' in window&&Notification.permission==='granted'){try{new Notification('Атлас One · Ошибка',{body:j.model+' · '+j.title});}catch(e){}}}
    }});
    chosen.forEach(k=>{if(!items.some(d=>d.id===k&&d.enabled))chosen.delete(k);});
    Array.from(document.querySelectorAll('.output')).forEach(n=>n.textContent='Сохранение на ПК · '+s.folder);
    const n=jobs.filter(j=>['active','queued'].indexOf(j.status)!==-1).length;
    $('jobsTab').textContent='Журнал'+(n?' · '+n:'');
    render();if(tab==='journal')renderLog();
    if(!$('shade').hidden&&$('remote')&&!available().some(d=>d.id===$('remote').dataset.device))close();
    if(tab==='transfer'&&before!==available().map(d=>d.id).join(','))sources();
    if(live&&!lastFrames)frames();
  }catch(e){$('status').textContent=e.message;hideFrames();if(!token)fail(e);}
  finally{updateBusy=false;if(pendingSync){pendingSync=false;sync();}}
}
$('sync').onclick=handle(async()=>{await sync();frames();});
setInterval(()=>{if(token&&!document.hidden)sync();},4500);
setInterval(()=>{
  if(!token||document.hidden)return;
  const delay=Number($('pace').value);
  if(delay&&Date.now()-lastFrames>delay*1000)frames();
  if(live&&Date.now()-lastStats>30000)measurements(available().filter(d=>$('frame'+d.id)));
},800);
document.addEventListener('visibilitychange',()=>{if(document.hidden)hideFrames();else sync();});
function sources(){
  pick($('source'),available());$('files').textContent='';$('files').appendChild(new Option('Обновите список',''));
}
$('source').onchange=()=>{$('files').textContent='';};
$('catalog').onclick=handle(async()=>{
  const id=$('source').value;if(!id)throw Error('Выберите источник');
  const s=await api('files',{id:id});
  if($('source').value!==id)return;
  $('files').textContent='';
  s.files.forEach(name=>$('files').appendChild(new Option(name,name)));
  if(!s.files.length)$('files').appendChild(new Option('Папка пуста',''));
});
function batch(op,args,file){
  let devices=selected();
  if(op==='save')devices=available().filter(d=>d.id===args.source);
  if(op==='copy')devices=devices.filter(d=>d.id!==args.source);
  if(!devices.length)throw Error('Выберите получателей на вкладке «Экраны»');
  const titles={schedule:'Запланировать сценарий',push:'Передать файл',copy:'Скопировать файл',save:'Сохранить на ПК',install:'Установить или обновить APK',record:'Записать видео',shot:'Сохранить снимки',scenario:'Запустить сценарий'};
  const box=modal(titles[op]);field(box,'Устройства',devices.map(caption).join(', '));
  if(file){
    field(box,'Файл',file.name);field(box,'Размер',(file.size/1048576).toFixed(2)+' МиБ');
    if(op==='install')line(box,'Устанавливайте APK только из проверенного источника. Существующую установку не удаляем. Совместимость проверяет Android.');
  }
  if(args.name)field(box,'Файл',args.name);
  if(op==='schedule')field(box,'Время',new Date(args.at*1000).toLocaleString());
  if(op==='scenario'||op==='schedule')field(box,'Шаги',steps.map(k=>names[k]).join(' → '));
  if(op==='record'||op==='shot')line(box,'Экраны могут содержать личные данные. Получите согласие всех участников. Снимки и видео сохраняются на компьютере. Видео также остаются в Download/Atlas без звука.');
  const duration=el('input');duration.type='number';duration.min=3;duration.max=180;duration.value=15;
  if(op==='record')field(box,'Секунды',duration);
  action('Отмена',async()=>{},'link');
  action('Подтвердить',async()=>{
    args.ids=devices.map(d=>d.id);
    if(op==='record')Object.assign(args,video,{seconds:Number(duration.value)});
    if(file)$('progress').textContent='Передача на компьютер…';
    try{
      const s=await api(op,args,file);
      if(file)$('file').value='';
      if(op==='schedule')tell('Добавлено в расписание');else{tell('В очереди · '+s.accepted);show('journal');}await sync();
    }finally{$('progress').textContent='';}
  });
}
['push','install'].forEach(op=>{
  $(op).onclick=handle(()=>{
    const file=$('file').files[0];if(!file)throw Error('Выберите файл');
    if(op==='install'&&!/\.apk$/i.test(file.name))throw Error('Нужен файл APK');
    batch(op,{},file);
  });
});
['copy','save'].forEach(op=>$(op).onclick=handle(()=>{
  if(!$('files').value)throw Error('Обновите список и выберите файл');
  batch(op,{name:$('files').value,source:$('source').value});
}));
$('shot').onclick=handle(()=>batch('shot',{}));
$('video').onclick=handle(()=>batch('record',{}));
Object.keys(names).forEach(k=>$('step').appendChild(new Option(names[k],k)));
function renderSteps(){
  $('steps').textContent='';
  steps.forEach((step,index)=>{
    const row=el('div',undefined,'line',$('steps'));
    el('span',(index+1)+'. '+names[step],'',row);
    button(row,'↑',()=>{steps.splice(index-1,0,steps.splice(index,1)[0]);renderSteps();}).disabled=index===0;
    const remove=button(row,'×',()=>{steps.splice(index,1);renderSteps();});
    remove.setAttribute('aria-label','Удалить шаг '+(index+1));
  });
  $('pkgRow').hidden=steps.indexOf('launch')<0&&steps.indexOf('check')<0;
  $('delayRow').hidden=steps.indexOf('wait')<0;
  $('runnerRow').hidden=$('runnerNote').hidden=steps.indexOf('test')<0;
  $('remember').disabled=$('run').disabled=!steps.length;
  $('append').disabled=steps.length>=20;
  $('recipe').value=steps.join(',');
  if($('recipe').selectedIndex<0)$('recipe').value='';
}
$('recipe').onchange=()=>{steps=$('recipe').value.split(',').filter(Boolean);renderSteps();};
$('recipe').onchange();
$('append').onclick=()=>{steps.push($('step').value);renderSteps();};
$('metric').onchange=()=>$('condition').hidden=!$('metric').value;
$('schedule').onclick=handle(()=>{const at=Date.parse($('when').value);if(!(at>Date.now()))throw Error('Укажите будущее время');batch('schedule',Object.assign(recipe(),{at:Math.floor(at/1000)}));});
function recipe(){return {metric:$('metric').value,compare:$('compare').value,limit:+$('limit').value,steps:steps.slice(),package:$('pkg').value.trim(),delay:Number($('delay').value),runner:$('runner').value.trim()};}
$('remember').onclick=handle(async()=>{await api('remember',recipe());tell('Сценарий сохранён на ПК');});
$('restore').onclick=handle(async()=>{
  const data=await api('restore');steps=data.steps;$('metric').value=data.metric;$('compare').value=data.compare;$('limit').value=data.limit;$('metric').onchange();
  $('pkg').value=data.package;$('runner').value=data.runner;$('delay').value=data.delay;renderSteps();
});
$('run').onclick=handle(()=>batch('scenario',recipe()));
function renderLog(){
  $('jobs').textContent='';$('log').textContent='';
  if(!jobs.length)line($('jobs'),'Очередь пуста');
  jobs.slice().reverse().forEach(j=>{
    const row=el('div',undefined,'journalRow '+j.status,$('jobs'));
    const block=el('div',undefined,'',row);
    el('strong',j.model+' · '+j.title,'',block);
    el('small',j.detail,'',block);
    el('span',labels[j.status],'badge',row);
    if(j.status==='queued'||j.status==='active'&&j.title==='Сценарий'){
      button(row,'Стоп',async()=>{await api('stop',{id:j.id});tell('Остановка после текущего шага');},'link');
    }
  });
  if(!events.length)line($('log'),'Событий в этом сеансе пока нет');
  events.forEach(e=>{
    const row=el('div',undefined,'journalRow '+e.status,$('log'));
    const block=el('div',undefined,'',row);
    el('strong',e.time+' · '+e.device,'',block);el('small',e.title,'',block);
  });
}
$('export').onclick=handle(async()=>{const r=await api('export');tell('На ПК сохранён '+r.name);});
})();
