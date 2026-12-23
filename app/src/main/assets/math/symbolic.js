/* Isolated and time-limited by the host. Only canonical, parsed input reaches the CAS. */
if(typeof nerdamer==='undefined')importScripts('nerdamer.min.js','engine.js');
function symbolic(data){
 const M=self.AtlasMath, {fmt,parse,val,print,normalize,has,fail,result}=M;
 const op=data.op,s=normalize(data.src).replace(/^y=/,'');
 if(s.length>148)fail('Для символьного режима используйте до 148 знаков.');
 let t;
 if(op==='roots'&&s.includes('=')){
  const [l,cmp,r]=M.relation(s);if(cmp!=='=')fail('Нужно равенство.');
  t={op:'-',a:l,b:r};
 }else t=parse(s);
 function guard(a,power=1){
  if(a.op==='!'&&(a.a.op!=='n'||a.a.n>100))fail('Для символьного расчёта допустим числовой факториал до 100.');
  if(a.op==='^'&&a.b.op==='n'&&a.b.n>100)fail('Снизьте показатель степени до 100.');
  if(a.op==='^'&&has(a.b,'^'))fail('Вложенные степени недоступны в этом режиме.');
  if(a.op==='n'&&a.n!==0&&(Math.abs(a.n)<1e-6||Math.abs(a.n)>1e8))fail('Используйте числа от 0,000001 до 100000000 по модулю.');
  if(a.op==='^'&&!['x','y','z','i'].some(n=>has(a.b,n))){
   let exponent=Math.abs(val(a.b));
   power*=Math.max(1,exponent);
   if(exponent>100||power>200)fail('Слишком большая степень для символьного расчёта.');
  }
  if(a.a)guard(a.a,power);if(a.b)guard(a.b,power)
 }
 guard(t);
 const f=print(t,true);
 if(op!=='complex'&&has(t,'i'))fail('Для мнимой единицы выберите «Комплексные».');
 if(has(t,'°')||has(t,'!')&&op==='diff')fail('Для символьного режима уберите знак градуса и факториал.');
 if(['area','limit','tangent','roots'].includes(op)&&['y','z'].some(v=>has(t,v)))fail('Оставьте только переменную x.');
 const calc=str=>{
  let out;
  try{out=nerdamer(str).toString()}catch(e){fail('Не удалось выполнить это преобразование. Проверьте область определения.')}
  if(!out||out.length>1500||/NaN|undefined|Infinity|defint\(|integrate\(|limit\(|solve\(/.test(out))fail('Не удалось получить явную формулу.');
  return out;
 };
 let ans,title,steps=[['Исходное выражение',print(t)]];
 let point=v=>{if(!v)fail('Заполните числовые поля.');let ast=parse(v);guard(ast);let n=val(ast);if(Math.abs(n)>1e8)fail('Слишком большое значение.');return print(ast,true)};
 // A finite value at sampled points alone cannot establish continuity.
 // Check critical levels analytically for affine/quadratic arguments.
 function range(node,lo,hi){
  let p;
  try{p=M.reduce(M.poly(node,false))}catch(e){fail('Невозможно проверить область определения на всём отрезке.')}
  if(p.length>3)fail('Для проверки области определения нужен многочлен до второй степени.');
  let values=[val(node,{x:lo}),val(node,{x:hi})];
  if(p.length===3){
   const vertex=-p[1]/(2*p[2]);
   if(vertex>lo&&vertex<hi)values.push(val(node,{x:vertex}))
  }
  return [Math.min(...values),Math.max(...values)]
 }
 function numeric(expr){
  let n;
  try{n=Number(nerdamer(expr).evaluate().text('decimals'))}catch(e){}
  if(!Number.isFinite(n))fail('Не удалось получить конечное действительное значение.');
  return n
 }
 function sides(u,slope){
  const h=1e-3*Math.max(1,Math.abs(u));
  const sample=delta=>{
   let y=val(t,{x:u+delta});
   return slope===undefined?y:(y-slope)/delta;
  };
  const pair=d=>[sample(-d),sample(d)];
  let far,near;
  try{far=pair(h);near=pair(h/100)}catch(e){fail('Нужны значения функции по обе стороны от точки.')}
  const delta=v=>Math.abs(v[1]-v[0]);
  const tolerance=2e-7*Math.max(1,...near.map(Math.abs));
  if(delta(near)>tolerance&&delta(near)>=.9*delta(far))
   fail(slope===undefined?'Не удалось подтвердить общий предел слева и справа.':'Не удалось подтвердить одинаковый наклон слева и справа.');
  return {near,check(n){
   for(let i=0;i<2;i++)if(Math.abs(near[i]-n)>tolerance&&Math.abs(near[i]-n)>=.9*Math.abs(far[i]-n))
    fail('Ответ расходится со значениями около точки. Проверьте область определения.');
  }}
 }
 const d=()=>calc('diff('+f+',x)');
 switch(op){
  case 'diff':
   title='Производная';ans=d();
   if(t.op==='+'||t.op==='-'){
    steps.push(['Дифференцируем каждое слагаемое',calc('diff('+print(t.a,true)+',x)')+' '+t.op+' ('+calc('diff('+print(t.b,true)+',x)')+')'])
   }else if(t.op==='*')steps.push(['Правило произведения',"(uv)′ = u′v + uv′"]);
   else if(t.op==='/')steps.push(['Правило частного',"(u/v)′ = (u′v − uv′)/v²"]);
   else if(t.op==='^'&&t.b.op==='n')steps.push(['Понижаем степень на единицу','(uⁿ)′ = n · uⁿ⁻¹ · u′']);
   else if(t.a)steps.push(['Учитываем вложенную функцию','f(u(x))′ = f′(u) · u′(x)']);
   break;
  case 'integral':title='Первообразная';ans=calc('integrate('+f+',x)');
   if(ans==='log(x)'){
    ans='ln(|x|) + C';
    steps.push(['Учитываем область определения','x ≠ 0. Константа на каждом из двух промежутков своя.'],['Проверка дифференцированием','(ln(|x|))′ = 1/x']);
    break
   }
   steps.push(['Проверка дифференцированием','('+ans+')′ = '+calc('diff('+ans+',x)')],['Добавляем константу','Производная любой постоянной равна нулю.']);ans+=' + C';break;
  case 'area':{
   title='Определённый интеграл';let a=point(data.a),b=point(data.b);
   let left=val(parse(data.a)),right=val(parse(data.b));
   const lo=Math.min(left,right),hi=Math.max(left,right);
   function intervalGuard(node){
    if(!node)return;
    let op=node.op;
    if(op==='/'||op==='^'&&!has(node.b,'x')&&val(node.b)<=0){
     const denom=op==='/'?node.b:node.a;
     let [min,max]=range(denom,lo,hi);
     if(min<=0&&max>=0)fail('На отрезке знаменатель обращается в ноль или возникает неопределённая степень.');
    }
    if(op==='tan'||op==='cot'){
     const [min,max]=range(node.a,lo,hi),shift=op==='tan'?Math.PI/2:0;
     if(Math.ceil((min-shift)/Math.PI)<=Math.floor((max-shift)/Math.PI))fail('На отрезке есть разрыв тригонометрической функции.')
    }
    if(['sqrt','log','ln','asin','acos'].includes(op)){
     const [min,max]=range(node.a,lo,hi);
     if(op==='sqrt'?min<0:op==='ln'||op==='log'?min<=0:min< -1||max>1)fail('Проверьте область определения на всём отрезке.')
    }
    intervalGuard(node.a);intervalGuard(node.b)
   }
   intervalGuard(t);
   let sum=0;
   for(let k=0;k<=256;k++){
    const x=k===256?right:left+(right-left)*k/256;
    sum+=val(t,{x})*(k===0||k===256?1:k%2?4:2);
   }
   const estimate=M.check(sum*(right-left)/768);
   let primitive=calc('integrate('+f+',x)');
   steps.push(['Находим первообразную','F(x) = '+primitive],['Формула Ньютона — Лейбница','F('+b+') − F('+a+')'],['Условие','Функция должна быть непрерывной на всём отрезке. Проверьте возможные разрывы.']);
   try{ans=calc('defint('+f+','+a+','+b+',x)')}
   catch(e){
    // Nerdamer sometimes leaves a symbolic bound (e.g. pi) unevaluated.
    const at=v=>nerdamer(primitive,{x:v}).toString();
    ans=calc('('+at(b)+')-('+at(a)+')')
   }
   const actual=numeric(ans);
   if(Math.abs(estimate-actual)>.001*Math.max(1,Math.abs(actual)))fail('Численная проверка интеграла не подтвердила результат.');
   steps.push(['Численная проверка по формуле Симпсона','Приблизительно '+fmt(estimate)]);
   break
  }
  case 'limit':{
   title='Предел';const a=point(data.a);
   steps.push(['Приближаемся к точке','x → '+a]);
   const u=val(parse(data.a)),probe=sides(u);
   steps.push(['Значения рядом с точкой','Слева ≈ '+fmt(probe.near[0])+'\\nСправа ≈ '+fmt(probe.near[1])]);
   ans=calc('limit('+f+',x,'+a+')');
   if(/^\[/.test(ans))fail('Односторонние пределы различаются.');
   probe.check(numeric(ans));break
  }
  case 'tangent':{
   title='Касательная';let a=point(data.a),u=val(parse(data.a)),b=val(t,{x:u}),probe=sides(u,b),p=d();
   let slope;
   try{slope=numeric(nerdamer(p,{x:a}).toString())}catch(e){fail('Не удалось найти конечный наклон касательной.')}
   probe.check(slope);
   steps.push(['Производная','f′(x) = '+p],['Уравнение прямой','y = f(a) + f′(a) · (x − a)']);
   ans='y = '+fmt(b)+' + ('+fmt(Number(slope))+') · (x − '+a+')';break
  }
  case 'factor':title='Разложение на множители';ans=calc('factor('+f+')');
   steps.push(['Обратная проверка раскрытием скобок',calc('expand('+ans+')')]);break;
  case 'expand':title='Раскрытие скобок';ans=calc('expand('+f+')');steps.push(['Распределительное свойство','a(b + c) = ab + ac']);break;
  case 'simple':title='Упрощение';ans=calc('simplify('+f+')');steps.push(['Сохраняем ограничения','Все знаменатели исходного выражения должны быть отличны от нуля.']);break;
  case 'complex':title='Комплексные числа';ans=calc('simplify(expand('+f+'))');steps.push(['Мнимая единица','i² = −1']);break;
  case 'roots':{
   title='Кандидаты в корни';
   if(!has(t,'x'))fail('Используйте переменную x.');
   let raw=calc('solve('+f+',x)');
   if(!raw.startsWith('[')||raw==='[]')fail('Явные корни не найдены. Проверьте график и область определения.');
   let a=raw.slice(1,-1).split(','),verified=[];
   for(let value of a){
    if(value.includes('i')&&!value.includes('pi'))continue;
    try{
     let x=Number(nerdamer(value).evaluate().text('decimals'));
     if(Number.isFinite(x)&&Math.abs(val(t,{x}))<1e-7)verified.push(value)
    }catch(e){}
   }
   if(!verified.length)fail('Среди найденных кандидатов нет подтверждённых действительных корней.');
   steps.push(['Приравниваем разность к нулю',print(t)+' = 0'],['Проверка подстановкой','Невязка меньше 10⁻⁷. Численный поиск может пропустить другие корни.']);
   ans='x ≈ '+verified.join(' ; ');break
  }
  default:fail('Неизвестный режим.')
 }
 // In Nerdamer log is natural. The calculator reserves log for base ten.
 const display=v=>v.replace(/\blog\(/g,'ln(');
 ans=display(ans);
 for(let i=1;i<steps.length;i++)steps[i][1]=display(steps[i][1]);
 steps.push(['Результат преобразования',ans]);
 return result(title,ans,steps,{graph:has(t,'x')&&!has(t,'i')&&!has(t,'y')&&!has(t,'z')&&!s.includes('=')?s:null});
}
self.onmessage=function(e){
 try{self.postMessage(symbolic(e.data))}
 catch(err){self.postMessage({error:err.message||'Формула не поддерживается.'})}
};
