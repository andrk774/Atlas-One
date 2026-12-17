/* Exercise the actual field factories without a network or a WebView. */
const vm=require('node:vm'), assert=require('node:assert/strict'), fs=require('node:fs');
const source=fs.readFileSync('app/src/main/assets/studio/studio.js','utf8');
const factory=source.slice(source.indexOf('function add(tag,'),source.indexOf('function openFile('));
function element(tag){
 return {tag,children:[],appendChild(child){this.children.push(child)},setAttribute(k,v){this[k]=v}};
}
const root=element('div'), context={document:{createElement:element},$:()=>root};
vm.runInNewContext(factory,context);
const single=context.field('Проект','Атлас'), multi=context.field('Запрос','a\nb',true);
const select=context.select(['GitHub','GitLab'],1,'Сервис');
assert.equal(single.value,'Атлас');
assert.equal(multi.tag,'textarea');assert.equal(multi.value,'a\nb');
assert.equal(select.selectedIndex,1);assert.equal(select.children[1].textContent,'GitLab');
[single,multi,select].forEach((control,i)=>{
 const row=root.children[i];assert.equal(row.tag,'label');
 assert.equal(row.children[1],control);assert.equal(row.children[0].textContent,control['aria-label']);
});
console.log('PASS: editor form labels, input, multiline, menu and default selection');
