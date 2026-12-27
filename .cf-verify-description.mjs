import fs from "fs";
import crypto from "crypto";

const [mode, ...args] = process.argv.slice(2);
let failed = false;

function check(ok, message) {
  if (!ok) {
    console.error("FAIL: " + message);
    failed = true;
  }
}
function count(s, re) {
  return (s.match(re) || []).length;
}
function htmlOf(j) {
  return j.Description ?? j.description ?? "";
}
function typeOf(j) {
  return j.DescriptionType ?? j.descriptionType;
}
function norm(s) {
  return String(s ?? "").replace(/\s+/g, " ").trim();
}

const expectedCounts = {
  div: 1, p: 7, h1: 1, h3: 7, h4: 4, table: 2, tr: 16, img: 3, a: 16,
  code: 43, ul: 7, ol: 1, li: 36, blockquote: 1, hr: 8
};
const countPatterns = {
  div: /<div\b/g, p: /<p[ >]/g, h1: /<h1\b/g, h3: /<h3\b/g, h4: /<h4\b/g,
  table: /<table\b/g, tr: /<tr\b/g, img: /<img\b/g, a: /<a /g,
  code: /<code>/g, ul: /<ul\b/g, ol: /<ol\b/g, li: /<li>/g,
  blockquote: /<blockquote\b/g, hr: /<hr\b/g
};
const requiredLinks = [
  "https://modrinth.com/mod/e4versions",
  "https://www.curseforge.com/minecraft/mc-mods/e4versions",
  "https://github.com/Nozen19/e4versions",
  "https://github.com/Synquox/e4all",
  "https://github.com/Synquox/e4all-natives",
  "https://github.com/Nozen19/e4versions/blob/rererewrite/THIRD_PARTY_NOTICES.md",
  "https://github.com/Nozen19/e4versions/blob/rererewrite/PRIVACY.md",
  "https://github.com/Nozen19/e4versions/blob/rererewrite/LICENSE",
  "https://modrinth.com/mod/e4mc",
  "https://modrinth.com/mod/e4mc-retro"
];
const requiredBadgeSrcParts = [
  "Modrinth-Download-00AD5C",
  "CurseForge-Download-F16436",
  "GitHub-Repository-181717"
];
const requiredAltTexts = ['alt="Modrinth Download"', 'alt="CurseForge Download"', 'alt="GitHub Repository"'];
const brokenMarkers = [
  '<img src="">', "&lt;", "### e4versions", "](http", "<p>undefined",
  "<p>---", "<p>- ", "<p>#", "Shields with"
];

