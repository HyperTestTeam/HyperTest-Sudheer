const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { chromium } = require('playwright-core');
const { browserExecutable } = require('./support/runtime.cjs');
const { serveProduction } = require('./support/production-fixture.cjs');
(async()=>{
  const browser = await chromium.launch({headless:true,executablePath:browserExecutable()});
  const checks=[]; const output=path.resolve(process.env.ZAYLOPE_PASSWORD_CREATION_EVIDENCE || path.join(__dirname,'../../docs/audits/phase-b-screenshots/creation')); fs.mkdirSync(output,{recursive:true});
  try {
    const context=await browser.newContext({viewport:{width:1366,height:1000},reducedMotion:'reduce'});
    const page=await context.newPage(); await serveProduction(page,'http://localhost:5173',process.env.ZAYLOPE_AUTH_PREVIEW_BUNDLE || '../artifacts/unified-auth-preview'); await page.clock.install();
    const errors=[]; page.on('pageerror',e=>errors.push(e.message));
    let configured=false, recent=true, mode='success', destination='PAYMENT', submissions=0, statusMode='ok';
    await page.route('**/api/v1/**',async route=>{
      const url=new URL(route.request().url()); const suffix=url.pathname;
      if(suffix.endsWith('/password/status')) {
        if(statusMode==='error')return route.fulfill({status:503,json:{}});
        if(statusMode==='unauthorized')return route.fulfill({status:401,json:{}});
        const now=Date.now(); return route.fulfill({json:{configured,recentAuthentication:recent,serverTime:new Date(now).toISOString(),recentAuthenticationExpiresAt:new Date(now+300000).toISOString(),eligibleStep:destination}});
      }
      if(suffix.endsWith('/me/password')) {
        submissions++; assert.deepEqual(Object.keys(route.request().postDataJSON()),['password']);
        if(mode==='delayed')await new Promise(resolve=>setTimeout(resolve,350));
        if(mode==='compromised')return route.fulfill({status:400,json:{code:'PASSWORD_COMPROMISED'}});
        if(mode==='outage')return route.fulfill({status:503,json:{code:'PASSWORD_SCREENING_UNAVAILABLE'}});
        if(mode==='stale')return route.fulfill({status:428,json:{code:'RECENT_AUTHENTICATION_REQUIRED'}});
        if(mode==='malformed')return route.fulfill({json:{created:false}});
        return route.fulfill({status:201,json:{created:true,configured:true,eligibleStep:destination}});
      }
      if(suffix.endsWith('/auth/session'))return route.fulfill({json:{authenticated:true,identityAuthenticated:true,sessionScope:'AUTHENTICATED',eligibleStep:destination,canAccessDashboard:false}});
      return route.fulfill({json:{}});
    });
    const open=async()=>{await page.goto('http://localhost:5173/create-password');await page.getByRole('heading',{name:'Create your password'}).waitFor();};
    const fill=async()=>{await page.locator('#new-password').fill('fixture unique green river phrase');await page.locator('#confirm-password').fill('fixture unique green river phrase');};
    const submit=()=>page.getByRole('button',{name:'Create password',exact:true}).click();
    await open(); await page.locator('#new-password').waitFor();
    assert.equal(await page.getByRole('button', { name: /skip|later|continue without password/i }).count(), 0);
    for(const width of [320,375,390,768,1024,1366,1920]) {
      await page.setViewportSize({width,height:width<768?844:1000});
      assert.ok(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth));
      const toggle=await page.getByRole('button',{name:'Show password',exact:true}).boundingBox();assert.ok(toggle.width>=44&&toggle.height>=44);
      await page.screenshot({path:path.join(output,`create-password-${width}.png`),fullPage:true});
    }
    checks.push('Seven responsive widths: no horizontal overflow; 44px visibility targets; actual screenshots');
    await page.getByRole('button',{name:'Show password',exact:true}).click();assert.equal(await page.locator('#new-password').getAttribute('type'),'text');
    await page.getByRole('button',{name:'Hide password',exact:true}).click();assert.equal(await page.locator('#new-password').getAttribute('type'),'password');
    await page.locator('#new-password').fill('short77');await page.locator('#new-password').blur();assert.ok(await page.getByText('Use 8–128 characters.',{exact:true}).isVisible());
    await page.locator('#new-password').fill('password');
    assert.ok(await page.getByText('Meets the basic length requirement. A longer, unique passphrase is recommended.',{exact:true}).isVisible());
    await page.locator('#new-password').fill('eight888');assert.ok(await page.getByText('Meets the basic length requirement. A longer, unique passphrase is recommended.',{exact:true}).isVisible());
    await fill();await page.locator('#confirm-password').fill('different');assert.ok(await page.getByText("Passwords don't match.").isVisible());assert.ok(await page.getByRole('button',{name:'Create password',exact:true}).isDisabled());
    await fill();assert.ok(await page.getByText('Passwords match.').isVisible());checks.push('Visibility, length boundary, server-authoritative common-password screening, mismatch and normalized matching feedback');
    for(const [testMode, message] of [['compromised','Choose a less common password.'],['outage','Security screening is unavailable.'],['malformed','Password setup was not completed. Please try again.']]) {
      mode=testMode;const responsePromise=page.waitForResponse(response=>response.url().endsWith('/applicants/me/password')&&response.request().method()==='POST');await submit();const response=await responsePromise;try{await page.getByText(message,{exact:false}).waitFor({timeout:5000});}catch(failure){console.error(`Unexpected ${testMode} UI:`,await page.locator('body').innerText());throw failure;}assert.ok(response.status()>=400||testMode==='malformed');assert.equal(await page.getByRole('dialog').count(),0);
    }
    checks.push('Compromised password, screening outage and malformed success never show success');
    mode='delayed';const before=submissions;await submit();await page.locator('form').dispatchEvent('submit');
    await page.getByRole('dialog').waitFor();assert.equal(submissions,before+1);
    assert.equal(await page.locator('#new-password').count(),0);assert.ok(await page.getByRole('dialog').getByText('You can now sign in using your password, OTP or Google.').isVisible());
    await page.setViewportSize({width:390,height:844});await page.screenshot({path:path.join(output,'password-success-390.png'),fullPage:true});
    await page.setViewportSize({width:1366,height:1000});await page.screenshot({path:path.join(output,'password-success-1366.png'),fullPage:true});
    const dialogBox=await page.getByRole('dialog').boundingBox();assert.ok(Math.abs(dialogBox.x+dialogBox.width/2-683)<2);assert.ok(Math.abs(dialogBox.y+dialogBox.height/2-500)<2);
    assert.ok(await page.evaluate(()=>document.querySelector('dialog').contains(document.activeElement)));
    await page.keyboard.press('Tab');assert.ok(await page.evaluate(()=>document.querySelector('dialog').contains(document.activeElement)));
    await page.clock.fastForward(1299);assert.ok(page.url().endsWith('/create-password'));await page.clock.fastForward(1);await page.waitForURL(/\/register/);
    checks.push('One POST on duplicate submit; committed success clears fields, traps focus and continues at 1300ms');
    mode='success';await open();await fill();await submit();await page.getByRole('dialog').waitFor();await page.getByRole('button',{name:'Continue',exact:true}).click();await page.waitForURL(/\/register/);checks.push('Manual success continuation uses current backend onboarding destination');
    configured=true;await page.goto('http://localhost:5173/create-password');await page.waitForURL(/\/register/);configured=false;checks.push('Existing credentials bypass unnecessary password creation');
    recent=false;await open();await page.getByRole('button',{name:'Sign out and authenticate again'}).waitFor();assert.equal(await page.locator('#new-password').count(),0);recent=true;checks.push('Stale authentication cannot submit');
    await open();await fill();await page.reload();await page.locator('#new-password').waitFor();assert.equal(await page.locator('#new-password').inputValue(),'');
    assert.equal(await page.evaluate(()=>JSON.stringify({...localStorage,...sessionStorage}).includes('fixture unique green river phrase')),false);checks.push('Refresh clears secrets; browser storage contains no password');
    statusMode='error';await open();await page.getByRole('button',{name:'Retry password status'}).waitFor();assert.equal(await page.locator('#new-password').count(),0);assert.equal(await page.getByRole('button',{name:/skip|later|continue without password/i}).count(),0);checks.push('Status API outage blocks setup and offers retry only');
    statusMode='ok';await open();await fill();mode='stale';await submit();await page.getByRole('button',{name:'Sign out and authenticate again'}).waitFor();assert.equal(await page.locator('#new-password').count(),0);checks.push('Backend recent-authentication rejection removes credential form');
    await open();await page.locator('#new-password').waitFor();await page.clock.fastForward(300001);await page.getByRole('button',{name:'Sign out and authenticate again'}).waitFor();checks.push('Five-minute deadline disables credential form without refresh');
    mode='success';await page.goto('http://localhost:5173/');await open();await page.goBack();await page.goForward();await page.locator('#new-password').waitFor();assert.equal(await page.locator('#new-password').inputValue(),'');checks.push('Back/forward navigation rechecks status and clears secrets');
    await fill();await submit();await page.getByRole('dialog').waitFor();await page.keyboard.press('Escape');await page.waitForURL(/\/register/);checks.push('Escape on native success dialog continues safely');
    const production=await context.newPage();await serveProduction(production);await production.goto('http://localhost:5173/create-password');assert.equal(await production.getByRole('heading',{name:'Create your password'}).count(),0);await production.close();checks.push('Default production bundle does not expose password setup route');
    assert.deepEqual(errors,[]);
    fs.writeFileSync(path.join(output,'results.json'),JSON.stringify({checks,api:'mocked; no live credential submission',screenshots:'actual Chromium rendering'},null,2));console.log(JSON.stringify({passed:checks.length,checks},null,2));
  }finally{await browser.close();}
})().catch(e=>{console.error(e);process.exitCode=1;});
