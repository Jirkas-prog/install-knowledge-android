// Run node tests/preferences.cjs with Playwright available on NODE_PATH.
const {chromium}=require('playwright');
const assert=require('node:assert/strict');
const path=require('node:path');
const origin='https://appassets.androidplatform.net';

function mock(){
 const cfg={lang:'cs',auto:false,metrics:false,foreground:true,paired:false,custom:false};
 const flags=JSON.parse(sessionStorage.getItem('prefs')||'{}');
 const templates=['a','b','c','d','e','f','x','y'].map((id,i)=>({
   id,folder:i<6?'fun':'school',topic:i<6?'Příroda':'Jazyky',type:i<6?'article':'study',
   title:i<6?'Titulek '+id:'SECRET TITLE',summary:i<6?'Text '+id:'SECRET SUMMARY',
   body:'SECRET BODY',question:'Otázka '+id+'?',answer:'SECRET ANSWER '+id,sources:[]
 }));
 window.qa={cfg,templates,feed:{version:1,articles:templates},saved:JSON.parse(sessionStorage.getItem('marks')||'{}'),
   writes:[],events:[],refresh:0};
 window.Reader={
   status:()=>JSON.stringify({...cfg,...flags}),feed:()=>JSON.stringify(qa.feed),marks:()=>JSON.stringify(qa.saved),
   pref(k,v){flags[k]=v;sessionStorage.setItem('prefs',JSON.stringify(flags))},
   mark(id,s){qa.saved[id]=JSON.parse(s);sessionStorage.setItem('marks',JSON.stringify(qa.saved))},
   saveFolderNames(raw){cfg.folderNames=JSON.parse(raw);return true},
   savePlan(s){
     const settings=JSON.parse(s);qa.writes.push(settings);
     if(!qa.error){
       if(cfg.type==='ha')qa.feed.personalization={...qa.feed.personalization,settings,order:qa.next||[]};
       else this.pref('localPlan',settings);
     }
     setTimeout(()=>onPlanSaved(qa.error||''),20);
   },
   sync(){qa.refresh++;qa.feed.personalization.nextAt=Date.now()+86400000;setTimeout(()=>synced(''),20)},
   log:s=>qa.events.push(JSON.parse(s)),summary:()=>'{}'
 };
}
async function run(browser){
 const page=await browser.newPage({viewport:{width:320,height:660},hasTouch:true,isMobile:true});
 const errors=[];
 page.on('pageerror',e=>errors.push(String(e)));
 page.setDefaultTimeout(12000);
 await page.route('**/*',route=>{
   const url=new URL(route.request().url());
   if(url.origin!==origin||!/^\/[\w.-]+$/.test(url.pathname))return route.abort();
   return route.fulfill({path:path.resolve(__dirname,'../android/ui',url.pathname.slice(1))});
 });
 await page.addInitScript(mock);
 await page.goto(origin+'/index.html');
 const click=key=>page.locator('[data-act="'+key+'"]').first().click();
 const saved=async()=>{await click('savePlan');await page.locator('#sheet.plan').waitFor({state:'detached'})};
 const mix=()=>page.evaluate(()=>personalCards().map(a=>a.id));
 const chosen=()=>page.evaluate(()=>deck.map(a=>a.id));
 const checkNoLeak=async()=>assert.doesNotMatch(await page.locator('body').innerText(),/SECRET/);
 const fits=async()=>assert.ok(await page.evaluate(()=>[document.documentElement,...document.querySelectorAll('#head,#sheetBody,.planLine,.planFoot,#main,.folderRow,.folderHead,.folderRoles,#folderManager,.libraryTitle')].every(e=>e.scrollWidth<=e.clientWidth+2)));
 await page.locator('.shelfCard').first().waitFor();
 assert.deepEqual(await mix(),['a','b','c','d','e','f']);
 assert.deepEqual(await page.evaluate(()=>qa.saved),{});
 await click('page:settings');await click('editPlan');await fits();
 assert.equal(await page.locator('#planInterval').isDisabled(),true);
 await click('planToggle:learning');await page.selectOption('#planInterval','2');await page.selectOption('#planLimit','1');
 await page.fill('#planTime','06:45');await saved();
 assert.deepEqual(await page.evaluate(()=>qa.writes[0]),{
   learning:true,interval:2,limit:1,keepFavorites:true,time:'06:45',roles:{'f:fun':'fun','f:school':'study'}
 });
 assert.deepEqual((await mix()).map(id=>/[xy]/.test(id)?'S':'F'),['F','F','S','F','F','S','F','F']);
 // A short final interval must not unleash a tail of unused lessons.
 assert.deepEqual(await page.evaluate(()=>mixLocal([data[0],data[1],data[2],data[6],data[7]]).map(a=>a.id)),['a','b','x','c']);
 assert.deepEqual(await page.evaluate(()=>mixLocal([data[0],data[6],data[7]]).map(a=>a.id)),['a']);
 await page.reload();await page.locator('.shelfCard').first().waitFor();
 await checkNoLeak();
 assert.equal(await page.evaluate(()=>plan.settings.time),'06:45');
 await click('page:feed');
 const original=await page.evaluate(()=>current().id);
 assert.equal(await page.locator('.pager .position,.pager .progress,[role=progressbar]').count(),0);
 await page.evaluate(()=>{render();lifecycle(false);lifecycle(true);render()});
 assert.equal(await page.evaluate(id=>qa.saved[id].visits,original),1);
 assert.ok(!(await mix()).includes(original));
 await click('react:heart');assert.ok((await mix()).includes(original));
 await click('page:settings');await click('editPlan');await click('planToggle:keepFavorites');
 await page.selectOption('select[data-folder="0"]','off');await saved();
 assert.deepEqual((await mix()).sort(),['x','y']);
 await click('page:home');await checkNoLeak();
 await click('page:feed');await checkNoLeak();
 const study=await page.evaluate(()=>current().id);
 assert.equal(await page.locator('#cardTitle').textContent(),'Otázka '+study+'?');
 await click('format');await checkNoLeak();await click('close');
 await click('turnStudy');assert.equal(await page.locator('.solution').textContent(),'SECRET ANSWER '+study);
 await click('grade:yes');await click('afterGrade');await page.waitForFunction(()=>pos===1&&!motion);
 await click('page:home');await click('page:feed');await page.locator('.planEmpty').waitFor();
 await click('fullLibrary');assert.equal(await page.locator('.entry').count(),8);await checkNoLeak();
 await click('filter:saved');assert.equal(await page.locator('.entry').count(),1);
 await click('filter:allCards');await page.fill('#q','Otázka '+study);assert.equal(await page.locator('.entry').count(),1);
 await click('open:0');assert.equal(await page.evaluate(id=>qa.saved[id].visits,study),2);
 await click('page:feed');await page.locator('.planEmpty').waitFor();
 await click('editPlan');await page.selectOption('#planLimit','3');await saved();
 assert.ok(await page.locator('#card').isVisible());
 assert.deepEqual(await page.evaluate(()=>qa.events),[]);
 await click('page:settings');
 // Server-provided order is authoritative. A failed save keeps the old feed and draft.
 await page.evaluate(()=>{
   Object.assign(qa.cfg,{custom:true,paired:true,metrics:true,type:'ha',account:'Demo',saved:true,
     lang:'en',auto:true,updated:Date.now(),foreground:true});
   qa.saved={};qa.feed.personalization={
      settings:{learning:true,interval:3,limit:1,keepFavorites:true,time:'07:00',roles:{fun:'fun',school:'study'}},
      folders:[{id:'fun',name:'Novinky <img src=x>',kind:'fun',parent:''},{id:'school',name:'Jazyky',kind:'study',parent:''}],
      counts:{x:1},favorites:['x'],order:['x','d','f'],nextAt:Date.now()+10000,updatedAt:Date.now(),timezone:'Europe/Prague'};
   page='browse';readState();render();
 });
 await click('page:feed');assert.deepEqual(await chosen(),['x','d','f']);await checkNoLeak();
 assert.equal(await page.evaluate(()=>qa.saved.x.visits),2);
 assert.equal(await page.evaluate(()=>qa.saved.x.heart),undefined);
 const heart=page.locator('#rail [data-act="react:heart"]');
 assert.equal(await heart.getAttribute('aria-pressed'),'true');
 assert.deepEqual(await page.evaluate(()=>selection({mode:'saved',topic:'',query:''}).map(a=>a.id)),['x']);
 await heart.click();assert.deepEqual(await mix(),['d','f']);
 await page.evaluate(()=>loadCollection());assert.deepEqual(await mix(),['d','f']);
 await heart.click();assert.deepEqual(await mix(),['x','d','f']);
 assert.equal(await page.evaluate(()=>qa.saved.x.visits),2);
 await click('page:settings');await click('editPlan');await fits();
 assert.equal(await page.locator('.planLine img').count(),0);
 await page.selectOption('#planLimit','5');await page.evaluate(()=>qa.error='NETWORK');await click('savePlan');
 await page.locator('#planError').filter({hasText:'Could not confirm'}).waitFor();
 assert.equal(await page.inputValue('#planLimit'),'5');assert.deepEqual(await mix(),['x','d','f']);
 await page.evaluate(()=>{qa.error='';qa.next=['e','b']});await saved();
 await click('page:feed');assert.deepEqual(await chosen(),['e','b']);
 await page.evaluate(()=>{
   lifecycle(false);plan.nextAt=qa.feed.personalization.nextAt=Date.now()-1;qa.feed.personalization.order=['b'];lifecycle(true);
 });
 await page.waitForFunction(()=>qa.refresh===1&&!syncBusy);
 assert.deepEqual(await chosen(),['b']);
 // A new folder panel opens in one tap, including on legacy servers.
 await click('page:library');
 await page.evaluate(()=>{
   qa.cfg.auto=false;
   const topics=['rf','svet','starter','starter-rf','starter-world','ik_1234567890abcdefabcdefab','mozna_zitra','jazykova-skola'];
   qa.feed.articles=qa.templates.map((a,i)=>({...a,folder:topics[i]}));
   delete qa.feed.personalization;readState();render();
 });
 await click('folderPlan');await fits();
 assert.deepEqual(await page.locator('.folderOpen bdi').allTextContents(),[
   'Advanced RF engineering','The world and everyday life','Sample library','Radio engineering',
   'World curiosities','Untitled folder 6','Mozna zitra','Jazykova skola']);
 assert.equal(await page.locator('#folderRows .folderRoles').count(),0);
 await click('close');
 assert.doesNotMatch(await page.locator('#list').innerText(),/ik_123/);
 await page.fill('#q','advanced rf engineering');assert.equal(await page.locator('.entry').count(),1);
 await click('open:0');await click('detail');assert.match(await page.locator('.labels').textContent(),/Advanced RF engineering/);
 await click('close');await click('page:settings');await click('lang:cs');
 await page.evaluate(()=>{
  const folders=qa.feed.articles.map(({folder:id},i)=>({id,name:id,alias:'',parent:'',kind:'fun'}));
  folders[1].alias='Výpravy <i>ven</i>';
  folders[4].parent=folders[2].id;
  folders[5].name='Příprava ke zkoušce';folders[5].parent=folders[4].id;
  qa.feed.personalization={folders,counts:{},order:['a','b'],settings:{learning:false,limit:0,interval:3,time:'03:00',keepFavorites:true,
    roles:Object.fromEntries(folders.map((f,i)=>[f.id,i>1?'off':'fun']))}};
  qa.next=['a','b'];page='browse';readState();render();
 });
 await click('folderPlan');await fits();
 assert.equal(await page.locator('.folderOpen i').count(),0);
 assert.ok((await page.locator('.folderOpen').allInnerTexts()).some(t=>t.includes('Ukázková knihovna / Zajímavosti ze světa')&&t.includes('Příprava ke zkoušce')));
 assert.equal(await page.locator('.folderOpen bdi').first().textContent(),'Pokročilá RF technika');
 await page.fill('#folderSearch','UKAZKOVA');assert.equal(await page.locator('.folderRow').count(),3);
 await page.locator('#folderGroup summary').click();await click('folderRole:all.study');
 assert.equal(await page.locator('.folderRow .study[aria-pressed=true]').count(),3);
 await page.fill('#folderSearch','');
 assert.equal(await page.locator('.folderRow .study[aria-pressed=true]').count(),3);
 await click('undoFolders');assert.equal(await page.locator('.folderRow .study[aria-pressed=true]').count(),0);
 await click('close');await click('page:feed');
 const began=await page.evaluate(()=>[current().id,qa.events.filter(e=>e.kind==='visit').length]);
 await click('folderPlan');await click('renameFolder:0');await page.fill('#folderNameInput','Moje <b>měření</b>');
 await click('acceptRename');await click('saveFolders');
 assert.deepEqual(await page.evaluate(()=>[current().id,qa.events.filter(e=>e.kind==='visit').length]),began);
 await click('folderPlan');assert.equal(await page.locator('.folderOpen bdi').first().textContent(),'Moje <b>měření</b>');
 assert.equal(await page.locator('.folderOpen bdi b').count(),0);
 await click('renameFolder:0');await click('resetFolder');await click('saveFolders');
 assert.deepEqual(await page.evaluate(()=>qa.cfg.folderNames),{});
 await click('folderPlan');await click('folderRole:1.study');await click('folderLearning');
 await page.evaluate(()=>qa.error='NETWORK');await click('saveFolders');
 await page.locator('#planError').filter({hasText:'Uložení'}).waitFor();
 assert.equal(await page.locator('[data-act="folderRole:1.study"]').getAttribute('aria-pressed'),'true');
 await page.evaluate(()=>{qa.error='';qa.next=['a']});await click('saveFolders');
 await page.locator('#sheet').waitFor({state:'detached'});
 assert.equal(await page.evaluate(()=>qa.writes.at(-1).roles.svet),'study');
 assert.deepEqual(await chosen(),['a']);
 await click('folderPlan');await click('readFolder:2');
 assert.equal(await page.evaluate(()=>current().id),'c'); // explicitly skipped
 await click('backShelf');assert.equal(await page.evaluate(()=>current().id),'a');
 await click('page:library');await page.fill('#q','vypravy');
 await click('folderPlan');await click('readFolder:2');await page.evaluate(()=>goBack());
 assert.equal(await page.inputValue('#q'),'vypravy');assert.equal(await page.locator('.entry').count(),1);
 await page.evaluate(()=>{qa.cfg.invisible=true;readState();render()});
 await click('folderPlan');
 assert.equal(await page.locator('#folderRows .folderRoles,.folderPen,[data-act="saveFolders"]').count(),0);
 await click('readFolder:2');assert.equal(await page.evaluate(()=>current().id),'c');
 await click('backShelf');

 await page.evaluate(()=>{
   qa.cfg.invisible=true;qa.feed.articles=[];qa.feed.personalization.order=[];page='browse';readState();render();
   qa.saved={};
 });
 await page.locator('.planEmpty').waitFor();await click('page:settings');await click('editPlan');await fits();
 assert.equal(await page.locator('#planTime').isDisabled(),true);
 assert.equal(await page.locator('[data-act="savePlan"]').count(),0);
 await click('close');await click('page:library');
 assert.equal(await page.locator('.entry').count(),0);
 assert.deepEqual(errors,[]);
 console.log('Offline/HA settings, limits, hearts, study reveal, empty lists, checks on resume and read-only previews passed.');
}
(async()=>{
 const browser=await chromium.launch({executablePath:process.env.QA_CHROME||undefined});
 try{await run(browser)}finally{await browser.close()}
})().catch(err=>{console.error(err);process.exitCode=1});
