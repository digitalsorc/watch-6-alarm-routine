"use strict";

const STORAGE_KEY = "robot-routine-schedule";
const GITHUB_SETTINGS_KEY = "robot-routine-github-settings";
const CATEGORIES = ["routine", "peak", "dictation", "low_energy"];
const CATEGORY_NAMES = {
  routine: "Rutin",
  peak: "Csúcsfókusz",
  dictation: "Diktálás",
  low_energy: "Alacsony energia"
};
const FALLBACK_SCHEDULE = {
  version: 1,
  activeProfileId: "atallas",
  profiles: [{
    id: "atallas",
    name: "Átállás — Alvásritmus",
    blocks: [
      { id: "keles-feny-viz", time: "06:00", durationMinutes: 15, title: "KELÉS + FÉNY + VÍZ", instruction: "Lámpa fel, nagy pohár víz, azonnal ki az ágyból.", category: "routine" },
      { id: "reggeli-inditas", time: "06:15", durationMinutes: 30, title: "REGGELI INDÍTÁS", instruction: "Átmozgatás, készülődés, nulla görgetés.", category: "routine" },
      { id: "esti-lezaras", time: "19:30", durationMinutes: 30, title: "ESTI LEZÁRÁS", instruction: "Képernyők le, másnapi 3 feladat papírra.", category: "routine" },
      { id: "alvas-elokeszites", time: "20:30", durationMinutes: 30, title: "ALVÁS ELŐKÉSZÍTÉS", instruction: "Sötétítés, lefekvés 21:00 előtt.", category: "routine" }
    ]
  }]
};

let schedule = loadStoredSchedule();

function loadStoredSchedule() {
  try {
    const saved = localStorage.getItem(STORAGE_KEY);
    if (saved) return validateSchedule(JSON.parse(saved));
  } catch (error) {
    console.warn("A helyi menetrend nem tölthető be.", error);
  }
  return structuredClone(FALLBACK_SCHEDULE);
}

async function loadStarterSchedule() {
  try {
    const saved = localStorage.getItem(STORAGE_KEY);
    if (saved) {
      try {
        validateSchedule(JSON.parse(saved));
        return;
      } catch {
        localStorage.removeItem(STORAGE_KEY);
      }
    }
  } catch {
    return;
  }
  try {
    const response = await fetch("schedule.json", { cache: "no-store" });
    if (!response.ok) return;
    schedule = validateSchedule(await response.json());
    render();
  } catch (error) {
    console.warn("Az alapértelmezett menetrend nem tölthető be.", error);
  }
}

function validateSchedule(value) {
  if (!value || value.version !== 1 || !Array.isArray(value.profiles) || value.profiles.length === 0) {
    throw new Error("Érvénytelen menetrend: legalább egy profil szükséges.");
  }
  const profileIds = new Set();
  for (const profile of value.profiles) {
    if (!profile || typeof profile.id !== "string" || !profile.id || profileIds.has(profile.id) ||
        typeof profile.name !== "string" || !Array.isArray(profile.blocks)) {
      throw new Error("Érvénytelen vagy ismétlődő profil.");
    }
    profileIds.add(profile.id);
    const blockIds = new Set();
    for (const block of profile.blocks) {
      if (!block || typeof block.id !== "string" || !block.id || blockIds.has(block.id) ||
          !/^([01]\d|2[0-3]):[0-5]\d$/.test(block.time) ||
          !Number.isInteger(block.durationMinutes) || block.durationMinutes < 1 ||
          typeof block.title !== "string" || typeof block.instruction !== "string" ||
          !CATEGORIES.includes(block.category)) {
        throw new Error(`Érvénytelen blokk a(z) „${profile.name}” profilban.`);
      }
      blockIds.add(block.id);
    }
    profile.blocks.sort((first, second) => first.time.localeCompare(second.time));
  }
  if (!profileIds.has(value.activeProfileId)) value.activeProfileId = value.profiles[0].id;
  return value;
}

function persist() {
  localStorage.setItem(STORAGE_KEY, JSON.stringify(schedule, null, 2));
}

function activeProfile() {
  return schedule.profiles.find((profile) => profile.id === schedule.activeProfileId) ?? schedule.profiles[0];
}

function newId(prefix) {
  return `${prefix}-${Date.now().toString(36)}-${Math.random().toString(36).slice(2, 7)}`;
}

