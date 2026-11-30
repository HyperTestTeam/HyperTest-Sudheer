const path = require('node:path');
const { chromium } = require('playwright-core');
const { serveProduction } = require('./support/production-fixture.cjs');
const { qaUrl } = require('./support/runtime.cjs');
const launch = chromium.launch.bind(chromium);
chromium.launch = async (...args) => {
  const browser = await launch(...args);
  const createContext = browser.newContext.bind(browser);
  browser.newContext = async (...contextArgs) => {
    const context = await createContext(...contextArgs);
    const newPage = context.newPage.bind(context);
    context.newPage = async (...pageArgs) => {
      const page = await newPage(...pageArgs);
      await serveProduction(page, new URL(qaUrl()).origin);
      return page;
    };
    return context;
  };
  const createPage = browser.newPage.bind(browser);
  browser.newPage = async (...pageArgs) => {
    const page = await createPage(...pageArgs);
    await serveProduction(page, new URL(qaUrl()).origin);
    return page;
  };
  return browser;
};
const allowed = ['auth-login-cooldown-check.cjs', 'login-validation-check.cjs', 'identity-validation-check.cjs', 'footer-check.cjs'];
if (!allowed.includes(process.argv[2])) throw new Error('Choose an approved fixture-only QA script.');
require(path.resolve(__dirname, process.argv[2]));
