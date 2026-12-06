// Рисует PNG для make_icon.py: node render.js '<json>'
// json: { svg: [[svgPath, pngPath, size], ...], html: [[htmlPath, pngPath, width], ...] }
const { chromium } = require('playwright');
const fs = require('fs');
const path = require('path');

(async () => {
  const job = JSON.parse(process.argv[2]);
  const browser = await chromium.launch();
  for (const [src, out, size] of job.svg || []) {
    const page = await browser.newPage({ viewport: { width: size, height: size }, deviceScaleFactor: 1 });
    const data = fs.readFileSync(src).toString('base64');
    await page.setContent(`<body style="margin:0"><img src="data:image/svg+xml;base64,${data}" width="${size}" height="${size}" style="display:block"></body>`);
    await page.waitForLoadState('networkidle');
    fs.mkdirSync(path.dirname(out), { recursive: true });
    await page.screenshot({ path: out, omitBackground: false });
    await page.close();
  }
  for (const [src, out, width] of job.html || []) {
    const page = await browser.newPage({ viewport: { width, height: 800 }, deviceScaleFactor: 1 });
    await page.goto('file://' + src);
    await page.waitForLoadState('networkidle');
    await page.screenshot({ path: out, fullPage: true });
    await page.close();
  }
  await browser.close();
})();
