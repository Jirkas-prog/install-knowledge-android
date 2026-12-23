'use strict';
const $=q=>document.querySelector(q);
const head=$('#head'), main=$('#main'), nav=$('#nav'), layer=$('#layer');
const api=window.Reader;
const esc=s=>String(s==null?'':s).replace(/[&<>"']/g,x=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[x]));
// Some WebView fonts lack scientific subscript and superscript characters.
function prose(value){
 const sub='₀₁₂₃₄₅₆₇₈₉ᵢₙₜ',sup='⁰¹²³⁴⁵⁶⁷⁸⁹⁻';
 return esc(value).replace(/[₀-₉ᵢₙₜ]/g,c=>'<sub>'+'0123456789int'[sub.indexOf(c)]+'</sub>')
   .replace(/[⁰¹²³⁴⁵⁶⁷⁸⁹⁻]/g,c=>'<sup>'+'0123456789−'[sup.indexOf(c)]+'</sup>');
}
const norm=s=>s.normalize('NFD').replace(/[\u0300-\u036f]/g,'').toLowerCase();
const date=ts=>new Date(ts).toLocaleDateString(lang==='cs'?'cs-CZ':'en-GB');
const duration=ms=>ms<60000?(Math.round(ms/100)/10).toLocaleString(lang)+' s':Math.floor(ms/60000)+' min '+Math.floor(ms%60000/1000)+' s';
const votes=['kp','kn','np','nn'], pages=['home','library','stats','settings'];
let cfg=JSON.parse(api.status()), foreground=cfg.foreground!==false, data, marks, deck, pos;
let page='home', mode='allCards', topic='', query='', modal='', syncBusy=false, autoSync=false, syncError='', connectType='github';
let analyticsOnly=false, pairingRequest=false, statsBusy=false, statsError='';
let visit=null, touch=null, toastTimer, lastSync=0, previousVisit=null, confirmAction='', focusBefore=null;
lang=cfg.lang||'cs';
function readState(){
 cfg=JSON.parse(api.status()); lang=cfg.lang||'cs';previousVisit=null;pendingFeed=false;readingFilter=null;
 data=JSON.parse(api.feed()).articles; marks=Object.assign(Object.create(null),JSON.parse(api.marks()));
 mode='allCards';topic='';query='';deck=data.slice();
 pos=Math.max(0,deck.findIndex(a=>a.id===cfg.last));
}
function current(){return deck[pos]}
function mark(a){return marks[a.id]||(marks[a.id]={})}
function save(a){api.mark(a.id,JSON.stringify(mark(a)))}
function textToast(s){
 const el=$('#toast');clearTimeout(toastTimer);el.textContent=s;el.hidden=false;
 toastTimer=setTimeout(()=>el.hidden=true,2300);
}
function notice(key){textToast(t(key))}
function log(kind,tag='',extra={},article=current()){
 if(!cfg.paired||!cfg.metrics)return;
 api.log(JSON.stringify({kind,tag,id:article?article.id:'',position:article?pos+1:0,...extra}));
}
function visible(){return foreground && !document.hidden && page==='home' && current() && (!modal||['detail','quiz'].includes(modal))}
function start(){
 if(!visible()||visit)return;
 const a=current(), now=performance.now();
 const resume=previousVisit && previousVisit.id===a.id;
 visit={id:a.id,active:now,checkpoint:now,depth:0,total:resume?previousVisit.total:0,action:resume?previousVisit.action:false};
 if(!resume)log('visit',mode);
 api.pref('last',a.id);
 if(!mark(a).seen){mark(a).seen=true;save(a)}
}
function tick(stop=false){
 if(!visit)return;
 const now=performance.now(), v=visit;
 const elapsed=Math.max(0,Math.round(now-v.checkpoint));
 const active=Math.round(Math.max(0,Math.min(now,v.active+60000)-v.checkpoint));
 if(elapsed || v.depth)log('time','',{visible:elapsed,active,depth:v.depth});
 v.checkpoint=now; v.total+=elapsed;
 if(stop){previousVisit=v;visit=null}
}
function interact(){
 if(!visit)return;
 const now=performance.now(); if(now-visit.active>60000)tick();
 visit.active=now;
}
function lifecycle(value){
 if(foreground===value)return;
 foreground=value;
 if(!value){finishTouch('cancel');tick(true)}
 else {start();log('resume','',{},page==='home'?current():null);maybeRefresh();if(page==='settings'&&!modal)refreshPanel()}
}
document.addEventListener('visibilitychange',()=>{if(document.hidden){finishTouch('cancel');tick(true)}else start()});
window.addEventListener('pagehide',()=>tick(true));
setInterval(()=>{if(visit)tick()},10000);
function depth(){
 const body=$('#sheetBody'); if(!body || !visit || modal!=='detail')return;
 const y=body.scrollTop+body.clientHeight;
 visit.depth=Math.max(visit.depth,Math.min(100,Math.floor(y/Math.max(1,body.scrollHeight)*100)));
}
function finishTouch(reason){
 const g=touch;touch=null;
 if(!g)return;
 const held=Math.round((g.movedAt||performance.now())-g.start);
 if(held>=350 && visit && visit.id===g.id)log('hold',reason,{held});
}
document.addEventListener('pointerdown',e=>{
 interact();
 if(touch){finishTouch('cancel');return}
 if(!e.isPrimary || !visit || e.target.closest('button,input,select,a,textarea,nav,header'))return;
 const region=e.target.closest('#card,#sheetBody'); if(!region)return;
 touch={start:performance.now(),x:e.clientX,y:e.clientY,id:current().id,p:e.pointerId,
   swipe:!modal,scroll:region.scrollHeight-region.clientHeight>2};
},{passive:true});
document.addEventListener('pointermove',e=>{
 if(touch && touch.p===e.pointerId && !touch.movedAt &&
    Math.hypot(e.clientX-touch.x,e.clientY-touch.y)>12)touch.movedAt=performance.now();
},{passive:true});
document.addEventListener('pointercancel',()=>finishTouch('cancel'),{passive:true});
document.addEventListener('pointerup',e=>{
 if(!touch||touch.p!==e.pointerId)return;
 const dx=e.clientX-touch.x,dy=e.clientY-touch.y,vertical=Math.abs(dy)>Math.abs(dx);
 const diff=vertical?dy:dx;
 const step=touch.swipe && (!vertical||!touch.scroll) && Math.abs(diff)>=55?(diff<0?1:-1):0;
 finishTouch(step===1?'next':step===-1?'back':'release');
 if(step){e.preventDefault();advance(step,'swipe')}
});
function btn(action,label,cls='',attrs=''){return `<button type="button" class="${cls}" data-act="${action}" ${attrs}>${label}</button>`}
function symbol(action,k,label,cls='',attrs=''){return btn(action,icon(k),cls,`aria-label="${esc(label)}" ${attrs}`)}
function item(key,value){return `<div class="row"><span>${esc(key)}</span><strong>${esc(value)}</strong></div>`}
function render(){
 document.documentElement.lang=lang;
 head.innerHTML=`<div class="brand">${logo}<b>Install Knowledge <em>the APP</em></b></div>`+
   (page==='home'?btn('topics',`<span>${esc(topic||t(mode==='allCards'?'all':mode))}</span>${icon('down',17)}`,'select')+symbol('help','help',t('help'),'help'):
    `<small>${t(page)}</small>`);
 nav.innerHTML=pages.map(k=>btn('page:'+k,icon(k,22)+'<span>'+t(k)+'</span>',page===k?'active':'',page===k?'aria-current="page"':'')).join('');
 main.className=page; main.scrollTop=0;
 if(page==='home')renderCard();
 else if(page==='library')library();
 else if(page==='settings')settings();
 else stats();
 start();
}
function renderCard(){
 const a=current();
 if(!a){
   main.innerHTML=`<div class="empty">${icon('check',48)}<h1>${t(deck.length?'end':'empty')}</h1>${btn('again',t(deck.length?'again':'reset'),'primary')}${btn('page:library',t('library'),'soft')}</div>`;return;
 }
 const min=Math.max(1,Math.ceil((a.body+' '+a.summary).split(/\s+/).length/200));
 main.innerHTML=`<section id="card">
   <div class="hero">${plate(a)}<span class="tag">${esc(a.topic)}</span></div>
   <div class="story">
    <article>
     <div class="meta">${icon('timer',15)} ${min} min <i></i> ${String(pos+1).padStart(2,'0')} / ${String(deck.length).padStart(2,'0')}</div>
     <h1>${prose(a.title)}</h1>
     <p>${prose(a.summary)}</p>
     ${btn('detail',t('read')+icon('right',18),'primary')}
    </article>
    <aside id="rail"></aside>
   </div>
   </section>
   <div class="pager">${symbol('prev','left',t('prev'),'prev',pos===0?'disabled':'')}
    <div class="progress" role="progressbar" aria-label="${t('reading')}" aria-valuenow="${pos+1}" aria-valuemin="1" aria-valuemax="${deck.length}"><i style="width:${100*(pos+1)/deck.length}%"></i></div>
    ${btn('next',t(pos===deck.length-1?'done':'next')+icon('right',18),'next')}
   </div>`;
 rail();
 const el=$('#card');el.classList.toggle('long',el.scrollHeight>el.clientHeight+2);
}
function rail(){
 const a=current();if(!a||!$('#rail'))return;
 const m=mark(a);
 const b=(v,k,cl,on)=>btn('react:'+v,icon(k,22,on),cl+(on?' selected':''),`aria-label="${t(v)}" aria-pressed="${!!on}"`);
 $('#rail').innerHTML=b('heart','heart','love',!!m.heart)+
  ['known','novel'].map((name,i)=>`<div class="pair ${name}"><small>${t(name)}</small>${votes.slice(2*i,2*i+2).map(v=>b(v,'thumb',v[1]==='n'?'reverse':'',m.vote===v)).join('')}</div>`).join('');
}
function react(v){
 const a=current(),m=mark(a);visit&&(visit.action=true);
 if(v==='heart'){m.heart=!m.heart;log('heart',m.heart?'on':'off');notice(m.heart?'like':'unlike')}
 else{m.vote=m.vote===v?'':v;log('vote',m.vote||'undo');notice(m.vote||'undo')}
 save(a);rail();
}
let pendingFeed=false;
function applyRefresh(){
 if(!pendingFeed||modal)return;
 pendingFeed=false;
 const previous=current()&&current().id;
 data=JSON.parse(api.feed()).articles;
 const ids=new Map(data.map(a=>[a.id,a]));
 // Preserve what is being read, including a card now marked as seen.
 deck=serverFeed() && mode==='personal'?selection():deck.map(a=>ids.get(a.id)).filter(Boolean);
 const listed=new Set(deck.map(a=>a.id));
 deck.push(...selection().filter(a=>!listed.has(a.id)));
 const i=deck.findIndex(a=>a.id===previous);
 pos=i>=0?i:Math.min(pos,Math.max(0,deck.length-1));
}
function advance(step,by){
 if(modal||page!=='home'||pos+step<0||pos+step>deck.length)return;
 const last=visit; tick(true);
 if(last && last.total<2000 && !last.action && step>0)log('skip',by);
 if(current())log(step>0?'next':'back',by);
 applyRefresh();pos=Math.min(deck.length,pos+step);
 if(!current())log('end',mode,{},null);
 renderCard();start();if(mode==='due'&&current())askRecall();
}
let readingFilter;
function go(name){
 finishTouch('cancel');tick(true);hide(false);
 if(page==='library' && name!=='library' && readingFilter){
   ({mode,topic,query}=readingFilter);readingFilter=null;
 }
 if(name==='library' && page!=='library')readingFilter={mode,topic,query};
 applyRefresh();
 const enteringStats=name==='stats'&&page!=='stats';
 log('menu',name,{},null);page=name;
 if(page==='stats'||page==='settings')cfg=JSON.parse(api.status());
 render();
 if(enteringStats)sendStats();
}
function show(kind,title,html){
 if(!modal)focusBefore=document.activeElement;
 if(!['detail','quiz'].includes(kind))tick(true);
 modal=kind;layer.hidden=false;
 $('#shell').setAttribute('inert','');
 layer.innerHTML=`<section id="sheet" class="${kind}" role="dialog" aria-modal="true" aria-labelledby="modalTitle">
 <div class="sheetHead"><h2 id="modalTitle">${esc(title)}</h2>${symbol('close','close',t('close'),'round')}</div>
 <div id="sheetBody">${html}</div></section>`;
 $('#sheetBody').addEventListener('scroll',()=>{interact();depth()},{passive:true});
 $('#sheet .round').focus({preventScroll:true});depth();
}
function hide(resume=true){
 if(!modal)return;
 modal='';layer.hidden=true;layer.innerHTML='';$('#shell').removeAttribute('inert');
 if(focusBefore && focusBefore.isConnected)focusBefore.focus({preventScroll:true});
 if(resume)start();
}
function goBack(){if(modal){hide();return true}if(page!=='home'){go('home');return true}return false}
const skills=['interpret','calculate','diagnose','compare','explain','design'];
const reasons=['mix','discover','interest','advance','practice','review'];
function term(value,limit){
 if(typeof value!=='string'||value.length>limit*2||/[\u0000-\u001f\u007f-\u009f\u202a-\u202e\u2066-\u2069]/.test(value))return '';
 const clean=value.trim();
 return [...clean].length<=limit?clean:'';
}
function terms(values,count,limit){
 if(!Array.isArray(values)||values.length>count)return [];
 return [...new Set(values.map(value=>term(value,limit)).filter(Boolean))];
}
function labels(a){
 return [...new Set([term(a.folder,128),...terms(a.tags,24,64)].filter(Boolean))];
}
function learningOf(a){
 const info=a.learning;
 if(!info||typeof info!=='object'||Array.isArray(info)||![1,2,3].includes(info.level)||!skills.includes(info.skill))return null;
 const concepts=terms(info.concepts,3,48),prerequisites=terms(info.prerequisites,3,48),aliases=terms(info.aliases,4,48);
 if(!concepts.length)return null;
 return {level:info.level,skill:info.skill,concepts,prerequisites,aliases};
}
function learningPanel(info){
 if(!info)return '';
 const parts=['concepts','prerequisites','aliases'].filter(k=>info[k].length).map(k=>
   '<dt>'+t(k)+'</dt><dd>'+info[k].map(s=>'<bdi>'+esc(s)+'</bdi>').join(', ')+'</dd>');
 return `<details class="learning"><summary><span>${t('level')} ${info.level}</span>
   <strong>${t('skill_'+info.skill)}</strong>${icon('down',17)}</summary><dl>${parts.join('')}</dl></details>`;
}
function recommendation(a){
 const r=a.recommendation;
 if(!serverFeed()||!r||typeof r!=='object'||Array.isArray(r)||!reasons.includes(r.reason))return '';
 const label=term(r.label,64);
 return `<aside class="reason"><strong>${t('whyCard')}</strong> ${t('reason_'+r.reason)}${label?' <bdi>'+esc(label)+'</bdi>':''}</aside>`;
}
function searchText(a){
 const info=learningOf(a);
 const extra=info?[...info.concepts,...info.prerequisites,...info.aliases]:[];
 return [a.title,a.summary,a.body,a.topic,...labels(a),...extra].join(' ');
}
function detail(){
 const a=current(); if(visit)visit.action=true;log('detail');
 const tags=labels(a),panel=learningPanel(learningOf(a));
 const meta=tags.length?'<div class="labels">'+tags.map(s=>'<span>'+esc(s)+'</span>').join('')+'</div>':'';
 show('detail',a.topic,`<h1>${prose(a.title)}</h1>${panel||meta}${recommendation(a)}<p class="lead">${prose(a.summary)}</p>
 <p class="bodyText">${prose(a.body)}</p>${panel?meta:''}
 ${question(a)}<h3>${t('sources')}</h3>${a.sources.map((s,i)=>btn('link:'+i,`<span>${esc(s.title)}<small>${esc(new URL(s.url).hostname)}</small></span>${icon('ext',19)}`,'sourceLink')).join('')}`);
}
function askRecall(){
 log('question');show('quiz',t('review'),question(current()));
}
function question(a){
 const m=mark(a);
 return `<section class="question"><h3>${t('quiz')}</h3><p>${prose(a.question)}</p><div id="solution">${btn('answer',t('check'),'soft')}</div>
 <small id="dueDate">${m.due?t('scheduled')+' · '+date(m.due):''}</small></section>`;
}
function reveal(){
 const a=current(); log('answer');
 $('#solution').innerHTML=`<p class="solution">${prose(a.answer)}</p>`+
  (mark(a).due>Date.now()?'':`<div class="inline">${btn('grade:no',t('no'),'soft')+btn('grade:yes',t('yes'),'primary')}</div>`);
}
function grade(yes){
 const a=current(),m=mark(a);if(m.due>Date.now())return;
 m.level=yes?Math.min(5,(m.level||0)+1):0;
 m.due=Date.now()+[1,1,3,7,14,30][m.level]*86400000;save(a);log('recall',yes?'yes':'no');
 $('#solution .inline').remove();$('#dueDate').textContent=t('scheduled')+' · '+date(m.due);
}
function match(a){
 const m=mark(a);
 return (!topic||a.topic===topic) && (mode==='allCards'||mode==='personal'||mode==='saved'&&m.heart||mode==='newCards'&&!m.seen||mode==='due'&&m.due&&m.due<=Date.now())
  && (!query||norm(searchText(a)).includes(norm(query)));
}
function serverFeed(){return cfg.custom&&cfg.type==='ha'}
function selection(){
 const items=data.filter(match);
 if(mode!=='personal'||serverFeed())return items;
 const weights=new Map();
 for(const a of data){
   const m=mark(a);
   if(!m.vote&&!m.heart)continue;
   const w=weights.get(a.topic)||{points:0,count:0};
   w.points+=(m.heart?2:0)+({kp:1,kn:-1,np:2,nn:-1}[m.vote]||0);
   w.count++;weights.set(a.topic,w);
 }
 const score=a=>{const w=weights.get(a.topic);return (mark(a).seen?0:5)+(w?w.points/(w.count+2):0)};
 const remaining=new Set(items),sorted=items.slice().sort((a,b)=>score(b)-score(a)),out=[];
 while(sorted.length){
   // Interleave disciplines. Every third slot goes to the first unread original suggestion.
   let choice=out.length%3===2?items.find(a=>!mark(a).seen && remaining.has(a) && a.topic!==out[out.length-1].topic):null;
   if(!choice)choice=sorted.find(a=>!out.length||a.topic!==out[out.length-1].topic)||sorted[0];
   remaining.delete(choice);out.push(choice);sorted.splice(sorted.indexOf(choice),1);
 }
 return out;
}
function filters(){
 return ['allCards','personal','saved','newCards','due'].map(k=>btn('filter:'+k,t(k),'chip '+(mode===k?'chosen':''))).join('');
}
function topics(){
 const topics=[...new Set(data.map(a=>a.topic))];
 show('topics',t('selectTopic'),`<div class="chips">${filters()}</div>`+['',...topics].map((s,i)=>btn('topic:'+i,`<span>${esc(s||t('all'))}</span><b>${s?data.filter(a=>a.topic===s).length:data.length}</b>`,'topicRow '+(topic===s?'chosen':''))).join(''));
 log('menu','topics',{},null);
}
function library(){
 main.innerHTML=`<div class="pad"><h1>${t('library')}</h1><label class="search">${icon('search',20)}<input type="search" id="q" placeholder="${t('search')}" aria-label="${t('search')}" value="${esc(query)}"></label>
 <div class="chips">${filters()}</div>${btn('topics',esc(topic||t('all'))+icon('down',16),'subtle')}<div id="list"></div></div>`;
 $('#q').addEventListener('input',e=>{query=e.target.value;list()});
 $('#q').addEventListener('change',()=>log('search',query?'query':'clear',{},null));list();
}
function list(limit=36){
 const items=selection();
 $('#list').innerHTML=(mode==='personal'?'<p class="hint">'+(serverFeed()?t('rankedHint')+(cfg.account?' · '+esc(cfg.account):''):t('personalHint'))+'</p>':'')+(items.slice(0,limit).map((a,i)=>btn('open:'+i,`<div class="mini">${plate(a)}</div><span><small>${esc(a.topic)}${mark(a).due?' · '+date(mark(a).due):''}</small><b>${prose(a.title)}</b></span>${mark(a).heart?icon('heart',17,true):''}`,'entry')).join('')||
 `<p>${t(mode==='due'?'emptyDue':'empty')}</p>${btn('reset',t('reset'),'soft')}`)+(items.length>limit?btn('more:'+(limit+36),t('more'),'soft'):'');
}
function openSelection(i){
 tick(true);hide(false);readingFilter=null;deck=selection();pos=i;page='home';
 log('select',mode);render();
 if(mode==='due'&&current())askRecall();
}

let report;
function refreshPanel(){
 const scroll=main.scrollTop;
 cfg=JSON.parse(api.status());
 if(page==='stats')stats();
 if(page==='settings')settings();
 main.scrollTop=scroll;
}
function sendStats(action='pullStats'){
 if(!cfg.paired||statsBusy||syncBusy)return;
 statsBusy=true;statsError='';refreshPanel();
 api[action]();
}
function resetDeniedFeed(error){
 if(error!=='AUTH'||cfg.type!=='ha')return false;
 const next=JSON.parse(api.status());
 // A rejected new credential leaves the current, authorised source intact.
 if(next.saved&&next.type==='ha'&&(!cfg.custom||next.custom))return false;
 finishTouch('cancel');visit=null;hide(false);readState();report=null;
 render();notice('AUTH');return true;
}
function onStats(error){
 statsBusy=false;statsError=error||'';
 if(resetDeniedFeed(error))return;
 refreshPanel();
 if(error&&page!=='stats'&&page!=='settings')notice(error);
}
function accountPanel(settingsPage){
 const disabled=syncBusy||statsBusy?'disabled':'';
 if(!cfg.paired)return `<section class="box analytics"><h3>${t('disconnected')}</h3>
   <p class="hint">${t('noTracking')}</p>${btn('pair',t('pair'),'primary',disabled)}</section>`;
 const issue=statsError||cfg.analyticsError;
 const sent=cfg.lastSent?new Date(cfg.lastSent).toLocaleString(lang==='cs'?'cs-CZ':'en-GB'):t('never');
 return `<section class="box analytics">
   <div class="identity"><b>${esc(cfg.account)}</b><small>${esc(cfg.analyticsHost)}</small></div>
   ${settingsPage?toggle('metrics','track'):'<small>'+t(cfg.metrics?'tracking':'off')+'</small>'}
   ${item(t('pending'),cfg.pending||0)}${item(t('lastSent'),sent)}
   ${issue?'<p class="error" role="alert">'+esc(t(issue))+'</p>':''}
   <div class="inline">${btn('transfer',icon('refresh',18)+t(statsBusy?'transferring':'transfer'),'soft',disabled)}</div>
   ${settingsPage?'<p class="hint">'+t('privacyInfo')+'</p><div class="inline">'+btn('export',t('export'),'soft',disabled)+
      btn('erase',t('clear'),'warning',disabled)+'</div>'+btn('unpair',t('unpair'),'warning',disabled):''}
 </section>`;
}
function legacyPanel(){
 if(!(cfg.legacy>0))return '';
 const disabled=syncBusy||statsBusy?'disabled':'';
 return `<section class="box analytics"><h3>${t('legacy')} · ${Number(cfg.legacy)}</h3>
  <p class="hint">${t('legacyHint')}</p>
  ${cfg.paired?btn('migrate',t('migrate'),'soft',disabled):''}
  ${btn('clearLegacy',t('clearLegacy'),'warning',disabled)}</section>`;
}
function stats(){
 const top='<div class="pad"><h1>'+t('stats')+'</h1>'+accountPanel(false);
 if(!cfg.paired){report=null;main.innerHTML=top+'</div>';return}
 report=JSON.parse(api.summary()||'{}')||{};
 report.rows=Object.assign(Object.create(null),report.rows);
 const entries=Object.entries(report.rows), sum=k=>entries.reduce((n,[,r])=>n+(r[k]||0),0);
 const views=sum('visits'), returns=entries.reduce((n,[,r])=>n+Math.max(0,r.visits-1),0);
 const pairs=[['visits',views],['returns',returns],['visible',duration(sum('visible'))],['active',duration(sum('active'))],['held',duration(sum('held'))],['ready',sum('ready')+' / '+sum('holds')],['readyTime',duration(sum('readyTime'))],['skips',sum('skips')],['sourcesHit',sum('sources')],['recalls',sum('correct')+' / '+sum('attempts')],['sessions',report.sessions||0],['days',report.days||0]];
 main.innerHTML=top+`<p>${t('period')} · ${cfg.custom?t(cfg.type):t('starter')}</p>
 <div class="tiles">${pairs.slice(0,6).map(([k,v])=>`<div><small>${t(k)}</small><b>${v}</b></div>`).join('')}</div>
 ${pairs.slice(6).map(([k,v])=>item(t(k),v)).join('')}<p class="hint">${t('metricHelp')}</p>
 <h3>${t('byCard')}</h3>${data.filter(a=>report.rows[a.id]).sort((a,b)=>report.rows[b.id].last-report.rows[a.id].last).map(a=>btn('history:'+data.indexOf(a),`<span>${prose(a.title)}</span><b>${duration(report.rows[a.id].active)}</b>`,'topicRow')).join('')||'<p>'+t('empty')+'</p>'}
 <h3>${t('menus')}</h3>${(report.menus||[]).map(([,key,n])=>item(key.startsWith('topic/')?key.slice(6):t(key),n)).join('')}</div>`;
}
function historyCard(a){
 const r=report.rows[a.id],m=mark(a);
 show('history',t('history'),`<h2>${prose(a.title)}</h2>${m.vote?'<p>'+t(m.vote)+'</p>':''}`+
 [['visits',r.visits],['returns',Math.max(0,r.visits-1)],['visible',duration(r.visible)],['active',duration(r.active)],['held',duration(r.held)],['ready',r.ready+' / '+r.holds],['readyTime',duration(r.readyTime)],['depth',r.depth+' %'],['skips',r.skips],['sourcesHit',r.sources],['recalls',r.correct+' / '+r.attempts]].map(([k,v])=>item(t(k),v)).join(''));
}
function toggle(k,title){
 return btn('toggle:'+k,`<span>${t(title)}</span><i></i>`,'toggle',`role="switch" aria-checked="${cfg[k]}"`);
}
function settings(){
 const busy=syncBusy||statsBusy;
 const source=(custom,label)=>btn('use:'+(custom?'1':'0'),esc(label)+(cfg.custom===custom?icon('check',19):''),'topicRow '+(cfg.custom===custom?'chosen':''),busy?'disabled':'');
 main.innerHTML=`<div class="pad"><h1>${t('settings')}</h1>
 <h3>${t('source')}</h3><section class="box">
 ${source(false,t('starter'))}
 ${cfg.saved?source(true,t(cfg.type))+'<p class="hint">'+t('connected')+' · '+esc(new Date(cfg.updated).toLocaleString(lang))+'</p>':''}
 ${cfg.locked||cfg.damaged?'<p class="error">'+t('LOCKED')+'</p>':''}
 ${syncError?'<p class="error">'+esc(t(syncError))+'</p>':''}
 <div class="inline">${btn('connect',t(cfg.saved?'change':'add'),'primary',busy?'disabled':'')}
 ${cfg.saved?btn('refresh',icon('refresh',18)+t('sync'),'soft',busy?'disabled':''):''}</div>
 ${syncBusy?'<p role="status">'+t('working')+'</p>':''}
 ${cfg.saved?toggle('auto','auto'):''}
 ${cfg.saved||cfg.damaged?btn('forget',t('remove'),'warning',busy?'disabled':''):''}</section>
 <h3>${t('analytics')}</h3>${accountPanel(true)}${legacyPanel()}
 <h3>${t('lang')}</h3><div class="seg">${['cs','en'].map(l=>btn('lang:'+l,l==='cs'?'Čeština':'English',lang===l?'chosen':'')).join('')}</div>
 <small class="version">Install Knowledge the APP · Android 0.3.0</small></div>`;
}
function form(type,only=false){
 connectType=type;analyticsOnly=only;
 const config=cfg.config&&cfg.config.type===type?cfg.config:{};
 const field=(k,placeholder='',name=k,required=false)=>`<label class="field">${t(name)}<input name="${k}" type="${k==='secret'?'password':'text'}" spellcheck="false" autocorrect="off" autocapitalize="off" autocomplete="off" maxlength="${k==='secret'?4096:1024}" value="${esc(k==='secret'?'':config[k]||'')}" placeholder="${esc(placeholder)}" ${required?'required':''}></label>`;
 let fields='';
 if(type==='github')fields=field('repo','user/library','repo',true)+field('ref','main')+field('path',t('root'))+field('secret','','pat');
 if(type==='smb')fields=field('host','nas.local','host',true)+field('share','Books','share',true)+field('path',t('root'))+field('user','','user',true)+field('domain')+field('secret','','password',true);
 if(type==='ha')fields=field('host','https://homeassistant.local:8765','base',true)+field('pin')+field('secret','','token',true);
 const tabs=only?'':'<div class="chips">'+['github','smb','ha'].map(k=>btn('type:'+k,t(k),'chip '+(k===type?'chosen':''))).join('')+'</div>';
 const explain=type==='ha'?t(only?'pairOnly':'pairBoth')+' '+t('pairNotice'):(cfg.paired?t('keepPair'):'');
 show('connect',t(only?'pair':'add'),`${tabs}
 ${explain?'<p class="disclosure">'+explain+'</p>':''}
 <p class="hint">${t('h'+type)}</p><form id="config" autocomplete="off">${fields}${cfg.saved&&!only?'<p class="hint">'+t('replace')+'</p>':''}<p id="failure" role="alert"></p>
 ${btn('saveFeed',t('checkSave'),'primary')}</form>`);
}
function sync(raw='',automatic=false,only=false){
 if(syncBusy||statsBusy)return;
 syncBusy=true;autoSync=automatic;pairingRequest=only;syncError='';
 if(!only)lastSync=Date.now();
 if(modal==='connect'){
   $('#failure').textContent=t('working');
   layer.querySelectorAll('button:not(.round),input').forEach(el=>el.disabled=true);
 }else if(page==='settings')settings();
 api.sync(raw);
}
function synced(error){
 syncBusy=false;
 const only=pairingRequest;pairingRequest=false;
 if(error){
  if(resetDeniedFeed(error))return;
  if(!only)syncError=error;
  if(modal==='connect'){
   $('#failure').textContent=t(error);
   layer.querySelectorAll('button,input').forEach(el=>el.disabled=false);
  }else if(page==='settings'||page==='stats'){refreshPanel();if(only)notice(error)}
  else if(!autoSync)notice(error);
  return;
 }
 statsError='';
 if(only){
   tick(true);previousVisit=null;hide(false);refreshPanel();start();
   notice('pairedOK');if(page==='stats')sendStats();return;
 }
 if(autoSync){
   cfg=JSON.parse(api.status());pendingFeed=true;
   if(serverFeed()){
     const previous=current()&&current().id;
     const allowed=JSON.parse(api.feed()).articles;
     const ids=new Set(allowed.map(a=>a.id));
     if(data.some(a=>!ids.has(a.id))){
       finishTouch('cancel');tick(true);hide(false);applyRefresh();
       if(page==='home'){render();return}
     }else if(!modal&&page==='home'&&previous){
       applyRefresh();renderCard();
     }
   }
   if(!modal && page!=='home'){
     applyRefresh();
     if(page==='library')list();
     if(page==='settings')settings();
     if(page==='stats'){stats();sendStats()}
   }
   notice('updated');return;
 }
 pendingFeed=false;tick(true);hide(false);api.select(true);readState();
 page='home';render();log('sync',cfg.type);notice('connectedOK');
}
function maybeRefresh(){
 if(page==='home' && cfg.auto && cfg.custom && !cfg.locked && !modal && Date.now()-Math.max(cfg.updated||0,lastSync)>21600000)sync('',true);
}
function confirmChoice(type){
 confirmAction=type;
 show('confirm',t('confirm'),`<p>${t(type+'Confirm')}</p><div class="inline">${btn('close',t('cancel'),'soft')+btn('confirm',t('confirm'),'primary')}</div>`);
}
function handle(action){
 const [k,v]=action.split(':');
 if(!['next','prev','close'].includes(k))interact();
 switch(k){
 case 'next':advance(1,'button');break;
 case 'prev':advance(-1,'button');break;
 case 'again':if(!deck.length){mode='allCards';topic='';query='';deck=data.slice()}pos=0;render();break;
 case 'topics':topics();break;
 case 'topic':topic=['',...new Set(data.map(a=>a.topic))][Number(v)];
   mode='allCards';query='';log('filter',topic?'topic/'+topic:'all',{},null);
   if(page==='library'){hide(false);library()}else openSelection(0);break;
 case 'filter':mode=v;topic='';query='';log('filter',v,{},null);
   if(page==='library'){hide(false);library()}else openSelection(0);break;
 case 'reset':topic='';mode='allCards';query='';library();break;
 case 'more':list(Number(v));break; case 'open':openSelection(Number(v));break;
 case 'page':go(v);break;
 case 'react':react(v);break;
 case 'detail':detail();break;
 case 'link':log('source',v);api.open(current().sources[Number(v)].url);break;
 case 'answer':reveal();break;
 case 'grade':grade(v==='yes');break;
 case 'close':hide();break;
 case 'history':historyCard(data[Number(v)]);break;
 case 'help':show('help',t('help'),`<p>${t('how')}</p>`+['heart',...votes].map((r,i)=>`<div class="legend ${i===0?'love':i<3?'known':'novel'} ${r.endsWith('n')?'reverse':''}">${icon(i===0?'heart':'thumb',24)}<span>${t(r)}</span></div>`).join(''));break;
 case 'lang':lang=v;api.pref('lang',v);cfg.lang=v;render();break;
 case 'toggle':{
   const scroll=main.scrollTop;if(v==='metrics'&&!cfg.paired)break;
   api.pref(v,cfg[v]?'0':'1');previousVisit=null;refreshPanel();main.scrollTop=scroll;break;
 }
 case 'connect':if(!syncBusy&&!statsBusy)form(cfg.type||'github');break;
 case 'pair':if(!syncBusy&&!statsBusy)form('ha',true);break;
 case 'transfer':sendStats();break;
 case 'type':if(!syncBusy)form(v);break;
 case 'saveFeed':{
   const formEl=$('#config');if(!formEl.reportValidity())break;
   const obj={type:connectType};new FormData(formEl).forEach((value,name)=>obj[name]=name==='secret'?value:value.trim());
   if(analyticsOnly)obj.analyticsOnly=true;
   sync(JSON.stringify(obj),false,analyticsOnly);break;
 }
 case 'refresh':sync();break;
 case 'use':if(!syncBusy){api.select(v==='1');readState();go('home');maybeRefresh()}break;
 case 'forget':case 'erase':case 'unpair':case 'migrate':case 'clearLegacy':confirmChoice(k);break;
 case 'confirm':hide(false);
   if(confirmAction==='forget'){api.forget();readState();syncError=''}
   if(confirmAction==='unpair'){api.unpair();readState();report=null;statsError='';syncError=''}
   if(confirmAction==='clearLegacy')api.clearLegacy();
   if(confirmAction==='erase'){sendStats('eraseEvents');break}
   if(confirmAction==='migrate'){sendStats('migrate');break}
   refreshPanel();break;
 case 'export':api.exportEvents();break;
 }
}
document.addEventListener('submit',e=>e.preventDefault());
document.addEventListener('click',e=>{
 if(e.target===layer){hide();return}
 const b=e.target.closest('button[data-act]');if(!b||b.disabled)return;
 if(modal && !layer.contains(b))return;
 handle(b.dataset.act);
});
document.addEventListener('keydown',e=>{
 if(e.key==='Escape'){goBack();return}
 if(modal||page!=='home'||e.target.tagName==='INPUT')return;
 if(e.key==='ArrowRight')advance(1,'keyboard');
 if(e.key==='ArrowLeft')advance(-1,'keyboard');
});
window.addEventListener('resize',()=>{const el=$('#card');if(el)el.classList.toggle('long',el.scrollHeight>el.clientHeight+2)});
readState();render();if(api.ready)api.ready();log('open');maybeRefresh();
