/* Atlas One • math engine. Only a bounded expression tree is accepted. */
(function(g){
'use strict';
function fail(message){throw new Error(message)}
function check(n){if(!Number.isFinite(n))fail('Нет конечного действительного значения. Проверьте знаменатель и область определения.');return n}
function fmt(n){
 check(n); if(Number.isSafeInteger(n)||Math.abs(n)>=1e11)return String(n).replace('.',',').replace('e+', 'e');
 return String(+n.toPrecision(12)).replace('.',',').replace('e+', 'e');
}
function plus(a,b){
 let n=check(a+b);
 if((a&&n===b||b&&n===a)&&Math.abs(n)>Number.MAX_SAFE_INTEGER)fail('Слишком велика разница между слагаемыми. Недостаточно точности.');
 if(Number.isSafeInteger(a)&&Number.isSafeInteger(b))return n;
 return Math.abs(n)<=Number.EPSILON*Math.max(Math.abs(a),Math.abs(b))*2?0:n
}
function gcd(a,b){a=Math.abs(a);b=Math.abs(b);while(b){let z=b;b=a%b;a=z}return a}
function rational(v){
 if(Math.round(v)!==0&&Math.abs(v-Math.round(v))<=2*Number.EPSILON*Math.abs(v))return fmt(Math.round(v));
 if(Number.isInteger(v)||Math.abs(v)>1e9||Math.abs(v)<1e-10)return fmt(v);
 for(let d=2;d<=1000;d++){
  let p=Math.round(v*d);
  if(p&&p%d!==0&&Math.abs(v-p/d)<Math.min(Math.abs(v)*1e-13,1e-13))return p+'/'+d;
 }
 return fmt(v)
}
function normalize(s){
 if(typeof s!=='string'||s.length>360)fail('Введите не больше 360 знаков.');
 let clean=s.trim().toLowerCase().replace(/\r/g,'').replace(/²/g,'^2').replace(/³/g,'^3')
  .replace(/[×·⋅∙]/g,'*').replace(/[：÷:]/g,'/').replace(/[—–−]/g,'-')
  .replace(/π/g,'(pi)').replace(/√[ \t]*(\d+(?:[.,]\d+)?|[xyzeху])/g,'sqrt($1)').replace(/√/g,'sqrt').replace(/≤/g,'<=').replace(/≥/g,'>=')
  .replace(/(\d),(?=\d)/g,'$1.').replace(/[х]/g,'x').replace(/[у]/g,'y').replace(/\btg\b/g,'tan')
  .replace(/\bctg\b/g,'cot')
  .replace(/(^|[=<>+(\-*/^;\n])([ \t]*)(\d+)[ \t]+(\d+)\/(\d+)(?![\d.]|[ \t]*\d)/g,'$1$2($3+$4/$5)');
 if(/\d[ \t]+\d/.test(clean))fail('Между числами пропущен знак действия.');
 return clean.replace(/[ \t]/g,'').replace(/;+/g,'\n');
}
const functions=['sin','cos','tan','cot','asin','acos','atan','sqrt','cbrt','abs','log','ln','exp','floor','ceil','round','sinh','cosh','tanh'];
function parse(src){
 const s=normalize(src), tok=s.match(/\d+\.?\d*(?:e[+-]?\d+)?|\.\d+|[a-z]+|[+\-*/^()!%°]/g)||[];
 if(!s||tok.join('')!==s||tok.length>120)fail('Проверьте запись. Пример ввода — 2(x+3) = 8. Длина до 120 элементов.');
 let i=0,depth=0;
 function read(p){
  if(++depth>32)fail('Слишком много вложенных скобок.');
  let t=tok[i++],a;
  if(!t)fail('Выражение не закончено.');
  if(t==='+'||t==='-')a={op:t==='-'?'neg':'pos',a:read(30)};
  else if(t==='('){a=read(0);if(tok[i++]!==')')fail('Не хватает закрывающей скобки.')}
  else if(functions.includes(t)){
   if(tok[i]!=='(')fail('Укажите аргумент в скобках, например sin(30).');
   a={op:t,a:read(50)};
  }else if(['x','y','z','pi','e','i'].includes(t))a={op:t};
  else if(/^[\d.]/.test(t)){
   let v=check(Number(t));if(Math.abs(v)>1e15||(!v&&/[1-9]/.test(t.split('e')[0])))fail('Число вне допустимого диапазона.');
   a={op:'n',n:v}
  }else fail('Неизвестная запись «'+t.slice(0,24)+'». Используйте клавиатуру или образец.');
  while(i<tok.length){
   let op=tok[i];if(op===')')break;
   if(['!','%','°'].includes(op)){if(p>=50)break;i++;a={op,a};continue}
   let implicit=!['+','-','/','*','^'].includes(op);
   if(implicit){if(/^[\d.]/.test(op)&&/^[\d.]/.test(tok[i-1]))fail('Проверьте число.');op='*'}
   let power=op==='^'?40:op==='*'||op==='/'?20:10;
   if(power<=p)break;
   if(!implicit)i++;
   a={op,a,b:read(op==='^'?power-1:power)};
  }
  depth--;return a
 }
 let n=read(0);if(i<tok.length)fail('Лишняя закрывающая скобка.');return n
}
function print(t,cas){
 let o=t.op;
 if(o==='n')return cas?String(t.n):fmt(t.n);
 if(!t.a)return o==='pi'&&!cas?'π':o;
 let a=print(t.a,cas);
 if(t.b)return '('+a+(cas?o:o==='*'?'·':o==='/'?'÷':o)+print(t.b,cas)+')';
 if(o==='neg'||o==='pos')return '('+(o==='neg'?'-':'+')+a+')';
 if(o==='!')return '('+a+')!';
 if(o==='%')return cas?'('+a+'/100)':a+'%';
 if(o==='°')return cas?'('+a+'*pi/180)':a+'°';
 if(cas&&o==='ln')o='log';
 else if(cas&&o==='log')return '(log('+a+')/log(10))';
 return o+'('+a+')'
}
function has(t,o){return !!t&&(t.op===o||has(t.a,o)||has(t.b,o))}
function factorial(a){
 if(!Number.isInteger(a)||a<0||a>170)fail('Факториал определён здесь для целых от 0 до 170.');
 let r=1;for(let k=2;k<=a;k++)r*=k;return r
}
function val(t,vars={},deg=false,steps){
 let o=t.op;
 if(o==='n')return t.n;
 if(o==='e')return Math.E;if(o==='pi')return Math.PI;
 if(!t.a){if(!Object.prototype.hasOwnProperty.call(vars,o))fail('Для переменной '+o+' нужно значение.');return check(vars[o])}
 let a=val(t.a,vars,deg,steps),b=t.b&&val(t.b,vars,deg,steps),r;
 const rad=deg?Math.PI/180:1;
 switch(o){
  case 'neg':r=-a;break;case 'pos':r=a;break;
  case '+':r=plus(a,b);break;case '-':r=plus(a,-b);break;case '*':r=a*b;break;
  case '/':if(b===0)fail('Делить на ноль нельзя.');r=a/b;break;
  case '^':if(a===0&&b===0)fail('Степень 0⁰ не определена.');r=Math.pow(a,b);break;
  case '!':r=factorial(a);break;case '%':r=a/100;break;
  case '°':r=deg?a:a*Math.PI/180;break;
  case 'sqrt':if(a<0)fail('У отрицательного числа нет действительного квадратного корня.');r=Math.sqrt(a);break;
  case 'log':r=Math.log10(a);break;case 'ln':r=Math.log(a);break;
  case 'tan':case 'cot':{
   let sn=Math.sin(a*rad),cs=Math.cos(a*rad);
   if(Math.abs(o==='tan'?cs:sn)<1e-14)fail('Функция не определена в этой точке.');
   r=o==='tan'?sn/cs:cs/sn;break;
  }
  case 'sin':case 'cos':r=Math[o](a*rad);if(Math.abs(r)<1e-15&&(o==='sin'?a%(deg?180:Math.PI)===0:Math.abs(a)%(deg?180:Math.PI)===(deg?90:Math.PI/2)))r=0;break;
  case 'asin':case 'acos':case 'atan':r=Math[o](a)/rad;break;
  default:r=Math[o](a);
 }
 check(r);
 if(r===0&&a&&((o==='*'&&b)||o==='/'||o==='^'||o==='exp'))fail('Слишком малое число. Недостаточно точности.');
 if(steps&&steps.length<40){
  let why={'+':'Складываем','-':'Вычитаем','*':'Умножаем','/':'Делим','^':'Возводим в степень','%':'Делим на 100','!':'Перемножаем целые числа','sqrt':'Извлекаем квадратный корень',neg:'Меняем знак',pos:'Сохраняем знак','°':'Учитываем градусы'}[o]||'Вычисляем '+o;
  steps.push([why,print(t)+' = '+fmt(r)]);
 }
 return r
}
function result(title,answer,steps,more){return Object.assign({title,answer,steps},more||{})}
function poly(t,deg,v='x'){
 if(!has(t,v))return [val(t,{},deg)];
 if(t.op===v)return [0,1];
 let a=poly(t.a,deg,v),b=t.b&&poly(t.b,deg,v);
 function mul(x,y){
  if(x.length+y.length>14)fail('Для многочлена выше 12-й степени выберите график.');
  let z=Array(x.length+y.length-1).fill(0);
  x.forEach((m,i)=>y.forEach((n,j)=>z[i+j]=check(z[i+j]+m*n)));return z
 }
 switch(t.op){
  case 'pos':return a;case 'neg':return a.map(x=>-x);
  case '+':case '-':return Array.from({length:Math.max(a.length,b.length)},(_,i)=>plus(a[i]||0,(t.op==='+'?1:-1)*(b[i]||0)));
  case '*':return mul(a,b);
  case '%':return a.map(x=>x/100);
  case '/':if(b.length===1&&b[0]!==0)return a.map(x=>check(x/b[0]));break;
  case '^':if(b.length===1&&Number.isInteger(b[0])&&b[0]>0&&b[0]<=12){
   let z=[1];for(let k=0;k<b[0];k++)z=mul(z,a);return z
  }
 }
 fail('Выберите символьный разбор или график для этого выражения.')
}
function reduce(a){while(a.length>1&&a[a.length-1]===0)a.pop();return a}
function polynomial(a,v='x'){
 let s='';
 for(let k=a.length-1;k>=0;k--){
  let m=a[k];if(!m)continue;
  s+=(m<0?'−':s?' + ':'')+(Math.abs(m)===1&&k?'':fmt(Math.abs(m)))+(k?v+(k===1?'':k===2?'²':'^'+k):'')
 }
 return s||'0'
}
function relation(s){
 let parts=s.split(/(<=|>=|=|<|>)/);
 if(parts.length!==3)fail('Укажите одно отношение на строку.');
 return [parse(parts[0]),parts[1],parse(parts[2])]
}
function linear(t,names,deg){
 if(!names.some(n=>has(t,n)))return [val(t,{},deg),...names.map(()=>0)];
 if(names.includes(t.op))return [0,...names.map(v=>v===t.op?1:0)];
 let a=linear(t.a,names,deg),b=t.b&&linear(t.b,names,deg);
 if(t.op==='neg'||t.op==='pos')return a.map(x=>t.op==='neg'?-x:x);
 if(t.op==='+'||t.op==='-')return a.map((x,i)=>plus(x,(t.op==='+'?1:-1)*b[i]));
 if(t.op==='*'&&!a.slice(1).some(Boolean))return b.map(x=>check(x*a[0]));
 if((t.op==='*'||t.op==='/')&&!b.slice(1).some(Boolean)&&!(t.op==='/'&&!b[0]))return a.map(x=>check(t.op==='*'?x*b[0]:x/b[0]));
 fail('В системе допускаются только линейные уравнения.')
}
function system(s,deg){
 let lines=s.split('\n').filter(Boolean);
 if(lines.length<2||lines.length>3)fail('Введите 2 или 3 уравнения, по одному на строке.');
 let eqs=lines.map(relation),names=['x','y','z'].filter(n=>eqs.some(e=>has(e[0],n)||has(e[2],n)));
 if(names.length!==lines.length)fail('Число переменных должно совпадать с числом строк.');
 let m=eqs.map(([l,op,r])=>{
  if(op!=='=')fail('В системе нужны равенства.');
  let a=linear({op:'-',a:l,b:r},names,deg);return a.slice(1).concat(-a[0])
 });
 let steps=[],rows=m.length;
 const show=()=>m.map(r=>r.slice(0,rows).map(rational).join('   ')+'  |  '+rational(r[rows])).join('\n');
 steps.push(['Составляем расширенную матрицу',show()]);
 let i=0;
 for(let col=0;col<rows;col++){
  let best=i;for(let j=i+1;j<rows;j++)if(Math.abs(m[j][col])>Math.abs(m[best][col]))best=j;
  if(!m[best][col])continue;
  if(i!==best)[m[i],m[best]]=[m[best],m[i]];
  let pivot=m[i][col];
  m[i]=m[i].map(x=>check(x/pivot));
  for(let j=0;j<rows;j++)if(i!==j){
   let k=m[j][col];m[j]=m[j].map((x,u)=>plus(x,-k*m[i][u]))
  }
  steps.push(['Делим строку на '+fmt(pivot)+' и исключаем '+names[col]+' из остальных строк',show()]);
  i++
 }
 let bad=m.some(row=>row.slice(0,rows).every(x=>!x)&&row[rows]!==0);
 let answer=bad?'Нет решений':i<rows?'Бесконечно много решений':names.map((n,j)=>n+' = '+rational(m[j][rows])).join(', ');
 return result('Метод Гаусса',answer,steps)
}
function interval(a,roots,op){
 let sign=(op[0]==='>'?1:-1)*Math.sign(a),incl=op.length===2;
 if(!roots.length)return sign>0?'ℝ':'∅';
 let l=fmt(roots[0]),r=fmt(roots[roots.length-1]);
 if(l===r)return sign>0?(incl?'ℝ':'ℝ \\ {'+l+'}'):(incl?'{'+l+'}':'∅');
 return sign>0?'(−∞; '+l+(incl?'] ∪ [':') ∪ (')+r+'; +∞)':(incl?'[':'(')+l+'; '+r+(incl?']':')')
}
// Reduce a single outer function before solving. Never silently discard a branch.
function isolate(l,r,deg){
 if(!has(l,'x')||['x','y','z'].some(v=>has(r,v)))return null;
 let k=val(r,{},deg),a=l.a,values,why,label;
 const empty=(title,hint)=>result(title,'Нет действительных решений',[[hint,print(l)+' = '+fmt(k)]]);
 if(l.op==='sqrt'){
  label='Уравнение с корнем';
  if(k<0)return empty(label,'Квадратный корень неотрицателен.');
  values=[k*k];why='Возводим обе неотрицательные части в квадрат'
 }else if(l.op==='abs'){
  label='Уравнение с модулем';if(k<0)return empty(label,'Модуль неотрицателен.');
  values=k?[k,-k]:[0];why='Учитываем оба возможных знака'
 }else if(l.op==='ln'||l.op==='log'){
  label='Логарифмическое уравнение';
  values=[(l.op==='ln'?Math.E:10)**k];why='Переходим к определению логарифма'
 }else if(l.op==='exp'||l.op==='^'&&!has(l.a,'x')&&has(l.b,'x')){
  label='Показательное уравнение';
  let base=l.op==='exp'?Math.E:val(l.a,{},deg);
  if(!(base>0)||base===1)return null;
  if(k<=0)return empty(label,'Положительное основание даёт положительную степень.');
  if(l.op==='^')a=l.b;
  values=[Math.log(k)/Math.log(base)];why='Логарифмируем обе части'
 }else return null;
 let p=reduce(poly(a,deg));
 if(p.length!==2)return null;
 let steps=[[why,values.map(x=>print(a)+' = '+fmt(x)).join('  или  ')]],roots=[];
 for(let u of values){
  let x=check((u-p[0])/p[1]),test=val(l,{x},deg);
  if(Math.abs(test-k)>1e-9*Math.max(1,Math.abs(k)))fail('Недостаточно точности для проверки корня.');
  steps.push(['Решаем линейное уравнение','x = ('+fmt(u)+' − ('+fmt(p[0])+')) / ('+fmt(p[1])+') = '+rational(x)]);
  roots.push(x)
 }
 steps.push(['Подставляем в исходное равенство',roots.map(x=>fmt(val(l,{x},deg))+' ≈ '+fmt(k)).join('\n')]);
 return result(label,roots.map(x=>'x = '+rational(x)).join('  или  '),steps)
}
function fractions(s){
 let parts=s.match(/^(\d+)\/(\d+)([+-])(\d+)\/(\d+)$/);
 if(!parts)return null;
 let [,a,b,op,c,d]=parts.map((v,i)=>i===3?v:Number(v));
 if(!b||!d||Math.max(a,b,c,d)>1e6)return null;
 let m=b*d/gcd(b,d),u=a*(m/b),v=c*(m/d),n=u+(op==='+'?v:-v),k=gcd(n,m);
 let q=m===k?String(n/k):(n/k)+'/'+(m/k);
 return result('Дроби',q,[['Находим общий знаменатель','НОК('+b+', '+d+') = '+m],
 ['Приводим обе дроби к нему',u+'/'+m+' '+op+' '+v+'/'+m],
 ['Выполняем действие с числителями','('+u+op+v+') / '+m+' = '+n+'/'+m],
 [k===1?'Дробь несократима':'Делим обе части на '+k,q]])
}
function compound(s,deg){
 const descending=s.match(/^([^<>=]+)(>=|>)([^<>=]+)(>=|>)([^<>=]+)$/);
 if(descending)s=descending.slice(1).reverse().join('').replace(/>/g,'<');
 let a=s.match(/^([^<>=]+)(<=|<)([^<>=]+)(<=|<)([^<>=]+)$/);if(!a)return null;
 let low=val(parse(a[1]),{},deg),high=val(parse(a[5]),{},deg),p=reduce(poly(parse(a[3]),deg));
 if(p.length!==2)return null;
 let l=(low-p[0])/p[1],r=(high-p[0])/p[1],ls=a[2]==='<=',rs=a[4]==='<=';
 if(p[1]<0){[l,r]=[r,l];[ls,rs]=[rs,ls]}
 let ans=l>r||l===r&&(!ls||!rs)?'∅':(ls?'[':'(')+rational(l)+'; '+rational(r)+(rs?']':')');
 return result('Двойное неравенство','x ∈ '+ans,[['Вычитаем свободный член из трёх частей',fmt(low-p[0])+' '+a[2]+' '+fmt(p[1])+'x '+a[4]+' '+fmt(high-p[0])],
 ['Делим на '+fmt(p[1])+(p[1]<0?' и меняем направление обоих знаков':''),ans]])
}

function solve(s,deg){
 let [l,op,r]=relation(s),t={op:'-',a:l,b:r};
 if(!['x','y','z'].some(n=>has(t,n))){
  let a=val(l,{},deg),b=val(r,{},deg);
  if(plus(a,-b)===0)b=a;
  let ok={'=':a===b,'>':a>b,'<':a<b,'>=':a>=b,'<=':a<=b}[op];
  return result('Сравнение',ok?'Верно':'Неверно',[['Считаем обе части',fmt(a)+' '+op+' '+fmt(b)]])
 }
 if(op==='='){
  const isolated=isolate(l,r,deg)||isolate(r,l,deg);
  if(isolated)return isolated;
 }
 const v=has(t,'x')?'x':has(t,'y')?'y':'z';
 const p=reduce(poly(t,deg,v));if(p.length>3)fail('Выберите «Корни» для многочлена выше второй степени.');
 let [c,b=0,a=0]=p;
 let parts=s.split(/[=<>]+/);
 let graph=v==='x'?(parts[1]==='0'?parts[0]:'('+parts[0]+')-('+parts[1]+')'):null;
 let steps=[['Переносим всё влево и приводим подобные',polynomial(p,v)+' '+op+' 0']];
 if(!a&&!b){
  let ok={'=':c===0,'>':c>0,'<':c<0,'>=':c>=0,'<=':c<=0}[op];
  return result('Постоянное выражение',ok?'Любое действительное число':'Нет решений',steps)
 }
 if(!a){
  if(b<0&&op!=='=')op=op.replace(/^./,op[0]==='>'?'<':'>');
  let x=check(-c/b);
  steps.push(['Переносим свободный член',fmt(b)+v+' '+(b<0&&op!=='='?op.replace(/^./,op[0]==='>'?'<':'>'):op)+' '+fmt(-c)],
   ['Делим на '+fmt(b)+(b<0&&op!=='='?' и меняем знак неравенства':''),v+' '+op+' '+rational(x)]);
  if(op==='=')steps.push(['Проверка подстановкой',fmt(val(l,{[v]:x},deg))+' ≈ '+fmt(val(r,{[v]:x},deg))]);
  return result('Линейное '+(op==='='?'уравнение':'неравенство'),v+' '+op+' '+rational(x),steps,{graph})
 }
 if((b&&b*b===0)||(a&&c&&4*a*c===0))fail('Коэффициенты слишком малы. Умножьте обе части на одно большое число.');
 let D=plus(b*b,-4*a*c),mid=check(-b/(2*a));
 if(D===0&&b*b!==4*a*c)fail('Дискриминант слишком близок к нулю для надёжного ответа.');
 steps.push(['Находим дискриминант','D = b² − 4ac = ('+fmt(b)+')² − 4 · ('+fmt(a)+') · ('+fmt(c)+') = '+fmt(D)]);
 let roots=[];
 if(D>=0){
  let q=-.5*(b+(b>=0?1:-1)*Math.sqrt(D));
  roots=D===0?[mid]:[check(q/a),check(c/q)].sort((m,n)=>m-n);
  steps.push([D===0?'Один повторяющийся корень':'Вычисляем корни',v+' = (−b ± √D) / (2a)\n'+roots.map(rational).join(' ; ')])
 }else steps.push(['D < 0','В действительных числах корней нет.']);
 if(roots.length===1){
  const left=val(l,{[v]:mid},deg),right=val(r,{[v]:mid},deg);
  // A tiny constant may have disappeared when collecting coefficients.
  if((!has(r,v)&&right!==0&&left===0)||(!has(l,v)&&left!==0&&right===0))
   fail('Недостаточно точности для подтверждения кратного корня.');
 }
 if(op!=='='){
  let ans=interval(a,roots,op);
  steps.push(['Определяем знаки на промежутках','Ветви направлены '+(a>0?'вверх':'вниз')+'. '+(op.length===2?'Корни включаем.':'Корни исключаем.')]);
  return result('Квадратное неравенство',v+' ∈ '+ans,steps,{graph})
 }
 let approx=D>0&&!Number.isInteger(Math.sqrt(D))&&roots.some(x=>rational(x).includes(','));
 if(approx)steps.push(['Корни без округления',v+' = ('+fmt(-b)+' ± √('+fmt(D)+')) / ('+fmt(2*a)+')']);
 let ans=roots.length?roots.map((x,k)=>v+(roots.length>1?['₁','₂'][k]:'')+(approx?' ≈ ':' = ')+rational(x)).join(', '):'Нет действительных корней';
 let methods=[];
 if(D<0)steps.push(['Если разрешены комплексные числа',v+' = '+fmt(mid)+' ± '+fmt(Math.sqrt(-D)/(2*Math.abs(a)))+'i']);
 if(roots.length){
  let factor=x=>'('+v+(x<0?' + ':' − ')+rational(Math.abs(x))+')';
  let expanded=roots.length===1?factor(mid)+'²':roots.map(factor).join(' · ');
  let alt=[['Выносим старший коэффициент и подбираем два числа','Сумма = '+rational(-b/a)+', произведение = '+rational(c/a)],
   ['Раскладываем на множители',(a===1?'':fmt(a)+' · ')+expanded+' = 0'],['Хотя бы один множитель равен нулю',ans]];
  if(roots.every(x=>Number.isInteger(x)&&Number.isSafeInteger(x)))methods.push({name:'Множители',steps:alt});
  steps.push(['Проверяем подстановкой',roots.map(x=>v+' = '+rational(x)+'  →  '+fmt(val(l,{[v]:x},deg))+' ≈ '+fmt(val(r,{[v]:x},deg))).join('\n')])
 }
 methods.push({name:'Полный квадрат',steps:[['Делим на '+fmt(a)+' и дополняем до квадрата','('+v+' − ('+rational(mid)+'))² = '+rational(D/(4*a*a))],['Извлекаем квадратный корень',ans]]});
 return result('Квадратное уравнение',ans,steps,{graph,methods,method:'Дискриминант'})
}
// Reject constant domain mistakes before falling back to a graph for
// expressions such as sin(x). A removable hole is still a valid graph.
function validateGraph(t,deg=false){
 if(!has(t,'x')){val(t,{},deg);return}
 if(t.a)validateGraph(t.a,deg);
 if(t.b)validateGraph(t.b,deg);
 if(t.op==='/'||(t.op==='^'&&!has(t.b,'x')&&val(t.b,{},deg)<=0)){
  const denominator=t.op==='/'?t.b:t.a;
  let p;
  try{p=reduce(poly(denominator,deg))}catch(e){return}
  if(p.length===1&&p[0]===0)fail('Знаменатель или основание неположительной степени равно нулю при всех x.');
 }
}
function compute(src,deg=false){
 let s=normalize(src);
 if(s.includes('\n'))return system(s,deg);
 if(/^y=/.test(s)&&!s.slice(2).includes('y')&&has(parse(s.slice(2)),'x'))s=s.slice(2);
 if(/[=<>]/.test(s))return compound(s,deg)||solve(s,deg);
 let exact=fractions(s);if(exact)return exact;
 let t=parse(s),steps=[];
 if(has(t,'x')){
  if(has(t,'y')||has(t,'z')||has(t,'i'))fail('Для графика оставьте одну переменную x.');
  validateGraph(t,deg);
  let graph=s,p;
  try{p=reduce(poly(t,deg))}catch(e){return result('Функция','y = '+print(t),[['Выберите точку на графике','Значение y вычисляется для выбранного x.']],{graph})}
  steps.push(['Раскрываем скобки и собираем коэффициенты',polynomial(p)],['Пересечение с осью y','(0; '+fmt(p[0])+')']);
  if(p.length===3){let x=-p[1]/(2*p[2]);steps.push(['Вершина параболы','('+fmt(x)+'; '+fmt(val(t,{x},deg))+')'])}
  if(p.length===2||p.length===3)steps.push(['Нули функции',solve(s+'=0',deg).answer]);
  return result('Многочлен','y = '+polynomial(p),steps,{graph})
 }
 let n=val(t,{},deg,steps),r=rational(n);
 if(!steps.length)steps.push(['Данное число',fmt(n)]);
 if(r.includes('/'))steps.push(['Представление в виде дроби',r+' ≈ '+fmt(n)]);
 return result('Вычисление',r.includes('/')?r+' ≈ '+fmt(n):r,steps)
}
g.AtlasMath={parse,validateGraph,print,has,check,fmt,rational,fail,val,gcd,poly,polynomial,normalize,compute,result,relation,reduce,factorial};
})(typeof self!=='undefined'?self:globalThis);
