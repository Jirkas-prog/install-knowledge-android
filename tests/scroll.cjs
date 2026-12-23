// Run with Node and Playwright installed. QA_CHROME may point to a local Chromium.
const {chromium}=require('playwright');
const assert=require('node:assert/strict');
const path=require('node:path');
const assets=path.resolve(__dirname,'../android/ui');
const origin='https://appassets.androidplatform.net';
const feed={version:1,articles:Array.from({length:5},(_,i)=>({
  id:'qa-'+i,topic:'RF',title:'Karta '+(i+1),
  summary:i===3?'Při měření porovnejte oba průběhy. '.repeat(21):'Krátký text.',
  body:'Při měření je důležité pořadí jednotlivých kroků. '.repeat(30),
  question:'Který krok je první?',answer:'Zkontrolujte zapojení.',sources:[]
}))};

// Emulate the native bridge. Only pref() and mark() survive a WebView reload.
function bridge(feed){
  const flags={lang:'cs',auto:false,custom:false,foreground:true,paired:true,metrics:true,
    pending:0,account:'demo',legacy:0,analyticsError:'',lastSent:0,readingMode:'cards'};
  const prefs=JSON.parse(sessionStorage.getItem('prefs')||'{}');
  const saved=JSON.parse(sessionStorage.getItem('marks')||'{}');
  window.qa={events:[],saved,prefs,cancels:0};
  document.addEventListener('pointercancel',()=>qa.cancels++,true);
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
  const cdp=await page.context().newCDPSession(page);
  const send=(type,x,y)=>cdp.send('Input.dispatchTouchEvent',{
    type,touchPoints:x==null?[]:[{x:Math.round(x),y:Math.round(y),id:1}]
  });
  const button=act=>page.locator('[data-act="'+act+'"]');
  const tap=act=>button(act).tap();
  const at=async n=>{
    await page.waitForFunction(n=>pos===n,n);
    if(n===feed.articles.length){
      await button('again').waitFor();
      assert.equal(await page.locator('#card').count(),0);
    }else{
      await page.locator('#card #cardTitle').waitFor();
      assert.equal(await page.locator('#cardTitle').innerText(),feed.articles[n].title);
      assert.equal(await page.locator('#card #rail').count(),1);
      assert.equal(await page.evaluate(()=>qa.prefs.last),feed.articles[n].id);
    }
  };
  // Ignore independent reading-time checkpoints. Everything else is observable,
  // including writes for an adjacent card which was only on screen as a preview.
  const snapshot=()=>page.evaluate(()=>({
    pos,ids:['card','cardTitle','rail'].map(id=>document.querySelectorAll('#'+id).length),
    last:qa.prefs.last,saved:qa.saved,
    events:qa.events.filter(e=>!['time','hold'].includes(e.kind)).map(e=>[e.kind,e.id,e.tag])
  }));
  const visits=()=>page.evaluate(()=>qa.events.filter(e=>e.kind==='visit').map(e=>e.id));
  const settle=()=>page.evaluate(async()=>{
    await new Promise(resolve=>requestAnimationFrame(()=>requestAnimationFrame(resolve)));
    await Promise.allSettled(document.querySelector('#main').getAnimations({subtree:true})
      .filter(a=>a.effect.getTiming().iterations!==Infinity).map(a=>a.finished));
  });
  // Choose a safe area on the active surface, avoiding buttons and the rating rail.
  async function drag(dy,{dx=0,steps=8,region='#card'}={}){
    const {x,y}=await page.locator(region).evaluate((el,{dx,dy})=>{
      const r=el.getBoundingClientRect();
      for(const row of dy<0?[.8,.74,.7,.66,.6]:[.22,.28,.34,.4,.46]){
        for(const col of dx<0?[.68,.6,.54]:[.35,.2,.52,.1]){
          const x=Math.round(r.left+r.width*col),y=Math.round(r.top+r.height*row);
          const target=document.elementFromPoint(x,y);
          if(el.contains(target)&&!target.closest('button,a,input,select,textarea'))return {x,y};
        }
      }
      throw Error('No safe area for a gesture');
    },{dx,dy});
    await send('touchStart',x,y);
    for(let i=1;i<=steps;i++)await send('touchMove',x+dx*i/steps,y+dy*i/steps);
  }
  async function preview(n){
    const neighbour=page.locator('#track .neighbour');
    await neighbour.waitFor();
    assert.equal(await neighbour.getAttribute('aria-hidden'),'true');
    assert.equal(await neighbour.evaluate(el=>el.inert&&getComputedStyle(el).pointerEvents==='none'),true);
    assert.equal(await neighbour.locator('[data-act], #card, #rail, #cardTitle').count(),0);
    if(n<feed.articles.length)assert.equal(await neighbour.locator('h1').innerText(),feed.articles[n].title);
  }
  // With a fast release Chromium can consume the next tap to arrest a fling.
  // Stop the finger before lifting it for gestures immediately followed by taps.
  async function release(){
    await page.waitForTimeout(140);await send('touchEnd');
  }
  async function swipe(n,dy,options){
    const before=await snapshot();
    await drag(dy,options);
    assert.deepEqual(await snapshot(),before,'Dragging must not commit a card or activate its preview');
    if(dy&&before.pos!==n)await preview(n);
    await release();await at(n);
  }

  const activeTab=async tab=>{
    const tabs=await page.locator('#nav button').evaluateAll(nodes=>nodes.map(el=>[el.dataset.act,el.textContent,el.getAttribute('aria-current')]));
    assert.deepEqual(tabs.map(item=>item[0]),['page:home','page:feed','page:library','page:stats','page:settings']);
    assert.deepEqual(tabs.map(item=>item[1]),['Čtení','Feed','Knihovna','Přehled','Nastavení']);
    assert.deepEqual(tabs.filter(item=>item[2]==='page').map(item=>item[0]),['page:'+tab]);
  };
  await page.goto(origin+'/index.html');
  await activeTab('home');
  await page.locator('.shelfCard').first().waitFor();
  assert.equal(await page.locator('#cardTitle').count(),0);
  assert.deepEqual(await visits(),[]);
  await tap('page:feed');await at(0);await activeTab('feed');
  assert.equal(await page.locator('html').getAttribute('data-reading-mode'),'scroll');
  await tap('page:home');await activeTab('home');
  await page.locator('.shelfCard').first().waitFor();
  assert.deepEqual(await visits(),['qa-0']);
  await tap('page:feed');await at(0);
  assert.deepEqual(await visits(),['qa-0']);
  assert.deepEqual(await page.evaluate(()=>qa.events.filter(e=>e.kind==='menu').map(e=>[e.tag,e.id])),[['feed',''],['home',''],['feed','']]);
  assert.equal(await page.locator('#card').evaluate(el=>el.scrollHeight<=el.clientHeight+2),true);

  const first=await snapshot();
  await drag(-16);await send('touchEnd');await settle();
  assert.deepEqual(await snapshot(),first,'An incomplete swipe must snap back');
  const cancels=await page.evaluate(()=>qa.cancels);
  await drag(-310);await preview(1);await send('touchCancel');await settle();
  assert.equal(await page.locator('.neighbour').count(),0);
  assert.ok(await page.evaluate(()=>qa.cancels)>cancels,'Chromium dispatched pointercancel');
  assert.deepEqual(await snapshot(),first,'Cancelling a full swipe must keep the original article');
  await swipe(0,245);await settle();
  assert.deepEqual(await snapshot(),first,'No previous article before the first one');

  await swipe(1,-390);await settle();
  assert.deepEqual(await visits(),['qa-0','qa-1']);
  await swipe(0,320);await settle();
  // Start a second swipe while the first slide is still settling.
  await drag(-340,{steps:3});await send('touchEnd');
  await drag(-340,{steps:3,region:'#frame'});
  assert.equal(await page.evaluate(()=>pos),1,'A second drag settles the previous swipe exactly once');
  await preview(2);await release();await at(2);await settle();
  assert.deepEqual(await visits(),['qa-0','qa-1','qa-0','qa-1','qa-2']);
  await tap('react:heart');await tap('react:np');
  assert.deepEqual(await page.evaluate(()=>qa.events.filter(e=>['heart','vote'].includes(e.kind))
    .map(e=>[e.kind,e.id,e.tag])),[['heart','qa-2','on'],['vote','qa-2','np']]);
  await tap('detail');
  const detail=await snapshot();
  await drag(-245,{region:'#sheetBody'});await release();
  await page.waitForFunction(()=>document.querySelector('#sheetBody').scrollTop>0);
  assert.deepEqual(await snapshot(),detail,'Scrolling inside the article must not page the deck');
  await tap('close');await tap('next');await at(3);await settle();

  const card=page.locator('#card');
  const long=await snapshot();
  assert.ok(await card.evaluate(el=>el.scrollHeight>el.clientHeight+150),'The long fixture must overflow');
  await drag(-240);await release();
  await page.waitForFunction(()=>document.querySelector('#card').scrollTop>0);
  assert.deepEqual(await snapshot(),long,'The first swipe scrolls text before changing cards');
  // Start just above the lower edge. Reaching it mid-gesture must not change cards.
  await card.evaluate(el=>el.scrollTop=el.scrollHeight-el.clientHeight-70);
  await drag(-280);await send('touchEnd');await settle();
  await page.waitForFunction(()=>{const el=document.querySelector('#card');return el.scrollHeight-el.clientHeight-el.scrollTop<3});
  assert.deepEqual(await snapshot(),long,'Reaching the bottom takes a separate gesture');
  await swipe(4,-300);await settle();
  assert.deepEqual(await visits(),['qa-0','qa-1','qa-0','qa-1','qa-2','qa-3','qa-4']);
  const count=(await visits()).length;
  await swipe(5,-325);await settle();
  assert.equal((await visits()).length,count,'The end screen is not a new visit');
  await swipe(4,275,{region:'#main .empty'});await settle();
  await tap('next');await at(5);await tap('again');await at(0);
  await tap('page:settings');await activeTab('settings');
  assert.equal(await page.locator('[data-act^="readingMode:"]').count(),0);
  await tap('page:home');await activeTab('home');
  await tap('page:feed');await activeTab('feed');await at(0);
  await page.reload();await activeTab('home');
  assert.deepEqual(await visits(),[]);
  await tap('page:feed');await at(0);
  await swipe(1,-310);await settle();await tap('page:home');
  await tap('page:feed');await activeTab('feed');
  assert.equal(await page.locator('#cardTitle').innerText(),'Karta 2');
  assert.deepEqual(errors,[]);
  await page.close();
}

async function main(){
  const browser=await chromium.launch({headless:true,executablePath:process.env.QA_CHROME,
    args:['--disable-background-networking','--host-resolver-rules=MAP * ~NOTFOUND']});
  try{await test(browser);console.log('OK: home, full Feed, touch navigation, cancellation, long cards and analytics')}
  finally{await browser.close()}
}
main().catch(e=>{console.error(e);process.exitCode=1});
