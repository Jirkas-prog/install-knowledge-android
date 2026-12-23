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
 page.setDefaultTimeout(5000);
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
 const fits=async()=>assert.ok(await page.evaluate(()=>[document.documentElement,...document.querySelectorAll('#sheetBody,.planLine,.planFoot,#main')].every(e=>e.scrollWidth<=e.clientWidth+2)));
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
 await page.evaluate(()=>{
   qa.cfg.invisible=true;qa.feed.articles=[];qa.feed.personalization.order=[];page='browse';readState();render();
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
