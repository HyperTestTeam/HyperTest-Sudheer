const { chromium } = require('playwright-core');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const { browserExecutable, artifactPath, qaUrl } = require('./support/runtime.cjs');
(async () => {
 const browser = await chromium.launch({executablePath:browserExecutable(),headless:true});
 const context = await browser.newContext({viewport:{width:1440,height:1000},reducedMotion:'reduce',permissions:['clipboard-read','clipboard-write']});
 const page=await context.newPage();
 const productionApiPaths=[];page.on('request',request=>{const url=new URL(request.url());if(url.hostname==='hypertest-sudheer-1.onrender.com')productionApiPaths.push(url.pathname);});
 await require('./support/production-fixture.cjs').serveProduction(page, new URL(qaUrl()).origin); const errors=[]; const expectedConsoleErrors=[]; page.on('pageerror',e=>errors.push(e.message)); page.on('console',message=>{if(message.type()!=='error')return;if(message.text().includes('503 (Service Unavailable)'))expectedConsoleErrors.push(message.text());else errors.push(message.text());});
 let state='active'; let failure=false; let dailyClaimed=false; let membershipState='ACTIVE'; const steps={verify:'VERIFY',payment:'PAYMENT',restricted:'RESTRICTED',account:'ACCOUNT'};
 await page.route('**/api/v1/**',route=>{
  const path=new URL(route.request().url()).pathname;
  if(path.endsWith('/auth/logout')) {state='none';return route.fulfill({json:{success:true}});}
  if(path.endsWith('/auth/session')) return route.fulfill({json:state==='none'?{authenticated:false}:{authenticated:true,identityAuthenticated:true,sessionScope:'AUTHENTICATED',fullName:'QA Member',canAccessDashboard:state==='active',eligibleStep:steps[state]||'DASHBOARD'}});
  if(path.endsWith('/applicants/me/membership')) return route.fulfill({status:failure?503:200,json:failure?{detail:'Unavailable'}:{membershipStatus:membershipState,affiliateId:'QA-DEMO-MEMBER',applicantName:'QA Member',activatedAt:'2026-11-20T12:00:00Z',amountPaise:59900,currency:'INR'}});
  if(path.endsWith('/applicants/me')) return route.fulfill({json:{fullName:'QA Member',mobileVerified:false,emailVerified:false}});
  if(path.endsWith('/applicants/me/promotions/daily/claim')) {if(dailyClaimed) return route.fulfill({json:{eligible:false}});dailyClaimed=true;return route.fulfill({json:{eligible:true,token:'qa-token',day:'2026-11-30'}});}
  if(path.endsWith('/applicants/me/promotions/daily/authorize')) return route.fulfill({json:{authorized:true,remainingDayMs:60000}});
  return route.fulfill({json:{}});
 });
 const open=async suffix=>{await page.goto(qaUrl('/affiliate'+suffix));await page.locator('.af-main').waitFor();};
 await open('');await page.getByRole('dialog').waitFor();
 await page.getByRole('button',{name:'Continue',exact:true}).click();await page.getByRole('button',{name:'Continue',exact:true}).click();await page.getByRole('button',{name:'Start exploring'}).click();
 await page.reload();await page.locator('.af-main').waitFor();assert.equal(await page.getByRole('dialog').count(),0);
 await page.addScriptTag({content:fs.readFileSync(require.resolve('axe-core/axe.min.js'),'utf8')});
 const accessibility=await page.evaluate(async()=>{const result=await axe.run(document.querySelector('.af-app'),{runOnly:{type:'tag',values:['wcag2a','wcag2aa','wcag21aa']}});return result.violations.map(v=>({id:v.id,impact:v.impact,nodes:v.nodes.map(n=>n.target)}));});
 fs.writeFileSync(artifactPath('affiliate-accessibility.json'),JSON.stringify(accessibility,null,2));
 assert.deepEqual(accessibility,[], 'Dashboard WCAG A/AA automated checks');
 const screenshots=[];
 for(const width of [320,360,375,393,430,600,768,820,1024,1280,1366,1440,1920,2560]) {
  await page.setViewportSize({width,height:1000});await page.waitForTimeout(100);
  if(await page.evaluate(()=>document.documentElement.scrollWidth>innerWidth)) {await page.screenshot({path:artifactPath('affiliate-overflow.png')}); console.log(await page.evaluate(()=>[...document.querySelectorAll('body *')].filter(e=>e.getBoundingClientRect().right>innerWidth+1).filter(e=>!e.closest('.af-track')).slice(0,25).map(e=>[e.tagName,e.className,e.getBoundingClientRect().width,e.getBoundingClientRect().right])));}
  assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth>innerWidth),false,`No page overflow at ${width}`);
  assert.equal(await page.locator('img').evaluateAll(imgs=>imgs.filter(i=>i.complete&&i.naturalWidth===0).length),0);
  if(width===393) {
   const mobileA11y=await page.evaluate(async()=>{const result=await axe.run(document.querySelector('.af-app'),{runOnly:{type:'tag',values:['wcag2a','wcag2aa','wcag21aa']}});return result.violations.map(v=>({id:v.id,nodes:v.nodes.map(n=>n.target)}));});
   assert.deepEqual(mobileA11y,[], 'Mobile dashboard automated accessibility');
  }
  if([393,768,1440].includes(width)) {const path=artifactPath(`affiliate-${width}.png`);await page.screenshot({path,fullPage:width===1440});screenshots.push(path);if(width===1440) await page.screenshot({path:artifactPath('affiliate-desktop-viewport.png')});}
 }
 await page.setViewportSize({width:1440,height:1000});
 const promotion=page.getByRole('region',{name:'Promotions',exact:true});
 assert.equal(await promotion.getByRole('button',{name:'Previous Promotions',exact:true}).isDisabled(),false);
 await promotion.getByRole('button',{name:'Next Promotions',exact:true}).click();await page.waitForTimeout(150);
 await page.waitForFunction(()=>document.querySelector('.af-promotion-carousel').dataset.index==='1');
 await promotion.locator('.af-promotion-dots button').last().click();await page.waitForTimeout(150);assert.equal(await promotion.locator('.af-promotion-dots button').last().getAttribute('aria-current'),'true');
 const beforeSwipe=Number(await promotion.getAttribute('data-index'));const viewportBox=await promotion.locator('.af-promotion-viewport').boundingBox();
 await page.mouse.move(viewportBox.x+viewportBox.width/2,viewportBox.y+viewportBox.height/2);await page.mouse.down();await page.mouse.move(viewportBox.x+viewportBox.width/2-120,viewportBox.y+viewportBox.height/2,{steps:5});await page.mouse.up();
 await page.waitForFunction(previous=>Number(document.querySelector('.af-promotion-carousel').dataset.index)!==previous,beforeSwipe);assert.equal(Number(await promotion.getAttribute('data-index')),(beforeSwipe+1)%6,'Swipe advances one aligned promotion');
 await page.mouse.move(0,0);
 assert.equal(await promotion.getByText('Settings',{exact:true}).count(),0,'Carousel has no settings menu');
 assert.equal(await promotion.getByRole('button',{name:/autoplay/i}).count(),0,'Carousel has no visible autoplay toggle');
 assert.equal(await promotion.locator('.af-promotion-settings').count(),0,'Carousel settings dropdown markup is removed');
 assert.equal(await promotion.getAttribute('data-paused'),'true','Reduced motion disables automatic rotation');
 const reducedMotionIndex=Number(await promotion.getAttribute('data-index'));await page.waitForTimeout(1900);assert.equal(Number(await promotion.getAttribute('data-index')),reducedMotionIndex,'Reduced motion prevents automatic rotation');
 await page.emulateMedia({reducedMotion:'no-preference'});await promotion.focus();await page.waitForFunction(()=>document.querySelector('.af-promotion-carousel').dataset.paused==='true');assert.equal(await promotion.getAttribute('aria-keyshortcuts'),'Space ArrowLeft ArrowRight');
 const focusPausedIndex=Number(await promotion.getAttribute('data-index'));await page.waitForTimeout(1900);assert.equal(Number(await promotion.getAttribute('data-index')),focusPausedIndex,'Autoplay stays paused while the carousel is focused');
 await page.keyboard.press('Space');await page.evaluate(()=>document.activeElement.blur());await page.waitForFunction(()=>document.querySelector('.af-promotion-carousel').dataset.paused==='true','Persistent keyboard pause remains active after focus leaves');
 const keyboardPausedIndex=Number(await promotion.getAttribute('data-index'));await page.waitForTimeout(1900);assert.equal(Number(await promotion.getAttribute('data-index')),keyboardPausedIndex,'Space toggles a persistent autoplay pause');
 await promotion.focus();await page.waitForFunction(()=>document.querySelector('.af-promotion-carousel').dataset.paused==='true');
 const beforeKeyboard=Number(await promotion.getAttribute('data-index'));await promotion.getByRole('button',{name:'Next Promotions'}).focus();await page.keyboard.press('ArrowRight');await page.waitForFunction(previous=>Number(document.querySelector('.af-promotion-carousel').dataset.index)!==previous,beforeKeyboard);assert.equal(Number(await promotion.getAttribute('data-index')),(beforeKeyboard+1)%6,'Arrow keys navigate promotions');
 await promotion.focus();await page.keyboard.press('Space');await page.evaluate(()=>document.activeElement.blur());await page.waitForFunction(()=>document.querySelector('.af-promotion-carousel').dataset.paused==='false');
 const beforeAutoplayResume=Number(await promotion.getAttribute('data-index'));await page.waitForFunction(previous=>Number(document.querySelector('.af-promotion-carousel').dataset.index)!==previous,beforeAutoplayResume,{timeout:4000});
 await page.locator('.af-header-action').last().getByRole('button').click();await page.getByRole('link',{name:'My Membership',exact:true}).waitFor();await page.keyboard.press('Escape');assert.equal(await page.locator('.af-popover').count(),0);
 await page.getByRole('button',{name:'Notifications, 2 unread'}).click();await page.getByRole('link',{name:'View all notifications'}).click();
 await page.getByRole('button',{name:'Mark all as read'}).click();await page.getByRole('button',{name:'Notifications, 0 unread'}).waitFor();
 await open('/store');await page.getByLabel('Product category',{exact:true}).selectOption('Home');await page.waitForFunction(()=>document.querySelectorAll('.af-product').length===2);assert.equal(await page.locator('.af-product').count(),2);
 await page.getByLabel('Sort products').selectOption('low');await page.waitForFunction(()=>document.querySelector('.af-product h3')?.textContent.includes('planter'));assert.match(await page.locator('.af-product h3').first().innerText(),/planter/);
 await page.getByLabel('Filter products').fill('no-such-product');await page.getByRole('heading',{name:'No matches yet'}).waitFor();
 await page.getByRole('button',{name:'Clear filters',exact:true}).click();await page.locator('.af-product').first().getByRole('button',{name:'Copy demo link'}).click();await page.getByRole('status').filter({hasText:'Copied to clipboard'}).waitFor();assert.match(await page.evaluate(()=>navigator.clipboard.readText()),/demo=1/);
 const toteCard=page.locator('.af-product').filter({hasText:'Everyday canvas tote'}).first();const cardWhatsApp=toteCard.getByRole('link',{name:'Share Everyday canvas tote on WhatsApp'});const cardShareUrl=new URL(await cardWhatsApp.getAttribute('href'));const cardShareText=cardShareUrl.searchParams.get('text');
 assert.equal(cardShareUrl.origin,'https://wa.me');assert.match(cardShareText,/Everyday canvas tote/);assert.match(cardShareText,/Sample price: ₹699/);assert.match(cardShareText,/not a verified offer/);assert.match(cardShareText,/demo=1/);
 await page.evaluate(()=>{Object.defineProperty(navigator,'share',{value:async data=>{window.qaShared=data;},configurable:true});});
 await toteCard.getByRole('button',{name:'Share on',exact:true}).click();
 assert.match(await page.evaluate(()=>window.qaShared.url),/demo=1/);
 await page.evaluate(()=>{Object.defineProperty(navigator,'share',{value:undefined,configurable:true});});
 await toteCard.getByRole('button',{name:'Share on',exact:true}).click();await page.getByRole('dialog').getByRole('link',{name:'Telegram'}).waitFor();
 const dialogWhatsApp=page.getByRole('dialog').getByRole('link',{name:'Share Everyday canvas tote on WhatsApp'});assert.match(new URL(await dialogWhatsApp.getAttribute('href')).searchParams.get('text'),/Demonstration link \(no live affiliate tracking\)/);await page.keyboard.press('Escape');
 await open('/converter');await page.getByLabel('Eligible Zaylo product URL').fill('https://unapproved.example/products/tote');await page.getByRole('button',{name:'Preview demo link'}).click();await page.getByRole('alert').filter({hasText:'not configured'}).waitFor();
 await page.getByRole('button',{name:'Everyday canvas tote →'}).click();await page.getByLabel('Demo link preview').waitFor();await page.keyboard.press('Escape');assert.equal(await page.locator('.af-list-row').count(),1);
 const converterWhatsApp=page.locator('.af-list-row').getByRole('link',{name:'Share Everyday canvas tote on WhatsApp'});assert.match(new URL(await converterWhatsApp.getAttribute('href')).searchParams.get('text'),/Sample price: ₹699/);
 const routes=['','store','converter','account','earnings','activity','flash-deals','most-shared','top-deals','traffic-sources','sale-calendar','link-shortener','marketing-tools','smart-affiliate','contests','telegram','instagram','learning','notifications','support'];
 for(const route of routes) {await open(route?'/'+route:'');assert.ok((await page.locator('.af-main').innerText()).length>200,route);}
 await page.setViewportSize({width:320,height:900});
 for(const route of routes) {await open(route?'/'+route:'');assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth>innerWidth),false,`Mobile route overflow: ${route}`);}
 const responsiveViewports=[[320,464],[320,568],[360,640],[375,667],[390,844],[414,896],[768,1024],[1024,768],[1280,800],[1440,900],[1920,1080],[568,320],[844,390]];
 const responsiveResults=[];
 const responsiveScreenshots=[];
 await page.emulateMedia({reducedMotion:'reduce'});
 for(const [width,height] of responsiveViewports) {
  await page.setViewportSize({width,height});await open('');
  const layout=await page.evaluate(()=>{
   const box=selector=>{const element=document.querySelector(selector);if(!element)return null;const rect=element.getBoundingClientRect();return {left:rect.left,top:rect.top,right:rect.right,bottom:rect.bottom,width:rect.width,height:rect.height,position:getComputedStyle(element).position};};
   const rail=box('.af-promotion-viewport');const active=document.querySelector('.af-campaign[aria-hidden="false"]');const activeRect=active?.getBoundingClientRect();
   const visibleSlides=[...document.querySelectorAll('.af-campaign')].filter(slide=>{const rect=slide.getBoundingClientRect();return rect.right>rail.left+1&&rect.left<rail.right-1;});
   const navItems=[...document.querySelectorAll('.af-bottom a')].map(item=>{const rect=item.getBoundingClientRect();return {left:rect.left,right:rect.right,width:rect.width,scrollWidth:item.scrollWidth,clientWidth:item.clientWidth};});
   const search=box('.af-search');const reminder=box('.af-verification-reminder');const header=box('.af-header');
   return {pageWidth:document.documentElement.scrollWidth,header,search,reminder,contentScroll:box('.af-dashboard-scroll'),bottomNav:box('.af-bottom'),searchPosition:getComputedStyle(document.querySelector('.af-search')).position,searchReminderOverlap:!!(search&&reminder&&search.left<reminder.right&&search.right>reminder.left&&search.top<reminder.bottom&&search.bottom>reminder.top),rail,activeCampaign:activeRect&&{left:activeRect.left,right:activeRect.right,fullyVisible:activeRect.left>=rail.left-1&&activeRect.right<=rail.right+1},visibleSlides:visibleSlides.length,navItems};
  });
  assert.equal(layout.pageWidth,width,`No page overflow at ${width}x${height}`);
  assert.equal(layout.searchPosition,'relative',`Search remains in header flow at ${width}x${height}`);
  assert.ok(layout.search.bottom<=layout.header.bottom+1,`Search stays within header at ${width}x${height}`);
  assert.equal(layout.searchReminderOverlap,false,`Search does not overlap verification reminder at ${width}x${height}`);
  if(width<480) {
   assert.ok(layout.activeCampaign?.fullyVisible,`Complete campaign slide fits its rail at ${width}x${height}`);
   assert.equal(layout.visibleSlides,1,`Only one campaign slide is visible below 480px at ${width}x${height}`);
   assert.equal(layout.bottomNav.position,'relative',`Bottom navigation remains in normal flow at ${width}x${height}`);
   assert.ok(layout.contentScroll.bottom<=layout.bottomNav.top+1,`Scrollable content ends above bottom navigation at ${width}x${height}`);
   assert.ok(layout.navItems.every(item=>item.scrollWidth<=item.clientWidth+1),`Bottom-nav labels fit at ${width}x${height}`);
   assert.ok(Math.max(...layout.navItems.map(item=>item.width))-Math.min(...layout.navItems.map(item=>item.width))<1,`Bottom-nav items are evenly distributed at ${width}x${height}`);
  }
  responsiveResults.push({width,height,scrollWidth:layout.pageWidth,searchPosition:layout.searchPosition,campaignFullyVisible:layout.activeCampaign?.fullyVisible??null,visibleSlides:layout.visibleSlides});
  if(width===320&&height===464) {const path=artifactPath('affiliate-after-320x464.png');await page.screenshot({path});responsiveScreenshots.push(path);}
 }
 await page.setViewportSize({width:320,height:464});await open('');
 await page.locator('.af-campaign[aria-hidden="false"]').evaluate(element=>{const scroll=document.querySelector('.af-dashboard-scroll');const nav=document.querySelector('.af-bottom').getBoundingClientRect();const needed=element.getBoundingClientRect().bottom-nav.top;if(needed>0)scroll.scrollBy(0,needed);});
 const campaignAfterScroll=await page.locator('.af-campaign[aria-hidden="false"]').boundingBox();const mobileHeader=await page.locator('.af-header').boundingBox();const mobileBottomNav=await page.locator('.af-bottom').boundingBox();
 assert.ok(campaignAfterScroll.y>=mobileHeader.y+mobileHeader.height-1&&campaignAfterScroll.y+campaignAfterScroll.height<=mobileBottomNav.y+1,'Campaign remains fully reachable between sticky header and bottom navigation after scrolling');
 const scrolledScreenshot=artifactPath('affiliate-after-320x464-scrolled.png');await page.screenshot({path:scrolledScreenshot});responsiveScreenshots.push(scrolledScreenshot);
 await page.getByRole('button',{name:'Notifications, 2 unread'}).click();await page.locator('.af-popover-notifications').waitFor();
 const notificationBounds=await page.locator('.af-popover-notifications').boundingBox();
 assert.ok(notificationBounds.x>=0&&notificationBounds.x+notificationBounds.width<=320,'Mobile notifications stay within viewport');
 await page.keyboard.press('Escape');
 await page.getByRole('button',{name:'Profile menu'}).click();await page.getByRole('link',{name:'My Account',exact:true}).waitFor();
 const profileBounds=await page.locator('.af-popover-profile').boundingBox();
 assert.ok(profileBounds.x>=0&&profileBounds.x+profileBounds.width<=320,'Mobile profile menu stays within viewport');
 await page.keyboard.press('Escape');
 await page.getByRole('button',{name:'Open navigation'}).click();await page.getByRole('dialog').waitFor();await page.keyboard.press('Escape');assert.equal(await page.getByRole('dialog').count(),0,'Mobile drawer closes with Escape');
 await page.locator('.af-bottom').getByRole('link',{name:'Store',exact:true}).click();await page.getByRole('heading',{name:'The Zaylo discovery store'}).waitFor();
 await page.setViewportSize({width:1440,height:1000});
 await page.emulateMedia({reducedMotion:'no-preference'});await open('');
 await page.mouse.move(0,0);const initialIndex=Number(await page.getByRole('region',{name:'Promotions',exact:true}).getAttribute('data-index'));
 await page.waitForFunction(previous=>Number(document.querySelector('.af-promotion-carousel').dataset.index)!==previous,initialIndex,{timeout:3500});
 assert.ok(Number(await page.getByRole('region',{name:'Promotions',exact:true}).getAttribute('data-index'))>0, '1.8-second promotion autoplay');
 await page.emulateMedia({reducedMotion:'reduce'});
 await open('/learning');await page.getByRole('button',{name:/What is ZayloPe/}).click();await page.getByRole('dialog').waitFor();await page.keyboard.press('Tab');assert.equal(await page.evaluate(()=>!!document.activeElement.closest('dialog')),true);await page.keyboard.press('Escape');
 await page.setViewportSize({width:390,height:844});await page.getByRole('button',{name:'Open navigation'}).click();await page.getByRole('dialog').getByRole('link',{name:'Zaylo Store',exact:true}).click();assert.equal(await page.getByRole('dialog').count(),0);await page.getByRole('heading',{name:'The Zaylo discovery store'}).waitFor();
 await page.setViewportSize({width:1440,height:1000});await page.locator('.af-header-action').last().getByRole('button').click();await page.getByRole('button',{name:'Sign Out',exact:true}).click();await page.waitForURL('**/login');await page.goBack();await page.waitForURL('**/login');
 for(const mode of ['none','verify','payment','restricted','account']) {state=mode;await page.goto(qaUrl('/affiliate/earnings'));await page.waitForURL(mode==='none'?'**/login':'**/register?step='+({verify:2,payment:3,restricted:4,account:1}[mode]));assert.equal(await page.locator('.af-main').count(),0);}
 state='active';membershipState='PENDING';await page.goto(qaUrl('/affiliate'));await page.waitForURL('**/register?step=4');assert.equal(await page.locator('.af-main').count(),0);membershipState='ACTIVE';
 state='active';failure=true;await page.goto(qaUrl('/affiliate'));await page.getByRole('heading',{name:'We couldn’t verify your membership'}).waitFor();failure=false;await page.getByRole('button',{name:'Retry',exact:true}).click();await page.locator('.af-main').waitFor();
 assert.ok(productionApiPaths.length>0,'Production bundle issues API requests to the configured Render host');
 assert.ok(productionApiPaths.every(path=>path.startsWith('/api/v1/')&&!path.includes('/api/v1/api/v1')),'API paths contain exactly one /api/v1 prefix');
 const touchContext=await browser.newContext({viewport:{width:393,height:852},isMobile:true,hasTouch:true,reducedMotion:'reduce'});const touchPage=await touchContext.newPage();
 await require('./support/production-fixture.cjs').serveProduction(touchPage,new URL(qaUrl()).origin);
 await touchPage.route('**/api/v1/**',route=>{const path=new URL(route.request().url()).pathname;if(path.endsWith('/auth/session')) return route.fulfill({json:{authenticated:true,identityAuthenticated:true,sessionScope:'AUTHENTICATED',fullName:'QA Member',canAccessDashboard:true,eligibleStep:'DASHBOARD'}});if(path.endsWith('/applicants/me/membership')) return route.fulfill({json:{membershipStatus:'ACTIVE',affiliateId:'QA-DEMO-MEMBER',applicantName:'QA Member'}});return route.fulfill({json:{}});});
 const touchErrors=[];touchPage.on('pageerror',error=>touchErrors.push(error.message));await touchPage.goto(qaUrl('/affiliate'));await touchPage.locator('.af-promotion-viewport').waitFor();
 const touchCarousel=touchPage.locator('.af-promotion-carousel');const touchStartIndex=Number(await touchCarousel.getAttribute('data-index'));const touchBox=await touchPage.locator('.af-promotion-viewport').boundingBox();const touchSession=await touchContext.newCDPSession(touchPage);
 await touchSession.send('Input.dispatchTouchEvent',{type:'touchStart',touchPoints:[{x:touchBox.x+touchBox.width*.7,y:touchBox.y+touchBox.height*.5}]});await touchSession.send('Input.dispatchTouchEvent',{type:'touchMove',touchPoints:[{x:touchBox.x+touchBox.width*.35,y:touchBox.y+touchBox.height*.5}]});await touchSession.send('Input.dispatchTouchEvent',{type:'touchEnd',touchPoints:[]});
 await touchPage.waitForFunction(previous=>Number(document.querySelector('.af-promotion-carousel').dataset.index)!==previous,touchStartIndex,{timeout:5000});assert.equal(Number(await touchCarousel.getAttribute('data-index')),(touchStartIndex+1)%6,'Mobile touch swipe advances one promotion');assert.deepEqual(touchErrors,[]);await touchContext.close();
 assert.deepEqual(errors,[]);fs.writeFileSync(artifactPath('affiliate-results.json'),JSON.stringify({passed:true,responsiveViewports,responsiveResults,routes:routes.length,screenshots,responsiveScreenshots,touchSwipe:'passed at 393x852',consoleErrors:errors,expectedConsoleErrors,fixture:'Controlled session/membership HTTP responses; no real OTP, payment or database requests'},null,2));
 console.log(JSON.stringify({passed:true,routes:routes.length,responsiveViewports:responsiveViewports.length,screenshots,responsiveScreenshots,consoleErrors:errors,expectedConsoleErrors}));await browser.close();
})().catch(err=>{console.error(err);process.exit(1);});