function checkTags(s, label, checkStyles) {
  for (const key of Object.keys(expectedCounts)) {
    const actual = count(s, countPatterns[key]);
    check(actual === expectedCounts[key], `${label}: expected ${expectedCounts[key]} <${key}> elements, found ${actual}`);
  }
  for (const marker of brokenMarkers) {
    check(!s.includes(marker), `${label}: found broken marker ${JSON.stringify(marker)}`);
  }
  check(!/(^|\n)\s*(#{1,6} |\|)/.test(s), `${label}: found Markdown heading or table line`);
  check(!s.includes("`"), `${label}: found backtick`);
  check(count(s, /<img\b/g) === count(s, /alt="[^"]+"/g), `${label}: not every image has alt text`);
  check(!/<img\b[^>]*src=""/.test(s), `${label}: image with empty src`);
  for (const part of requiredBadgeSrcParts) check(s.includes(part), `${label}: missing badge ${part}`);
  for (const alt of requiredAltTexts) check(s.includes(alt), `${label}: missing ${alt}`);
  for (const url of requiredLinks) check(s.includes(`href="${url}"`), `${label}: missing link ${url}`);
  check(count(s, /href="/g) === 16, `${label}: expected 16 links, found ${count(s, /href="/g)}`);
  check(count(s, /shields\.io/g) === 3, `${label}: expected 3 shields.io badge URLs, found ${count(s, /shields\.io/g)}`);
  const tables = [...s.matchAll(/<table\b[\s\S]*?<\/table>/g)].map(x => x[0]);
  check(tables.length === 2, `${label}: expected 2 table blocks, found ${tables.length}`);
  if (tables.length === 2) {
    const rows0 = [...tables[0].matchAll(/<tr\b[\s\S]*?<\/tr>/g)].map(x => x[0]);
    const rows1 = [...tables[1].matchAll(/<tr\b[\s\S]*?<\/tr>/g)].map(x => x[0]);
    check(rows0.length === 10, `${label}: table 1 expected 10 rows, found ${rows0.length}`);
    check(rows1.length === 6, `${label}: table 2 expected 6 rows, found ${rows1.length}`);
    check(rows0.every(r => count(r, /<t[hd]\b/g) === 5), `${label}: table 1 has a row that does not have 5 cells`);
    check(rows1.every(r => count(r, /<t[hd]\b/g) === 3), `${label}: table 2 has a row that does not have 3 cells`);
    check(rows0.some(r => r.includes("Cross-version support")), `${label}: table 1 missing Cross-version support row`);
    check(rows1.some(r => r.includes("Legacy Ornithe")), `${label}: table 2 missing Legacy Ornithe row`);
  }
  if (checkStyles) {
    check(count(s, /style="/g) >= 70, `${label}: too few style attributes (${count(s, /style="/g)})`);
    check(count(s, /text-align:/g) >= 70, `${label}: too few text-align styles`);
    check(count(s, /text-align:\s*center/g) >= 35, `${label}: too few centered styles`);
    check(count(s, /border:\s*1px solid #888888/g) >= 68, `${label}: too few table border styles`);
    check(count(s, /padding-left:\s*8px/g) >= 65, `${label}: too few table padding styles`);
    check(count(s, /width:\s*100%/g) >= 2, `${label}: missing table width style`);
    check(count(s, /target="_blank"/g) === 16, `${label}: expected 16 target=_blank links, found ${count(s, /target="_blank"/g)}`);
    check(/<div[^>]+style="text-align:\s*center;?"/.test(s), `${label}: centered div style missing`);
    check(/<h1[^>]+style="text-align:\s*center;?"/.test(s), `${label}: centered h1 style missing`);
  }
}

if (mode === "source") {
  const file = args[0];
  const s = fs.readFileSync(file, "utf8");
  console.log(`source: chars=${s.length} sha256=${crypto.createHash("sha256").update(s).digest("hex")}`);
  checkTags(s, "source", false);
  console.log("source tag counts:", Object.fromEntries(Object.keys(expectedCounts).map(k => [k, count(s, countPatterns[k])])));
} else if (mode === "saved") {
  const file = args[0];
  const label = args[1] || file;
  let j;
  try { j = JSON.parse(fs.readFileSync(file, "utf8")); } catch (e) { check(false, `${label}: cannot parse JSON: ${e.message}`); }
  if (j) {
    const s = htmlOf(j);
    const type = typeOf(j);
    check(type === 1, `${label}: expected DescriptionType 1 (HTML), found ${type}`);
    check(s.length === 20342, `${label}: expected saved description length 20342, found ${s.length}`);
    checkTags(s, label, true);
    console.log(`${label}: type=${type} chars=${s.length}`);
    console.log("tag counts:", Object.fromEntries(Object.keys(expectedCounts).map(k => [k, count(s, countPatterns[k])])));
    console.log("style counts:", {
      style: count(s, /style="/g),
      center: count(s, /text-align:\s*center/g),
      border: count(s, /border:\s*1px solid #888888/g),
      paddingLeft: count(s, /padding-left:\s*8px/g),
      width: count(s, /width:\s*100%/g),
      targetBlank: count(s, /target="_blank"/g),
      shields: count(s, /shields\.io/g),
      alt: count(s, /alt="[^"]+"/g)
    });
    console.log("start:", s.slice(0, 420).replace(/\n/g, " "));
  }
} else if (mode === "compare") {
  const a = JSON.parse(fs.readFileSync(args[0], "utf8"));
  const b = JSON.parse(fs.readFileSync(args[1], "utf8"));
  const sameType = typeOf(a) === 1 && typeOf(b) === 1;
  const sameBody = norm(htmlOf(a)) === norm(htmlOf(b));
  console.log(`compare: typeA=${typeOf(a)} typeB=${typeOf(b)} lenA=${htmlOf(a).length} lenB=${htmlOf(b).length} match=${sameType && sameBody}`);
  if (!(sameType && sameBody)) process.exitCode = 3;
} else if (mode === "project-diff") {
  const before = JSON.parse(fs.readFileSync(args[0], "utf8"));
  const after = JSON.parse(fs.readFileSync(args[1], "utf8"));
  const ignored = new Set(["lastUpdated", "dateLastReleasedFile"]);
  const keys = new Set([...Object.keys(before), ...Object.keys(after)]);
  const changed = [];
  const volatile = [];
  for (const k of [...keys].sort()) {
    const same = JSON.stringify(before[k]) === JSON.stringify(after[k]);
    if (!same) (ignored.has(k) ? volatile : changed).push(k);
  }
  console.log("project fields checked:", keys.size);
  console.log("ignored auto fields changed:", volatile.join(",") || "(none)");
  console.log("other fields changed:", changed.join(",") || "(none)");
  console.log("project identity:", {
    id: after.id, name: after.name, slug: after.slug, status: after.status,
    summary: after.summary, classId: after.classId, primaryCategoryId: after.primaryCategoryId,
    gameId: after.gameId, unlisted: after.unlisted, isExperimental: after.isExperimental
  });
  check(changed.length === 0, "unexpected project fields changed: " + changed.join(", "));
  check(after.id === 1907231 && after.name === "e4versions" && after.slug === "e4versions", "project identity changed");
} else if (mode === "project-current") {
  const p = JSON.parse(fs.readFileSync(args[0], "utf8"));
  check(p.id === 1907231, "project id is not 1907231");
  check(p.name === "e4versions", "project name is not e4versions");
  check(p.slug === "e4versions", "project slug is not e4versions");
  console.log(JSON.stringify({
    id: p.id, name: p.name, slug: p.slug, summary: p.summary, status: p.status,
    classId: p.classId, primaryCategoryId: p.primaryCategoryId,
    subCategoryIds: p.subCategoryIds, gameId: p.gameId, unlisted: p.unlisted,
    isExperimental: p.isExperimental, lastUpdated: p.lastUpdated,
    dateLastReleasedFile: p.dateLastReleasedFile
  }, null, 2));
} else {
  check(false, "unknown mode " + mode);
}

if (failed) process.exitCode = 1;
else if (!process.exitCode) console.log("OK");
