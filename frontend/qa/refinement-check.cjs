const {chromium}=require('playwright-core');const assert=require('node:assert/strict');const fs=require('node:fs');const {browserExecutable,artifactPath}=require('./support/runtime.cjs');const {serveProduction}=require('./support/production-fixture.cjs');
const origin='http://localhost:5173';
const signature=footer=>footer.evaluate(f=>{const style=e=>{const s=getComputedStyle(e);return {color:s.color,background:s.backgroundColor,font:s.font,fontWeight:s.fontWeight,borderRadius:s.borderRadius};};return {root:style(f),brand:style(f.querySelector('.brand')),heading:style(f.querySelector('h2')),link:style(f.querySelector('.footer-column>a')),social:style(f.querySelector('.footer-socials>span')),back:style(f.querySelector('.footer-back-top')),links:[...f.querySelectorAll('a')].map(a=>[a.textContent,a.getAttribute('href')]),copyright:f.querySelector('.footer-bottom>span').textContent,socials:f.querySelectorAll('.footer-socials>span').length};});
(async()=>{
 const b=await chromium.launch({headless:true,executablePath:browserExecutable()});const context=await b.newContext({viewport:{width:1440,height:900},reducedMotion:'reduce'});const p=await context.newPage();await serveProduction(p);const errors=[];p.on('pageerror',e=>errors.push(e.message));
 await p.addInitScript(async()=>{const d=await crypto.subtle.digest('SHA-256',new TextEncoder().encode('QA-REFINEMENT'));localStorage.setItem('zaylope-affiliate-intro-v2:'+Array.from(new Uint8Array(d),b=>b.toString(16).padStart(2,'0')).join(''),'done');});
 await p.route('**/api/v1/**',r=>r.fulfill({json:r.request().url().endsWith('/auth/session')?{authenticated:true,canAccessDashboard:true,eligibleStep:'DASHBOARD'}:{membershipStatus:'ACTIVE',affiliateId:'QA-REFINEMENT',applicantName:'QA Member'}}));
 const open=async path=>{await p.goto(origin+path);await p.locator(path.startsWith('/affiliate')?'.af-page-content':'.public-layout').waitFor();};
 const measurements=[];
 for(const w of [320,375,390,768,1024,1280,1366,1440,1920]){
  await p.setViewportSize({width:w,height:900});await open('/');const publicFooter=p.locator('.zaylope-footer');await publicFooter.scrollIntoViewIfNeeded();const publicStyle=await signature(publicFooter);
  if([1440,768,390].includes(w)){const bytes=await publicFooter.screenshot({path:artifactPath(`public-footer-after-${w}.png`)});assert.deepEqual(bytes,fs.readFileSync(artifactPath(`public-footer-baseline-${w}.png`)),`Public footer pixel regression ${w}`);}
  await open('/affiliate');await p.locator('.af-promotion-carousel').waitFor();await p.waitForFunction(()=>document.querySelector('.af-promotion-track').style.visibility==='visible');
  assert.equal(await p.evaluate(()=>document.documentElement.scrollWidth>innerWidth),false,`Dashboard overflow ${w}`);
  const sizing=await p.evaluate(()=>({width:innerWidth,header:document.querySelector('.af-header').getBoundingClientRect().height,sidebarVisible:getComputedStyle(document.querySelector('.af-sidebar')).display!=='none',welcome:document.querySelector('.af-welcome').getBoundingClientRect().height,trendingY:[...document.querySelectorAll('.af-section h2')].find(e=>e.textContent==='Trending Zaylo products').getBoundingClientRect().top,sidebarWidth:document.querySelector('.af-sidebar').getBoundingClientRect().width}));
  assert.equal(sizing.header,w<=600?56:64);if(w>=1024){assert.equal(sizing.sidebarWidth,250);assert.ok(sizing.welcome<=151);}
  if(w===1440)assert.ok(sizing.trendingY<900,JSON.stringify(sizing));
  if([1440,768,390].includes(w))await p.screenshot({path:artifactPath(`dashboard-refinement-after-${w}.png`)});
  const f=p.locator('.zaylope-footer');assert.equal(await f.count(),1);assert.equal(await p.locator('.af-sidebar footer').count(),0);await f.scrollIntoViewIfNeeded();
  assert.deepEqual(await signature(f),publicStyle,`Shared footer authored appearance/content ${w}`);
  const bounds=await f.evaluate(f=>{const r=f.getBoundingClientRect(),m=f.closest('main').getBoundingClientRect();return {left:r.left,right:r.right,mainLeft:m.left,mainRight:m.right,position:getComputedStyle(f).position,columns:getComputedStyle(f.querySelector('.footer-container')).gridTemplateColumns.split(' ').length};});assert.ok(bounds.left>=bounds.mainLeft-1&&bounds.right<=bounds.mainRight+1);assert.equal(bounds.position,'static');
  await p.evaluate(()=>scrollTo(0,document.documentElement.scrollHeight));await p.waitForTimeout(100);
  if(w<=600)assert.ok(await p.evaluate(()=>document.querySelector('.footer-bottom').getBoundingClientRect().bottom<=document.querySelector('.af-bottom').getBoundingClientRect().top+1),'Bottom navigation overlaps footer');
  assert.equal(await p.evaluate(()=>document.documentElement.scrollWidth>innerWidth),false,`Footer overflow ${w}`);
  if([1440,768,390].includes(w)){await f.screenshot({path:artifactPath(`affiliate-footer-after-${w}.png`),style:'.af-header,.af-bottom{visibility:hidden!important}'});await p.evaluate(()=>scrollTo(0,document.documentElement.scrollHeight));await p.waitForTimeout(100);await p.screenshot({path:artifactPath(`affiliate-footer-page-after-${w}.png`)});}
  measurements.push({...sizing,footer:bounds});
 }
 // Same footer on nested workspace routes and working absolute public links.
 for(const route of ['/affiliate/store','/affiliate/learning','/affiliate/account']){await open(route);assert.equal(await p.locator('.zaylope-footer').count(),1);}
 await p.locator('.zaylope-footer').getByRole('link',{name:'Membership FAQs'}).click();await p.waitForURL('**/membership#membership-faq');await p.locator('#membership-faq').waitFor();
 for(const [label,path]of [['Home','/'],['About Us','/about'],['How It Works','/how-it-works'],['Membership','/membership']]){await open('/affiliate/learning');await p.locator('.zaylope-footer').getByRole('link',{name:label,exact:true}).click();await p.waitForURL(origin+path);}
 await open('/affiliate');await p.locator('.zaylope-footer').scrollIntoViewIfNeeded();await p.getByRole('button',{name:'Back to top',exact:true}).click();await p.waitForFunction(()=>scrollY<10);assert.equal(await p.evaluate(()=>document.activeElement.tagName),'H1');
 // Verify real 1.8-second autoplay, 500ms transitions and seamless six-position looping.
 await p.setViewportSize({width:1440,height:900});await p.emulateMedia({reducedMotion:'no-preference'});await open('/affiliate');await p.mouse.move(0,0);await p.locator('.af-main').focus();
 const rail=p.locator('.af-promotion-carousel');await p.waitForFunction(()=>document.querySelector('.af-promotion-track').style.visibility==='visible');
 await rail.evaluate(node=>{const track=node.querySelector('.af-promotion-track');window.__promotionTiming={marker:performance.now(),starts:[],durations:[],durationCss:[]};let transitionStart=0;
  track.addEventListener('transitionrun',event=>{if(event.propertyName!=='transform')return;transitionStart=performance.now();window.__promotionTiming.starts.push(transitionStart);window.__promotionTiming.durationCss.push(getComputedStyle(track).transitionDuration);});
  track.addEventListener('transitionend',event=>{if(event.propertyName==='transform'&&transitionStart){window.__promotionTiming.durations.push(performance.now()-transitionStart);transitionStart=0;}});
 });
 for(let i=1;i<=6;i++)await p.waitForFunction(expected=>Number(document.querySelector('.af-promotion-carousel').dataset.index)===expected,i%6,{timeout:4500});
 const timing=await p.evaluate(()=>window.__promotionTiming);const times=timing.starts.map(value=>value-timing.marker);
 assert.equal(timing.starts.length,6);assert.ok(Math.abs(times[0]-1800)<500,`First autoplay interval ${times}`);
 for(let i=1;i<times.length;i++)assert.ok(Math.abs((times[i]-times[i-1])-1800)<180,`Autoplay timing ${times}`);
 assert.deepEqual(timing.durationCss,Array(6).fill('0.5s'));
 for(const duration of timing.durations)assert.ok(Math.abs(duration-500)<60,`Transition duration ${timing.durations}`);
 await rail.getByRole('button',{name:'Pause promotions'}).click();const stopped=await rail.getAttribute('data-index');await p.mouse.move(0,0);await p.waitForTimeout(2100);assert.equal(await rail.getAttribute('data-index'),stopped);
 await rail.getByRole('button',{name:'Resume promotions'}).click();await p.mouse.move(0,0);await p.waitForFunction(previous=>document.querySelector('.af-promotion-carousel').dataset.index!==previous,stopped,{timeout:3500});
 const beforeManual=Number(await rail.getAttribute('data-index'));await rail.getByRole('button',{name:'Previous Promotions'}).click();await p.waitForFunction(i=>Number(document.querySelector('.af-promotion-carousel').dataset.index)===i,(beforeManual+5)%6);await rail.getByRole('button',{name:'Next Promotions'}).click();await p.waitForFunction(i=>Number(document.querySelector('.af-promotion-carousel').dataset.index)===i,beforeManual);
 await rail.locator('.af-promotion-dots button').nth(4).click();assert.equal(await rail.getAttribute('data-index'),'4');
 // Hover and keyboard focus are independent pause reasons.
 await p.mouse.move(600,200);const hoverIndex=await rail.getAttribute('data-index');await p.waitForTimeout(2100);assert.equal(await rail.getAttribute('data-index'),hoverIndex);
 await rail.locator('article[aria-hidden="false"] a').first().focus();await p.mouse.move(0,0);await p.waitForTimeout(2100);assert.equal(await rail.getAttribute('data-index'),hoverIndex);
 await p.locator('.af-main').focus();await p.waitForFunction(i=>document.querySelector('.af-promotion-carousel').dataset.index!==i,hoverIndex,{timeout:3500});
 // Reduced motion updates live, without requiring a remount.
 await p.emulateMedia({reducedMotion:'reduce'});const reducedIndex=await rail.getAttribute('data-index');await p.waitForTimeout(2100);assert.equal(await rail.getAttribute('data-index'),reducedIndex);
 await p.emulateMedia({reducedMotion:'no-preference'});await p.waitForFunction(i=>document.querySelector('.af-promotion-carousel').dataset.index!==i,reducedIndex,{timeout:3500});
 const backgroundTab=await context.newPage();await backgroundTab.goto('about:blank');await backgroundTab.bringToFront();await p.waitForFunction(()=>document.hidden);
 const inactiveIndex=await rail.getAttribute('data-index');await p.waitForTimeout(2100);assert.equal(await rail.getAttribute('data-index'),inactiveIndex);
 await p.bringToFront();await p.waitForFunction(()=>!document.hidden);await p.waitForFunction(previous=>document.querySelector('.af-promotion-carousel').dataset.index!==previous,inactiveIndex,{timeout:3500});await backgroundTab.close();
 // Desktop drag and mobile touch gestures advance one campaign.
 await p.emulateMedia({reducedMotion:'no-preference'});await open('/affiliate');
 let dragIndex=Number(await p.locator('.af-promotion-carousel').getAttribute('data-index'));
 await p.mouse.move(700,220);await p.mouse.down();await p.mouse.move(540,220,{steps:8});await p.mouse.up();
 await p.waitForFunction(i=>Number(document.querySelector('.af-promotion-carousel').dataset.index)===i,(dragIndex+1)%6);
 await p.setViewportSize({width:390,height:900});await open('/affiliate');await p.waitForFunction(()=>document.querySelector('.af-promotion-track').style.visibility==='visible');
 const mobileNav=await p.locator('.af-bottom a').allTextContents();assert.deepEqual(mobileNav,['Home','Store','Create Link','Activity','Profile']);
 dragIndex=Number(await p.locator('.af-promotion-carousel').getAttribute('data-index'));
 const touch=await context.newCDPSession(p);
 await touch.send('Input.dispatchTouchEvent',{type:'touchStart',touchPoints:[{x:260,y:220}]});
 for(const x of [230,190,150,100])await touch.send('Input.dispatchTouchEvent',{type:'touchMove',touchPoints:[{x,y:220}]});
 await touch.send('Input.dispatchTouchEvent',{type:'touchEnd',touchPoints:[]});
 await p.waitForFunction(i=>Number(document.querySelector('.af-promotion-carousel').dataset.index)===i,(dragIndex+1)%6);
 await touch.detach();
 // Scope axe checks to footer and promotional controls.
 await p.emulateMedia({reducedMotion:'reduce'});await p.addScriptTag({content:fs.readFileSync(require.resolve('axe-core/axe.min.js'),'utf8')});
 const axe=await p.evaluate(async()=>{const r=await window.axe.run({include:[['.zaylope-footer'],['.af-promotion-carousel']]},{runOnly:{type:'tag',values:['wcag2a','wcag2aa','wcag21aa']}});return r.violations.map(v=>({id:v.id,targets:v.nodes.map(n=>n.target)}));});assert.deepEqual(axe,[]);assert.deepEqual(errors,[]);
 fs.writeFileSync(artifactPath('refinement-results.json'),JSON.stringify({passed:true,measurements,autoplayMilliseconds:times,transitionMilliseconds:timing.durations,publicFooterPixelIdentical:[1440,768,390],axe,runtimeErrors:errors},null,2));console.log(JSON.stringify({passed:true,viewports:measurements.length,autoplayMilliseconds:times,transitionMilliseconds:timing.durations,publicFooterPixelIdentical:[1440,768,390]}));await b.close();
})().catch(e=>{console.error(e);process.exit(1);});
