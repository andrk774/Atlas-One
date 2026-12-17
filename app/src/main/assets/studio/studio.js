'use strict';
const $=id=>document.getElementById(id), A=window.Atlas;
const web={'index.html':'<!doctype html>\n<html lang="ru">\n<head>\n  <meta charset="utf-8">\n  <link rel="stylesheet" href="style.css">\n</head>\n<body>\n  <small>АТЛАС  /  01</small>\n  <h1>Привет, мир!</h1>\n  <button>Нажми меня</button>\n  <script src="app.js"></script>\n</body>\n</html>',
'style.css':'body { background:#101923; color:white; font:20px sans-serif; padding:12vh 8vw }\nsmall { color:#7adfcc }\nbutton { padding:14px; border-radius:18px; border:0; background:#7adfcc }',
'app.js':"document.querySelector('button').onclick = function () {\n  document.querySelector('h1').textContent = 'Всё работает!';\n  console.log('Готово');\n};"};
const android={
'settings.gradle':"pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }\ndependencyResolutionManagement { repositories { google(); mavenCentral() } }\nrootProject.name='Demo'\ninclude ':app'\n",
'app/build.gradle':"plugins { id 'com.android.application' version '8.7.3' }\nandroid {\n  namespace 'example.demo'\n  compileSdk 35\n  defaultConfig {\n    applicationId 'example.demo'\n    minSdk 26\n    targetSdk 35\n    versionCode 1\n    versionName '1.0'\n  }\n}\n",
'app/src/main/AndroidManifest.xml':'<manifest xmlns:android="http://schemas.android.com/apk/res/android">\n  <application android:label="Demo">\n    <activity android:name=".Main" android:exported="true">\n      <intent-filter>\n        <action android:name="android.intent.action.MAIN"/>\n        <category android:name="android.intent.category.LAUNCHER"/>\n      </intent-filter>\n    </activity>\n  </application>\n</manifest>',
'app/src/main/java/example/demo/Main.java':'package example.demo;\n\npublic class Main extends android.app.Activity {\n  public void onCreate(android.os.Bundle state){\n    super.onCreate(state);\n    android.widget.TextView text=new android.widget.TextView(this);\n    text.setText("Привет из Атласа");\n    text.setGravity(17);\n    setContentView(text);\n  }\n}\n'};
const modes={ts:"text/typescript",ino:"text/x-c++src",js:'javascript',json:'application/json',html:'htmlmixed',css:'css',xml:'xml',py:'python',java:'text/x-java',kt:'text/x-kotlin',c:'text/x-csrc',cpp:'text/x-c++src',h:'text/x-csrc',cs:'text/x-csharp',php:'application/x-httpd-php',rb:'ruby',go:'go',rs:'rust',sql:'text/x-sql',sh:'shell',gradle:'groovy'};
const judge={py:71,java:62,cpp:54,c:50,cs:51,go:60,kt:78,rs:73,rb:72,php:68,js:63};
const words='function const let return if else for while break case switch import from class public static void private int double boolean String new null true false async await try catch throw def print range len console.log document.querySelector System.out.println println fun package'.split(' ');
function project(name,files){return {id:String(Date.now()),name,files:Object.assign({},files),file:Object.keys(files)[0]}}
let db={items:[project('Первый сайт',web)],index:0,theme:0,wrap:true},locked=false,scheduled,dirty=false;
// Lazy properties keep unopened files out of the WebView heap. Only dirty files cross the bridge.
const indexed=typeof A.beginText==='function', refs=new WeakMap();
function readTextRef(id){
 if(!A.openText(id))throw Error('Не удалось открыть текст');
 const chunks=[];
 for(;;){
  const part=A.readTextPart();
  if(typeof part!=='string')throw Error('Ошибка чтения');
  if(!part)return chunks.join('');
  chunks.push(part)
 }
}
function writeTextRef(text){
 if(typeof text!=='string'||!A.beginText())throw Error('Ошибка записи');
 for(let i=0;i<text.length;){
  let end=Math.min(i+32768,text.length);
  if(end<text.length&&text.charCodeAt(end-1)>=0xd800&&text.charCodeAt(end-1)<=0xdbff)end--;
  if(!A.writeTextPart(text.slice(i,end)))throw Error('Ошибка записи');
  i=end
 }
 const id=A.endText();
 if(!id)throw Error('Ошибка записи');
 return id
}
function bindRef(files,name,id){
 if(!refs.has(files))refs.set(files,new Map());
 const keys=refs.get(files);keys.set(name,id);
 Object.defineProperty(files,name,{configurable:true,enumerable:true,
  get(){return readTextRef(id)},
  set(value){keys.delete(name);Object.defineProperty(files,name,{value,writable:true,enumerable:true,configurable:true})}
 })
}
function persist(){
 if(!indexed)return A.save(JSON.stringify(db));
 const staged=[];
 const items=db.items.map(p=>{
  const files=Object.create(null),keys=refs.get(p.files);
  for(const name of Object.keys(p.files)){
   let id=keys&&keys.get(name);
   if(!id){id=writeTextRef(p.files[name]);staged.push([p.files,name,id])}
   files[name]=id
  }
  return Object.assign({},p,{files})
 });
 if(!A.save(JSON.stringify(Object.assign({},db,{items,format:2}))))return false;
 staged.forEach(t=>bindRef(...t));return true
}
try{
 const raw=A.load();
 if(raw){
  const parsed=JSON.parse(raw);
  if(!parsed.items||!parsed.items[parsed.index])throw Error('Нет проекта');
  if(parsed.format===2){
   if(!indexed)throw Error('Нужна новая версия приложения');
   for(const p of parsed.items)for(const name of Object.keys(p.files))bindRef(p.files,name,p.files[name]);
  }else if(parsed.format!==undefined)throw Error('Неизвестный формат');
  db=parsed
 }
}catch(e){locked=true}
const current=()=>db.items[db.index],filename=()=>current().file,ext=()=>filename().split('.').pop().toLowerCase(),base=n=>n.split('/').pop();
const docs=new Map();
const cm=CodeMirror($('code'),{lineNumbers:true,lineWrapping:db.wrap,autoCloseBrackets:true,matchBrackets:true,indentUnit:2,tabSize:2,readOnly:locked,extraKeys:{'Ctrl-S':()=>save(),'Ctrl-F':()=>search(),'Ctrl-Space':()=>hint(),'Ctrl-Enter':()=>run(),'Ctrl-P':()=>files(),Tab:c=>c.replaceSelection('  ')}});
function save(){
 clearTimeout(scheduled);
 if(locked)return false;
 if(!dirty)return true;
 try{if(persist()){dirty=false;$('status').textContent='Сохранено';return true}}catch(e){}
 $('status').textContent='Не сохранено';output('Не удалось записать проект. Проверьте свободное место и другие открытые окна. Экспортируйте копию.','Ошибка');return false
}
function changed(){dirty=true;$('status').textContent='Черновик';clearTimeout(scheduled);scheduled=setTimeout(save,650)}
function paint(){
 let light=db.theme===1||(db.theme===2&&new Date().getHours()>=7&&new Date().getHours()<19);
 document.body.classList.toggle('light',light);cm.setOption('theme',light?'default':'material-ocean')
}
function output(text,title){$('panel').hidden=false;$('caption').textContent=title||'Вывод';$('output').textContent=text;cm.refresh()}
function add(tag,text,parent){
 let n=document.createElement(tag);n.textContent=text; (parent||$('options')).appendChild(n);return n
}
function dismiss(){$('veil').hidden=true;$('options').textContent=''}
function menu(title){dismiss();$('title').textContent=title;$('veil').hidden=false}
function button(name,action,parent,active){
 const n=add('button',name,parent);n.onclick=()=>{dismiss();action()};if(active)n.className=parent?'active':'primary';return n
}
function control(label,kind){
 const row=add('label','');row.className='atlasField';
 add('span',label,row);const control=add(kind,'',row);control.setAttribute('aria-label',label);return control
}
function field(label,value,area){
 const n=control(label,area?'textarea':'input');n.placeholder='Введите';n.value=value||'';return n
}
function select(list,i,title){
 const n=control(title||'Тип проекта','select');list.forEach(v=>add('option',v,n));n.selectedIndex=i||0;return n
}
function ask(title,label,value,fn){
 menu(title);const f=field(label,value);button('Продолжить',()=>fn(f.value.trim()),null,true);f.focus()
}
function openFile(name){
 const p=current();if(p.file!==name)changed();p.file=name;
 const key=p.id+'/'+name;
 if(!docs.has(key)){
  try{docs.set(key,new CodeMirror.Doc(p.files[name],modes[ext()]||'text/plain'))}
  catch(e){locked=true;cm.setOption('readOnly',true);return output('Не удалось прочитать файл. Автосохранение выключено.','Ошибка')}
 }
 const selected=docs.get(key);docs.delete(key);docs.set(key,selected);
 while(docs.size>6)docs.delete(docs.keys().next().value);
 if(cm.getDoc()!==docs.get(key))cm.swapDoc(docs.get(key));
 $('project').textContent=p.name;$('tabs').textContent='';$('tree').textContent='';
 add('p','ПРОЕКТ',$('tree'));
 Object.keys(p.files).forEach(k=>{
   const n=button(base(k),()=>openFile(k),$('tabs'),k===name);
   button(k,()=>openFile(k),$('tree'),k===name);
   if(k===name)$('tabs').scrollLeft=n.offsetLeft-64
 });
 $('mode').textContent=ext().toUpperCase()+' · UTF-8';cm.refresh();
}
cm.on('change',()=>{current().files[filename()]=cm.getValue();changed()});
cm.on('cursorActivity',()=>{let p=cm.getCursor();$('pos').textContent=(p.line+1)+' : '+(p.ch+1)});
function valid(n){return /^[A-Za-zА-Яа-яЁё0-9_ .\/-]{1,150}$/.test(n)&&!n.includes('..')&&n.split('/').every(k=>k&&k!=='.'&&!(k in Object.prototype))}
function insert(n,t){
 if(!valid(n)||n in current().files)return output('Недопустимый путь или файл уже есть.','Файлы');
 current().files[n]=t;openFile(n);changed()
}
function imported(n,t){
 if(!valid(n)||n in current().files)ask('Импорт копии','Новое имя','copy-'+n,v=>insert(v,t));else insert(n,t)
}
function files(){
 menu('Файлы проекта');button('＋ Новый файл',newFile,null,true);button('Импортировать копию',()=>A.open());button('Импорт с выбором кодировки',()=>A.openWithCharset());
 Object.keys(current().files).forEach(k=>button(k,()=>openFile(k)))
}
function newFile(){ask('Новый файл','Например, src/main.py','',n=>insert(n,''))}
function projects(){
 menu('Проекты');button('＋ Создать проект',()=>{
  menu('Новый проект');const f=field('Название'),s=select(['Веб-сайт','Python','Android · Java + Gradle','JavaScript','Пустой файл','TypeScript','Arduino · Blink']);
  button('Создать',()=>{
   if(!f.value.trim())return projects();
   const p=project(f.value.trim().slice(0,45),[web,{'main.py':'print("Привет, мир!")'},android,{'main.js':'console.log(6 * 7)'},{'main.txt':''},{'main.ts':'const value: number = 42;\nconsole.log(value);'},{'Sketch.ino':'void setup() {\n  pinMode(LED_BUILTIN, OUTPUT);\n}\n\nvoid loop() {\n  digitalWrite(LED_BUILTIN, HIGH);\n  delay(1000);\n  digitalWrite(LED_BUILTIN, LOW);\n  delay(1000);\n}\n'}][s.selectedIndex]);
   if(s.selectedIndex===2)p.file=Object.keys(android)[3];
   db.index=db.items.push(p)-1;openFile(p.file);changed()
  },null,true)
 },null,true);
 button('Восстановить из ZIP',()=>A.restoreZip());
 db.items.forEach((p,i)=>button(p.name+'   ·   '+Object.keys(p.files).length,()=>{db.index=i;openFile(p.file);changed()}))
}
function hint(){
 cm.showHint({completeSingle:true,hint:c=>{
 let a=CodeMirror.hint.anyword(c),pos=c.getCursor(),prefix=c.getLine(pos.line).slice(0,pos.ch).match(/[\w$]*$/)[0];
 return {from:CodeMirror.Pos(pos.line,pos.ch-prefix.length),to:pos,list:Array.from(new Set(words.concat(a.list))).filter(w=>w.startsWith(prefix)&&w!==prefix).slice(0,40)}
 }})
}
function search(){
 menu('Поиск и замена');let find=field('Найти',cm.getSelection()),replace=field('Заменить на'),line=field('Номер строки');
 button('Найти далее',()=>{
 if(!find.value)return;let c=cm.getSearchCursor(find.value,cm.getCursor('to'));
 if(!c.findNext()){c=cm.getSearchCursor(find.value);if(!c.findNext())return output('Нет совпадений')}
 cm.setSelection(c.from(),c.to());cm.focus()
 },null,true);
 button('Заменить все',()=>{if(find.value)cm.replaceRange(cm.getValue().split(find.value).join(replace.value),{line:0,ch:0},{line:cm.lastLine(),ch:Infinity})});
 button('Перейти к строке',()=>{cm.setCursor(Math.max(0,+line.value-1||0),0);cm.focus()})
}
function check(){
 if(['ts','js'].includes(ext()))return window.localCompile('check');
 if(ext()==='json'){try{JSON.parse(cm.getValue());output('JSON корректен')}catch(e){output(e.message,'Ошибка JSON')}}
 else if(ext()==='xml'){const err=new DOMParser().parseFromString(cm.getValue(),'text/xml').querySelector('parsererror');output(err?err.textContent:'XML корректен')}
 else{let warnings=[];cm.eachLine(l=>{if(/[ \t]+$/.test(l.text))warnings.push('Пробелы в конце строки '+(cm.getLineNumber(l)+1))});output(warnings.join('\n')||'Лишних пробелов нет. Для диагностики языка запустите код.','Проверка')}
}
function run(profile=false){
 save();let f=current().files,kind=ext(),html;
 if(kind==='ts')return window.localCompile('run');
 if(kind==='json'||kind==='xml')return check();
 if(!['html','js','css'].includes(kind))return cloud();
 const entry=kind==='html'?filename():'index.html';
 const dir=entry.slice(0,entry.lastIndexOf('/')+1);
 const get=n=>f[dir+n.replace(/^\.\//,'')];
 const script=t=>'<script>'+t.replace(/<\/script/ig,'<\\/script')+'</script>';
 html=f[entry]||'';
 html=html.replace(/<script\b[^>]*\bsrc=["']([^"']+)["'][^>]*>\s*<\/script>/gi,(_,n)=>script(get(n)||''))
 .replace(/<link\b[^>]*href=["']([^"']+\.css)["'][^>]*>/gi,(_,n)=>'<style>'+(get(n)||'')+'</style>');
 if(!html&&kind==='css')html='<style>'+cm.getValue()+'</style><h1>Стиль</h1><button>Кнопка</button>';
 if(!html)html='<pre id="log"></pre>'+script("const original=console.log;console.log=function(...args){original.apply(console,args);document.getElementById('log').textContent+=args.join(' ')+'\\n'};")+script(cm.getValue());
 $('output').textContent='';
 const page=('<meta charset="utf-8"><meta name="viewport" content="width=device-width"><meta http-equiv="Content-Security-Policy" content="default-src \'none\';script-src \'unsafe-inline\';style-src \'unsafe-inline\';img-src data:">'+html)
 if(profile===true)A.profile(page);else A.preview(page)
}
function cloud(){
 menu('Компилятор · Judge0 CE');
 add('p','Нужен сервер Judge0 с wait=true. Будут отправлены только текущий файл и стандартный ввод. ID зависит от версии сервера.');
 const url=field('HTTPS адрес API',db.compiler||''),lang=field('ID языка',judge[ext()]||''),stdin=field('Стандартный ввод','',true);
 button('Продолжить',()=>{
  if(!/^https:\/\/[^?#\s]+$/.test(url.value)||!(+lang.value>0))return output('Нужен адрес HTTPS и ID языка');
  A.request(JSON.stringify({op:'run',url:url.value.replace(/\/$/,''),language:+lang.value,file:filename(),code:cm.getValue(),input:stdin.value}))
 },null,true)
}
function assistant(){
 menu('ИИ · текущий файл');
 const provider=select(['OpenRouter','OpenAI','Immers Cloud','Gemini','Claude'],db.provider,'Провайдер');
 const model=field('Идентификатор модели',db.model),prompt=field('Задача или вопрос','',true);
 add('p','Ключ вводится на один запрос. Изменения можно сравнить и отклонить.');
 function send(edit){
  if(!model.value.trim()||!prompt.value.trim())return output('Укажите модель и задачу');
  db.provider=provider.selectedIndex;db.model=model.value.trim();changed();
  A.request(JSON.stringify({op:'ai',id:current().id,file:filename(),code:cm.getValue(),service:db.provider,model:db.model,prompt:prompt.value,edit}))
 }
 button('Предложить правку',()=>send(true),null,true);button('Задать вопрос',()=>send(false))
}
function receive(type,data){
 if(type==='build')return output(data,'Сборка · Termux');
 if(type==="project")return window.restoreProject(data);
 if(window.labReceive&&window.labReceive(type,data))return;
 if(type==='import'){
  try{const v=JSON.parse(data);return imported(v.name,v.reference?readTextRef(v.reference):v.text)}
  catch(e){return output('Не удалось загрузить копию файла. Исходник сохранён.','Импорт')}
 }
 if(type==='console')return output(($('output').textContent+'\n'+data).slice(-20000),'Консоль');
 if(type!=='ai')return output(data,type==='error'?'Ошибка':'Вывод');
 const r=JSON.parse(data);if(!r.edit)return output(r.value,'Ответ ИИ');
 const fresh=()=>current().id===r.id&&filename()===r.file&&cm.getValue()===r.original;
 if(!fresh())return output(r.value,'Файл изменён · ответ ИИ');
 const next=r.value.replace(/^`{3}[^\n]*\n([\s\S]*?)\n`{3}\s*$/,'$1');
 if(!next.trim()||next===r.original)return output('Нет изменений');
 menu('Предложение · '+base(r.file));add('p','Зелёный — добавление, красный — удаление.');
 if(next.length+r.original.length>65000){add('p','Исходный файл');add('pre',r.original).className='del';add('p','Новая версия');add('pre',next).className='add'}
 else Diff.diffLines(r.original,next).forEach(p=>add('pre',p.value).className=p.added?'add':p.removed?'del':'');
 button('Применить',()=>{if(fresh()){cm.replaceRange(next,{line:0,ch:0},{line:cm.lastLine(),ch:Infinity});save()}},null,true);
 button('Отклонить',()=>{})
}
function git(){
 menu('GitHub / GitLab');
 add('p','Для отдельного файла из сети действует ограничение загрузки 4 МиБ. Вставьте ссылку на файл из основной версии сайта или Raw.');
 const link=field('https://github.com/…/blob/main/…');
 button('Импорт репозитория целиком',()=>window.repoImport());
 button('Получить копию',()=>{
  const url=link.value.trim().replace(/^https:\/\/github\.com\/([^/]+\/[^/]+)\/blob\//,'https://raw.githubusercontent.com/$1/').replace('/-/blob/','/-/raw/');
  A.request(JSON.stringify({op:'git',url}))
 },null,true)
}
function zip(){A.exportFile(current().name.replace(/[^\wа-яё-]/gi,'_')+'.zip',JSON.stringify(current().files),true)}
function build(){
 menu('Сборка проекта');
 if('Sketch.ino' in current().files){
  button('Arduino · выбрать плату и собрать',()=>{
   menu('Arduino · сборка без прошивки');
   add('p','В Termux должны быть установлены arduino-cli и ядро платы. В сборку войдут Sketch.ino и исходники из корня проекта.');
   const board=field('Плата FQBN',current().board||'arduino:avr:uno');
   const boards=['arduino:avr:uno','arduino:avr:nano','arduino:avr:mega','esp32:esp32:esp32','esp8266:esp8266:nodemcuv2'];
   const choice=select(['Выберите плату','Uno','Nano','Mega 2560','ESP32','NodeMCU'],0,'Плата');
   choice.onchange=()=>{if(choice.selectedIndex)board.value=boards[choice.selectedIndex-1]};
   button('Собрать в Termux',()=>{current().board=board.value.trim();changed();if(save())A.arduino(JSON.stringify(current().files),current().board)},null,true)
  },null,true);
 }
 button('Результат сборки',()=>{
  const text=A.lastBuild();menu('Последняя сборка · все проекты');add('pre',text);
  const found=text.match(/(?:^|\/)([a-zA-Z0-9_ -]+\.(?:ino|h|c|cpp|hpp)):(\d+):/m);
  if(found&&Object.prototype.hasOwnProperty.call(current().files,found[1])){
   button('Перейти в '+found[1]+' · '+found[2],()=>{openFile(found[1]);cm.setCursor(Math.max(0,Number(found[2])-1),0);cm.focus()})
  }
  button('Очистить журнал или сбросить ожидание',()=>A.forgetBuild())
 });

 button('Выполнить или просмотреть',run,null,true);button('Проверить файл',check);button('Облачный компилятор',cloud);
 if(['ts','js'].includes(ext()))button('Локально · скомпилировать в JS',()=>window.localCompile('build'));
 if('settings.gradle' in current().files){
 button('Собрать APK в Termux · Gradle',()=>window.sendTermux(true));
 add('p','В архив войдёт Gradle Wrapper. Распакуйте на компьютере с JDK 17 и Android SDK 35. Из папки проекта выполните команду. Для первой сборки нужна сеть.');
 add('pre','sh gradlew :app:assembleDebug\n\napp/build/outputs/apk/debug/app-debug.apk')
 }
 button('Экспорт проекта ZIP',zip)
}
function tools(){
 menu('Студия разработки');button('Проекты',projects);button('Импорт файла',()=>A.open());
 button('Игровая лаборатория',()=>window.showLab(),null,true);
 button('Экспорт файла',()=>A.exportFile(base(filename()),cm.getValue(),false));button('Экспорт ZIP',zip);
 button('Проверка',check);button('Тема · '+['Тёмная','Светлая','По времени'][db.theme],()=>{db.theme=(db.theme+1)%3;paint();changed()});
 button('Перенос строк · '+(db.wrap?'вкл':'выкл'),()=>{db.wrap=!db.wrap;cm.setOption('lineWrapping',db.wrap);changed()});
 button('Удалить проект…',()=>{
 const old=current();
 menu('Удалить «'+old.name+'»?');add('p','Будут удалены локальные копии всех файлов проекта. Экспортируйте ZIP, чтобы оставить копию.');
 button('Отмена',()=>{});button('Удалить проект',()=>{
 if(old!==current())return;
 Object.keys(old.files).forEach(n=>docs.delete(old.id+'/'+n));
 db.items.splice(db.index,1);db.index=0;
 if(!db.items.length)db.items.push(project('Первый сайт',web));
 openFile(filename());changed();save()
 })
 });
 button('О редакторе',()=>output('CodeMirror 5.65.18 · jsdiff 5.2.0\nCtrl-S сохранить · Ctrl-F поиск · Ctrl-Space подсказки · Ctrl-Enter запуск. Правки сохраняются внутри приложения. Для отдельной копии экспортируйте ZIP.','Студия'))
}
$('close').onclick=dismiss;$('veil').onclick=e=>{if(e.target===$('veil'))dismiss()};
$('hide').onclick=()=>{$('panel').hidden=true;cm.refresh()};
$('back').onclick=()=>{if(save())A.exit('back')};$('files').onclick=files;$('new').onclick=newFile;
$('run').onclick=run;$('ai').onclick=assistant;$('project').onclick=projects;$('git').onclick=git;
$('menu').onclick=tools;$('find').onclick=search;$('build').onclick=build;
for(const k of ['↶','↷','abc','⇥','{','}','(',')','[',']',';','=','<','>','/','"',':']){
 button(k,()=>{cm.focus();if(k==='↶')cm.undo();else if(k==='↷')cm.redo();else if(k==='abc')hint();else cm.replaceSelection(k==='⇥'?'  ':k)},$('keys'))
}
window.addEventListener('resize',()=>cm.refresh());document.addEventListener('visibilitychange',()=>{if(document.hidden)save()});
window.back=()=>{if(!$('veil').hidden)dismiss();else if(!$('panel').hidden)$('hide').click();else $('back').click()};
paint();openFile(filename());if(locked)output('Ошибка чтения. Автосохранение отключено.');else{$('status').textContent='Локально';A.ready()}
