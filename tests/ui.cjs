// Run from the repository root with Playwright available on NODE_PATH.
const {chromium}=require('playwright'), fs=require('node:fs'),path=require('node:path');
const assert=require('node:assert/strict');
const feed=JSON.parse(fs.readFileSync('content/feed.json','utf8'));
async function main(){
 const launch={headless:true};if(process.env.QA_CHROME)launch.executablePath=process.env.QA_CHROME;
 const browser=await chromium.launch(launch);
 try{
 const errors=[];
 for(const [width,height] of [[360,740],[412,844],[320,620],[760,400],[800,1100]]){
   const page=await browser.newPage({viewport:{width,height},hasTouch:true,isMobile:true});
   page.on('pageerror',e=>errors.push(String(e)));
   await page.route('https://appassets.androidplatform.net/**',route=>{
     const file=path.basename(new URL(route.request().url()).pathname);
     return route.fulfill({path:'android/ui/'+file});
   });
   await page.addInitScript(feed=>{
     const cfg=window.mock={lang:'cs',auto:true,custom:false,metrics:false,foreground:true,paired:false,
       pending:0,account:'',analyticsHost:'',legacy:4,lastSent:0,analyticsError:''};
     window.events=[];window.saved={};window.pulls=0;window.summaryData={};window.requests=[];
     const learning={level:3,skill:'calculate',concepts:['Vychylování svazku','<svg onload=alert(1)>'],
       prerequisites:['Goniometrické funkce'],aliases:['TTD-QA','x'.repeat(48)]};
     const recommendation={reason:'interest',label:'<img src=x onerror=alert(1)>'};
     Object.assign(feed.articles[0],{learning,recommendation});
     delete feed.articles[1].learning;delete feed.articles[1].recommendation;
     const server={version:1,account:'student',articles:[{...feed.articles[0],folder:'mikrovlny',tags:['Fázování','<test>']},feed.articles[3]]};
     const done=(code='')=>setTimeout(()=>onStats(code),25);
     window.Reader={
       feed:()=>JSON.stringify(cfg.custom&&cfg.type==='ha'?server:feed),status:()=>JSON.stringify(cfg),
       pref:(k,v)=>cfg[k]=/metrics|auto/.test(k)?v==='1':v,
       log:s=>{events.push(JSON.parse(s));cfg.pending++},marks:()=>JSON.stringify(saved),mark:(id,s)=>saved[id]=JSON.parse(s),
       summary:()=>JSON.stringify(summaryData),sync:raw=>{
         const req=raw?JSON.parse(raw):{};requests.push(req);
         setTimeout(()=>{
           if(!raw&&cfg.type==='ha'){
             Object.assign(cfg,{saved:false,custom:false,type:''});synced('AUTH');return;
           }
           if(req.type==='github'&&req.repo==='user/read'){
             Object.assign(cfg,{type:'github',saved:true,updated:Date.now()});synced('');return;
           }
           if(req.type!=='ha'||req.secret==='denied'){synced('AUTH');return}
           if(req.secret==='other'){synced('ACCOUNT');return}
           if(!cfg.paired)Object.assign(cfg,{metrics:true,paired:true,account:'student',analyticsHost:'test.example.org'});
           if(!req.analyticsOnly)Object.assign(cfg,{type:'ha',saved:true,updated:Date.now()});
           synced('');
         },25);
       },
       pullStats:()=>{
         pulls++;
         if(cfg.analyticsError){done(cfg.analyticsError);return}
         cfg.pending=0;cfg.lastSent=Date.now();summaryData={rows:{},sessions:2,days:1,menus:[]};done();
       },
       migrate:()=>{window.migrated=cfg.legacy;cfg.legacy=0;done()},
       clearLegacy:()=>cfg.legacy=0,
       unpair:()=>{if(cfg.type==='ha')Reader.forget();Object.assign(cfg,{paired:false,metrics:false,pending:0,account:'',analyticsHost:''})},
       forget:()=>Object.assign(cfg,{saved:false,custom:false,type:''}),
       select:v=>cfg.custom=v,eraseEvents:()=>{window.erased=true;setTimeout(()=>{notice('cleared');onStats('')},40)},
       exportEvents:()=>window.exported=true,open:url=>window.opened=url
     };
   },feed);
   await page.goto('https://appassets.androidplatform.net/index.html');
   page.setDefaultTimeout(3800);
   const button=k=>page.locator('[data-act="'+k+'"]');
   const click=k=>button(k).click();
   await page.locator('#card h1').waitFor();
   assert.equal(await page.locator('#card h1').innerText(),feed.articles[0].title);
   const overflows=()=>page.evaluate(()=>Array.from(document.querySelectorAll('#head, #main, #card, #rail, #sheetBody, .story, nav, .entry, .pad, .learning, .learning summary, .learning dd, .reason')).filter(x=>x.scrollWidth>x.clientWidth+2).map(x=>x.id||x.className));
   assert.deepEqual(await overflows(),[]);
   for(const v of ['heart','kp','kn','np','nn']){
     await click('react:'+v);assert.equal(await button('react:'+v).getAttribute('aria-pressed'),'true');
   }
   assert.equal(await page.locator('.pair .selected').count(),1);
   await click('react:nn');assert.equal(await page.locator('.pair .selected').count(),0);
   await click('detail');
   assert.equal(await page.locator('.reason').count(),0,'Untrusted local feeds cannot present server recommendations');
   assert.equal(await page.locator('.learning[open]').count(),0);
   assert.match(await page.locator('.learning summary').innerText(),/Úroveň 3/);
   assert.match(await page.locator('.learning summary').innerText(),/Výpočet/);
   await page.locator('.learning summary').click();
   assert.equal(await page.locator('.learning[open] dd').count(),3);
   assert.match(await page.locator('.learning dl').innerText(),/Goniometrické funkce/);
   assert.match(await page.locator('.learning dl').innerText(),/<svg onload/);
   assert.equal(await page.locator('.learning dl svg').count(),0);
   assert.deepEqual(await overflows(),[]);
   await page.locator('.learning summary').click();
   await click('answer');await click('grade:yes');
   assert.equal(await page.evaluate(()=>Object.values(saved)[0].level),1);
   await click('link:0');assert.ok(await page.evaluate(()=>opened.startsWith('https://')));
   await click('close');
   await click('next');await click('detail');
   assert.equal(await page.locator('.learning, .reason').count(),0,'Legacy articles work with no metadata');
   assert.equal(await page.locator('.question').count(),1);
   await click('close');await click('prev');
   await click('topics');await click('topic:1');
   assert.equal(await page.evaluate(()=>deck.length),8);
   await click('page:library');await click('filter:saved');assert.equal(await page.locator('.entry').count(),1);
   await click('filter:personal');
   assert.equal(await page.locator('.entry').count(),feed.articles.length);
   await click('page:home');assert.equal(await page.evaluate(()=>topic),'RF');
   await click('page:library');
   await click('filter:allCards');
   for(const term of ['vychylovani svazku','goniometricke funkce','ttd-qa']){
     await page.locator('#q').fill(term);
     assert.equal(await page.locator('.entry b').first().textContent(),feed.articles[0].title);
   }
   await page.locator('#q').fill('paprsek');
   assert.ok(await page.locator('.entry').count()>=1);
   await click('open:0');await click('page:settings');await click('lang:en');
   assert.equal(await page.locator('h1').innerText(),'Settings');
   assert.match(await page.locator('.version').textContent(),/0\.3\.0/);
   await click('connect');
   for(const type of ['smb','ha','github']){
     await click('type:'+type);assert.deepEqual(await overflows(),[]);
   }
   await page.locator('input[name=repo]').fill('user/library');await click('saveFeed');
   await page.waitForFunction(()=>document.querySelector('#failure').textContent.includes('denied'));
   await click('close');
   assert.equal(await page.evaluate(()=>events.length),0);
   assert.equal(await button('toggle:metrics').count(),0);
   await click('page:stats');
   assert.equal(await page.evaluate(()=>pulls),0);
   assert.equal(await button('pair').count(),1);
   const haFields=async secret=>{
     await page.locator('input[name=host]').fill('https://test.example.org');
     await page.locator('input[name=secret]').fill(secret);
     await click('saveFeed');
   };
   await click('page:settings');await click('connect');
   await page.locator('input[name=repo]').fill('user/read');await click('saveFeed');
   await page.locator('#card h1').waitFor();
   await click('page:settings');await click('pair');
   assert.equal(await page.locator('[data-act^="type:"]').count(),0);
   assert.match(await page.locator('.disclosure').textContent(),/stay the same/);
   await haFields('allowed');
   await page.locator('.identity').waitFor();
   assert.deepEqual(await page.evaluate(()=>[requests.at(-1).analyticsOnly,mock.custom,mock.type,mock.account]),[true,true,'github','student']);
   assert.deepEqual(await overflows(),[]);
   await click('toggle:metrics');
   const n=await page.evaluate(()=>events.length);
   await click('page:home');await click('next');await click('page:stats');
   assert.equal(await page.evaluate(()=>events.length),n);
   await page.waitForFunction(()=>!statsBusy);
   assert.equal(await page.evaluate(()=>pulls),1);
   assert.equal(await page.locator('.tiles').count(),1);
   assert.doesNotMatch(await page.locator('#main').innerText(),/NaN|undefined/);
   await click('transfer');await page.waitForFunction(()=>!statsBusy);
   assert.equal(await page.evaluate(()=>pulls),2);
   await click('page:settings');await click('toggle:metrics');
   if(width===412){
     await click('migrate');await page.locator('#sheet .inline [data-act="close"]').click();
     assert.equal(await page.evaluate(()=>mock.legacy),4);
     await click('migrate');await click('confirm');await page.waitForFunction(()=>!statsBusy);
     assert.equal(await page.evaluate(()=>migrated),4);
     await click('export');assert.equal(await page.evaluate(()=>exported),true);
     await click('erase');await click('confirm');await page.waitForFunction(()=>!statsBusy);
     assert.equal(await page.evaluate(()=>erased),true);
     await page.evaluate(()=>mock.analyticsError='NETWORK');await click('transfer');
     await page.waitForFunction(()=>!statsBusy);
     assert.match(await page.locator('.analytics .error').innerText(),/unreachable/);
     await page.evaluate(()=>mock.analyticsError='');
     await click('connect');await click('type:ha');
     assert.match(await page.locator('.disclosure').textContent(),/both articles and analytics/);
     await haFields('other');
     await page.waitForFunction(()=>document.querySelector('#failure').textContent.includes('disconnect'));
     await haFields('allowed');await page.locator('#card h1').waitFor();
     await click('page:library');await click('filter:personal');
     assert.deepEqual(await page.evaluate(()=>selection().map(a=>a.id)),[feed.articles[0].id,feed.articles[3].id]);
     for(const term of ['fazovani','mikrovlny']){
       await page.locator('#q').fill(term);assert.equal(await page.locator('.entry').count(),1);
     }
     await click('open:0');await click('detail');
     assert.match(await page.locator('.labels').textContent(),/<test>/);
     assert.match(await page.locator('.learning summary').innerText(),/Level 3/);
     assert.match(await page.locator('.learning summary').innerText(),/Calculation/);
     assert.match(await page.locator('.reason').innerText(),/similar to cards/);
     assert.match(await page.locator('.reason bdi').textContent(),/<img src=/);
     assert.equal(await page.locator('.reason img, .labels test').count(),0);
     await click('close');await click('page:settings');await click('connect');
     await haFields('denied');
     await page.waitForFunction(()=>document.querySelector('#failure').textContent.includes('denied'));
     assert.equal(await page.evaluate(()=>serverFeed()),true);
     await click('close');await click('page:home');await click('detail');
     await page.evaluate(()=>sync('',true));await page.waitForFunction(()=>!syncBusy);
     assert.deepEqual(await page.evaluate(()=>[modal,cfg.custom,data.length]),['',false,feed.articles.length]);
     await click('page:settings');await click('unpair');await click('confirm');
     assert.equal(await page.evaluate(()=>mock.paired),false);
     await click('pair');await haFields('allowed');await page.locator('.identity').waitFor();
     assert.equal(await page.evaluate(()=>mock.custom),false);
   }else{
     await click('clearLegacy');await click('confirm');assert.equal(await page.evaluate(()=>mock.legacy),0);
     await click('forget');await click('confirm');assert.equal(await page.evaluate(()=>mock.paired),true);
   }
   await click('lang:cs');
   await click('page:home');await click('topics');await click('topic:0');
   await page.evaluate(()=>{lifecycle(false);lifecycle(true);});
   await click('help');await click('close');
   assert.deepEqual(await overflows(),[]);
   assert.equal(await page.evaluate(()=>Object.values(strings).every(x=>x.length===2&&x.every(Boolean))),true);
   for(let i=0;i<feed.articles.length;i++){
     await page.evaluate(i=>{pos=i; renderCard()},i);
     assert.deepEqual(await overflows(),[],width+'px card '+i);
   }
   if(width===412){
     await page.evaluate(()=>{pos=0; renderCard()});
     const box=await page.locator('.hero').boundingBox();
     await page.mouse.move(box.x+220,box.y+55);await page.mouse.down();await page.waitForTimeout(480);
     await page.mouse.move(box.x+90,box.y+55);await page.mouse.up();
     assert.equal(await page.evaluate(()=>pos),1);
     assert.ok(await page.evaluate(()=>events.some(e=>e.kind==='hold'&&e.tag==='next'&&e.held>=350)));
   }
   // Render every metadata variant at each screen size. No requests leave the local mock.
   for(const locale of ['cs','en']){
     const insights=await page.evaluate(locale=>{
       lang=locale;cfg.custom=true;cfg.type='ha';
       const a=current(),out=[];
       for(const [i,reason] of ['mix','discover','interest','advance','practice','review'].entries()){
         a.learning={level:i%3+1,skill:['interpret','calculate','diagnose','compare','explain','design'][i],
           concepts:['a'.repeat(48)],prerequisites:[],aliases:['A<&B']};
         a.recommendation={reason,label:i%2?'w'.repeat(64):''};detail();
         const sheet=document.querySelector('#sheetBody');
         sheet.querySelector('summary').click();
         const text=sheet.querySelector('.reason').innerText;
         out.push([text, sheet.querySelector('summary').innerText,sheet.scrollWidth<=sheet.clientWidth+2,
           sheet.querySelectorAll('dd').length,sheet.querySelectorAll('.reason bdi').length]);
         hide();
       }
       return out;
     },locale);
     assert.equal(new Set(insights.map(x=>x[0])).size,6);
     for(const [i,[reason,skill,fits,groups,labels]] of insights.entries()){
       assert.doesNotMatch(reason+skill,/reason_|skill_|undefined/);
       assert.match(skill,new RegExp((locale==='cs'?'Úroveň':'Level')+' '+(i%3+1)));
       assert.equal(fits,true);assert.equal(groups,2);assert.equal(labels,i%2);
     }
   }
   assert.equal(await page.evaluate(()=>{
     const invalid=[null,[],{level:'3',skill:'design',concepts:['ok']},{level:4,skill:'compare',concepts:['ok']},
        {level:1,skill:'constructor',concepts:['ok']},{level:1,skill:'explain',concepts:['a'.repeat(49),null,{}]}];
     const bad=invalid.every(learning=>learningOf({learning})===null);
     const reasons=['constructor','__proto__',null,[],{valueOf:'mix'},'<svg>'].every(reason=>recommendation({recommendation:{reason,label:'x'}})==='');
     const skipped=![{a:1},null,'x'.repeat(65),'\u202Eexample'].some(label=>recommendation({recommendation:{reason:'review',label}}).includes('<bdi>'));
     return bad&&reasons&&skipped;
   }),true);
   console.log(width+'x'+height+' passed');await page.close();
 }
 assert.deepEqual(errors,[]);
 }finally{await browser.close()}
}
main().catch(e=>{console.error(e);process.exitCode=1});
