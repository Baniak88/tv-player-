(function(){
  'use strict';
  var database,key,tails={},waiting={};
  function open(){if(database)return Promise.resolve(database);return new Promise(function(resolve,reject){var request=indexedDB.open('tv-player-samsung',1);request.onupgradeneeded=function(){request.result.createObjectStore('data');};request.onsuccess=function(){database=request.result;resolve(database);};request.onerror=function(){reject(new Error('Nie można otworzyć pamięci telewizora.'));};});}
  function get(name){return open().then(function(db){return new Promise(function(resolve,reject){var request=db.transaction('data').objectStore('data').get(name);request.onsuccess=function(){resolve(request.result);};request.onerror=reject;});});}
  function put(name,value){return open().then(function(db){return new Promise(function(resolve,reject){var tx=db.transaction('data','readwrite');tx.objectStore('data').put(value,name);tx.oncomplete=resolve;tx.onerror=reject;tx.onabort=reject;});});}
  function secret(){if(key)return Promise.resolve(key);if(!window.crypto||!crypto.subtle) return Promise.reject(new Error('Ten model nie udostępnia szyfrowanej pamięci. Źródło pozostanie aktywne tylko do zamknięcia aplikacji.'));return get('key').then(function(saved){if(saved){key=saved;return key;}return crypto.subtle.generateKey({name:'AES-GCM',length:256},false,['encrypt','decrypt']).then(function(created){key=created;return put('key',key).then(function(){return key;});});});}
  function codec(job){return new Promise(function(resolve,reject){var worker=new Worker('codec-worker.js');worker.onmessage=function(event){worker.terminate();if(event.data.error)reject(new Error(event.data.error));else resolve(event.data);};worker.onerror=function(){worker.terminate();reject(new Error('Nie można przetworzyć biblioteki.'));};if(job.bytes)worker.postMessage(job,[job.bytes]);else worker.postMessage(job);});}
  /** One write per entry at a time, in the order of the calls; of several waiting ones only the newest matters. */
  function save(name,value){
    var job=waiting[name];if(job){job.value=value;return job.done;}job=waiting[name]={value:value};
    job.done=(tails[name]||Promise.resolve()).then(function(){delete waiting[name];return write(name,job.value);});tails[name]=job.done.catch(function(){});return job.done;
  }
  function settled(){return Promise.all(Object.keys(tails).map(function(name){return tails[name];}));}
  function write(name,value){return secret().then(function(key){var iv=crypto.getRandomValues(new Uint8Array(12));return codec({type:'encode',value:value}).then(function(plain){return crypto.subtle.encrypt({name:'AES-GCM',iv:iv},key,plain.bytes);}).then(function(cipher){return put(name,{iv:iv,cipher:cipher});});});}
  function load(name){return get(name).then(function(value){if(!value)return null;return secret().then(function(key){return crypto.subtle.decrypt({name:'AES-GCM',iv:value.iv},key,value.cipher);}).then(function(plain){return codec({type:'decode',bytes:plain});}).then(function(decoded){return decoded.value;});});}
  function clear(){return settled().then(open).then(function(db){return new Promise(function(resolve,reject){var tx=db.transaction('data','readwrite');tx.objectStore('data').clear();tx.oncomplete=function(){key=null;resolve();};tx.onerror=reject;});});}
  window.TVStorage={save:save,load:load,clear:clear};
})();