function el(tag, className, text) {
  const node = document.createElement(tag);
  if (className) node.className = className;
  if (text !== undefined) node.textContent = text;
  return node;
}

function makeInput(type, value, field, profileId, blockId, className, extra = {}) {
  const input = document.createElement("input");
  input.type = type;
  input.value = value;
  input.dataset.field = field;
  input.dataset.profile = profileId;
  input.dataset.block = blockId;
  if (className) input.className = className;
  Object.entries(extra).forEach(([key, val]) => input.setAttribute(key, val));
  input.setAttribute("aria-label", field === "time" ? "Kezdési idő" : field === "durationMinutes" ? "Időtartam percben" : field === "title" ? "Blokk címe" : "Utasítás");
  return input;
}

function render() {
  const profile = activeProfile();
  const select = document.querySelector("#profile-select");
  select.replaceChildren();
  schedule.profiles.forEach((item) => {
    const option = document.createElement("option");
    option.value = item.id;
    option.textContent = item.name;
    option.selected = item.id === profile.id;
    select.append(option);
  });
  document.querySelector("#active-profile-name").textContent = profile.name;
  const blocks = [...profile.blocks].sort((a, b) => a.time.localeCompare(b.time));
  profile.blocks = blocks;
  document.querySelector("#block-count").textContent = `${blocks.length} blokk`;
  renderStats(blocks);
  renderTimeline(blocks);
  renderBlocks(profile, blocks);
}

function renderStats(blocks) {
  const totals = Object.fromEntries(CATEGORIES.map((category) => [category, 0]));
  blocks.forEach((block) => { totals[block.category] += block.durationMinutes; });
  const allMinutes = Object.values(totals).reduce((sum, amount) => sum + amount, 0);
  const stats = document.querySelector("#stats");
  stats.replaceChildren();
  [
    ["Összes idő", formatHours(allMinutes)],
    ["Csúcsfókusz", formatHours(totals.peak)],
    ["Diktálás", formatHours(totals.dictation)],
    ["Blokkok száma", String(blocks.length)]
  ].forEach(([label, amount]) => {
    const item = el("div", "stat");
    item.append(el("span", "", label), el("strong", "", amount));
    stats.append(item);
  });
  ["peak", "dictation", "low_energy", "routine"].forEach((category) => {
    document.querySelector(`#hours-${category}`).textContent = formatHours(totals[category]);
  });
}

function formatHours(minutes) {
  const hours = Math.floor(minutes / 60);
  const remainder = minutes % 60;
  return remainder ? `${hours} ó ${remainder} p` : `${hours} óra`;
}

function renderTimeline(blocks) {
  const timeline = document.querySelector("#timeline");
  timeline.replaceChildren();
  blocks.forEach((block) => {
    const segment = el("div", `timeline-block category-${block.category}`);
    const [hours, minutes] = block.time.split(":").map(Number);
    segment.style.left = `${(hours * 60 + minutes) / 1440 * 100}%`;
    segment.style.width = `${Math.min(block.durationMinutes / 1440 * 100, 100)}%`;
    segment.title = `${block.time} · ${block.title} (${block.durationMinutes} perc)`;
    segment.setAttribute("aria-label", segment.title);
    timeline.append(segment);
  });
}

function renderBlocks(profile, blocks) {
  const list = document.querySelector("#blocks");
  list.replaceChildren();
  blocks.forEach((block) => {
    const card = el("article", `block-card category-${block.category}`);
    card.append(makeInput("time", block.time, "time", profile.id, block.id, "time-field"));
    card.append(makeInput("text", block.title, "title", profile.id, block.id, "title-field", { maxlength: "24", required: "required" }));
    card.append(makeInput("text", block.instruction, "instruction", profile.id, block.id, "instruction-field", { maxlength: "180", required: "required" }));
    const category = document.createElement("select");
    category.dataset.field = "category";
    category.dataset.profile = profile.id;
    category.dataset.block = block.id;
    category.setAttribute("aria-label", "Blokk kategóriája");
    CATEGORIES.forEach((name) => {
      const option = document.createElement("option");
      option.value = name;
      option.textContent = CATEGORY_NAMES[name];
      option.selected = name === block.category;
      category.append(option);
    });
    card.append(category);
    const duration = el("label", "duration-wrap");
    duration.append(makeInput("number", String(block.durationMinutes), "durationMinutes", profile.id, block.id, "", { min: "1", max: "1440", step: "1" }), document.createTextNode("perc"));
    card.append(duration);
    const remove = el("button", "remove-block", "×");
    remove.type = "button";
    remove.dataset.removeBlock = block.id;
    remove.dataset.profile = profile.id;
    remove.setAttribute("aria-label", `${block.title} törlése`);
    card.append(remove);
    list.append(card);
  });
}

