const {test}=require('node:test');
const assert=require('node:assert/strict');
const service=require('../phone-service.js');
const TOKEN='a'.repeat(32),CODE='123456';
async function run(work,lifetime){let idle=0;const server=service.create(()=>idle++,lifetime);await new Promise(r=>server.listen(0,'127.0.0.1',r));const base='http://127.0.0.1:'+server.address().port;
  const post=(path,data,headers)=>fetch(base+path,{method:'POST',body:new URLSearchParams(data).toString(),headers:{'Content-Type':'application/x-www-form-urlencoded',...headers}});
  try{await work({base,post,idle:()=>idle,poll:async()=>(await post('/local/poll',{token:TOKEN})).json()});}finally{server.closeAllConnections();await new Promise(r=>server.close(r));}}
const m3u={code:CODE,type:'m3u',server:'http://provider.example/list.m3u?a=1&b=2'};
test('phone form reaches the TV once and then the session ends',()=>run(async({base,post,poll,idle})=>{
  assert.equal((await post('/local/open',{code:CODE,token:TOKEN})).status,200);
  assert.match(await (await fetch(base+'/')).text(),/Wyślij do telewizora/);assert.deepEqual(await poll(),{state:'waiting'});
  assert.equal((await post('/source',m3u)).status,200);assert.equal((await post('/source',m3u)).status,409);
  assert.deepEqual((await poll()).source,{type:'m3u',server:m3u.server,user:'',password:''});
  await new Promise(r=>setTimeout(r,20));assert.equal(idle(),1);assert.equal((await poll()).state,'expired');assert.equal((await post('/source',m3u)).status,403);
}));
test('invalid data can be corrected and five wrong codes lock the session',()=>run(async({post,poll})=>{
  await post('/local/open',{code:CODE,token:TOKEN});
  for(const bad of [{...m3u,server:'javascript:alert(1)'},{...m3u,server:'http://u:p@example.com/'},{code:CODE,type:'xtream',server:'http://example.com',user:'',password:''}])assert.equal((await post('/source',bad)).status,400);
  for(let i=0;i<5;i++)assert.equal((await post('/source',{...m3u,code:'000000'})).status,403);
  assert.equal((await post('/source',m3u)).status,403);assert.equal((await poll()).state,'locked');
}));
test('rejects foreign origins, unknown tokens and oversized requests',()=>run(async({post})=>{
  await post('/local/open',{code:CODE,token:TOKEN});
  assert.equal((await post('/source',m3u,{Origin:'http://evil.example'})).status,403);
  assert.equal((await post('/local/poll',{token:'b'.repeat(32)})).status,404);
  assert.equal((await post('/source',{...m3u,server:'http://e.com/'+'x'.repeat(20000)})).status,413);
}));
test('rejects DNS rebinding hosts',()=>run(async({base})=>{
  const status=await new Promise(r=>require('node:http').get(base,{headers:{Host:'evil.example:80'}},x=>{x.resume();r(x.statusCode);}));assert.equal(status,403);
}));
test('unused session expires',()=>run(async({post,poll,idle})=>{await post('/local/open',{code:CODE,token:TOKEN});await new Promise(r=>setTimeout(r,120));assert.equal(idle(),1);assert.equal((await poll()).state,'expired');},60));
test('a log is shown only with the code and never mixes with adding a source',()=>run(async({base,post,poll})=>{
  await post('/local/open',{code:CODE,token:TOKEN,log:'<b>wpis</b> '+'x'.repeat(50000)});assert.match(await (await fetch(base+'/')).text(),/Pokaż logi/);assert.equal((await post('/source',m3u)).status,403);
  assert.equal((await fetch(base+'/log?code=000000')).status,403);assert.deepEqual(await poll(),{state:'waiting'});
  const page=await (await fetch(base+'/log?code='+CODE)).text();assert.match(page,/&lt;b&gt;wpis/);assert.deepEqual(await poll(),{state:'waiting',seen:true});
  const file=await fetch(base+'/log.txt?code='+CODE);assert.match(file.headers.get('content-disposition'),/oktv-logi\.txt/);assert.match(await file.text(),/<b>wpis<\/b> x+$/);
  for(let i=0;i<4;i++)await fetch(base+'/log?code=111111');assert.equal((await fetch(base+'/log?code='+CODE)).status,403);assert.equal((await poll()).state,'locked');
}));
