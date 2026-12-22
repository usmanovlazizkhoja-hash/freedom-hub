// Walks through the page like a person and writes what it copied: node test.js PAGE OUTPUT_FOLDER
const { chromium } = require("playwright");
const { createHash } = require("crypto");
const fs = require("fs"), assert = require("assert");
(async () => {
  const [page_, out] = process.argv.slice(2);
  const browser = await chromium.launch();
  const context = await browser.newContext({ viewport: { width: 1000, height: 900 } });
  await context.grantPermissions(["clipboard-read"]);
  const page = await context.newPage();
  const errors = [];
  page.on("pageerror", e => errors.push(String(e)));
  page.on("request", r => { if (!/^(file|blob):/.test(r.url())) errors.push("request " + r.url()) });
  await page.goto("file://" + page_);
  await page.click("#copy");
  const script = await page.evaluate(() => navigator.clipboard.readText());
  const [file] = await Promise.all([page.waitForEvent("download"), page.click("#save")]);
  assert.equal(file.suggestedFilename(), "freedom-hub-server.sh");
  assert.equal(fs.readFileSync(await file.path(), "utf8"), script);
  for (const bad of ["192.168.1.5", "10.0.0.1", "300.1.1.1", "5.75.200"]) {
    await page.fill("#ip", bad);
    assert(await page.isHidden("#ready"), bad);
  }
  await page.fill("#ip", "5.75.200.10");
  await page.click("#code");
  const link = await page.evaluate(() => navigator.clipboard.readText());
  const url = new URL(link), key = url.searchParams.get("key");
  assert.equal(url.searchParams.get("host"), "5.75.200.10");
  assert(script.startsWith("#!/bin/bash\n") && !script.includes(key) && !script.includes("@USERS@"));
  assert(script.includes("'me:" + createHash("sha256").update(key).digest("hex") + "'"));
  await page.click("#probe");
  const probe = await page.evaluate(() => navigator.clipboard.readText());
  const sum = text => createHash("sha256").update(text).digest("hex");
  assert.equal(probe, "https://5.75.200.10/" + sum("probe:" + sum(key)).slice(0, 24));
  await page.screenshot({ path: out + "/page.png", fullPage: true });
  await page.locator("#qr").screenshot({ path: out + "/qr.png" });
  await page.reload();
  await page.click("#code");
  assert.equal(await page.evaluate(() => navigator.clipboard.readText()), link, "the key must survive closing the page");
  assert.deepEqual(errors, []);
  fs.writeFileSync(out + "/install.sh", script);
  fs.writeFileSync(out + "/link.txt", link);
  fs.writeFileSync(out + "/probe.txt", probe);
  await browser.close();
  console.log("page works");
})().catch(e => { console.error(e); process.exit(1) });
