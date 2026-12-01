const {chromium}=require('playwright-core');
const assert=require('node:assert/strict');
const fs=require('node:fs');
const {browserExecutable,artifactPath}=require('./support/runtime.cjs');
const {serveProduction}=require('./support/production-fixture.cjs');
const sizes=[[320,568],[375,667],[390,844],[768,1024],[1280,720],[1366,768],[1440,900],[1920,1080]];
(async()=>{
 const browser=await chromium.launch({headless:true,executablePath:browserExecutable()});
 const context=await browser.newContext({viewport:{width:1366,height:768},reducedMotion:'reduce'});
 const page=await context.newPage();await serveProduction(page);
 const metrics=await context.newCDPSession(page);
 const errors=[];page.on('pageerror',e=>errors.push(e.message));let member='QA-ONBOARDING-A';
 await page.route('**/api/v1/**',route=>route.fulfill({json:route.request().url().endsWith('/auth/session')?{authenticated:true,canAccessDashboard:true,eligibleStep:'DASHBOARD'}:{membershipStatus:'ACTIVE',affiliateId:member,applicantName:'QA Member'}}));
 await page.goto('http://localhost:5173/affiliate');await page.locator('.af-onboarding').waitFor();
 const results=[];
 const check=async(width,height,zoom=1)=>{
  await page.setViewportSize({width:Math.round(width/zoom),height:Math.round(height/zoom)});
  // Browser zoom changes CSS viewport size and devicePixelRatio. Emulate both via CDP.

  await metrics.send('Emulation.setDeviceMetricsOverride',{width:Math.round(width/zoom),height:Math.round(height/zoom),deviceScaleFactor:zoom,mobile:false});

  await page.waitForTimeout(280);
  await page.waitForFunction(([w,h])=>innerWidth===w && innerHeight===h,[Math.round(width/zoom),Math.round(height/zoom)]);
  const dimensions=[];
  for(let step=1;step<=3;step++){
   await page.getByText(`Step ${step} of 3`,{exact:true}).waitFor();
   await page.locator('.af-intro-illustration img').evaluate(img=>img.decode());
   const geometry=await page.locator('.af-onboarding').evaluate(e=>{const r=e.getBoundingClientRect(),s=e.querySelector('.af-intro-scroll'),f=e.querySelector('.af-intro-footer').getBoundingClientRect(),h=e.querySelector('h2').getBoundingClientRect(),img=e.querySelector('img');return {x:r.x,y:r.y,width:r.width,height:r.height,viewport:[innerWidth,innerHeight],scroll:s.scrollHeight-s.clientHeight,footer:{top:f.top,bottom:f.bottom},heading:{left:h.left,right:h.right},loaded:img.complete&&img.naturalWidth>0,overflow:document.documentElement.scrollWidth>innerWidth};});
   dimensions.push([Math.round(geometry.width),Math.round(geometry.height)]);
   assert.ok(Math.abs(geometry.x+geometry.width/2-geometry.viewport[0]/2)<=8,JSON.stringify(geometry));
   assert.ok(Math.abs(geometry.y+geometry.height/2-geometry.viewport[1]/2)<1,JSON.stringify(geometry));
   assert.ok(geometry.y>=0&&geometry.footer.bottom<=geometry.viewport[1],JSON.stringify(geometry));
   assert.equal(geometry.loaded,true);assert.equal(geometry.overflow,false);
   if(height/zoom>=720&&width/zoom>=768)assert.ok(geometry.scroll<=1,`Unnecessary desktop scrolling: ${JSON.stringify(geometry)}`);
   if(width===1366&&zoom===1)await page.screenshot({path:artifactPath(`onboarding-after-${step}.png`)});
   if(width===320&&zoom===1)await page.screenshot({path:artifactPath(`onboarding-mobile-${step}.png`)});
   if(zoom!==1)await page.screenshot({path:artifactPath(`onboarding-zoom-${zoom*100}-${step}.png`)});
   await page.getByRole('button',{name:step===3?'Start exploring':'Continue',exact:true}).click();
  }
  assert.deepEqual(dimensions,[dimensions[0],dimensions[0],dimensions[0]],'Stable dimensions across steps');
  results.push({physicalSize:[width,height],zoomEquivalent:zoom,dimensions:dimensions[0]});
  await page.goto('http://localhost:5173/affiliate/learning');await page.getByRole('button',{name:'Replay Introduction'}).click();
 };
 for(const [w,h]of sizes)await check(w,h);
 for(const zoom of [1.25,2])await check(1366,768,zoom);
 await page.setViewportSize({width:1366,height:768});await metrics.send('Emulation.setDeviceMetricsOverride',{width:1366,height:768,deviceScaleFactor:1,mobile:false});
 // Escape returns focus to the replay control; native modal contains keyboard focus.
 await page.keyboard.press('Tab');assert.equal(await page.evaluate(()=>!!document.activeElement.closest('dialog')),true);
 await page.keyboard.press('Shift+Tab');assert.equal(await page.evaluate(()=>!!document.activeElement.closest('dialog')),true);
 await page.keyboard.press('Escape');await page.getByRole('button',{name:'Replay Introduction'}).waitFor();assert.equal(await page.getByRole('button',{name:'Replay Introduction'}).evaluate(e=>e===document.activeElement),true);
 await page.reload();await page.locator('.af-main').waitFor();assert.equal(await page.getByRole('dialog').count(),0,'Dismissal persists after refresh');
 member='QA-ONBOARDING-B';await page.reload();await page.locator('.af-onboarding').waitFor();await page.getByRole('button',{name:'Skip for now'}).click();
 await page.reload();await page.locator('.af-main').waitFor();assert.equal(await page.getByRole('dialog').count(),0);
 const keys=await page.evaluate(()=>Object.keys(localStorage).filter(k=>k.startsWith('zaylope-affiliate-intro-v2:')));assert.equal(keys.length,2);assert.ok(keys.every(k=>!k.includes('QA-ONBOARDING')));
 await page.getByRole('button',{name:'Replay Introduction'}).click();await page.getByRole('button',{name:'Continue',exact:true}).click();await page.getByRole('button',{name:'Previous',exact:true}).click();await page.getByText('Step 1 of 3',{exact:true}).waitFor();await page.getByRole('button',{name:'Close dialog'}).click();
 // Verify scroll lock and carousel suspension with motion enabled and replay over home.
 await page.goto('http://localhost:5173/affiliate');await page.locator('.af-main').waitFor();
 await page.emulateMedia({reducedMotion:'no-preference'});
 await page.goto('http://localhost:5173/affiliate/learning');await page.getByRole('button',{name:'Replay Introduction'}).click();
 await page.addScriptTag({content:fs.readFileSync(require.resolve('axe-core/axe.min.js'),'utf8')});
 const a11y=await page.evaluate(async()=>{const r=await axe.run(document.querySelector('dialog'),{runOnly:{type:'tag',values:['wcag2a','wcag2aa','wcag21aa']}});return r.violations.map(v=>({id:v.id,targets:v.nodes.map(n=>n.target)}));});assert.deepEqual(a11y,[]);
 const before=await page.evaluate(()=>scrollY);await page.mouse.move(1100,600);await page.mouse.wheel(0,600);await page.waitForTimeout(300);assert.equal(await page.evaluate(()=>scrollY),before);assert.equal(await page.evaluate(()=>document.documentElement.style.overflow),'hidden');
 await page.getByRole('button',{name:'Close dialog'}).click();assert.equal(await page.evaluate(()=>document.documentElement.style.overflow),'');
 // A fresh user opens onboarding over home; no background promotion can advance.
 member='QA-ONBOARDING-C';await page.goto('http://localhost:5173/affiliate');await page.locator('.af-onboarding').waitFor();await page.waitForTimeout(300);const railStart=await page.locator('.af-promotion-carousel').evaluate(e=>Number(e.dataset.index));await page.waitForTimeout(5500);assert.ok(await page.locator('.af-promotion-carousel').evaluate(e=>Number(e.dataset.index))===railStart);
 await page.getByRole('button',{name:'Close dialog'}).click();await page.mouse.move(0,0);await page.locator('.af-main').focus();await page.waitForTimeout(5500);assert.ok(await page.locator('.af-promotion-carousel').evaluate(e=>Number(e.dataset.index))>0);
 assert.deepEqual(errors,[]);fs.writeFileSync(artifactPath('onboarding-results.json'),JSON.stringify({passed:true,results,accessibility:a11y,runtimeErrors:errors,zoomMethod:'CSS viewport and DPR emulation via CDP, equivalent reflow coverage; not native browser toolbar zoom'},null,2));
 console.log(`Passed onboarding: ${results.length*3} viewport/step cases, persistence, focus, navigation, scroll lock and autoplay suspension.`);await browser.close();
})().catch(e=>{console.error(e);process.exit(1);});
