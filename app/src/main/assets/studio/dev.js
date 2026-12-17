(function(){
'use strict';
let loading;
function compiler(){
 if(!loading)loading=new Promise((ok,fail)=>{
 const script=document.createElement('script');script.src='typescript.js';
 script.onload=()=>ok(window.ts);script.onerror=()=>{loading=null;fail(Error('Не удалось открыть TypeScript'))};
 document.head.appendChild(script)
 });return loading
}
async function compile(action){
 const p=current(),name=filename(),code=cm.getValue();
 if(!/\.(ts|js)$/i.test(name))return output('Выберите файл .ts или .js');
 if(code.length>256000)return output('Локальная проверка ограничена 256 000 символов.');
 output('Загрузка локального компилятора…','TypeScript');
 try{
 const t=await compiler();
 if(p!==current()||filename()!==name||code!==cm.getValue())return output('Исходный файл изменился. Повторите проверку.');
 const result=t.transpileModule(code,{fileName:name,reportDiagnostics:true,compilerOptions:{
   target:t.ScriptTarget.ES2017,module:t.ModuleKind.ESNext,allowJs:true,isolatedModules:true
 }});
 const diagnostics=result.diagnostics.slice(0,80).map(d=>{
  let pos=d.file&&d.file.getLineAndCharacterOfPosition(d.start||0);
  return (pos?(pos.line+1)+':'+(pos.character+1)+'  ':'')+'TS'+d.code+' '+t.flattenDiagnosticMessageText(d.messageText,'\n')
 });
 const suggestions=[];
 code.split('\n').forEach((s,i)=>{
  if(/\s+$/.test(s))suggestions.push((i+1)+' · Пробелы в конце строки');
  if(/^\s*debugger\b/.test(s))suggestions.push((i+1)+' · Остался debugger')
 });
 output(diagnostics.concat(suggestions.slice(0,30)).join('\n')||'Синтаксис проверен. Проверка типов и зависимостей не выполнялась.','TypeScript 4.9.5');
 if(result.diagnostics.some(d=>d.category===t.DiagnosticCategory.Error)||action==='check')return;
 if(action==='build'){
  let n=name.replace(/\.(ts|js)$/i,'.js');
  if(n in p.files)n=n.replace(/\.js$/,'.compiled.js');
  imported(n,result.outputText);return
 }
 A.preview('<meta charset="utf-8"><meta name="viewport" content="width=device-width"><meta http-equiv="Content-Security-Policy" content="default-src \'none\';script-src \'unsafe-inline\'"><pre id="log"></pre><script>const original=console.log;console.log=(...args)=>{original(...args);document.getElementById("log").textContent+=args.join(" ")+"\\n"};<\/script><script>'+result.outputText.replace(/<\/script/gi,'<\\/script')+'<\/script>')
 }catch(e){output(e.message,'Компиляция')}
}
window.localCompile=compile;
window.restoreProject=s=>{
 const obj=JSON.parse(s),entries=Object.keys(obj.files).filter(valid);
 if(!entries.length)return output('Нет допустимых путей файлов.');
 const skipped=obj.skip+Object.keys(obj.files).length-entries.length;
 menu('Импорт проекта');add('p','Текстовых файлов '+entries.length+' · пропущено '+skipped+'. Исходные проекты сохранятся. Запускайте только проверенный код.');
 const f=field('Название','Импорт '+(db.items.length+1));
 button('Добавить копию',()=>{
  const files={};entries.forEach(n=>files[n]=obj.files[n]);
  const p=project(f.value.trim().slice(0,45)||'Импорт',files);
  if(files['index.html']!==undefined)p.file='index.html';
  const before=db.index;db.index=db.items.push(p)-1;changed();
  if(!save()){db.items.pop();db.index=before;changed();return}
  openFile(p.file);output('Импортировано файлов: '+entries.length+' · пропущено '+skipped,'Проекты')
 },null,true);button('Отмена',()=>{})
};
window.repoImport=()=>{
 menu('Публичный репозиторий');const site=select(['GitHub','GitLab'],0,'Сервис');
 const repo=field('Владелец/проект'),branch=field('Ветка','main');
 add('p','Снимок исходников без истории. ZIP до 4 МиБ, распакованные данные до 8 МиБ, до 600 записей. Поддерживается один уровень владельца.');
 button('Скачать ZIP проекта',()=>{output('Получение файлов…');A.repo(repo.value.trim(),branch.value.trim(),site.selectedIndex===0)},null,true)
};
window.sendTermux=b=>{if(save())A.termux(JSON.stringify(current().files),b)};
const panel=$('panel'),line=add('input','',panel);line.hidden=true;line.id='prompt';line.placeholder='› help';line.autocomplete='off';line.spellcheck=false;
line.setAttribute('aria-label','Команда проекта');
let history=[],at=0,buffer='';
function echo(t){
 buffer=(buffer+t+'\n').slice(-16000);output(buffer,'Терминал проекта');
 $('output').scrollTop=$('output').scrollHeight
}
function terminal(){
 line.hidden=false;echo('› '+current().name+'  /  help — список команд');line.focus()
}
line.onkeydown=e=>{
 if(e.key==='ArrowUp'||e.key==='ArrowDown'){
  e.preventDefault();at=Math.max(0,Math.min(history.length,at+(e.key==='ArrowUp'?-1:1)));line.value=history[at]||'';return
 }
 if(e.key!=='Enter')return;
 let s=line.value.trim();line.value='';if(!s)return;
 history.push(s);at=history.length;echo('› '+s);
 const cmd=s.split(' ')[0],name=s.slice(cmd.length).trim(),f=current().files;
 switch(cmd){
 case 'ls':echo(Object.keys(f).join('\n'));break;
 case 'open':case 'cat':
 if(!Object.prototype.hasOwnProperty.call(f,name))return echo('Нет файла');
 if(cmd==='open'){openFile(name);line.focus()}else echo(f[name]);break;
 case 'check':check();break;
 case 'run':run();break;
 case 'save':echo(save()?'Сохранено':'Ошибка сохранения');break;
 case 'clear':buffer='';echo('');break;
 case 'tsc':compile('build');break;
 case 'zip':zip();break;
 case 'termux':window.sendTermux(false);break;
 case 'gradle':if(f['settings.gradle'])window.sendTermux(true);else echo('Нет settings.gradle');break;
 default:echo('ls · open путь · cat путь · check · run · tsc · save · zip · termux · gradle · clear')
 }
};
$('hide').addEventListener('click',()=>{line.hidden=true});
$('term').onclick=()=>{
 menu('Терминал');
 button('Панель команд проекта',terminal,null,true);
 button('Открыть копию проекта в Termux',()=>window.sendTermux(false));
 button('Termux ↗',()=>{if(save())A.exit('termux')});
 button('Серверы SSH',()=>{if(save())A.exit('ssh')});
 add('p','Встроенная панель управляет файлами проекта. Для системных команд используйте Termux или SSH.')
};
document.addEventListener('keydown',e=>{
 if($('lab')||!$('veil').hidden)return;
 if(e.ctrlKey&&e.keyCode===192){e.preventDefault();terminal()}
 if(e.ctrlKey&&e.shiftKey&&e.key.toLowerCase()==='b'){e.preventDefault();build()}
});
})();
