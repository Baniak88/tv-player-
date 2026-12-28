(function(){
  'use strict';
  // Client of phone-service.js: starts the TV service, opens one pairing session and waits for the phone.
  var ADDRESS='http://127.0.0.1:38917/local/';
  function encode(data){return Object.keys(data).map(function(k){return encodeURIComponent(k)+'='+encodeURIComponent(data[k]);}).join('&');}
  function call(path,data){return new Promise(function(resolve,reject){var xhr=new XMLHttpRequest();xhr.open('POST',ADDRESS+path,true);xhr.timeout=3000;xhr.onload=function(){var value;try{value=JSON.parse(xhr.responseText);}catch(e){reject(e);return;}resolve(value);};xhr.onerror=xhr.ontimeout=function(){reject(new Error('service'));};xhr.send(encode(data));});}
  function random(length){var bytes=new Uint8Array(length),out='';crypto.getRandomValues(bytes);for(var i=0;i<length;i++)out+=(bytes[i]%36).toString(36);return out;}
  function code(){var value=new Uint32Array(1);crypto.getRandomValues(value);return('00000'+value[0]%1000000).slice(-6);}
  function wait(ms){return new Promise(function(resolve){setTimeout(resolve,ms);});}
  function launch(){return new Promise(function(resolve,reject){try{var id=tizen.application.getCurrentApplication().appInfo.packageId+'.PhoneService';tizen.application.launchAppControl(new tizen.ApplicationControl('http://tizen.org/appcontrol/operation/service'),id,resolve,reject);}catch(error){reject(error);}});}
  function tvAddress(){try{return webapis.network.getIp()||'';}catch(ignore){return'';}}
  /** callbacks: ready({url,link,code}), received(source), seen(), ended(reason). With a log the phone reads it instead of sending a source. Returns a function that cancels the session. */
  function start(callbacks,log){
    var stopped=false,opened=false,session={code:code(),token:random(32)},deadline=Date.now()+300000,noticed=false;if(log)session.log=log;
    function end(reason){if(stopped)return;stopped=true;callbacks.ended(reason);}
    function open(attempt){return call('open',session).then(function(value){if(!value.port)throw new Error('service');return value;}).catch(function(error){if(stopped||attempt>=20)throw error;return wait(500).then(function(){return open(attempt+1);});});}
    function close(){call('close',{token:session.token}).catch(function(){});}
    function poll(failures){if(stopped)return;if(Date.now()>deadline){close();end('expired');return;}call('poll',{token:session.token}).then(function(value){if(stopped)return;if(value.state==='received'){stopped=true;callbacks.received(value.source);}else if(value.state==='waiting'){if(value.seen&&!noticed){noticed=true;callbacks.seen();}if(value.seen)deadline=Math.max(deadline,Date.now()+60000);wait(1000).then(function(){poll(0);});}else{if(value.state==='locked')close();end(value.state);}},function(){if(failures>=5)end('service');else wait(1000).then(function(){poll(failures+1);});});}
    launch().then(function(){return open(0);}).then(function(value){opened=true;if(stopped){close();return;}var ip=tvAddress(),known=value.addresses||[];if(!ip||ip==='0.0.0.0'||ip==='127.0.0.1')ip=known[0];if(!ip){close();end('network');return;}deadline=Date.now()+300000;var home='http://'+ip+':'+value.port+'/';callbacks.ready({url:home,link:log?home+'log?code='+session.code:home,code:session.code});poll(0);}).catch(function(){end('service');});
    return function(){if(stopped)return;stopped=true;if(opened)close();};
  }
  window.TVPhone={start:start};
})();
