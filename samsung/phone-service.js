'use strict';
// Runs in the TV's Node-based web service. It listens only while a pairing dialog is open
// and never serves stored account data. ES5 only: older Tizen releases ship an old Node.
var http=require('http'),os=require('os'),querystring=require('querystring');
var PORT=38917,LIFETIME=300000,MAX_BODY=16384;
// Same form look as the Fire TV and Android TV app.
var STYLE=':root{color-scheme:dark}*{box-sizing:border-box}body{font:17px/1.5 system-ui,sans-serif;min-height:100vh;margin:0;padding:28px 20px 40px;color:#f4f6f7;background:linear-gradient(180deg,#24373d,#131c1f 320px,#0a0d0f 640px) no-repeat #0a0d0f}main{max-width:460px;margin:auto}.brand{font-size:22px}.brand i{font-style:normal;color:#ffc21a}h1{font-size:28px;line-height:1.2;margin:22px 0 8px}p{color:#b4c0c5;margin:0 0 20px}form{padding:4px 20px 22px;border-radius:22px;background:rgba(160,192,202,.12);border:1px solid rgba(255,255,255,.14)}label{display:block;margin:18px 0 6px;color:#d3dbde;font-size:15px}input,select,button{font:inherit;width:100%;min-height:52px;padding:12px 16px;border-radius:14px;border:1px solid rgba(255,255,255,.22);background:#10181b;color:#fff}input:focus,select:focus,button:focus{outline:3px solid #fff;outline-offset:1px}.code{font-size:26px;letter-spacing:.3em;text-align:center}button{margin-top:26px;border:0;border-radius:26px;background:#ffc21a;color:#15181a;font-weight:700}.note{margin:20px 4px 0;font-size:14px}[hidden]{display:none}';
var FORM='<!doctype html><html lang="pl"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>Dodaj listę do TV</title><style>'+
  STYLE+'</style>'+
  '<main><b class="brand"><i>OK</i>TV</b><h1>Dodaj listę do telewizora</h1><p>Wpisz kod z telewizora i dane od dostawcy. Telefon i TV muszą być w tej samej sieci.</p>'+
  '<form method="post" action="/source" autocomplete="off"><label for="code">Kod z telewizora</label><input id="code" class="code" name="code" inputmode="numeric" pattern="[0-9]{6}" maxlength="6" required>'+
  '<label for="type">Rodzaj źródła</label><select id="type" name="type"><option value="m3u">Link do listy M3U</option><option value="xtream">Konto Xtream (serwer, login, hasło)</option></select>'+
  '<label for="server">Link M3U lub adres serwera</label><input id="server" name="server" type="url" placeholder="http://" autocapitalize="none" spellcheck="false" maxlength="8192" required>'+
  '<div id="account"><label for="user">Login</label><input id="user" name="user" autocapitalize="none" spellcheck="false" maxlength="512"><label for="password">Hasło</label><input id="password" name="password" type="password" maxlength="512"></div>'+
  '<button>Wyślij do telewizora</button></form><p class="note">Dane trafiają bezpośrednio do TV przez lokalne HTTP. Korzystaj z zaufanej sieci domowej.</p></main>'+
  '<script>var t=document.getElementById("type");function show(){var x=t.value==="xtream";document.getElementById("account").hidden=!x;["user","password"].forEach(function(id){document.getElementById(id).required=x;});}t.addEventListener("change",show);window.addEventListener("pageshow",show);show();</script></html>';
