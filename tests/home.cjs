// Run with Node and Playwright installed. QA_CHROME may point to a local Chromium.
const {chromium}=require('playwright');
const assert=require('node:assert/strict');
const path=require('node:path');
const assets=path.resolve(__dirname,'../android/ui');
const origin='https://appassets.androidplatform.net';
const feed=require('../content/feed.json');

// Emulate the native bridge. Only pref() and mark() survive a WebView reload.
function bridge(feed){
  const flags={lang:'cs',auto:false,custom:false,foreground:true,paired:true,metrics:true,
    pending:0,account:'demo',legacy:0,analyticsError:'',lastSent:0,readingMode:'cards'};
  const prefs=JSON.parse(sessionStorage.getItem('prefs')||'{}');
  const saved=JSON.parse(sessionStorage.getItem('marks')||'{}');
  window.qa={feed,events:[],saved,prefs};
  window.Reader={
    status:()=>JSON.stringify({...flags,...prefs}),feed:()=>JSON.stringify(feed),
    pref:(k,v)=>{prefs[k]=v;sessionStorage.setItem('prefs',JSON.stringify(prefs))},
    marks:()=>JSON.stringify(saved),
    mark:(id,value)=>{saved[id]=JSON.parse(value);sessionStorage.setItem('marks',JSON.stringify(saved))},
    log:event=>qa.events.push(JSON.parse(event)),summary:()=>'{}'
  };
}

