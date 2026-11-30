const assert=require('node:assert/strict');
const fs=require('node:fs');const path=require('node:path');
const {chromium}=require('playwright-core');
const {browserExecutable}=require('./support/runtime.cjs');
const {serveProduction}=require('./support/production-fixture.cjs');
(async()=>{
  const browser=await chromium.launch({headless:true,executablePath:browserExecutable()});
  const checks=[];const output=path.resolve(process.env.ZAYLOPE_PASSWORD_LOGIN_EVIDENCE || path.join(__dirname,'../../docs/audits/phase-b-screenshots/login'));fs.mkdirSync(output,{recursive:true});
  try{
    const context=await browser.newContext({viewport:{width:1366,height:1000},reducedMotion:'reduce'});
    await context.addInitScript(()=>{
      let callback;window.google={accounts:{id:{initialize:options=>{callback=options.callback;},renderButton:container=>{
        const button=document.createElement('button');button.type='button';button.textContent='Continue with Google';button.style.cssText='height:44px;width:100%;background:white;border:1px solid #dadce0;border-radius:4px;color:#333;font:500 14px Arial;';
        button.onclick=()=>callback({credential:'fixture-google-token'});container.appendChild(button);
      },cancel:()=>{},disableAutoSelect:()=>{}}}};
    });
    const page=await context.newPage();await serveProduction(page,'http://localhost:5173',process.env.ZAYLOPE_AUTH_PREVIEW_BUNDLE || '../artifacts/unified-auth-preview');await page.clock.install();
    const errors=[];page.on('pageerror',error=>errors.push(error.message));
    let authenticated=false,mode='wrong',destination='PAYMENT',configured=true,passwordRequests=0,otpRequests=0,statusRequests=0;
    await page.route('**/api/v1/**',async route=>{
      const pathname=new URL(route.request().url()).pathname;
      if(pathname.endsWith('/auth/session'))return route.fulfill({json:{authenticated,identityAuthenticated:authenticated,sessionState:authenticated?'ACTIVE':'NONE',sessionScope:authenticated?'AUTHENTICATED':null,eligibleStep:destination,canAccessDashboard:authenticated&&destination==='DASHBOARD'}});
      if(pathname.endsWith('/auth/password/login')){
        passwordRequests++;assert.deepEqual(Object.keys(route.request().postDataJSON()).sort(),['identifier','password']);
        if(mode==='delayed')await new Promise(resolve=>setTimeout(resolve,350));
        if(mode==='wrong')return route.fulfill({status:401,json:{code:'INVALID_CREDENTIALS'}});
        if(mode==='restricted')return route.fulfill({status:403,json:{code:'ACCOUNT_RESTRICTED'}});
        if(mode==='outage')return route.fulfill({status:503,json:{}});
        if(mode==='malformed')return route.fulfill({json:{authenticated:false}});
        if(mode==='throttle'){const now=Date.now()+120000;return route.fulfill({status:429,json:{code:'PASSWORD_LOGIN_THROTTLED',serverTime:new Date(now).toISOString(),retryAvailableAt:new Date(now+10000).toISOString()}});}
        authenticated=true;return route.fulfill({json:{authenticated:true,sessionScope:'AUTHENTICATED',eligibleStep:destination}});
      }
      if(pathname.endsWith('/password/status')){statusRequests++;const now=Date.now();return route.fulfill({json:{configured,recentAuthentication:true,serverTime:new Date(now).toISOString(),recentAuthenticationExpiresAt:new Date(now+300000).toISOString(),eligibleStep:destination}});}
      if(pathname.endsWith('/otp/request')){otpRequests++;const now=Date.now();return route.fulfill({json:{accepted:true,challengeId:'fixture-login-'+otpRequests,serverTime:new Date(now).toISOString(),expiresAt:new Date(now+300000).toISOString(),resendAvailableAt:new Date(now+30000).toISOString(),message:'Check your verified contact.'}});}
      if(pathname.endsWith('/otp/verify')){authenticated=true;return route.fulfill({json:{authenticated:true,sessionScope:'AUTHENTICATED',eligibleStep:destination}});}
      if(pathname.endsWith('/auth/google')){authenticated=true;return route.fulfill({json:{status:'AUTHENTICATED',eligibleStep:destination}});}
      if(pathname.endsWith('/membership'))return route.fulfill({json:{membershipStatus:'ACTIVE',affiliateId:'QA-PHASE4',applicantName:'QA Member'}});
      if(pathname.endsWith('/auth/logout')){authenticated=false;return route.fulfill({status:204,body:''});}
      return route.fulfill({json:{}});
    });
    const open=async()=>{authenticated=false;await page.goto('http://localhost:5173/login');await page.locator('#login-password').waitFor();assert.equal(await page.getByRole('button',{name:'Password',exact:true}).getAttribute('aria-pressed'),'true');};
    const fill=async()=>{await page.locator('#login-identifier').fill('Owner@example.dev');await page.locator('#login-password').fill('fixture unique river phrase');};
    const submit=()=>page.getByRole('button',{name:'Log in',exact:true}).click();
    await open();
    for(const width of [320,360,390,414,768,1024,1366]){
      await page.setViewportSize({width,height:width===1366?768:width<768?844:1000});assert.ok(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth));
      const card=await page.locator('.zp-auth-card-credential').boundingBox();assert.ok(card.width<=460);
      if(width<=540)assert.equal(await page.locator('.zp-auth-card-credential').evaluate(element=>getComputedStyle(element).paddingLeft),'20px');
      assert.equal(await page.locator('#login-identifier').evaluate(element=>element.closest('.zp-input-wrapper').getBoundingClientRect().height),48);
      assert.equal((await page.getByRole('button',{name:'Log in',exact:true}).boundingBox()).height,48);
      const box=await page.getByRole('button',{name:'Show password',exact:true}).boundingBox();assert.ok(box.width>=44&&box.height>=44);
      await page.screenshot({path:path.join(output,`password-login-${width}.png`),fullPage:true});
    }
    checks.push('Seven viewport widths have no horizontal overflow and 44px visibility controls');
    await page.locator('#login-identifier').fill('Owner@example.dev');await page.getByRole('button',{name:'OTP',exact:true}).click();
    await page.setViewportSize({width:390,height:844});await page.screenshot({path:path.join(output,'otp-login-390.png'),fullPage:true});
    await page.setViewportSize({width:1366,height:768});await page.screenshot({path:path.join(output,'otp-login-1366.png'),fullPage:true});
    await page.setViewportSize({width:1366,height:1000});
    assert.equal(await page.locator('#login-identifier').inputValue(),'Owner@example.dev');assert.equal(otpRequests,0);assert.equal(await page.locator('#login-password').count(),0);
    await page.getByRole('button',{name:'Password',exact:true}).click();assert.equal(otpRequests,0);assert.equal(await page.locator('#login-identifier').inputValue(),'Owner@example.dev');
    assert.equal(await page.locator('#login-password').getAttribute('autocomplete'),'current-password');assert.equal(await page.locator('#login-identifier').getAttribute('autocomplete'),'username');
    assert.equal(await page.getByText(/Code expires in|Resend in/).count(),0);assert.equal(await page.getByRole('link',{name:'Forgot password?',exact:true}).count(),1);
    checks.push('Method switching preserves identifier, sends no OTP, and password form has autofill attributes and no OTP countdown');
    await submit();assert.ok(await page.getByText('Enter your password.',{exact:true}).first().isVisible());assert.equal(passwordRequests,0);
    await page.locator('#login-identifier').fill('invalid');await page.locator('#login-password').fill('fixture unique phrase');await submit();assert.equal(passwordRequests,0);
    await fill();await page.getByRole('button',{name:'Show password',exact:true}).click();assert.equal(await page.locator('#login-password').getAttribute('type'),'text');
    await page.getByRole('button',{name:'Hide password',exact:true}).click();assert.equal(await page.locator('#login-password').getAttribute('type'),'password');checks.push('Empty validation and accessible visibility toggle');
    for(const failure of ['wrong','outage','malformed','restricted']){mode=failure;await submit();await page.getByRole('alert').first().waitFor();assert.equal(await page.getByRole('dialog').count(),0);assert.ok(await page.getByRole('button',{name:'Log in',exact:true}).isEnabled());if(failure==='restricted')assert.ok(await page.getByText('This account is restricted. Contact support for help.',{exact:true}).isVisible());}
    checks.push('Invalid credentials, service failure and malformed 200 never show success; retry remains available');
    mode='throttle';await submit();await page.getByText('Too many sign-in attempts. Try again later or use a verification code.',{exact:true}).waitFor();assert.ok(await page.getByRole('button',{name:'Log in',exact:true}).isDisabled());
    await page.getByRole('button',{name:'OTP',exact:true}).click();await page.getByRole('button',{name:'Password',exact:true}).click();assert.ok(await page.getByRole('button',{name:'Log in',exact:true}).isDisabled());
    await page.clock.fastForward(10001);assert.ok(await page.getByRole('button',{name:'Log in',exact:true}).isEnabled());checks.push('Server retry deadline survives tab switching and expires with clock offset accounted for');
    await fill();mode='delayed';const before=passwordRequests;await page.clock.pauseAt(new Date(await page.evaluate(()=>Date.now()+100)));await submit();await page.locator('form').dispatchEvent('submit');await page.getByRole('dialog').waitFor();assert.equal(passwordRequests,before+1);
    await page.setViewportSize({width:390,height:844});await page.screenshot({path:path.join(output,'login-success-390.png'),fullPage:true});
    await page.setViewportSize({width:1366,height:1000});await page.screenshot({path:path.join(output,'login-success-1366.png'),fullPage:true});
    assert.ok(await page.getByRole('dialog').getByText('Welcome back to ZayloPe.',{exact:true}).isVisible());assert.equal(await page.locator('#login-password').inputValue(),'');
    await page.clock.fastForward(1299);assert.ok(page.url().endsWith('/login'));await page.clock.fastForward(1);await page.clock.resume();await page.waitForURL('**/register?step=3');checks.push('Slow request prevents duplicates; success clears password and continues exactly at 1300ms to onboarding');
    destination='DASHBOARD';await open();await fill();mode='success';await submit();await page.getByRole('dialog').waitFor();await page.getByRole('button',{name:'Continue',exact:true}).click();await page.waitForURL('**/affiliate');checks.push('Active membership reaches affiliate dashboard with immediate Continue');
    destination='PAYMENT_STATUS';await open();await fill();await submit();await page.getByRole('dialog').waitFor();await page.keyboard.press('Escape');await page.waitForURL('**/register?step=4');checks.push('Pending payment uses existing status route; Escape continues safely');
    await open();await fill();await page.reload();await page.locator('#login-identifier').waitFor();
    assert.equal(await page.evaluate(()=>JSON.stringify({...localStorage,...sessionStorage}).includes('fixture unique river phrase')),false);checks.push('Refresh clears password and no password is stored in browser storage');
    destination='PAYMENT';configured=false;authenticated=false;await page.goto('http://localhost:5173/login');await page.locator('#login-identifier').fill('Owner@example.dev');await page.getByRole('button',{name:'OTP',exact:true}).click();await page.getByRole('button',{name:'Send OTP',exact:true}).click();await page.getByTestId('otp-code-input').fill('123456');
    await page.getByRole('button',{name:'Verify & Sign In',exact:true}).click();await page.waitForURL('**/create-password');await page.locator('#new-password').waitFor();assert.equal(await page.getByRole('button',{name:/skip|later|continue without password/i}).count(),0);checks.push('Trusted OTP login without credentials is routed directly to required password setup');
    configured=true;authenticated=false;await page.goto('http://localhost:5173/login');await page.getByRole('button',{name:'Continue with Google',exact:true}).click();await page.waitForURL('**/register?step=3');assert.ok(statusRequests>=2);checks.push('Existing Google callback and authenticated status skip configured password setup');
    authenticated=false;await page.goto('http://localhost:5173/login');await page.locator('#login-identifier').fill('Owner@example.dev');await page.getByRole('button',{name:'OTP',exact:true}).click();await page.getByRole('button',{name:'Send OTP',exact:true}).click();await page.getByTestId('otp-code-input').waitFor();const sent=otpRequests;
    await page.getByRole('button',{name:'Login with password',exact:true}).click();await page.locator('#login-password').waitFor();assert.equal(await page.locator('#login-identifier').inputValue(),'Owner@example.dev');assert.equal(otpRequests,sent);assert.equal(await page.getByText(/Code expires in/).count(),0);checks.push('Issued OTP can switch directly to password without sending another code or showing countdown');
    await open();await fill();await page.goto('http://localhost:5173/');await page.goBack();await page.locator('#login-identifier').waitFor();assert.equal(await page.evaluate(()=>JSON.stringify({...localStorage,...sessionStorage}).includes('fixture unique river phrase')),false);checks.push('Back navigation does not restore password');
    await page.getByRole('button',{name:'Unfinished registration? Recover access',exact:true}).click();assert.equal(await page.locator('#login-password').count(),0);await page.getByRole('button',{name:'Get recovery code',exact:true}).waitFor();checks.push('Existing unfinished-registration recovery is retained');
    const production=await context.newPage();await serveProduction(production);await production.goto('http://localhost:5173/login');await production.locator('#login-identifier').waitFor();assert.equal(await production.locator('#login-password').count(),0);assert.equal(await production.getByRole('button',{name:'Login with password',exact:true}).count(),0);await production.close();checks.push('Normal production bundle exposes OTP/Google only');
    assert.deepEqual(errors,[]);fs.writeFileSync(path.join(output,'results.json'),JSON.stringify({checks,api:'mocked',google:'SDK render/callback test double; no provider authentication',screenshots:'actual Chromium app rendering; SDK button is a fixture'},null,2));console.log(JSON.stringify({passed:checks.length,checks},null,2));
  }finally{await browser.close();}
})().catch(error=>{console.error(error);process.exitCode=1;});