function updateBlock(event) {
  const { field, profile: profileId, block: blockId } = event.target.dataset;
  if (!field) return;
  const profile = schedule.profiles.find((item) => item.id === profileId);
  const block = profile?.blocks.find((item) => item.id === blockId);
  if (!block) return;
  let value = event.target.value;
  if (field === "durationMinutes") value = Number.parseInt(value, 10);
  if (field === "time" && !/^([01]\d|2[0-3]):[0-5]\d$/.test(value)) return;
  if (field === "durationMinutes" && (!Number.isInteger(value) || value < 1 || value > 1440)) return;
  block[field] = value;
  profile.blocks.sort((a, b) => a.time.localeCompare(b.time));
  persist();
  render();
}

function addBlock() {
  const profile = activeProfile();
  profile.blocks.push({
    id: newId("blokk"),
    time: "08:00",
    durationMinutes: 30,
    title: "ÚJ BLOKK",
    instruction: "Végezd el a következő feladatot.",
    category: "routine"
  });
  persist();
  render();
}

function downloadJson() {
  const blob = new Blob([JSON.stringify(schedule, null, 2)], { type: "application/json" });
  const url = URL.createObjectURL(blob);
  const anchor = document.createElement("a");
  anchor.href = url;
  anchor.download = "schedule.json";
  anchor.click();
  URL.revokeObjectURL(url);
}

function readGithubSettings() {
  try {
    return JSON.parse(localStorage.getItem(GITHUB_SETTINGS_KEY) || "{}");
  } catch {
    return {};
  }
}

function showGithubSettings() {
  const saved = readGithubSettings();
  document.querySelector("#github-repo").value = saved.repo || "";
  document.querySelector("#github-branch").value = saved.branch || "main";
  document.querySelector("#github-path").value = saved.path || "web/schedule.json";
  document.querySelector("#github-token").value = saved.token || "";
  document.querySelector("#github-status").textContent = "";
  document.querySelector("#github-dialog").showModal();
}

function saveGithubSettings() {
  const settings = {
    repo: document.querySelector("#github-repo").value.trim(),
    branch: document.querySelector("#github-branch").value.trim() || "main",
    path: document.querySelector("#github-path").value.trim() || "web/schedule.json",
    token: document.querySelector("#github-token").value.trim()
  };
  localStorage.setItem(GITHUB_SETTINGS_KEY, JSON.stringify(settings));
  document.querySelector("#github-status").textContent = "Beállítások mentve ebben a böngészőben.";
}

async function pushToGithub() {
  const status = document.querySelector("#github-status");
  const settings = {
    repo: document.querySelector("#github-repo").value.trim(),
    branch: document.querySelector("#github-branch").value.trim() || "main",
    path: document.querySelector("#github-path").value.trim() || "web/schedule.json",
    token: document.querySelector("#github-token").value.trim()
  };
  const repoPattern = /^[A-Za-z0-9_.-]+\/[A-Za-z0-9_.-]+$/;
  if (!repoPattern.test(settings.repo) || !settings.token || !settings.path || !settings.branch) {
    status.textContent = "Ellenőrizd a repository, branch, fájlútvonal és token mezőket.";
    return;
  }
  status.textContent = "Kapcsolódás a GitHubhoz…";
  try {
    const endpoint = `https://api.github.com/repos/${settings.repo}/contents/${settings.path.split("/").map(encodeURIComponent).join("/")}`;
    const headers = {
      Accept: "application/vnd.github+json",
      Authorization: "Bearer " + settings.token,
      "X-GitHub-Api-Version": "2022-11-28"
    };
    const currentResponse = await fetch(`${endpoint}?ref=${encodeURIComponent(settings.branch)}`, { headers });
    let sha;
    if (currentResponse.status === 200) {
      sha = (await currentResponse.json()).sha;
    } else if (currentResponse.status !== 404) {
      throw new Error(`GitHub API hiba: HTTP ${currentResponse.status}`);
    }
    const content = btoa(unescape(encodeURIComponent(JSON.stringify(schedule, null, 2) + "\n")));
    const response = await fetch(endpoint, {
      method: "PUT",
      headers: { ...headers, "Content-Type": "application/json" },
      body: JSON.stringify({
        message: "Update Robot Routine schedule",
        content,
        branch: settings.branch,
        ...(sha ? { sha } : {})
      })
    });
    if (!response.ok) throw new Error(`Mentési hiba: HTTP ${response.status}`);
    localStorage.setItem(GITHUB_SETTINGS_KEY, JSON.stringify(settings));
    status.textContent = "A menetrend sikeresen mentve a GitHubra.";
  } catch (error) {
    status.textContent = error.message || "Nem sikerült kapcsolódni a GitHubhoz.";
  }
}

