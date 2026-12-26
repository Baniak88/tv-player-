(function(root,factory){if(typeof module==='object'&&module.exports)module.exports=factory();else root.TVLog=factory();})(typeof self!=='undefined'?self:this,function(){
  'use strict';
  // Log kept on the television. Addresses, logins and passwords are removed before a line is stored, so a shared log never holds them.
  var LIMIT=500,LENGTH=400,rows=[],level=1,secrets=[],listener=null;
  function two(n){return('0'+n).slice(-2);}
  function stamp(ms){var d=new Date(ms);return d.getFullYear()+'-'+two(d.getMonth()+1)+'-'+two(d.getDate())+' '+two(d.getHours())+':'+two(d.getMinutes())+':'+two(d.getSeconds());}
  function address(url){var path=url.replace(/^[a-z]+:\/\/[^\/?#]*/i,'').replace(/[?#].*$/,''),ext=/\.([a-z0-9]{1,5})$/i.exec(path);return'[adres'+(ext?' .'+ext[1].toLowerCase():'')+']';}
  function clean(value){var text=String(value===undefined||value===null?'':value).replace(/\b[a-z]{3,6}:\/\/[^\s"'<>]+/gi,address);secrets.forEach(function(secret){text=text.split(secret).join('***');});return text.replace(/\s+/g,' ').trim().slice(0,LENGTH);}
  /** Values that must never appear in the log: login, password and server of the current source. */
  function protect(values){var all={};values.forEach(function(value){value=String(value||'');if(value.length<3)return;all[value]=true;try{all[encodeURIComponent(value)]=true;}catch(ignore){}});secrets=Object.keys(all).sort(function(a,b){return b.length-a.length;});rows.forEach(function(row){row.text=clean(row.text);});}
  function add(area,text,error){
    text=clean(text);var last=rows[rows.length-1],now=Date.now();
    if(last&&last.area===area&&last.text===text&&last.error===!!error){last.count=(last.count||1)+1;last.time=now;}else rows.push({time:now,area:area,text:text,error:!!error});
    if(rows.length>LIMIT)rows=rows.slice(-LIMIT);if(listener)listener(!!error);
  }
  function line(row){return stamp(row.time)+'  '+(row.error?'BŁĄD  ':'')+row.area+': '+row.text+(row.count>1?'  (×'+row.count+')':'');}
  return{
    info:function(area,text){if(level>0)add(area,text);},error:function(area,text){if(level>0)add(area,text,true);},detail:function(area,text){if(level>1)add(area,text);},
    level:function(value){if(value!==undefined)level=value;return level;},protect:protect,clean:clean,changed:function(callback){listener=callback;},
    rows:function(){return rows.slice();},lines:function(){return rows.map(line);},restore:function(saved){if(Array.isArray(saved))rows=saved.concat(rows).slice(-LIMIT);},clear:function(){rows=[];},
    report:function(facts){return'OKTV Player · logi diagnostyczne\n'+stamp(Date.now())+'\n\n'+facts.map(function(fact){return fact[0]+': '+clean(fact[1]);}).join('\n')+'\n\n'+(rows.length?rows.map(line).join('\n'):'Brak wpisów.')+'\n';}
  };
});
