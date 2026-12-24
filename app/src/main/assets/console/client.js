'use strict';
const palettes=[['#101620','#d9f5ef','#72e9cf'],['#090909','#e5e5e5','#ffc566'],['#f5f7fc','#13213a','#1a5ba0']];
const t=new Terminal({rendererType:'dom',cursorBlink:true,fontFamily:'monospace',scrollback:1500,fontSize:14,allowProposedApi:false});
const fit=new FitAddon.FitAddon();
t.loadAddon(fit);
// Intercept native context-menu and keyboard paste before xterm accepts it.
window.addEventListener('paste',event=>{
 event.preventDefault();event.stopImmediatePropagation();
 const data=event.clipboardData;
 if(data)Bridge.paste(data.getData('text/plain'));
},true);
t.open(document.querySelector('#term'));
function size(){if(innerWidth>50&&innerHeight>40){try{const d=fit.proposeDimensions();if(d&&d.cols>1&&d.rows>0&&d.cols<500&&d.rows<300)t.resize(d.cols,d.rows)}catch(e){console.warn("fit delayed")}Bridge.resize(t.cols,t.rows)}}
function theme(index,font){const [background,foreground,cursor]=palettes[index];t.setOption('theme',{background,foreground,cursor});document.body.style.background=background;t.setOption('fontSize',font);size()}
function incoming(b64){t.write(Uint8Array.from(atob(b64),x=>x.charCodeAt(0)),()=>Bridge.ack())}
function focusTerm(){t.focus()}
let ctrl=false;
function key(k){if(k==='Ctrl'){ctrl=true;return}Bridge.send(k);t.focus()}
t.onData(d=>{if(ctrl&&d.length===1){d=String.fromCharCode(d.toUpperCase().charCodeAt(0)&31);ctrl=false}Bridge.send(d)});
window.addEventListener('resize',size);
Bridge.ready();requestAnimationFrame(size);
function demoMode(){
 t.writeln('\x1b[1;36mАТЛАС  /  Terminal\x1b[0m');
 t.writeln('Тест ввода и цвета · без сети');
 t.writeln('Команды не выполняются.');
 t.writeln('\x1b[32m● зелёный\x1b[0m   \x1b[33m● жёлтый\x1b[0m');
 t.write('> ');t.focus();
}
function echoDemo(data){
 const s=new TextDecoder().decode(Uint8Array.from(atob(data),c=>c.charCodeAt(0)));
 if(s==='\r')t.write('\r\n> ');
 else if(s==='\x7f')t.write('\b \b');
 else t.write(s.replace(/[\x00-\x1f\x7f]/g,'·'));
}
