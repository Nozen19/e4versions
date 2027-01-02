import fs from "fs";

const mode = process.argv[2];
const CF_BASE = "https://authors.curseforge.com/_api";
const MR_HOST = "https://api.modrinth.com";
const USER_AGENT = "e4versions-release-check/1.0 (https://github.com/Nozen19/e4versions)";
const cfToken = (process.env.CURSEFORGE_TOKEN || "").trim();
const mrToken = (process.env.MODRINTH_TOKEN || "").trim();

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

const commonRequired = [
  "1.3.2",
  "1.4.7",
  "1.5.2",
  "1.6.4",
  "1.7.10",
  "1.8.9",
  "1.12.2",
  "1.13.2",
  "1.14.2",
  "1.16.5",
  "1.17.1",
  "LiteLoader",
  "Rift",
  "Playit.gg",
  "Serveo",
  "Bedrock (Geyser)",
  "bore.pub",
  "boreServer",
  "borePort",
  "NeoForge",
  "1.20.2 - 26.4.1",
  "26.4.1",
  "Forge 67.0.0+",
  "Forge 68.0.0+",
  "Ornithe",
  "UniMixins",
  "Modern Mixins",
  "MixinBootstrap",
  "In the 3.2.2 host-only tests (Prism Launcher clients, local Bore server, no guest join)",
  "not rechecked for Forge 1.4.7",
  "No guest joined the new Forge, Rift or LiteLoader builds.",
  "https://github.com/Nozen19/e4versions",
  "THIRD_PARTY_NOTICES.md",
  "PRIVACY.md",
  "LGPL-3.0-or-later",
  "Nozen19",
];
const commonForbidden = [
  "1.4.7 to 1.16.5 legacy builds",
  "three ways",
  "Direct router port mapping (first choice)",
  "Pinggy TCP tunnel (last fallback)",
  "on every modern and legacy build",
  "no 1.5.2 build",
  "e4mc-retro has no 1.5.x branch",
  "Fabric and Forge builds below 1.8.9 were replaced by Ornithe",
  "Java 8 builds for 1.4.7",
  "1.18.x - 1.21.11 (regular build)",
  "Legacy Forge** | 1.8.9, 1.12.2",
  "Legacy Ornithe** | 1.4.7, 1.6.4",
  "NeoForge** | 1.21.1",
  "1.14.2 (Fabric only), 1.14.4, 1.15.2 and 1.16.5",
  "The legacy 1.4.7 and 1.6.4 builds use the vanilla join tunnel only",
];
const cfRequired = [
  ...commonRequired,
  "<strong>",
  "<code>",
  "<table style=\"width: 100%; border: 1px solid #888888;\">",
  "<blockquote><p>",
  "<a href=\"https://github.com/Nozen19/e4versions\" target=\"_blank\">",
];
const cfForbidden = [...commonForbidden];
const mrRequired = [...commonRequired];
const mrForbidden = [...commonForbidden];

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
  const beforeProject = await readJson(await fetch(`${CF_BASE}/projects/1907231`, { headers }), "GET project before");
  const beforeDesc = await readJson(await fetch(`${CF_BASE}/projects/description/1907231`, { headers }), "GET description before");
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
  for (let i = 1; i <= 36; i++) {
    const res = await fetch(`${CF_BASE}/projects/description/1907231?t=${Date.now()}`, {
      headers: { ...headers, "Cache-Control": "no-cache" },
    });
    if (res.ok) {
      const json = await res.json();
      const text = json.Description ?? json.description ?? "";
      const type = json.DescriptionType ?? json.descriptionType;
      const exact = type === 1 && norm(text) === norm(html);
      const textSame = type === 1 && visible(text) === visible(html);
      const contentOk = commonRequired.every((item) => text.includes(item)) && cfForbidden.every((item) => !text.includes(item));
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
        for (const item of commonRequired) if (!text.includes(item)) console.log(`  missing in saved: ${JSON.stringify(item)}`);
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

  const afterProject = await readJson(await fetch(`${CF_BASE}/projects/1907231`, { headers }), "GET project after");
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
    classId: afterProject.classId,
    gameId: afterProject.gameId,
  }));
  if (changed.length > 0) fail("unexpected CF project fields changed: " + changed.join(", "));
  if (afterProject.id !== 1907231 || afterProject.name !== "e4versions" || afterProject.slug !== "e4versions") {
    fail("CF project identity changed");
  }
  ok("CF project fields unchanged apart from auto timestamps");
}

async function mrRequest(method, path, headers, body) {
  const res = await fetch(MR_HOST + path, { method, headers, body });
  const text = await res.text();
  let json = null;
  try {
    json = text ? JSON.parse(text) : null;
  } catch {
    json = null;
  }
  return { status: res.status, ok: res.ok, text, json };
}

function findOwnedProject(payload, id) {
  const looksRight = (p) => p && typeof p === "object" && (p.id === id || p.slug === "e4versions");
  if (Array.isArray(payload)) return payload.find(looksRight) || null;
  if (payload && typeof payload === "object") {
    for (const key of ["projects", "owned", "data", "items"]) {
      if (Array.isArray(payload[key])) {
        const hit = payload[key].find(looksRight);
        if (hit) return hit;
      }
    }
  }
  return null;
}

