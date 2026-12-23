global.self=global;require('../../app/src/main/assets/math/engine.js');const M=AtlasMath;
// Generate equations whose solutions are known by construction.
let tested=0,wrong=0;
function verify(src,answer) {
 tested++;let actual;
 try {actual=M.compute(src).answer}
 catch(e){actual=e.message}
 if(answer!==actual&&wrong++<6)console.log('failure',src,answer,actual)
}
for(let i=-12;i<=12;i++){
 for(let a=-8;a<=8;a++){
  if(a===0)continue
  for(let b=-5;b<=5;b++){
   verify(a+'x+('+b+')='+(a*i+b),'x = '+i);
   verify(a+'x+('+b+')<='+(a*i+b),'x '+(a>0?'<=':'>=')+' '+i);
   let j=b,p=a,q=b,r=b+1,d=a-b;
   if(p*d-q*r===0)continue;
   verify(p+'x+'+q+'y='+(p*i+q*j)+';'+r+'x+'+d+'y='+(r*i+d*j),'x = '+i+', y = '+j)
  }
 }
}
console.log(tested+' examples, '+wrong+' mismatch(es)')
if(wrong||tested!==13075)process.exitCode=1;
