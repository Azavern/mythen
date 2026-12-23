// Optional smoke test. Run preview.mjs first and supply Playwright and Edge locally.
const assert = require("node:assert/strict");
const path = require("node:path");
const { pathToFileURL } = require("node:url");
const { chromium } = require("playwright");

async function check() {
  const browser = await chromium.launch({
    channel: "msedge",
    headless: true,
    args: ["--disable-background-networking", "--disable-sync"]
  });
  try {
    const page = await browser.newPage({
      viewport: { width: 390, height: 820 },
      locale: "en-US",
      offline: true
    });
    const errors = [];
    page.on("pageerror", error => errors.push(error.message));
    page.setDefaultTimeout(5000);
    await page.goto(pathToFileURL(path.join(__dirname, "preview/index.html")).href);
    await page.locator("#workspace").waitFor();
    const effects = () => page.locator("#events li").evaluateAll(items =>
      items.map(({ dataset }) => [dataset.session, dataset.kind]));
    const selected = () => page.locator('#tabs [aria-pressed=true]').getAttribute("data-session");
    const tab = id => page.click('#tabs [data-session="' + id + '"]');
    const marker = "<em>test</em>";
    assert.equal(await selected(), "B1");
    await page.fill("#draft", marker);
    await page.click("#send");
    assert.deepEqual(await effects(), [["B1", "send"]]);
    assert((await page.textContent("#output")).includes(marker));
    assert.equal(await page.locator("#output em").count(), 0);
    await page.fill("#draft", "hello");
    await page.click("#preview");
    await page.click("#request");
    await page.setViewportSize({ width: 820, height: 390 });
    await page.click("#cancel");
    assert.equal(await page.inputValue("#draft"), "hello");
    assert.equal(await page.evaluate(() => document.activeElement.id), "draft");
    assert.equal(await selected(), "B1");
    assert.deepEqual(await effects(), [["B1", "send"]]);
    await page.click("#request");
    assert.equal(await selected(), "A2");
    assert.equal(await page.isEnabled("#deny"), true);
    await page.click("#deny");
    const expected = [["B1", "send"], ["A2", "deny"]];
    assert.deepEqual(await effects(), expected);
    await tab("A1");
    await page.click("#prepare");
    await page.click("#cancelSetup");
    await page.click("#prepare");
    await page.click("#approveSetup");
    expected.push(["A1", "setup"]);
    assert.deepEqual(await effects(), expected);
    await page.click("#prepare");
    await page.click("#link");
    await page.click("#mismatch");
    assert.equal(await page.isVisible("#session"), false);
    await page.click("#verify");
    assert.equal(await page.isVisible("#session"), true);
    assert.equal(await page.isVisible("#setup"), false);
    await page.click("#request");
    await tab("A2");
    assert.equal(await page.isVisible("#approval"), true);
    await page.click("#lock");
    assert.equal(await page.isVisible("#workspace"), false);
    assert.deepEqual(await effects(), []);
    await page.click("#unlock");
    assert.equal(await page.isVisible("#approval"), false);
    assert.deepEqual(await effects(), expected);
    await page.click("#language");
    assert.equal(await page.evaluate(() => document.documentElement.lang), "id");
    await tab("B1");
    assert.equal(await page.inputValue("#draft"), "hello");
    await page.setViewportSize({ width: 320, height: 720 });
    await page.evaluate(() => { document.documentElement.style.fontSize = "200%"; });
    assert(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth));
    await page.click("#preview");
    await page.click("#confirm");
    expected.push(["B1", "send"]);
    assert.deepEqual(await effects(), expected);
    assert.equal(await page.inputValue("#draft"), "hello");
    assert.deepEqual(errors, []);
    console.log("Offline UI checks passed, Edge " + browser.version());
  } finally {
    await browser.close();
  }
}

check().catch(error => {
  console.error(error.message);
  process.exitCode = 1;
});
