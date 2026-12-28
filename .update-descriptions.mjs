import fs from "fs";

const mode = process.argv[2];
const CF_BASE = "https://authors.curseforge.com/_api";
const MR_BASE = "https://api.modrinth.com/v2";
const USER_AGENT = "e4versions-release-check/1.0 (https://github.com/Nozen19/e4versions)";
const cfToken = process.env.CURSEFORGE_TOKEN || "";
const mrToken = process.env.MODRINTH_TOKEN || "";

function fail(message) {
  console.error("FAIL: " + message);
  process.exit(1);
}
function ok(message) {
  console.log("OK: " + message);
}
function norm(s) {
  return String(s ?? "").replace(/\r\n/g, "\n").replace(/\s+/g, " ").trim();
}
function visible(html) {
  return String(html ?? "")
    .replace(/<[^>]*>/g, " ")
    .replace(/&nbsp;/g, " ")
    .replace(/&amp;/g, "&")
    .replace(/&lt;/g, "<")
    .replace(/&gt;/g, ">")
    .replace(/&quot;/g, "\"")
    .replace(/&#0?39;/g, "'")
    .replace(/\s+/g, " ")
    .trim();
}
function firstDiff(a, b) {
  const max = Math.max(a.length, b.length);
  let i = 0;
  while (i < max && a[i] === b[i]) i++;
  return {
    index: i,
    source: a.slice(Math.max(0, i - 80), i + 160),
    saved: b.slice(Math.max(0, i - 80), i + 160),
  };
}
function checkText(label, text, required, forbidden) {
  let good = true;
  for (const item of required) {
    if (!text.includes(item)) {
      console.error(`FAIL: ${label} missing required text ${JSON.stringify(item)}`);
      good = false;
    }
  }
  for (const item of forbidden) {
    if (text.includes(item)) {
      console.error(`FAIL: ${label} still contains stale text ${JSON.stringify(item)}`);
      good = false;
    }
  }
  if (!good) process.exit(1);
}

const cfRequired = [
  "Bore TCP tunnel (second choice)",
  "bore.pub",
  "boreServer",
  "borePort",
  "e4all users can join each other",
  "Guests with e4versions or e4all",
  "<strong>NeoForge</strong>",
  "1.8.8, 1.8.9, 1.9, 1.9.4",
  "1.14.2, 1.14.4, 1.15.2 and 1.16.5",
  "Modern NeoForge:</strong> 1.21.1",
  "If Bore fails, e4versions runs",
  "href=\"https://github.com/Nozen19/e4versions\"",
  "href=\"https://modrinth.com/mod/e4versions\"",
  "href=\"https://www.curseforge.com/minecraft/mc-mods/e4versions\"",
];
const cfForbidden = [
  "one of two ways",
  "NeoForge is not supported",
  "workers are disabled by default",
  "Pinggy TCP tunnel (fallback)",
  "(direct router mapping or Pinggy tunnel)",
  "Direct router port mapping (UPnP/NAT-PMP/PCP) or Pinggy TCP tunnel fallback.",
  "1.7.10, 1.8.9, 1.12.2, 1.14.4",
];
const mrRequired = [
  "Bore TCP tunnel (second choice)",
  "bore.pub",
  "boreServer",
  "borePort",
  "e4versions and e4all users can join each other",
  "Guests with e4versions or e4all",
  "**NeoForge** | 1.21.1",
  "1.8.8, 1.8.9, 1.9, 1.9.4",
  "1.14.2 (Fabric only), 1.14.4, 1.15.2 and 1.16.5",
  "If Bore fails, e4versions runs",
  "https://github.com/Nozen19/e4versions",
];
const mrForbidden = [
  "one of two ways",
  "NeoForge is not supported",
  "workers are disabled by default",
  "(direct router mapping or Pinggy tunnel)",
  "1.7.10, 1.8.9, 1.12.2, 1.14.4",
];

async function readJson(response, label) {
  const text = await response.text();
  if (!response.ok) {
    fail(`${label}: HTTP ${response.status}: ${text.slice(0, 500)}`);
  }
  try {
    return JSON.parse(text);
  } catch (error) {
    fail(`${label}: invalid JSON: ${error.message}: ${text.slice(0, 500)}`);
  }
}

async function updateCurseForge() {
  if (!cfToken) fail("CURSEFORGE_TOKEN is not set");
  const html = fs.readFileSync(".cf-desc-update.html", "utf8");
  checkText("source CF HTML", html, cfRequired, cfForbidden);
  console.log(`source CF HTML: chars=${html.length}`);

  const headers = { "X-Api-Token": cfToken, Accept: "application/json" };
  const beforeProjectRes = await fetch(`${CF_BASE}/projects/1907231`, { headers });
  const beforeProject = await readJson(beforeProjectRes, "GET project before");
  const beforeDescRes = await fetch(`${CF_BASE}/projects/description/1907231`, { headers });
  const beforeDesc = await readJson(beforeDescRes, "GET description before");
  const beforeHtml = beforeDesc.Description ?? beforeDesc.description ?? "";
  console.log(`before CF description: type=${beforeDesc.DescriptionType ?? beforeDesc.descriptionType} chars=${beforeHtml.length}`);

  const putRes = await fetch(`${CF_BASE}/projects/description/1907231`, {
    method: "PUT",
    headers: { ...headers, "Content-Type": "application/json" },
    body: JSON.stringify({ description: html, descriptionType: 1 }),
  });
  const putText = await putRes.text();
  console.log(`PUT CF description: HTTP ${putRes.status} bodyChars=${putText.length}`);
  if (![200, 201, 204].includes(putRes.status)) {
    fail(`PUT CF description failed: ${putText.slice(0, 800)}`);
  }
  if (putText.length > 0) {
    try {
      const putJson = JSON.parse(putText);
      const putHtml = putJson.Description ?? putJson.description ?? "";
      console.log(`PUT response JSON: keys=${Object.keys(putJson).join(",")} type=${putJson.DescriptionType ?? putJson.descriptionType} chars=${String(putHtml).length}`);
    } catch {
      console.log(`PUT response is not JSON: ${putText.slice(0, 200)}`);
    }
  }

  let saved = null;
  for (let i = 1; i <= 12; i++) {
    const res = await fetch(`${CF_BASE}/projects/description/1907231?t=${Date.now()}`, {
      headers: { ...headers, "Cache-Control": "no-cache" },
    });
    if (res.ok) {
      const json = await res.json();
      const text = json.Description ?? json.description ?? "";
      const type = json.DescriptionType ?? json.descriptionType;
      const exact = type === 1 && norm(text) === norm(html);
      const textSame = type === 1 && visible(text) === visible(html);
      const contentOk = cfRequired.every((item) => text.includes(item)) && cfForbidden.every((item) => !text.includes(item));
      console.log(`poll ${i}: HTTP ${res.status} type=${type} chars=${text.length} exact=${exact} textSame=${textSame} contentOk=${contentOk}`);
      if (type === 1 && (exact || (textSame && contentOk))) {
        saved = text;
        break;
      }
      if (i === 1) {
        const d = firstDiff(norm(html), norm(text));
        console.log(`DIFF at char ${d.index}`);
        console.log(`  source: ${d.source}`);
        console.log(`  saved:  ${d.saved}`);
        console.log(`  saved start: ${text.slice(0, 300).replace(/\n/g, " ")}`);
        for (const item of cfRequired) if (!text.includes(item)) console.log(`  missing in saved: ${JSON.stringify(item)}`);
      }
    } else {
      console.log(`poll ${i}: HTTP ${res.status}`);
    }
    await new Promise((resolve) => setTimeout(resolve, 5000));
  }
  if (saved === null) {
    fail("GET did not return the updated CF description after polling");
  }
  checkText("saved CF HTML", saved, cfRequired, cfForbidden);
  ok("CF description saved and verified through GET");

  const afterProjectRes = await fetch(`${CF_BASE}/projects/1907231`, { headers });
  const afterProject = await readJson(afterProjectRes, "GET project after");
  const ignored = new Set(["lastUpdated", "dateLastReleasedFile"]);
  const keys = new Set([...Object.keys(beforeProject), ...Object.keys(afterProject)]);
  const changed = [];
  for (const key of keys) {
    if (JSON.stringify(beforeProject[key]) !== JSON.stringify(afterProject[key])) {
      if (!ignored.has(key)) changed.push(key);
    }
  }
  console.log("project identity:", JSON.stringify({
    id: afterProject.id,
    name: afterProject.name,
    slug: afterProject.slug,
    status: afterProject.status,
    summary: afterProject.summary,
    classId: afterProject.classId,
    gameId: afterProject.gameId,
  }));
  if (changed.length > 0) fail("unexpected CF project fields changed: " + changed.join(", "));
  if (afterProject.id !== 1907231 || afterProject.name !== "e4versions" || afterProject.slug !== "e4versions") {
    fail("CF project identity changed");
  }
  ok("CF project fields unchanged apart from auto timestamps");
}

async function updateModrinth() {
  if (!mrToken) fail("MODRINTH_TOKEN is not set");
  const md = fs.readFileSync(".modrinth-desc-update.md", "utf8");
  checkText("source Modrinth body", md, mrRequired, mrForbidden);
  console.log(`source Modrinth body: chars=${md.length} lines=${md.split("\n").length}`);

  const authHeaders = { Authorization: `Bearer ${mrToken}`, "User-Agent": USER_AGENT, Accept: "application/json" };
  const before = await readJson(await fetch(`${MR_BASE}/project/AxShUC46`, { headers: authHeaders }), "GET Modrinth project before");
  console.log(`before Modrinth: id=${before.id} slug=${before.slug} title=${JSON.stringify(before.title)} summary=${JSON.stringify(before.description)} bodyChars=${(before.body || "").length}`);
  fs.writeFileSync("modrinth-before.json", JSON.stringify({ body: before.body || "", description: before.description, title: before.title }, null, 2));

  const patchRes = await fetch(`${MR_BASE}/project/AxShUC46`, {
    method: "PATCH",
    headers: { ...authHeaders, "Content-Type": "application/json" },
    body: JSON.stringify({ body: md }),
  });
  const patchText = await patchRes.text();
  console.log(`PATCH Modrinth project: HTTP ${patchRes.status} ${patchText.slice(0, 500)}`);
  if (![200, 204].includes(patchRes.status)) {
    fail(`PATCH Modrinth project failed: ${patchText.slice(0, 800)}`);
  }

  let after = null;
  for (let i = 1; i <= 24; i++) {
    const json = await readJson(await fetch(`${MR_BASE}/project/AxShUC46`, { headers: authHeaders }), "GET Modrinth project poll");
    const text = json.body || "";
    console.log(`poll ${i}: bodyChars=${text.length} match=${norm(text) === norm(md)}`);
    if (norm(text) === norm(md)) {
      after = json;
      break;
    }
    await new Promise((resolve) => setTimeout(resolve, 5000));
  }
  if (after === null) fail("GET did not return the updated Modrinth body after polling");
  checkText("saved Modrinth body", after.body, mrRequired, mrForbidden);
  if (after.id !== before.id || after.slug !== before.slug || after.title !== before.title) {
    fail("Modrinth project identity changed");
  }
  if (after.description !== before.description) {
    fail("Modrinth short summary changed unexpectedly: " + JSON.stringify(after.description));
  }
  if (JSON.stringify(after.loaders) !== JSON.stringify(before.loaders) || JSON.stringify(after.game_versions) !== JSON.stringify(before.game_versions)) {
    fail("Modrinth loaders or game versions changed unexpectedly");
  }
  ok("Modrinth body saved and verified through GET; other fields unchanged");
}

if (mode === "source") {
  checkText("source CF HTML", fs.readFileSync(".cf-desc-update.html", "utf8"), cfRequired, cfForbidden);
  checkText("source Modrinth body", fs.readFileSync(".modrinth-desc-update.md", "utf8"), mrRequired, mrForbidden);
  console.log("Source checks OK");
} else if (mode === "cf") {
  await updateCurseForge();
} else if (mode === "modrinth") {
  await updateModrinth();
} else {
  fail("usage: node .update-descriptions.mjs cf|modrinth");
}
console.log("ALL VERIFIED");
