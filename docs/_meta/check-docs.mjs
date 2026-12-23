import { readdirSync, readFileSync, existsSync } from "node:fs";
import { dirname, join, relative, resolve, sep } from "node:path";
import { fileURLToPath } from "node:url";

const root = fileURLToPath(new URL("../../", import.meta.url));
const docs = new Map();
const errors = [];
const check = (ok, message) => { if (!ok) errors.push(message); };
const localPath = path => relative(root, path).split(sep).join("/");

function collect(folder) {
  for (const item of readdirSync(folder, { withFileTypes: true })) {
    const file = join(folder, item.name);
    if (item.isDirectory() && (folder !== root || item.name === "docs")) collect(file);
    if (item.isFile() && item.name.endsWith(".md")) {
      docs.set(localPath(file), readFileSync(file, "utf8").replace(/\r\n/g, "\n"));
    }
  }
}

collect(root);
let localLinks = 0;
const external = new Set();
for (const [name, source] of docs) {
  const body = source.replace(/^~~~[\s\S]*?^~~~\s*$/gm, "").replace(/^\x60{3}[\s\S]*?^\x60{3}\s*$/gm, "");
  if (name.startsWith("docs/changelog/unreleased/")) {
    const fragment = /^---\n([\s\S]+?)\n---\n([\s\S]+)$/.exec(source);
    const metadata = fragment?.[1] ?? "";
    const summary = fragment?.[2].trim() ?? "";
    const type = /^type:\s*(added|changed|deprecated|removed|fixed|security)$/m.exec(metadata)?.[1];
    check(type && name.startsWith("docs/changelog/unreleased/" + type + "-") &&
      /^date: \d{4}-\d{2}-\d{2}$/m.test(metadata) && /^breaking: (true|false)$/m.test(metadata) &&
      /^refs: \[.*\]$/m.test(metadata), name + " needs fragment metadata matching the changelog guide");
    check(summary && summary.split("\n").length <= 5, name + " needs a short change summary");
  } else {
    check(body.startsWith("# ") && (body.match(/^# /gm) || []).length === 1, name + " needs one title");
  }
  check(((source.match(/^\x60{3}/gm) || []).length % 2) === 0, name + " has unclosed code");
  let width;
  for (const [index, line] of body.split("\n").entries()) {
    if (!line.startsWith("|")) { width = undefined; continue; }
    const cells = line.split("|").length;
    width ??= cells;
    check(width === cells, name + " malformed table at " + (index + 1));
  }
  for (const match of body.matchAll(/\[[^\]\n]*\]\(([^)\n]+)\)/g)) {
    const target = match[1].trim().split("#")[0];
    if (/^https:\/\//.test(target)) { external.add(target); continue; }
    if (!target) continue;
    const location = resolve(root, dirname(name), target);
    const path = localPath(location);
    check(!path.startsWith("..") && (path.endsWith(".md") ? docs.has(path) : existsSync(location)),
      name + " missing target " + target);
    localLinks++;
  }
}

const get = name => docs.get("docs/" + name + ".md") ?? "";
function ids(name, pattern) {
  const entries = Array.from(get(name).matchAll(pattern), match => match[1]);
  const result = new Set(entries);
  check(entries.length > 0 && result.size === entries.length, name + " missing or duplicate IDs");
  return result;
}
const needs = ids("planning/PRD", /^\| ((?:FR|NFR)-\d{3}) \|/gm);
const sections = ids("planning/PRD", /^#{2,4} (\d+(?:\.\d+)*)\.? /gm);
for (const row of get("planning/PRD").split("\n").filter(line => /^\| N?FR-/.test(line))) {
  const [id, priority, description, scenario] = row.split("|").slice(1, -1).map(cell => cell.trim());
  check(priority && description && /^Given .+\bwhen .+\bthen .+/i.test(scenario), id + " incomplete acceptance scenario");
}
const screens = ids("planning/DESIGN", /^\| (UI-\d{2}) \|/gm);
const controls = ids("planning/SECURITY", /^\| (SEC-\d{3}) \|/gm);
const components = ids("planning/BLUEPRINT", /^\| ([A-Z]{3,}) \|/gm);
const decisions = ids("decisions/README", /^\| \[(DEC-\d{3})\]/gm);
const risks = ids("planning/PRD", /^\| (RISK-\d{3}) \|/gm);
const known = new Set([...needs, ...screens, ...controls, ...decisions, ...risks]);
for (const [name, source] of docs) {
  for (const [ref] of source.matchAll(/\b(?:N?FR-\d{3}|UI-\d{2}|SEC-\d{3}|DEC-\d{3}|RISK-\d{3})\b/g)) {
    check(known.has(ref), name + " references unknown " + ref);
  }
}

// These checks cover the review tables, not just the primary matrix assignments.
function rowsInSection(name, heading) {
  const lines = get(name).split("\n");
  const start = lines.findIndex(line => line.startsWith(heading));
  check(start >= 0, name + " missing section " + heading);
  const rows = [];
  for (const line of lines.slice(start + 1)) {
    if (/^#{2,4} /.test(line)) break;
    if (line.startsWith("| ")) rows.push(line.split("|").slice(1, -1).map(cell => cell.trim()));
  }
  return rows;
}
for (const [heading, label] of [["## 2. ", "threat"], ["### 3.1 ", "enforcement"]]) {
  const coverage = new Set();
  for (const row of rowsInSection("planning/SECURITY", heading).slice(2)) {
    const refs = row.join(" ").match(/\bSEC-\d{3}\b/g) ?? [];
    check(refs.length && row.every(Boolean), label + " row incomplete: " + row[0]);
    for (const id of refs) {
      check(controls.has(id), label + " references unknown " + id);
      coverage.add(id);
    }
  }
  for (const id of controls) check(coverage.has(id), id + " missing " + label + " coverage");
}
for (const row of rowsInSection("planning/SECURITY", "## 3. ").slice(2)) {
  const [id, protection, basis, owner, denial] = row;
  check(controls.has(id) && protection && basis && denial, id + " incomplete control");
  check(components.has(owner) || owner === "Release reviewer", id + " invalid control owner");
}
const design = get("planning/DESIGN");
const navigation = design.match(/^\x60{3}mermaid\n([\s\S]*?)^\x60{3}/m)?.[1] ?? "";
const nodes = new Set(navigation.match(/\bUI-\d{2}\b/g) ?? []);
for (const id of nodes) check(screens.has(id), "Unknown screen in navigation " + id);
for (const line of design.split("\n").filter(line => /^\| UI-\d{2} \|/.test(line))) {
  const [id, behavior, exit, en, idLocale, walkthrough] = line.split("|").slice(1, -1).map(cell => cell.trim());
  check(nodes.has(id), id + " missing navigation node");
  check(behavior && exit && walkthrough && [en, idLocale].every(value => /^\x60[^\x60]+\x60$/.test(value)),
    id + " missing behavior, sample label or walkthrough");
}

// Prerequisites must refer to earlier entries. This also rules out cycles.
const plans = new Map();
const deliveryPlans = new Map();
const indexed = new Set();
for (const [link, title, after, count, outcome] of rowsInSection("planning/ROADMAP", "## 1. ").slice(2)) {
  const match = link.match(/^\[(\d{2})\]\(phases\/(\d{2}-[a-z0-9-]+\.md)\)$/);
  if (!match) { errors.push("Invalid phase link " + link); continue; }
  const [, number, file] = match;
  const path = "docs/planning/phases/" + file;
  const source = docs.get(path) ?? "";
  check(!plans.has(number) && file.startsWith(number + "-"), "Invalid or duplicate phase " + number);
  check(title && outcome && source.startsWith("# Phase " + number + " · " + title + "\n"),
    "Phase " + number + " title mismatch");
  check(source.includes("**Outcome.** " + outcome + "\n"), "Phase " + number + " outcome mismatch");
  const deps = after === "Start" ? [] : (after ?? "").split(", ");
  check((plans.size === 0) === (after === "Start") && new Set(deps).size === deps.length
    && deps.every(key => plans.has(key)), "Invalid prerequisites for phase " + number);
  const links = deps.map(key => "[" + key + "](" + plans.get(key)?.file + ")");
  const expected = after === "Start" ? "Gate 3 planning baseline" : links.join(", ");
  check(source.includes("**Prerequisites.** " + expected + "\n"), "Phase " + number + " prerequisite mismatch");
  const scope = source.match(/^\*\*Delivery targets\.\*\* (.+)$/m)?.[1] ?? "";
  const assignments = scope.match(/\bN?FR-\d{3}\b/g) ?? [];
  check(scope && String(assignments.length) === count, "Phase " + number + " target count mismatch");
  for (const id of assignments) {
    check(needs.has(id) && !deliveryPlans.has(id), "Unknown or duplicate delivery target " + id);
    deliveryPlans.set(id, "[" + number + "](planning/phases/" + file + ")");
  }
  indexed.add(path);
  plans.set(number, { file, title, assignments });
}
for (const path of docs.keys()) {
  if (path.startsWith("docs/planning/phases/")) check(indexed.has(path), "Unindexed plan " + path);
}
for (const id of needs) check(deliveryPlans.has(id), "Missing delivery target " + id);

const seen = new Set();
const reverse = new Map([...components, ...screens, ...controls].map(key => [key, []]));
let testReferences = 0;
for (const row of get("traceability").split("\n").filter(line => /^\| (?:NFR|FR)-/.test(line))) {
  const fields = row.split("|").slice(1, -1).map(value => value.trim());
  const [id, title, component, screen, control, test, plan, phase, status] = fields;
  check(fields.length === 9, id + " needs nine matrix fields");
  check(plan && deliveryPlans.get(id) === plan, id + " mismatched delivery plan");
  check(needs.has(id) && !seen.has(id), "Unknown or repeated " + id);
  seen.add(id);
  const [family, scenario, references, ...unexpected] = (test ?? "").split(" · ");
  check(title && family && scenario === id && !unexpected.length, "Invalid test entry for " + id);
  const targets = references?.split(", ") ?? [];
  check(targets.length > 0 && new Set(targets).size === targets.length, id + " needs distinct PRD test sections");
  for (const section of targets) {
    check(sections.has(section), id + " missing PRD section " + section);
    testReferences++;
  }
  for (const [field, catalog] of [[component, components], [screen, screens], [control, controls]]) {
    const keys = field?.split(", ") ?? [];
    check(keys.length && new Set(keys).size === keys.length, id + " needs distinct targets in " + field);
    for (const key of keys) {
      check(catalog.has(key), id + " invalid reference " + key);
      if (catalog.has(key)) reverse.get(key).push(id);
    }
  }
  check(["PLANNED", "IMPLEMENTED", "VERIFIED", "DEFERRED", "DROPPED"].includes(status), id + " invalid status");
  if (["IMPLEMENTED", "VERIFIED"].includes(status)) check(phase, id + " missing phase");
}
for (const id of needs) check(seen.has(id), "Missing requirement " + id);
for (const [key, requirements] of reverse) check(requirements.length, "Unused " + key);
for (const [file, source] of docs) {
  if (!file.startsWith("docs/decisions/DEC-")) continue;
  const filename = file.split("/").pop();
  const id = filename.split("-").slice(0, 2).join("-");
  check(source.startsWith("# " + id + " "), "Mismatched decision title " + file);
  check(get("decisions/README").includes("[" + id + "](" + filename + ")"), "Missing decision index entry " + file);
}
function countLinks(catalog) {
  let count = 0;
  for (const key of catalog) count += reverse.get(key).length;
  return count;
}
const total = { markdown: docs.size, localLinks, externalUrlsNotTested: external.size,
  decisions: decisions.size, risks: risks.size, phasePlans: plans.size, deliveryTargets: deliveryPlans.size,
  requirements: needs.size, testReferences, screens: screens.size, controls: controls.size, components: components.size,
  componentLinks: countLinks(components), screenLinks: countLinks(screens), controlLinks: countLinks(controls) };
console.log(JSON.stringify(total));
if (errors.length) {
  for (const message of errors) console.error(message);
  process.exitCode = 1;
} else {
  console.log("Documentation structure passed. All matrix references resolve in both directions.");
  if (process.argv.includes("--reverse")) {
    for (const [key, requirements] of reverse) console.log(key + " -> " + requirements.join(", "));
  }
  if (process.argv.includes("--phases")) {
    for (const [number, { title, assignments }] of plans) {
      console.log(number + " " + title + " -> " + (assignments.join(", ") || "Feasibility only"));
    }
  }
}
