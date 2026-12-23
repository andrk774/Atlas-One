// Run with node tests/math/engine.test.js. No npm dependencies.
'use strict';
const fs=require('fs'),vm=require('vm'),path=require('path'),assert=require('assert/strict');
const root=path.resolve(__dirname,'../../app/src/main/assets/math');
const ctx={};ctx.self=ctx;vm.createContext(ctx);
for(const asset of ['nerdamer.min','engine','topics','symbolic','glyphs','scan']){
 vm.runInContext(fs.readFileSync(path.join(root,asset+'.js'),'utf8'),ctx,{filename:asset+'.js'})
}
const M=ctx.AtlasMath;
let tests=0;
function test(name,run){
 try{run();tests++;console.log('PASS',name)}
 catch(e){console.error('FAIL',name,e.message);process.exitCode=1}
}
for(const [s,expected] of [
 ['x² − 3x − 4 = 0','x₁ = -1, x₂ = 4'],['2x+3=7','x = 2'],['3(x-1)=x+3','x = 3'],
 ['(1/10+2/10)x=0.3x','Любое действительное число'],['x=x','Любое действительное число'],['x=x+1','Нет решений'],['x^2+1=0','Нет действительных корней'],
 ['x²=0','x = 0'],['0,1+0,2=0,3','Верно'],['-2^2','-4'],['2^-1','1/2 ≈ 0,5'],
 ['2^3^2','512'],['sqrt(9)+5!','123'],['√(3²+4²)','5'],['2(3+4)','14'],
 ['1/6 + 1/4','5/12'],['1/2-3/4','-1/4'],['12 1/3 + 2/3','13'],
 ['2x+y=7\nx-y=2','x = 3, y = 1'],['x+y+z=6;x-y=-1;z=3','x = 1, y = 2, z = 3'],
 ['x-y=1;2x-2y=3','Нет решений'],['x-y=1;2x-2y=2','Бесконечно много решений'],
 ['2^x=32','x = 5'],['abs(x-1)=3','x = 4  или  x = -2'],['log(x)=2','x = 100'],
 ['sqrt(3x+1)=4','x = 5'],['sqrt(x)=-1','Нет действительных решений'],['-2x<=10','x >= -5'],
 ['2 < 3x + 2 ≤ 8','x ∈ (0; 2]'],['1<=-x<3','x ∈ (-3; -1]'],['x²-4≤0','x ∈ [-2; 2]'],
 ['x²>0','x ∈ ℝ \\ {0}'],['x²<0','x ∈ ∅'],['5%*200','10'],['sin(30)','1/2 ≈ 0,5'],['cos(180)','-1'],
 ['ln(e)','1'],['3.5e2','350'],['0!','1']
])test(s.replace(/\n/g,';'),()=>assert.equal(M.compute(s,true).answer,expected));
for(const s of ['1/0','sqrt(-1)','0^0','171!','2.3.1','ln(-3)','tan(90)','x/0=1','2x+y=2;x*y=3','x==0','alert(1)','1;eval(2)','x'.repeat(361),'('.repeat(40)+'1'+')'.repeat(40),'2**5','constructor(0)','1e999','0/0']){
 test('reject '+s.slice(0,20),()=>assert.throws(()=>M.compute(s,true)))
}
for(let root=-7;root<8;root++){
 test('family roots '+root,()=>{
  for(let other=root+1;other<=8;other++){
   let a=M.compute('(x-('+root+'))(x-('+other+'))=0');
   assert.equal(a.answer,'x₁ = '+root+', x₂ = '+other);assert.equal(a.methods.length,2)
  }
 })
}
for(let [key,t] of Object.entries(M.topics))test(key,()=>{
 let r=M.topic(key,t.values);
 assert.ok(r.steps.length>=2);assert.ok(r.answer&&!/NaN|undefined|Infinity/.test(r.answer))
});
for(let [k,vals] of [['triangle',['1','2','4']],['frac',['3','0']],['vector',['1;2','3;4']],['circle',['3','365']],['sale',['900','120']]])test(k+' ranges',()=>assert.throws(()=>M.topic(k,vals)));
test('area triangle',()=>assert.equal(M.topic('right',['3','4']).answer,'c = 5,  S = 6'));
test('statistics',()=>assert.equal(M.topic('stats',['1;2;3']).answer,'Среднее = 2'));
for(let [msg,ans] of [['10% от 120','12'],['Цена 800 скидка 20%','К оплате 640'],['60 км/ч за 2 часа','120 км']])test(msg,()=>assert.equal(M.wordProblem(msg).answer,ans));
for(let [op,src,expected,a='0',b='2'] of [
 ['diff','x^3+sin(x)','3*x^2+cos(x)'],['integral','x²','(1/3)*x^3 + C'],['area','x²','8/3'],
 ['limit','sin(x)/x','1'],['tangent','x^2','y = 4 + (4) · (x − 2)','2'],['factor','x²−1','(-1+x)*(1+x)'],
 ['expand','(x-1)^3','-1-3*x^2+3*x+x^3'],['simple','(x²-1)/(x-1)','1+x'],
 ['complex','(2+3i)*(1-i)','5+i'],['complex','(1+i)/(2-i)','(3/5)*i+1/5'],['roots','x^3-x=0','x ≈ 0 ; 1 ; -1']
])test(op+' '+src,()=>assert.equal(ctx.symbolic({op,src,a,b}).answer,expected));
for(const [op,src] of [['diff','x^(2^100)'],['area','1/(x-1/3)'],['limit','1/x'],['roots','2=5'],['diff','globalThis()']]){
 test('reject '+op+' '+src,()=>assert.throws(()=>ctx.symbolic({op,src,a:'0',b:'2'})))
}
test('Blank scan',()=>assert.throws(()=>ctx.readEquation(new Uint8Array(100*80*4),100,80)));
// 0.35.1 regression cases, including mistakes previously shown as plausible answers.
for(const [src,expected] of [
 ['√9+√16','7'],['√x=3','x = 9'],['πx','y = 3,14159265359x'],['9 ≥ x > 3','x ∈ (3; 9]'],
 ['7 > -2x + 1 ≥ 3','x ∈ (-3; -1]'],['-1 1/2 + 1/2','-1'],['1 1/2 + 2 1/3','23/6 ≈ 3,83333333333'],
 ['123456789012345','123456789012345'],['123456789012345.6','123456789012345,6'],['1e15+1','1000000000000001'],
 ['1e15+1=1e15','Неверно'],['sin(1e-16)','1e-16'],['tan(45°)','1'],['y=exp(2)','y = 7,38905609893'],
 ['1e-16*x+y=2;y=1','x = 10000000000000000, y = 1'],['1/(2x-2)','y = (1÷((2·x)-2))']
])test('regression '+src,()=>assert.equal(M.compute(src).answer,expected));
for(const src of ['1 2+3','1 1/2 1/2','1.2 1/2','x/0','1/(x-x)','1/0*x','1/(x^2-x*x)',
 '1e-200^2','1e15^2+1-1e15^2','(x-1)^2=1e-16','(x-1)^2=1e-20','1e-180*x^2+1e-180*x-2e-180=0']){
 test('invalid or loss of precision '+src,()=>assert.throws(()=>M.compute(src)))
}
for(const [op,src,a='0',b='3'] of [
 ['area','tan(x)'],['area','cot(x)','0.1','3.5'],['area','tan(x)','3','0'],['area','1/(2x-1)'],
 ['area','1/(x-0.7)^2'],['area','sqrt((x-0.2)^2-0.000001)'],['area','ln((x-0.2)^2-0.000001)'],
 ['limit','floor(x)'],['limit','abs(x)/x'],['limit','sqrt(x)'],['tangent','abs(x)'],['tangent','sqrt(x)'],
 ['diff','x^(50+60)'],['expand','(x^100)^100'],['diff','x^100!']
])test('guard '+op+' '+src+' '+a,()=>assert.throws(()=>vm.runInContext('symbolic('+JSON.stringify({op,src,a,b})+')',ctx,{timeout:2000}),e=>!e.message.includes('timed out')&&/[А-Яа-я]/.test(e.message)));
for(const [op,src,expected,a='0',b='π'] of [
 ['area','sin(x)','2'],['area','sin(x)','-2','π','0'],['area','abs(x)','5/2','-1','2'],
 ['area','sqrt(x)','16/3','0','4'],['integral','1/x','ln(|x|) + C'],['diff','log(x)','ln(10)^(-1)*x^(-1)'],
 ['limit','(1-cos(x))/x^2','1/2'],['tangent','x^3','y = 8 + (12) · (x − 2)','2']
])test('check '+op+' '+src+' '+a,()=>assert.equal(ctx.symbolic({op,src,a,b}).answer,expected));
test('invalid photo data',()=>assert.throws(()=>ctx.readEquation(new Uint8Array(4),100,80)));
test('1800-square photo can be processed',()=>assert.throws(()=>ctx.readEquation(new Uint8Array(1800*1800*4),1800,1800),/Выделите/));
console.log('PASSED',tests);
