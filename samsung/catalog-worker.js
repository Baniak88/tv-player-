importScripts('core.js');
(function(){
  'use strict';
  function json(url,timeout){return new Promise(function(resolve,reject){var xhr=new XMLHttpRequest();xhr.open('GET',url,true);xhr.timeout=timeout||120000;xhr.onload=function(){if(xhr.status<200||xhr.status>=300){reject(new Error('Serwer zwrócił HTTP '+xhr.status+'.'));return;}try{resolve(JSON.parse(xhr.responseText));}catch(e){reject(new Error('Serwer nie zwrócił poprawnych danych.'));}};xhr.onerror=function(){reject(new Error('Nie można połączyć się z serwerem.'));};xhr.ontimeout=function(){reject(new Error('Przekroczono czas odpowiedzi serwera.'));};xhr.send();});}
  function progress(message){postMessage({type:'progress',message:message});}
  // Account check, bouquets and the catalogue are requested together; the catalogue is used only after the login is accepted.
  function xtream(job){var account=job.account,kind=job.section,prefix=kind==='tv'?'live':kind==='movie'?'vod':'series';progress('Sprawdzanie konta…');var login=json(TVCore.api(account)),cats=json(TVCore.api(account,'get_'+prefix+'_categories')),rows=json(TVCore.api(account,kind==='series'?'get_series':'get_'+prefix+'_streams'));cats.catch(function(){});rows.catch(function(){});return login.then(function(auth){if(!auth.user_info||String(auth.user_info.auth)!=='1'||(auth.user_info.status&&auth.user_info.status.toLowerCase()!=='active'))throw new Error('Logowanie odrzucone. Sprawdź dane konta.');var server=auth.server_info||{};account.timezone=server.timezone||'UTC';account.expires=Number(auth.user_info.exp_date)||0;account.connections=Number(auth.user_info.max_connections)||0;account.offset=server.timestamp_now&&server.time_now?Date.parse(server.time_now.replace(' ','T')+'Z')-Number(server.timestamp_now)*1000:0;progress('Pobieranie '+(kind==='tv'?'kanałów TV':kind==='movie'?'filmów':'seriali')+'…');return Promise.all([cats,rows]);}).then(function(parts){return{items:TVCore.catalog(parts[1],parts[0],account,kind),account:account};});}
  // A get.php address belongs to a panel. The panel knows what is a channel, a film or a series, and when it was added; the playlist is the fallback.
  function playlist(job){
    var panel=TVCore.panel(job.account.server),section=job.section||'tv';
    function whole(){return m3u(job).then(function(result){return{account:job.account,catalogs:TVCore.sections(result.items)};});}
    if(!panel)return whole();
    return xtream({account:panel,section:section}).then(function(result){
      if(!result.items.length)throw new Error('Pusta sekcja.');var catalogs={};['timezone','offset','expires','connections'].forEach(function(key){job.account[key]=panel[key];});
      // The playlist's own address form keeps favourites and history valid.
      if(section==='tv')result.items.forEach(function(c){c.url=TVCore.base(panel.server)+encodeURIComponent(panel.user)+'/'+encodeURIComponent(panel.password)+'/'+c.streamId;});
      catalogs[section]=result.items;return{account:job.account,catalogs:catalogs};
    }).catch(whole);
  }
  function m3u(job){var items=[],parser=new TVCore.M3uParser(job.account.server,function(c){items.push(c);}),url=TVCore.http(job.account.server).toString();progress('Pobieranie listy M3U…');
    if(typeof fetch==='function'&&typeof TextDecoder==='function')return fetch(url).then(function(response){if(!response.ok)throw new Error('Serwer zwrócił HTTP '+response.status+'.');if(!response.body||!response.body.getReader)return response.text().then(function(text){parser.push(text,true);return{items:items,account:job.account};});var reader=response.body.getReader(),decoder=new TextDecoder('utf-8');function read(){return reader.read().then(function(part){if(part.done){parser.push(decoder.decode(),true);return{items:items,account:job.account};}parser.push(decoder.decode(part.value,{stream:true}),false);if(items.length%1000<20)progress('Odczytano '+items.length+' pozycji…');return read();});}return read();});
    return new Promise(function(resolve,reject){var xhr=new XMLHttpRequest();xhr.open('GET',url,true);xhr.timeout=300000;xhr.onload=function(){if(xhr.status<200||xhr.status>=300){reject(new Error('Serwer zwrócił HTTP '+xhr.status+'.'));return;}parser.push(xhr.responseText,true);resolve({items:items,account:job.account});};xhr.onerror=function(){reject(new Error('Nie można pobrać listy M3U.'));};xhr.ontimeout=function(){reject(new Error('Przekroczono czas pobierania listy.'));};xhr.send();});
  }
  function guide(job){return TVCore.guide(job,function(url){return json(url,15000);}).then(function(rows){return{programs:rows};});}
  function xmltv(job){
    var now=Date.now()/1000,parser=new TVCore.XmltvParser(job.wanted,now-7*86400,now+3*86400);
    return fetch(TVCore.http(job.url).toString()).then(function(response){
      if(!response.ok)throw new Error('Serwer EPG zwrócił HTTP '+response.status+'.');
      var reader=response.body.getReader(),decoder=new TextDecoder('utf-8');
      return reader.read().then(function(first){
        if(first.done)throw new Error('Serwer EPG zwrócił pusty plik.');
        var source=reader,pending=first.value;
        if(pending[0]===0x1f&&pending[1]===0x8b){
          if(typeof DecompressionStream!=='function')throw new Error('Ten telewizor nie obsługuje plików .gz. Podaj link do pliku .xml.');
          source=new ReadableStream({start:function(out){out.enqueue(first.value);},pull:function(out){return reader.read().then(function(part){if(part.done)out.close();else out.enqueue(part.value);});}}).pipeThrough(new DecompressionStream('gzip')).getReader();pending=null;
        }
        if(pending)parser.push(decoder.decode(pending,{stream:true}));
        function read(){return source.read().then(function(part){if(part.done){parser.push(decoder.decode());return parser.finish();}parser.push(decoder.decode(part.value,{stream:true}));return read();});}
        return read();
      });
    },function(){throw new Error('Nie można pobrać programu XMLTV.');});
  }
  // The channel list with pictures takes the first half per cent of the file; the download stops where the programmes begin.
  function picons(job){
    return fetch(TVCore.http(job.url).toString()).then(function(response){
      if(!response.ok)throw new Error('Serwer picon zwrócił HTTP '+response.status+'.');var reader=response.body.getReader(),decoder=new TextDecoder('utf-8'),text='';
      function read(){return reader.read().then(function(part){if(!part.done)text+=decoder.decode(part.value,{stream:true});var end=text.indexOf('<programme');if(!part.done&&end<0&&text.length<4000000)return read();if(!part.done)reader.cancel().catch(function(){});var map=TVCore.piconIndex(end<0?text:text.slice(0,end));if(!Object.keys(map).length)throw new Error('Plik nie zawiera picon.');return map;});}return read();
    },function(){throw new Error('Nie można pobrać listy picon.');});
  }
  onmessage=function(event){var job=event.data,task;try{if(job.type==='guide')task=guide(job);else if(job.type==='xmltv')task=xmltv(job);else if(job.type==='picons')task=picons(job);else if(job.type==='episodes')task=json(job.channel.url).then(function(data){return{items:TVCore.episodes(data,job.account,job.channel.name),details:TVCore.details(data)};});else task=job.account.type==='m3u'?playlist(job):xtream(job);Promise.resolve(task).then(function(result){postMessage({type:'result',result:result});close();},function(error){postMessage({type:'error',message:error.message||'Nie można wczytać źródła.'});close();});}catch(error){postMessage({type:'error',message:error.message||'Nieprawidłowe źródło.'});close();}};
})();