async function test(browser){
  const page=await browser.newPage({viewport:{width:390,height:844},hasTouch:true,isMobile:true,serviceWorkers:'block'});
  page.setDefaultTimeout(4000);
  const errors=[];
  page.on('pageerror',e=>errors.push(String(e)));
  await page.route('**/*',route=>{
    const url=new URL(route.request().url());
    if(url.origin!==origin||!/^\/[\w.-]+\.(js|css|html|png|webp|svg|jpg|ttf)$/.test(url.pathname)){
      errors.push('Unexpected request '+url.pathname);return route.abort();
    }
    return route.fulfill({path:path.join(assets,url.pathname.slice(1))});
  });
  await page.addInitScript(bridge,feed);
  page.on('console',e=>{if(e.type()==='error')errors.push(e.text())});
  const click=act=>page.locator('[data-act="'+act+'"]').first().click();
  const openHome=()=>page.locator('#main.browse .shelfCard').first().waitFor();
  const state=()=>page.evaluate(()=>({key:shelfKey,id:current()?.id,pos,ids:deck.map(a=>a.id)}));
  const step=async(expected)=>{
    await page.keyboard.press('ArrowRight');
    await page.waitForFunction(i=>pos===i&&!motion,expected);
  };
  await page.goto(origin+'/index.html');
  await openHome();
  await page.evaluate(()=>document.fonts.ready);
  for(const [width,height] of [[320,620],[412,844],[800,1000],[760,400]]){
    await page.setViewportSize({width,height});
    await page.waitForTimeout(70);
    assert.ok(await page.evaluate(()=>main.scrollWidth<=main.clientWidth+1&&
      document.documentElement.scrollWidth<=innerWidth+1));
  }
  await page.setViewportSize({width:390,height:844});
  const groups=()=>page.evaluate(()=>rows.map(r=>({name:r.title,ids:r.cards.map(a=>a.id),key:r.key})));
  const list=await groups();
  assert.deepEqual(list.slice(0,5).map(r=>r.name),['Pro tebe','Novinky k přečtení','Kuriozity','Ze života','Vztahy']);
  assert.equal(list[0].ids.length,8);
  assert.equal(list[1].ids.length,feed.articles.length);
  assert.deepEqual(await page.evaluate(()=>[Object.keys(qa.saved),qa.events.filter(e=>e.id)]),[[],[]]);
  await click('page:feed');await step(1);
  const full=await state();
  assert.equal(full.ids.length,feed.articles.length);
  await click('page:home');await openHome();
  assert.ok(!(await groups())[1].ids.includes(full.id));
  for (const [key,name] of [['curious','Kuriozity'],['life','Ze života'],['relations','Vztahy']]){
    const all=await groups(),i=all.findIndex(r=>r.key===key);
    const ids=all[i].ids;
    assert.equal(ids.length,3);
    assert.deepEqual(ids.slice().sort(),feed.articles.filter(a=>a.topic===name).map(a=>a.id).sort());
    await click('browse:'+i);
    assert.equal(await page.locator('.shelfGrid .shelfCard').count(),ids.length);
    await click('shelf:'+i+'.1');
    assert.deepEqual(await state(),{key,id:ids[1],pos:1,ids});
    assert.equal(await page.locator('.sectionBack').innerText(),name);
    assert.equal(await page.locator('#nav [aria-current=page]').innerText(),'Čtení');
    await step(2);
    assert.equal((await state()).id,ids[2]);
    await step(3);
    assert.equal(await page.locator('#cardTitle').count(),0);
    await click('again');
    assert.equal((await state()).id,ids[0]);
    await click('backShelf');await openHome();
    assert.equal(await page.locator('.shelfGrid .shelfCard').count(),ids.length);
    await page.keyboard.press('Escape');
    await page.locator('.shelfStrip').first().waitFor();
  }
  await click('page:feed');
  const resume=await state();
  assert.equal(resume.pos,full.pos);assert.equal(resume.id,full.id);
  assert.equal(resume.ids[0],full.ids[0]);
  assert.equal(new Set(resume.ids).size,feed.articles.length);
  await click('page:home');await openHome();
  const picks=(await groups())[0].ids;
  await click('shelf:0.2');
  assert.deepEqual((await state()).ids,picks);
  await page.keyboard.press('Escape');await openHome();
  await click('browse:1');
  const fresh=(await groups())[1].ids;
  if(fresh.length>18)await click('moreBrowse');
  assert.equal(await page.locator('.shelfGrid .shelfCard').count(),fresh.length);
  await click('shelf:1.0');
  // A refresh may remove a card. It must never insert a new subject into the open selection.
  await page.evaluate(()=>{
    qa.feed.articles=qa.feed.articles.filter(a=>a.id!==current().id);
    pendingFeed=true;applyRefresh();render();
  });
  assert.deepEqual((await state()).ids,fresh.slice(1));
  await click('page:home');
  await click('page:settings');await click('lang:en');await click('page:home');
  await openHome();
  assert.equal((await groups())[0].name,'For you');
  await page.evaluate(()=>{
    qa.feed.articles=[{...data[0],topic:'<img src=x onerror=alert(1)>',tags:['vztahy'],title:'<script>test</script>'}];
    readState();render();
  });
  assert.equal(await page.locator('.shelfCard script, #browseTopics img').count(),0);
  assert.deepEqual((await groups()).filter(r=>['life','curious','relations'].includes(r.key)).map(r=>r.key),['relations']);
  // Match a custom topic exactly and include cross-listed cards by their tags.
  await page.evaluate(()=>{
    qa.feed.articles=[
      {...data[0],id:'one',topic:'Vztahy',tags:[]},
      {...data[0],id:'two',topic:'Other',tags:['Mezilidské vztahy']},
      {...data[0],id:'three',topic:'Other',tags:['vztahy']},
      {...data[0],id:'four',topic:'Other',tags:[]}
    ];
    readState();render();
  });
  const related=(await groups()).findIndex(r=>r.key==='relations');
  const before=(await groups())[related].ids;
  assert.equal(before.length,3);
  await click('shelf:'+related+'.0');
  // Simulate a live source changing the topic or dropping the tag of two cards,
  // while a new article joins the same row. The open subset must stay bounded.
  await page.evaluate(ids=>{
    const retained=ids[1];
    qa.feed.articles=qa.feed.articles.map(a=>a.id===retained?a:
      {...a,topic:'Other',tags:a.id==='four'?['relationships']:[]});
    autoSync=true;synced('');
  },before);
  assert.deepEqual(await state(),{key:'relations',id:before[1],pos:0,ids:[before[1]]});
  assert.equal(await page.evaluate(()=>visit.id),before[1]);
  await page.evaluate(()=>{
    qa.feed.articles=qa.feed.articles.map(a=>({...a,topic:'Other',tags:[]}));
    autoSync=true;synced('');
  });
  assert.equal((await state()).ids.length,0);
  assert.equal(await page.locator('[data-act="again"]').count(),0);
  await click('backShelf');await openHome();
  const custom=(await groups()).findIndex(r=>r.key==='topic/Other');
  await click('shelf:'+custom+'.0');
  const old=await state();
  await page.evaluate(id=>{
    qa.feed.articles=qa.feed.articles.map(a=>a.id===id?{...a,topic:'Other II'}:a);
    autoSync=true;synced('');
  },old.ids[1]);
  assert.deepEqual((await state()).ids,old.ids.filter(id=>id!==old.ids[1]));
  await click('page:feed');
  assert.equal((await state()).ids.length,4);
  assert.deepEqual(errors,[]);
  console.log('Reading home, section boundaries, removal, Feed resume and safe topic labels OK');
}
(async()=>{
  const browser=await chromium.launch({executablePath:process.env.QA_CHROME});
  try{await test(browser)}finally{await browser.close()}
})().catch(err=>{console.error(err);process.exitCode=1});
