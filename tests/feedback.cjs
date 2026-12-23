// From the project root, run node tests/feedback.cjs with Playwright available.
'use strict';
const {chromium}=require('playwright');
const fs=require('node:fs'),path=require('node:path');
const assert=require('node:assert/strict');
const feed=JSON.parse(fs.readFileSync('content/feed.json','utf8'));
async function check(browser,width,height,lang,theme){
 const page=await browser.newPage({viewport:{width,height},isMobile:true,hasTouch:true});
 page.setDefaultTimeout(4500);
 const errors=[];
 page.on('pageerror',e=>errors.push(String(e)));
 await page.route('**/*',route=>{
   const url=new URL(route.request().url());
   assert.equal(url.origin,'https://appassets.androidplatform.net');
   return route.fulfill({path:'android/ui/'+path.basename(url.pathname)});
 });
 await page.addInitScript(({feed,lang,theme})=>{
   const cfg=window.config={type:'ha',custom:true,saved:true,paired:true,account:'Reader A',
     metrics:false,lang,theme,size:'normal',auto:false,analyticsHost:'example.invalid'};
   window.owner='a';window.attempts=[];window.saved={};
   const marks={};
   window.Reader={
     status:()=>JSON.stringify(cfg),feed:()=>JSON.stringify(feed),marks:()=>JSON.stringify(marks),
     mark:(id,v)=>{marks[id]=JSON.parse(v)},pref:(k,v)=>{cfg[k]=v},log:()=>{throw Error('Metrics off')},
     feedbackDraft:()=>JSON.stringify({owner,draft:saved[owner]||null}),
     saveFeedback:(binding,raw)=>{
       if(binding!==owner||!owner)return false;
       saved[owner]=raw?JSON.parse(raw):null;return true;
     },
     sendFeedback:(binding,raw)=>{
       if(binding!==owner||!owner)return false;
       attempts.push(JSON.parse(raw));return true;
     }
   };
 },{feed,lang,theme});
 const loc=s=>page.locator(s);
 const tap=act=>loc('[data-act="'+act+'"]').tap();
 const mail=()=>loc('#head .mail').tap();
 const input=loc('#noteText');
 const hide=()=>loc('#noteClose').click();
 const value=()=>input.inputValue();
 const same=async()=>assert.equal(await loc('#feedbackDialog').count(),1);
 const store=()=>page.evaluate(()=>saved[owner]);
 const shot=async label=>{
   if(process.env.IK_SHOTS)await page.screenshot({path:path.join(process.env.IK_SHOTS,'note-'+width+'-'+label+'.png')});
 };
 await page.goto('https://appassets.androidplatform.net/index.html');
 await loc('#head .mail').waitFor();
 await page.evaluate(()=>document.fonts.ready);
 assert.ok(await loc('#head').evaluate(el=>{
   const brand=el.querySelector('.brand b'),mail=el.querySelector('.mail');
   return el.scrollWidth<=el.clientWidth+1&&brand.getBoundingClientRect().right<=mail.getBoundingClientRect().left+1;
 }),'header fits at '+width);
 await shot('home');
 await mail();await same();
 assert.equal(await value(),'');
 assert.equal((await store()).context.articleId,'');
 assert.equal((await store()).context.page,'browse');
 assert.ok(await loc('#noteSend').isDisabled());
 await input.fill('    ');assert.ok(await loc('#noteSend').isDisabled());
 await input.fill('<test>\tIdea');await page.keyboard.press('Escape');
 assert.equal((await store()).text,'<test> Idea');
 await mail();assert.equal(await value(),'<test> Idea');
 await loc('#noteCancel').tap();assert.equal(await store(),null);
 await tap('page:feed');
 const initial=await loc('#cardTitle').textContent();
 await tap('detail');
 const scroll=await loc('#sheetBody').evaluate(el=>{el.scrollTop=70;return el.scrollTop});
 await loc('#sheet .mail').tap();
 const text='Jak změřím odchylku paprsku?';
 await input.fill(text);await shot('article');
 assert.ok(await loc('#feedbackDialog').evaluate(el=>el.clientWidth>=260&&el.scrollWidth<=el.clientWidth+1));
 assert.equal(await loc('#noteArticle').textContent(),initial);
 await hide();
 const original=await store();
 assert.equal(original.context.articleTitle,initial);
 assert.equal(original.context.view,'detail');assert.ok(original.context.articleId);
 assert.equal(original.context.position,1);assert.equal(original.context.client,'android');
 assert.equal(original.context.source,'ha');assert.equal(original.text,text);
 assert.ok(original.openedAt>0);assert.match(original.id,/^[a-f0-9]{32}$/);
 assert.equal(await loc('#sheetBody').evaluate(el=>el.scrollTop),scroll);
 await tap('close');await tap('page:settings');await mail();
 assert.equal(await value(),text);
 assert.equal(await loc('#noteArticle').textContent(),initial);
 await page.keyboard.press('Enter');
 assert.ok(await loc('#noteSend').isDisabled());
 assert.equal(await page.evaluate(()=>attempts.length),1);
 await hide();
 await page.evaluate(()=>onFeedback(attempts[0].id,'NETWORK'));
 await mail();assert.equal(await value(),text);
 await loc('#noteSend').tap();
 assert.deepEqual(await page.evaluate(()=>attempts),[original,original]);
 await page.evaluate(()=>onFeedback(attempts[1].id,''));
 assert.equal(await store(),null);assert.ok(!await loc('#feedbackDialog').isVisible());
 await mail();assert.equal(await value(),'');
 assert.equal((await store()).context.page,'settings');
 assert.equal((await store()).context.articleId,'');
 await input.fill('A');await page.evaluate(()=>goBack());assert.equal((await store()).text,'A');
 await page.evaluate(()=>{owner='b';config.account='Reader B';readState();render()});
 await mail();assert.equal(await value(),'');
 await input.fill('B');await hide();
 assert.equal(await page.evaluate(()=>saved.a.text),'A');
 await page.evaluate(()=>{owner='';config.account='';config.paired=false;readState();render()});
 await mail();await input.fill('Unpaired');assert.ok(await loc('#noteSend').isDisabled());
 await hide();await mail();assert.equal(await value(),'Unpaired');await loc('#noteCancel').tap();
 assert.deepEqual(errors,[]);
 await page.close();
 console.log(width+'×'+height,lang,theme,'feedback, context, retry, undo, isolation and metrics off OK');
}
(async()=>{
 const options={headless:true};if(process.env.QA_CHROME)options.executablePath=process.env.QA_CHROME;
 const browser=await chromium.launch(options);
 try{for(const args of [[390,844,'cs','studio'],[320,620,'cs','studio'],[360,740,'en','desk'],[540,710,'cs','dock'],[740,350,'en','studio']])await check(browser,...args)}
 finally{await browser.close()}
})().catch(err=>{console.error(err);process.exitCode=1});
