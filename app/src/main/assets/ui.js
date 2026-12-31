/*
 * PineDrama UI: Beranda, Cari, Detail, Daftarku, Akun, dan kontrol pemutar.
 *
 * Tampilan ini berdiri di Shadow DOM di atas halaman TikTok, jadi gaya keduanya tidak bercampur.
 * Data katalog dan videonya tetap dari TikTok: katalog lewat API yang dipakai halamannya sendiri,
 * video lewat pemutar aslinya yang ada di bawah kontrol kita. Dijalankan setelah drama.js.
 */
(function () {
  "use strict";
  if (window.top !== window || !window.__pineDrama || window.__pineDrama.ui) return;
  const pine = window.__pineDrama, root = document.documentElement;

  /* ---------- Penyimpanan ---------- */
  const read = (key, fallback, box) => {
    try { const v = (box || localStorage).getItem("pd-" + key); return v === null ? fallback : JSON.parse(v); } catch (e) { return fallback; }
  };
  const write = (key, value, box) => {
    try { (box || localStorage).setItem("pd-" + key, JSON.stringify(value)); return true; } catch (e) { return false; }
  };
  const session = sessionStorage;
  const prefs = Object.assign({ theme: "auto", voice: "", next: true, rate: 1 }, read("prefs", {}));
  const savePrefs = () => write("prefs", prefs);

  /* ---------- Bahasa dan tema ---------- */
  // Teks aplikasi satu bahasa saja, disisipkan MainActivity dari i18n.json: { lang, choice, list, t }.
  const I18N = window.__pdI18n || { lang: "en", choice: "", list: ["en"], t: {} };
  const t = (key, values) => (I18N.t[key] || key).replace(/\{(\w)\}/g, (_, k) => (values || {})[k]);
  const UI = { zh: "zh-Hans", "zh-TW": "zh-Hant" }[I18N.lang] || I18N.lang;
  /** Kode bahasa yang dikenal API TikTok untuk judul, cerita, dan nama tema. */
  const API_LANG = {
    id: "id-ID", ms: "ms-MY", fil: "fil-PH", vi: "vi-VN", th: "th-TH", zh: "zh-Hans", "zh-TW": "zh-Hant-TW", ja: "ja-JP", ko: "ko-KR",
    hi: "hi-IN", bn: "bn-IN", tr: "tr-TR", ru: "ru-RU", uk: "uk-UA", de: "de-DE", pt: "pt-BR", it: "it-IT", nl: "nl-NL", pl: "pl-PL"
  }[I18N.lang] || I18N.lang;
  const intl = (make, fallback) => { try { return make(); } catch (e) { return fallback; } };
  const capital = (x) => x.charAt(0).toLocaleUpperCase(UI) + x.slice(1);
  const langName = (code, inLang) => intl(() => capital(new Intl.DisplayNames([inLang || UI], { type: "language" }).of(code)), code);
  const LANGS = new Proxy({}, { get: (_, code) => (typeof code === "string" && code ? langName(code) : undefined) });
  const VOICES = ["id", "en", "zh", "es", "pt", "vi", "th", "ur", "ko", "ja"];
  const compact = intl(() => new Intl.NumberFormat(UI, { notation: "compact", maximumFractionDigits: 1 }), null);
  const views = (n) => (compact ? compact.format(Number(n) || 0) : String(Number(n) || 0));
  /** Channel publik untuk penonton semua aplikasi FourVerse; dibuka di aplikasi Telegram atau browser. */
  const CHANNEL = "https://t.me/fourversecv";
  const number = (n) => intl(() => n.toLocaleString(UI), String(n));
  const star = (x, y, r) => {
    let d = "";
    for (let k = 0; k < 5; k++) { const a = -Math.PI / 2 + k * Math.PI * 0.8; d += (k ? "L" : "M") + (x + r * Math.cos(a)).toFixed(1) + " " + (y + r * Math.sin(a)).toFixed(1); }
    return d + "Z";
  };
  const FLAGS = {
    id: '<path fill="#fff" d="M0 0h24v16H0z"/><path fill="#d8202f" d="M0 0h24v8H0z"/>',
    en: '<path fill="#fff" d="M0 0h24v16H0z"/><path stroke="#b9283c" stroke-width="1.25" d="M0 .6h24M0 3.1h24M0 5.5h24M0 8h24M0 10.5h24M0 12.9h24M0 15.4h24"/><path fill="#3c3b6e" d="M0 0h10.4v8.6H0z"/><path stroke="#fff" stroke-width=".9" stroke-dasharray=".9 1.3" d="M1.2 1.8h8.4M1.2 4.3h8.4M1.2 6.8h8.4"/>',
    zh: '<path fill="#de2910" d="M0 0h24v16H0z"/><path fill="#ffde00" d="' + star(5, 5, 3) + star(10, 2, 1) + star(12, 4, 1) + star(12, 7, 1) + star(10, 9, 1) + '"/>',
    es: '<path fill="#aa151b" d="M0 0h24v16H0z"/><path fill="#f1bf00" d="M0 4h24v8H0z"/>',
    pt: '<path fill="#d8202f" d="M0 0h24v16H0z"/><path fill="#066a38" d="M0 0h9.6v16H0z"/><circle cx="9.6" cy="8" r="3" fill="#fc0"/>',
    vi: '<path fill="#da251d" d="M0 0h24v16H0z"/><path fill="#ff0" d="' + star(12, 8.3, 4.6) + '"/>',
    th: '<path fill="#a51931" d="M0 0h24v16H0z"/><path fill="#fff" d="M0 2.7h24v10.6H0z"/><path fill="#2d2a4a" d="M0 5.3h24v5.4H0z"/>',
    ur: '<path fill="#fff" d="M0 0h24v16H0z"/><path fill="#01411c" d="M6 0h18v16H6z"/><circle cx="15" cy="8" r="4" fill="#fff"/><circle cx="16.3" cy="7.2" r="3.6" fill="#01411c"/>',
    ko: '<path fill="#fff" d="M0 0h24v16H0z"/><path fill="#cd2e3a" d="M8 8a4 4 0 0 1 8 0z"/><path fill="#0047a0" d="M8 8a4 4 0 0 0 8 0z"/><path stroke="#111" stroke-width="1.4" d="m4 3 2-1.6M18 14.6l2-1.6M4 13l2 1.6M18 1.4 20 3"/>',
    ja: '<path fill="#fff" d="M0 0h24v16H0z"/><circle cx="12" cy="8" r="4.6" fill="#bc002d"/>'
  };
  // Nama tema diterjemahkan TikTok sendiri (daftar kategori). Tema hubungan tidak ada di sana, jadi yang tersisa hanya untuk Indonesia dan Inggris.
  const THEMES_ID = {
    familybonds: "Anak hilang", lovetriangle: "Cinta segitiga", powerimbalance: "Atasan dan bawahan", loveaftermarriage: "Cinta setelah menikah",
    mistakenidentities: "Identitas tertukar", contractlovers: "Kawin kontrak", reconciliation: "Rujuk", friendstolovers: "Teman jadi cinta",
    ensemblecast: "Banyak tokoh", masterservantlove: "Cinta majikan", loveatfirstsight: "Cinta pandangan pertama", emperorminister: "Kaisar dan menteri",
    motherinlaw: "Mertua dan menantu", childhoodsweethearts: "Cinta masa kecil", mutualhealing: "Saling menyembuhkan", oldermale: "Beda usia",
    darkromance: "Romansa gelap", sismance: "Persahabatan perempuan", secretcrushrevealed: "Cinta terpendam", bromance: "Persahabatan pria",
    enemiestolovers: "Musuh jadi cinta", revenge: "Balas dendam", familyethics: "Keluarga", highsociety: "Keluarga kaya", urbanlife: "Kehidupan kota"
  };
  let themeNames = read("themes-" + I18N.lang, {});
  const themeKey = (x) => ((/^tag_([^_]+)/.exec(x.tagKey || "") || [])[1] || "").toLowerCase();
  const themeRaw = read("theme-en", {});
  const themeName = (k) => (I18N.lang === "id" && THEMES_ID[k]) || themeNames[k] || (I18N.lang === "en" ? themeRaw[k] : "") || "";

  /* ---------- Pembantu DOM ---------- */
  const ICONS = {
    home: '<path d="m3 10 9-7 9 7v10a1 1 0 0 1-1 1h-5v-7H9v7H4a1 1 0 0 1-1-1z"/>',
    search: '<circle cx="11" cy="11" r="7"/><path d="m20 20-4-4"/>', save: '<path d="M6 3h12v18l-6-4-6 4z"/>',
    user: '<circle cx="12" cy="8" r="4"/><path d="M4 21c0-4 3.6-6 8-6s8 2 8 6"/>', back: '<path d="m15 5-7 7 7 7"/>',
    x: '<path d="M6 6l12 12M18 6 6 18"/>', clock: '<circle cx="12" cy="12" r="9"/><path d="M12 7v5l3 2"/>',
    down: '<path d="m6 9 6 6 6-6"/>', right: '<path d="m9 6 6 6-6 6"/>', check: '<path d="m5 12 5 5 9-10"/>',
    plane: '<path d="M21 4 3 11l6 2.5L18 7l-6.5 7.5 6 4.5z"/><path d="M9 13.5V19l3-3.5"/>',
    globe: '<circle cx="12" cy="12" r="9"/><path d="M3 12h18M12 3c3 3 3 15 0 18M12 3c-3 3-3 15 0 18"/>',
    play: '<path fill="currentColor" d="M7 4.5v15l12-7.5z"/>', pause: '<path fill="currentColor" stroke="none" d="M6 4.5h4v15H6zM14 4.5h4v15h-4z"/>',
    list: '<path d="M3 6h13M3 12h9M3 18h9"/><path fill="currentColor" d="M16 12v7l5-3.5z"/>',
    cc: '<rect x="3" y="5" width="18" height="14" rx="2"/><path d="M10 10.5a2 2 0 1 0 0 3M17 10.5a2 2 0 1 0 0 3"/>',
    heart: '<path d="M12 20S3.5 15 3.5 9A4.5 4.5 0 0 1 12 7a4.5 4.5 0 0 1 8.5 2c0 6-8.5 11-8.5 11z"/>',
    chat: '<path d="M4 20l1.500-4A8 8 0 1 1 9 19.200z"/>'
  };
  const LOGO = "%LOGO%";
  const svg = (name, box) => { const s = document.createElement("span"); s.className = "ic" + (name === "back" || name === "right" ? " flip" : ""); s.innerHTML = `<svg viewBox="${box || "0 0 24 24"}" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">${ICONS[name]}</svg>`; return s; };
  const flag = (code) => {
    if (!FLAGS[code]) return svg("globe");
    const s = document.createElement("span"); s.className = "flag"; s.innerHTML = `<svg viewBox="0 0 24 16">${FLAGS[code]}</svg>`; return s;
  };
  /** h("div.kelas", { click: fn, attr: nilai }, anak...). Teks selalu lewat textContent, tidak pernah lewat HTML. */
  const h = (spec, props, ...kids) => {
    const [tag, ...cls] = spec.split(".");
    const el = document.createElement(tag || "div");
    if (cls.length) el.className = cls.join(" ");
    if (tag === "button") el.type = "button";
    for (const k in props || {}) {
      const v = props[k];
      if (v === undefined || v === null || v === false) continue;
      if (typeof v === "function") el.addEventListener(k, v);
      else if (k === "style") el.style.cssText = v;
      else el.setAttribute(k, v === true ? "" : v);
    }
    el.append(...kids.flat().filter((k) => k !== null && k !== undefined && k !== false));
    return el;
  };
  const clock = (s) => { s = Math.max(0, Math.floor(s || 0)); return String(Math.floor(s / 60)).padStart(2, "0") + "." + String(s % 60).padStart(2, "0"); };
  const calm = () => matchMedia("(prefers-reduced-motion: reduce)").matches;
  const EASE = "cubic-bezier(.2,0,0,1)";
  const anim = (el, frames, ms, extra) => el.animate(frames, Object.assign({ duration: calm() ? 1 : ms, easing: EASE, fill: "backwards" }, extra));
  const wait = (ms) => new Promise((r) => setTimeout(r, ms));
  const plain = (s) => (s || "").toLowerCase().normalize("NFD").replace(/[\u0300-\u036f]/g, "").replace(/[^\p{L}\p{N}]+/gu, " ").trim();

  /* ---------- Katalog ---------- */
  // Ringkas: i id, n judul, d cerita, e jumlah episode, w ditonton, s durasi, t tema, l bahasa suara, c sampul, b sampul besar.
  const FRESH = 6 * 3600e3, COVER_LIFE = 40 * 3600e3;
  const langs = read("langs", {});
  let dramas = [], byId = new Map(), trending = [], complete = false, failed = false, loadedAt = 0;
  const listeners = new Set();
  let told = false;
  const changed = () => {
    listeners.forEach((f) => f());
    if (!told && (trending.length || failed)) { told = true; tell("ready"); }
  };
  const pack = (d) => {
    const z = d.zoomCover || {}, urls = (d.cover || {}).urlList || [];
    const info = d.firstEpisodeItemInfo && ((d.firstEpisodeItemInfo.video || {}).claInfo || {}).originalLanguageInfo;
    if (info && info.languageCode) langs[d.dramaID] = info.languageCode.slice(0, 2);
    return {
      i: d.dramaID, n: (d.dramaName || "").trim(), d: (d.description || "").trim().slice(0, 500), e: d.numVideos || 0,
      w: Number(d.numWatched) || 0, s: Number(d.totalDuration) || 0, t: (d.themes || []).map((x) => { const k = themeKey(x); if (k && !themeRaw[k]) themeRaw[k] = x.tagVal || ""; return k; }).filter(Boolean),
      c: z["480"] || z["720"] || urls[0] || "", b: z["720"] || z["960"] || urls[0] || ""
    };
  };
  const lang = (d) => langs[d.i] || "";
  const add = (list) => {
    for (const raw of list) {
      const d = raw.i ? raw : pack(raw), old = byId.get(d.i);
      if (old) Object.assign(old, d); else { byId.set(d.i, d); dramas.push(d); }
    }
  };
  let context = null;
  async function pageContext() {
    for (let k = 0; !context && k < 100; k++) {
      const el = document.getElementById("__UNIVERSAL_DATA_FOR_REHYDRATION__");
      try { context = JSON.parse(el.textContent).__DEFAULT_SCOPE__["webapp.app-context"]; } catch (e) { await wait(100); }
    }
    if (!context) throw new Error("konteks halaman tidak ada");
    return context;
  }
  async function api(path, params) {
    const c = await pageContext();
    const query = new URLSearchParams(Object.assign({
      aid: 1988, app_language: API_LANG, language: API_LANG, region: c.region, device_id: c.wid, coverFormat: 2,
      clientABVersions: (c.abTestVersion || {}).versionName || ""
    }, params));
    for (let attempt = 0; ; attempt++) {
      try {
        const r = await fetch(path + "?" + query, { credentials: "include" });
        const j = await r.json();
        if (j.statusCode || j.status_code) throw new Error("status " + (j.statusCode || j.status_code));
        return j;
      } catch (e) { if (attempt >= 3) throw e; await wait(700 * (attempt + 1)); }
    }
  }
  const themeList = (themeType, count, cursor, detail) =>
    api("/api/drama/theme/drama_list/", { themeType, count, cursor, oneColumnMode: !!detail });
  async function walk(detail, onPage) {
    let cursor = "0";
    for (let page = 0; page < 80; page++) {
      const j = await themeList(5, 50, cursor, detail);
      onPage(j.dramaList || []);
      if (!j.hasMore || !j.cursor || j.cursor === cursor) return;
      cursor = j.cursor;
    }
  }
  function store() {
    write("trend", trending.map((d) => d.i));
    write("theme-en", themeRaw);
    write("langs", langs);
    if (complete) write("index", { at: loadedAt, lang: I18N.lang, list: dramas });
  }
  async function loadThemes() {
    try {
      const j = await api("/api/drama/filter/category_list/", {});
      (j.dramaCategoryLists || []).forEach((l) => (l.dramaCategories || []).forEach((c) => { themeNames[(c.starlingKey || "").replace(/[^a-z]/gi, "").toLowerCase()] = c.name; }));
      write("themes-" + I18N.lang, themeNames); changed();
    } catch (e) { /* tanpa nama tema, pilihannya cukup tidak ditampilkan */ }
  }
  let loading = null, retryIn = 5000;
  function loadCatalog(force) {
    if (loading) return loading;
    const saved = read("index", null);
    if (!dramas.length && saved && saved.lang === I18N.lang && Array.isArray(saved.list) && Date.now() - saved.at < COVER_LIFE) {
      add(saved.list); complete = true; loadedAt = saved.at;
      trending = read("trend", []).map((i) => byId.get(i)).filter(Boolean);
      changed();
    }
    if (complete && !force && Date.now() - loadedAt < FRESH && trending.length) return Promise.resolve();
    failed = false;
    loading = (async () => {
      if (!Object.keys(themeNames).length) loadThemes();
      const first = await themeList(2, 30, 0, true);
      add(first.dramaList || []);
      trending = (first.dramaList || []).map((d) => byId.get(d.dramaID));
      changed();
      let tick = 0;
      const seen = new Set();
      await walk(false, (l) => { add(l); l.forEach((d) => seen.add(d.dramaID)); if (!complete && tick++ % 6 === 5) changed(); });
      if (seen.size > 300) { trending.forEach((d) => seen.add(d.i)); dramas = dramas.filter((d) => seen.has(d.i)); byId = new Map(dramas.map((d) => [d.i, d])); }
      complete = true; loadedAt = Date.now(); store(); changed();
      // Bahasa suara hanya ada di balasan lengkap; sekali tahu, disimpan seterusnya.
      if (dramas.filter((d) => !(d.i in langs)).length > 20) {
        await walk(true, (l) => l.forEach((d) => { pack(d); if (!(d.dramaID in langs)) langs[d.dramaID] = ""; }));
        store(); changed();
      }
      retryIn = 5000;
    })().catch((e) => {
      if (!dramas.length) failed = true;
      console.warn("PineDrama:", e); changed();
      // Koneksi HP sering putus sebentar: coba lagi sendiri, makin lama makin jarang.
      setTimeout(() => { if (mode === "home" && !document.hidden) loadCatalog(true); }, retryIn);
      retryIn = Math.min(retryIn * 2, 60000);
    }).finally(() => { loading = null; });
    return loading;
  }
  /** Versi suara lain dari cerita yang sama. TikTok tidak menautkannya, jadi dicocokkan dari ciri-cirinya. */
  function versions(d) {
    const name = plain(d.n), out = new Map();
    if (lang(d)) out.set(lang(d), d);
    for (const o of dramas) {
      const l = lang(o);
      if (o === d || !l || out.has(l) || o.e !== d.e || !d.s || Math.abs(o.s - d.s) > 2) continue;
      if (plain(o.n) === name || o.t.filter((t) => d.t.includes(t)).length >= 2) out.set(l, o);
    }
    return out;
  }

  /* ---------- Riwayat dan simpanan ---------- */
  let saved = read("saved", []), history = read("history", {});
  const slim = (d) => ({ i: d.i, n: d.n, e: d.e, c: d.c, b: d.b, d: d.d, w: d.w, s: d.s, t: d.t });
  const known = (i) => byId.get(i) || (history[i] || {}).x || (saved.find((s) => s.i === i) || null);
  const isSaved = (d) => saved.some((s) => s.i === d.i);
  const toggleSaved = (d) => { saved = isSaved(d) ? saved.filter((s) => s.i !== d.i) : [slim(d), ...saved]; write("saved", saved); };
  const recent = () => Object.entries(history).sort((a, b) => b[1].at - a[1].at).map(([i, r]) => ({ d: known(i), r })).filter((x) => x.d);
  function remember(d, episode, position, length) {
    const old = history[d.i] || {};
    history[d.i] = { e: episode, p: Math.round(position || 0), l: Math.round(length || 0), at: Date.now(), m: Math.max(old.m || 0, episode), x: slim(d) };
    const ids = Object.keys(history);
    if (ids.length > 150) ids.sort((a, b) => history[a].at - history[b].at).slice(0, ids.length - 150).forEach((i) => delete history[i]);
    write("history", history);
  }
  /** Riwayat akun TikTok melengkapi catatan di HP; catatan yang lebih jauh tetap dipakai. */
  async function mergeHistory() {
    if (!loggedIn()) return;
    try {
      const j = await api("/api/drama/watch_history/", { count: 30, cursor: 0 });
      add((j.dramaList || []).filter((d) => !byId.has(d.dramaID)).map(pack).filter((d) => d.n));
      (j.dramaList || []).forEach((raw, k) => {
        const e = (raw.shortDramaWatchHistory || {}).lastWatchedEpisodeNumber, d = byId.get(raw.dramaID), old = history[raw.dramaID];
        if (!e || !d || (old && old.m >= e)) return;
        history[d.i] = { e, p: 0, l: 0, at: old ? old.at : Date.now() - (k + 1) * 60000 - 86400e3, m: e, x: slim(d) };
      });
      write("history", history); changed();
    } catch (e) { /* riwayat di HP tetap ada */ }
  }

  /* ---------- Kerangka ---------- */
  const host = document.createElement("div");
  host.id = "pd-host";
  const shadow = host.attachShadow({ mode: "open" });
  shadow.append(h("style", null, "%CSS%"));
  const app = h("div.app", { lang: UI, dir: ["ar", "ur"].includes(I18N.lang) ? "rtl" : "ltr" });
  shadow.append(app);
  // Pintasan papan ketik TikTok (suka, senyap, dst.) tidak boleh ikut jalan saat mengetik di kolom cari.
  for (const type of ["keydown", "keypress", "keyup"]) window.addEventListener(type, (e) => { if (e.composedPath().includes(host)) e.stopImmediatePropagation(); }, true);

  const loggedIn = () => root.getAttribute("data-pd-login") === "ok" || !!(context && context.user && context.user.uid);
  const tell = (text) => { try { if (window.pdHost) window.pdHost.postMessage(text); } catch (e) { /* di luar aplikasi */ } };
  let night = window.__pdNight !== false;
  function paint() {
    const dark = prefs.theme === "dark" || (prefs.theme === "auto" && night);
    app.dataset.theme = dark ? "dark" : "light";
    tell(route() !== "home" || dark ? "bars-dark" : "bars-light");
  }
  const route = () => /^\/shortdrama\/episode\//.test(location.pathname) ? "episode" : /^\/shortdrama\/?$/.test(location.pathname) ? "home" : "";

  /* ---------- Komponen ---------- */
  const image = (src, alt) => {
    const i = h("img", { alt: alt || "", loading: "lazy", decoding: "async", draggable: "false" });
    i.addEventListener("load", () => i.classList.add("in"), { once: true });
    i.addEventListener("error", () => i.classList.add("in"), { once: true });
    if (src) i.src = src;
    return i;
  };
  const voiceMeta = (d, rest) => h("div.meta", null, lang(d) ? flag(lang(d)) : null, h("span", null, rest));
  const card = (d) => h("button.card", { "aria-label": d.n, click: (e) => openDetail(d, e.currentTarget.querySelector(".poster")) },
    h("div.poster", null, image(d.c)), h("div.title", null, d.n), voiceMeta(d, t("eps", { n: d.e })));
  const rowItem = (d, sub) => h("button.row", { click: (e) => openDetail(d, e.currentTarget.querySelector(".poster")) },
    h("div.poster", null, image(d.c)), h("div.txt", null, h("div.title", null, d.n), voiceMeta(d, sub || `${t("eps", { n: d.e })} · ${views(d.w)}`), h("div.desc", null, d.d)));
  const pill = (label, onClick, on) => h("button.chip" + (on ? ".on" : ""), { click: onClick, "aria-pressed": String(!!on) }, label);
  const button = (label, onClick, kind, icon) => h("button.btn" + (kind ? "." + kind : ""), { click: onClick }, icon ? svg(icon) : null, h("span", null, label));
  const round = (icon, label, onClick, cls) => h("button.round" + (cls ? "." + cls : ""), { "aria-label": label, click: onClick }, svg(icon));
  const toggle = (label, on, onChange) => {
    const b = h("button.line", { role: "switch", "aria-checked": String(on), click: () => { on = !on; b.setAttribute("aria-checked", String(on)); onChange(on); } }, h("span", null, label), h("i.switch"));
    return b;
  };
  const select = (code, label, note, onClick, cls) => h("button.select" + (cls ? "." + cls : ""), { click: onClick }, flag(code), h("span.grow", null, label), note ? h("small", null, note) : null, svg("down"));
  const empty = (title, text, ...more) => h("div.empty", null, h("b", null, title), h("p", null, text), ...more);
  /** Menambah kartu sedikit demi sedikit saat digulir, supaya 1.300 poster tidak dibuat sekaligus. */
  function lazyList(box, items, make, scroller) {
    let n = 0;
    const end = h("div.end");
    const more = () => { const part = items.slice(n, n + 18); n += part.length; box.append(...part.map(make)); if (n >= items.length) { watcher.disconnect(); end.remove(); } };
    const watcher = new IntersectionObserver((e) => { if (e.some((x) => x.isIntersecting)) more(); }, { root: scroller, rootMargin: "900px 0px" });
    more();
    if (n < items.length) { box.after(end); watcher.observe(end); }
    return () => { watcher.disconnect(); end.remove(); };
  }

  /* ---------- Laci bawah ---------- */
  let openSheet = null;
  function sheet(title, sub, body, cls) {
    closeSheet(true);
    const panel = h("div.sheet" + (cls ? "." + cls : ""), { role: "dialog", "aria-label": title },
      h("i.grab"), h("div.head", null, h("div.grow", null, h("h2", null, title), sub ? h("small", null, sub) : null), round("x", t("close"), () => closeSheet())), h("div.body", null, body));
    const dim = h("div.dim", { click: () => closeSheet() });
    app.append(dim, panel);
    anim(dim, [{ opacity: 0 }, { opacity: 1 }], 240);
    anim(panel, [{ transform: "translateY(100%)" }, { transform: "none" }], 340);
    // Tarik ke bawah untuk menutup.
    let y0 = null, dy = 0;
    const grab = panel.querySelectorAll(".grab, .head");
    grab.forEach((g) => {
      g.addEventListener("touchstart", (e) => { y0 = e.touches[0].clientY; dy = 0; }, { passive: true });
      g.addEventListener("touchmove", (e) => { if (y0 === null) return; dy = Math.max(0, e.touches[0].clientY - y0); panel.style.transform = `translateY(${dy}px)`; }, { passive: true });
      g.addEventListener("touchend", () => { y0 = null; if (dy > 90) closeSheet(); else { panel.style.transform = ""; if (dy) anim(panel, [{ transform: `translateY(${dy}px)` }, { transform: "none" }], 200); } });
    });
    openSheet = { dim, panel };
    const current = panel.querySelector("[aria-current]");
    if (current) current.scrollIntoView({ block: "center" });
    return panel;
  }
  function closeSheet(now) {
    const s = openSheet;
    if (!s) return false;
    openSheet = null;
    s.dim.style.pointerEvents = s.panel.style.pointerEvents = "none";
    const gone = () => { s.dim.remove(); s.panel.remove(); };
    if (now) { gone(); return true; }
    anim(s.dim, [{ opacity: 1 }, { opacity: 0 }], 200, { fill: "forwards" });
    anim(s.panel, [{ transform: s.panel.style.transform || "none" }, { transform: "translateY(100%)" }], 220, { fill: "forwards", easing: "cubic-bezier(.3,0,.8,.15)" }).finished.then(gone, gone);
    return true;
  }
  function pickLanguage(title, current, allLabel, onPick) {
    const count = {};
    dramas.forEach((d) => { const l = lang(d); if (l) count[l] = (count[l] || 0) + 1; });
    const codes = VOICES.filter((l) => count[l]).sort((a, b) => (a === UI ? -1 : b === UI ? 1 : count[b] - count[a]));
    const line = (code, label, n) => h("button.opt", { "aria-current": code === current ? "true" : null, click: () => { closeSheet(); if (code !== current) onPick(code); } },
      flag(code), h("span.grow", null, label), h("small", null, number(n)), code === current ? svg("check") : h("i.gap"));
    const waiting = loading && !codes.length;
    sheet(title, waiting ? t("loading") + "…" : t("nVoices", { n: codes.length }), [line("", allLabel, dramas.length), ...codes.map((l) => line(l, LANGS[l], count[l]))]);
  }

  /* ---------- Tab ---------- */
  const view = Object.assign({ tab: "home", voice: "", theme: "", query: "", list: "saved", y: {} }, read("view", {}, session));
  const keepView = () => write("view", view, session);
  const main = h("main"), nav = h("nav");
  const pages = {};
  let stopList = () => {};
  const TABS = [["home", "home", t("home")], ["search", "search", t("search")], ["list", "save", t("mylist")], ["account", "user", t("account")]];
  function drawNav() {
    nav.replaceChildren(...TABS.map(([id, icon, label]) => h("button" + (view.tab === id ? ".on" : ""), { "aria-current": view.tab === id ? "page" : null, click: () => goTab(id) }, h("span.pill", null, svg(icon)), h("span", null, label))));
  }
  function goTab(id) {
    if (id === view.tab) { main.scrollTo({ top: 0, behavior: "smooth" }); if (id === "search") focusSearch(); return; }
    view.y[view.tab] = main.scrollTop;
    view.tab = id; keepView(); drawNav(); draw(true);
  }
  function draw(enter) {
    stopList(); stopList = () => {};
    const page = h("div.page." + view.tab);
    pages[view.tab](page);
    main.replaceChildren(page);
    main.scrollTop = view.y[view.tab] || 0;
    if (enter) [...page.children].slice(0, 8).forEach((el, k) => anim(el, [{ opacity: 0, transform: "translateY(16px)" }, { opacity: 1, transform: "none" }], 300, { delay: calm() ? 0 : k * 25 }));
  }
  const ordered = (list) => prefs.voice ? [...list.filter((d) => lang(d) === prefs.voice), ...list.filter((d) => lang(d) !== prefs.voice)] : list;

  pages.home = (page) => {
    page.append(h("header", null, h("span.logo", null, (() => { const i = h("img", { alt: "" }); i.className = "in"; i.src = LOGO; return i; })()), h("h1", null, "PineDrama")),
      h("button.field", { click: () => { goTab("search"); focusSearch(); } }, svg("search"), h("span", null, t("hint"))));
    if (failed) { page.append(problem()); return; }
    const last = recent().find((x) => x.r.e < x.d.e || !x.r.l || x.r.p < x.r.l - 5);
    if (last) page.append(h("div.resume", null,
      h("button.open", { "aria-label": last.d.n, click: (e) => openDetail(last.d, e.currentTarget.querySelector(".poster")) }, h("div.poster", null, image(last.d.c)),
        h("div.txt", null, h("div.title", null, last.d.n), h("small", null, t("epOf", { n: last.r.e, m: last.d.e })), h("div.bar", null, h("i", { style: `width:${Math.min(100, 100 * last.r.e / (last.d.e || 1))}%` })))),
      round("play", t("continueEp", { n: last.r.e }), () => watch(last.d, last.r.e), "accent")));
    if (!trending.length) { page.append(h("h2", null, t("trending")), h("div.strip", null, [1, 2, 3].map(() => h("div.poster.ghost"))), h("h2", null, t("allDramas")), h("div.grid", null, [1, 2, 3, 4].map(() => h("div.poster.ghost")))); return; }
    page.append(h("h2", null, t("trending")), h("div.strip", null, trending.slice(0, 15).map((d, k) => h("button.trend", { "aria-label": `${k + 1}. ${d.n}`, click: (e) => openDetail(d, e.currentTarget.querySelector(".poster")) }, h("div.poster", null, image(d.c), h("b", null, String(k + 1)))))));
    const tags = {};
    dramas.forEach((d) => d.t.forEach((k) => { if (themeName(k)) tags[k] = (tags[k] || 0) + 1; }));
    const top = Object.keys(tags).sort((a, b) => tags[b] - tags[a]).slice(0, 14);
    const pick = (k) => { view.theme = k; keepView(); refill(); };
    const chips = h("div.chips"), grid = h("div.grid"), bottom = h("div");
    page.append(h("h2", null, t("allDramas")), chips, grid, bottom);
    let stop = () => {};
    const refill = () => {
      stop();
      const left = chips.scrollLeft;
      chips.replaceChildren(select(view.voice, view.voice ? LANGS[view.voice] : t("allVoices"), "", () => pickLanguage(t("pickVoice"), view.voice, t("allVoices"), (l) => { view.voice = l; keepView(); refill(); }), "mini"),
        pill(t("all"), () => pick(""), !view.theme), ...top.map((k) => pill(themeName(k), () => pick(k), view.theme === k)));
      chips.scrollLeft = left;
      const shown = view.voice || view.theme || prefs.voice ? null : new Set(trending.slice(0, 15));
      const list = ordered(dramas.filter((d) => !(shown && complete && shown.has(d)) && (!view.voice || lang(d) === view.voice) && (!view.theme || d.t.includes(view.theme))));
      grid.replaceChildren(); bottom.replaceChildren();
      if (list.length) stop = lazyList(grid, list, card, main);
      else bottom.append(loading ? h("div.spin") : empty(t("noMatch"), t("noMatchTip")));
    };
    refill();
    stopList = () => stop();
  };
  const problem = () => empty(t("failed"), t("failedTip"),
    button(t("retry"), () => { failed = false; draw(); loadCatalog(true); }), button(t("openTikTok"), showOriginal, "quiet"));
  function showOriginal() { write("original", true, session); location.reload(); }

  let searches = read("searches", []);
  let input = null;
  const focusSearch = () => { if (input) input.focus(); };
  function find(query) {
    const words = plain(query).split(" ").filter(Boolean);
    if (!words.length) return { exact: [], near: [] };
    const exact = [], near = [];
    for (const d of ordered(dramas)) {
      if (view.voice && lang(d) !== view.voice) continue;
      const name = d.q || (d.q = plain(d.n));
      if (words.every((w) => name.includes(w))) { exact.push(d); continue; }
      const text = d.r || (d.r = plain(d.d + " " + d.t.map(themeName).join(" ")));
      if (words.every((w) => name.includes(w) || text.includes(w))) near.push(d);
    }
    // Judul yang diawali kata yang dicari lebih dulu; sisanya urut paling banyak ditonton.
    const starts = (d) => (d.q.startsWith(words[0]) ? 1 : 0);
    exact.sort((a, b) => starts(b) - starts(a) || b.w - a.w); near.sort((a, b) => b.w - a.w);
    return { exact, near };
  }
  pages.search = (page) => {
    input = h("input", { type: "search", enterkeyhint: "search", placeholder: t("hint"), autocomplete: "off", "aria-label": t("hint") });
    input.value = view.query;
    const clear = round("x", t("clear"), () => { input.value = ""; update(); input.focus(); }, "flat");
    const out = h("div.out");
    page.append(h("label.field.typing", null, svg("search"), input, clear), out);
    let stop = () => {}, timer = 0;
    const keep = () => { const q = input.value.trim(); if (q.length < 2) return; searches = [q, ...searches.filter((s) => s.toLowerCase() !== q.toLowerCase())].slice(0, 6); write("searches", searches); };
    const update = () => {
      stop(); view.query = input.value; keepView();
      clear.style.visibility = input.value ? "" : "hidden";
      out.replaceChildren();
      if (!input.value.trim()) {
        if (searches.length) out.append(h("h3", null, t("recent")), ...searches.map((s) => h("div.past", null, h("button.grow", { click: () => { input.value = s; update(); } }, svg("clock"), h("span", null, s)), round("x", t("clear") + ": " + s, () => { searches = searches.filter((x) => x !== s); write("searches", searches); update(); }, "flat"))));
        const shown = ["revenge", "familyethics", "fantasy", "lovetriangle", "royalcourt", "highsociety", "action", "marriedlife", "mystery", "adventure"].filter(themeName).slice(0, 8), used = new Set();
        const tiles = shown.map((k) => { const d = dramas.filter((x) => x.t.includes(k) && !used.has(x.i)).sort((a, b) => b.w - a.w)[0]; if (d) used.add(d.i); return d && h("button.tile", { click: () => { view.theme = k; view.y.home = 0; goTab("home"); requestAnimationFrame(() => { const c = main.querySelector(".chips"); if (c) c.scrollIntoView({ block: "start" }); }); } }, h("span", null, themeName(k)), h("div.poster", null, image(d.c))); }).filter(Boolean);
        if (tiles.length) out.append(h("h3", null, t("byTheme")), h("div.tiles", null, tiles));
        return;
      }
      const { exact, near } = find(input.value);
      out.append(h("div.chips.still", null, select(view.voice, view.voice ? LANGS[view.voice] : t("allVoices"), "", () => pickLanguage(t("pickVoice"), view.voice, t("allVoices"), (l) => { view.voice = l; update(); }), "mini")));
      if (!exact.length && !near.length) { out.append(complete ? empty(t("notFound"), t("notFoundTip")) : h("div.spin")); return; }
      const box = h("div.rows"), rest = h("div.rows");
      if (exact.length) { out.append(h("small.count", null, t("matches", { n: number(exact.length) })), box); }
      if (near.length) out.append(h("h3", null, t("similar")), rest);
      const stops = [exact.length ? lazyList(box, exact, (d) => rowItem(d), main) : null, near.length ? lazyList(rest, near.slice(0, 60), (d) => rowItem(d), main) : null];
      stop = () => stops.forEach((s) => s && s());
    };
    input.addEventListener("input", () => { clearTimeout(timer); timer = setTimeout(() => { main.scrollTop = 0; update(); }, 140); });
    input.addEventListener("keydown", (e) => { if (e.key === "Enter") input.blur(); });
    input.addEventListener("change", keep);
    out.addEventListener("click", keep, true);
    update();
    stopList = () => { clearTimeout(timer); stop(); input = null; };
  };

  pages.list = (page) => {
    const pick = (l) => () => { view.list = l; keepView(); draw(); };
    page.append(h("h1", null, t("mylist")), h("div.chips.still", null, pill(t("saved"), pick("saved"), view.list === "saved"), pill(t("history"), pick("history"), view.list === "history")));
    if (view.list === "saved") {
      if (!saved.length) { page.append(empty(t("noSaved"), t("noSavedTip"))); return; }
      page.append(h("div.grid", null, saved.map((s) => card(byId.get(s.i) || s))));
      return;
    }
    const items = recent();
    if (!items.length) { page.append(empty(t("noHistory"), t("noHistoryTip"))); return; }
    page.append(h("div.rows", null, items.map(({ d, r }) => rowItem(d, t("epOf", { n: r.e, m: d.e })))));
  };

  pages.account = (page) => {
    const seg = h("div.segment", { role: "radiogroup", "aria-label": t("look") });
    const drawSeg = () => seg.replaceChildren(...[["auto", t("system")], ["light", t("light")], ["dark", t("dark")]].map(([v, l]) => h("button" + (prefs.theme === v ? ".on" : ""), { role: "radio", "aria-checked": String(prefs.theme === v), click: () => { prefs.theme = v; savePrefs(); paint(); drawSeg(); } }, l)));
    drawSeg();
    const inside = loggedIn();
    page.append(...[h("h1", null, t("account")),
      h("div.who", null, h("span.face", null, svg("user")), h("div.grow", null, h("b", null, t(inside ? "signedIn" : "signedOut")), h("small", null, t(inside ? "signedInTip" : "loginTitle"))), inside ? null : button(t("signIn"), openLogin, "small")),
      h("button.who.channel", { click: () => { location.href = CHANNEL; } }, h("span.face", null, svg("plane")), h("div.grow", null, h("b", null, t("channel")), h("small", null, t("channelTip"))), svg("right")),
      h("h3", null, t("look")), seg,
      window.pdHost ? [h("h3", null, t("appLang")), h("button.select", { click: pickAppLanguage }, svg("globe"), h("span.grow", null, I18N.choice ? langName(UI, UI) : t("system")), svg("down"))] : null,
      h("h3", null, t("prefVoice")), select(prefs.voice, prefs.voice ? LANGS[prefs.voice] : t("allVoices"), "", () => pickLanguage(t("prefVoice"), prefs.voice, t("allVoices"), (l) => { prefs.voice = l; savePrefs(); draw(); })),
      h("p.hint", null, t("prefVoiceTip")),
      toggle(t("autoNext"), prefs.next, (on) => { prefs.next = on; savePrefs(); }),
      h("button.line", { click: (e) => { searches = []; write("searches", searches); e.currentTarget.querySelector("span").textContent = t("cleared"); } }, h("span", null, t("clearSearches")), svg("right")),
      h("button.line", { click: showOriginal }, h("span", null, t("openTikTok")), svg("right")),
      inside && window.pdHost ? h("button.line", { click: askLogout }, h("span", null, t("signOut")), svg("right")) : null,
      h("p.hint", null, "PineDrama " + (window.__pdVersion || ""))].flat().filter(Boolean));
  };
  function pickAppLanguage() {
    const line = (code, label) => h("button.opt", { "aria-current": code === I18N.choice ? "true" : null, lang: code || null, click: () => { closeSheet(); if (code !== I18N.choice) tell("lang:" + code); } },
      h("span.grow", null, label), code === I18N.choice ? svg("check") : h("i.gap"));
    sheet(t("appLang"), "", [line("", t("system")), ...I18N.list.map((c) => line(c, langName({ zh: "zh-Hans", "zh-TW": "zh-Hant" }[c] || c, { zh: "zh-Hans", "zh-TW": "zh-Hant" }[c] || c)))]);
  }
  function askLogout() {
    sheet(t("signOut"), t("signOutTip"), h("div.stack", null, button(t("signOut"), () => { closeSheet(true); tell("logout"); }), button(t("cancel"), () => closeSheet(), "quiet")));
  }

  /* ---------- Detail ---------- */
  let detail = null;
  function openDetail(d, from, instant) {
    closeSheet(true);
    if (input) input.blur();
    const old = detail;
    const hero = h("div.hero", null, image(d.b || d.c));
    const scroller = h("div.detail", { "aria-label": d.n });
    detail = { el: scroller, d, from };
    const content = h("div.info");
    scroller.append(hero, content);
    const bar = round("back", t("back"), () => closeDetail(), "over");
    scroller.append(bar);
    drawInfo(content, d);
    app.append(scroller);
    if (old) old.el.remove();
    view.detail = slim(d); keepView();
    if (instant || calm()) return;
    const parts = [...content.children];
    parts.forEach((el, k) => anim(el, [{ opacity: 0, transform: "translateY(24px)" }, { opacity: 1, transform: "none" }], 380, { delay: 120 + Math.min(k, 10) * 30, easing: "cubic-bezier(.05,.7,.1,1)" }));
    if (old || !from) { anim(scroller, [{ opacity: 0 }, { opacity: 1 }], 220); return; }
    // Poster yang ditekan membesar menjadi gambar halaman ini.
    const a = from.getBoundingClientRect(), b = hero.getBoundingClientRect();
    const small = from.querySelector("img"), copy = h("div.fly", null, (() => { const i = h("img"); i.className = "in"; i.src = small ? small.currentSrc || small.src : d.c; return i; })());
    app.append(copy);
    anim(scroller, [{ opacity: 0 }, { opacity: 1 }], 260);
    anim(bar, [{ opacity: 0 }, { opacity: 1 }], 240, { delay: 160 });
    hero.style.visibility = "hidden";
    anim(copy, [{ left: a.left + "px", top: a.top + "px", width: a.width + "px", height: a.height + "px", borderRadius: "12px" }, { left: b.left + "px", top: b.top + "px", width: b.width + "px", height: b.height + "px", borderRadius: "0px" }], 380)
      .finished.finally(() => { hero.style.visibility = ""; anim(copy, [{ opacity: 1 }, { opacity: 0 }], 160, { fill: "forwards" }).finished.finally(() => copy.remove()); });
  }
  function closeDetail() {
    const s = detail;
    if (!s) return false;
    detail = null; delete view.detail; keepView();
    s.el.style.pointerEvents = "none";
    anim(s.el, [{ opacity: 1, transform: "none" }, { opacity: 0, transform: "translateY(28px)" }], 200, { fill: "forwards", easing: "ease-in" }).finished.finally(() => s.el.remove());
    if (view.tab !== "search") { view.y[view.tab] = main.scrollTop; draw(); }
    return true;
  }
  function drawInfo(box, d) {
    const past = history[d.i], next = past ? past.e : 1, all = versions(d);
    const keep = round("save", t("save"), () => { toggleSaved(d); keep.classList.toggle("on", isSaved(d)); keep.setAttribute("aria-pressed", String(isSaved(d))); anim(keep, [{ transform: "scale(.8)" }, { transform: "scale(1)" }], 220); }, isSaved(d) ? "on" : "");
    keep.setAttribute("aria-pressed", String(isSaved(d)));
    const story = h("p.story", null, d.d || t("noStory"));
    const more = h("button.link", { click: () => { const open = story.classList.toggle("open"); more.textContent = t(open ? "less" : "more"); } }, t("more"));
    if ((d.d || "").length < 130) more.style.display = "none";
    const l = lang(d);
    box.replaceChildren(h("h1", null, d.n), h("small.facts", null, [t("eps", { n: d.e }), d.w ? t("watched", { n: views(d.w) }) : ""].filter(Boolean).join(" · ")),
      h("div.act", null, button(t(past ? "continueEp" : "watchEp", { n: next }), () => watch(d, next), "", "play"), keep), story, more,
      h("h3", null, t("voice")), all.size > 1
        ? select(l, LANGS[l] || t("unknown"), t("nVoices", { n: all.size }), () => pickVersion(d, all, (o) => openDetail(o)))
        : h("div.select.fixed", null, flag(l), h("span.grow", null, LANGS[l] || t("unknown")), h("small", null, l ? t("oneVoice") : "")),
      h("h3", null, t("episodes")), episodeGrid(d.e, past ? past.e : 0, past ? past.m : 0, (n) => watch(d, n)));
  }
  function pickVersion(d, all, onPick) {
    sheet(t("pickVoice"), "", [...all].map(([l, o]) => h("button.opt", { "aria-current": o === d ? "true" : null, click: () => { closeSheet(true); if (o !== d) onPick(o); } }, flag(l), h("div.grow", null, h("div", null, LANGS[l] || l), h("small", null, o.n)), o === d ? svg("check") : h("i.gap"))));
  }
  const episodeGrid = (count, current, seen, onPick) => h("div.eps", null, Array.from({ length: count }, (_, k) => k + 1).map((n) => h("button" + (n === current ? ".on" : n <= seen ? ".seen" : ""), { "aria-label": t("episodes") + " " + n, "aria-current": n === current ? "true" : null, click: () => onPick(n) }, String(n))));

  /* ---------- Masuk ---------- */
  let login = null;
  /** `path`: halaman yang dituju setelah berhasil masuk, misalnya episode yang tadi dipilih. */
  function openLogin(path) {
    if (login) return;
    const next = "https://www.tiktok.com" + (typeof path === "string" ? path : "/shortdrama");
    if (mode === "episode") app.dataset.theme = "dark";
    const go = (way) => { write("applogin", way === "", session); location.href = "/login" + way + "?redirect_url=" + encodeURIComponent(next); };
    const fan = trending.slice(0, 3);
    login = h("div.login", null, round("back", t("back"), () => pine.ui.back()), h("div.fan", null, [fan[1], fan[2], fan[0]].filter(Boolean).map((d) => h("div.poster", null, image(d.c)))),
      h("h1", null, t("loginTitle")), h("p", null, t("loginTip")),
      button(t("viaApp"), () => go("")), button(t("viaPhone"), () => go("/phone-or-email"), "quiet"),
      h("p.hint", null, t("loginNote")));
    app.append(login);
    anim(login, [{ transform: "translateY(40px)", opacity: 0 }, { transform: "none", opacity: 1 }], 300);
  }
  function closeLogin() {
    const s = login;
    if (!s) return false;
    login = null;
    anim(s, [{ opacity: 1 }, { opacity: 0 }], 180, { fill: "forwards" }).finished.finally(() => s.remove());
    return true;
  }

  /* ---------- Buka pemutar ---------- */
  function watch(d, episode) {
    if (!loggedIn()) { write("now", slim(d), session); openLogin(`/shortdrama/episode/${d.i}/${episode || 1}`); return; }
    if (view.tab) view.y[view.tab] = main.scrollTop;
    keepView();
    write("now", slim(d), session);
    remember(d, episode, (history[d.i] || {}).e === episode ? history[d.i].p : 0, 0);
    app.append(curtain(d, episode));
    // Beri satu gambar supaya layar tunggu terlihat sebelum halaman berpindah.
    setTimeout(() => { location.href = `/shortdrama/episode/${d.i}/${episode}`; }, 200);
  }
  const curtain = (d, episode) => {
    const el = h("div.wait", null, d ? h("div.blur", null, image(d.c)) : null, h("div.spin"), h("b", null, d ? d.n : ""), h("small", null, t("epOf", { n: episode, m: d && d.e ? d.e : "…" })));
    anim(el, [{ opacity: 0 }, { opacity: 1 }], 200);
    return el;
  };

  /* ---------- Pemutar ---------- */
  function player() {
    const parts = () => (/episode\/(\d+)\/(\d+)/.exec(location.pathname) || []).slice(1);
    let [id, ep] = parts(); ep = Number(ep) || 1;
    let d = known(id) || read("now", null, session);
    if (!d || d.i !== id) d = { i: id, n: "", e: 0, d: "", t: [], w: 0, s: 0, c: "", b: "" };
    const cover = curtain(d, ep);
    const title = h("b", null, d.n), sub = h("small"), epLabel = h("span"), time = h("small", null, "00.00"), total = h("small", null, "00.00");
    const fill = h("i.fill"), knob = h("i.knob"), track = h("div.track", { dir: "ltr", role: "slider", "aria-label": t("play"), tabindex: "0" }, h("div.rail", null, fill), knob);
    const big = round("pause", t("pause"), () => toggleplay(), "big");
    const like = round("heart", t("like"), () => { press('[data-e2e="like-icon"]'); setTimeout(sync, 350); }, "over");
    const ui = h("div.player", null,
      h("div.shade.top"), h("div.shade.bottom"),
      h("div.bar", null, round("back", t("back"), leave, "over"), h("div.grow", null, title, sub)),
      big,
      h("div.controls", null, h("button.over.eps-btn", { click: episodes }, svg("list"), epLabel), round("cc", t("voiceSub"), voices, "over"), like, round("chat", t("comments"), comments, "over")),
      h("div.progress", null, h("div.times", null, time, total), track));
    app.append(ui, cover);

    const q = (s) => document.querySelector(s);
    const centre = () => {
      let best = null, gap = innerHeight / 2;
      document.querySelectorAll("video").forEach((v) => { const r = v.getBoundingClientRect(), g = Math.abs(r.top + r.height / 2 - innerHeight / 2); if (r.width > 50 && g < gap) { gap = g; best = v; } });
      return best;
    };
    /** Artikel TikTok yang memuat video yang sedang diputar; tombol aslinya (suka, komentar, menu) ada di sana. */
    const post = () => (video && video.closest("article")) || document;
    const press = (selector) => { const el = post().querySelector(selector); if (el) el.click(); return !!el; };

    let video = null, ready = false, started = Date.now(), dragging = false, savedAt = 0, resume = 0, slow = null;
    const past = history[id];
    if (past && past.e === ep && past.p > 5 && (!past.l || past.p < past.l - 8)) resume = past.p;
    const label = () => {
      title.textContent = d.n;
      sub.textContent = t("epOf", { n: ep, m: d.e || "…" }) + (lang(d) ? " · " + LANGS[lang(d)] : "");
      epLabel.textContent = `${t("episodes")} ${ep}${d.e ? "/" + d.e : ""}`;
    };
    label();
    listeners.add(() => { if (!d.n || !d.e) d = known(id) || d; label(); });

    let hideAt = 0;
    const show = (on) => { ui.classList.toggle("quiet", !on); hideAt = on ? Date.now() + 3200 : 0; };
    function toggleplay() { if (!video) return; if (video.paused) video.play().catch(() => {}); else video.pause(); show(true); }
    function icon(paused) { if (big.dataset.p === String(paused)) return; big.dataset.p = paused; big.replaceChildren(svg(paused ? "play" : "pause")); big.setAttribute("aria-label", t(paused ? "play" : "pause")); }
    function sync() {
      const el = post().querySelector('[data-e2e="like-icon"]');
      if (el) like.classList.toggle("on", el.getAttribute("aria-pressed") === "true" || !!el.querySelector('[aria-pressed="true"]'));
    }

    function step() {
      const [i, n] = parts();
      if (i && (i !== id || Number(n) !== ep)) { id = i; ep = Number(n); d = known(id) || d; resume = 0; label(); }
      const v = centre();
      if (v !== video) {
        video = v;
        // Lanjut sendiri ke episode berikutnya; kalau dimatikan, TikTok mengulang episode yang sama.
        if (v && !v.pdEnd) { v.pdEnd = true; v.addEventListener("ended", () => { if (v === video && prefs.next && ep < (d.e || 1e9)) pine.step(1); }); }
        setTimeout(sync, 300);
      }
      if (!v) return late();
      if (v.readyState >= 2 && !ready) {
        ready = true;
        if (resume && Math.abs(v.currentTime - resume) > 4 && resume < v.duration) v.currentTime = resume;
        resume = 0;
        anim(cover, [{ opacity: 1 }, { opacity: 0 }], 320, { fill: "forwards" }).finished.finally(() => cover.remove());
        if (slow) { slow.remove(); slow = null; }
        show(true); sync();
      }
      if (!ready) return late();
      if (v.muted && !document.hidden) v.muted = false;
      if (v.playbackRate !== prefs.rate) v.playbackRate = prefs.rate;
      if (v.loop === prefs.next) v.loop = !prefs.next;
      icon(v.paused);
      if (!dragging && v.duration) place(v.currentTime / v.duration);
      if (hideAt && Date.now() > hideAt && !v.paused && !dragging && !openSheet) show(false);
      if (Date.now() - savedAt > 4000 && !v.paused && d.n) { savedAt = Date.now(); remember(d, ep, v.currentTime, v.duration); }
    }
    function late() {
      // Tamu tidak pernah mendapat video: langsung minta masuk, jangan menunggu.
      if (!login && root.getAttribute("data-pd-login") === "needed" && !loggedIn() && Date.now() - started > 1200) { openLogin(location.pathname); return; }
      if (ready || slow || Date.now() - started < 15000) return;
      slow = h("div.slow", null, h("p", null, t("slow")), button(t("retry"), () => location.reload()), button(t("openTikTok"), showOriginal, "quiet"));
      cover.append(slow);
    }
    function place(part) {
      part = Math.min(1, Math.max(0, part || 0));
      fill.style.transform = `scaleX(${part})`; knob.style.left = part * 100 + "%";
      const len = video ? video.duration || 0 : 0;
      time.textContent = clock(part * len); total.textContent = clock(len);
      track.setAttribute("aria-valuetext", time.textContent + " / " + total.textContent);
    }
    const partAt = (x) => { const r = track.getBoundingClientRect(); return (x - r.left) / r.width; };
    track.addEventListener("pointerdown", (e) => { if (!video) return; dragging = true; track.setPointerCapture(e.pointerId); track.classList.add("hold"); place(partAt(e.clientX)); e.stopPropagation(); });
    track.addEventListener("pointermove", (e) => { if (dragging) { place(partAt(e.clientX)); show(true); } });
    const drop = (e) => { if (!dragging) return; dragging = false; track.classList.remove("hold"); if (video && video.duration && e.type === "pointerup") video.currentTime = Math.min(1, Math.max(0, partAt(e.clientX))) * video.duration; };
    track.addEventListener("pointerup", drop); track.addEventListener("pointercancel", drop);

    // Ketuk = tampilkan atau sembunyikan kontrol. Geser atas/bawah = ganti episode.
    let at = null;
    ui.addEventListener("touchstart", (e) => { at = e.touches.length === 1 && !e.target.closest(".track") ? { x: e.touches[0].clientX, y: e.touches[0].clientY, t: Date.now() } : null; }, { passive: true });
    ui.addEventListener("touchend", (e) => {
      if (!at) return;
      const p = e.changedTouches[0], dx = p.clientX - at.x, dy = p.clientY - at.y, dt = Date.now() - at.t;
      at = null;
      if (Math.abs(dy) > 60 && Math.abs(dy) > Math.abs(dx) * 1.5 && dt < 900) { e.preventDefault(); pine.step(dy < 0 ? 1 : -1); }
    });
    ui.addEventListener("click", (e) => { if (!e.target.closest("button, .track")) show(ui.classList.contains("quiet")); });

    /** Memakai daftar episode di panel TikTok supaya tidak perlu memuat ulang halaman; kalau gagal, muat alamatnya. */
    async function jump(n) {
      closeSheet();
      if (n === ep) return;
      const target = `/shortdrama/episode/${id}/${n}`;
      const buttons = () => [...document.querySelectorAll('[data-pd="panel"] [data-testid="short-drama-detail"] button')];
      await pine.panel(1);
      for (let k = 0; k < 12 && !buttons().length; k++) await wait(100);
      const find = () => buttons().find((b) => b.textContent.trim() === String(n));
      let one = find();
      if (!one) {
        const range = buttons().find((b) => { const m = /^(\d+)\s*[-–]\s*(\d+)$/.exec(b.textContent.trim()); return m && n >= +m[1] && n <= +m[2]; });
        // Nomornya baru muncul setelah animasi TikTok selesai (kira-kira 0,7 detik).
        if (range) { range.click(); for (let k = 0; k < 25 && !(one = find()); k++) await wait(100); }
      }
      if (one && !one.disabled) { one.click(); for (let k = 0; k < 15; k++) { await wait(100); if (location.pathname.endsWith("/" + n)) return; } }
      location.replace(target);
    }
    function episodes() {
      const rate = h("button.chip", { click: () => { const all = [1, 1.25, 1.5, 2, 0.75]; prefs.rate = all[(all.indexOf(prefs.rate) + 1) % all.length]; savePrefs(); rate.textContent = String(prefs.rate).replace(".", ",") + "x"; } }, String(prefs.rate).replace(".", ",") + "x");
      sheet(t("episodes"), d.e ? t("eps", { n: d.e }) : "", [h("div.opts", null, toggle(t("autoNext"), prefs.next, (on) => { prefs.next = on; savePrefs(); }), h("span.rate", null, t("speed"), rate)),
        episodeGrid(d.e || ep, ep, (history[id] || {}).m || 0, jump)], "tall");
    }
    function voices() {
      const all = versions(d), list = all.size ? [...all] : [["", d]];
      sheet(t("voiceSub"), "", [...list.map(([l, o]) => h("button.opt", { "aria-current": o.i === d.i ? "true" : null, click: () => { closeSheet(); if (o.i !== d.i) swap(o); } }, flag(l), h("span.grow", null, LANGS[l] || t("original")), o.i === d.i ? h("small", null, t("nowPlaying")) : null, o.i === d.i ? svg("check") : h("i.gap"))),
        h("hr"),
        toggle(t("showSub"), localStorage.getItem("enableCaption") === "1", (on) => captions((box) => { const input = box.querySelector('input[type="checkbox"]'); if (input && input.checked !== on) input.click(); })),
        h("button.line", { click: () => { closeSheet(true); captions(); } }, h("span", null, t("translate")), svg("right"))]);
    }
    /** Pengaturan subtitle ada di jendela TikTok. Dengan `act` dipakai diam-diam lalu ditutup, tanpa itu ditampilkan. */
    async function captions(act) {
      const box = () => q('[data-e2e="desktop-playback-caption-modal"]');
      root.toggleAttribute("data-pd-hush", !!act);
      press('[data-e2e="more-menu-icon"]');
      let item = null;
      for (let k = 0; k < 15 && !(item = q('[data-e2e="more-menu-popover_caption"]')); k++) await wait(80);
      if (item) item.click();
      for (let k = 0; k < 15 && !box(); k++) await wait(80);
      if (!act) { if (box()) aside(true); return; }
      if (box()) { await wait(120); act(box()); await wait(150); const x = box() && box().querySelector("button"); if (x) x.click(); await wait(350); }
      root.removeAttribute("data-pd-hush");
    }
    /** Pindah ke versi bahasa lain pada episode yang sama. */
    function swap(o) {
      write("now", slim(o), session);
      remember(o, Math.min(ep, o.e), 0, 0);
      app.append(curtain(o, ep));
      setTimeout(() => location.replace(`/shortdrama/episode/${o.i}/${Math.min(ep, o.e)}`), 200);
    }
    function comments() { aside(true); pine.openComments(() => aside(false)); }
    function leave() {
      if (video && ready && d.n) remember(d, ep, video.currentTime, video.duration);
      if (video) video.pause();
      anim(ui, [{ opacity: 1 }, { opacity: 0 }], 160, { fill: "forwards" });
      app.append(h("div.wait.bare"));
      setTimeout(() => location.replace("/shortdrama"), 120);
    }
    // requestAnimationFrame berhenti sendiri saat layar mati, jadi baterai tidak terpakai.
    let last = 0;
    (function loop(t) { if (t - last > 120) { last = t; try { step(); } catch (e) { console.warn("PineDrama:", e); } } requestAnimationFrame(loop); })(0);
    return { back: () => { leave(); return true; } };
  }
  /** Menyingkirkan kontrol kita sementara, supaya panel TikTok di bawahnya bisa dipakai. */
  function aside(on) { host.toggleAttribute("data-aside", on); }

  /* ---------- Mulai ---------- */
  let mode = null, active = null, stale = false;
  function hold() { document.querySelectorAll("video").forEach((v) => { if (!v.paused) v.pause(); }); }
  function mount() {
    const r = read("original", false, session) ? "" : route();
    if (r === mode) return;
    mode = r;
    root.toggleAttribute("data-pd-ui", !!r);
    if (r) root.setAttribute("data-pd-ui", r);
    if (!r) { host.remove(); return; }
    if (!host.isConnected) root.append(host);
    listeners.clear(); active = null; detail = login = null; openSheet = null;
    app.replaceChildren(); app.dataset.mode = r;
    paint();
    if (r === "episode") {
      const at = read("index", null);
      if (at && at.list && at.lang === I18N.lang) add(at.list);
      active = player();
      return;
    }
    app.append(main, nav);
    drawNav(); draw();
    if (view.detail) openDetail(byId.get(view.detail.i) || view.detail, null, true);
    listeners.add(() => {
      if (view.tab === "search" && input && shadow.activeElement === input && !view.query) return;
      // Jangan mengocok daftar yang sedang digulir atau dibaca; isinya disegarkan saat kembali ke atas.
      const calmDown = view.tab === "account" || detail || openSheet || main.scrollTop > 200;
      stale = calmDown && view.tab !== "account";
      view.y[view.tab] = main.scrollTop;
      if (!calmDown) draw();
      if (detail && !openSheet) drawInfo(detail.el.querySelector(".info"), detail.d = byId.get(detail.d.i) || detail.d);
    });
    main.onscroll = () => {
      app.classList.toggle("scrolled", main.scrollTop > 8);
      if (stale && main.scrollTop < 8 && !detail && !openSheet) { stale = false; view.y[view.tab] = 0; draw(); }
    };
    pageContext().then(() => pine.ui.loginChanged(), () => {});
    loadCatalog().then(() => mergeHistory());
  }
  document.addEventListener("play", (e) => { if (mode === "home" && e.target.pause) e.target.pause(); }, true);
  setInterval(() => {
    mount();
    if (mode === "home") hold();
    // Verifikasi TikTok harus tetap bisa dikerjakan pengguna.
    const check = document.querySelector('.captcha-verify-container, #captcha-verify-container-main-page, [class*="captcha_verify"], [id^="captcha_container"]');
    host.toggleAttribute("data-check", !!check); root.toggleAttribute("data-pd-check", !!check);
    if (host.hasAttribute("data-aside") && !pine.sheetOpen() && !document.querySelector('[data-e2e="desktop-playback-caption-modal"]')) { if (++quiet > 3) { quiet = 0; aside(false); } } else quiet = 0;
  }, 400);
  let quiet = 0;

  pine.ui = {
    ready: () => mode === "episode" || mode === "" || !!(trending.length || failed),
    setNight: (on) => { night = on; paint(); },
    setInsets: (top, bottom) => { host.style.setProperty("--top", top + "px"); host.style.setProperty("--bottom", bottom + "px"); },
    loginChanged: () => { if (mode === "home" && view.tab === "account" && !openSheet) draw(); if (login && loggedIn()) closeLogin(); },
    back: () => {
      if (!mode) { if (read("original", false, session) && !/episode/.test(location.pathname)) { write("original", false, session); location.replace("/shortdrama"); return true; } return false; }
      if (host.hasAttribute("data-aside")) {
        if (pine.sheetOpen()) return false; // drama.js menutup panelnya
        const x = document.querySelector('[data-e2e="desktop-playback-caption-modal"] button');
        if (x) x.click();
        aside(false); return true;
      }
      if (closeSheet()) return true;
      if (mode === "episode") return active.back();
      if (closeLogin()) return true;
      if (closeDetail()) return true;
      if (view.tab === "search" && view.query) { view.query = ""; draw(); return true; }
      if (view.tab !== "home") { goTab("home"); return true; }
      return false;
    }
  };
  // Halaman yang dipulihkan dari ingatan masih menampilkan layar tunggu lama.
  window.addEventListener("pageshow", (e) => { if (e.persisted) location.reload(); });
  mount();
})();
