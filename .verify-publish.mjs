const cfToken = process.env.CURSEFORGE_TOKEN || "";
const mrToken = process.env.MODRINTH_TOKEN || "";
const USER_AGENT = "e4versions-release-check/1.0 (https://github.com/Nozen19/e4versions)";

function fail(message) {
  console.error("FAIL: " + message);
  process.exitCode = 1;
}

async function checkModrinth() {
  const urls = [
    "https://api.modrinth.com/v2/project/AxShUC46/version",
    "https://api.modrinth.com/v2/project/e4versions/version",
    "https://api.modrinth.com/v2/project/AxShUC46/check",
  ];
  for (const url of urls) {
    const res = await fetch(url, { headers: { "User-Agent": USER_AGENT, Accept: "application/json" } });
    const text = await res.text();
    let json = null;
    try {
      json = text ? JSON.parse(text) : null;
    } catch {
      json = null;
    }
    if (Array.isArray(json)) {
      console.log(`Modrinth ${url}: HTTP ${res.status} count=${json.length}`);
      for (const v of json) {
        console.log("  ", v.version_number, "|", (v.loaders || []).join(","), "|", v.name, "|", (v.files || []).map((f) => f.filename).join(";"), "|", v.status || "");
      }
    } else {
      console.log(`Modrinth ${url}: HTTP ${res.status} ${text.slice(0, 200)}`);
    }
  }
  for (const [label, auth] of [["raw", mrToken], ["bearer", `Bearer ${mrToken}`]]) {
    const res = await fetch("https://api.modrinth.com/v2/project/AxShUC46/version", {
      headers: { "User-Agent": USER_AGENT, Accept: "application/json", Authorization: auth },
    });
    const text = await res.text();
    let json = null;
    try {
      json = text ? JSON.parse(text) : null;
    } catch {
      json = null;
    }
    console.log(`Modrinth version list (${label} token): HTTP ${res.status} ${Array.isArray(json) ? "count=" + json.length : text.slice(0, 160)}`);
  }
}

async function checkCurseForge() {
  if (!cfToken) {
    fail("CURSEFORGE_TOKEN is not set");
    return;
  }
  const url = "https://authors.curseforge.com/_api/project-files?filter=%7B%22projectId%22%3A1907231%7D&range=%5B0%2C99%5D&sort=%5B%22DateCreated%22%2C%22DESC%22%5D";
  const res = await fetch(url, { headers: { "X-Api-Token": cfToken, Accept: "application/json" } });
  const text = await res.text();
  let files = null;
  try {
    files = JSON.parse(text);
  } catch {
    files = null;
  }
  console.log(`CF project files: HTTP ${res.status}`);
  if (!Array.isArray(files)) {
    fail(`CF files response is not an array: ${text.slice(0, 300)}`);
    return;
  }
  console.log(`CF file count: ${files.length}`);
  console.log("CF file keys:", Object.keys(files[0] || {}).join(","));
  const names = (f) => `${f.displayName || ""} ${f.fileName || ""}`;
  for (const f of files) {
    console.log(`  ${f.id} | ${f.displayName} | ${f.fileName} | release=${f.releaseType} | status=${f.status} | ${f.dateCreated}`);
  }
  const recent = files.filter((f) => String(f.dateCreated || "") >= "2026-12-27T23:50");
  console.log(`CF files created since 2026-12-27T23:50: ${recent.length}`);
  for (const f of recent) {
    console.log(`  recent keys: ${Object.keys(f).join(",")}`);
    console.log(`  recent sample: ${JSON.stringify(f).slice(0, 600)}`);
    break;
  }
  const labels = (f) => (f.gameVersions || []).map((g) => g.Label || g.label || "").join(",");
  for (const f of recent) console.log(`  NEW: ${f.displayName} | ${f.fileName} | gameVersions=[${labels(f)}] | status=${f.status}`);
  const checks = {
    "CF has 17 new files from this run": recent.length === 17,
    "CF has 1.8.9 Forge": files.some((f) => labels(f).split(",").includes("1.8.9") && /forge/i.test(labels(f)) && !/neoforge/i.test(labels(f))),
    "CF has 1.21.1 NeoForge": files.some((f) => labels(f).split(",").includes("1.21.1") && /neoforge/i.test(labels(f))),
    "CF has 1.14.2 Fabric": files.some((f) => labels(f).split(",").includes("1.14.2") && /fabric/i.test(labels(f))),
    "CF has no Ornithe files": !files.some((f) => /ornithe/i.test(names(f)) || /ornithe/i.test(labels(f))),
  };
  console.log("CF checks:");
  for (const [name, passed] of Object.entries(checks)) {
    console.log(`  ${passed ? "PASS" : "FAIL"}: ${name}`);
    if (!passed) process.exitCode = 1;
  }
  const expected = [
    ["1.8.9 Forge", /3.1.0-beta+1.8.9/],
    ["1.12.2", /3.1.0-beta+1.12.2/],
    ["1.14.2 Fabric", /3.1.0-beta+1.14.2/],
    ["1.14.4", /3.1.0-beta+1.14.4/],
    ["1.15.2", /3.1.0-beta+1.15.2/],
    ["1.16.5", /3.1.0-beta+1.16.5/],
    ["Modern NeoForge", /3.1.0-beta-neoforge/],
    ["Modern Fabric", /[Fabric] 3.1.0-beta-crossversion/],
    ["Modern Fabric Modern", /[Fabric Modern]/],
    ["Modern Forge legacy", /forge legacy/],
    ["Modern Forge modern", /forge modern/],
  ];
  console.log("CF expected version names:");
  for (const [name, re] of expected) {
    const matches = files.filter((f) => re.test(names(f)));
    console.log(`  ${matches.length > 0 ? "PASS" : "MISSING"}: ${name} -> ${matches.map((f) => f.displayName).join(" ; ") || "(none)"}`);
    if (matches.length === 0) process.exitCode = 1;
  }
}

await checkModrinth();
await checkCurseForge();
console.log(process.exitCode ? "VERIFY FAILED" : "VERIFY OK");
