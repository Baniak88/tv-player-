(function(){
  'use strict';
  var C=TVCore,L=TVLog,screen=document.getElementById('screen'),status=document.getElementById('status'),modal=document.getElementById('modal'),dialog=document.getElementById('dialog');
  var state={account:null,section:'tv',home:true,catalogs:{},items:[],groups:[],group:'',query:'',favorites:{},progress:{},onlyFavorites:false,sort:{},series:null,places:{},movie:null,recent:[],loading:false,playing:null,preview:null},focusBeforeModal,loadWorker,guideCache={},guideQueue=[],guideBusy=0,playerToken=0,hideTimer,returnFocus,modalToken=0,preparing=false,pendingPlay=null,modalBack=null,cancelPairing=null,sorted={},feed=null,failed=false,lastLive='',liveCard=null,barGuide=null,strip={rows:[],start:0,first:0,url:''},movieCache={},NEW='\u0001new',FRESH=12*3600000,snapshot={},loads={},retryAt=0,listing=null,grouped=null,newestCache=null,homePlace=null,homeTab='',tabNow='',homeLow=null,tabTimer,homeStale=false,homeWaiting=false,artBusy=0,artQueue=[],logTimer,streamStats=null,recovery={tries:0},piconMap=null,piconLoad=null,piconRetry=0,worldLoad=null,slowHosts={},browseTimer,twins=null,scope=null,tongues=null,found=null,look={query:'',section:'movie',from:'home',place:null},held={code:0,times:0,last:0},gridOnly=false,episodeList=null,stage=null,drawer=null,zapList=null,inBar=false,drawerPool=null,seat='',chosen='',steadyFailed={},steadyWorks=false,marksRow=null,flashTimer,cueTimer,cuesOn=false,picked={url:'',audio:'',text:'',due:false},deadLogos={},PREVIEW=[[true,'Włączony'],[false,'Wyłączony']],PICONSET=[[true,'Dopasowane i od dostawcy'],[false,'Tylko od dostawcy']];
  var VERSION='2.18.1',PUBLIC_EPG='https://epg.ovh/pl.xml',PICONS='https://epg.ovh/pl.xml',settings={stable:false,switching:true,display:'PLAYER_DISPLAY_MODE_LETTER_BOX',titles:{},view:{},epg:'',preview:true,start:'films',log:1,picons:true,lang:{},searches:[],tracks:{}};
  var DISPLAY=[['PLAYER_DISPLAY_MODE_LETTER_BOX','Zachowaj proporcje'],['PLAYER_DISPLAY_MODE_AUTO_ASPECT_RATIO','Automatycznie'],['PLAYER_DISPLAY_MODE_FULL_SCREEN','Wypełnij ekran']],STRIP=8,START=[['films','Nowe filmy'],['tv','Telewizja na żywo']],STABLE=[[false,'Wyłączony'],[true,'Włączony']],SWITCHING=[[true,'Automatyczna'],[false,'Wyłączona']],TITLES=[['provider','Kolejność dostawcy'],['added','Ostatnio dodane'],['az','Tytuł A–Z'],['za','Tytuł Z–A'],['year','Rok: najnowsze'],['rating','Ocena: najwyższa']],SHORT={added:'najnowsze',az:'A–Z',za:'Z–A',year:'rok',rating:'ocena'},TONGUES={PL:'Polska',EN:'Angielski',UK:'Wielka Brytania',US:'USA',DE:'Niemcy',FR:'Francja',ES:'Hiszpania',IT:'Włochy',NL:'Holandia',PT:'Portugalia',TR:'Turcja',RU:'Rosja',UA:'Ukraina',SE:'Szwecja',NO:'Norwegia',DK:'Dania',FI:'Finlandia',CZ:'Czechy',SK:'Słowacja',RO:'Rumunia',GR:'Grecja',AR:'Arabski',IN:'Indie',BR:'Brazylia',CA:'Kanada','-':'Bez oznaczenia'},BOUQUETS=[['provider','Kolejność dostawcy'],['az','Nazwa A–Z'],['za','Nazwa Z–A'],['count','Najwięcej pozycji']],LOGS=[[1,'Podstawowe'],[2,'Szczegółowe'],[0,'Wyłączone']],VIEWS=[['grid','Siatka plakatów'],['list','Lista']];
  function el(tag,text,cls){var n=document.createElement(tag);if(text!==undefined)n.textContent=text;if(cls)n.className=cls;return n;}
  function button(text,action,cls){var b=el('button',text,cls);b.type='button';b.addEventListener('click',action);return b;}
  /* Line icons drawn as SVG: emoji and box glyphs differ between Tizen versions. */
  var ICONS={following:'M5 5v14l10-7zM19 5v14',previous:'M19 5v14L9 12zM5 5v14',phone:'M7.5 3.5h9v17h-9zM11 17.7h2',refresh:'M18.8 8.8A7.6 7.6 0 1 0 19.6 13M19.5 4.5v4.6h-4.6',settings:'M4 7h9M17 7h3M4 17h3M11 17h9M15 5a2 2 0 1 0 0 4 2 2 0 0 0 0-4zM9 15a2 2 0 1 0 0 4 2 2 0 0 0 0-4z',home:'M3 10L12 3l9 7v10H15v-7H9v7H3Z',pause:'M8.5 5v14M15.5 5v14',play:'M7 4.5v15l13-7.5z',close:'M5 5l14 14M19 5L5 19',saved:'M5 3h14v18l-7-5-7 5z',next:'M9 6l6 6-6 6',search:'M10.5 4a6.5 6.5 0 1 1 0 13 6.5 6.5 0 0 1 0-13zM15.5 15.5 20.5 20.5',star:'M12 3.8l2.5 5.3 5.8.7-4.3 4 1.1 5.7-5.1-2.8-5.1 2.8L8 13.8l-4.3-4 5.8-.7z',sort:'M4 7h16M4 12h11M4 17h6',globe:'M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18zM3 12h18M12 3c5 5 5 13 0 18M12 3c-5 5-5 13 0 18',back:'M21 5H9l-6 7 6 7h12zM12 9.5l5 5M17 9.5l-5 5',source:'M4 5h16v6H4zM4 13h16v6H4zM7.5 8h.1M7.5 16h.1',tv:'M2 5h20v13H2zM8 21h8',movie:'M3 9h18v12H3zM3 9L2 5l18-3 1 4zM7 5l3 3M14 4l3 3',series:'M3 9h18v12H3zM5 5h14M8 2h8M10 13l4 2-4 2z'};
  function icon(name){var ns='http://www.w3.org/2000/svg',svg=document.createElementNS(ns,'svg'),path=document.createElementNS(ns,'path');svg.setAttribute('viewBox','0 0 24 24');svg.setAttribute('fill','none');svg.setAttribute('stroke','currentColor');svg.setAttribute('stroke-width','1.6');svg.setAttribute('stroke-linecap','round');svg.setAttribute('stroke-linejoin','round');svg.setAttribute('aria-hidden','true');path.setAttribute('d',ICONS[name]);svg.appendChild(path);return svg;}
  function pill(name,label,text,action,on){var b=button('',action,'pill'+(on?' on':''));b.setAttribute('aria-label',label);b.appendChild(icon(name));b.appendChild(el('span',text));return b;}
  function round(name,label,action,on){var b=button('',action,'round'+(on?' on':''));b.setAttribute('aria-label',label);b.appendChild(icon(name));return b;}
  /** Every screen: sections in the rail on the left, brand, tools of the screen, search, date and clock on top. */
  function topbar(active,tools){
    // The start page needs the whole height: the line below is kept for warnings only.
    status.parentNode.className=active===''&&state.account&&!state.loading?'over':'';
    var bar=el('nav',undefined,'topbar'),side=el('div',undefined,'side'),items=el('div',undefined,'sections'),brand=el('div','OK','brand'),right=el('div',undefined,'tools'),mark=el('span',undefined,'mark-logo');
    function item(name,text,label,action,key){var b=button('',action,active===key?'active':'');b.setAttribute('aria-label',label);b.appendChild(icon(name));b.appendChild(el('span',text));return b;}
    items.appendChild(item('home','Start','Główna',function(){home();},''));[['tv','TV na żywo','TV'],['movie','Filmy','Filmy'],['series','Seriale','Seriale']].forEach(function(row){items.appendChild(item(row[0],row[1],row[2],function(){open(row[0]);},row[0]));});items.appendChild(item('saved','Moja lista','Moja lista',function(){if(state.account)home(true);else sourceDialog();},'mine'));
    side.appendChild(mark);side.appendChild(items);side.appendChild(item('settings','Ustawienia','Ustawienia',settingsMenu,'settings'));brand.appendChild(el('i','TV'));
    (tools||[]).forEach(function(tool){right.appendChild(tool);});if(state.account&&!state.loading&&!state.finding){var search=button('',startFind,'search');search.appendChild(icon('search'));search.appendChild(el('span',state.query&&!state.home&&!state.movie?'„'+state.query+'”':'Szukaj'));search.setAttribute('aria-label','Szukaj');right.appendChild(search);}
    var date=el('span','','date'),clock=el('span','','clock');date.id='date';clock.id='clock';right.appendChild(date);right.appendChild(clock);bar.appendChild(side);bar.appendChild(brand);bar.appendChild(right);if(state.loading)Array.prototype.forEach.call(bar.querySelectorAll('button'),function(b){b.disabled=true;});screen.appendChild(bar);tick();
  }
  function sideButton(){return screen.querySelector('.sections .active')||screen.querySelector('.sections button');}
  /** From the rail or the top bar back to what the screen shows. */
  function enterContent(){if(listing){listing.focus();if(listing.node.contains(document.activeElement))return;}var target=screen.querySelector('.bouquets .active,.movie-actions button,.home-actions button,.tools button');if(target)target.focus();}
  function backdrop(url){var art=document.getElementById('backdrop-art');if(!url){art.hidden=true;return;}if(art.src!==url){art.hidden=true;art.onload=function(){art.hidden=false;};art.src=url;}else art.hidden=false;}
  /** Wide picture behind the start page; it fades in only when it is ready. */
  function artwork(channel){if(!channel.logo)return'';try{return C.http(channel.logo,state.account.server).toString();}catch(ignore){return'';}}
  function clean(channel){return C.label(channel.name,channel.kind==='tv').name;}
  /** 18619 reads as "18 619"; four digits stay together, as Polish typography asks. */
  function number(n){return n<10000?String(n):String(n).replace(/\B(?=(\d{3})+$)/g,'\u00a0');}
  function plural(n,one,few,many){var u=n%10,t=n%100;return number(n)+' '+(n===1?one:u>=2&&u<=4&&(t<12||t>14)?few:many);}
  function empty(node){while(node.firstChild)node.removeChild(node.firstChild);}
  function setStatus(text,quiet){status.textContent=text;status.parentNode.classList.toggle('quiet',!!quiet);}
  function title(kind){return kind==='tv'?'TV na żywo':kind==='movie'?'Filmy':'Seriale';}
  function first(root){var target=(root||document).querySelector('button:not([disabled]),input,select');if(target)target.focus();}
  function visible(node){return !node.disabled&&!!(node.offsetWidth||node.offsetHeight||node.getClientRects().length);}
  function focusables(){var root=modal.hidden?state.playing?document.getElementById('player-controls'):screen:dialog;return Array.prototype.filter.call(root.querySelectorAll('button,input,select'),function(node){return visible(node)&&(!listing||!listing.node.contains(node)||listing.shown(node));});}
  function spatial(code){var list=focusables(),active=document.activeElement,box=active.getBoundingClientRect(),x=box.left+box.width/2,y=box.top+box.height/2,best=null,score=Infinity;list.forEach(function(n){if(n===active)return;var b=n.getBoundingClientRect(),dx=b.left+b.width/2-x,dy=b.top+b.height/2-y,primary=(code===37?-dx:code===39?dx:code===38?-dy:dy),cross=(code===37||code===39)?Math.abs(dy):Math.abs(dx);if(primary<=4)return;var rank=primary+cross*2.5;if(rank<score){score=rank;best=n;}});if(best&&best.parentNode.className==='sections'){sideButton().focus();return;}if(best&&listing&&listing.node.contains(best)){listing.focus();return;}if(best){best.focus();best.scrollIntoView({block:'nearest',inline:'nearest'});}else if(list.indexOf(active)<0&&list[0])list[0].focus();}
  function endPairing(){if(cancelPairing){var cancel=cancelPairing;cancelPairing=null;cancel();}}
  function showModal(titleText,build,back){modalToken++;endPairing();if(modal.hidden)focusBeforeModal=document.activeElement;modalBack=back||null;dialog.className='';empty(dialog);dialog.appendChild(el('h2',titleText));build(dialog);modal.hidden=false;first(dialog);}
  function closeModal(){modalToken++;endPairing();modalBack=null;modal.hidden=true;empty(dialog);if(focusBeforeModal&&document.contains(focusBeforeModal))focusBeforeModal.focus();else first(state.playing?document.getElementById('player-controls'):screen);if(homeStale){homeStale=false;fillHome();}}
  function message(text,back){showModal('OKTV Player',function(root){root.appendChild(el('p',text,'message'));var actions=el('div',undefined,'actions');actions.appendChild(button(back?'Wróć':'Zamknij',back||closeModal));root.appendChild(actions);},back);}
  /** One list of rows: [label, action, optional hint]. */
  function menu(titleText,rows,back){showModal(titleText,function(root){rows.forEach(function(row){var b=button(row[0],row[1],'menu-item');if(row[2])b.appendChild(el('small',row[2]));root.appendChild(b);});root.appendChild(button(back?'Wróć':'Zamknij',back||closeModal,'menu-item'));},back);Array.prototype.some.call(dialog.querySelectorAll('.menu-item'),function(b){if(b.textContent.charAt(0)!=='●')return false;b.focus();return true;});}
  function choose(titleText,options,selected,done,back){menu(titleText,options.map(function(option){return[(option[0]===selected?'● ':'○ ')+option[1],function(){done(option[0]);}];}),back);}
  function label(options,value){var hit=options.filter(function(option){return option[0]===value;})[0];return(hit||options[0])[1];}
  function task(job,onProgress){return new Promise(function(resolve,reject){var worker=new Worker('catalog-worker.js');if(job.type==='catalog')loadWorker=worker;worker.onmessage=function(e){if(e.data.type==='progress'){if(onProgress)onProgress(e.data.message);}else{worker.terminate();if(loadWorker===worker)loadWorker=null;if(e.data.type==='error')reject(new Error(e.data.message));else resolve(e.data.result);}};worker.onerror=function(){worker.terminate();if(loadWorker===worker)loadWorker=null;reject(new Error('Nie można odczytać źródła.'));};worker.postMessage(job);});}
  function persist(){if(!state.account||!state.account.remember)return Promise.resolve();return TVStorage.save('session',{account:state.account,favorites:state.favorites,sort:state.sort,progress:state.progress,recent:state.recent}).catch(function(error){L.error('Pamięć','Zapis źródła: '+(error&&error.message||'nieudany'));state.account.remember=false;setStatus('Źródło działa w tej sesji. Nie udało się zapisać go w pamięci telewizora.');});}
  function saveSettings(){return TVStorage.save('settings',settings).catch(function(){setStatus('Ustawienia działają w tej sesji. Zapis w pamięci telewizora nie powiódł się.');});}
  function persistCatalog(section,items){if(!state.account||!state.account.remember)return Promise.resolve();return TVStorage.save('catalog-'+section,{source:state.account.id,items:items,version:3}).catch(function(error){L.error('Pamięć','Zapis biblioteki: '+(error&&error.message||'nieudany'));setStatus('Biblioteka działa w tej sesji. Zapis w pamięci telewizora nie powiódł się.');});}
  /** Start page: the focused title in large above the shelves live now, continue watching and new titles. "Moja lista" has shelves only. */
  function home(mine){
    endPreview();clearTimeout(browseTimer);state.home=true;state.finding=false;state.mine=mine===true;state.series=null;state.movie=null;empty(screen);backdrop('');listing=null;liveCard=null;artQueue=[];topbar(state.mine?'mine':'');
    if(!state.account){var welcome=el('div',undefined,'welcome'),actions=el('div',undefined,'home-actions');welcome.appendChild(el('h1','Co oglądamy?'));welcome.appendChild(el('p','Dodaj listę telefonem (kod QR) albo wpisz konto Xtream lub adres M3U pilotem.','lead'));actions.appendChild(button('Dodaj listę z telefonu',phoneSource,'primary'));actions.appendChild(button('Dodaj / zmień źródło',sourceDialog));actions.appendChild(button('Ustawienia',settingsMenu));actions.appendChild(button('Wyjście',exit));welcome.appendChild(actions);screen.appendChild(welcome);setStatus('Brak źródła');first(actions);return;}
    var page=el('div',undefined,'home'+(state.mine?'':' stage')),view=el('div',undefined,'shelves'),track=el('div',undefined,'home-track');stage=null;if(state.mine)page.appendChild(el('h2','Moja lista','page-title'));else{stage=hero();homeLow=null;clearTimeout(tabTimer);}view.appendChild(track);page.appendChild(view);screen.appendChild(page);
    listing=shelves(view,track);var place=homePlace;homePlace=null;fillHome(place);homeWaiting=!listing.focus();if(homeWaiting)sideButton().focus();setTimeout(prefetch,1200);
    if(!state.mine&&!stations().length&&!(snapshot.tv&&!snapshot.tv.count))ensure('tv').then(function(){fillHome();},function(){});
    // The viewer's own guide link is matched against the whole channel list.
    else if(settings.epg&&!state.catalogs.tv)setTimeout(function(){if(state.home&&!state.playing)ensure('tv').then(refreshShows,function(){});},1500);
  }
  function refreshShows(){Array.prototype.forEach.call(screen.querySelectorAll('.show'),function(card){if(!card._load)card._refresh();});if(stage)stage.refresh();}
  /** Channels of the start page: last watched, then favourites, then the first stations of the library, each station once. */
  function stations(){
    var seen={},list=[];function add(channel){var key=C.twin(channel.name)||channel.url;if(list.length>=12||seen[key]||!playable(channel)||C.adult(channel))return;seen[key]=true;list.push(channel);}
    state.recent.concat(favourites()).filter(function(c){return c.kind==='tv';}).forEach(add);(state.catalogs.tv||snapshot.tv&&snapshot.tv.items||[]).some(function(c){add(c);return list.length>=12;});return list;
  }
  function homeStatus(){setStatus(homeCounts(),true);}
  function homeCounts(){var parts=[];[['tv','kanał','kanały','kanałów'],['movie','film','filmy','filmów'],['series','serial','seriale','seriali']].forEach(function(item){var kind=item[0],n=state.catalogs[kind]?state.catalogs[kind].length:snapshot[kind]&&snapshot[kind].count;if(n)parts.push(plural(n,item[1],item[2],item[3]));});return parts.join('  ·  ')||'Źródło gotowe';}
  function favourites(){return Object.keys(state.favorites).map(function(url){return state.favorites[url];}).filter(function(c){return c&&c.url;}).reverse();}
  /** "Moja lista" shows one tile per series, however many of its seasons and episodes were saved. */
  function favouriteSeries(){
    var tiles=[],shows=Object.create(null);favourites().forEach(function(c){
      if(c.kind==='series'){tiles.push(c);return;}if(c.kind!=='season'&&c.kind!=='episode')return;if(!c.parent){if(c.kind==='episode')tiles.push(c);return;}
      var tile=shows[c.parent.url];if(!tile){tile=shows[c.parent.url]=brief(c.parent);tile.seasons=[];tile.count=0;tiles.push(tile);}if(c.kind==='season')tile.seasons.push(c.group);else tile.count++;
    });
    Object.keys(shows).forEach(function(url){var tile=shows[url],numbers=tile.seasons.map(function(group){return group.replace(/^Sezon\s+/,'');}).sort(function(a,b){return a-b;}),parts=[];if(numbers.length)parts.push((numbers.length>1?'Sezony ':'Sezon ')+numbers.join(', '));if(tile.count)parts.push(plural(tile.count,'odcinek','odcinki','odcinków'));tile.part=parts.join(' · ');delete tile.seasons;delete tile.count;});return tiles;
  }
  /** Adds or replaces the shelves without moving the focus from the title the viewer is on. */
  function fillHome(wanted){
    if(!state.home||!listing||!listing.track||state.playing)return;if(!modal.hidden){homeStale=true;return;}
    var place=wanted||listing.place(),track=listing.track,rows=[],waiting=[],resting=homeWaiting&&document.activeElement===sideButton();empty(track);homeStatus();
    function shelf(key,name,items,card,link){
      if(!items.length)return;var box=el('section',undefined,'shelf row-'+key),head=el('div',undefined,'shelf-head'),row=el('div',undefined,'shelf-row');row._key=key;head.appendChild(el('h3',name));
      if(link){row._link=button(link[0],link[1],'shelf-link');row._link.appendChild(icon('next'));head.appendChild(row._link);}box.appendChild(head);items.forEach(function(channel){row.appendChild(card(channel));});box.appendChild(row);track.appendChild(box);rows.push(row);
    }
    if(state.mine){
      var mine=favourites();shelf('stations','Kanały TV',mine.filter(function(c){return c.kind==='tv';}),showCard);shelf('movie','Filmy',mine.filter(function(c){return c.kind==='movie';}),posterCard);shelf('series','Seriale',favouriteSeries(),posterCard);
      if(!rows.length)track.appendChild(el('p','Lista jest pusta. Przy wybranym kanale, filmie lub serialu naciśnij żółty przycisk pilota albo Info i „Dodaj do ulubionych”.','empty'));
    }else{
      // The showcase: tabs, one row whose active title opens into a large card, and what is on television now.
      var channels=stations(),tabs=[],low=homeLow,tabRow;
      function tab(key,name,items,card,more){if(items.length)tabs.push({key:key,name:name,items:items,card:card,more:more});}
      function all(){state.places.tv='';open('tv');}
      function live(){tab('live','Na żywo',channels,showCard,['Wszystkie kanały',all]);}
      function newest(kind,name,other,more){var part=snapshot[kind];if(!part){if(!loads.failed)waiting.push(other.toLowerCase());return;}tab(kind,part.dated?name:other,part.items,posterCard,[more,function(){state.places[kind]=part.dated?NEW:'';open(kind);}]);}
      if(settings.start==='tv')live();newest('movie','Nowe filmy','Filmy','Wszystkie filmy');newest('series','Nowe seriale','Seriale','Wszystkie seriale');tab('recent','Oglądaj dalej',state.recent.filter(function(c){return c.kind!=='tv';}),posterCard);if(settings.start!=='tv')live();
      var current=tabs.filter(function(t){return t.key===homeTab;})[0]||place&&tabs.filter(function(t){return t.key===tabNow;})[0]||tabs[0];
      if(current){
        tabNow=current.key;var bar=el('section',undefined,'shelf row-tabs'),lead=el('section',undefined,'shelf showcase row-'+current.key),row=el('div',undefined,'shelf-row');tabRow=el('div',undefined,'shelf-row');tabRow._key='tabs';
        tabs.forEach(function(t,index){
          var chip=button(t.name,function(){homeTab=t.key;fillHome({key:'lead',column:0});},t===current?'chip on':'chip');if(t===current)tabRow._last=index;
          chip.addEventListener('focus',function(){clearTimeout(tabTimer);if(t.key!==tabNow)tabTimer=setTimeout(function(){if(document.activeElement===chip){homeTab=t.key;fillHome({key:'tabs',column:index});}},250);});tabRow.appendChild(chip);
        });
        bar.appendChild(tabRow);if(waiting.length)bar.appendChild(el('small','Pobieranie: '+waiting.join(', ')+'…'));track.appendChild(bar);rows.push(tabRow);
        row._key='lead';row._open=function(card){Array.prototype.forEach.call(row.children,function(other){other.classList.toggle('open',other===card);});stage.show(card._channel,card);};
        current.items.forEach(function(channel){row.appendChild(current.card(channel));});if(current.more){var more=button('',current.more[1],'more');more.setAttribute('aria-label',current.more[0]);more.appendChild(icon('next'));more.appendChild(el('span',current.more[0]));row.appendChild(more);}
        lead.appendChild(row);track.appendChild(lead);rows.push(row);rows.lead=1;
        if(current.key==='live'){var later=el('section',undefined,'shelf later'),line=el('div',undefined,'later-row');later.appendChild(el('h3','Później na tym kanale'));later.appendChild(line);track.appendChild(later);stage.after(line,later);}
        else{
          stage.after(null);var same=channels.map(function(c){return c.url;}).join('\n');
          if(low&&low.same===same){track.appendChild(low.box);rows.push(low.row);}else{shelf('live','Teraz na żywo',channels,showCard,['Wszystkie kanały',all]);homeLow=channels.length?{same:same,box:track.lastElementChild,row:rows[rows.length-1]}:null;}
        }
        listing.reset(rows,place);var shown=Array.prototype.filter.call(row.children,function(card){return card._channel&&card._channel.url===stage.url();})[0]||row.children[0];
        if(!row.querySelector('.open')){row._last=Array.prototype.indexOf.call(row.children,shown);listing.slide(row,shown);}
        if(resting&&!place){homeWaiting=false;listing.focus();}return;
      }
      if(waiting.length){var wait=el('section',undefined,'shelf showcase waiting'),ghosts=el('div',undefined,'shelf-row');wait.appendChild(el('h3','Pobieranie: '+waiting.join(', ')+'…'));for(var i=0;i<4;i++)ghosts.appendChild(el('span',undefined,i?'ghost':'ghost open'));wait.appendChild(ghosts);track.appendChild(wait);}
    }
    listing.reset(rows,place);if(rows.length&&resting&&!place){homeWaiting=false;listing.focus();}
  }
  /** Description, year, rating and artwork of a film or series; one request per title and session. */
  function facts(channel){
    var saved=movieCache[channel.url];if(saved&&saved.loaded)return Promise.resolve(saved);var target=channel.kind==='movie'?vodAccount(channel):null,url=target?C.api(target.account,'get_vod_info',{vod_id:target.id}):channel.kind==='series'&&/^https?:/.test(channel.url)?channel.url:'';
    function keep(data){data.loaded=true;movieCache[channel.url]=data;return data;}if(!url)return Promise.resolve(keep({}));return guideRequest(url).then(function(data){return keep(C.details(data));},function(error){L.detail('Opis',channel.name+': '+error.message);setTimeout(function(){delete movieCache[channel.url];},60000);return keep({});});
  }
  function opens(channel){return function(){if(channel.kind==='tv'){homePlace=listing&&listing.place&&listing.place();open('tv',channel.url);}else select(channel);};}
  function homeCard(channel,cls){var card=button('',opens(channel),cls);card._channel=channel;card.setAttribute('aria-label',clean(channel));card.addEventListener('contextmenu',function(e){e.preventDefault();options(channel);});return card;}
  /** "PL - Tytuł" and "EN| Tytuł": on the start page the language is a small mark, not a part of the title. */
  function bare(name){var m=/^[\s|]*([A-Z]{2,3}|4K)\s*[-–|:]\s+(?=\S)/.exec(name);return m?{name:name.slice(m[0].length),mark:m[1]}:{name:name,mark:''};}
  /** The active title in large, inside its own card. Known facts appear at once; the rest is asked for when the focus rests. */
  function hero(){
    var node=el('div',undefined,'hero'),blur=el('img',undefined,'hero-blur'),cover=el('img',undefined,'hero-poster'),wide=el('img',undefined,'hero-wide'),copy=el('div',undefined,'hero-copy'),shown=null,below=null,timer,turn=0;
    [blur,cover,wide].forEach(function(image){image.alt='';image.hidden=true;node.appendChild(image);});node.appendChild(copy);
    function draw(channel,data){
      var live=channel.kind==='tv',title=bare(data.title||channel.from||clean(channel)),head=el('p',undefined,'hero-head'),facts=[],marks=live?C.label(channel.name,true).tags:title.mark?[title.mark]:[],saved=state.progress[channel.url],heading,bar;empty(copy);
      if(live){head.appendChild(el('span','NA ŻYWO','live-chip on'));if(data.title)head.appendChild(el('span',clean(channel),'hero-kind'));}else head.appendChild(el('span',saved||channel.from?'Oglądaj dalej':channel.kind==='series'?tabNow==='series'&&snapshot.series&&snapshot.series.dated?'Nowy serial':'Serial':channel.kind==='movie'?tabNow==='movie'&&snapshot.movie&&snapshot.movie.dated?'Nowy film':'Film':channel.kind==='archive'?'Archiwum':'Odcinek','hero-kind'));
      marks.forEach(function(text){head.appendChild(el('span',text,'mark'));});copy.appendChild(head);heading=el('h1',title.name);if(title.name.length>26)heading.className='long';copy.appendChild(heading);
      if(live&&data.end)facts=[C.clock(data.start)+' – '+C.clock(data.end),'jeszcze '+C.length(data.end-Date.now()/1000)];
      else if(!live){if(channel.from)facts.push(clean(channel));facts=facts.concat([data.year,!channel.from&&data.duration&&!saved?C.length(data.duration):'',Number(data.rating)>0?'★ '+data.rating:'',String(data.genre||'').split(/\s*[,\/]\s*/).slice(0,2).join(', ')]);if(saved&&saved.duration>saved.position)facts.push('zostało '+C.length((saved.duration-saved.position)/1000));}
      copy.appendChild(el('p',facts.filter(Boolean).join('  ·  '),'hero-facts'));if(live?data.end:saved&&saved.duration){bar=progressBar();copy.appendChild(bar);if(live)setProgress(bar,Date.now()/1000-data.start,data.end-data.start);else setProgress(bar,saved.position,saved.duration);}
      var plot=data.plot||(data.next?'Następnie '+C.clock(data.next.start)+'  '+data.next.title:'');copy.appendChild(el('p',plot,'hero-plot'));
    }
    function plain(){node.classList.toggle('plain',wide.hidden&&cover.hidden);}
    function poster(url){blur.hidden=cover.hidden=!url;if(url)blur.src=cover.src=url;plain();}
    /** A wide picture fills the card; a poster is shown whole, on its own blurred copy. */
    function picture(url,mine){
      if(!url)return;var probe=new Image();probe.onload=function(){if(mine!==turn)return;if(probe.naturalWidth>probe.naturalHeight*1.2){wide.src=url;wide.hidden=false;plain();}else poster(url);};probe.src=url;
    }
    /** Under a channel: what it shows afterwards. */
    function later(rows){
      if(!below)return;var now=Date.now()/1000,next=rows.filter(function(p){return p.start>now;}).sort(function(a,b){return a.start-b.start;}).slice(0,4);empty(below.line);below.box.classList.toggle('none',!next.length);
      next.forEach(function(p){var item=el('div',undefined,'next-show');item.appendChild(el('b',C.clock(p.start)));item.appendChild(el('span',p.title));below.line.appendChild(item);});
    }
    function load(channel,mine){
      function current(){return mine===turn&&document.contains(node);}
      if(channel.kind==='tv'){loadGuide(channel,false).then(function(rows){if(!current())return;var at=C.nowNext(rows,Date.now()/1000);if(at.now){draw(channel,{title:at.now.title,start:at.now.start,end:at.now.end,plot:at.now.description,next:at.next});if(!node._art){later(rows);picture(at.now.image,mine);}node._art=true;}timer=setTimeout(function(){if(current())load(channel,mine);},60000);},function(){});return;}
      var about=channel.kind==='episode'?/^https?:/.test(channel.show||'')?{kind:'series',url:channel.show,name:channel.from||''}:null:channel;if(!about||about.kind==='archive')return;
      facts(about).then(function(data){if(!current())return;var copy_={};Object.keys(data).forEach(function(key){copy_[key]=data[key];});if(channel.kind==='episode'||channel.from)copy_.title='';draw(channel,copy_);picture(C.link(data.backdrop).replace(/(image\.tmdb\.org\/t\/p\/)(original|w1920[^\/]*)\//,'$1w1280/')||artwork(channel)||C.link(data.cover),mine);});
    }
    return{url:function(){return shown&&shown.url;},after:function(line,box){below=line?{line:line,box:box}:null;if(shown&&shown.kind==='tv')shown=null;},refresh:function(){if(shown&&shown.kind==='tv'&&document.contains(node)){clearTimeout(timer);node._art=false;load(shown,turn);}},show:function(channel,card){
      if(node.parentNode!==card)card.appendChild(node);if(shown&&shown.url===channel.url)return;shown=channel;var mine=++turn,known=movieCache[channel.url],own=channel.kind==='tv'?'':artwork(channel);clearTimeout(timer);node._art=false;wide.hidden=true;poster('');if(below)later([]);draw(channel,known&&known.loaded?known:{});
      backdrop(own);picture(own,mine);timer=setTimeout(function(){if(mine===turn&&document.contains(node))load(channel,mine);},300);}};
  }
  /** What is on a channel now, told in words: small channel logos looked poor in large cards. */
  function showCard(channel){
    var card=homeCard(channel,'show'),head=el('span',undefined,'air-head'),name=el('strong',clean(channel)),left=el('small',''),bar=progressBar();
    head.appendChild(el('b',clean(channel)));head.appendChild(left);card.appendChild(head);card.appendChild(name);card.appendChild(bar);setProgress(bar,0,0);
    function silent(){card.classList.add('silent');name.textContent='Brak informacji o programie';left.textContent='';setProgress(bar,0,0);}
    card._refresh=function(){loadGuide(channel,false).then(function(rows){var now=Date.now()/1000,p=C.nowNext(rows,now).now;if(!p){silent();return;}card.classList.remove('silent');name.textContent=p.title;left.textContent=C.length(p.end-now);card.setAttribute('aria-label',clean(channel)+', '+p.title);setProgress(bar,now-p.start,p.end-p.start);},silent);};
    card._load=function(){card._refresh();};return card;
  }
  /** Poster of a film, series or episode, never cropped to a wide shape; a title without one borrows the picture of its description. */
  function posterCard(channel){
    var card=homeCard(channel,'title'),art=el('span',undefined,'scene'),copy=el('span',undefined,'copy'),note=channel.part||(channel.from?clean(channel):''),saved=state.progress[channel.url],bar=progressBar(),image=el('img');image.alt='';image.hidden=true;
    function borrow(){
      image.hidden=true;image.onerror=function(){image.hidden=true;};if(channel.kind!=='movie'&&channel.kind!=='series')return;
      artQueue.push(function(){return document.contains(card)?facts(channel).then(function(data){var url=C.link(data.cover)||C.link(data.backdrop).replace(/(image\.tmdb\.org\/t\/p\/)(original|w1280|w1920[^\/]*)\//,'$1w780/');if(url)image.src=url;}):Promise.resolve();});pumpArt();
    }
    image.onload=function(){image.hidden=false;};image.onerror=borrow;card._load=function(){var poster=artwork(channel);if(poster)image.src=poster;else borrow();};
    art.appendChild(image);copy.appendChild(el('strong',bare(channel.from||clean(channel)).name));if(note)copy.appendChild(el('small',note));card.appendChild(art);card.appendChild(copy);card.appendChild(bar);setProgress(bar,saved?saved.position:0,saved?saved.duration||0:0);return card;
  }
  /** Descriptions carry missing artwork; two at a time, so that the provider is not flooded. */
  function pumpArt(){while(artBusy<2&&artQueue.length){artBusy++;var done=function(){artBusy--;pumpArt();};artQueue.shift()().then(done,done);}}
  /** Rows of cards that slide sideways; the page moves by whole rows, only as far as the active one needs. */
  function shelves(node,track,exits){
    var rows=[],at=0,column=0,top=0,timer,moved=false;
    function cards(row){var list=Array.prototype.slice.call((row||rows[at]).children),link=(row||rows[at])._link;return link?list.concat(link):list;}
    function draw(){
      var row=rows[at],card=cards()[column],box=row.parentNode;if(at<top)top=at;while(top<at&&box.offsetTop+box.offsetHeight-rows[top].parentNode.offsetTop>node.clientHeight+24)top++;track.style.transform='translateY('+-rows[top].parentNode.offsetTop+'px)';
      slide(row,card);
      rows.forEach(function(other,index){other.parentNode.classList.toggle('past',index<top);});clearTimeout(timer);timer=setTimeout(settle,120);
    }
    /** In the showcase the active card opens and stands first; elsewhere a row moves only as far as needed. */
    function slide(row,card){
      if(card===row._link)return;var opens=row._open&&card._channel;if(opens)row._open(card);var x=row._x||0,left=card.offsetLeft,right=left+card.offsetWidth,width=track.clientWidth,last=row.lastElementChild;
      if(opens)x=Math.max(0,Math.min(left,last.offsetLeft+last.offsetWidth-width));else{if(left<x)x=left;if(right>x+width)x=right-width;}row._x=x;row.style.transform='translateX('+-x+'px)';
    }
    function settle(){if(!document.contains(node))return;rows.forEach(function(row,index){if(index<top-1||index>top+3)return;Array.prototype.forEach.call(row.children,function(card){if(card._load&&card.offsetLeft<(row._x||0)+track.clientWidth*1.3){var load=card._load;card._load=null;load();}});});}
    function focus(){if(!rows.length)return false;column=Math.max(0,Math.min(column,cards().length-1));cards()[column].focus();draw();node.scrollTop=node.scrollLeft=0;return true;}
    function go(place){at=rows.lead||0;rows.forEach(function(row,index){if(row._key===place.key)at=index;});column=place.column;cards().forEach(function(card,index){if(place.url&&card._channel&&card._channel.url===place.url)column=index;});focus();}
    // A pointer press must not slide the card away before the click arrives.
    node.addEventListener('mousedown',function(event){event.preventDefault();});
    node.addEventListener('focusin',function(event){rows.some(function(row,index){var hit=cards(row).indexOf(event.target);if(hit<0)return false;if(index!==at||hit!==column){rows[at]._last=column;at=index;column=hit;draw();node.scrollTop=node.scrollLeft=0;}return true;});});
    return{node:node,track:track,focus:focus,slide:slide,shown:function(card){return!!rows[at]&&cards().indexOf(card)>=0;},
      place:function(){var active=document.activeElement;return node.contains(active)&&rows[at]&&(moved||at!==(rows.lead||0)||column)?{key:rows[at]._key,url:active._channel&&active._channel.url,column:column}:null;},
      reset:function(next,place){var inside=!document.contains(rows[at]||node)||node.contains(document.activeElement);rows=next;at=rows.lead||0;column=0;top=0;if(!rows.length)return;if(place)go(place);else{draw();if(inside&&document.activeElement===document.body)focus();}settle();},
      move:function(code){
        moved=true;var list=cards();if(code===37){if(column){column=list[column]===rows[at]._link?rows[at]._last||0:column-1;focus();}else if(exits)exits.left();else sideButton().focus();return true;}
        if(code===39){if(column<list.length-1){if(list[column+1]===rows[at]._link)rows[at]._last=column;column++;focus();}return true;}
        var step=code===38||code===427||code===33?-1:1;function keep(){if(list[column]!==rows[at]._link)rows[at]._last=column;}if(at+step<0){if(exits){exits.up();return true;}keep();(screen.querySelector('.search')||sideButton()).focus();return true;}if(at+step>=rows.length)return true;keep();at+=step;column=rows[at]._last||0;focus();return true;}};
  }
  function origin(){return state.home?'home':state.finding?'find':'catalog';}
  function startFind(){look={query:state.home||state.movie?'':state.query,section:state.home?'movie':state.section==='episode'?'series':state.section,from:origin()==='find'?look.from:state.home?'home':'catalog',mine:state.mine,place:null};find();}
  function leaveFind(){if(look.from==='home'){home(look.mine);return;}open(look.section);}
  /** Letters on the left, results of all three sections on the right; every key press narrows them at once. */
  function find(){
    endPreview();clearTimeout(browseTimer);state.home=false;state.finding=true;state.movie=null;state.series=null;state.query='';empty(screen);backdrop('');listing=null;liveCard=null;topbar(look.section);
    var page=el('div',undefined,'home finder'),left=el('div',undefined,'finder-keys'),field=el('p',undefined,'finder-field'),pad=el('div',undefined,'pad'),view=el('div',undefined,'shelves'),track=el('div',undefined,'home-track'),mine=look,order=[look.section].concat(['movie','series','tv'].filter(function(kind){return kind!==look.section;})),ready={},failed={},timer,last=null;
    function key(text,action,cls,name){var b=button(text,function(){last=b;action();},cls||'');if(name)b.setAttribute('aria-label',name);pad.appendChild(b);return b;}
    function type(value){look.query=value.replace(/^\s+/,'').slice(0,40);look.place=null;draw();clearTimeout(timer);timer=setTimeout(results,180);}
    function draw(){empty(field);field.appendChild(icon('search'));field.appendChild(el('span',look.query||'Wpisz tytuł lub kanał',look.query?'typed':'hint'));}
    'abcdefghijklmnopqrstuvwxyz1234567890'.split('').forEach(function(letter){key(letter.toUpperCase(),function(){type(look.query+letter);});});
    key('Spacja',function(){type(look.query+' ');},'wide-key');key('',function(){type(look.query.slice(0,-1));},'wide-key','Usuń znak').appendChild(icon('back'));key('Wyczyść',function(){type('');},'wide-key');
    key('Klawiatura telewizora i głos',nativeKeys,'full-key');
    left.appendChild(field);left.appendChild(pad);left.appendChild(el('p','Polskie znaki nie są potrzebne: „zolw” znajdzie „Żółw”.','finder-note'));page.appendChild(left);view.appendChild(track);page.appendChild(view);screen.appendChild(page);
    function nativeKeys(){showModal('Szukaj',function(root){var input=el('input');input.value=look.query;input.setAttribute('aria-label','Szukany tytuł');root.appendChild(input);function done(){var value=input.value;closeModal();type(value);}input.addEventListener('keydown',function(event){if(event.keyCode===13||event.keyCode===65376){event.preventDefault();event.stopPropagation();done();}});var actions=el('div',undefined,'actions');actions.appendChild(button('Anuluj',closeModal));actions.appendChild(button('Szukaj',done,'primary'));root.appendChild(actions);});}
    listing=shelves(view,track,{left:function(){(last||pad.firstChild).focus();},up:function(){}});listing.type=type;
    /** Arrow keys inside the letters; false lets the ordinary handling continue. */
    listing.pad=function(code){
      var keys=Array.prototype.slice.call(pad.children),at=keys.indexOf(document.activeElement);if(at<0)return false;var box=keys[at].getBoundingClientRect(),best=null,score=Infinity;
      keys.forEach(function(k,i){if(i===at)return;var b=k.getBoundingClientRect(),dx=b.left+b.width/2-box.left-box.width/2,dy=b.top+b.height/2-box.top-box.height/2,along=code===37?-dx:code===39?dx:code===38?-dy:dy,cross=code===37||code===39?Math.abs(dy):Math.max(0,Math.abs(dx)-b.width/2+4);if(along<4||(code===37||code===39)&&cross>4)return;if(along+cross*3<score){score=along+cross*3;best=k;}});
      last=keys[at];if(best){best.focus();last=best;}else if(code===39)listing.focus();else if(code===37)sideButton().focus();return true;};
    function kindName(kind){return kind==='tv'?'Kanały TV':title(kind);}
    function results(){
      if(look!==mine||!state.finding||!document.contains(page)||state.playing)return;var rows=[],place=look.place||null,waiting=[],query=look.query.trim(),stay=view.contains(document.activeElement)?listing.place():null;empty(track);
      function shelf(name,key,cards,link){var box=el('section',undefined,'shelf'),head=el('div',undefined,'shelf-head'),row=el('div',undefined,'shelf-row');row._key=key;head.appendChild(el('h3',name));if(link){row._link=button(link[0],link[1],'shelf-link');row._link.appendChild(icon('next'));head.appendChild(row._link);}box.appendChild(head);cards.forEach(function(card){row.appendChild(card);});box.appendChild(row);track.appendChild(box);rows.push(row);}
      if(!query){if(settings.searches.length)shelf('Ostatnio szukane','searches',settings.searches.map(function(text){return button(text,function(){type(text);last=null;pad.firstChild.focus();},'chip-key');}));else track.appendChild(el('p','Wpisz kilka liter. Wyniki z filmów, seriali i kanałów pojawią się od razu.','empty'));}
      else{
        order.forEach(function(kind){
          if(failed[kind]){waiting.push(kindName(kind)+': '+failed[kind]);return;}if(!ready[kind]){waiting.push(kindName(kind)+': przygotowywanie…');return;}var hits=C.search(state.catalogs[kind]||[],query,settings.lang[kind]);if(!hits.length)return;
          shelf(kindName(kind)+'  ·  '+number(hits.length),kind,hits.slice(0,40).map(function(channel){return kind==='tv'?foundStation(channel):cardFor(channel,false);}),hits.length>4?['Zobacz wszystkie',function(){noteSearch();var text=query;open(kind,'',function(){state.query=text;state.group='';catalog();});}]:null);});
        if(!rows.length&&!waiting.length)track.appendChild(el('p','Nic nie znaleziono dla „'+query+'”. Spróbuj krótszej nazwy.','empty'));
      }
      waiting.forEach(function(text){track.appendChild(el('p',text,'empty'));});listing.reset(rows,stay||place);if(place&&rows.length){look.place=null;}else if(document.activeElement===document.body)(last||pad.firstChild).focus();setStatus(query?'Szukasz we wszystkich sekcjach':homeCounts());
    }
    draw();var place=look.place;(pad.firstChild).focus();results();
    // Sections are read one after another, the current one first; titles are prepared in slices so that the remote stays responsive.
    order.reduce(function(chain,kind){return chain.then(function(){if(look!==mine||!state.finding)return;return ensure(kind).then(function(){return prepare(state.catalogs[kind]||[],function(){return look===mine&&state.finding;});}).then(function(){ready[kind]=true;if(place&&!look.place&&!view.contains(document.activeElement)&&document.activeElement===pad.firstChild)look.place=place;if(look.query.trim())results();},function(error){failed[kind]=error&&error.message||'nie udało się wczytać';if(look.query.trim())results();});});},Promise.resolve());
  }
  function prepare(items,wanted){return new Promise(function(resolve){var at=0;function step(){var end=Math.min(items.length,at+2000);for(;at<end;at++)C.keyOf(items[at]);if(at<items.length&&wanted())setTimeout(step,0);else resolve();}step();});}
  function noteSearch(){var text=look.query.trim();if(!text)return;settings.searches=[text].concat(settings.searches.filter(function(old){return old!==text;})).slice(0,8);saveSettings();}
  function foundStation(channel){var card=button('',function(){noteSearch();open('tv',channel.url);},'station named');card._channel=channel;card.setAttribute('aria-label',clean(channel));card._load=function(){card.insertBefore(logoBox(channel),card.firstChild);};card.appendChild(el('small',clean(channel)));card.addEventListener('contextmenu',function(e){e.preventDefault();options(channel);});return card;}
  /** Channel logo, with the first letters of the name until (or unless) the picture loads. */
  var polished={},polishedList=[],plainHosts={};
  /** Logo prepared for its place: empty margins cut off, black lettering turned light, scaled in fine steps. Calls back with null when the server does not give the file to scripts. */
  function polish(url,width,height,done){
    var key=width+'x'+height+' '+url,from=host(url),request,timer,over=false;if(polished[key]){done(polished[key]);return;}if(!width||!height||plainHosts[from]>2){done(null);return;}
    function finish(result){if(over)return;over=true;clearTimeout(timer);if(result){plainHosts[from]=0;polished[key]=result;polishedList.push(key);if(polishedList.length>160)delete polished[polishedList.shift()];}else plainHosts[from]=(plainHosts[from]||0)+1;done(result);}
    timer=setTimeout(function(){finish(null);try{request.abort();}catch(ignore){}},3000);
    try{request=new XMLHttpRequest();request.open('GET',url);request.responseType='blob';request.onerror=function(){finish(null);};request.onload=function(){
      if(over)return;if(request.status&&request.status!==200||!request.response||!request.response.size){finish(null);return;}var file=URL.createObjectURL(request.response),picture=new Image();
      picture.onerror=function(){URL.revokeObjectURL(file);finish(null);};picture.onload=function(){var result=null;try{result=refine(picture,width,height);}catch(ignore){}URL.revokeObjectURL(file);finish(result);};picture.src=file;};request.send();}catch(ignore){finish(null);}
  }
  function sheet(width,height){var canvas=document.createElement('canvas');canvas.width=Math.max(1,Math.round(width));canvas.height=Math.max(1,Math.round(height));return canvas;}
  function refine(picture,width,height){
    var fit=Math.min(1,1000/Math.max(picture.naturalWidth,picture.naturalHeight)),canvas=sheet(picture.naturalWidth*fit,picture.naturalHeight*fit),pen=canvas.getContext('2d'),w=canvas.width,h=canvas.height;pen.imageSmoothingQuality='high';pen.drawImage(picture,0,0,w,h);
    var image=pen.getImageData(0,0,w,h),d=image.data,left=w,right=-1,top=h,bottom=-1,all=0,dark=0,black=0,light=0;
    for(var i=0,at=0;i<d.length;i+=4,at++){if(d[i+3]<40)continue;var x=at%w,y=(at-x)/w,most=Math.max(d[i],d[i+1],d[i+2]),least=Math.min(d[i],d[i+1],d[i+2]);if(x<left)left=x;if(x>right)right=x;if(y<top)top=y;if(y>bottom)bottom=y;all++;if(d[i]*.3+d[i+1]*.59+d[i+2]*.11<62)dark++;if(most<80&&most-least<36)black++;if(least>195)light++;}
    if(!all)return null;var cw=right-left+1,ch=bottom-top+1,solid=all/(cw*ch)>.97,turned=!solid&&black/all>.03&&light/all<.02;
    if(turned){for(i=0;i<d.length;i+=4){most=Math.max(d[i],d[i+1],d[i+2]);least=Math.min(d[i],d[i+1],d[i+2]);if(d[i+3]&&most<110&&most-least<44){d[i]=255-d[i];d[i+1]=255-d[i+1];d[i+2]=255-d[i+2];}}pen.putImageData(image,0,0);dark-=black;}
    // Small pictures are enlarged only a little; large ones shrink by halves, which keeps thin letters whole.
    var scale=Math.min(width/cw,height/ch,1.6,/* compact marks would look heavier than wide ones */Math.sqrt(.58*width*height/(cw*ch))),part=sheet(cw,ch);part.getContext('2d').drawImage(canvas,left,top,cw,ch,0,0,cw,ch);
    while(part.width*.5>cw*scale){var half=sheet(part.width/2,part.height/2),brush=half.getContext('2d');brush.imageSmoothingQuality='high';brush.drawImage(part,0,0,half.width,half.height);part=half;}
    var last=sheet(cw*scale,ch*scale),tip=last.getContext('2d');tip.imageSmoothingQuality='high';tip.drawImage(part,0,0,last.width,last.height);return{url:last.toDataURL('image/png'),edge:!solid&&dark/all>.12};
  }
  function logoBox(channel){
    var box=el('span',undefined,'logo'),letters=el('span',channel.kind==='episode'&&/^\d+(?=\. )/.test(channel.name)?parseInt(channel.name,10):clean(channel),'letters'),image=el('img'),own=artwork(channel),live=channel.kind==='tv',urls=[],tried={},asked=!live,sizes={},abroad=live&&/^U[KS]$/.test(C.country(channel)),timer,best=null;letters.setAttribute('aria-hidden','true');image.alt='';image.hidden=true;box.appendChild(letters);box.appendChild(image);
    function offer(url){if(url&&!tried[url]&&urls.length<8){tried[url]=true;urls.push(url);}}
    function next(){
      clearTimeout(timer);while(urls.length&&(deadLogos[urls[0]]||slowHosts[host(urls[0])]>2))urls.shift();
      if(urls.length){var url=urls.shift();image._from=url;image.hidden=false;image.style.visibility='hidden';image.src=url;/* a silent picture server must not block the next address */timer=setTimeout(function(){if(!document.contains(box))return;slowHosts[host(url)]=(slowHosts[host(url)]||0)+1;deadLogos[url]=true;L.detail('Picony',channel.name+': serwer obrazka nie odpowiada');next();},7000);return;}
      if(best){var spare=best.url;best=null;tried={};image._from=spare;image.hidden=false;image.src=spare;return;}image.hidden=true;letters.hidden=false;if(!asked&&settings.epg){asked=true;loadFeed().then(function(data){var url=data&&C.feedIcon(data,channel);if(url){offer(url);next();}});return;}if(live)L.detail('Picony','Brak obrazka: '+channel.name);
    }
    image.onerror=function(){if(!image.getAttribute('src'))return;deadLogos[image.src]=true;next();};image.onload=function(){clearTimeout(timer);if(image._done)return;var size=sizes[image.src];/* a picture of another shape is the host's own notice, not the logo */if(size&&size.width&&size.height&&image.naturalHeight&&Math.abs(image.naturalWidth/image.naturalHeight-size.width/size.height)>.06*size.width/size.height){slowHosts[host(image.src)]=(slowHosts[host(image.src)]||0)+1;deadLogos[image.src]=true;L.detail('Picony',channel.name+': serwer podał inny obrazek');next();return;}slowHosts[host(image.src)]=0;var shown=image._from,weak=image.naturalWidth<240&&box.offsetWidth>240;/* a large place looks for a sharper picture first */if(weak&&urls.length&&(!best||image.naturalWidth>best.width)){best={url:shown,width:image.naturalWidth};next();return;}if(weak&&best&&best.width>image.naturalWidth){shown=best.url;}function show(result){if(image._from!==shown&&!(best&&best.url===shown))return;image._done=true;image.setAttribute('data-from',shown);if(result){image.className=result.edge?'crisp edge':'crisp';image.src=result.url;}else if(image.src!==shown)image.src=shown;image.style.visibility='';letters.hidden=true;}polish(shown,box.offsetWidth,box.offsetHeight,show);};
    function begin(){if(abroad&&settings.picons)C.worldPicon(window.TVPicons,channel).forEach(function(logo){sizes[logo.url]=logo;offer(logo.url);});if(live){var match=C.picon(settings.picons&&piconMap,channel);offer(match.replace(/^http:\/\/epg\.ovh\//,'https://epg.ovh/'));offer(match);}offer(own);if(live)variants(channel).forEach(function(c){offer(artwork(c));});next();}
    // The list of pictures usually comes from memory; its first download must not hold the provider's own logos for long.
    if(abroad&&settings.picons&&!window.TVPicons)loadWorld().then(begin);else if(live&&!abroad&&settings.picons&&!piconMap){var started=false,start=function(){if(!started){started=true;begin();}};loadPicons().then(function(){if(started&&letters.hidden===false&&!urls.length){offer(C.picon(piconMap,channel).replace(/^http:\/\/epg\.ovh\//,'https://epg.ovh/'));next();}else start();});setTimeout(start,2500);}else begin();
    return box;
  }
  /** The UK and US list belongs to the application; it is read when the first such channel appears. */
  function loadWorld(){if(!worldLoad)worldLoad=new Promise(function(resolve){var script=el('script');script.src='picons-en.js';script.onload=function(){var all=0,hit=0;(state.catalogs.tv||[]).forEach(function(c){if(!/^U[KS]$/.test(C.country(c)))return;all++;if(C.worldPicon(window.TVPicons,c).length)hit++;});L.info('Picony','Dopasowano '+hit+' z '+all+' kanałów UK i US');resolve();};script.onerror=function(){L.error('Picony','Brak listy UK i US');resolve();};document.head.appendChild(script);});return worldLoad;}
  function host(url){return String(url).split('/')[2]||'';}
  /** Index of Polish channel logos: kept on the television for a week, then downloaded again. */
  function loadPicons(){
    if(piconMap||!settings.picons||Date.now()<piconRetry)return Promise.resolve();if(piconLoad)return piconLoad;
    piconLoad=TVStorage.load('picons').catch(function(){return null;}).then(function(saved){
      if(saved&&Date.now()-saved.time<7*86400000){piconMap=saved.map;return;}
      return task({type:'picons',url:PICONS}).then(function(map){piconMap=map;L.info('Picony','Pobrano listę: '+Object.keys(map).length+' nazw');TVStorage.save('picons',{time:Date.now(),map:map}).catch(function(){});},function(error){L.error('Picony',error.message);if(saved)piconMap=saved.map;else piconRetry=Date.now()+600000;});
    }).then(function(){piconLoad=null;if(piconMap)Object.setPrototypeOf(piconMap,null);if(piconMap&&state.catalogs.tv)piconReport();});return piconLoad;
  }
  function piconReport(){var all=0,hit=0;state.catalogs.tv.forEach(function(c){if(!/^[\s|]*pl\b/i.test(c.name)&&!/^[\s|]*pl\b/i.test(c.group))return;all++;if(C.picon(piconMap,c))hit++;});L.info('Picony','Dopasowano '+hit+' z '+all+' polskich kanałów');}
  /** Other qualities of the same station in the library: they often carry the logo or the guide this one lacks. */
  function variants(channel){var source=state.catalogs.tv;if(!source||channel.kind!=='tv')return[];if(!twins||twins.source!==source){twins={source:source,map:Object.create(null)};source.forEach(function(c){var key=C.twin(c.name);if(key)(twins.map[key]=twins.map[key]||[]).push(c);});}return(twins.map[C.twin(channel.name)]||[]).filter(function(c){return c.url!==channel.url;});}
  function marks(channel){return C.label(channel.name,channel.kind==='tv').tags.map(function(text){return el('span',text,'mark');});}
  function progressBar(){var bar=el('span',undefined,'progress');bar.appendChild(el('i'));return bar;}
  function setProgress(bar,done,total){bar.style.visibility=total>0?'visible':'hidden';bar.firstChild.style.width=(total>0?Math.max(0,Math.min(100,done/total*100)):0)+'%';}
  function sourceDialog(back){back=typeof back==='function'?back:null;menu('Dodaj źródło',[['Dodaj z telefonu · kod QR',phoneSource],['Konto Xtream Codes',function(){sourceForm(true);}],['Adres listy M3U',function(){sourceForm(false);}]],back);}
  function newAccount(type,server,user,password,remember){C.http(server);if(type==='xtream'&&(!user||!password))throw new Error('Wpisz login i hasło.');return{type:type,server:server,user:type==='xtream'?user:'',password:type==='xtream'?password:'',remember:remember,id:String(Date.now())+'-'+Math.random().toString(36).slice(2)};}
  function drawQr(text){var code=qrcode(0,'M'),canvas=el('canvas',undefined,'qr'),cell=8,margin=4;code.addData(text);code.make();var count=code.getModuleCount(),draw=canvas.getContext('2d');canvas.width=canvas.height=(count+margin*2)*cell;canvas.setAttribute('role','img');canvas.setAttribute('aria-label','Kod QR z adresem formularza');draw.fillStyle='#fff';draw.fillRect(0,0,canvas.width,canvas.height);draw.fillStyle='#000';for(var y=0;y<count;y++)for(var x=0;x<count;x++)if(code.isDark(y,x))draw.fillRect((x+margin)*cell,(y+margin)*cell,cell,cell);return canvas;}
  function phoneSource(){
    var ticket;
    showModal('Dodaj listę z telefonu',function(root){root.appendChild(el('p','Uruchamianie połączenia z telefonem…'));root.appendChild(button('Anuluj',closeModal,'menu-item'));});ticket=modalToken;
    cancelPairing=TVPhone.start({
      ready:function(session){if(ticket!==modalToken)return;empty(dialog);dialog.appendChild(el('h2','Dodaj listę z telefonu'));var row=el('div',undefined,'pairing'),copy=el('div');row.appendChild(drawQr(session.url));copy.appendChild(el('p','1. Połącz telefon z tą samą siecią co telewizor.'));copy.appendChild(el('p','2. Zeskanuj kod QR lub otwórz w telefonie:'));copy.appendChild(el('strong',session.url,'pairing-url'));copy.appendChild(el('p','3. Wpisz kod:'));copy.appendChild(el('strong',session.code,'pairing-code'));copy.appendChild(el('p','4. Wklej link M3U albo dane konta Xtream i wyślij. Kod działa 5 minut.'));row.appendChild(copy);dialog.appendChild(row);dialog.appendChild(button('Anuluj',closeModal,'menu-item'));first(dialog);},
      received:function(source){if(ticket!==modalToken)return;cancelPairing=null;closeModal();var account;try{account=newAccount(source.type,source.server,source.user,source.password,!!(window.crypto&&crypto.subtle));}catch(error){message(error.message);return;}importSource(account);},
      ended:function(reason){if(ticket!==modalToken)return;cancelPairing=null;menu('Dodaj listę z telefonu',[['Spróbuj ponownie',phoneSource],['Wpisz źródło pilotem',function(){sourceDialog();}]]);L.error('Telefon','Dodawanie listy: '+reason);dialog.insertBefore(el('p',pairingError(reason)),dialog.children[1]);}
    });
  }
  function sourceForm(xtream){showModal(xtream?'Konto Xtream Codes':'Adres listy M3U',function(root){var form=el('form');function input(label,type){var holder=el('label',label),field=el('input');field.type=type;field.autocomplete='off';field.spellcheck=false;holder.appendChild(field);form.appendChild(holder);return field;}var address=input(xtream?'Serwer http:// lub https://':'Adres listy M3U','url'),user,password;if(xtream){user=input('Login','text');password=input('Hasło','password');}var rememberLabel=el('label'),remember=el('input');remember.type='checkbox';remember.checked=!!(window.crypto&&crypto.subtle);rememberLabel.appendChild(remember);rememberLabel.appendChild(document.createTextNode('Zapamiętaj źródło na tym telewizorze'));form.appendChild(rememberLabel);var error=el('p','','error');form.appendChild(error);var actions=el('div',undefined,'actions'),cancel=button('Anuluj',closeModal),connect=button('Połącz',function(){submit();},'primary');actions.appendChild(cancel);actions.appendChild(connect);form.appendChild(actions);form.onsubmit=function(e){e.preventDefault();submit();};function submit(){var account;try{account=newAccount(xtream?'xtream':'m3u',address.value.trim(),xtream?user.value.trim():'',xtream?password.value:'',remember.checked);}catch(e){error.textContent=e.message;return;}closeModal();importSource(account);}root.appendChild(form);});}
  function guard(account){L.protect(account?[account.server,account.user,account.password].concat(hosts(account.server)):[]);}
  function hosts(server){try{var u=C.http(server),panel=C.panel(server);return[u.host,u.hostname].concat(panel?[panel.user,panel.password]:[]);}catch(ignore){return[];}}
  function counts(parts){return Object.keys(parts).map(function(kind){return title(kind)+' '+parts[kind].length;}).join(', ');}
  function importSource(account){var started=Date.now();guard(account);L.info('Źródło','Łączenie: '+(account.type==='xtream'?'konto Xtream':'lista M3U'));state.loading=true;state.ticket=null;setStatus('Łączenie ze źródłem…');showLoading();task({type:'catalog',account:account,section:'tv'},setStatus).then(function(result){state.loading=false;state.account=result.account;state.catalogs={};guideCache={};feed=null;sorted={};movieCache={};if(state.source!==account.server+account.user){if(state.source)state.recent=[];state.source=account.server+account.user;}state.places={};deadLogos={};slowHosts={};loads={};retryAt=0;snapshot={};newestCache=null;var parts=result.catalogs||{tv:result.items};L.info('Źródło','Pobrano w '+seconds(started)+': '+counts(parts));persist().then(function(){if(state.account===account||state.account===result.account)Object.keys(parts).forEach(function(kind){install(kind,parts[kind]);});});state.catalogs={};Object.keys(parts).forEach(function(kind){state.catalogs[kind]=kind==='tv'?parts[kind].filter(function(c){return!C.separator(c.name);}):parts[kind];});state.section='tv';state.group='';state.query='';state.series=null;state.onlyFavorites=false;state.items=state.catalogs.tv;catalog();},function(error){L.error('Źródło','Nie udało się po '+seconds(started)+': '+error.message);guard(state.account);state.loading=false;home();message(error.message);});}
  function seconds(started){return((Date.now()-started)/1000).toFixed(1)+' s';}
  function showLoading(){endPreview();listing=null;state.movie=null;empty(screen);backdrop('');topbar(state.section);var box=el('div',undefined,'loading');box.appendChild(el('div',undefined,'spinner'));box.appendChild(el('h1','Wczytywanie biblioteki…'));box.appendChild(el('p','Możesz przerwać pobieranie przyciskiem Wstecz.'));screen.appendChild(box);}
  function open(kind,playUrl,done){
    if(!state.account){home();sourceDialog();return;}state.section=kind;state.query='';state.series=null;state.onlyFavorites=false;state.home=false;state.finding=false;
    function ready(){state.loading=false;state.items=state.catalogs[kind];if(playUrl&&settings.lang[kind]&&indexOf(scoped(),playUrl)<0)settings.lang[kind]='';var fresh=kind!=='tv'&&newestOf().length,group=state.places[kind];if(group===undefined)group=fresh?NEW:'';if(playUrl||group===NEW&&!fresh||group&&group!==NEW&&!scoped().some(function(c){return c.group===group;}))group='';state.group=group;catalog(playUrl);if(playUrl)state.items.some(function(c){if(c.url!==playUrl)return false;play(c);return true;});if(done)done();}
    if(state.catalogs[kind]){ready();return;}state.loading=true;showLoading();var ticket=state.ticket={};
    ensure(kind).then(function(){if(state.loading&&state.ticket===ticket)ready();},function(error){if(!state.loading||state.ticket!==ticket)return;state.loading=false;home();message(error.message);});
  }
  /** Section from memory, from the television's storage or from the provider; parallel requests share one download. */
  function ensure(kind){
    if(state.catalogs[kind])return Promise.resolve();if(loads[kind])return loads[kind];var id=state.account.id,mine=loads;
    var job=TVStorage.load('catalog-'+kind).catch(function(){return null;}).then(function(saved){
      // Catalogues saved before 2.6.0 may hold live film channels among the films.
      function use(){if(state.account&&state.account.id===id)state.catalogs[kind]=saved.items;}if(saved&&saved.source===id){if(saved.version===3||saved.version===2&&kind==='tv'){use();return;}
      // Version 2 lacks the year and the rating; it still serves when the provider does not answer.
      if(saved.version===2)return download(kind).catch(use);}return download(kind);
    });mine[kind]=job;function finished(){delete mine[kind];}job.then(finished,finished);return job;
  }
  function download(kind){
    var account=state.account,id=account.id,started=Date.now();return task({type:'catalog',account:account,section:kind},function(text){if(state.loading&&state.section===kind)setStatus(text);}).then(function(result){if(!state.account||state.account.id!==id)return;var parts=result.catalogs||{};if(result.items)parts[kind]=result.items;if(!parts[kind])parts[kind]=[];L.info('Biblioteka','Pobrano w '+seconds(started)+': '+counts(parts));Object.keys(parts).forEach(function(name){install(name,parts[name]);});},function(error){L.error('Biblioteka',title(kind)+' po '+seconds(started)+': '+error.message);throw error;});
  }
  function install(kind,items){
    if(kind==='tv')items=items.filter(function(c){return!C.separator(c.name);});state.catalogs[kind]=items;persistCatalog(kind,items);var fresh=C.newest(items,20),dated=!!fresh.length;if(!dated)fresh=items.filter(function(c){return c.logo&&!C.adult(c);}).slice(0,20);
    snapshot[kind]={count:items.length,dated:dated,items:kind==='tv'?firstStations(items):fresh.map(brief),time:Date.now()};if(state.account.remember)TVStorage.save('home',{source:state.account.id,parts:snapshot}).catch(function(){});
    items.forEach(function(c){if(state.favorites[c.url]===true)state.favorites[c.url]=brief(c);});
  }
  function firstStations(items){var seen={},list=[];items.some(function(c){var key=C.twin(c.name)||c.url;if(!seen[key]&&playable(c)&&!C.adult(c)){seen[key]=true;list.push(brief(c));}return list.length>=16;});return list;}
  /** Enough of a title for a home card; episodes of playlist series stay in the catalogue. */
  function brief(c){var copy={};Object.keys(c).forEach(function(key){if(key!=='episodes'&&key!=='details'&&c[key])copy[key]=c[key];});copy.group=c.group||'';copy.name=c.name;return copy;}
  /** Fetches new films and series for the start page twice a day, one section at a time and never during playback. */
  function prefetch(){
    if(!state.home||state.playing||!state.account||loads.busy||Date.now()<retryAt)return;var mine=loads,kind=['movie','series'].filter(function(name){return!snapshot[name]||Date.now()-snapshot[name].time>FRESH;})[0];if(!kind)return;mine.busy=true;
    (loads[kind]||download(kind)).then(function(){mine.busy=false;mine.failed=false;if(mine!==loads)return;fillHome();prefetch();},function(){mine.busy=false;mine.failed=true;retryAt=Date.now()+600000;if(mine===loads)fillHome();});
  }
  function refresh(){if(!state.account){sourceDialog();return;}showModal('Odświeżyć bibliotekę?',function(root){root.appendChild(el('p','Kanały zostaną pobrane teraz, a nowe filmy i seriale pojawią się po wejściu na stronę główną.'));var actions=el('div',undefined,'actions');actions.appendChild(button('Anuluj',closeModal));actions.appendChild(button('Odśwież',function(){var oldFavorites=state.favorites;var account=state.account;account.id=String(Date.now());closeModal();importSource(account);state.favorites=oldFavorites;}));root.appendChild(actions);});}
  function listView(){return state.section==='tv'||!!state.series||settings.view[state.section]==='list';}
  /** What the section holds after the language filter, or everything that answers the query. */
  function scoped(){
    if(state.query){if(!found||found.source!==state.items||found.query!==state.query)found={source:state.items,query:state.query,list:C.search(state.items,state.query,settings.lang[state.section])};return found.list;}
    var code=state.series?'':settings.lang[state.section]||'';if(!code)return state.items;if(scope&&scope.source===state.items&&scope.code===code)return scope.list;
    var codes=tonguesOf().codes,list=state.items.filter(function(c,index){return codes[index]===code;});scope={source:state.items,code:code,list:list.length?list:state.items};return scope.list;
  }
  function tonguesOf(){if(!tongues||tongues.source!==state.items){tongues=C.languages(state.items);tongues.source=state.items;}return tongues;}
  function titleMode(){return state.section==='tv'||state.series?'provider':settings.titles[state.section]||'provider';}
  function ordered(){var mode=titleMode(),items=scoped();if(sorted.source!==items||sorted.mode!==mode)sorted={source:items,mode:mode,items:C.sortTitles(items,mode)};return sorted.items;}
  function newestOf(){var items=scoped();if(!newestCache||newestCache.source!==items)newestCache={source:items,list:C.newest(items,200)};return newestCache.list;}
  function groupName(group){if(group===NEW)return'Ostatnio dodane';var b=C.bouquet(group);return[b.land,[b.name].concat(b.tags).join(' ')].filter(Boolean).join(' · ');}
  /** Country, name, quality and number of titles of a bouquet, each in its own place. */
  function groupLine(b,name,group,size){var parts=group&&group===name&&!state.series?C.bouquet(name):{land:'',name:name,tags:[]};if(parts.land)b.appendChild(el('i',parts.land,'land'));b.appendChild(el('span',parts.name));parts.tags.forEach(function(tag){b.appendChild(el('i',tag,'land'));});b.appendChild(el('small',number(size)));}
  function filtered(){var fresh=state.group===NEW,rows=fresh?C.sortTitles(newestOf(),titleMode()):ordered();if((fresh||!state.group)&&!state.onlyFavorites)return rows;var shows=state.onlyFavorites?savedShows():null;return rows.filter(function(c){return(fresh||!state.group||c.group===state.group)&&(!shows||isSaved(c,shows));});}
  function groupsOf(){var mode=state.sort[state.section]||'provider',items=scoped();if(!grouped||grouped.source!==items||grouped.mode!==mode)grouped={source:items,mode:mode,list:C.categories(items,mode)};return grouped.list;}
  function indexOf(rows,url){var at=-1;if(url)rows.some(function(c,index){if(c.url!==url)return false;at=index;return true;});return at;}
  function tongueName(code){return code==='-'?TONGUES[code]:code+(TONGUES[code]?' · '+TONGUES[code]:'');}
  function chooseTongue(){var kind=state.section,now=settings.lang[kind]||'';menu('Język · '+title(kind),[[(now?'○ ':'● ')+'Wszystkie',function(){pick('');},number(state.items.length)]].concat(tonguesOf().list.slice(0,24).map(function(row){return[(now===row.code?'● ':'○ ')+tongueName(row.code),function(){pick(row.code);},number(row.count)];})));function pick(code){settings.lang[kind]=code;saveSettings();if(state.group!==NEW)state.group=state.places[kind]='';applied(kind);}}
  function catalog(focusUrl){
    if(state.section!=='tv')endPreview();state.home=false;state.finding=false;state.movie=null;empty(screen);liveCard=null;listing=null;clearTimeout(browseTimer);backdrop('');
    var tools=[round('star',state.onlyFavorites?'Pokaż wszystkie':'Ulubione',function(){state.onlyFavorites=!state.onlyFavorites;state.group=state.series||state.query||state.onlyFavorites?'':state.places[state.section]||'';catalog();},state.onlyFavorites)],chosen=settings.lang[state.section]||'',mode=titleMode();
    if(!state.series&&!state.query&&(chosen||tonguesOf().list.filter(function(row){return row.code!=='-';}).length>1))tools.push(pill('globe','Język',!chosen?'Język':chosen==='-'?'Inne':chosen,chooseTongue,!!chosen));
    tools.push(pill('sort','Sortuj',mode==='provider'?'Sortuj':'Sortuj: '+SHORT[mode],sort,mode!=='provider'));topbar(state.section,tools);
    var head=el('div',undefined,'catalog-head'),heading=el('h2','','catalog-title'),selected=el('span','','selected');head.appendChild(heading);head.appendChild(selected);screen.appendChild(head);marksRow=null;if(state.series)screen.appendChild(seriesHead(state.series));
    var body=el('div',undefined,'catalog-body'),groups=el('aside',undefined,'bouquets'),main=el('div',undefined,'catalog-main'),live=state.section==='tv',shows=state.onlyFavorites?savedShows():null,pool=shows?scoped().filter(function(c){return isSaved(c,shows);}):scoped(),categories=shows?C.categories(pool,state.sort[state.section]||'provider'):groupsOf();
    // Only bouquets that hold favourites are listed beside the favourites.
    if(shows&&!categories.some(function(g){return g.name===state.group;}))state.group='';
    function count(n){return live?plural(n,'kanał','kanały','kanałów'):state.series?plural(n,'odcinek','odcinki','odcinków'):plural(n,'pozycja','pozycje','pozycji');}
    function show(group){
      state.group=group;if(!state.series&&!state.onlyFavorites)state.places[state.section]=group;if(marksRow)marksRow.draw();clearTimeout(browseTimer);
      Array.prototype.forEach.call(groups.children,function(b){b.classList.toggle('active',b._group===group);});heading.textContent=(state.series?clean(state.series):title(state.section))+(state.onlyFavorites?' · Ulubione':'')+(group?' · '+groupName(group):'')+(state.query?' · „'+state.query+'”':'');
      var rows=filtered(),wanted=focusUrl||live&&(state.preview&&state.preview.url||lastLive);empty(main);listing=scrollList(rows,Math.max(0,indexOf(rows,wanted)),function(channel,index){selected.textContent=(listView()?'':clean(channel)+'  ·  ')+number(index+1)+' / '+number(rows.length);if(!listView())backdrop(artwork(channel));});main.appendChild(listing.node);listing.mount();setStatus(count(rows.length));if(!rows.length)selected.textContent='';return rows;
    }
    function bouquet(name,group,size){
      var b=button('',function(){if(state.group!==group)show(group);listing.focus();},state.group===group?'active':'');b._group=group;b.setAttribute('aria-label',name+', '+count(size));groupLine(b,name,group,size);groups.appendChild(b);if(state.series&&group){b._season=group;b._star=function(){b.classList.toggle('saved',isSaved(seasonOf(group)));};b._star();}
      // Resting on a bouquet shows its contents, as on Fire TV; quick passes are skipped.
      b.addEventListener('focus',function(){clearTimeout(browseTimer);if(state.group!==group)browseTimer=setTimeout(function(){if(document.activeElement===b){focusUrl='';show(group);}},350);});
    }
    bouquet(state.series?'Wszystkie odcinki':state.query?'Wszystkie wyniki':'Cała oferta','',pool.length);if(!shows&&!live&&!state.series&&!state.query&&newestOf().length)bouquet('Ostatnio dodane',NEW,newestOf().length);categories.forEach(function(g){bouquet(g.name,g.name,g.count);});body.appendChild(groups);body.appendChild(main);if(live){liveCard=nowCard();body.appendChild(liveCard.node);}screen.appendChild(body);
    var rows=show(state.group),active=groups.querySelector('.active');if(active)groups.scrollTop=Math.max(0,active.offsetTop-groups.offsetTop-groups.clientHeight/2);
    if(liveCard)beginPreview(rows,focusUrl&&rows[indexOf(rows,focusUrl)]);if(rows.length)listing.focus();else first(groups);
  }
  /** One long list with a scrollbar. Only the rows near the screen exist, so 300 000 titles move as fast as ten. */
  function scrollList(rows,index,changed){
    var node=el('div',undefined,'catalog-items'),track=el('div',undefined,'track'),rail=el('div',undefined,'rail'),thumb=el('i'),live=listView(),columns=live?1:6,lines=Math.ceil(rows.length/columns),cards={},base=0,y=0,height=0,line=1,cell=0,full=1,timer,mode=titleMode(),down=mode==='za',letters=null;
    rail.appendChild(thumb);node.appendChild(track);node.appendChild(rail);if(!rows.length)node.appendChild(el('p',state.onlyFavorites?'Brak ulubionych. Dodaj je żółtym przyciskiem pilota.':state.query?'Nic nie znaleziono. Spróbuj krótszej nazwy.':'Brak pozycji w tym miejscu.','empty'));
    if((mode==='az'||down)&&rows.length>40){
      letters=el('div',undefined,'alphabet');node.classList.add('lettered');var signs='#ABCDEFGHIJKLMNOPQRSTUVWXYZ'.split('');if(down)signs.reverse();var starts=signs.map(function(sign){return C.letterIndex(rows,sign.toLowerCase(),down);});
      signs.forEach(function(sign,at){var from=starts[at],b=button(sign,focus,from>=(at+1<signs.length?starts[at+1]:rows.length)?'none':'');b.setAttribute('aria-label','Litera '+sign);b._from=from;b.addEventListener('focus',function(){jump(Math.min(from,rows.length-1));});letters.appendChild(b);});node.appendChild(letters);
    }
    function mark(){if(!letters)return;var hit=null;Array.prototype.forEach.call(letters.children,function(b){if(b._from<=index&&b.className.indexOf('none')<0)hit=b;b.classList.remove('here');});if(hit)hit.classList.add('here');return hit;}
    function jump(to){index=to;y=Math.max(0,Math.min(Math.floor(to/columns),lines-full))*line;draw();mark();changed(rows[index],index);}
    function draw(){
      var from=Math.max(0,Math.floor(y/line)-1),to=Math.min(lines-1,from+full+3),rebase=Math.abs(from-base)>5000;
      if(rebase){base=from;track.classList.add('still');}
      Object.keys(cards).forEach(function(key){var at=Math.floor(key/columns);if(at<from||at>to){track.removeChild(cards[key]);delete cards[key];}else if(rebase)cards[key].style.top=(at-base)*line+'px';});
      for(var i=from*columns;i<Math.min(rows.length,(to+1)*columns);i++)if(!cards[i]){var card=cardFor(rows[i],live);card._index=i;card.style.top=(Math.floor(i/columns)-base)*line+'px';card.style.left=(i%columns)*cell+'px';if(!live){card.style.width=cell-22*scale()+'px';card.style.height=line-14*scale()+'px';}card.addEventListener('focus',focused);cards[i]=card;track.appendChild(card);}
      track.style.transform='translateY('+-(y-base*line)+'px)';if(rebase){track.getBoundingClientRect();track.classList.remove('still');}
      rail.hidden=lines<=full;var size=Math.max(40,height*full/lines);thumb.style.height=size+'px';thumb.style.transform='translateY('+(lines>full?y/((lines-full)*line)*(height-size):0)+'px)';
      clearTimeout(timer);timer=setTimeout(settle,150);
    }
    // Logos and programme are requested when the list rests, not for every row passed on the way.
    function settle(){if(!document.contains(node))return;Object.keys(cards).forEach(function(key){if(cards[key]._load){cards[key]._load();cards[key]._load=null;}});if(liveCard&&!settings.preview&&rows[index])liveCard.show(rows[index]);}
    function reveal(){var at=Math.floor(index/columns),spare=full>3?1:0,top=y/line;if(at-spare<top)y=(at-spare)*line;else if(at+1+spare>top+full)y=(at+1+spare-full)*line;y=Math.max(0,Math.min(y,(lines-full)*line));draw();}
    function focused(event){index=event.currentTarget._index;reveal();node.scrollTop=0;mark();changed(rows[index],index);}
    function focus(){if(!rows.length)return;reveal();cards[index].focus();node.scrollTop=0;}
    return{node:node,focus:focus,at:function(){return index;},
      mount:function(){height=node.clientHeight-12;cell=(node.clientWidth-(rail.offsetWidth||8)-(letters?78:22)*scale())/columns;line=live?114*scale():(cell-22*scale())*1.5+68*scale();if(window.innerWidth<=1400&&live)line=76;full=Math.max(1,Math.floor((height+14*scale())/line));reveal();settle();if(rows[index])changed(rows[index],index);},
      shown:function(card){var box=card.getBoundingClientRect(),area=node.getBoundingClientRect();return box.bottom>area.top+8&&box.top<area.bottom-8;},
      /** Returns false when the key leaves the list. */
      move:function(code){
        var here=document.activeElement;if(letters&&here.parentNode===letters){if(code===37){focus();return true;}var other=code===38||code===427||code===33?here.previousSibling:code===39?null:here.nextSibling;if(other)other.focus();return true;}
        var next=index,column=index%columns,far=stride();if(letters&&code===39&&(column===columns-1||index===rows.length-1)){(mark()||letters.firstChild).focus();return true;}
        if(code===38)next=index<columns?-1:Math.max(column,index-columns*far);else if(code===40)next=Math.floor(index/columns)<lines-1?Math.min(rows.length-1,index+columns*Math.min(far,lines-1-Math.floor(index/columns))):index;else if(code===37){if(!column)return false;next--;}else if(code===39){if(column<columns-1&&index<rows.length-1)next++;}else next=Math.max(0,Math.min(rows.length-1,index+(code===428||code===34?1:-1)*full*columns));if(next<0)return false;if(next!==index){index=next;focus();}return true;}};
  }
  /** Rows per key press: a held arrow speeds up, a single press always moves by one. */
  function stride(){var n=held.times;return n<8?1:n<20?2:n<40?5:n<70?15:40;}
  function scale(){return window.innerWidth<=1400?2/3:1;}
  function cardFor(channel,live){
    var card=button('',function(){select(channel);},live?'channel':'poster'),shown=C.label(channel.name,channel.kind==='tv').name;card._channel=channel;card.setAttribute('aria-label',channel.name);
    if(live){
      var slot=el('span',undefined,'logo'),copy=el('span',undefined,'copy'),line=el('span',undefined,'line'),schedule=el('span',channel.kind==='tv'?'':[channel.duration?C.length(channel.duration):'',channel.plot||channel.group].filter(Boolean).join(' · '),'schedule'),bar=progressBar(),saved=state.progress[channel.url];
      line.appendChild(el('strong',shown));marks(channel).forEach(function(mark){line.appendChild(mark);});copy.appendChild(line);copy.appendChild(schedule);copy.appendChild(bar);card.appendChild(slot);card.appendChild(copy);setProgress(bar,saved&&channel.kind!=='tv'?saved.position:0,saved&&channel.kind!=='tv'?saved.duration||0:0);if(state.preview&&state.preview.url===channel.url)card.classList.add('previewing');
      card._load=function(){card.replaceChild(logoBox(channel),slot);if(channel.kind!=='tv'||!playable(channel))return;loadGuide(channel,false).then(function(programs){var now=Date.now()/1000,current=C.nowNext(programs,now).now;schedule.textContent=C.summary(programs,now);if(current)setProgress(bar,now-current.start,current.end-current.start);},function(){schedule.textContent='Brak programu TV';});};
    }else{
      var art=el('span',undefined,'art'),name=el('span',shown),image=el('img');name.setAttribute('aria-hidden','true');image.alt='';image.hidden=true;image.onload=function(){image.hidden=false;name.hidden=true;};art.appendChild(name);art.appendChild(image);card.appendChild(art);card.appendChild(el('strong',shown));var seen=state.progress[channel.url];if(seen&&seen.duration){var done=progressBar();setProgress(done,seen.position,seen.duration);art.appendChild(done);}
      card._load=function(){var url=artwork(channel);if(url)image.src=url;};
    }
    starOn(card,isSaved(channel));card.addEventListener('contextmenu',function(e){e.preventDefault();options(channel);});return card;
  }
  function starOn(card,on){var star=card.querySelector('.star');if(on&&!star)card.appendChild(el('span','★','star'));else if(!on&&star)card.removeChild(star);}
  /** Artwork and description of the series, with its whole-series and whole-season favourites. */
  function seriesHead(series){
    var box=el('div',undefined,'series-head'),info=series.details||{},copy=el('div',undefined,'series-copy'),actions=el('div',undefined,'series-actions');var meta=[info.year,info.genre,info.rating?'★ '+info.rating:''].filter(Boolean).join('  ·  ');if(meta)copy.appendChild(el('p',meta,'meta'));copy.appendChild(el('p',info.plot||plural(state.items.length,'odcinek','odcinki','odcinków'),'plot'));var cover=C.link(info.cover)||artwork(series);if(cover){var image=el('img');image.alt='';image.onerror=function(){image.hidden=true;};image.src=cover;box.appendChild(image);}box.appendChild(copy);
    var whole=button('',function(){saveWhole(series);}),season=button('',function(){favorite(seasonOf(shownSeason()));});actions.appendChild(whole);actions.appendChild(season);box.appendChild(actions);backdrop(C.link(info.backdrop)||cover);
    marksRow={draw:function(){var group=shownSeason();mark(whole,!!state.favorites[series.url],'Cały serial');season.hidden=!group;if(group)mark(season,isSaved(seasonOf(group)),group);}};
    function mark(b,on,name){b.classList.toggle('on',on);b.textContent=(on?'★ ':'☆ ')+name+(on?' w ulubionych':' do ulubionych');}
    marksRow.draw();return box;
  }
  /** Season whose episodes are listed; a series with one season needs no choice. */
  function shownSeason(){if(state.group)return state.group;var first=state.items[0]&&state.items[0].group;return first&&state.items.every(function(c){return c.group===first;})?first:'';}
  /** Picture, programme and description of the previewed channel, beside the list. */
  function nowCard(){
    var node=el('aside',undefined,'now'),picture=el('div',undefined,'picture'),copy=el('div',undefined,'now-copy'),head=el('div',undefined,'now-head'),name=el('strong','','now-name'),live=el('span','','live-chip'),title=el('h3',''),times=el('div',undefined,'now-times'),range=el('span',''),left=el('span',''),bar=progressBar(),text=el('p','','plot'),next=el('p','','now-next'),shown=null;
    head.appendChild(name);head.appendChild(live);times.appendChild(range);times.appendChild(left);[head,title,times,bar,text,next,el('small',settings.preview?'OK — podgląd, drugie OK — pełny ekran':'OK — oglądaj · Info — opcje')].forEach(function(part){copy.appendChild(part);});node.appendChild(picture);node.appendChild(copy);
    function fill(programs){var now=Date.now()/1000,pair=C.nowNext(programs,now),p=pair.now;title.textContent=p?p.title:'Brak informacji o programie';range.textContent=p?C.clock(p.start)+' – '+C.clock(p.end):'';left.textContent=p?'Do końca: '+Math.max(1,Math.ceil((p.end-now)/60))+' min':'';setProgress(bar,p?now-p.start:0,p?p.end-p.start:0);text.textContent=p?p.description:'';next.textContent=pair.next?'Potem  '+C.clock(pair.next.start)+'  '+pair.next.title:'';}
    function guide(){var channel=shown;if(channel)loadGuide(channel,false).then(function(programs){if(shown===channel)fill(programs);},function(){if(shown===channel)fill([]);});}
    return{node:node,picture:picture,refresh:guide,
      show:function(channel){if(shown&&shown.url===channel.url)return;shown=channel;empty(picture);picture.appendChild(logoBox(channel));name.textContent=clean(channel);fill([]);title.textContent='Wczytywanie programu…';guide();Array.prototype.forEach.call(screen.querySelectorAll('.channel'),function(row){row.classList.toggle('previewing',settings.preview&&!!row._channel&&row._channel.url===channel.url);});},
      say:function(message){live.textContent=message||'NA ŻYWO';live.classList.toggle('on',!message);live.hidden=!settings.preview;}};
  }
  function playable(channel){return channel.kind==='tv'&&!/^\s*#{2,}.*#{2,}\s*$/.test(channel.name);}
  /** Keeps the running preview while the list changes; otherwise starts the last watched or the first channel. */
  function beginPreview(rows,wanted){
    if(!settings.preview){liveCard.say('');var shown=wanted||rows[0];if(shown)liveCard.show(shown);else liveCard.node.hidden=true;return;}
    if(state.preview){liveCard.show(state.preview);liveCard.say(failed?'Brak obrazu':preparing?'Wczytywanie…':'');place();return;}
    var channel=wanted&&playable(wanted)?wanted:null;if(!channel)rows.some(function(c){if(c.url!==lastLive)return false;channel=c;return true;});if(!channel)channel=rows.filter(playable)[0];if(channel)preview(channel);else liveCard.node.hidden=true;
  }
  function preview(channel){seat='';liveCard.node.hidden=false;liveCard.show(channel);state.preview=channel;lastLive=channel.url;document.getElementById('player').hidden=false;place();launch(channel);}
  function endPreview(){if(!state.preview)return;state.preview=null;halt();document.getElementById('player').hidden=true;document.getElementById('player').className='';place();}
  /** AVPlay draws in 1920x1080 coordinates whatever the page size; the page leaves the same area to the picture. */
  function place(){var node=document.getElementById('player'),small=state.preview&&liveCard,box=small?liveCard.picture.getBoundingClientRect():null,scale=1920/window.innerWidth;node.className=small?'preview':'';['left','top','width','height'].forEach(function(side){node.style[side]=box?box[side]+'px':'';});var player=av();if(player)try{if(box)player.setDisplayRect(Math.round(box.left*scale),Math.round(box.top*scale),Math.round(box.width*scale),Math.round(box.height*scale));else player.setDisplayRect(0,0,1920,1080);}catch(ignore){}}
  function vodAccount(channel){if(state.account&&state.account.type==='xtream'&&channel.streamId)return{account:state.account,id:channel.streamId};try{var u=C.http(channel.url),m=/^(.*\/)movie\/([^\/]+)\/([^\/]+)\/(\d+)\.[a-z0-9]+$/i.exec(u.pathname);return m?{account:{server:u.origin+m[1],user:decodeURIComponent(m[2]),password:decodeURIComponent(m[3])},id:m[4]}:null;}catch(ignore){return null;}}
  /** Film page: artwork, facts and description; playback always uses the library stream. */
  function movie(channel,from){
    var info=movieCache[channel.url]||{};endPreview();state.movie=channel;state.movieFrom=from||'catalog';state.home=false;state.finding=false;state.section='movie';empty(screen);liveCard=null;listing=null;clearTimeout(browseTimer);topbar('movie');
    var page=el('div',undefined,'movie'),art=el('div',undefined,'movie-art'),copy=el('div',undefined,'movie-copy'),cover=C.link(info.cover)||artwork(channel),actions=el('div',undefined,'movie-actions'),saved=state.progress[channel.url];
    art.appendChild(el('span',channel.name));if(cover){var image=el('img');image.alt='';image.onerror=function(){image.hidden=true;};image.src=cover;art.appendChild(image);}backdrop(C.link(info.backdrop)||cover);
    copy.appendChild(el('h1',info.title||clean(channel)));copy.appendChild(el('p',[info.year,info.duration?C.length(info.duration):'',info.rating?'★ '+info.rating:'',info.genre||channel.group].filter(Boolean).join('  ·  '),'meta'));
    actions.appendChild(button(saved?'Wznów od '+C.position(saved.position):'Odtwórz',function(){play(channel);},'primary'));if(saved)actions.appendChild(button('Od początku',function(){delete state.progress[channel.url];play(channel);}));actions.appendChild(button(isSaved(channel)?'★ W ulubionych':'☆ Do ulubionych',function(){favorite(channel);}));copy.appendChild(actions);
    var bar=progressBar();copy.appendChild(bar);setProgress(bar,saved?saved.position:0,saved?saved.duration||0:0);
    copy.appendChild(el('p',info.plot||(info.loaded?'Dostawca nie podał opisu filmu.':'Pobieranie opisu…'),'plot'));[['Reżyseria',info.director],['Obsada',info.cast]].forEach(function(row){if(!row[1])return;var line=el('p',undefined,'credit');line.appendChild(el('small',row[0]));line.appendChild(document.createTextNode(row[1]));copy.appendChild(line);});
    page.appendChild(art);page.appendChild(copy);screen.appendChild(page);setStatus(channel.group||'Film');first(actions);if(info.loaded)return;
    facts(channel).then(function(){if(state.movie===channel&&!state.playing&&modal.hidden){var at=Array.prototype.indexOf.call(actions.children,document.activeElement);movie(channel,state.movieFrom);var again=screen.querySelectorAll('.movie-actions button')[at];if(again)again.focus();}});
  }

  function sortBouquets(kind,back){choose('Kolejność bukietów · '+title(kind),BOUQUETS,state.sort[kind]||'provider',function(mode){state.sort[kind]=mode;persist();applied(kind,back);},back);}
  function sortTitles(kind,back){choose('Kolejność tytułów · '+title(kind),TITLES,settings.titles[kind]||'provider',function(mode){settings.titles[kind]=mode;saveSettings();applied(kind,back);},back);}
  function chooseView(kind,back){choose('Widok · '+title(kind),VIEWS,settings.view[kind]||'grid',function(view){settings.view[kind]=view;saveSettings();applied(kind,back);},back);}
  /** Rebuilds the visible catalogue, then returns to the settings page the change came from. */
  function applied(kind,back){closeModal();if(!state.home&&!state.movie&&!state.loading&&!state.playing&&!state.finding&&state.section===kind)catalog();if(back)back();}
  function sort(){
    var kind=state.section,now=settings.titles[kind]||'provider';if(kind==='tv'||state.series){sortBouquets(kind);return;}
    menu('Sortuj · '+title(kind),TITLES.map(function(pair){return[(now===pair[0]?'● ':'○ ')+pair[1],function(){
      if((pair[0]==='year'||pair[0]==='rating'||pair[0]==='added')&&!state.items.some(function(c){return pair[0]==='year'?c.year||/(19|20)\d\d/.test(c.name):c[pair[0]];})){message('Dostawca nie podaje tej informacji dla tej sekcji, więc nie ma według czego sortować.',sort);return;}
      settings.titles[kind]=pair[0];saveSettings();applied(kind);}];}).concat([['Kolejność bukietów…',function(){sortBouquets(kind,sort);},label(BOUQUETS,state.sort[kind])],['Widok…',function(){chooseView(kind,sort);},label(VIEWS,settings.view[kind])]]));}
  function librarySettings(){var rows=[['TV: kolejność bukietów',function(){sortBouquets('tv',librarySettings);},label(BOUQUETS,state.sort.tv)]];[['movie','Filmy'],['series','Seriale']].forEach(function(pair){var kind=pair[0],name=pair[1];rows.push([name+': kolejność kategorii',function(){sortBouquets(kind,librarySettings);},label(BOUQUETS,state.sort[kind])],[name+': kolejność tytułów',function(){sortTitles(kind,librarySettings);},label(TITLES,settings.titles[kind])],[name+': widok',function(){chooseView(kind,librarySettings);},label(VIEWS,settings.view[kind])]);});menu('Biblioteka: kolejność i widok',rows,settingsMenu);}
  function chooseStable(back,done){choose('Stabilny odbiór',STABLE,settings.stable,function(value){settings.stable=value;steadyFailed={};saveSettings();if(done)done();else back();},back);dialog.insertBefore(el('p','Telewizor pobiera kanał w krótkich częściach i może mieć kilka sekund zapasu. Kanał włącza się wolniej, a obraz jest trochę opóźniony. Jeśli dostawca nie podaje kanału w ten sposób, aplikacja sama wraca do zwykłego odbioru.'),dialog.children[1]);}
  function chooseSwitching(){choose('Zmiana wersji przy zacinaniu',SWITCHING,settings.switching,function(value){settings.switching=value;saveSettings();settingsMenu();},settingsMenu);dialog.insertBefore(el('p','Gdy kanał zatrzyma się trzy razy w ciągu trzech minut, aplikacja włączy jego lżejszą wersję, np. HD zamiast FHD. Wersji wybranej ręcznie nie zmienia.'),dialog.children[1]);}
  function chooseDisplay(back){choose('Format obrazu',DISPLAY,settings.display,function(mode){settings.display=mode;saveSettings();applyDisplay();back();},back);}
  function choosePicons(){choose('Picony kanałów',PICONSET,settings.picons,function(value){settings.picons=value;piconRetry=0;deadLogos={};slowHosts={};saveSettings();applied('tv',settingsMenu);},settingsMenu);dialog.insertBefore(el('p','Aplikacja dopasowuje picony kanałów polskich, brytyjskich i amerykańskich po nazwie. Obrazki pochodzą z serwisu epg.ovh i publicznej bazy iptv-org (m.in. Wikimedia, Imgur). Są pobierane bezpośrednio przez telewizor. Dane Twojego konta nie są tam wysyłane.'),dialog.children[1]);}
  function applyDisplay(){var player=av();if(player){try{player.setDisplayMethod(settings.display);}catch(ignore){try{player.setDisplayMethod('PLAYER_DISPLAY_MODE_LETTER_BOX');}catch(ignored){}}}else document.getElementById('html-player').className=settings.display==='PLAYER_DISPLAY_MODE_FULL_SCREEN'?'fill':'';}
  function guideSettings(){showModal('Program TV (EPG)',function(root){root.appendChild(el('p','Jeśli dostawca nie udostępnia programu TV, podaj link do pliku XMLTV (.xml lub .xml.gz). Kanały są dopasowywane po identyfikatorze EPG albo po nazwie.'));var holder=el('label','Link XMLTV'),field=el('input');field.type='url';field.autocomplete='off';field.value=settings.epg;holder.appendChild(field);root.appendChild(holder);var error=el('p','','error');root.appendChild(error);
    root.appendChild(button('Wstaw polskie EPG (epg.ovh)',function(){field.value=PUBLIC_EPG;field.focus();},'menu-item'));var actions=el('div',undefined,'actions');actions.appendChild(button('Anuluj',settingsMenu));if(settings.epg)actions.appendChild(button('Usuń link',function(){save('');}));actions.appendChild(button('Zapisz',function(){var value=field.value.trim();if(value)try{value=C.http(value).toString();}catch(e){error.textContent=e.message;return;}save(value);}));root.appendChild(actions);
    function save(value){settings.epg=value;feed=null;guideCache={};saveSettings();applied('tv',settingsMenu);}
  },settingsMenu);}
  function accountInfo(){if(!state.account){message('Nie dodano jeszcze źródła.',settingsMenu);return;}var a=state.account,host='';try{host=C.http(a.server).host;}catch(ignore){}var lines=['Źródło: '+host,'Rodzaj: '+(a.type==='xtream'?'konto Xtream Codes':'lista M3U')];if(a.expires)lines.push('Ważne do: '+new Date(a.expires*1000).toLocaleDateString('pl-PL'));if(a.connections)lines.push('Jednoczesne połączenia: '+a.connections);[['tv','Kanały TV'],['movie','Filmy'],['series','Seriale']].forEach(function(pair){lines.push(pair[1]+': '+(state.catalogs[pair[0]]?number(state.catalogs[pair[0]].length):'wczytają się po otwarciu sekcji'));});lines.push('',a.remember?'Dane dostępu są zapisane na telewizorze w postaci zaszyfrowanej.':'Źródło działa tylko do zamknięcia aplikacji.');message(lines.join('\n'),settingsMenu);}
  /** What the log needs to be useful, without the address, login or password. */
  function device(){
    function ability(name){try{return tizen.systeminfo.getCapability(name)||'';}catch(ignore){return'';}}var a=state.account,agent=navigator.userAgent,chrome=/Chrome\/(\d+)/.exec(agent),platform=/Tizen (\d+(?:\.\d+)?)/.exec(agent),rows=[['Aplikacja','Samsung '+VERSION],['Model',ability('http://tizen.org/system/model_name')||'nieznany'],['Tizen',ability('http://tizen.org/feature/platform.version')||platform&&platform[1]||'nieznany'],['Oprogramowanie',ability('http://tizen.org/system/build.string')||'nieznane'],['Silnik','Chromium '+(chrome?chrome[1]:'?')+', okno '+window.innerWidth+'×'+window.innerHeight],['Sieć',network()]];
    rows.push(['Źródło',a?(a.type==='xtream'?'konto Xtream':C.panel(a.server)?'lista M3U z panelu':'lista M3U')+(a.remember?', zapisane':', tylko na tę sesję'):'brak']);if(a&&a.expires)rows.push(['Konto ważne do',new Date(a.expires*1000).toLocaleDateString('pl-PL')]);if(a&&a.connections)rows.push(['Dozwolone połączenia',a.connections]);
    [['tv','Kanały'],['movie','Filmy'],['series','Seriale']].forEach(function(pair){var items=state.catalogs[pair[0]],part=snapshot[pair[0]];rows.push([pair[1],items?items.length:part?part.count+' (zapisane)':'niepobrane']);});
    rows.push(['Ustawienia','podgląd '+(settings.preview?'włączony':'wyłączony')+', obraz: '+label(DISPLAY,settings.display)+', stabilny odbiór: '+(settings.stable?'włączony':'wyłączony')+', zmiana wersji: '+(settings.switching?'automatyczna':'wyłączona')+', EPG: '+(settings.epg?'własny link':'dostawcy')+', logi: '+label(LOGS,settings.log).toLowerCase()]);return rows;
  }
  function network(){try{return{0:'brak połączenia',1:'Wi-Fi',2:'komórkowa',3:'kabel'}[webapis.network.getActiveConnectionType()]||'nieznana';}catch(ignore){return'nieznana';}}
  function diagnostics(){menu('Diagnostyka i logi',[['Wyślij logi na telefon · kod QR',sendLog],['Pokaż logi na telewizorze',function(){showLog(0);},plural(L.rows().length,'wpis','wpisy','wpisów')],['Sprawdź połączenie ze źródłem',checkSource],['Informacje o telewizorze',function(){message(device().map(function(row){return row[0]+': '+row[1];}).join('\n'),diagnostics);}],['Zbieranie logów',function(){choose('Zbieranie logów',LOGS,settings.log,function(value){settings.log=value;L.level(value||1);L.info('Logi','Poziom: '+label(LOGS,value));L.level(value);saveSettings();diagnostics();},diagnostics);dialog.insertBefore(el('p','Podstawowe zapisują błędy, pobieranie list i odtwarzanie. Szczegółowe dodają program TV, opisy i zdarzenia odtwarzacza — włącz je na czas szukania problemu.'),dialog.children[1]);},label(LOGS,settings.log)],['Wyczyść logi',function(){L.clear();saveLog();diagnostics();}]],settingsMenu);dialog.insertBefore(el('p','Logi są zapisane tylko na telewizorze. Nie zawierają loginu, hasła ani adresu serwera.'),dialog.children[1]);}
  function saveLog(){clearTimeout(logTimer);logTimer=null;return TVStorage.save('log',L.rows()).catch(function(){});}
  /** Newest entries first, a screenful at a time. */
  function showLog(page){
    var lines=L.lines().reverse(),size=12,last=Math.max(0,Math.ceil(lines.length/size)-1);page=Math.max(0,Math.min(page,last));
    showModal('Logi'+(lines.length?' · '+(page+1)+' / '+(last+1):''),function(root){var box=el('div',undefined,'log');lines.slice(page*size,(page+1)*size).forEach(function(line){box.appendChild(el('p',line,/ BŁĄD /.test(line)?'bad':''));});if(!lines.length)box.appendChild(el('p',settings.log?'Brak wpisów.':'Zbieranie logów jest wyłączone.'));root.appendChild(box);var actions=el('div',undefined,'actions');if(page<last)actions.appendChild(button('Starsze',function(){showLog(page+1);}));if(page)actions.appendChild(button('Nowsze',function(){showLog(page-1);}));actions.appendChild(button('Wyślij na telefon',sendLog));actions.appendChild(button('Wróć',diagnostics));root.appendChild(actions);},diagnostics);dialog.className='wide';
  }
  function sendLog(){
    var ticket,note;showModal('Wyślij logi na telefon',function(root){root.appendChild(el('p','Uruchamianie połączenia z telefonem…'));root.appendChild(button('Anuluj',diagnostics,'menu-item'));},diagnostics);ticket=modalToken;
    cancelPairing=TVPhone.start({
      ready:function(session){if(ticket!==modalToken)return;empty(dialog);dialog.appendChild(el('h2','Wyślij logi na telefon'));var row=el('div',undefined,'pairing'),copy=el('div');row.appendChild(drawQr(session.link));copy.appendChild(el('p','1. Połącz telefon z tą samą siecią co telewizor.'));copy.appendChild(el('p','2. Zeskanuj kod QR — logi otworzą się od razu.'));copy.appendChild(el('p','Bez skanowania otwórz w telefonie:'));copy.appendChild(el('strong',session.url,'pairing-url'));copy.appendChild(el('p','i wpisz kod:'));copy.appendChild(el('strong',session.code,'pairing-code'));note=el('p','3. W telefonie wybierz „Pobierz plik”.');copy.appendChild(note);row.appendChild(copy);dialog.appendChild(row);dialog.appendChild(button('Zamknij',diagnostics,'menu-item'));first(dialog);},
      seen:function(){if(ticket===modalToken&&note)note.textContent='✓ Telefon otworzył logi. Pobierz plik, zanim zamkniesz to okno.';},
      ended:function(reason){if(ticket!==modalToken)return;cancelPairing=null;L.error('Telefon','Wysyłanie logów: '+reason);menu('Wyślij logi na telefon',[['Spróbuj ponownie',sendLog],['Pokaż logi na telewizorze',function(){showLog(0);}]],diagnostics);dialog.insertBefore(el('p',pairingError(reason)),dialog.children[1]);}
    },L.report(device()));
  }
  function pairingError(reason){return reason==='expired'?'Kod wygasł.':reason==='locked'?'Kod zablokowano po pięciu błędnych próbach.':reason==='network'?'Telewizor nie ma połączenia z siecią domową. Połącz go z Wi-Fi lub kablem.':'Telewizor nie uruchomił połączenia z telefonem. Ten model może nie pozwalać na usługi w tle.';}
  /** Asks only for the answer, not for the whole file. */
  function reach(url){return new Promise(function(resolve,reject){var started=Date.now(),xhr=new XMLHttpRequest(),done=false;xhr.open('GET',url,true);xhr.timeout=15000;xhr.onreadystatechange=function(){if(done||xhr.readyState<2||!xhr.status)return;done=true;var code=xhr.status;xhr.abort();if(code>=200&&code<400)resolve(Date.now()-started);else reject(new Error('Serwer zwrócił HTTP '+code+'.'));};xhr.onerror=function(){if(!done){done=true;reject(new Error('Nie można połączyć się z serwerem.'));}};xhr.ontimeout=function(){if(!done){done=true;reject(new Error('Brak odpowiedzi w 15 sekund.'));}};xhr.send();});}
  function checkSource(){
    var ticket,list,account=state.account;if(!account){message('Nie dodano jeszcze źródła.',diagnostics);return;}var api=account.type==='xtream'?account:C.panel(account.server);
    showModal('Sprawdzanie połączenia',function(root){list=el('div',undefined,'checks');root.appendChild(list);root.appendChild(button('Wróć',diagnostics,'menu-item'));},diagnostics);ticket=modalToken;
    function step(name,job){if(ticket!==modalToken)return Promise.resolve();var row=el('p',name+': sprawdzanie…');list.appendChild(row);return job().then(function(text){row.textContent='✓ '+name+': '+text;L.info('Test',name+': '+text);},function(error){row.textContent='✗ '+name+': '+error.message;row.className='bad';L.error('Test',name+': '+error.message);});}
    step('Sieć telewizora',function(){var kind=network();return kind==='brak połączenia'?Promise.reject(new Error(kind)):Promise.resolve(kind);}).then(function(){
      return step(api?'Konto u dostawcy':'Lista M3U',function(){if(!api)return reach(account.server).then(function(ms){return'odpowiedź po '+ms+' ms';});var started=Date.now();return guideRequest(C.api(api)).then(function(data){var user=data&&data.user_info;if(!user||String(user.auth)!=='1')throw new Error('Logowanie odrzucone.');var status=user.status||'aktywne';if(status.toLowerCase()!=='active'&&user.status)throw new Error('Stan konta: '+status);return'działa, odpowiedź po '+(Date.now()-started)+' ms'+(user.max_connections?', połączenia '+(user.active_cons||0)+' z '+user.max_connections:'');});});
    }).then(function(){
      var sample=(state.catalogs.tv||[]).filter(function(c){return playable(c)&&(settings.epg||epgAccount(c));})[0];return step('Program TV',function(){if(settings.epg)return reach(settings.epg).then(function(ms){return'link XMLTV odpowiada po '+ms+' ms';});if(!sample)return Promise.reject(new Error('Otwórz najpierw TV, aby pobrać kanały.'));var started=Date.now();return providerGuide(sample,false).then(function(rows){return rows.length?'działa, odpowiedź po '+(Date.now()-started)+' ms':'dostawca nie podał programu dla pierwszego kanału';});});
    }).then(function(){if(ticket===modalToken)list.appendChild(el('p','Gotowe. Wynik jest też w logach.'));});
  }
  function about(){message('OKTV Player Samsung '+VERSION+'\n\nStrzałki — nawigacja\nOK — wybierz, na liście TV podgląd, drugie OK pełny ekran\nPodczas filmu ←→ — przewijanie o 30 s\nPodczas oglądania kanału: ← bukiety i kanały, → program TV, OK — pasek\nKanał +/− — zmiana kanału lub odcinka podczas oglądania; na liście Kanał +/− przewija o ekran\nNiebieski / Info — opcje pozycji\nŻółty — ulubione\nWstecz — powrót\n\nWłasne listy M3U i konta Xtream. Program TV i archiwum zależą od dostawcy.',settingsMenu);}
  function clearLibrary(){menu('Usunąć bibliotekę?',[['Usuń wszystko',function(){TVStorage.clear().then(function(){state.account=null;state.catalogs={};state.items=[];state.favorites={};state.progress={};state.recent=[];snapshot={};loads={};state.places={};movieCache={};lastLive='';state.sort={};guideCache={};feed=null;sorted={};guard(null);saveSettings();closeModal();home();},function(){message('Nie udało się usunąć biblioteki z pamięci telewizora.',settingsMenu);});}]],settingsMenu);dialog.insertBefore(el('p','Źródło, kanały, filmy, seriale i ulubione zostaną usunięte z telewizora. Konto u dostawcy pozostaje bez zmian.'),dialog.children[1]);dialog.lastChild.focus();}
  function settingsMenu(){menu('Ustawienia',[['Dodaj listę z telefonu',phoneSource],['Źródło: dodaj lub zmień',function(){sourceDialog(settingsMenu);}],['Źródło: odśwież bibliotekę',refresh],['Konto i biblioteka',accountInfo],['Stabilny odbiór',function(){chooseStable(settingsMenu);},label(STABLE,settings.stable)],['Zmiana wersji przy zacinaniu',chooseSwitching,label(SWITCHING,settings.switching)],['Format obrazu',function(){chooseDisplay(settingsMenu);},label(DISPLAY,settings.display)],['Strona główna zaczyna się od',function(){choose('Strona główna zaczyna się od',START,settings.start,function(value){settings.start=value;saveSettings();homePlace=null;homeTab='';if(state.home){home(state.mine);settingsMenu();}},settingsMenu);},label(START,settings.start)],['Podgląd kanału na liście TV',function(){choose('Podgląd kanału na liście TV',PREVIEW,settings.preview,function(value){settings.preview=value;saveSettings();if(!value)endPreview();applied('tv',settingsMenu);},settingsMenu);},label(PREVIEW,settings.preview)],['Picony kanałów',choosePicons,label(PICONSET,settings.picons)],['Program TV (EPG): własny link XMLTV',guideSettings,settings.epg?'Własny link':'EPG dostawcy'],['Biblioteka: kolejność i widok',librarySettings],['Diagnostyka i logi',diagnostics,label(LOGS,settings.log)],['O aplikacji',about],['Usuń bibliotekę',clearLibrary]]);dialog.classList.add('settings');}
  /*
   * Favourites hold channels, films, whole series, whole seasons and single episodes. A saved series covers all of its
   * episodes, also those the provider adds later. Taking one episode out of a saved season or series keeps the rest.
   */
  function seasonOf(group){return{kind:'season',url:seasonKey(state.series.url,group),show:state.series.url,group:group,name:clean(state.series)+' · '+group};}
  function seasonKey(show,group){return'season:'+show+'\n'+group;}
  function savedShows(){var shows=Object.create(null);Object.keys(state.favorites).forEach(function(url){var c=state.favorites[url];if(c&&c.show)shows[c.show]=true;});return shows;}
  function isSaved(c,shows){
    var all=state.favorites;if(all[c.url])return true;if(c.kind==='series')return!!(shows||savedShows())[c.url];if(!c.show)return false;if(all[c.show])return true;if(c.kind==='episode')return!!all[seasonKey(c.show,c.group)];
    var rows=episodesOf(c.show,c.group);return c.kind==='season'&&rows.length>0&&rows.every(function(row){return!!all[row.url];});
  }
  function episodesOf(show,group){return state.series&&state.series.url===show?state.items.filter(function(c){return c.show===show&&(!group||c.group===group);}):[];}
  function dropParts(show,group){Object.keys(state.favorites).forEach(function(url){var c=state.favorites[url];if(c&&c.show===show&&(!group||c.group===group))delete state.favorites[url];});}
  function keep(c){var copy=brief(c);delete copy.part;if(c.show){delete copy.plot;if(state.series&&state.series.url===c.show){copy.parent=brief(state.series);delete copy.parent.part;}else(state.catalogs.series||[]).some(function(show){if(show.url!==c.show)return false;copy.parent=brief(show);return true;});}state.favorites[c.url]=copy;}
  /** Replaces a saved series by its seasons, so that one of them can be changed. */
  function split(show){var seen={};delete state.favorites[show];episodesOf(show).forEach(function(c){if(!seen[c.group]){seen[c.group]=true;keep(seasonOf(c.group));}});}
  function saveWhole(series){var on=!state.favorites[series.url];dropParts(series.url);if(on)keep(series);else delete state.favorites[series.url];savedChanged(series,on);}
  function favorite(channel){
    var on=!isSaved(channel),all=state.favorites,show=channel.show,known=show&&episodesOf(show).length;
    if(!on&&show&&!all[channel.url]&&!known){note('Ten odcinek należy do ulubionego serialu. Zmienisz to na stronie serialu.');return;}
    if(channel.kind==='series'){dropParts(channel.url);if(on)keep(channel);else delete all[channel.url];}
    else if(channel.kind==='season'){if(!on&&all[show])split(show);dropParts(show,channel.group);if(on)keep(channel);}
    else if(on)keep(channel);
    else{if(show&&known){if(all[show])split(show);var season=seasonKey(show,channel.group);if(all[season]){delete all[season];episodesOf(show,channel.group).forEach(keep);}}delete all[channel.url];}
    savedChanged(channel,on);
  }
  function savedChanged(channel,on){
    persist();var name=channel.kind==='season'?channel.group:channel.kind==='series'?'Serial „'+clean(channel)+'”':'„'+clean(channel)+'”',text=(on?'★ Dodano do ulubionych: ':'Usunięto z ulubionych: ')+name;
    if(state.playing){note(text);return;}
    if(state.home){fillHome();if(state.mine&&document.activeElement===document.body)enterContent();if(document.activeElement===document.body)sideButton().focus();}
    else if(state.finding){look.place=listing&&listing.place();find();}
    else if(state.movie){var at=Array.prototype.indexOf.call(document.querySelectorAll('.movie-actions button'),document.activeElement);movie(state.movie,state.movieFrom);var again=document.querySelectorAll('.movie-actions button')[at];if(again)again.focus();}
    else if(state.onlyFavorites){var rows=filtered(),head=document.activeElement.parentNode.className==='series-actions'?Array.prototype.indexOf.call(document.activeElement.parentNode.children,document.activeElement):-1,index=listing&&listing.at?listing.at():0,next=rows[Math.min(index,rows.length-1)];catalog(next&&next.url);if(head>=0)screen.querySelectorAll('.series-actions button')[head].focus();}
    else{var shows=savedShows();Array.prototype.forEach.call(screen.querySelectorAll('.channel,.poster'),function(card){if(card._channel)starOn(card,isSaved(card._channel,shows));});Array.prototype.forEach.call(screen.querySelectorAll('.bouquets button'),function(b){if(b._star)b._star();});if(marksRow)marksRow.draw();}
    note(text);
  }
  /** Short confirmation: in the bar during playback, in the status line elsewhere. */
  function note(text){
    var node=state.playing?document.getElementById('playback-status'):status,before=node._note?node._before:node.textContent;clearTimeout(flashTimer);if(state.playing)controls();node.textContent=text;node._note=text;node._before=state.playing?'':before;
    flashTimer=setTimeout(function(){if(node.textContent===node._note)node.textContent=node._before;node._note='';},4000);
  }
  function options(channel){showModal(clean(channel),function(root){root.appendChild(button(channel.kind==='series'?channel.part?'Zapisane odcinki':'Odcinki':'Odtwórz',function(){closeModal();if(channel.kind==='series')select(channel);else play(channel);},'menu-item'));if(channel.kind==='movie'&&!state.movie)root.appendChild(button('Opis filmu',function(){closeModal();select(channel);},'menu-item'));if(state.progress[channel.url])root.appendChild(button('Odtwórz od początku',function(){closeModal();delete state.progress[channel.url];play(channel);},'menu-item'));if(channel.kind==='tv')root.appendChild(button('Program TV',function(){closeModal();showGuide(channel);},'menu-item'));root.appendChild(button((isSaved(channel)?'Usuń ':'Dodaj ')+(channel.kind==='episode'?'odcinek ':channel.kind==='series'?'cały serial ':'')+(isSaved(channel)?'z ulubionych':'do ulubionych'),function(){closeModal();favorite(channel);},'menu-item'));if(channel.kind==='episode'&&state.series&&channel.show===state.series.url){var season=seasonOf(channel.group),series=state.series;root.appendChild(button((isSaved(season)?'Usuń cały sezon z ulubionych':'Dodaj cały sezon do ulubionych')+' · '+channel.group,function(){closeModal();favorite(season);},'menu-item'));root.appendChild(button(state.favorites[series.url]?'Usuń cały serial z ulubionych':'Dodaj cały serial do ulubionych',function(){closeModal();saveWhole(series);},'menu-item'));}root.appendChild(button('Zamknij',closeModal,'menu-item'));});}
  function select(channel,only){only=only===true||!!channel.part;if(state.home&&listing&&listing.place)homePlace=listing.place();if(state.finding&&listing){look.place=listing.place();noteSearch();}if(channel.kind==='movie'){movie(channel,origin());return;}if(channel.kind==='tv'&&liveCard&&settings.preview&&playable(channel)&&(!state.preview||state.preview.url!==channel.url)){preview(channel);return;}if(channel.kind!=='series'){play(channel);return;}var from=origin();if(/^m3u-series:/.test(channel.url)&&!channel.episodes){state.section='series';setStatus('Wczytywanie serialu…');ensure('series').then(function(){var full=state.catalogs.series.filter(function(c){return c.url===channel.url;})[0];if(full){select(full,only);state.seriesFrom=from;}else message('Tego serialu nie ma już w bibliotece.');},function(error){message(error.message);});return;}state.section='series';state.seriesFrom=from;gridOnly=from==='catalog'&&state.onlyFavorites;if(channel.episodes){showSeries(channel,channel.episodes,only);return;}state.loading=true;setStatus('Pobieranie odcinków…');task({type:'episodes',account:panelAccount()||state.account,channel:channel}).then(function(result){state.loading=false;channel.details=result.details;showSeries(channel,result.items,only);},function(error){state.loading=false;message(error.message);});}
  function showSeries(series,items,only){
    var all=state.favorites,changed=false;items.forEach(function(c){c.show=series.url;c.from=series.name;});state.series=series;state.items=items;state.group='';state.onlyFavorites=only;
    // Episodes saved before 2.11.0 did not know their series.
    items.forEach(function(c){if(all[c.url]&&!all[c.url].parent){keep(c);changed=true;}});if(changed)persist();catalog();
  }
  function panelAccount(){var panel=state.account&&state.account.type==='m3u'?C.panel(state.account.server):null;if(panel){panel.offset=state.account.offset;panel.timezone=state.account.timezone;}return panel;}
  function epgAccount(channel){if(state.account&&state.account.type==='xtream'&&channel.streamId)return{account:state.account,channel:channel};var panel=panelAccount();if(panel){try{var id=C.http(channel.url).pathname.split('/').pop().split('.')[0];if(/^\d+$/.test(id))return{account:panel,channel:{streamId:id}};}catch(ignore){}}try{var u=C.http(channel.url),parts=u.pathname.split('/').filter(Boolean),last=parts[parts.length-1],id=last.split('.')[0],n=parts.indexOf('live'),prefix;if(!/^\d+$/.test(id))return null;if(n>=0&&parts.length===n+4)prefix=n;else if(parts.length>=3)prefix=parts.length-3;else return null;var a={type:'xtream',server:u.origin+'/'+parts.slice(0,prefix).join('/')+(prefix?'/':''),user:decodeURIComponent(parts[prefix+(n>=0?1:0)]),password:decodeURIComponent(parts[prefix+(n>=0?2:1)])};return{account:a,channel:{streamId:id}};}catch(ignore){return null;}}
  function guideRequest(url){return new Promise(function(resolve,reject){var xhr=new XMLHttpRequest();xhr.open('GET',url,true);xhr.timeout=12000;xhr.onload=function(){if(xhr.status<200||xhr.status>=300){reject(new Error('Serwer zwrócił HTTP '+xhr.status+'.'));return;}try{resolve(JSON.parse(xhr.responseText));}catch(e){reject(new Error('Serwer nie zwrócił poprawnych danych.'));}};xhr.onerror=function(){reject(new Error('Nie można połączyć się z serwerem.'));};xhr.ontimeout=function(){reject(new Error('Przekroczono czas odpowiedzi serwera.'));};xhr.send();});}
  // Small EPG answers are read on the page: starting a worker (and core.js) for every row made the list wait seconds for its programme.
  function fetchGuide(job){return C.guide(job,guideRequest).then(function(programs){return{programs:programs};});}
  function pumpGuide(){function run(job){guideBusy++;fetchGuide(job.job).then(job.resolve,job.reject).then(function(){guideBusy--;pumpGuide();},function(){guideBusy--;pumpGuide();});}while(guideBusy<4&&guideQueue.length)run(guideQueue.shift());}
  function loadFeed(){if(!settings.epg||!state.catalogs.tv)return Promise.resolve(null);if(feed&&feed.until>Date.now())return feed.promise;var wanted={};state.catalogs.tv.forEach(function(channel){C.guideKeys(channel).forEach(function(key){wanted[key]=true;});});var current={until:Date.now()+3600000};current.promise=task({type:'xmltv',url:settings.epg,wanted:wanted}).then(function(data){L.info('Program TV','Własny link XMLTV: '+Object.keys(data.programs).length+' kanałów z programem');return data;}).catch(function(error){L.error('Program TV','Własny link XMLTV: '+error.message);current.until=Date.now()+120000;return null;});feed=current;return current.promise;}
  /** The user's own XMLTV link wins, then the provider's guide, then the guide of another quality of the same station. */
  function loadGuide(channel,full){
    return ownGuide(channel,full).then(function(rows){return{rows:rows};},function(error){return{rows:[],error:error};}).then(function(own){
      var now=Date.now()/1000,others;if(C.nowNext(own.rows,now).now)return own.rows;others=variants(channel).sort(function(a,b){return(b.epgId?1:0)-(a.epgId?1:0);}).slice(0,3);
      function next(){var other=others.shift();if(!other){if(own.error)throw own.error;return own.rows;}return ownGuide(other,full).then(function(rows){return C.nowNext(rows,now).now?rows:next();},next);}
      return next();
    });
  }
  function ownGuide(channel,full){if(!settings.epg)return providerGuide(channel,full);return loadFeed().then(function(data){var rows=data?C.feedPrograms(data,channel):[];return rows.length?rows:providerGuide(channel,full);});}
  function providerGuide(channel,full){var key=channel.url+'|'+!!full,hit=guideCache[key];if(hit&&hit.until>Date.now())return hit.promise;var credentials=epgAccount(channel);if(!credentials)return Promise.reject(new Error('Nie można ustalić adresu programu dla tej listy. Konto Xtream pozwala pobrać EPG bez osobnego pliku.'));var promise=new Promise(function(resolve,reject){guideQueue.push({job:{type:'guide',account:credentials.account,channel:credentials.channel,full:full},resolve:function(result){var rows=result.programs||[];L.detail('Program TV',channel.name+': '+rows.length+' pozycji');resolve(rows);},reject:function(error){L.detail('Program TV',channel.name+': '+error.message);reject(error);}});pumpGuide();});guideCache[key]={until:Date.now()+120000,promise:promise};return promise;}
  function programme(channel,program,close){var now=Date.now()/1000,rows=[],credentials=epgAccount(channel);if(credentials&&C.replayable(channel,program,now))rows.push(['Oglądaj od początku',function(){closeModal();play({name:'Archiwum · '+program.title,url:C.replay(credentials.account,credentials.channel.streamId,program,Date.now()/1000),group:channel.group,kind:'archive',logo:channel.logo});}]);rows.push(['Na żywo',function(){closeModal();closeDrawer();if(state.playing!==channel)play(channel);}]);var back=close||function(){showGuide(channel);};menu(program.title,rows,back);dialog.insertBefore(el('p',C.clock(program.start)+'–'+C.clock(program.end)+'\n\n'+program.description,'message'),dialog.children[1]);}
  function showGuide(channel){var alive=true;showModal(clean(channel)+' · Program TV',function(root){root.appendChild(el('p','Pobieranie programu…'));root.appendChild(button('Zamknij',function(){alive=false;closeModal();},'menu-item'));});var ticket=modalToken;loadGuide(channel,true).then(function(programs){if(!alive||modal.hidden||ticket!==modalToken)return;var current=null;showModal(clean(channel)+' · Program TV',function(root){if(!programs.length)root.appendChild(el('p','Dostawca nie zwrócił programu dla tego kanału.'));var now=Date.now()/1000,today=new Date().toDateString();var day='';programs.forEach(function(program){var date=new Date(program.start*1000),live=program.start<=now&&program.end>now,name=date.toDateString()===today?'Dzisiaj':date.toLocaleDateString('pl-PL',{weekday:'long',day:'numeric',month:'long'}),b=button('',function(){programme(channel,program);},'guide-row'+(live?' now-row':'')),copy=el('span',undefined,'copy'),again=C.replayable(channel,program,now);if(name!==day){day=name;root.appendChild(el('h3',name.charAt(0).toUpperCase()+name.slice(1)));}b.appendChild(el('span',C.clock(program.start)+' – '+C.clock(program.end),'guide-time'));copy.appendChild(el('strong',(live?'TERAZ · ':'')+program.title));if(program.description)copy.appendChild(el('span',program.description,'schedule'));if(live){var bar=progressBar();setProgress(bar,now-program.start,program.end-program.start);copy.appendChild(bar);}b.appendChild(copy);if(again)b.appendChild(el('span','↶ Archiwum','archive'));if(live)current=b;root.appendChild(b);});root.appendChild(button('Zamknij',closeModal,'menu-item'));});dialog.className='wide';if(current){current.focus();current.scrollIntoView({block:'center'});}},function(error){if(alive&&!modal.hidden&&ticket===modalToken)message(error.message);});}
  function av(){return window.webapis&&webapis.avplay;}
  function controls(){var node=document.getElementById('player-controls'),was=node.hidden;if(!state.playing)return;if(drawer){updateBar();return;}node.hidden=false;if(was)enterBar(false);updateBar();if(was&&modal.hidden)document.querySelector('[data-action="pause"]').focus();clearTimeout(hideTimer);hideTimer=setTimeout(function(){if(modal.hidden&&state.playing&&!preparing&&av()&&av().getState()==='PLAYING')node.hidden=true;},7000);}
  /** After a channel change the bar only informs and the arrows open the panels; OK, Up or Down step into it. */
  function enterBar(on){inBar=on;document.getElementById('player-controls').classList.toggle('passive',!on&&!!state.playing&&state.playing.kind==='tv');}
  function part(id,time,text){var node=document.getElementById(id);node.querySelector('.bar-time').textContent=time;node.querySelector('.bar-title').textContent=text;}
  /** Bar at the bottom of the picture: logo, name, clock, programme with progress, what follows and time left. */
  function updateBar(){
    var channel=state.playing;if(!channel)return;var live=channel.kind==='tv',now=Date.now()/1000,bar=document.getElementById('bar-progress'),left=document.getElementById('bar-left'),player=av(),position=0,duration=0,tech='';
    document.getElementById('bar-clock').textContent=C.clock(now);document.getElementById('bar-live').hidden=!live;document.getElementById('bar-next').hidden=!live;pauseFace();
    if(live){var pair=C.nowNext(barGuide,now),p=pair.now;part('bar-now',p?C.clock(p.start)+' – '+C.clock(p.end):barGuide?'Brak informacji o programie':'Wczytywanie programu…',p?p.title:clean(channel));document.getElementById('playing-title').hidden=!p;document.getElementById('bar-next').hidden=!pair.next;part('bar-next',pair.next?C.clock(pair.next.start):'',pair.next?pair.next.title:'Brak danych');setProgress(bar,p?now-p.start:0,p?p.end-p.start:0);left.textContent=p?'Do końca: '+Math.max(1,Math.ceil((p.end-now)/60))+' min':'';}
    else{if(!preparing)try{if(player){position=player.getCurrentTime();duration=player.getDuration();}else{var video=document.getElementById('html-player');position=video.currentTime*1000;duration=video.duration*1000||0;}}catch(ignore){}part('bar-now',C.position(position)+(duration>0?' / '+C.position(duration):''),clean(channel));setProgress(bar,position,duration);left.textContent=duration>0?'Do końca: '+Math.max(1,Math.ceil((duration-position)/60000))+' min':'';}
    if(player&&!preparing)try{player.getCurrentStreamInfo().forEach(function(track){if(track.type!=='VIDEO')return;var info=JSON.parse(track.extra_info||'{}'),width=Number(info.Width||info.width),height=Number(info.Height||info.height);if(width&&height)tech=height>=2000?'4K':height>=1000?'Full HD':height>=700?'HD':'SD';});}catch(ignore){}var badge=document.getElementById('bar-tech');badge.textContent=tech;badge.hidden=!tech;
  }
  /** Small line above the title: the channel for live TV, the series or the bouquet for the rest. */
  function barName(channel){var name=document.getElementById('playing-title');name.hidden=false;name.textContent=channel.kind==='tv'?clean(channel):channel.from||groupName(channel.group||'');}
  function pauseFace(){
    var b=document.querySelector('[data-action="pause"]'),paused=false,face;try{var player=av(),video=document.getElementById('html-player');paused=player?player.getState()==='PAUSED':!!video.currentSrc&&video.paused&&!video.ended;}catch(ignore){}
    face=failed?'retry':paused?'play':'pause';if(b._face===face)return;b._face=face;empty(b);b.classList.toggle('retry',failed);if(failed){b.removeAttribute('aria-label');b.textContent='Spróbuj ponownie';}else{b.setAttribute('aria-label','Pauza / odtwórz');b.appendChild(icon(face));}
  }
  /** Another version of a channel may belong to another bouquet; the list, the strip and CH+/- keep the place of the chosen one. */
  function placeOf(rows,channel){var at=indexOf(rows,channel.url);return at<0?indexOf(rows,seat):at;}
  function liveRows(){return zapList||(state.section==='tv'&&!state.home?filtered():state.catalogs.tv||[]).filter(playable);}
  /** Channels of the current bouquet around the one on the screen; the strip moves on as the focus passes its end. */
  function fillStrip(){
    var node=document.getElementById('strip'),channel=state.playing,number_=document.getElementById('bar-number');node.hidden=!channel||channel.kind!=='tv';number_.textContent='';if(node.hidden)return;
    strip.rows=liveRows();var at=placeOf(strip.rows,channel);if(at<0){strip.rows=[channel];at=0;}else number_.textContent=at<9?'0'+(at+1):number(at+1);
    if(at<strip.start||at>=strip.start+STRIP||!node.children.length||strip.start>=strip.rows.length)strip.start=Math.max(0,Math.min(at-2,strip.rows.length-STRIP));strip.first=Math.min(strip.start,Math.max(0,at-2));drawStrip();
  }
  function drawStrip(){
    var node=document.getElementById('strip'),old={};Array.prototype.forEach.call(node.children,function(tile){old[tile._channel.url]=tile;});var wanted=strip.rows.slice(strip.start,strip.start+STRIP),keep=wanted.map(function(channel){
      var tile=old[channel.url];if(!tile){tile=button('',function(){if(state.playing&&state.playing.url===channel.url){document.getElementById('player-controls').hidden=true;return;}play(channel);focusTile(channel.url);enterBar(true);},'tile');tile._channel=channel;tile.setAttribute('aria-label',clean(channel));tile.appendChild(logoBox(channel));}
      tile.classList.toggle('on',!!state.playing&&strip.rows[placeOf(strip.rows,state.playing)]===channel);return tile;});
    Array.prototype.slice.call(node.children).forEach(function(tile){if(keep.indexOf(tile)<0)node.removeChild(tile);});keep.forEach(function(tile,index){if(node.children[index]!==tile)node.insertBefore(tile,node.children[index]||null);});
  }
  function focusTile(url){Array.prototype.some.call(document.getElementById('strip').children,function(tile){if(tile._channel.url!==url)return false;tile.focus();return true;});}
  /** Left and Right in the live bar: pause, options, then the channels one after another. */
  function moveBar(step){
    var node=document.getElementById('strip'),tiles=node.children,here=document.activeElement,at=Array.prototype.indexOf.call(tiles,here),pause_=document.querySelector('[data-action="pause"]'),options_=document.querySelector('[data-action="player-options"]');
    if(at<0){if(here===options_){if(step<0)pause_.focus();else if(tiles[0])tiles[0].focus();}else if(step>0&&here===pause_)options_.focus();else pause_.focus();return;}
    if(tiles[at+step]){tiles[at+step].focus();return;}var next=strip.start+step;if(step>0?next+STRIP>strip.rows.length:next<strip.first){if(step<0)options_.focus();return;}
    strip.start=next;var url=strip.rows[step>0?next+STRIP-1:next].url;drawStrip();focusTile(url);
  }
  /** A list of any length that keeps only the rows on the screen; logos and programme wait until it rests. */
  function wheel(cls,high,count,make,rested){
    var node=el('div',undefined,'wheel '+cls),rail=el('div',undefined,'rail'),thumb=el('i'),rows=[],index=0,top=0,cards={},timer;node.style.height=high*count+'px';rail.appendChild(thumb);node.appendChild(rail);
    function draw(){
      top=Math.max(0,Math.min(top,rows.length-count));if(index-1<top)top=Math.max(0,index-1);if(index+2>top+count)top=Math.max(0,Math.min(index+2,rows.length)-count);
      Object.keys(cards).forEach(function(key){if(key<top||key>=top+count){node.removeChild(cards[key]);delete cards[key];}});
      for(var i=top;i<Math.min(rows.length,top+count);i++){if(!cards[i]){cards[i]=card(i);node.appendChild(cards[i]);}cards[i].style.top=(i-top)*high+'px';}
      rail.hidden=rows.length<=count;var size=Math.max(50,high*count*count/Math.max(1,rows.length));thumb.style.height=size+'px';thumb.style.transform='translateY('+(rows.length>count?top/(rows.length-count)*(high*count-size):0)+'px)';
      clearTimeout(timer);timer=setTimeout(function(){if(!document.contains(node))return;Object.keys(cards).forEach(function(key){if(cards[key]._load){cards[key]._load();cards[key]._load=null;}});},180);
    }
    function card(i){var b=make(rows[i],i);b.addEventListener('focus',function(){index=i;node.scrollTop=0;if(rested)rested(rows[i],i);});return b;}
    return{node:node,row:function(){return rows[index];},card:function(){return cards[index];},each:function(run){Object.keys(cards).forEach(function(key){run(cards[key],rows[key]);});},
      set:function(list,at){Object.keys(cards).forEach(function(key){node.removeChild(cards[key]);});cards={};rows=list;index=Math.max(0,Math.min(at||0,list.length-1));top=index-Math.floor(count/2);draw();},
      focus:function(){if(!rows.length)return false;cards[index].focus();node.scrollTop=0;return true;},
      move:function(step){if(!rows.length)return;index=Math.max(0,Math.min(rows.length-1,index+step));draw();cards[index].focus();node.scrollTop=0;}};
  }
  /** Panels over the picture: channels with their bouquets on the left, the programme on the right. */
  function openDrawer(){
    var node=document.getElementById('drawer');empty(node);node.hidden=false;document.getElementById('player-controls').hidden=true;clearTimeout(hideTimer);if(document.activeElement)document.activeElement.blur();
    var idle,gone;
    /** Panels leave by themselves when the remote rests; an open question keeps them. */
    function wake(){clearTimeout(idle);clearTimeout(gone);node.className='';idle=setTimeout(function(){if(!drawer||drawer.node!==node||drawer.wake!==wake)return;if(!modal.hidden){wake();return;}node.className='leaving';gone=setTimeout(function(){if(drawer&&drawer.wake===wake)closeDrawer();},250);},drawer&&drawer.guide?12000:8000);}
    drawer={node:node,list:null,guide:null,wake:wake,
      back:function(){if(drawer.guide&&drawer.list)leaveGuide();else closeDrawer();},
      key:function(code){
        wake();var part=drawer.guide||drawer.list;if(code===427||code===33||code===428||code===34){closeDrawer(true);zap(code===427||code===33?1:-1);controls();return true;}
        if(code===38||code===40){if(part)part.move((code===40?1:-1)*stride());return true;}if(code===37){if(drawer.guide)drawer.back();else if(part)part.side(-1);return true;}if(code===39){if(!drawer.guide&&part)part.side(1);return true;}
        if(code===13){var here=document.activeElement;if(here&&node.contains(here))here.click();return true;}if(code===405){if(!drawer.guide&&part)part.star();return true;}return code===457||code===406||code===77;}};
    wake();
  }
  function closeDrawer(quiet){if(!drawer)return;var node=drawer.node;drawer=null;node.hidden=true;empty(node);if(quiet!==true&&state.playing&&(failed||document.getElementById('playback-status').textContent))controls();}
  function leaveGuide(){drawer.node.removeChild(drawer.guide.node);drawer.guide=null;drawer.wake();drawer.list.focus();}
  function openChannels(){
    openDrawer();var mine=drawer,panel=el('section',undefined,'side-panel channels-panel'),title_=el('h2','Kanały'),count=el('span','','selected'),head=el('header'),body=el('div',undefined,'panel-body'),note=el('p','Wczytywanie kanałów…','empty'),FAV='\u0001fav',pool=[],shown,timer,inGroups=false,current=state.playing,groups,channels;
    head.appendChild(title_);head.appendChild(count);panel.appendChild(head);panel.appendChild(note);mine.node.appendChild(panel);
    function rowsOf(group){return group===FAV?pool.filter(function(c){return isSaved(c);}):group?pool.filter(function(c){return c.group===group;}):pool;}
    function show(group,at){shown=group;var rows=rowsOf(group),place_=at===undefined?placeOf(rows,current):at;title_.textContent=group===FAV?'Ulubione':group?groupName(group):'Cała oferta';count.textContent=plural(rows.length,'kanał','kanały','kanałów');channels.set(rows,Math.max(0,place_));groups.each(function(card,row){card.classList.toggle('active',row.group===group);});}
    function bouquet(row){var b=button('',function(){clearTimeout(timer);if(shown!==row.group)show(row.group);inGroups=!channels.focus();},'bouquet'+(row.group===shown?' active':''));groupLine(b,row.name,row.group,row.count);return b;}
    function line(channel){
      var b=button('',function(){choose(channel);},'channel'),slot=el('span',undefined,'logo'),copy=el('span',undefined,'copy'),name=el('span',undefined,'line'),schedule=el('span','','schedule'),bar=progressBar();b._channel=channel;b.setAttribute('aria-label',clean(channel));
      name.appendChild(el('strong',clean(channel)));marks(channel).forEach(function(mark){name.appendChild(mark);});copy.appendChild(name);copy.appendChild(schedule);copy.appendChild(bar);b.appendChild(slot);b.appendChild(copy);setProgress(bar,0,0);b.classList.toggle('previewing',channel.url===current.url);starOn(b,isSaved(channel));
      b._load=function(){b.replaceChild(logoBox(channel),slot);loadGuide(channel,false).then(function(rows){var now=Date.now()/1000,p=C.nowNext(rows,now).now;schedule.textContent=C.summary(rows,now);if(p)setProgress(bar,now-p.start,p.end-p.start);},function(){schedule.textContent='Brak programu TV';});};return b;
    }
    /** From now on CH+/- and the list behind the player go through the bouquet chosen here. */
    function choose(channel){
      var group=shown,rows=rowsOf(group),list=state.section==='tv'&&!state.home&&!state.movie&&!state.finding;closeDrawer(true);zapList=rows.slice();zapList._group=group;
      if(list){state.query='';state.onlyFavorites=group===FAV;state.group=group===FAV?'':group;if(group!==FAV)state.places.tv=group;}
      if(state.playing&&state.playing.url===channel.url){seat=channel.url;fillStrip();controls();}else play(channel);
    }
    ensure('tv').then(function(){
      if(drawer!==mine)return;var items=state.catalogs.tv||[],code_=settings.lang.tv||'';if(!drawerPool||drawerPool.source!==items||drawerPool.code!==code_){var codes=code_?C.languages(items).codes:null,all=items.filter(function(c,index){return playable(c)&&(!codes||codes[index]===code_);});drawerPool={source:items,code:code_,list:all.length?all:items.filter(playable)};}
      pool=drawerPool.list;panel.removeChild(note);var listed=[{name:'Cała oferta',group:'',count:pool.length}],saved=rowsOf(FAV).length;if(saved)listed.unshift({name:'★ Ulubione',group:FAV,count:saved});C.categories(pool,state.sort.tv||'provider').forEach(function(g){listed.push({name:g.name,group:g.name,count:g.count});});
      groups=wheel('groups',68,13,bouquet,function(row){inGroups=true;clearTimeout(timer);if(row.group!==shown)timer=setTimeout(function(){if(drawer===mine&&!mine.guide&&inGroups)show(row.group);},250);});channels=wheel('lines',98,9,line,function(){inGroups=false;});
      body.appendChild(groups.node);body.appendChild(channels.node);panel.appendChild(body);
      var start=state.section==='tv'&&!state.home&&!state.query&&!zapList?state.onlyFavorites?FAV:state.group:zapList&&zapList._group!==undefined?zapList._group:current.group;if(placeOf(rowsOf(start),current)<0)start=placeOf(rowsOf(current.group),current)<0?'':current.group;
      show(start);var at=0;listed.forEach(function(row,index){if(row.group===start)at=index;});groups.set(listed,at);if(!channels.focus())groups.focus();
      mine.list={node:panel,focus:function(){(inGroups?groups:channels).focus();},move:function(step){(inGroups?groups:channels).move(step);},
        side:function(step){if(step<0){if(!inGroups){groups.each(function(card,row){if(row.group===shown)card.focus();});if(!inGroups)groups.focus();}}else if(inGroups){groups.card().click();}else if(channels.row())openGuide(channels.row());},
        star:function(){var channel=!inGroups&&channels.row();if(!channel)return;favorite(channel);channels.each(function(card,row){starOn(card,isSaved(row));});}};
    },function(error){if(drawer===mine)note.textContent=error&&error.message||'Nie udało się wczytać kanałów.';});
  }
  function openGuide(channel){
    if(!drawer)openDrawer();var mine=drawer,panel=el('section',undefined,'side-panel guide-panel'),head=el('header'),about=el('div',undefined,'guide-about'),note=el('p','Pobieranie programu…','empty'),names=el('div');names.appendChild(el('h2',clean(channel)));names.appendChild(el('p','Program TV','guide-sub'));head.appendChild(logoBox(channel));head.appendChild(names);panel.appendChild(head);panel.appendChild(note);mine.node.appendChild(panel);
    var guide=mine.guide={node:panel,move:function(){}},list;mine.wake();if(document.activeElement)document.activeElement.blur();
    function day(program){var date=new Date(program.start*1000),today=new Date(),next=new Date();next.setDate(today.getDate()+1);return date.toDateString()===today.toDateString()?'':date.toDateString()===next.toDateString()?'jutro':date.toLocaleDateString('pl-PL',{weekday:'short',day:'numeric',month:'numeric'});}
    function detail(program){
      var now=Date.now()/1000,live=program.start<=now&&program.end>now,again=C.replayable(channel,program,now);empty(about);about.appendChild(el('p',[live?'Teraz':program.end<=now?'Zakończony':'',day(program)||(live||program.end<=now?'':'dzisiaj'),C.clock(program.start)+' – '+C.clock(program.end),C.length(program.end-program.start)].filter(Boolean).join('  ·  '),'guide-when'));about.appendChild(el('h3',program.title));
      if(live){var bar=progressBar();setProgress(bar,now-program.start,program.end-program.start);about.appendChild(bar);}about.appendChild(el('p',program.description||'Brak opisu programu.','plot'));if(again)about.appendChild(el('p','OK — oglądaj od początku','guide-again'));
    }
    function row(program){
      var now=Date.now()/1000,live=program.start<=now&&program.end>now,again=C.replayable(channel,program,now),b=button('',function(){if(again)programme(channel,program,closeModal);else if(live&&!mine.list)closeDrawer();},'guide-line'+(live?' now-line':program.end<=now?' past':'')),when=el('span',undefined,'guide-time'),other=day(program);
      when.appendChild(el('b',C.clock(program.start)));if(other)when.appendChild(el('small',other));b.appendChild(when);b.appendChild(el('span',program.title,'guide-name'));if(live)b.appendChild(el('span','TERAZ','guide-tag'));else if(again)b.appendChild(el('span','↶','guide-tag'));return b;
    }
    loadGuide(channel,true).then(function(programs){
      if(drawer!==mine||mine.guide!==guide)return;if(!programs.length){note.textContent='Dostawca nie podaje programu dla tego kanału.';return;}
      var now=Date.now()/1000,at=0;programs.some(function(p,index){at=index;return p.end>now;});panel.removeChild(note);panel.appendChild(about);list=wheel('guide-list',76,7,row,detail);panel.appendChild(list.node);list.set(programs,at);guide.move=list.move;if(modal.hidden)list.focus();
    },function(error){if(drawer===mine&&mine.guide===guide)note.textContent=error&&error.message||'Nie udało się pobrać programu.';});
  }
  function loadBar(){var channel=state.playing;if(!channel||channel.kind!=='tv')return;loadGuide(channel,false).then(function(rows){if(state.playing===channel){barGuide=rows;updateBar();}},function(){if(state.playing===channel){barGuide=[];updateBar();}});}
  function playbackStatus(text){document.getElementById('playback-status').textContent=text;controls();}
  function say(text,error){failed=!!error;pauseFace();if(state.playing)playbackStatus(text);else if(liveCard)liveCard.say(error?'Brak obrazu':text);}
  function play(channel,from){
    if(state.playing)remember();else{returnFocus=document.activeElement;zapList=null;}if(channel.kind!=='tv')closeDrawer();
    // The previewed channel only grows to full screen: no second connection to the provider.
    var ready=!state.playing&&state.preview&&state.preview.url===channel.url&&!failed;if(channel.kind==='episode'&&state.series&&!channel.from)channel.from=state.series.name;
    seat=from||(state.preview&&state.preview.url===channel.url&&seat)||channel.url;state.preview=null;state.playing=channel;barGuide=null;if(channel.kind==='tv')lastLive=channel.url;watched(channel);place();document.getElementById('player').hidden=false;document.getElementById('app').hidden=true;barName(channel);
    var logo=document.getElementById('bar-logo'),live=channel.kind==='tv';empty(logo);logo.appendChild(logoBox(channel));fillStrip();['rewind','forward','tracks'].forEach(function(action){document.querySelector('[data-action="'+action+'"]').hidden=live;});
    episodeButtons();say(ready&&!preparing&&!recovery.waiting?'':'Wczytywanie…');if(!drawer){enterBar(false);document.querySelector('[data-action="pause"]').focus();}loadBar();if(!ready)launch(channel);
  }
  function watched(channel){if(['tv','movie','episode'].indexOf(channel.kind)<0)return;state.recent=[brief(channel)].concat(state.recent.filter(function(c){return c.url!==channel.url;})).slice(0,12);persist();}
  /** Codes reported by AVPlay; the viewer gets a sentence, the log gets the code. */
  function reason(code){code=String(code||'');return/COMPLETED|CONNECTION|NETWORK|GENEREIC|GENERIC|TIMED?_?OUT/i.test(code)?'Serwer nie wysyła obrazu lub połączenie zostało przerwane. Spróbuj ponownie lub wybierz inny kanał.':/NOT_SUPPORTED|FORMAT|CODEC|DECODE/i.test(code)?'Telewizor nie obsługuje formatu tego materiału.':/NO_SUCH_FILE|INVALID_URI|URI/i.test(code)?'Dostawca nie udostępnia teraz tego materiału.':'Nie można odtworzyć. Sprawdź źródło, internet lub zgodność kodeka.';}
  function code(error){return error&&(error.name||error.message)?[error.name,error.message].filter(Boolean).join(' '):String(error||'nieznany błąd');}
  function streamInfo(){var facts=[],player=av();if(!player)return facts;try{player.getCurrentStreamInfo().forEach(function(track){var info={};try{info=JSON.parse(track.extra_info||'{}');}catch(ignore){}if(track.type==='VIDEO')facts.push(['Obraz',[info.Width&&info.Height?info.Width+'×'+info.Height:'',info.fourCC||info.codec_fourcc||'',Number(info.Bit_rate)>0?Math.round(info.Bit_rate/1000)+' kb/s':''].filter(Boolean).join(', ')||'brak danych']);if(track.type==='AUDIO')facts.push(['Dźwięk',[info.fourCC||info.codec_fourcc||'',info.language||'',info.channels?info.channels+' kan.':'',Number(info.sample_rate)>0?info.sample_rate+' Hz':''].filter(Boolean).join(', ')||'brak danych']);});}catch(ignore){}return facts;}
  function playbackInfo(){
    var channel=state.playing,s=streamStats||{},player=av(),rows=[],waiting=s.waiting||0;if(!channel)return;if(s.since)waiting+=Date.now()-s.since;try{rows.push(['Stan odtwarzacza',preparing?'przygotowywanie':player?player.getState():'przeglądarka']);}catch(ignore){}
    rows=rows.concat(preparing?[]:streamInfo());if(s.ready)rows.push(['Start obrazu',(s.ready/1000).toFixed(1)+' s']);if(channel.kind==='tv')rows.push(['Odbiór',s.steady?'stabilny':settings.stable?'zwykły · stabilny niedostępny':'zwykły']);rows.push(['Przerwy na ładowanie',(s.pauses||0)+(waiting?', razem '+(waiting/1000).toFixed(1)+' s':'')],['Sieć',network()]);if(s.error)rows.push(['Ostatni błąd',s.error]);
    menu('Informacje o odtwarzaniu',[['Odśwież dane',playbackInfo],['Zapisz w logach',function(){L.info('Odtwarzanie',channel.name+' · '+rows.map(function(row){return row[0]+': '+row[1];}).join('; '));closeModal();playbackStatus('Zapisano w logach.');}]],playerOptions);dialog.insertBefore(el('p',rows.map(function(row){return row[0]+': '+L.clean(row[1]);}).join('\n')),dialog.children[1]);
  }
  /** Opens the stream for the preview or the full screen, whichever is active. */
  function launch(channel){recovery=plan(channel);attempt(channel);}
  /** What to open after consecutive failures: the same address first, then other qualities of the same station. */
  function plan(channel){var others=variants(channel).filter(playable);return{channel:channel,tries:0,waiting:false,order:channel.kind==='tv'?[channel,channel,others[0]||channel,channel,others[1]||channel,channel]:[channel,channel,channel]};}
  /** Panels often refuse the first connection right after a channel change and drop live streams; one error is not the end. */
  function trouble(target,stats,text,stage){
    var token=++playerToken,mine=recovery,format=/NOT_SUPPORTED|FORMAT|CODEC|DECODE/i.test(text),limit=state.playing?mine.order.length:2,next;
    clearTimeout(stats.stall);stats.error=text;if(state.playing)remember();L.error('Odtwarzanie',stage+target.name+': '+text);
    // Not every provider sends channels in pieces. The plain address follows at once and does not count as an attempt.
    if(stats.steady&&(!stats.ready||Date.now()-stats.started<60000)){steadyFailed[target.url]=Date.now();L.info('Odtwarzanie','Stabilny odbiór niedostępny, zwykły odbiór: '+target.name);mine.waiting=true;say('Zwykły odbiór…');setTimeout(function(){if(token===playerToken){mine.waiting=false;attempt(target);}},1000);return;}
    do{next=mine.tries<limit?mine.order[mine.tries]:null;mine.tries++;}while(next&&format&&next.url===target.url);
    if(!next){say(reason(text),true);if(state.playing&&!format)explain(target,token);return;}
    mine.waiting=true;say('Brak sygnału · ponawianie '+mine.tries+'/'+limit+(next.url!==mine.channel.url?' · '+next.name.replace(/^[^|]{1,8}\|\s*/,''):'')+'…');
    setTimeout(function(){if(token===playerToken){mine.waiting=false;attempt(next);}},[1000,2000,2000,4000,4000,8000][mine.tries-1]);
  }
  /** After the last attempt asks the server itself, so that the viewer learns whose fault it is. */
  function explain(target,token){
    reach(target.url).then(function(){return'Serwer dostawcy odpowiada, ale nie wysyła obrazu tego kanału.';},function(error){var http=Number((/HTTP (\d+)/.exec(error.message)||[])[1]);L.error('Odtwarzanie','Sprawdzenie adresu: '+target.name+': '+error.message);return!http?'Serwer dostawcy nie odpowiada. Sprawdź internet lub wybierz inny kanał.':http>=500?'Serwer dostawcy zgłasza awarię (HTTP '+http+'). Spróbuj później lub wybierz inny kanał.':http===404||http===410?'Dostawca nie udostępnia teraz tego materiału (HTTP '+http+').':'Dostawca odmówił dostępu (HTTP '+http+'). Sprawdź, czy lista nie działa teraz na innym urządzeniu.';}).then(function(text){if(token===playerToken&&failed&&state.playing)say(text,true);});
  }
  /** Another quality took over: the bar, the list and the history follow what is really on the screen. */
  function adopt(target){
    if(!state.playing||state.playing.url===target.url)return'';state.playing=target;lastLive=target.url;watched(target);recovery.channel=target;recovery.order=plan(target).order;var name=target.name.replace(/^[^|]{1,8}\|\s*/,'');L.info('Odtwarzanie','Zastępcza wersja: '+target.name);
    var logo=document.getElementById('bar-logo');empty(logo);logo.appendChild(logoBox(target));barName(target);fillStrip();loadBar();return'Włączono zastępczo: '+name;
  }
  function attempt(channel){
    cue('');playerToken++;var token=playerToken,player=av();say('Wczytywanie…');if(preparing){pendingPlay=channel;return;}
    var steady=steadyAddress(channel),stats=streamStats={started:Date.now(),pauses:0,waiting:0,since:0,steady:!!steady};L.info('Odtwarzanie','Otwieranie: '+channel.name+' · '+channel.group+' · '+channel.kind+' '+L.clean(steady||channel.url)+(steady?' · stabilny odbiór':'')+(state.playing?'':' · podgląd'));
    try{if(player){
      document.getElementById('html-player').style.display='none';try{player.close();}catch(ignore){}player.open(steady||channel.url);
      player.setListener({onbufferingstart:function(){if(token!==playerToken)return;if(stats.ready&&!stats.since){stats.pauses++;stats.since=Date.now();if(channel.kind==='tv')stats.stall=setTimeout(function(){var paused=false;try{paused=player.getState()==='PAUSED';}catch(ignore){}if(token===playerToken&&stats.since&&!paused)trouble(channel,stats,'BUFFERING_TIMEOUT','');},25000);}say('Buforowanie…');},onbufferingcomplete:function(){if(token!==playerToken)return;clearTimeout(stats.stall);if(stats.since){var gap=Date.now()-stats.since;stats.since=0;stats.waiting+=gap;L.info('Odtwarzanie','Przerwa na ładowanie '+(gap/1000).toFixed(1)+' s · '+channel.name);if(stutter(channel,stats,token))return;}say('');},onevent:function(type,data){if(token===playerToken)L.detail('Odtwarzacz',type+' '+(data||''));},onstreamcompleted:function(){if(token!==playerToken)return;if(channel.kind==='tv'){trouble(channel,stats,'STREAM_COMPLETED','');return;}stop();delete state.progress[channel.url];persist();if(state.movie)movie(state.movie,state.movieFrom);},onerror:function(error){if(token===playerToken)trouble(channel,stats,code(error),'');},onsubtitlechange:function(duration,text,type){if(token===playerToken&&cuesOn&&state.playing&&String(type)!=='1')cue(text,duration);}});
      place();beginTracks(channel);silence(player);preparing=true;var answered=false;
      function settled(){if(answered)return false;answered=true;clearTimeout(guardTimer);preparing=false;if(token!==playerToken){try{player.close();}catch(ignore){}var next=pendingPlay;pendingPlay=null;if(next)attempt(next);return false;}return true;}
      // Without an answer from the television no other channel could ever be opened.
      var guardTimer=setTimeout(function(){if(settled()){try{player.close();}catch(ignore){}trouble(channel,stats,'PREPARE_TIMEOUT','Przygotowanie: ');}},steady?15000:40000);
      player.prepareAsync(function(){if(!settled())return;applyDisplay();place();function begin(){if(token!==playerToken)return;resume(player);if(picked.due)setTimeout(function(){if(token===playerToken&&picked.due)applyTracks(player);},1500);stats.ready=Date.now()-stats.started;if(steady)steadyWorks=true;L.info('Odtwarzanie','Start po '+(stats.ready/1000).toFixed(1)+' s · '+channel.name+' · '+streamInfo().map(function(row){return row[1];}).join('; '));if(channel.kind==='tv')watchTime(player,channel,token,stats);var note=adopt(channel)||recovery.note||'';recovery.note='';say(note);if(note)setTimeout(function(){if(token===playerToken&&document.getElementById('playback-status').textContent===note)say('');},8000);
        setTimeout(function(){if(token===playerToken)recovery=plan(channel);},30000);}var position=resumePosition(channel);if(position)player.seekTo(position,begin,begin);else begin();},function(error){if(settled())trouble(channel,stats,code(error),'Przygotowanie: ');});
    }else{var video=document.getElementById('html-player');video.style.display='block';applyDisplay();video.src=channel.url;var promise=video.play();if(promise&&promise.then)promise.then(function(){if(token===playerToken)say('');},function(){if(token===playerToken)say('Podgląd przeglądarkowy nie obsługuje tego strumienia. Na Samsungu używany jest odtwarzacz AVPlay.',true);});}}
    catch(error){preparing=false;stats.error=code(error);L.error('Odtwarzanie','Uruchomienie: '+channel.name+': '+stats.error);say('Nie można uruchomić odtwarzania tego materiału.',true);}
  }
  function onDemand(channel){return channel.kind==='movie'||channel.kind==='episode';}
  function resumePosition(channel){return onDemand(channel)&&state.progress[channel.url]?state.progress[channel.url].position:0;}
  /** Keeps the place in films and episodes; the start and the credits count as not started and finished. */
  function remember(){var channel=state.playing,player=av();if(!channel||!onDemand(channel)||!player||preparing)return;try{var position=player.getCurrentTime(),duration=player.getDuration();if(!(duration>0)||!(position>0))return;if(position<60000||position>duration-60000)delete state.progress[channel.url];else state.progress[channel.url]={position:position,duration:duration,updated:Date.now()};var urls=Object.keys(state.progress);if(urls.length>200)urls.sort(function(a,b){return state.progress[a].updated-state.progress[b].updated;}).slice(0,urls.length-200).forEach(function(url){delete state.progress[url];});persist();}catch(ignore){}}
  /**
   * Buffer sizes stay at the TV's defaults: a plain live stream arrives in real time, so asking for a larger reserve only lengthens every pause.
   * With "Stabilny odbiór" the address in pieces (HLS) is used, which has a reserve of its own. Returns '' when the plain address has to do.
   */
  function steadyAddress(channel){
    if(!settings.stable||channel.kind!=='tv'||/\.m3u8(?:$|[?#])/i.test(channel.url)||steadyFailed[channel.url]>Date.now()-600000||!steadyWorks&&Object.keys(steadyFailed).length>2)return'';
    var own=epgAccount(channel);return own?C.steady(own.account,own.channel.streamId):'';
  }
  /** Three pauses in three minutes: a lighter version takes over, or the viewer hears what else can be done. */
  function stutter(channel,stats,token){
    var now=Date.now(),other;stats.recent=(stats.recent||[]).filter(function(time){return now-time<180000;}).concat(now);if(stats.recent.length<3||state.playing!==channel||channel.kind!=='tv')return false;
    other=settings.switching&&chosen!==channel.url&&C.lighter(channel,variants(channel).filter(playable));
    if(other&&modal.hidden){L.info('Odtwarzanie','Zacinanie: zmiana na lżejszą wersję: '+other.name);play(other,seat);recovery.note='Obraz się zacinał · włączono: '+other.name.replace(/^[^|]{1,8}\|\s*/,'');return true;}
    return other?false:advise(channel,stats,token);
  }
  function advise(channel,stats,token){
    if(stats.told||state.playing!==channel)return false;var tip=variants(channel).some(playable)?'Inna wersja kanału':settings.stable?'':'Stabilny odbiór';if(!tip)return false;stats.told=true;tip='Kanał się zacina? Opcje → '+tip;
    say(tip);setTimeout(function(){if(token===playerToken&&document.getElementById('playback-status').textContent===tip)say('');},10000);return true;
  }
  /** Episodes of the series being watched. One opened from the start page fetches its list, because no series page is behind it. */
  function siblings(channel){
    if(state.series&&state.series.url===channel.show)return Promise.resolve(state.items);if(!channel.show)return Promise.resolve([]);if(episodeList&&episodeList.show===channel.show)return episodeList.promise;
    var mine=episodeList={show:channel.show},job=/^m3u-series:/.test(channel.show)?ensure('series').then(function(){return((state.catalogs.series||[]).filter(function(c){return c.url===channel.show;})[0]||{}).episodes||[];}):task({type:'episodes',account:panelAccount()||state.account,channel:{url:channel.show,name:channel.from||''}}).then(function(result){return result.items;});
    mine.promise=job.then(function(items){items.forEach(function(c){c.show=channel.show;c.from=channel.from;});mine.items=items;return items;}).catch(function(error){if(episodeList===mine)episodeList=null;L.error('Seriale','Lista odcinków: '+error.message);return[];});return mine.promise;
  }
  function episodeAt(step){var channel=state.playing,rows=channel&&channel.kind==='episode'?state.series&&state.series.url===channel.show?state.items:episodeList&&episodeList.show===channel.show&&episodeList.items||[]:[],at=channel?indexOf(rows,channel.url):-1;return at<0?null:rows[at+step]||null;}
  function episodeButtons(){
    var channel=state.playing,show=channel.kind==='episode'&&!!channel.show;function draw(){[['previous',-1],['following',1]].forEach(function(pair){var b=document.querySelector('[data-action="'+pair[0]+'"]');b.hidden=!show;b.disabled=!episodeAt(pair[1]);});}
    // Episodes watched before 2.11.0 did not note their series; a playlist library can still tell.
    if(channel.kind==='episode'&&!show&&state.account&&state.account.type==='m3u')ensure('series').then(function(){(state.catalogs.series||[]).some(function(c){if(!c.episodes||indexOf(c.episodes,channel.url)<0)return false;channel.show=c.url;channel.from=channel.from||c.name;return true;});if(channel.show&&state.playing===channel)episodeButtons();},function(){});
    draw();if(show)siblings(channel).then(function(){if(state.playing===channel)draw();});
  }
  function otherEpisode(step){
    var next=episodeAt(step),action=step>0?'following':'previous',held_=document.activeElement===document.querySelector('[data-action="'+action+'"]');if(!next){note(step>0?'To ostatni odcinek.':'To pierwszy odcinek.');return;}
    // The list behind the player opens on the season that is being watched.
    if(state.series&&state.group)state.group=next.group;play(next);var b=document.querySelector('[data-action="'+action+'"]');if(held_&&!b.disabled)b.focus();
  }
  function zap(step){if(state.playing&&state.playing.kind==='episode'){otherEpisode(step);return;}if(!state.playing||state.playing.kind!=='tv')return;var rows=liveRows(),at=placeOf(rows,state.playing);if(at<0||rows.length<2)return;play(rows[(at+step+rows.length)%rows.length]);}
  function restart(){var channel=state.playing;if(!channel)return;closeModal();if(preparing){delete state.progress[channel.url];return;}try{var player=av();if(player)player.seekTo(0,function(){},function(){playbackStatus('Strumień nie pozwala przewijać.');});else document.getElementById('html-player').currentTime=0;controls();}catch(ignore){playbackStatus('Nie można przewinąć tego materiału.');}}
  /** The same station in other qualities. A stuttering stream is usually cured only by another one. */
  function versions(back){
    var channel=state.playing;if(!channel)return;choose('Inna wersja kanału',[channel].concat(variants(channel).filter(playable)).map(function(c){return[c.url,[clean(c)].concat(C.label(c.name,true).tags).join(' · ')+(c.group?' – '+c.group:'')];}),channel.url,function(url){
      closeModal();var other=variants(channel).filter(function(c){return c.url===url;})[0];if(!other||state.playing!==channel)return;L.info('Odtwarzanie','Wybrana inna wersja: '+other.name);chosen=other.url;play(other,seat);},back);
    dialog.insertBefore(el('p','Gdy obraz się zacina, wybierz wersję HD zamiast FHD albo bez oznaczenia HEVC.'),dialog.children[1]);
  }
  /** Picture that stands still although the television reports no loading: the stream or its decoding is at fault, not the internet. */
  function watchTime(player,channel,token,stats){
    var time=0,clock=0,pauses=0,left=10;(function check(){if(token!==playerToken||left<1)return;var now=Date.now(),at=0;try{if(player.getState()==='PLAYING')at=player.getCurrentTime();}catch(ignore){}
      var real=now-clock,moved=at-time;if(at&&time&&!stats.since&&pauses===stats.pauses&&moved>0&&real<70000&&real-moved>2000){left--;L.info('Odtwarzanie','Obraz stał bez ładowania: '+(moved/1000).toFixed(1)+' s obrazu w '+(real/1000).toFixed(1)+' s · '+channel.name);if(left===8)advise(channel,stats,token);}
      time=at;clock=now;pauses=stats.pauses;setTimeout(check,60000);})();
  }
  function playerOptions(){var channel=state.playing,rows=[];if(!channel)return;rows.push(['Dźwięk i napisy',function(){tracks(playerOptions);}]);if(channel.kind==='tv'){if(variants(channel).some(playable))rows.push(['Inna wersja kanału',function(){versions(playerOptions);},'gdy obraz się zacina']);rows.push(['Program TV i archiwum',function(){showGuide(channel);}],['Następny kanał',function(){closeModal();zap(1);}],['Poprzedni kanał',function(){closeModal();zap(-1);}]);}else{if(episodeAt(1))rows.push(['Następny odcinek',function(){closeModal();otherEpisode(1);},clean(episodeAt(1))]);if(episodeAt(-1))rows.push(['Poprzedni odcinek',function(){closeModal();otherEpisode(-1);},clean(episodeAt(-1))]);rows.push(['Odtwórz od początku',restart]);}rows.push(['Format obrazu',function(){chooseDisplay(playerOptions);},label(DISPLAY,settings.display)],['Stabilny odbiór',function(){chooseStable(playerOptions,function(){closeModal();if(state.playing)play(state.playing,seat);});},label(STABLE,settings.stable)]);if(channel.kind!=='archive')rows.push([isSaved(channel)?'Usuń z ulubionych':'Dodaj do ulubionych',function(){closeModal();favorite(channel);}]);rows.push(['Informacje o odtwarzaniu',playbackInfo]);menu('Opcje odtwarzania',rows);}
  function halt(){playerToken++;cue('');pendingPlay=null;var player=av();try{if(player&&!preparing){player.stop();player.close();}else if(!player){var video=document.getElementById('html-player');video.pause();video.removeAttribute('src');video.load();}}catch(ignore){}}
  /** Leaves the full screen. Live TV returns to the list and keeps playing in the preview. */
  function stop(off){
    var channel=state.playing,list=state.section==='tv'&&!state.home&&!state.movie&&!state.finding;if(!channel)return;closeDrawer(true);remember();clearTimeout(hideTimer);state.playing=null;cue('');document.getElementById('app').hidden=false;
    if(list&&channel.kind==='tv'&&settings.preview&&off!==true&&!failed){state.preview=channel;var player=av();try{if(player&&player.getState()==='PAUSED')resume(player);}catch(ignore){}}else{halt();document.getElementById('player').hidden=true;}
    if(off===true){zapList=null;return;}if(state.home)home(state.mine);else if(state.finding)find();else if(state.movie)movie(state.movie,state.movieFrom);else if(list){var rows=liveRows(),at=channel.kind==='tv'?placeOf(rows,channel):-1;zapList=null;catalog(at<0?lastLive:rows[at].url);}else catalog(channel.url);
  }
  function pause(){if(failed&&state.playing){launch(state.playing);return;}if(preparing)return;try{var player=av();if(player){if(player.getState()==='PLAYING')player.pause();else if(player.getState()==='PAUSED')resume(player);}else{var video=document.getElementById('html-player');if(video.paused)video.play();else video.pause();}pauseFace();controls();}catch(ignore){}}
  function seek(delta){if(!state.playing||preparing)return;if(state.playing.kind==='tv'){playbackStatus('Ten kanał jest nadawany na żywo. Przewijanie zależy od archiwum dostawcy.');return;}try{var player=av();if(player){var position=Math.max(0,Math.min(player.getDuration()-1000,player.getCurrentTime()+delta*1000));cue('');player.seekTo(position,function(){},function(){playbackStatus('Strumień nie pozwala przewijać.');});}else{var video=document.getElementById('html-player');video.currentTime=Math.max(0,video.currentTime+delta);}controls();}catch(ignore){playbackStatus('Nie można przewinąć tego materiału.');}}
  /*
   * Audio and subtitles. The choice is kept per language, separately for live TV and for films and series, and returns with
   * the next episode. AVPlay accepts a new track only while it plays, so a choice made during a pause waits for the end of it.
   */
  function trackKind(channel){return onDemand(channel)?'vod':'tv';}
  function trackRows(player){
    var counts={},rows=[];try{(player.getTotalTrackInfo()||[]).forEach(function(track){
      if(track.type!=='AUDIO'&&track.type!=='TEXT')return;var info={};try{info=JSON.parse(track.extra_info||'{}')||{};}catch(ignore){}
      var tongue=C.speech(info.language||info.track_lang),slot=track.type+tongue.code,n=counts[slot]=(counts[slot]||0)+1,sound={1:'mono',2:'stereo',6:'5.1',8:'7.1'}[Number(info.channels)];
      rows.push({type:track.type,index:Number(track.index),code:tongue.code,key:tongue.code+'#'+n,name:tongue.name?tongue.name+(n>1?' '+n:''):'Ścieżka '+n,hint:track.type==='AUDIO'?[/^[\w.+-]{2,8}$/.test(info.fourCC||'')?info.fourCC:'',sound].filter(Boolean).join(' · '):''});
    });}catch(ignore){}return rows;
  }
  function trackFor(rows,type,key){if(!key||key==='off')return null;var mine=rows.filter(function(row){return row.type===type;}),code=key.split('#')[0];return mine.filter(function(row){return row.key===key;})[0]||code&&mine.filter(function(row){return row.code===code;})[0]||null;}
  function currentTrack(player,type){var index=null;try{player.getCurrentStreamInfo().forEach(function(track){if(track.type===type)index=Number(track.index);});}catch(ignore){}return index;}
  function beginTracks(channel){var saved=settings.tracks[trackKind(channel)]||{};if(picked.url!==channel.url)picked={url:channel.url,audio:saved.audio||'',text:saved.text||'off'};picked.due=true;cuesOn=false;cue('');}
  /** Puts the chosen tracks into effect; false when the player is not ready for it yet. */
  function applyTracks(player,only){
    var rows=trackRows(player),failure='';try{if(player.getState()!=='PLAYING')return false;}catch(ignore){return false;}
    if(only!=='TEXT'){var audio=trackFor(rows,'AUDIO',picked.audio);if(audio&&currentTrack(player,'AUDIO')!==audio.index)try{player.setSelectTrack('AUDIO',audio.index);}catch(error){failure='Telewizor nie pozwolił zmienić ścieżki dźwiękowej.';L.error('Odtwarzanie','Ścieżka dźwiękowa '+audio.key+': '+code(error));}}
    if(only!=='AUDIO'){var text=trackFor(rows,'TEXT',picked.text);cue('');cuesOn=false;if(text)try{player.setSilentSubtitle(false);player.setSelectTrack('TEXT',text.index);cuesOn=true;}catch(error){failure='Telewizor nie pozwolił włączyć tych napisów.';L.error('Odtwarzanie','Napisy '+text.key+': '+code(error));}if(!cuesOn)silence(player);}
    if(rows.length)picked.due=false;if(failure)note(failure);return!failure;
  }
  function silence(player){try{player.setSilentSubtitle(true);}catch(ignore){}}
  function resume(player){player.play();if(picked.due)applyTracks(player);}
  function pickTrack(type,key,name){
    var player=av(),channel=state.playing;if(!player||!channel)return;var kind=trackKind(channel),saved=settings.tracks[kind]||(settings.tracks[kind]={}),slot=type==='AUDIO'?'audio':'text';picked[slot]=key;
    // A track without a language means nothing for another film.
    if(key==='off'||key.charAt(0)!=='#'){saved[slot]=key;saveSettings();}closeModal();if(type==='TEXT'&&key==='off'){cuesOn=false;cue('');silence(player);note('Napisy wyłączone');return;}
    var paused=false;try{paused=player.getState()==='PAUSED';}catch(ignore){}if(paused){picked.due=true;if(type==='TEXT')cue('');note((type==='AUDIO'?'Dźwięk: ':'Napisy: ')+name+' · po wznowieniu');return;}
    if(applyTracks(player,type))note((type==='AUDIO'?'Dźwięk: ':'Napisy: ')+name);
  }
  function tracks(back){
    var player=av();back=typeof back==='function'?back:null;if(!player){message('Ścieżki audio i napisy są dostępne w odtwarzaczu telewizora Samsung.',back);return;}if(preparing||failed){message(failed?'Materiał nie jest teraz odtwarzany.':'Poczekaj, aż materiał się wczyta.',back);return;}
    var rows=trackRows(player),sounds=rows.filter(function(row){return row.type==='AUDIO';}),texts=rows.filter(function(row){return row.type==='TEXT';}),now=trackFor(rows,'AUDIO',picked.audio),index=now?now.index:currentTrack(player,'AUDIO'),text=trackFor(rows,'TEXT',picked.text),start=null;
    if(index===null&&sounds[0])index=sounds[0].index;
    showModal('Dźwięk i napisy',function(root){
      function row(type,on,name,hint,key){var b=button((on?'● ':'○ ')+name,function(){pickTrack(type,key,name);},'menu-item');if(hint)b.appendChild(el('small',hint));root.appendChild(b);if(on&&!start)start=b;}
      root.appendChild(el('h3','Dźwięk'));if(sounds.length)sounds.forEach(function(track){row('AUDIO',track.index===index,track.name,track.hint,track.key);});else root.appendChild(el('p','Ten materiał nie podaje listy ścieżek dźwiękowych.'));
      root.appendChild(el('h3','Napisy'));if(texts.length){row('TEXT',!text,'Wyłączone','','off');texts.forEach(function(track){row('TEXT',track===text,track.name,track.hint,track.key);});}else root.appendChild(el('p','Ten materiał nie ma napisów.'));
      root.appendChild(button(back?'Wróć':'Zamknij',back||closeModal,'menu-item'));
    },back);if(start)start.focus();
  }
  /** Shows one caption for its time; the time stands still while the film is paused. */
  function cue(text,duration){
    var node=document.getElementById('subtitle'),lines=C.caption(text),left=Number(duration);clearInterval(cueTimer);empty(node);document.body.classList.toggle('captioned',!!lines);if(!lines)return;node.appendChild(el('span',lines));
    // Some televisions report seconds or nothing at all.
    if(!(left>0))left=5000;else if(left<100)left*=1000;left=Math.min(left,20000);
    cueTimer=setInterval(function(){var paused=false;try{paused=av().getState()==='PAUSED';}catch(ignore){}if(!paused&&(left-=100)<=0)cue('');},100);
  }
  [['previous','previous'],['following','following']].forEach(function(pair){var b=document.querySelector('[data-action="'+pair[0]+'"]'),name=el('span',pair[0]==='previous'?'Poprzedni':'Następny');if(pair[0]==='previous')b.appendChild(icon(pair[1]));b.appendChild(name);if(pair[0]!=='previous')b.appendChild(icon(pair[1]));});
  [['player-back','close'],['player-options','settings']].forEach(function(pair){document.querySelector('[data-action="'+pair[0]+'"]').appendChild(icon(pair[1]));});
  Array.prototype.forEach.call(document.querySelectorAll('[data-action]'),function(b){b.onclick=function(){var action=b.getAttribute('data-action');if(action==='player-back')stop();else if(action==='pause')pause();else if(action==='rewind')seek(-30);else if(action==='forward')seek(30);else if(action==='tracks')tracks();else if(action==='previous')otherEpisode(-1);else if(action==='following')otherEpisode(1);else if(action==='player-options')playerOptions();};});
  function back(){if(!modal.hidden){if(modalBack)modalBack();else closeModal();return;}if(drawer){drawer.back();return;}if(state.playing){stop();return;}if(state.loading){if(!state.ticket&&loadWorker){loadWorker.terminate();loadWorker=null;}state.loading=false;home();return;}if(state.movie){var film=state.movie;if(state.movieFrom==='home')home(state.mine);else if(state.movieFrom==='find')find();else catalog(film.url);return;}if(state.finding){leaveFind();return;}if(state.series&&state.seriesFrom==='home'){home(state.mine);return;}if(state.series&&state.seriesFrom==='find'){find();return;}if(state.series){var opened=state.series.url;state.series=null;state.onlyFavorites=gridOnly;state.items=state.catalogs.series||[];state.group=gridOnly?'':state.places.series||'';catalog(opened);return;}if(!state.home||state.mine){home();return;}exit();}
  function exit(){showModal('Zamknąć OKTV Player?',function(root){root.appendChild(button('Zostań',closeModal,'menu-item'));root.appendChild(button('Wyjście',function(){try{tizen.application.getCurrentApplication().exit();}catch(ignore){closeModal();}},'menu-item'));});}
  document.addEventListener('keydown',function(e){var code=e.keyCode,moment=Date.now();held.times=held.code===code&&moment-held.last<350?held.times+1:0;held.code=code;held.last=moment;if(state.finding&&!state.playing&&modal.hidden&&listing&&listing.type&&!e.ctrlKey&&!e.altKey&&!e.metaKey){if(e.key&&e.key.length===1&&/[^\s]/.test(e.key)&&code>=48&&code!==415&&code<229){e.preventDefault();listing.type(look.query+e.key.toLowerCase());return;}if(code===8&&look.query){e.preventDefault();listing.type(look.query.slice(0,-1));return;}if(code>=37&&code<=40&&listing.pad(code)){e.preventDefault();return;}}if(code===10009||code===27||(code===8&&document.activeElement.tagName!=='INPUT')){e.preventDefault();back();return;}if(state.loading)return;if(drawer&&modal.hidden&&drawer.key(code)){e.preventDefault();return;}if(state.playing&&modal.hidden){var hidden=document.getElementById('player-controls').hidden;var live=state.playing.kind==='tv';if(code===13&&(hidden||live&&!inBar&&!failed&&document.activeElement===document.querySelector('[data-action="pause"]'))||live&&(code===38||code===40)){e.preventDefault();controls();enterBar(true);return;}if(hidden&&!live&&(code===37||code===39)){e.preventDefault();seek(code===39?30:-30);return;}if(code===427||code===33){e.preventDefault();zap(1);controls();return;}if(code===428||code===34){e.preventDefault();zap(-1);controls();return;}if(!live&&(code===10233||code===10232)){e.preventDefault();zap(code===10233?1:-1);controls();return;}if(live&&(code===37||code===39)){e.preventDefault();if(hidden||!inBar||code===37&&document.activeElement===document.querySelector('[data-action="pause"]')){if(code===37)openChannels();else openGuide(state.playing);return;}moveBar(code===39?1:-1);controls();return;}}if(!state.playing&&modal.hidden&&code>=37&&code<=40){var here=document.activeElement,side=here&&here.closest&&here.closest('.side'),tool=here&&here.closest&&here.closest('.tools');if(side){e.preventDefault();var stops=Array.prototype.slice.call(side.querySelectorAll('button')),stop=stops[stops.indexOf(here)+(code===38?-1:code===40?1:0)];if(code===39)enterContent();else if(stop&&code!==37)stop.focus();return;}if(tool&&code===40){e.preventDefault();enterContent();return;}}if(!state.playing&&modal.hidden&&listing&&(code>=37&&code<=40||code===427||code===428||code===33||code===34)){var active=document.activeElement,groups=active&&active.parentNode;if(listing.node.contains(active)){e.preventDefault();if(listing.move(code))return;if(code===37){var chosen=screen.querySelector('.bouquets .active');if(chosen){chosen.focus();return;}}}else if(groups&&groups.className==='bouquets'){if(code===39){e.preventDefault();active.click();return;}var near=active,skip=code===427||code===428||code===33||code===34?10:Math.min(5,stride()),ahead=code===40||code===428||code===34;if(code!==37)while(skip--&&(ahead?near.nextSibling:near.previousSibling))near=ahead?near.nextSibling:near.previousSibling;if(near===active)near=null;if(near){e.preventDefault();near.focus();near.scrollIntoView({block:'nearest'});return;}if(code===40){e.preventDefault();return;}}}if(!state.playing&&modal.hidden&&(code===38||code===40)&&state.series){var spot=document.activeElement,choice=screen.querySelector('.series-actions button');if(choice&&spot&&spot.parentNode===choice.parentNode){var beside=code===38?spot.previousSibling:spot.nextSibling;if(beside&&!beside.hidden){e.preventDefault();beside.focus();return;}if(code===40){e.preventDefault();enterContent();return;}}else if(choice&&code===38&&spot&&spot.closest&&spot.closest('.catalog-body')){e.preventDefault();choice.focus();return;}}
    if(code>=37&&code<=40){if(document.activeElement.tagName==='INPUT'&&(code===37||code===39))return;e.preventDefault();if(state.playing)controls();spatial(code);return;}if(code===13){if(document.activeElement.tagName==='INPUT'&&document.activeElement.type!=='checkbox')return;e.preventDefault();if(document.activeElement&&document.activeElement.click)document.activeElement.click();return;}if(code===457||code===406||code===77){if(state.playing){e.preventDefault();if(modal.hidden)playerOptions();return;}var here_=document.activeElement,selected=here_._channel||here_._season&&state.series;if(selected){e.preventDefault();options(selected);}return;}if(code===405&&modal.hidden){var target=document.activeElement,item=state.playing?state.playing.kind==='archive'?null:state.playing:target._season&&state.series?seasonOf(target._season):target._channel;if(item){e.preventDefault();favorite(item);}return;}if(state.playing&&!preparing){if(code===10252||code===179){e.preventDefault();pause();}else if(code===415){e.preventDefault();var player=av();if(player&&player.getState()==='PAUSED')resume(player);}else if(code===19){e.preventDefault();var active=av();if(active&&active.getState()==='PLAYING')active.pause();}else if(code===413){e.preventDefault();stop();}else if(code===417){e.preventDefault();seek(30);}else if(code===412){e.preventDefault();seek(-30);}}});
  document.addEventListener('keyup',function(){held.code=0;held.times=0;});
  document.addEventListener('visibilitychange',function(){L.info('Aplikacja',document.hidden?'W tle':'Na ekranie');if(document.hidden){saveLog();if(state.playing)stop(true);endPreview();}else if(!state.playing&&!state.loading&&modal.hidden){if(state.home)home(state.mine);else if(state.finding)find();else if(state.movie)movie(state.movie,state.movieFrom);else catalog(lastLive);}});
  try{['MediaPlayPause','MediaPlay','MediaPause','MediaStop','MediaFastForward','MediaRewind','MediaTrackNext','MediaTrackPrevious','ColorF0Red','ColorF1Green','ColorF2Yellow','ColorF3Blue','Info','ChannelUp','ChannelDown'].forEach(function(key){try{tizen.tvinputdevice.registerKey(key);}catch(ignore){}});}catch(ignore){}
  function tick(){var node=document.getElementById('clock');if(!node)return;var now=new Date(),day='';try{day=now.toLocaleDateString('pl-PL',{weekday:'short',day:'numeric',month:'short'});}catch(ignore){}document.getElementById('date').textContent=day;node.textContent=C.clock(now.getTime()/1000);}setInterval(function(){tick();if(state.playing)loadBar();else if(state.home)refreshShows();else if(liveCard)liveCard.refresh();},30000);setInterval(function(){if(state.playing&&!document.getElementById('player-controls').hidden)updateBar();},1000);
  window.addEventListener('error',function(event){if(event.message)L.error('Aplikacja',event.message+' ('+String(event.filename||'').split('/').pop()+':'+(event.lineno||0)+')');});window.addEventListener('unhandledrejection',function(event){L.error('Aplikacja','Nieobsłużony błąd: '+code(event.reason));});
  // Errors are written almost at once, ordinary entries at most every 20 seconds.
  L.changed(function(urgent){if(logTimer&&!urgent)return;clearTimeout(logTimer);logTimer=setTimeout(saveLog,urgent?1000:20000);});
  TVStorage.load('settings').catch(function(){return null;}).then(function(saved){if(saved&&saved.weak&&saved.stable===undefined)saved.stable=true;if(saved)Object.keys(settings).forEach(function(key){if(saved[key]!==undefined)settings[key]=saved[key];});L.level(settings.log);return TVStorage.load('log').catch(function(){return null;});}).then(function(saved){L.restore(saved);L.info('Aplikacja','Start '+VERSION+' · '+device().slice(1,6).filter(function(row){return!/^niezna/.test(row[1]);}).map(function(row){return row[0]+' '+row[1];}).join(' · '));return TVStorage.load('session');}).then(function(saved){if(saved){guard(saved.account);state.progress=saved.progress||{};state.recent=saved.recent||[];lastLive=(state.recent.filter(function(c){return c.kind==='tv';})[0]||{url:''}).url;state.source=saved.account?saved.account.server+saved.account.user:'';state.account=saved.account;state.favorites=saved.favorites||{};state.sort=saved.sort||{};}return state.account?TVStorage.load('home').catch(function(){return null;}):null;}).then(function(saved){if(saved&&saved.source===state.account.id)snapshot=saved.parts;home();},function(error){L.error('Pamięć','Odczyt: '+(error&&error.message||'nieudany'));home();setStatus('Pamięć biblioteki jest niedostępna. Możesz dodać źródło na tę sesję.');});
})();