function projectSummary(p) {
  if (!p || typeof p !== "object") return null;
  return {
    id: p.id,
    slug: p.slug,
    name: p.name ?? p.title,
    status: p.status,
    bodyChars: typeof p.body === "string" ? p.body.length : "n/a",
  };
}

async function readModrinthProject(label, authHeaders, verbose) {
  const state = { project: null, source: null };
  for (const [name, path] of [["v2 project", "/v2/project/AxShUC46"], ["v3 project", "/v3/project/AxShUC46"]]) {
    const r = await mrRequest("GET", path, authHeaders);
    console.log(`${label} ${name}: HTTP ${r.status} ${JSON.stringify(projectSummary(r.json) ?? r.text.slice(0, 120))}`);
    if (r.ok && r.json && typeof r.json.body === "string" && !state.project) {
      state.project = r.json;
      state.source = name;
    }
  }
  const me = await mrRequest("GET", "/v3/user", authHeaders);
  if (me.ok && me.json && me.json.id) {
    console.log(`${label} v3 user: HTTP ${me.status} id=${me.json.id} username=${me.json.username}`);
    const all = await mrRequest("GET", `/v3/user/${me.json.id}/all-projects`, authHeaders);
    const list = Array.isArray(all.json) ? all.json : Array.isArray(all.json?.projects) ? all.json.projects : [];
    const hit = all.ok ? findOwnedProject(all.json, "AxShUC46") : null;
    console.log(`${label} v3 all-projects: HTTP ${all.status} count=${list.length} found=${!!hit}`);
    if (verbose) {
      for (const p of list) console.log(`  owned project: ${JSON.stringify(projectSummary(p))}`);
    }
    if (hit && typeof hit.body === "string" && !state.project) {
      state.project = hit;
      state.source = "v3 all-projects";
    }
  } else {
    console.log(`${label} v3 user: HTTP ${me.status} ${me.text.slice(0, 160)}`);
  }
  return state;
}

async function updateModrinth() {
  if (!mrToken) fail("MODRINTH_TOKEN is not set");
  console.log(`Modrinth token: length=${mrToken.length}`);
  const md = fs.readFileSync(".modrinth-desc-update.md", "utf8");
  checkText("source Modrinth body", md, mrRequired, mrForbidden);
  console.log(`source Modrinth body: chars=${md.length} lines=${md.split("\n").length}`);

  const authHeaders = { Authorization: mrToken, "User-Agent": USER_AGENT, Accept: "application/json" };
  const beforeState = await readModrinthProject("before", authHeaders, true);
  const before = beforeState.project;
  if (before) {
    console.log(`before Modrinth: source=${beforeState.source} id=${before.id} slug=${before.slug} title=${JSON.stringify(before.title)} summary=${JSON.stringify(before.description)} bodyChars=${before.body.length}`);
    fs.writeFileSync("modrinth-before.json", JSON.stringify({ source: beforeState.source, body: before.body, description: before.description, title: before.title }, null, 2));
  } else {
    console.log("before Modrinth: project could not be read with the current token scopes");
  }

  let patch = await mrRequest("PATCH", "/v2/project/AxShUC46", { ...authHeaders, "Content-Type": "application/json" }, JSON.stringify({ body: md }));
  console.log(`PATCH Modrinth project v2: HTTP ${patch.status} ${patch.text.slice(0, 400)}`);
  if (![200, 204].includes(patch.status)) {
    const patchV3 = await mrRequest("PATCH", "/v3/project/AxShUC46", { ...authHeaders, "Content-Type": "application/json" }, JSON.stringify({ body: md }));
    console.log(`PATCH Modrinth project v3: HTTP ${patchV3.status} ${patchV3.text.slice(0, 400)}`);
    if (![200, 204].includes(patchV3.status)) {
      fail(`PATCH Modrinth project failed: v2 HTTP ${patch.status}, v3 HTTP ${patchV3.status}`);
    }
    patch = patchV3;
  }

  let saved = null;
  let savedState = null;
  for (let i = 1; i <= 12; i++) {
    await new Promise((resolve) => setTimeout(resolve, i === 1 ? 1500 : 5000));
    const state = await readModrinthProject(`poll ${i}`, authHeaders, false);
    if (state.project) {
      const text = state.project.body || "";
      console.log(`poll ${i}: source=${state.source} bodyChars=${text.length} match=${norm(text) === norm(md)}`);
      if (norm(text) === norm(md)) {
        saved = state.project;
        savedState = state;
        break;
      }
    }
  }
  if (saved === null) {
    fail("GET did not return the updated Modrinth body after polling");
  }
  checkText("saved Modrinth body", saved.body, mrRequired, mrForbidden);
  if (before) {
    if (saved.id !== before.id || saved.slug !== before.slug || saved.title !== before.title) {
      fail("Modrinth project identity changed");
    }
    if (before.description !== undefined && saved.description !== undefined && saved.description !== before.description) {
      fail("Modrinth short summary changed unexpectedly: " + JSON.stringify(saved.description));
    }
    for (const field of ["loaders", "game_versions"]) {
      if (Array.isArray(before[field]) && Array.isArray(saved[field]) && JSON.stringify(before[field]) !== JSON.stringify(saved[field])) {
        fail(`Modrinth ${field} changed unexpectedly`);
      }
    }
  }
  ok(`Modrinth body saved and verified through GET (${savedState.source}); other fields unchanged`);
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
