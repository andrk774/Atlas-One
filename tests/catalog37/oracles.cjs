// Optional development references only. No user input, external calls or eval.
'use strict';
const assert=require('node:assert/strict');
(async()=>{
const {ComputeEngine}=await import(require.resolve('@cortex-js/compute-engine').replace('compute-engine.min.umd.js','compute-engine.min.esm.js'));
const math=require('mathjs');
const ce=new ComputeEngine();
global.self=global;
require('../../app/src/main/assets/math/engine.js');
require('../../app/src/main/assets/math/topics.js');
const M=global.AtlasMath;
let exact=0, numeric=0, symbolic=0;
const result=s=>M.compute(s,true).answer.split(' ≈ ')[0];
for(let i=-9;i<=9;i++)for(let j=1;j<=9;j++){
 const q=math.add(math.fraction(i,j),math.fraction(1,6));
 assert.equal(result('('+i+')/'+j+'+1/6'),q.toFraction());exact++;
 const det=math.det([[i,j],[3,7]]);
 assert.equal(M.topic('matrix',[i,j,3,7].map(String)).answer,'det = '+det);numeric++;
}
for(let x of [.5,1,1.75,30,240]){
 const converted=math.unit(x,'m').toNumber('cm');
 const got=parseFloat(M.topic('distance',[String(x)]).answer.replace(',','.'));
 assert.ok(Math.abs(got-converted)<1e-9);numeric++;
}
for(let i=-10;i<=10;i++){
 const answer=result('3x+('+i+')=7');
 const root=answer.slice(4);
 assert.match(root,/^-?\d+(?:\/\d+)?$/);
 const [n,d]=root.split('/').map(Number);
 const x=d?['Rational',n,d]:n;
 const lhs=ce.box(['Add',['Multiply',3,x],i]).evaluate();
 assert.equal(lhs.isEqual(ce.number(7)),true);symbolic++;
}
for(const bad of ['1/0','0/0','ln(0)','sqrt(-1)','x/0=3'])assert.throws(()=>result(bad));
assert.equal(result('sqrt(x)=-1'),'Нет действительных решений');
assert.equal(result('sqrt(3x+1)=4'),'x = 5');
console.log({exact,numeric,symbolic,domain:7});
})().catch(e=>{console.error(e);process.exitCode=1})
