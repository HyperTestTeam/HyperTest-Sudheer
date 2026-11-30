const fs = require('node:fs');
const path = require('node:path');
// Makes existing fixture-based QA scripts work against dist without a network server.
async function serveProduction(page, origin = 'http://localhost:5173', distDirectory = '../../dist') {
  await page.route('**/*', async route => {
    const url = new URL(route.request().url());
    if (url.pathname.startsWith('/api/v1/')) return route.fallback();
    if (url.origin !== origin) return route.fulfill({body:'',contentType:'text/plain'});
    const root = path.resolve(__dirname, distDirectory);
    let file = path.resolve(root, '.' + decodeURIComponent(url.pathname));
    if (file !== root && !file.startsWith(root + path.sep)) return route.fulfill({status:404,body:''});
    if (!fs.existsSync(file) || fs.statSync(file).isDirectory()) file = path.join(root, 'index.html');
    const mime = {'.js':'application/javascript','.css':'text/css','.svg':'image/svg+xml','.webp':'image/webp','.png':'image/png','.html':'text/html'};
    return route.fulfill({body:fs.readFileSync(file),contentType:mime[path.extname(file)] || 'application/octet-stream'});
  });
}
module.exports = { serveProduction };
