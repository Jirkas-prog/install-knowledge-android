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
              if(window.nextFeed){
                server.articles=window.nextFeed;window.nextFeed=null;
                cfg.updated=Date.now();synced('');return;
              }
             Reader.unpair();synced('AUTH');return;
           }
           if(req.type==='github'&&req.repo==='user/read'){
             Object.assign(cfg,{type:'github',saved:true,updated:Date.now()});synced('');return;
           }
           if(req.type!=='ha'||(!req.useSession&&req.password!=='  tajné číslo  ')){synced('AUTH');return}
           if(req.useSession!==true&&cfg.paired){synced('ACCOUNT');return}
           if(!cfg.paired)Object.assign(cfg,{metrics:true,paired:true,account:req.user,analyticsHost:req.host});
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
   page.setDefaultTimeout(12000);
   const button=k=>page.locator('[data-act="'+k+'"]');
   const click=async k=>{await button(k).click();if(['next','prev','afterGrade'].includes(k))await page.waitForFunction(()=>!motion)};
   async function gradeAnswer(locale,result){
     await click('answer');
     const buttons=page.locator('#solution button[data-act^="grade:"]');
     await buttons.first().scrollIntoViewIfNeeded();
     const labels=locale==='cs'?['Neuhádl jsem','Uhádl jsem']:['I got it wrong','I got it right'];
     assert.deepEqual(await buttons.allTextContents(),labels);
     const [left,right]=await buttons.evaluateAll(list=>list.map(b=>{
       const r=b.getBoundingClientRect();
       return {act:b.dataset.act,x:r.left,y:r.top,end:r.right,fit:b.scrollWidth<=b.clientWidth+1&&
         b.scrollHeight<=b.clientHeight+1&&r.height>=44&&r.width>=44};
     }));
     assert.deepEqual([left.act,right.act],['grade:no','grade:yes']);
     assert.ok(left.fit&&right.fit&&left.x>=0&&right.end<=width&&left.end<right.x&&Math.abs(left.y-right.y)<1,
       'The two full grading labels must fit side by side at '+width+'px in '+locale);
     await button('grade:'+result).tap();
     await page.locator('#dueDate[role="status"]').waitFor();
   }
   await page.locator('#main.browse .shelfCard').first().waitFor();
   await click('page:feed');
   await page.locator('#card h1').waitFor();
   assert.equal(await page.locator('#card h1').innerText(),feed.articles[0].title);
   assert.equal(await button('why').count(),0,'Local articles cannot add a server recommendation badge');
   const overflows=()=>page.evaluate(()=>Array.from(document.querySelectorAll('#head, #main, #card, #rail, #sheetBody, .story, nav, .entry, .pad, .learning, .learning summary, .learning dd, .reason, #rateBar, .seg, .actions, .quick')).filter(x=>x.scrollWidth>x.clientWidth+2).map(x=>x.id||x.className));
   assert.deepEqual(await page.evaluate(()=>{
     const el=document.createElement('p');
     el.innerHTML=prose('10 GHz, 1 100 Kč, 10 % a 0,7 dB. <img>');
     return [el.textContent,el.querySelectorAll('.quantity').length,el.querySelectorAll('img').length];
   }),['10 GHz, 1 100 Kč, 10 % a 0,7 dB. <img>',4,0]);
   const back=async()=>assert.equal(await page.evaluate(()=>goBack()),true);
   const pressed=k=>button(k).getAttribute('aria-pressed');
   const font=selector=>page.locator(selector).evaluate(el=>parseFloat(getComputedStyle(el).fontSize));
   const cardColor=()=>page.locator('#card').evaluate(el=>getComputedStyle(el).backgroundColor);
   assert.equal(await page.locator('html').getAttribute('data-theme'),'studio');
   const studio=await cardColor(),normal=await font('article p');
   await click('format');
   const bodySize=await font('.bodyText');
   await click('theme:dock');
   assert.equal(await pressed('theme:dock'),'true');
   assert.equal(await page.locator('html').getAttribute('data-theme'),'dock');
   await click('theme:desk');const paper=await cardColor();
   assert.notEqual(studio,paper);
   await click('theme:studio');await click('size:extra');
   assert.deepEqual(await page.evaluate(()=>[mock.theme,mock.size]),['studio','extra']);
   assert.equal(await pressed('theme:studio'),'true');
   assert.notEqual(await cardColor(),paper);
   assert.ok(await font('.bodyText')>bodySize);
   await back();
   assert.ok(await font('article p')>normal);
   assert.deepEqual(await overflows(),[]);
   for(const v of ['heart','kp','kn','np','nn']){
     await click('react:'+v);assert.equal(await button('react:'+v).getAttribute('aria-pressed'),'true');
   }
   assert.equal(await page.locator('.pair .selected').count(),1);
   await click('react:nn');assert.equal(await page.locator('.pair .selected').count(),0);
   await click('detail');
   assert.ok(await font('.bodyText')>bodySize);
   await click('inlineFormat');
   assert.equal(await pressed('size:extra'),'true');
   await click('size:large');
   const large=await font('.bodyText');
   assert.ok(large>bodySize);await click('size:extra');assert.ok(await font('.bodyText')>large);
   await click('size:normal');await click('theme:system');
   await page.evaluate(()=>systemTheme(true));assert.notEqual(await cardColor(),paper);
   await page.evaluate(()=>systemTheme(false));assert.equal(await cardColor(),paper);
   await back();
   assert.equal(await button('inlineFormat').getAttribute('aria-expanded'),'false');
   assert.equal(await font('.bodyText'),bodySize);
   assert.equal(await pressed('rate:heart'),'true');
   await click('rate:heart');assert.equal(await pressed('react:heart'),'false');
   await click('rate:heart');
   await click('rate:kn');await click('rate:np');
   assert.equal(await pressed('rate:kn'),'false');
   assert.equal(await pressed('react:np'),'true');
   assert.equal(await page.evaluate(()=>document.activeElement.dataset.act),'rate:np');
   await click('rate:np');assert.equal(await pressed('react:np'),'false');
   await click('rate:kp');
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
   await gradeAnswer('cs','yes');
   assert.equal(await page.evaluate(()=>Object.values(saved)[0].level),1);
   assert.equal(await pressed('rate:kp'),'true');
   assert.equal(await page.locator('#dueDate').getAttribute('role'),'status');
   await click('link:0');assert.ok(await page.evaluate(()=>opened.startsWith('https://')));
   await click('close');
   assert.equal(await pressed('react:kp'),'true');
   await click('detail');await click('answer');
   assert.equal(await button('grade:yes').count(),0,'A scheduled answer cannot be graded twice');
   await back();
   await click('next');await click('detail');
   assert.equal(await page.locator('.learning, .reason').count(),0,'Legacy articles work with no metadata');
   assert.equal(await page.locator('.question').count(),1);
   await gradeAnswer('cs','no');await click('returnCard');await click('prev');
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
   await click('filter:saved');await click('topics');await click('topic:1');
   assert.equal(await page.locator('.entry').count(),1);
   await click('open:0');await click('detail');await back();
   assert.equal(await page.locator('#card h1').innerText(),feed.articles[0].title);
   await back();
   assert.equal(await page.locator('#q').inputValue(),'paprsek');
   assert.equal(await pressed('filter:saved'),'true');
   assert.equal(await button('topics').innerText(),'RF');
   assert.equal(await page.locator('.entry b').textContent(),feed.articles[0].title);
   await click('open:0');await click('page:settings');await click('lang:en');
   assert.equal(await page.locator('h1').innerText(),'Settings');
   assert.match(await page.locator('.version').textContent(),/0\.10\.0/);
   assert.equal(await pressed('theme:system'),'true');
   assert.equal(await pressed('size:normal'),'true');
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
   assert.match(await page.locator('.local').innerText(),/On this phone/);
   assert.match(await page.locator('.local').innerText(),/Next review/);
   assert.deepEqual(await page.locator('.local .numbers b').allTextContents(),['2','1','1']);
   assert.equal(await page.locator('.tiles').count(),0);
   assert.deepEqual(await overflows(),[]);
   if(width===412){
     // Advance only this browser page. Keep using the actual review dates saved by the app.
     const nextDay=async()=>page.clock.setFixedTime(new Date(await page.evaluate(()=>Date.now()+86400000)));
     await nextDay();await click('page:home');await click('page:stats');
     assert.match(await button('reviewNow').innerText(),/Review now · 2/);
     await click('reviewNow');
     assert.equal(await page.locator('#sheet.quiz .question p').textContent(),feed.articles[0].question);
     await gradeAnswer('en','yes');
     assert.equal(await button('afterGrade').innerText(),'Next question');
     await click('afterGrade');
     assert.equal(await page.locator('#sheet.quiz .question p').textContent(),feed.articles[1].question);
     await gradeAnswer('en','no');
     assert.equal(await button('afterGrade').innerText(),'Finish review');
     await click('afterGrade');
     assert.match(await page.locator('.empty p').innerText(),/Next review/);
     assert.deepEqual(await page.evaluate(()=>Object.values(saved).map(m=>m.level)),[2,0]);
     await nextDay();await page.locator('#nav [data-act="page:library"]').click();
     await click('filter:personal');await click('quick');
     const firstBatch=await page.evaluate(()=>deck.map(a=>a.id));
     assert.equal(firstBatch.length,5);assert.equal(new Set(firstBatch).size,5);
     assert.equal(firstBatch[0],feed.articles[1].id,'Quick read starts with the due card');
     assert.equal(await page.locator('#sheet.quiz').count(),1);
     await click('answer');await click('grade:yes');await click('afterGrade');
     for(let i=1;i<5;i++){
       assert.equal(await page.evaluate(()=>current().id),firstBatch[i]);
       await click('next');
     }
     assert.equal(await page.locator('.empty h1').innerText(),'Selection complete');
     await click('quick');
     const secondBatch=await page.evaluate(()=>deck.map(a=>a.id));
     assert.equal(new Set([...firstBatch,...secondBatch]).size,10,'A second batch favours different cards');
     await back();
     assert.equal(await page.locator('#q').inputValue(),'');
     assert.deepEqual(await page.evaluate(()=>[pulls,events.length]),[0,0]);
   }
   const name='Čtenář, A=B <qa>';
   const haFields=async (password='  tajné číslo  ')=>{
     await page.locator('input[name=host]').fill('https://test.example.org');
     await page.locator('input[name=user]').fill('  '+name+'  ');
     await page.locator('input[name=password]').fill(password);
     await click('saveFeed');
   };
   await click('page:settings');await click('connect');
   assert.equal(await page.locator('input[name=host]').inputValue(),'https://homeassistant.local:8765');
   assert.deepEqual(await page.locator('#config input').evaluateAll(fields=>fields.map(el=>el.name)),['host','user','password']);
   assert.equal(await page.locator('input[name=password]').getAttribute('type'),'password');
   assert.doesNotMatch(await page.locator('#sheet').innerText(),/fingerprint|token|pairing|SHA-256/i);
   const count=await page.evaluate(()=>requests.length);
   await haFields('too short');
   assert.equal(await page.evaluate(()=>requests.length),count);
   assert.match(await page.locator('#failure').textContent(),/12/);
   await haFields('invalid password');
   await page.waitForFunction(()=>document.querySelector('#failure').textContent.includes('Sign-in failed'));
   assert.equal(await page.locator('input[name=password]').inputValue(),'');
   assert.equal(await page.evaluate(()=>mock.paired),false);
   await click('type:github');
   await page.locator('input[name=repo]').fill('user/read');await click('saveFeed');
   await page.locator('#main.browse').waitFor();
   await click('page:settings');await click('pair');
   assert.equal(await page.locator('[data-act^="type:"]').count(),0);
   assert.match(await page.locator('.disclosure').textContent(),/stay the same/);
   await haFields();
   await page.locator('.identity').waitFor();
   assert.equal(await page.locator('.identity b').textContent(),name);
   assert.equal(await page.locator('.identity qa').count(),0);
   assert.deepEqual(await page.evaluate(()=>Object.keys(requests.at(-1)).sort()),['analyticsOnly','host','password','type','user']);
   assert.deepEqual(await page.evaluate(()=>[requests.at(-1).analyticsOnly,mock.custom,mock.type,mock.account]),[true,true,'github',name]);
   assert.deepEqual(await overflows(),[]);
   await click('toggle:metrics');
   const n=await page.evaluate(()=>events.length);
   await click('page:feed');await click('next');await click('page:stats');
   assert.equal(await page.evaluate(()=>events.length),n);
   await page.waitForFunction(()=>!statsBusy);
   assert.equal(await page.evaluate(()=>pulls),1);
   assert.equal(await page.locator('.tiles').count(),1);
   assert.equal(await page.locator('#main .row').filter({hasText:'Correct answer rate'}).locator('strong').innerText(),'—');
   await page.evaluate(()=>{lang='cs';mock.lang='cs';stats()});
   const ratio=id=>page.locator(id+' .row').filter({hasText:'Podíl správných odpovědí'});
   assert.equal(await ratio('#main').locator('strong').innerText(),'—');
   await page.evaluate(()=>{
     const row={visits:2,visible:1500,active:1000,held:0,ready:0,holds:0,readyTime:0,depth:60,skips:0,sources:0};
     summaryData.rows={[data[0].id]:{...row,correct:5,attempts:7},[data[1].id]:{...row,correct:2,attempts:3}};
     onStats('');
   });
   assert.equal(await ratio('#main').locator('strong').textContent(),'70 %');
   assert.equal(await ratio('#main').locator('small').textContent(),'Uhádl 7 · Neuhádl 3');
   await click('history:0');
   assert.equal(await ratio('#sheetBody').locator('strong').textContent(),'71 %');
   assert.equal(await ratio('#sheetBody').locator('small').textContent(),'Uhádl 5 · Neuhádl 2');
   assert.deepEqual(await overflows(),[]);
   await page.locator('#sheet [data-act="close"]').first().click();
   await page.evaluate(()=>{lang='en';mock.lang='en';stats()});
   assert.equal(await page.locator('#main .row').filter({hasText:'Correct answer rate'}).locator('small').textContent(),'Correct 7 · Incorrect 3');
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
     assert.match(await page.locator('.disclosure').textContent(),/loads articles/);
     assert.equal(await page.locator('#config input').count(),0);
     await click('saveFeed');await page.locator('#main.browse').waitFor();
     assert.deepEqual(await page.evaluate(()=>requests.at(-1)),{type:'ha',useSession:true});
     await click('page:library');await click('filter:personal');
     assert.deepEqual(await page.evaluate(()=>selection().map(a=>a.id)),[feed.articles[0].id,feed.articles[3].id]);
     await click('open:0');await click('why');
     assert.match(await page.locator('#sheet.why .reason').innerText(),/similar to cards/);
     await back();await back();
     // The server ranks the current card last, with a new card ahead of the old next one.
     await page.evaluate(newCard=>window.nextFeed=[newCard,data[1],data[0]],feed.articles[1]);
     await click('reload');await page.waitForFunction(()=>!syncBusy);
     assert.deepEqual(await page.locator('.entry b').allTextContents(),[1,3,0].map(i=>feed.articles[i].title));
     await click('page:feed');
     assert.equal(await page.locator('#card h1').innerText(),feed.articles[0].title);
     await click('next');assert.equal(await page.locator('#card h1').innerText(),feed.articles[1].title);
     await click('prev');
     // A full reload resumes the same card and keeps both new suggestions reachable.
     await click('page:settings');await page.evaluate(()=>window.nextFeed=data);
     await click('refresh');await page.locator('#main.browse').waitFor();await click('page:feed');await page.locator('#card h1').waitFor();
     assert.deepEqual(await page.evaluate(()=>deck.map(a=>a.id)),[0,1,3].map(i=>feed.articles[i].id));
     assert.equal(await page.locator('#card h1').innerText(),feed.articles[0].title);
     // A background sync reorders the unread tail without changing the open card.
     await page.evaluate(()=>{window.nextFeed=[data[1],data[0],data[2]];sync('',true)});
     await page.waitForFunction(()=>!syncBusy);
     assert.equal(await page.locator('#card h1').innerText(),feed.articles[0].title);
     await click('next');assert.equal(await page.locator('#card h1').innerText(),feed.articles[3].title);
     await click('page:library');await click('filter:personal');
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
     assert.equal(await page.locator('#config input').count(),0,'Address changes require signing out');
     assert.match(await page.locator('#sheet .hint').textContent(),/Sign out/);
     await click('close');await click('page:feed');await click('detail');
     await page.evaluate(()=>sync('',true));await page.waitForFunction(()=>!syncBusy);
     assert.deepEqual(await page.evaluate(()=>[modal,cfg.custom,cfg.paired,data.length]),['',false,false,feed.articles.length]);
     await click('page:settings');
     await click('pair');await haFields();await page.locator('.identity').waitFor();
     await click('unpair');await click('confirm');
     assert.equal(await page.evaluate(()=>mock.paired),false);
     assert.equal(await page.locator('.identity').count(),0);
     await click('pair');await haFields();await page.locator('.identity').waitFor();
     assert.equal(await page.evaluate(()=>mock.custom),false);
   }else{
     await click('clearLegacy');await click('confirm');assert.equal(await page.evaluate(()=>mock.legacy),0);
     await click('forget');await click('confirm');assert.equal(await page.evaluate(()=>mock.paired),true);
   }
   await click('lang:cs');
   await click('page:feed');await click('topics');await click('topic:0');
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
   if(width===320){
     // Exercise both physical buttons with analytics enabled on our smallest phone.
     for(const locale of ['cs','en']){
       await click('page:settings');await click('lang:'+locale);await click('size:extra');await click('page:feed');
       for(const result of ['no','yes']){
         const id=await page.evaluate(()=>{
           pos=deck.findIndex(a=>!marks[a.id]?.due);renderCard();return current().id;
         });
         const start=await page.evaluate(()=>events.length);
         await click('quiz');await gradeAnswer(locale,result);
         const stored=await page.evaluate(({id,start})=>({
           level:saved[id].level,scheduled:saved[id].due>Date.now(),
           log:events.slice(start).filter(e=>e.kind==='recall').map(e=>[e.id,e.tag])
         }),{id,start});
         assert.deepEqual(stored,{level:result==='yes'?1:0,scheduled:true,log:[[id,result]]});
         await click('returnCard');
       }
     }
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