async function importSchedule() {
  const dialog = document.querySelector("#import-dialog");
  const error = document.querySelector("#import-error");
  const file = document.querySelector("#import-file").files[0];
  try {
    const text = file ? await file.text() : document.querySelector("#import-text").value;
    if (!text.trim()) throw new Error("Válassz fájlt vagy illeszd be a JSON-t.");
    schedule = validateSchedule(JSON.parse(text));
    persist();
    render();
    dialog.close();
    error.textContent = "";
  } catch (exception) {
    error.textContent = exception.message || "A JSON nem olvasható.";
  }
}

document.querySelector("#profile-select").addEventListener("change", (event) => {
  schedule.activeProfileId = event.target.value;
  persist();
  render();
});
document.querySelector("#blocks").addEventListener("change", updateBlock);
document.querySelector("#blocks").addEventListener("click", (event) => {
  const button = event.target.closest("[data-remove-block]");
  if (!button) return;
  const profile = schedule.profiles.find((item) => item.id === button.dataset.profile);
  if (profile) {
    profile.blocks = profile.blocks.filter((block) => block.id !== button.dataset.removeBlock);
    persist();
    render();
  }
});
document.querySelector("#block-add").addEventListener("click", addBlock);
document.querySelector("#profile-add").addEventListener("click", () => {
  const name = window.prompt("Az új profil neve:");
  if (!name?.trim()) return;
  const profile = { id: newId("profil"), name: name.trim(), blocks: [] };
  schedule.profiles.push(profile);
  schedule.activeProfileId = profile.id;
  persist();
  render();
});
document.querySelector("#profile-rename").addEventListener("click", () => {
  const profile = activeProfile();
  const name = window.prompt("A profil új neve:", profile.name);
  if (name?.trim()) {
    profile.name = name.trim();
    persist();
    render();
  }
});
document.querySelector("#profile-delete").addEventListener("click", () => {
  if (schedule.profiles.length < 2) {
    window.alert("Legalább egy profilnak meg kell maradnia.");
    return;
  }
  if (!window.confirm(`Törlöd ezt a profilt: ${activeProfile().name}?`)) return;
  schedule.profiles = schedule.profiles.filter((profile) => profile.id !== schedule.activeProfileId);
  schedule.activeProfileId = schedule.profiles[0].id;
  persist();
  render();
});
document.querySelector("#download-json").addEventListener("click", downloadJson);
document.querySelector("#copy-json").addEventListener("click", async () => {
  try {
    await navigator.clipboard.writeText(JSON.stringify(schedule, null, 2));
    document.querySelector("#copy-json").textContent = "JSON másolva ✓";
    window.setTimeout(() => { document.querySelector("#copy-json").textContent = "JSON másolás"; }, 1800);
  } catch {
    window.alert("A vágólap nem érhető el. Használd a JSON letöltést.");
  }
});
document.querySelector("#import-open").addEventListener("click", () => document.querySelector("#import-dialog").showModal());
document.querySelector("#import-confirm").addEventListener("click", importSchedule);
document.querySelector("#import-cancel").addEventListener("click", () => document.querySelector("#import-dialog").close());
document.querySelector("#github-settings").addEventListener("click", showGithubSettings);
document.querySelector("#github-cancel").addEventListener("click", () => document.querySelector("#github-dialog").close());
document.querySelector("#github-save").addEventListener("click", saveGithubSettings);
document.querySelector("#github-push").addEventListener("click", pushToGithub);

render();
loadStarterSchedule();
