// Invoked by the isolated Java fixture. Secrets travel over private stdin only.
const fs=require('node:fs'),path=require('node:path'),assert=require('node:assert/strict');
const {chromium}=require('playwright-core');
const {serveProduction}=require('./support/production-fixture.cjs');
let phase='reading isolated test setup';
(async()=>{
  let raw='';for await(const chunk of process.stdin)raw+=chunk;const config=JSON.parse(raw);raw='';
  const browser=await chromium.launch({headless:true,executablePath:'C:/Program Files/Google/Chrome/Application/chrome.exe'});
  const output=path.resolve(process.env.ZAYLOPE_AUTH_HTTP_EVIDENCE || path.join(__dirname,'../../docs/audits/phase-b-http'));fs.mkdirSync(output,{recursive:true});
  const evidence=[],checks=[];const site='http://localhost:5173';
  const phrase='synthetic forest river unique phrase',changed='synthetic changed river unique phrase';
  try{
    phase='initial mobile OTP sign-in';
    const context=await browser.newContext({viewport:{width:1366,height:768},reducedMotion:'reduce'});const page=await context.newPage();
    await serveProduction(page,site,'../../artifacts/unified-auth-preview');
    await page.route('**/api/v1/**',async route=>{
      const request=route.request(),url=new URL(request.url());
      const response=await route.fetch({url:config.origin+url.pathname+url.search,headers:{...request.headers(),origin:site}});
      evidence.push({method:request.method(),path:url.pathname,status:response.status()});
      await route.fulfill({response});
    });
    await page.clock.install({time:new Date('2026-11-28T10:00:00Z')});
    const continueDialog=async()=>{await page.getByRole('dialog').waitFor();await page.getByRole('button',{name:'Continue',exact:true}).click();};
    const newPassword=async value=>{await page.locator('#new-password').fill(value);await page.locator('#confirm-password').fill(value);};
    // Actual randomly issued mobile login challenge, persisted metadata only, no OTP in storage.
    await page.addInitScript(data=>{if(!sessionStorage.getItem('qaChallengeSeeded')){sessionStorage.setItem('zaylopeLoginChallenge',JSON.stringify(data));sessionStorage.setItem('qaChallengeSeeded','true');}},{identifier:config.loginIdentifier,challengeId:config.loginData.challengeId,
      expiresAt:Date.parse(config.loginData.expiresAt),resendAvailableAt:Date.parse(config.loginData.resendAvailableAt),serverOffsetMs:0,maskedDestination:'Your verified email or mobile'});
    phase='initial login page and OTP input';
    await page.goto(site+'/login');await page.getByTestId('otp-code-input').fill(config.loginCode);
    phase='submit initial mobile OTP';
    await page.getByRole('button',{name:'Verify & Sign In',exact:true}).click();
    phase='initial post-OTP password setup route';
    await page.waitForURL('**/create-password');
    phase='initial password setup form';
    await page.locator('#new-password').waitFor();checks.push('Random mobile OTP accepted through actual controller and database, then private setup eligibility');
    assert.equal(await page.getByRole('button',{name:/skip|later|continue without password/i}).count(),0);
    await newPassword(phrase);await page.getByRole('button',{name:'Create password',exact:true}).click();await continueDialog();await page.waitForURL('**/register?step=3');
    checks.push('Verified mobile account must create a credential before backend-authorized onboarding');
    phase='existing OTP account variants';
    for(const target of config.otpCases||[]){
      await context.clearCookies();await page.goto(site+'/login');
      const meta={identifier:target.identifier,challengeId:target.data.challengeId,expiresAt:Date.parse(target.data.expiresAt),resendAt:Date.parse(target.data.resendAvailableAt),serverOffsetMs:0,maskedDestination:'Your verified email or mobile'};
      await page.evaluate(data=>sessionStorage.setItem('zaylopeLoginChallenge',JSON.stringify(data)),meta);await page.reload();
      await page.getByTestId('otp-code-input').waitFor();await page.setViewportSize({width:390,height:844});
      await page.screenshot({path:path.join(output,`otp-${target.create?'create-existing':target.configured?'sign-in-existing':'sign-in-no-password'}-mobile.png`),fullPage:true});await page.setViewportSize({width:1366,height:768});
      await page.getByTestId('otp-code-input').fill(target.code);await page.getByRole('button',{name:'Verify & Sign In',exact:true}).click();
      if(target.configured){
        await page.waitForURL('**/register?step=3');
        assert.equal(await page.locator('#new-password').count(),0);
        checks.push(target.create?'Existing recovery account with a credential does not prompt for replacement':'Existing credential continues without unnecessary creation');
      }else{
        await page.waitForURL('**/create-password');await page.locator('#new-password').waitFor();
        assert.equal(await page.getByRole('button',{name:/skip|later|continue without password/i}).count(),0);
        await newPassword('fixture first password for synthetic account');await page.getByRole('button',{name:'Create password',exact:true}).click();await continueDialog();await page.waitForURL('**/register?step=3');
        checks.push('Account without a credential is forced through setup after trusted OTP');
      }
    }
    // Another explicitly authenticated synthetic account for actual creation and rotation.
    phase='password creation and change';
    await context.clearCookies();await context.addCookies([{name:'TEST_SESSION',value:config.createCookie.split('=')[1],url:site,httpOnly:true,sameSite:'Lax'}]);
    await page.goto(site+'/create-password');await page.locator('#new-password').waitFor();await page.screenshot({path:path.join(output,'create-desktop.png'),fullPage:true});
    assert.equal(await page.evaluate(()=>document.documentElement.scrollHeight),768,'Normal creation fits desktop');
    await newPassword(phrase);await page.getByRole('button',{name:'Create password',exact:true}).click();await continueDialog();await page.waitForURL('**/register?step=3');checks.push('Creation commits the hash and retains the authorized session for status reconciliation through actual HTTP');
    await page.goto(site+'/change-password');await page.locator('#current-password').fill(phrase);await newPassword(changed);await page.getByRole('button',{name:'Update password',exact:true}).click();await continueDialog();await page.waitForURL('**/register?step=3');checks.push('Current-password verification, change and session rotation through actual HTTP');
    await context.clearCookies();await page.goto(site+'/login');await page.locator('#login-password').waitFor();
    await page.locator('#login-identifier').fill(config.createIdentifier);await page.locator('#login-password').fill(phrase);await page.getByRole('button',{name:'Log in',exact:true}).click();await page.getByRole('alert').waitFor();
    await page.locator('#login-password').fill(changed);await page.getByRole('button',{name:'Log in',exact:true}).click();await continueDialog();await page.waitForURL('**/register?step=3');checks.push('Old password rejected, changed password accepted by actual password login');
    // Recovery metadata from an actual request; secret code remains private memory only.
    phase='password recovery request, verification, reset and follow-up login';
    await context.clearCookies();await page.goto(site+'/forgot-password');
    await page.evaluate(meta=>{history.replaceState({usr:meta,key:'recovery-fixture'},'', '/forgot-password/verify');},
      {identifier:config.recoverIdentifier,challengeId:config.recoveryId,expiresAt:Date.parse(config.loginData.expiresAt),resendAt:Date.parse(config.loginData.resendAvailableAt)});
    await page.reload();await page.getByTestId('otp-code-input').fill(config.recoveryCode);await page.getByRole('button',{name:'Verify recovery code',exact:true}).click();await page.waitForURL('**/reset-password');
    await newPassword(phrase);await page.getByRole('button',{name:'Reset password',exact:true}).click();await continueDialog();await page.waitForURL('**/login');checks.push('Random email recovery OTP, HttpOnly reset authorization and committed reset return to login');
    await page.locator('#login-identifier').fill(config.recoverIdentifier);await page.locator('#login-password').fill(phrase);await page.getByRole('button',{name:'Log in',exact:true}).click();await continueDialog();await page.waitForURL('**/register?step=3');checks.push('Reset password accepted by actual password login');
    fs.writeFileSync(path.join(output,'results.json'),JSON.stringify({transport:'Chromium UI -> actual loopback Tomcat -> production controllers/services -> isolated MySQL',delivery:'DevelopmentOtpDelivery in-memory capture; console OTP output disabled; synthetic fixture only',checks,http:evidence.filter(e=>e.path.includes('password')||e.path.includes('/otp/')),secretsRecorded:false},null,2));
    console.log(JSON.stringify({passed:checks.length,requests:evidence.length,secretsRecorded:false}));
  }finally{await browser.close()}
})().catch(error=>{console.error(JSON.stringify({failure:'Real HTTP browser check failed',phase,errorType:error?.name||'Error',secretsRecorded:false}));process.exitCode=1});
