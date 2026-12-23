import { cpSync, mkdirSync, readFileSync, writeFileSync } from "node:fs";

const here = name => new URL(name, import.meta.url);
const sample = JSON.parse(readFileSync(here("../../tests/fixtures/switch_during_paste.json"), "utf8"));
const page = readFileSync(here("web/index.html"), "utf8");
mkdirSync(here("preview/"), { recursive: true });
cpSync(here("web/"), here("preview/"), { recursive: true });
writeFileSync(here("preview/sample.js"), "globalThis.trialFixture = " + JSON.stringify(sample) + ";\n");
writeFileSync(here("preview/index.html"), page.replace("<!-- sample -->", '<script src="sample.js" defer></script>'));
console.log("Open trials/tauri/preview/index.html in a local browser. Fixture " + sample.revision);