function page(text){return '<!doctype html><html lang="pl"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>OKTV Player</title><style>'+STYLE+'</style><main><b class="brand"><i>OK</i>TV</b><h1>'+text+'</h1></main>';}
function local(request){var ip=request.socket.remoteAddress||'';return ip==='127.0.0.1'||ip==='::1'||ip==='::ffff:127.0.0.1';}
function addresses(){var found=[],all;try{all=os.networkInterfaces();}catch(ignore){return found;}Object.keys(all).forEach(function(name){all[name].forEach(function(item){if((item.family==='IPv4'||item.family===4)&&!item.internal&&/^(10\.|192\.168\.|172\.(1[6-9]|2\d|3[01])\.)/.test(item.address)){if(/^(eth|wlan|en|wl|ra)/.test(name))found.unshift(item.address);else found.push(item.address);}});});return found;}
function create(onIdle,lifetime){
  var session=null,timer=null,server;
  function finish(){session=null;clearTimeout(timer);if(onIdle)onIdle();}
  function arm(){clearTimeout(timer);timer=setTimeout(finish,lifetime||LIFETIME);}
  function phone(response,status,html){var body=Buffer.from(html,'utf8');response.writeHead(status,{'Content-Type':'text/html; charset=utf-8','Content-Length':body.length,'Cache-Control':'no-store','Connection':'close','X-Content-Type-Options':'nosniff','Referrer-Policy':'same-origin','Content-Security-Policy':"default-src 'none'; style-src 'unsafe-inline'; script-src 'unsafe-inline'; form-action 'self'; frame-ancestors 'none'"});response.end(body);}
  function app(response,status,value){response.writeHead(status,{'Content-Type':'application/json; charset=utf-8','Cache-Control':'no-store','Connection':'close','Access-Control-Allow-Origin':'*'});response.end(JSON.stringify(value),status===200&&value.last?finish:undefined);}
  function body(request,response,done){var parts=[],size=0,over=false;request.on('data',function(part){size+=part.length;if(size>MAX_BODY){if(!over){over=true;phone(response,413,page('Za duże żądanie.'));}return;}parts.push(part);});request.on('end',function(){if(!over)done(querystring.parse(Buffer.concat(parts).toString('utf8')));});}
  function appRequest(path,data,response){
    if(path==='/local/open'){if(!/^\d{6}$/.test(data.code)||!/^[a-z0-9]{16,}$/i.test(data.token)){app(response,400,{error:'session'});return;}session={code:data.code,token:data.token,failures:0,source:null};arm();app(response,200,{addresses:addresses(),port:server.address().port});return;}
    if(!session||data.token!==session.token){app(response,404,{state:'expired'});return;}
    if(path==='/local/close'){app(response,200,{state:'closed',last:true});return;}
    if(path==='/local/poll'){if(session.source)app(response,200,{state:'received',source:session.source,last:true});else app(response,200,{state:session.failures>=5?'locked':'waiting'});return;}
    app(response,404,{error:'path'});
  }
  function submit(data,response){
    var type=String(data.type||''),address=String(data.server||'').trim(),user=String(data.user||'').trim(),password=String(data.password||'');
    if(!session||session.failures>=5){phone(response,403,page('Kod wygasł lub został zablokowany. Otwórz „Dodaj listę z telefonu” ponownie na telewizorze.'));return;}
    if(String(data.code)!==session.code){session.failures++;phone(response,403,page('Nieprawidłowy kod. Wróć i sprawdź kod na telewizorze.'));return;}
    if(!/^https?:\/\/[^\s\/@]+(\/\S*)?$/i.test(address)&&!/^https?:\/\/[^\s\/@?]+\?\S*$/i.test(address)){phone(response,400,page('Podaj adres zaczynający się od http:// lub https://. Wróć i popraw dane.'));return;}
    if((type!=='m3u'&&type!=='xtream')||(type==='xtream'&&(!user||!password))){phone(response,400,page('Wpisz login i hasło. Wróć i popraw dane.'));return;}
    if(session.source){phone(response,409,page('Dane zostały już przekazane do telewizora.'));return;}
    session.source={type:type,server:address,user:type==='xtream'?user:'',password:type==='xtream'?password:''};
    phone(response,200,page('Dane przekazane. Sprawdź postęp pobierania na telewizorze. Możesz zamknąć tę stronę.'));
  }
  server=http.createServer(function(request,response){
    var path=request.url.split('?')[0],host=request.headers.host||'';
    // A numeric host blocks DNS rebinding from pages opened on another device.
    if(!/^\d{1,3}(\.\d{1,3}){3}:\d+$/.test(host)){phone(response,403,page('Otwórz adres wyświetlony na telewizorze.'));return;}
    if(path.indexOf('/local/')===0){if(!local(request)||request.method!=='POST'){phone(response,403,page('Brak dostępu.'));return;}body(request,response,function(data){appRequest(path,data,response);});return;}
    if(request.method==='GET'&&path==='/'){phone(response,200,session?FORM:page('Kod wygasł. Otwórz „Dodaj listę z telefonu” ponownie na telewizorze.'));return;}
    if(request.method==='POST'&&path==='/source'){var origin=request.headers.origin;if(origin&&origin!=='http://'+host){phone(response,403,page('Otwórz formularz bezpośrednio z adresu telewizora.'));return;}body(request,response,function(data){submit(data,response);});return;}
    phone(response,404,page('Nie znaleziono strony.'));
  });
  server.setTimeout(10000);
  server.on('close',function(){session=null;clearTimeout(timer);});
  arm();
  return server;
}
var running=null;
function start(){
  if(running)return;
  running=create(function(){var old=running;running=null;if(old)old.close();try{tizen.application.getCurrentApplication().exit();}catch(ignore){}});
  running.on('error',function(){running=null;});
  running.listen(PORT,'0.0.0.0');
}
module.exports={onStart:start,onRequest:start,onExit:function(){if(running){running.close();running=null;}},create:create,PORT:PORT};
