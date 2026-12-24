(function(){
'use strict';
const M=window.AtlasMath,$=id=>document.getElementById(id),expr=$('expr'),root=document.documentElement;
const native=location.hostname==='math.atlas.invalid';
const dayMode=location.hash.slice(1);
if(['night','amoled','dusk'].includes(dayMode))root.className=dayMode==='dusk'?'night dusk':dayMode;
const storage={
 read(k,alt){try{let v=localStorage.getItem('workbook.1.'+k);return v===null?alt:JSON.parse(v)}catch(e){return alt}},
 put(k,v){try{localStorage.setItem('workbook.1.'+k,JSON.stringify(v));return true}catch(e){return false}}
};
function el(tag,text,cls){let n=document.createElement(tag);if(cls)n.className=cls;if(text!=null)n.textContent=text;return n}
function button(text,fn,cls){let b=el('button',text,cls);b.onclick=fn;return b}
function clear(id){$(id).textContent='';return $(id)}
function show(id,on=true){$(id).hidden=!on}
function click(id,fn){$(id).onclick=fn}
function status(msg,ok=false){
 let id=page==='library'?'topicError':'status';$(id).textContent=msg||'';$(id).className=ok?'ok':'warning';show(id,!!msg);
 if(msg)$(id).scrollIntoView({block:'nearest'})
}
window.workbookBack=function(){
 if(!$('shade').hidden)close();
 else if(!$('capture').hidden)closeImage();
 else if(!$('parts').hidden)show('parts',false);
 else if(!$('pad').hidden){show('pad',false);$('keys').setAttribute('aria-expanded','false')}
 else if(page!=='desk')go('desk');
 else return false;
 return true
};
let page='desk',op='calc',deg=storage.read('deg',true),current=null,currentSpec=null,method=0,step=-1,worker=null,timer=0;
let items=storage.read('history',[]);if(!Array.isArray(items))items=[];
let remember=storage.read('remember',true),favorites=false;
let focused=null;
const modeGroups=[
 ['Основные',[['calc','Решить задачу','Пример, уравнение или система'],['graph','График','Функция от x'],['roots','Корни','Численный поиск для x'],['complex','Комплексные','Мнимая единица i']]],
 ['Алгебра',[['simple','Упростить','Сократить выражение'],['factor','Множители','Разложить на множители'],['expand','Скобки','Раскрыть скобки']]],
 ['Математический анализ · радианы',[['diff','Производная','По переменной x'],['integral','Первообразная','Без границ'],['area','Интеграл','С нижней и верхней границей'],['limit','Предел','При x → a'],['tangent','Касательная','К графику при x = a']]]
];
const modes={};modeGroups.forEach(g=>g[1].forEach(a=>modes[a[0]]=a[1]));
// Ignore damaged or obsolete records without dropping the rest of the history.
function validItem(item){
 if(!item||!item.spec||typeof item.ans!=='string'||typeof item.id!=='string'||!Number.isFinite(item.date))return false;
 const s=item.spec;
 if(s.topic)return Object.prototype.hasOwnProperty.call(M.topics,s.topic)&&Array.isArray(s.fields)&&
  M.topics[s.topic].fields.length===s.fields.length&&s.fields.every(x=>typeof x==='string'&&x.length<=144);
 return Object.prototype.hasOwnProperty.call(modes,s.op)&&typeof s.src==='string'&&s.src.length<=360&&
  typeof s.a==='string'&&typeof s.b==='string'&&typeof s.deg==='boolean'
}
items=items.filter(validItem).slice(0,160);
const saved={};
function modal(title){
 focused=document.activeElement;
 $('dialogTitle').textContent=title;show('shade');document.body.style.overflow='hidden';$('close').focus();$('choices').scrollTop=0;
 return clear('choices')
}
function close(){
 if($('shade').hidden)return;session=null;
 show('shade',false);document.body.style.overflow='';if(focused&&focused.focus)focused.focus()
}
function choose(title,groups,active,fn){
 let box=modal(title);
 groups.forEach(([name,rows])=>{
  box.appendChild(el('h3',name));
  rows.forEach(([key,label,description])=>{
   let b=button('',()=>{close();fn(key)},'option');
   b.setAttribute('aria-pressed',String(active===key));
   b.appendChild(el('span',label));b.appendChild(el('span',description));box.appendChild(b)
  })
 })
}
click('close',close);
$('shade').onclick=e=>{if(e.target===$('shade'))close()};
document.onkeydown=e=>{
 if(!$('shade').hidden){
  if(e.key==='Escape')close();
  if(e.key==='Tab'){
   let all=$('dialog').querySelectorAll('button'),first=all[0],last=all[all.length-1];
   if(e.shiftKey&&document.activeElement===first){last.focus();e.preventDefault()}
   else if(!e.shiftKey&&document.activeElement===last){first.focus();e.preventDefault()}
  }
 }
};
function cancel(){if(worker)worker.terminate();worker=null;clearTimeout(timer);$('solve').disabled=false}
function reset(){cancel();current=null;show('output',false);status('')}
function go(id){
 if(id===page){window.scrollTo(0,0);return}
 if(page==='desk'||page==='library')saved[page]=current&&{r:current,s:currentSpec,method,step,graph,point:$('point').value};
 reset();page=id;unit();['desk','library','practice','history'].forEach(p=>show(p,p===id));
 document.querySelectorAll('nav button').forEach(b=>{
  if(b.dataset.page===page)b.setAttribute('aria-current','page');else b.removeAttribute('aria-current')
 });
 if(id==='history')historyList();
 if(id!=='desk')closeImage();
 if(id==='desk'){editor();show('examples',!saved[id]&&!expr.value.trim())}
 const previous=saved[id];
 if(previous){
  showResult(previous.r,previous.s,false);
  if(previous.method)$('methods').children[previous.method].click();
  step=previous.step;paintSteps();
  if(current.graph&&previous.graph){graph=previous.graph;syncParams();$('point').value=previous.point;drawGraph()}
 }
 window.scrollTo(0,0)
}
document.querySelectorAll('nav button').forEach(b=>b.onclick=()=>go(b.dataset.page));
click('back',()=>{if(!$('capture').hidden)closeImage();else if(page!=='desk')go('desk');else if(native)location.href='atlasmath://back';else if(history.length>1)history.back();else go('desk')});
// Render only parsed trees, never insert untrusted markup.
function notation(node,depth=0){
 if(depth>18)throw Error();
 const o=node.op,container=el('div');container.style.display='inline';
 const child=v=>notation(v,depth+1),wrap=v=>{container.append('(',child(v),')')};
 if(!node.a)return document.createTextNode(o==='n'?M.fmt(node.n):o==='pi'?'π':o);
 if(o==='/'){
  let frac=el('div',null,'fraction');
  for(let x of [node.a,node.b]){let cell=el('div');cell.appendChild(child(x));frac.appendChild(cell)}
  return frac
 }
 if(o==='sqrt'){
  let inside=el('div',null,'radicand');inside.appendChild(child(node.a));container.append('√',inside)
 }else if(o==='^'){
  if(node.a.b||['neg','pos'].includes(node.a.op))wrap(node.a);else container.appendChild(child(node.a));
  let power=el('sup');power.appendChild(child(node.b));container.appendChild(power)
 }else if(node.b){
  let group=['+','-'];
  if(o==='*'&&group.includes(node.a.op))wrap(node.a);else container.appendChild(child(node.a));
  container.append(o==='*'?' · ':o==='-'?' − ':' + ');
  if((o!=='+'&&group.includes(node.b.op))||['neg','pos'].includes(node.b.op))wrap(node.b);else container.appendChild(child(node.b))
 }else if(o==='neg'||o==='pos'){
  container.append(o==='neg'?'−':'+');if(node.a.b)wrap(node.a);else container.appendChild(child(node.a))
 }else if(['!','°','%'].includes(o)){
  if(node.a.b||['neg','pos'].includes(node.a.op))wrap(node.a);else container.appendChild(child(node.a));
  container.append(o)
 }else{container.append(o);wrap(node.a)}
 return container
}
function typeset(str){
 if(typeof str!=='string'||str.length>360||!/[\/÷^²³√\n]|sqrt/.test(str))return null;
 try{
  const lines=str.trim().split(/\n|;/);
  let panel=el('div',null,'formula'),group=el('div',null,lines.length>1?'equations':'');
  for(let line of lines){
   let row=el('div');
   if(!line.trim())continue;
   for(let part of line.split(/(=|≈|≤|≥)/)){
    if(['=','≈','≤','≥'].includes(part))row.append(' '+part+' ');
    else row.appendChild(notation(M.parse(part.trim())))
   }
   group.appendChild(row)
  }
  panel.appendChild(group);panel.setAttribute('aria-label',str);return panel
 }catch(e){return null}
}
let piece=null;
function structure(kind){
 const labels={fraction:['Дробь','Числитель','Знаменатель','fracEdit'],power:['Степень','Основание','Показатель','powEdit'],
 radical:['Квадратный корень','Выражение под корнем','','radEdit'],systemEq:['Два уравнения','x + y = 7','x − y = 1','sysEdit']}[kind];
 const start=expr.selectionStart,end=expr.selectionEnd;
 piece={kind,start,end,old:expr.value};
 $('partTitle').textContent=labels[0];$('slots').className=labels[3];$('partHint').textContent='';
 let selected=expr.value.slice(start,end),lines=selected.split(/\n|;/);
 for(let i=0;i<2;i++){
  let field=$(i?'bottomPart':'topPart');field.placeholder=labels[i+1];field.setAttribute('aria-label',labels[i+1]);
  field.value=kind==='systemEq'?lines[i]||'':i?'':selected
 }
 show('bottomPart',kind!=='radical');show('parts');$('topPart').focus()
}
for(let kind of ['fraction','power','radical','systemEq'])click(kind,()=>structure(kind));
click('cancelPart',()=>{show('parts',false);expr.focus()});
click('usePart',()=>{
 if(!piece)return;
 let {kind,start,end,old}=piece,a=$('topPart').value.trim(),b=$('bottomPart').value.trim();
 try{
  if(expr.value!==old)M.fail('Выберите место вставки ещё раз.');
  if(!a||(!b&&kind!=='radical'))M.fail('Заполните поля.');
  if(kind==='systemEq'){
   if([a,b].some(s=>s.split('=').length!==2))M.fail('Введите два равенства.');
   for(let text of [a,b])text.split('=').forEach(x=>M.parse(x));
  }else{M.parse(a);if(kind!=='radical')M.parse(b)}
  let v=kind==='systemEq'?a+'\n'+b:kind==='radical'?'sqrt('+a+')':kind==='power'?'('+a+')^('+b+')':'(('+a+')/('+b+'))';
  if(old.length+v.length+start-end>360)M.fail('Максимум 360 знаков.');
  expr.value=old.slice(0,start)+v+old.slice(end);expr.setSelectionRange(start+v.length,start+v.length);
  show('parts',false);expr.oninput();expr.focus()
 }catch(e){$('partHint').textContent=e.message}
});
function editor(){
 show('parts',false);
 let preview=typeset(expr.value),holder=clear('typeset');show('typeset',!!preview);
 if(preview)holder.appendChild(preview.firstChild);
 expr.style.height='auto';expr.style.height=Math.min(230,Math.max(65,expr.scrollHeight+2))+'px'
}
function unit(){
 show('unit',page==='desk');
 $('unit').textContent=deg?'DEG':'RAD';$('unit').disabled=!['calc','graph'].includes(op)&&page==='desk';
 if($('unit').disabled)$('unit').textContent='RAD'
}
function mode(k){
 reset();op=k;$('mode').textContent=modes[k];unit();
 show('limits',['area','limit','tangent'].includes(k));show('upperBox',k==='area');
 $('limitLabel').textContent=k==='area'?'От':'Точка x';
 $('solve').textContent=(k==='graph'?'Построить':'Решить')+'   →'
}
click('mode',()=>choose('Способ решения',modeGroups,op,mode));
click('unit',()=>{deg=!deg;storage.put('deg',deg);unit();if(page==='desk'){reset();status(deg?'Углы в градусах.':'Углы в радианах.',true)}});
click('clear',()=>{expr.value='';editor();reset();show('examples');expr.focus()});
expr.oninput=()=>{reset();editor();show('examples',!expr.value.trim())};
expr.onkeydown=e=>{if(e.key==='Enter'&&e.ctrlKey)run()};
function insert(key){
 let a=expr.selectionStart,b=expr.selectionEnd,s=expr.value;
 if(key==='←'||key==='→'){let i=key==='←'?Math.max(a-1,0):Math.min(b+1,s.length);expr.setSelectionRange(i,i);return}
 if(key==='⌫'){if(a===b)a=Math.max(0,a-1);key=''}
 if(key==='↵')key='\n';
 let fx=['sin','cos','tan','asin','acos','ln','log','√','abs','exp'].includes(key);
 let v=fx?key+'('+s.slice(a,b)+')':key;
 if(s.length+v.length-b+a>360)return;
 expr.value=s.slice(0,a)+v+s.slice(b);
 let i=a+v.length-(fx&&a===b?1:0);expr.setSelectionRange(i,i);expr.oninput();
}
function keypad(id,labels){
 labels.forEach(k=>{
  let b=button(k,()=>insert(k),k.length>1?'func':/\d/.test(k)?'':'op');
  b.onmousedown=e=>e.preventDefault();$(id).appendChild(b)
 })
}
keypad('symbols',['x','²','√','(',')','=','π','%','≤','≥','y','↵']);
keypad('pad',['sin','cos','tan','ln','log','asin','acos','abs','exp','!','7','8','9','÷','⌫','4','5','6','×','^','1','2','3','−','←','0',',','=','+','→','x','y','i','π','↵']);
click('keys',()=>{let on=$('pad').hidden;show('pad',on);$('keys').setAttribute('aria-expanded',String(on));expr.blur()});
function pinId(spec){return JSON.stringify(spec)}
function pinned(spec){return items.some(x=>x.id===pinId(spec)&&x.pin)}
function persist(){if(!storage.put('history',items))status('История доступна только до выхода из раздела.')}
function store(spec,ans,pin){
 if(pin===true&&!pinned(spec)&&items.filter(x=>x.pin).length>=100){modal('Сохранено 100 избранных решений').appendChild(el('p','Снимите звезду с другого решения.'));return}
 let id=pinId(spec),isPin=pin===undefined?pinned(spec):pin;
 items=items.filter(x=>x.id!==id);
 if(remember||isPin)items.unshift({id,spec,ans,date:Date.now(),pin:isPin});
 let regular=0;
 items=items.filter(x=>x.pin||++regular<=60);persist()
}
function mark(){let on=pinned(currentSpec);$('pin').textContent=on?'★':'☆';$('pin').setAttribute('aria-pressed',String(on))}
click('pin',()=>{if(!current)return;if(items.filter(x=>x.pin).length>=100&&!pinned(currentSpec))return status('Снимите звезду с одного из 100 избранных решений.');store(currentSpec,current.answer,!pinned(currentSpec));mark()});
function specText(s){
 if(s.topic)return M.topics[s.topic].title+' · '+s.fields.join(' ; ');
 const extra=s.op==='area'?' · от '+s.a+' до '+s.b:['limit','tangent'].includes(s.op)?' · x → '+s.a:'';
 const unit=['calc','graph'].includes(s.op)&&/(?:sin|cos|tan|cot|tg)\s*\(/i.test(s.src)?s.deg?' · DEG':' · RAD':'';
 return (s.op==='calc'?'':modes[s.op]+' · ')+s.src+extra+unit
}
function share(){
 if(!current)return;
 const text=[specText(currentSpec),current.answer,...steps().map((p,i)=>(i+1)+'. '+p.join('\n'))].join('\n\n');
 if(native){location.href='atlasmath://share?text='+encodeURIComponent(text.slice(0,4500));return}
 if(navigator.share)navigator.share({text}).catch(()=>{});
 else if(navigator.clipboard)navigator.clipboard.writeText(text).then(()=>status('Решение скопировано',true),()=>modal('Скопируйте решение').innerText=text);
 else modal('Скопируйте решение').innerText=text
}
click('shareBtn',share);
function steps(){return method===0?current.steps:current.methods[method-1].steps}
const explanations=[
 [/знаменател|делим обе части на нод/i,'Чтобы сложить дроби, нужны части одинакового размера. Умножение числителя и знаменателя на одно и то же ненулевое число не меняет дробь.'],
 [/дискриминант/i,'Знак D определяет число действительных корней. Положительный даёт два, ноль — один повторяющийся, отрицательный — ни одного.'],
 [/переносим/i,'Можно прибавить одно и то же число к обеим частям равенства. Поэтому при переносе слагаемое меняет знак.'],
 [/подстановк/i,'Подставляем каждый корень в исходное условие. Если стороны не совпадают, кандидат не подходит. Малые погрешности могут возникать при округлении.'],
 [/матриц|исключаем/i,'Сложение строк с коэффициентом соответствует сложению уравнений. Исключаем переменные по одной, сохраняя решения системы.'],
 [/пифагора/i,'Квадрат на гипотенузе равновелик двум квадратам на катетах вместе. Свойство применимо только к прямоугольным треугольникам.'],
 [/процент|скидк/i,'Один процент — это одна сотая исходной величины. Скидка — часть цены, которую покупатель не платит.'],
 [/производн|дифференцируем/i,'Производная задаёт локальную скорость изменения функции. В точке графика она равна наклону касательной, если существует.'],
 [/первообразн|констант/i,'Производная функции F должна совпадать с подынтегральной функцией. Добавление константы эту производную не меняет.'],
 [/знак неравенства|направление обоих/i,'Умножение на отрицательное число разворачивает числовую ось. После этого большее число становится меньшим.'],
 [/множитель|скобк/i,'Если произведение равно нулю, хотя бы один из множителей равен нулю. Раскрытие скобок позволяет проверить разложение.']
];
function explainStep(row,title){
 const pair=explanations.find(item=>item[0].test(title));
 if(!pair)return;
 const info=el('details'),summary=el('summary','Почему так?');
 info.appendChild(summary);info.appendChild(el('p',pair[1]));row.appendChild(info)
}

function paintSteps(){
 let arr=steps(),box=clear('steps');
 arr.forEach(([title,body],i)=>{
  if(step!==-1&&step!==i)return;
  let row=el('div',null,'step'),desc=el('div');row.appendChild(el('b',i+1));
  desc.appendChild(el('span',title));desc.appendChild(el('strong',pretty(body)));let formula=typeset(body);if(formula)desc.appendChild(formula);explainStep(desc,title);row.appendChild(desc);box.appendChild(row)
 });
 show('player',step!==-1);$('prev').disabled=step===0;$('next').textContent=step===arr.length-1?'Готово':'Дальше';
 $('play').textContent=step===-1?'▷ Разбор':(step+1)+' из '+arr.length;
}
click('play',()=>{step=step===-1?0:-1;paintSteps();$('steps').scrollIntoView({block:'nearest'})});
click('prev',()=>{step=Math.max(0,step-1);paintSteps()});
click('next',()=>{step=step===steps().length-1?-1:step+1;paintSteps()});
click('all',()=>{step=-1;paintSteps()});
function pretty(string){
 return string.replace(/\*/g,'·').replace(/\^2(?![\d.]|,\d)/g,'²').replace(/\^3(?![\d.]|,\d)/g,'³').replace(/sqrt\(/g,'√(')
}
function showResult(r,s,log){
 cancel();status('');current=r;currentSpec=s;method=0;step=-1;
 show('examples',false);show('output');show('plot',!!r.graph);
 if(log&&(remember||pinned(s)))store(s,r.answer);
 mark();$('type').textContent=r.title;$('answer').textContent=pretty(r.answer);
 let methods=clear('methods');show('methods',!!(r.methods&&r.methods.length));
 if(r.methods)[r.method,...r.methods.map(x=>x.name)].forEach((label,i)=>{
  let b=button(label,()=>{method=i;step=-1;Array.from(methods.children).forEach((v,j)=>v.setAttribute('aria-pressed',String(i===j)));paintSteps()});
  b.setAttribute('aria-pressed',String(i===0));methods.appendChild(b)
 });
 paintSteps();
 if(r.graph)plot(r.graph,s.op==='calc'||s.op==='graph'?s.deg:false);
 if(log){show('pad',false);$('keys').setAttribute('aria-expanded','false');$('output').scrollIntoView({block:'start'})}
}
function run(log=true){
 let s={src:expr.value.trim(),op,deg,a:['limit','area','tangent'].includes(op)?$('lower').value:'0',b:op==='area'?$('upper').value:'2'};reset();
 try{
  if(!s.src)M.fail('Сначала введите пример.');
  if(op==='calc'){
   let r=M.wordProblem(s.src)||M.compute(s.src,deg);
   showResult(r,s,log);return
  }
  if(op==='graph'){
   let v=M.normalize(s.src).replace(/^y=/,''),tree=M.parse(v);
   if(['i','y','z'].some(n=>M.has(tree,n)))M.fail('График строится по одной переменной x.');
   M.validateGraph(tree,deg);
   showResult(M.result('График функции','y = '+M.print(tree),[['Масштаб','Нажмите + или −. Для сдвига проведите по графику.'],['Координаты','Коснитесь графика или введите x.']],{graph:v}),s,log);return
  }
  $('solve').disabled=true;status('Вычисляю на устройстве…',true);
  let raw=$('cas').textContent;
  if(raw.length>100&&!window.symbolWorkerURL)window.symbolWorkerURL=URL.createObjectURL(new Blob([raw],{type:'text/javascript'}));
  worker=new Worker(window.symbolWorkerURL||'symbolic.js');
  let task=worker;
  function stop(msg){if(worker!==task)return;cancel();status(msg)}
  worker.onerror=()=>stop('Модуль алгебры не запустился. Проверьте версию Android System WebView.');
  worker.onmessage=e=>{
   if(worker!==task)return;
   if(e.data.error)return stop(e.data.error);
   try{showResult(e.data,s,log)}catch(err){cancel();status(err.message)}
  };
  worker.postMessage(s);timer=setTimeout(()=>stop('Расчёт занял больше 6 секунд. Упростите выражение.'),6000)
 }catch(e){cancel();status(e.message);show('examples')}
}
click('solve',()=>{expr.blur();closeImage();run()});
$('lower').oninput=$('upper').oninput=()=>reset();
function load(s,log=false){
 closeImage();
 if(s.topic){go('library');topic(s.topic,s.fields);calculate(log);return}
 go('desk');deg=s.deg!==false;mode(s.op||'calc');expr.value=s.src;editor();
 $('lower').value=s.a||'0';$('upper').value=s.b||'2';run(log)
}
const examples=[
 ['Квадратное уравнение','x² − 3x − 4 = 0'],['Система','2x+y=7\nx-y=2'],['Неравенство','x² − 9 ≤ 0'],
 ['Смешанные дроби','1 1/3 + 2/5'],['Тригонометрия','sin(30)+cos(60)'],['График','sin(x)','graph',false],
 ['Производная','x^3 + sin(x)','diff'],['Интеграл','x²','area'],['Предел','sin(x)/x','limit'],['Проценты','15% от 2400']
];
function sampleButtons(box,list){
 list.forEach(([name,src,op,deg])=>{
  let b=button('',()=>{close();load({src,op,deg});$('output').scrollIntoView({block:'nearest'})});
  b.appendChild(el('span',name));b.appendChild(el('span',src.replace('\n',' ; ')));box.appendChild(b)
 })
}
$('examples').appendChild(el('h2','Попробуйте пример'));sampleButtons($('examples'),examples);
click('help',()=>{
 let box=modal('Как пользоваться');
 for(let [a,b] of [
 ['Ввод','Коэффициент можно писать слитно с x. Степень вводится через ^, дробь — через /. Система из двух или трёх линейных уравнений вводится с новой строки.'],
 ['Единицы углов','DEG — градусы, RAD — радианы. Символьный разбор работает в радианах. В калькуляторе log — десятичный логарифм, ln — натуральный. Знак % делит число на 100.'],
 ['Фото и почерк','Одна горизонтальная строка с раздельными цифрами и знаками + − x / = ( ) y. Умножение пишите через скобки. Проверьте результат распознавания. Текст и рисунки по фото не читаются.'],
 ['Текстовые задачи','Поддержаны шаблоны «15% от 200», «цена 800 скидка 10%» и «60 км/ч за 2 часа». Другие величины подставьте в разделе «Темы».'],
 ['Вычисления','Дробные результаты округляются до 12 значащих цифр. Очень большие числа вычисляются приближённо. График строится по отдельным точкам. Для сложных выражений проверьте область определения, разрывы и найденные корни.'],
 ['Конфиденциальность','Распознавание и вычисления выполняются локально. В истории хранятся формулы и ответы. Внешняя камера может иметь свои настройки хранения.'],
 ['Компоненты','Nerdamer 1.1.13 · Martin Donk, MIT. Для обучения модели цифр использован набор UCI Optical Recognition of Handwritten Digits, E. Alpaydin и C. Kaynak, CC BY 4.0.']
 ]){box.appendChild(el('h3',a));box.appendChild(el('p',b))}
 box.appendChild(button('Показать примеры',()=>{close();go('desk');show('examples');$('examples').scrollIntoView()} ,'primary wide'))
});

let graph=null,drag=null,raf=0;
const cv=$('graph');
function plot(src,degrees){
 const tree=M.parse(src);
 $('point').value='1';
 graph={tree,base:tree,src,a:1,c:0,degrees,span:degrees&&['sin','cos','tan','cot'].some(o=>M.has(tree,o))?400:14,x:0,y:0,trace:null,ratio:1};
 if(graph.span===400)graph.ratio=65;
 try{
  let p=M.reduce(M.poly(tree,degrees));
  if(p.length===3){
   let x=-p[1]/(2*p[2]),y=M.val(tree,{x},degrees);
   if(Math.abs(x)<10000&&Math.abs(y)<1e6){
    graph.x=x;graph.y=y/2;
    graph.span=Math.max(8,Math.min(10000,3.6*Math.sqrt(Math.abs(y/p[2]))));
    graph.ratio=Math.min(1.5,graph.span*.36/(Math.abs(y)+1))
   }
  }
 }catch(e){}
 
 show('parameters',currentSpec.op==='graph');
 syncParams();
 $('coords').textContent='Коснитесь графика, чтобы увидеть координаты.';
 drawGraph()
}
function syncParams(){
 let g=graph;
 $('scale').value=g.a;$('offset').value=g.c;
 $('scaleOut').textContent='a = '+M.fmt(g.a);$('offsetOut').textContent='c = '+M.fmt(g.c);
 $('function').textContent=(currentSpec.op==='diff'?'Исходная функция · ':'')+($('parameters').hidden?'y':'f(x)')+' = '+pretty(g.src);
 let msg='Для точного значения введите x.';
 try{
  let p=M.reduce(M.poly(g.tree,g.degrees)),a=p[2],b=p[1],c=p[0];
  if(p.length===3&&a){
   let d=b*b-4*a*c;
   if(!Number.isFinite(d))throw Error();
   if(d<0)msg='Нет действительных корней';
   else if(d===0)msg='Один корень · x = '+M.fmt(-b/(2*a));
   else{
    let q=-.5*(b+(b<0?-1:1)*Math.sqrt(d));
    msg='Два корня · '+[q/a,c/q].sort((u,v)=>u-v).map(x=>M.fmt(x)).join(' и ')
   }
  }else if(p.length===2&&b)msg='Один корень · x = '+M.fmt(-c/b);
  else if(p.length===1)msg=c===0?'Любое действительное x':'Нет корней'
 }catch(e){}
 $('roots').textContent=msg
}
function adjust(){
 if(!graph||$('parameters').hidden)return;
 const a=Number($('scale').value),c=Number($('offset').value);
 graph.a=a;graph.c=c;
 graph.tree={op:'+',a:{op:'*',a:{op:'n',n:a},b:graph.base},b:{op:'n',n:c}};
 syncParams();refresh()
}
$('scale').oninput=adjust;$('offset').oninput=adjust;
click('defaultParams',()=>{$('scale').value=1;$('offset').value=0;adjust()});
function drawGraph(){
 if(!graph||$('plot').hidden)return;
 const W=Math.max(120,cv.clientWidth),H=Math.max(100,cv.clientHeight),d=Math.min(2,devicePixelRatio||1);
 cv.width=W*d;cv.height=H*d;let c=cv.getContext('2d');c.scale(d,d);
 const style=getComputedStyle(root),color=s=>style.getPropertyValue('--'+s).trim(),sx=W/graph.span,sy=sx*graph.ratio;
 const X=x=>W/2+(x-graph.x)*sx,Y=y=>H/2-(y-graph.y)*sy;
 const line=(x,y,u,v,col,width)=>{c.beginPath();c.strokeStyle=col;c.lineWidth=width;c.moveTo(x,y);c.lineTo(u,v);c.stroke()};
 function axis(horizontal){
  const a=horizontal?graph.x:graph.y,w=horizontal?W:H,scale=horizontal?sx:sy;
  let n=Math.pow(10,Math.floor(Math.log10(50/scale)));
  n*=[1,2,5,10].find(k=>n*k*scale>=46)||10;
  c.font='11px sans-serif';c.fillStyle=color('mid');
  const start=Math.ceil((a-w/2/scale)/n);
  for(let i=0;i<40;i++){
   let v=(start+i)*n;if(v>a+w/2/scale)break;
   const pos=horizontal?X(v):Y(v),ink=color(v===0?'mid':'grid');
   if(horizontal){
    line(pos,0,pos,H,ink,1);c.fillText(M.fmt(v),pos+3,Math.min(H-5,Math.max(14,Y(0)+14)));
   }else{
    line(0,pos,W,pos,ink,1);
    if(v)c.fillText(M.fmt(v),Math.min(W-38,Math.max(4,X(0)+5)),pos-4)
   }
  }
 }
 axis(true);axis(false);
 let last=null;c.strokeStyle=color('teal');c.lineWidth=2.4;c.beginPath();
 for(let i=0;i<=W;i++){
  try{
   let y=Y(M.val(graph.tree,{x:graph.x+(i-W/2)/sx},graph.degrees));
   if(Math.abs(y)>3*H){last=null;continue}
   if(last===null||Math.abs(y-last)>H*.85)c.moveTo(i,y);else c.lineTo(i,y);
   last=y
  }catch(e){last=null}
 }
 c.stroke();
 try{
  let p=M.reduce(M.poly(graph.tree,graph.degrees));
  if(p.length===3){
    let [a,b,m]=p,D=b*b-4*m*a;
    if(D>=0)for(let r of [(-b-Math.sqrt(D))/(2*m),(-b+Math.sqrt(D))/(2*m)]){
     c.fillStyle=color('purple');c.beginPath();c.arc(X(r),Y(0),4.5,0,Math.PI*2);c.fill()
    }
  }
 }catch(e){}
 if(graph.trace!==null){
  let x=graph.trace;line(X(x),0,X(x),H,color('purple'),1);
  try{
   let y=M.val(graph.tree,{x},graph.degrees);
   $('coords').textContent='x = '+M.fmt(x)+'     y = '+M.fmt(y);
   c.fillStyle=color('purple');c.beginPath();c.arc(X(x),Y(y),5,0,2*Math.PI);c.fill()
  }catch(e){$('coords').textContent='При таком x функция не определена.'}
 }
}
function refresh(){cancelAnimationFrame(raf);raf=requestAnimationFrame(drawGraph)}
function zoom(k){if(!graph)return;graph.span=Math.max(.005,Math.min(10000,graph.span*k));refresh()}
click('plus',()=>zoom(.65));click('minus',()=>zoom(1/.65));
click('center',()=>{let r=currentSpec,{a,c}=graph;plot(current.graph,r.op==='calc'||r.op==='graph'?r.deg:false);$('scale').value=a;$('offset').value=c;adjust()});
click('evaluate',()=>{
 try{
  let x=M.val(M.parse($('point').value),{},graph.degrees);
  if(Math.abs(x)>1e7)M.fail('Укажите x до 10 миллионов по модулю.');
  if(Math.abs(graph.x-x)>graph.span*.49)graph.x=x;
  graph.trace=x;drawGraph()
 }catch(e){$('coords').textContent=e.message}
});
cv.onpointerdown=e=>{cv.setPointerCapture(e.pointerId);drag={x:e.clientX,y:e.clientY,cx:graph.x,cy:graph.y}};
cv.onpointermove=e=>{if(!drag)return;
 let k=graph.span/cv.clientWidth;
 graph.x=drag.cx-(e.clientX-drag.x)*k;graph.y=drag.cy+(e.clientY-drag.y)*k/graph.ratio;refresh()
};
cv.onpointerup=e=>{
 if(drag&&Math.hypot(e.clientX-drag.x,e.clientY-drag.y)<5){
  graph.trace=graph.x+(e.clientX-cv.getBoundingClientRect().left-cv.clientWidth/2)*graph.span/cv.clientWidth;
  $('point').value=M.fmt(graph.trace);drawGraph()
 }
 drag=null
};
cv.onpointercancel=()=>drag=null;
window.addEventListener('resize',()=>{if(page==='desk'){editor();refresh()}});
let topicId='right';
const illustrations={
 right:'<path d="M60 22V103H236Z M60 89H74V103"/><text x="40" y="65">a</text><text x="145" y="120">b</text><text x="151" y="52">c</text>',
 triangle:'<path d="M35 105L122 20L251 105Z"/><text x="60" y="55">a</text><text x="198" y="57">b</text><text x="135" y="122">c</text>',
 circle:'<circle cx="145" cy="64" r="50"/><path d="M145 14V64H195"/><text x="165" y="56">r</text>',
 rect:'<rect x="55" y="23" width="176" height="78"/><path stroke-dasharray="4" d="M55 23L231 101"/><text x="38" y="66">b</text><text x="143" y="118">a</text>',
 trap:'<path d="M30 105L95 24H191L255 105Z"/><path stroke-dasharray="4" d="M95 24V105"/><text x="100" y="68">h</text><text x="142" y="18">a</text><text x="142" y="122">b</text>'
};
function topic(id,values){
 reset();topicId=id;
 const t=M.topics[id];$('topic').textContent=t.title;
 clear('figure');
 if(illustrations[id])$('figure').innerHTML='<svg viewBox="0 0 286 126" aria-hidden="true">'+illustrations[id]+'</svg>';
 let box=clear('fields');
 t.fields.forEach((name,i)=>{
  let l=el('label',name),v=el('input');v.value=(values||t.values)[i];
  v.maxLength=144;v.autocomplete='off';v.oninput=reset;l.appendChild(v);box.appendChild(l)
 });
}
click('topic',()=>{
 let groups={};
 Object.keys(M.topics).forEach(id=>{
  let t=M.topics[id];if(!groups[t.group])groups[t.group]=[];
  groups[t.group].push([id,t.title,t.fields.join(' · ')])
 });
 choose('Выберите тему',Object.keys(groups).map(k=>[k,groups[k]]),topicId,id=>topic(id))
});
function calculate(log=true){
 let fields=Array.from($('fields').querySelectorAll('input')).map(n=>n.value);
 try{showResult(M.topic(topicId,fields),{topic:topicId,fields},log)}catch(e){reset();status(e.message)}
}
click('calculate',()=>calculate());
$('remember').checked=remember;
$('remember').onchange=()=>{remember=$('remember').checked;storage.put('remember',remember)};
click('wipe',()=>{
 let box=modal('Удалить историю?');
 box.appendChild(el('p','Удалятся записи на этом устройстве. Выберите, оставлять ли избранное.'));
 function erase(pins){items=pins?[]:items.filter(x=>x.pin);persist();close();historyList()}
 box.appendChild(button('Оставить избранное',()=>erase(false),'primary wide'));box.appendChild(button('Удалить все записи',()=>erase(true),'wide'))
});
function historyList(){
 const box=clear('past'),word=$('find').value.toLowerCase();
 items.forEach(rec=>{
  if(!rec||!rec.spec||favorites&&!rec.pin)return;
  const label=specText(rec.spec);
  if(!(label+' '+rec.ans).toLowerCase().includes(word))return;
  let item=el('div',null,'item');
  item.appendChild(button(label,()=>load(rec.spec),'history-open'));item.appendChild(el('p',rec.ans));
  let row=el('div',null,'bar');row.appendChild(el('p',new Date(rec.date).toLocaleString('ru')));
  let star=button(rec.pin?'★':'☆',()=>{store(rec.spec,rec.ans,!rec.pin);historyList()},'icon');star.setAttribute('aria-label','Избранное');row.appendChild(star);
  row.appendChild(button('Удалить',()=>{items=items.filter(v=>v.id!==rec.id);persist();historyList()},'minor'));
  item.appendChild(row);box.appendChild(item)
 });
 if(!box.children.length)box.appendChild(el('p',items.length?'Для этого фильтра решений нет.':'Здесь появятся ваши решения.'))
}
$('find').oninput=historyList;click('stars',()=>{favorites=!favorites;$('stars').classList.toggle('active',favorites);$('stars').textContent=favorites?'★':'☆';historyList()});
let level=0,card=null,correct=0,total=0;
const levels=[['Сложение','Два слагаемых'],['Дроби','Общий знаменатель'],['Линейные уравнения','Найти x'],['Проценты','Часть от целого'],['Степени','Квадрат числа']];
function rand(n){return 1+Math.floor(Math.random()*n)}
function challenge(){
 let a=rand(9)+1,b=rand(20),k=rand(8),p=rand(9)*10;
 card=[
  [a+' + '+b,a+b,'Прибавьте второе число к первому.'],
  ['1/'+a+' + 1/'+b,1/a+1/b,'Приведите обе дроби к знаменателю '+a*b+'.'],
  [a+'x + '+b+' = '+(a*k+b),k,'Сначала вычтите '+b+' из обеих частей.'],
  [p+'% от '+b*10,p*b/10,'Поделите процент на 100 и умножьте на исходное число.'],
  [b+'²',b*b,'Умножьте '+b+' на себя.']
 ][level];$('level').textContent=levels[level][0];$('question').textContent=card[0];$('prompt').textContent=level===2?'Введите значение x':'Введите число или дробь';
 $('guess').value='';$('feedback').className='';$('feedback').textContent='';$('check').disabled=false;score()
}
function score(){$('score').textContent='Верно с первой попытки · '+correct+' из '+total}
click('level',()=>choose('Практика',[['Сложность',levels.map((p,i)=>[i,...p])]],level,i=>{level=i;challenge()}));
click('check',()=>{
 try{
  if(!/^[+\-−]?(?:\d+(?:[.,]\d+)?|[.,]\d+|\d+\s*\/\s*\d+|\d+\s+\d+\/\d+)$/.test($('guess').value.trim()))M.fail('Введите число или дробь, например 3/4.');
  let n=M.val(M.parse($('guess').value)),ok=Math.abs(n-card[1])<1e-8;
  if(!card.attempted){card.attempted=true;total++;if(ok)correct++;score()}
  $('feedback').className=ok?'ok':'';$('feedback').textContent=ok?'Верно! Ответ — '+M.rational(card[1]):'Попробуйте ещё раз. '+card[2];$('check').disabled=ok;
 }catch(e){$('feedback').textContent=e.message}
});
click('another',challenge);click('explain',()=>{$('feedback').textContent=card[2]});
click('showAnswer',()=>{let src=card[0];if(!card.attempted){total++;card.attempted=true;score()}load({src});$('steps').scrollIntoView({block:'start'})});
sampleButtons($('lessons'),examples);


const paper=$('paper'),ink=paper.getContext('2d');
let source=null,selection=null,down=null,strokes=[],drawing=false;
function renderPaper(){
 ink.fillStyle='#fff';ink.fillRect(0,0,paper.width,paper.height);
 if(drawing){
  ink.lineCap='round';ink.lineJoin='round';ink.lineWidth=10;ink.strokeStyle='#151c26';
  strokes.forEach(line=>{
   ink.beginPath();ink.moveTo(line[0].x-.1,line[0].y);
   line.forEach(p=>ink.lineTo(p.x,p.y));ink.stroke()
  })
 }else if(source){
  ink.drawImage(source,0,0);
  if(selection){
   let {x,y,w,h}=selection;
   ink.fillStyle='rgba(15,24,42,.54)';ink.beginPath();ink.rect(0,0,paper.width,paper.height);ink.rect(x,y,w,h);ink.fill('evenodd');
   ink.strokeStyle='#04b990';ink.lineWidth=Math.max(2,paper.width/160);ink.strokeRect(x,y,w,h)
  }
 }
}
function where(e){
 const box=paper.getBoundingClientRect();
 return {x:Math.round(Math.min(1,Math.max(0,(e.clientX-box.left)/box.width))*paper.width),
  y:Math.round(Math.min(1,Math.max(0,(e.clientY-box.top)/box.height))*paper.height)}
}
paper.onpointerdown=e=>{
 if(!e.isPrimary)return;
 e.preventDefault();paper.setPointerCapture(e.pointerId);
 down=where(e);selection=null;
 if(drawing)strokes.push([down]);renderPaper()
};
paper.onpointermove=e=>{
 if(!down||!e.isPrimary)return;let p=where(e);
 if(drawing)strokes[strokes.length-1].push(p);
 else selection={x:Math.min(down.x,p.x),y:Math.min(down.y,p.y),w:Math.abs(p.x-down.x),h:Math.abs(p.y-down.y)};
 renderPaper()
};
paper.onpointerup=paper.onpointercancel=()=>down=null;
function capture(src){
 reset();source=src;strokes=[];selection=null;drawing=!src;show('examples',false);show('capture');show('rotate',!drawing);
 show('pad',false);$('keys').setAttribute('aria-expanded','false');
 $('captureTitle').textContent=drawing?'Напишите пример':'Выделите пример';
 $('hint').textContent=drawing?'Пишите в одну строку. Оставляйте промежутки между цифрами и знаками.':'Обведите одну строку пальцем. Без выделения используется всё фото.';
 $('undo').textContent=drawing?'Отменить штрих':'Всё фото';
 paper.width=src?src.width:900;paper.height=src?src.height:330;
 paper.style.maxWidth=Math.round(window.innerHeight*.49*paper.width/paper.height)+'px';
 paper.style.maxHeight='none';paper.style.margin='12px auto';
 renderPaper();$('capture').scrollIntoView({block:'nearest'})
}
function closeImage(){
 source=null;selection=null;strokes=[];down=null;paper.width=1;paper.height=1;show('capture',false)
}
function receivePhoto(url){
 let image=new Image();
 image.onload=()=>{
  let s=document.createElement('canvas'),k=Math.min(1,1800/Math.max(image.width,image.height));
  s.width=Math.max(1,Math.round(image.width*k));s.height=Math.max(1,Math.round(image.height*k));
  let ctx=s.getContext('2d');ctx.fillStyle='white';ctx.fillRect(0,0,s.width,s.height);ctx.drawImage(image,0,0,s.width,s.height);
  if(url.startsWith('blob:'))URL.revokeObjectURL(url);go('desk');capture(s)
 };
 image.onerror=()=>{if(url.startsWith('blob:'))URL.revokeObjectURL(url);status('Не удалось показать фото. Выберите другой файл.')};
 image.src=url
}
window.receivePhoto=receivePhoto;
click('rotate',()=>{
 let s=document.createElement('canvas');s.width=source.height;s.height=source.width;
 let ctx=s.getContext('2d');ctx.translate(s.width,0);ctx.rotate(Math.PI/2);ctx.drawImage(source,0,0);capture(s)
});
click('undo',()=>{if(drawing)strokes.pop();selection=null;renderPaper()});
click('closeCapture',()=>{closeImage();status('')});
click('read',()=>{
 try{
  let b=selection||{x:0,y:0,w:paper.width,h:paper.height};
  if(!b.w||!b.h)M.fail('Выделите одну строку целиком.');
  let pixels=(drawing?ink:source.getContext('2d')).getImageData(b.x,b.y,b.w,b.h);
  let r=window.readEquation(pixels.data,b.w,b.h,drawing);
  mode('calc');expr.value=r.text;editor();expr.setSelectionRange(r.text.length,r.text.length);
  status('Черновик из '+r.boxes.length+' знаков. '+(r.weak?'Есть сомнения в '+r.weak+' знаках. ':'')+'Проверьте формулу и нажмите «Решить».');
  window.scrollTo(0,0)
 }catch(e){status(e.message)}
});
function pick(cam){
 if(native){location.href=cam?'atlasmath://camera':'atlasmath://photo';return}
 let p=$('picker');p.value='';if(cam)p.setAttribute('capture','environment');else p.removeAttribute('capture');p.click()
}
click('photo',()=>pick(false));click('camera',()=>pick(true));click('draw',()=>capture(null));
$('picker').onchange=e=>{
 let file=e.target.files[0];if(!file)return;
 if(!/^image\/(png|jpeg|webp|bmp|gif)$/.test(file.type)||file.size>20*1024*1024)return status('Откройте растровое изображение до 20 МиБ.');
 receivePhoto(URL.createObjectURL(file))
};
window.addEventListener('pagehide',cancel);
const slides=[
 {name:'Почему нужен общий знаменатель',example:'1/2 + 1/4',captions:[
  'Половина полоски закрашена. Это одна часть из двух.',
  'Разобьём целое на четыре равные части. Половина занимает две четверти.',
  'Добавим ещё одну четверть. Теперь закрашены три из четырёх частей.'
 ],draw(c,f,k){
  const u=f===0?2:4;
  c.fillStyle='#dcf1ea';c.fillRect(20,40,260,56);
  c.fillStyle='#00806e';c.fillRect(20,40,130,56);
  if(f===2){c.fillStyle='#7757c3';c.fillRect(150,40,65*k,56)}
  c.strokeStyle='#fff';c.lineWidth=3;
  for(let j=1;j<u;j++){let x=20+260*j/u;c.beginPath();c.moveTo(x,40);c.lineTo(x,40+56*(j%2&&f===1?k:1));c.stroke()}
  return ['1 / 2','1 / 2 = 2 / 4','2 / 4 + 1 / 4 = 3 / 4'][f]
 }},
 {name:'Что означают корни параболы',example:'x² − 3x − 4 = 0',captions:[
  'Построим график функции. Корни уравнения лежат там, где значение y равно нулю.',
  'Проверим первую точку. При x = −1 получаем 1 + 3 − 4 = 0.',
  'Вторая точка даёт 16 − 12 − 4 = 0. Два пересечения означают два разных корня.'
 ],draw(c,f,k){
  const X=x=>110+x*28,Y=y=>56-y*9;
  c.strokeStyle='#95a5c0';c.lineWidth=1;c.beginPath();c.moveTo(10,56);c.lineTo(290,56);c.moveTo(110,8);c.lineTo(110,135);c.stroke();
  c.strokeStyle='#007267';c.lineWidth=3;c.beginPath();
  for(let i=0;i<=160*(f===0?k:1);i++){let x=i/160*6.5-1.75;c.lineTo(X(x),Y(x*x-3*x-4))}c.stroke();
  for(let i=0;i<f;i++){const x=[-1,4][i];c.beginPath();c.fillStyle='#7454ba';c.arc(X(x),56,6*(i===f-1?k:1),0,Math.PI*2);c.fill();c.fillText(String(x),X(x)+(i?14:-16),42)}
  return ['y = x² − 3x − 4','x₁ = −1','x₁ = −1     x₂ = 4'][f]
 }},
 {name:'Как найти гипотенузу',example:'√(3²+4²)',captions:[
  'Катеты длиной 3 и 4 образуют прямой угол. Нужна длина наклонной стороны.',
  'Сложим квадраты катетов. Получим площадь квадрата со стороной, равной гипотенузе.',
  'Длина положительна, поэтому выбираем квадратный корень из 25.'
 ],draw(c,f,k){
  c.strokeStyle='#007267';c.beginPath();c.moveTo(85,15);c.lineTo(85,111);c.lineTo(213,111);c.lineWidth=3;c.stroke();
  c.fillStyle='#007267';c.fillText('3',68,66);c.fillText('4',150,133);
  c.strokeStyle='#7854bc';c.beginPath();c.moveTo(85,15);c.lineTo(85+128*(f?1:k),15+96*(f?1:k));c.stroke();
  c.fillStyle='#7854bc';c.fillText(['c','c² = 25','5'][f],175,51);
  return ['c² = a² + b²','3² + 4² = 9 + 16','c = √25 = 5'][f]
 }}
];
let session=null;
function tutorial(data){
 const box=modal(data.name),canvas=el('canvas'),c=canvas.getContext('2d'),caption=el('p'),bar=el('div',null,'bar');
 session={};
 const currentSession=session;
 canvas.width=600;canvas.height=360;canvas.style.background='#eff6fd';
 c.scale(2,2);c.textAlign='center';c.font='bold 16px sans-serif';
 const range=el('input');range.type='range';range.min=0;range.max=9000;range.step=10;range.value=0;
 range.setAttribute('aria-label','Позиция в уроке');
 let running=false,start=0;
 const play=button('Смотреть',()=>running?pause():resume(),'primary');
 function paint(){
  const value=Number(range.value),f=Math.min(2,Math.floor(value/3000)),k=Math.min(1,(value-3000*f)/1200);
  c.clearRect(0,0,300,180);let label=data.draw(c,f,k);
  c.fillStyle='#18293d';c.fillText(label,150,166);caption.textContent=(f+1)+'/3 · '+data.captions[f]
 }
 function pause(){running=false;cancelAnimationFrame(currentSession.frame);play.textContent=+range.value===9000?'Повторить':'Смотреть'}
 function tick(now){
  if(!running||session!==currentSession)return;
  range.value=String(Math.min(9000,now-start));paint();
  if(+range.value>=9000)pause();else currentSession.frame=requestAnimationFrame(tick)
 }
 function resume(){
  if(+range.value===9000)range.value='0';
  running=true;start=performance.now()-Number(range.value);play.textContent='Пауза';currentSession.frame=requestAnimationFrame(tick)
 }
 range.oninput=()=>{pause();paint()};
 box.appendChild(canvas);box.appendChild(caption);box.appendChild(range);
 bar.appendChild(play);bar.appendChild(button('Открыть пример',()=>{close();load({src:data.example})}));
 box.appendChild(bar);paint()
}
slides.forEach(data=>$('animations').appendChild(button('▷   '+data.name,()=>tutorial(data),'wide')));

challenge();topic('right');mode('calc');editor();run(false)
})();
