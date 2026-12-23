(function(g){
'use strict';
const M=g.AtlasMath,{fmt:f,fail,check,result,gcd}=M;
const topics={};
function add(group,id,title,fields,values,fn){
 topics[id]={group,title,fields:fields.split('|'),values:values.split('|'),fn};
}
function positive(...ns){if(ns.some(n=>!(n>0)))fail('Укажите положительные величины.')}
function natural(n,max=10000){if(!Number.isInteger(n)||n<1||n>max)fail('Нужно целое число от 1 до '+max+'.')}
function answer(ans,...steps){return {answer:ans,steps}}
const geo=(...args)=>add('Геометрия',...args);
geo('right','Прямоугольный треугольник','Катет a|Катет b','3|4',(a,b)=>{
 positive(a,b);let c=Math.hypot(a,b),u=Math.atan2(a,b)*180/Math.PI;
 return answer('c = '+f(c)+',  S = '+f(a*b/2),['Теорема Пифагора','c = √(a² + b²) = √'+f(a*a+b*b)+' = '+f(c)],
 ['Площадь и периметр','S = ab/2 = '+f(a*b/2)+'\nP = a + b + c = '+f(a+b+c)],['Острые углы','arctg(a/b) ≈ '+f(u)+'°\n90° − α ≈ '+f(90-u)+'°'])
});
geo('triangle','Треугольник по трём сторонам','Сторона a|Сторона b|Сторона c','5|6|7',(a,b,c)=>{
 positive(a,b,c);let p=(a+b+c)/2;if(p<=Math.max(a,b,c))fail('Сумма двух сторон должна быть больше третьей.');
 return answer('S ≈ '+f(Math.sqrt(p*(p-a)*(p-b)*(p-c))),['Полупериметр','p = (a+b+c)/2 = '+f(p)],['Формула Герона','S = √(p(p−a)(p−b)(p−c))'],['Угол между a и b','γ = arccos((a²+b²−c²)/(2ab)) ≈ '+f(Math.acos((a*a+b*b-c*c)/(2*a*b))*180/Math.PI)+'°'])
});
geo('circle','Круг и сектор','Радиус r|Угол сектора, °','5|90',(r,u)=>{
 positive(r,u);if(u>360)fail('Укажите угол до 360°.');
 const s=Math.PI*r*r,c=2*Math.PI*r;
 return answer('S ≈ '+f(s),['Длина окружности','2πr ≈ '+f(c)],['Площадь круга','πr² ≈ '+f(s)],['Доля круга '+f(u)+'/360','Площадь сектора ≈ '+f(s*u/360)+'\nДлина дуги ≈ '+f(c*u/360)])
});
geo('rect','Прямоугольник','Длина|Ширина','8|5',(a,b)=>{positive(a,b);return answer('S = '+f(a*b),['Площадь','S = '+f(a)+' · '+f(b)],['Периметр','P = 2(a+b) = '+f(2*(a+b))],['Диагональ','d = √(a²+b²) ≈ '+f(Math.hypot(a,b))])});
geo('trap','Трапеция','Основание a|Основание b|Высота h','6|10|5',(a,b,h)=>{positive(a,b,h);return answer('S = '+f((a+b)*h/2),['Средняя линия','m = (a+b)/2 = '+f((a+b)/2)],['Умножаем на высоту','S = m · '+f(h)])});
geo('sphere','Шар','Радиус','3',r=>{positive(r);return answer('V ≈ '+f(4*Math.PI*r**3/3),['Площадь сферы','S = 4πr² ≈ '+f(4*Math.PI*r*r)],['Объём шара','V = Sr/3'])});
geo('box','Параллелепипед','Длина|Ширина|Высота','3|4|5',(a,b,c)=>{positive(a,b,c);return answer('V = '+f(a*b*c),['Площадь основания','ab = '+f(a*b)],['Объём','V = ab · '+f(c)],['Площадь поверхности','2(ab+bc+ac) = '+f(2*(a*b+b*c+a*c))])});
geo('cylinder','Цилиндр и конус','Радиус|Высота','3|7',(r,h)=>{positive(r,h);let v=Math.PI*r*r*h;return answer('V цилиндра ≈ '+f(v),['Основание','S = πr² ≈ '+f(v/h)],['Высота одна и та же','V цилиндра = Sh\nV конуса = Sh/3 ≈ '+f(v/3)])});
geo('line','Две точки на плоскости','x₁|y₁|x₂|y₂','1|3|5|7',(a,b,c,d)=>{
 if(a===c&&b===d)fail('Для прямой нужны две разные точки.');
 let k=(d-b)/(c-a);
 return answer('Расстояние ≈ '+f(Math.hypot(c-a,d-b)),['Применяем теорему Пифагора','d = √((x₂−x₁)² + (y₂−y₁)²)'],['Середина отрезка','('+f((a+c)/2)+'; '+f((b+d)/2)+')'],['Уравнение прямой',a===c?'x = '+f(a):'y = '+f(k)+'x + ('+f(b-a*k)+')'])
});
const seq=(...args)=>add('Числа и ряды',...args);
seq('frac','НОД, НОК и дробь','Числитель|Знаменатель','18|24',(a,b)=>{
 natural(a,1e7);natural(b,1e7);let k=gcd(a,b),x=a,y=b,steps=[];
 while(y){steps.push(f(x)+' = '+f(Math.floor(x/y))+' · '+f(y)+' + '+f(x%y));[x,y]=[y,x%y]}
 return answer(f(a/k)+'/'+f(b/k),['Алгоритм Евклида',steps.join('\n')],['Последний ненулевой остаток','НОД = '+f(k)+'\nНОК = ab/НОД = '+f(a*b/k)],['Делим обе части дроби на НОД',f(a/b)+' = '+f(100*a/b)+'%'])
});
seq('arithmetic','Арифметическая прогрессия','Первый член|Разность d|Номер n','3|4|10',(a,d,n)=>{
 natural(n);let x=a+d*(n-1);return answer('aₙ = '+f(x),['Шагов от первого члена','n − 1 = '+f(n-1)],['Общий член','aₙ = a₁ + d(n−1)'],['Сумма первых '+n+' членов','Sₙ = n(a₁+aₙ)/2 = '+f(n*(a+x)/2)])
});
seq('geometric','Геометрическая прогрессия','Первый член|Знаменатель q|Номер n','2|3|5',(a,q,n)=>{
 natural(n);
 return answer('bₙ = '+f(a*q**(n-1)),['Общий член','bₙ = b₁ · q^(n−1)'],['Сумма первых '+n+' членов',q===1?'Sₙ = n · b₁ = '+f(a*n):'Sₙ = b₁(qⁿ−1)/(q−1) = '+f(a*(q**n-1)/(q-1))])
});
seq('comb','Сочетания и размещения','Всего n|Выбираем k','10|3',(n,k)=>{
 natural(n,170);if(k<0||k>n||!Number.isInteger(k))fail('k должно быть целым от 0 до n.');
 let c=1,a=1;for(let i=1;i<=k;i++){a*=n-i+1;c=c*(n-i+1)/i}
 return answer('C = '+f(Math.round(c)),['Важен порядок','A = n!/(n−k)! = '+f(a)],['Без учёта порядка','C = A/k! = '+f(Math.round(c))])
});
seq('stats','Статистика ряда','Числа через точку с запятой','1; 2; 3; 3; 6',v=>{
 let a=v.slice().sort((x,y)=>x-y),n=a.length,i=Math.floor(n/2),m=a.reduce((x,y)=>x+y,0)/n;
 return answer('Среднее = '+f(m),['Упорядочиваем',a.map(f).join(' · ')],['Делим сумму на '+n,f(m*n)+' / '+n+' = '+f(m)],['Медиана',f(n%2?a[i]:(a[i-1]+a[i])/2)],['Размах и дисперсия','max − min = '+f(a[n-1]-a[0])+'\nΣ(x−μ)² / n = '+f(a.reduce((t,x)=>t+(x-m)**2,0)/n)])
});
seq('angle','Градусы в радианы','Градусы','45',u=>answer(f(u*Math.PI/180)+' рад',['Развёрнутый угол','180° = π рад'],['Умножаем на π/180',M.rational(u/180)+' · π']));
seq('matrix','Матрица 2 × 2','a|b|c|d','2|1|3|4',(a,b,c,d)=>{
 let k=a*d-b*c;return answer('det = '+f(k),['Вычитаем произведения диагоналей','ad − bc = '+f(a*d)+' − '+f(b*c)],['Обратная матрица',k?[d,-b,-c,a].map(x=>M.rational(x/k)).join('  ').split('  ').reduce((s,x,i)=>s+(i===2?'\n':'   ')+x,''):'Не существует, так как det = 0.'])
});
seq('vector','Векторы в пространстве','a через «;»|b через «;»','1;2;3|4;5;6',(a,b)=>{
 if(a.length!==3||b.length!==3)fail('Укажите три координаты каждого вектора.');
 let dot=a.reduce((s,x,i)=>s+x*b[i],0),u=Math.hypot(...a),v=Math.hypot(...b);
 return answer('a · b = '+f(dot),['Складываем произведения координат',a.map((x,i)=>f(x)+' · ('+f(b[i])+')').join(' + ')],['Векторное произведение',a.map((_,i)=>f(a[(i+1)%3]*b[(i+2)%3]-a[(i+2)%3]*b[(i+1)%3])).join('; ')],['Угол между векторами',u*v?'arccos((a · b)/(|a| · |b|)) ≈ '+f(Math.acos(Math.max(-1,Math.min(1,dot/u/v)))*180/Math.PI)+'°':'У нулевого вектора нет направления.'])
});
const word=(...args)=>add('Текстовые задачи',...args);
word('sale','Скидка в магазине','Цена до скидки|Скидка, %','2400|15',(a,p)=>{
 if(a<0||p<0||p>100)fail('Проверьте цену и скидку от 0 до 100%.');
 return answer('К оплате '+f(a-a*p/100),['Вычисляем скидку',f(a)+' · '+f(p)+'/100 = '+f(a*p/100)],['Вычитаем её из цены',f(a)+' − '+f(a*p/100)])
});
word('trip','Путь при постоянной скорости','Скорость, км/ч|Время, ч','65|2.5',(v,t)=>{positive(v,t);return answer(f(v*t)+' км',['Формула пути','s = v · t'],['Часы сокращаются',f(v)+' км/ч · '+f(t)+' ч'])});
word('work','Совместная работа','Время первого, ч|Время второго, ч','6|3',(a,b)=>{positive(a,b);return answer(f(a*b/(a+b))+' ч',['Работа за один час','1/'+f(a)+' + 1/'+f(b)+' = '+M.rational(1/a+1/b)],['Время на всю работу','t = 1/(1/a+1/b)'])});
word('portion','Процент от числа','Процент|Число','12|450',(p,a)=>answer(f(p*a/100),['Переводим проценты в доли',f(p)+'% = '+f(p/100)],['Умножаем на число',f(a)+' · '+f(p/100)]));
word('distance','Перевод длины','Метры','1.75',m=>answer(f(100*m)+' см',['1 м = 100 см',f(m*1000)+' мм'],['1 км = 1000 м',f(m/1000)+' км']));
function topic(id,fields){
 let t=topics[id];if(!t||fields.length!==t.fields.length)fail('Проверьте поля.');
 function num(x){return M.val(M.parse(x))}
 let vals=fields.map(x=>id==='stats'||id==='vector'?x.split(';').map(num):num(x));
 const out=t.fn(...vals);return result(t.title,out.answer,out.steps)
}
function wordProblem(src){
 let text=src.toLowerCase().trim(),n='(\\d+(?:[.,]\\d+)?)',m;
 if((m=text.match(new RegExp('^(?:сколько\\s+(?:будет\\s+)?)?'+n+'\\s*%\\s*от\\s*'+n+'\\s*[?.]?$'))))return topic('portion',m.slice(1));
 if((m=text.match(new RegExp('^'+n+'\\s*км/ч\\s*(?:за\\s+)?'+n+'\\s*(?:ч|час|часа|часов)\\s*[?.]?$'))))return topic('trip',m.slice(1));
 if((m=text.match(new RegExp('^(?:цена\\s+)?'+n+'\\s*(?:₽|рублей|руб\\.)?\\s*,?\\s*скидка\\s*'+n+'\\s*%\\s*[?.]?$'))))return topic('sale',m.slice(1));
 return null
}
Object.assign(M,{topic,topics,wordProblem});
})(typeof self!=='undefined'?self:globalThis);
