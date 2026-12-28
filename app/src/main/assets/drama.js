/* PineDrama wrapper: menandai elemen halaman, laci episode, dan gestur geser. */
(function () {
  "use strict";
  if (window.top !== window) return;
  if (window.__pineDrama) { window.__pineDrama.apply(); return; }

  var root = document.documentElement;
  function q(sel, base) { return (base || document).querySelector(sel); }
  function mark(el, name) { if (el && el.getAttribute("data-pd") !== name) el.setAttribute("data-pd", name); }
  var TAB = '[data-testid="cinema-side-panel-tabs"] button';
  var HEADER = '[data-testid="cinema-side-panel-header"]';
  function isEpisode() { return /^\/shortdrama\/episode\//.test(location.pathname); }

  /** Leluhur dari el yang menjadi anak langsung parent. */
  function childOf(parent, el) {
    while (el && el.parentElement !== parent) el = el.parentElement;
    return el;
  }

  /** Menu samping beserta kolom kosong yang dipesannya; juga kerangka abu-abunya saat memuat. */
  function markSidenav() {
    if (q('[data-pd="sidenav"]')) return;
    var nav = q('[data-e2e="nav-foryou"], [data-e2e="side-nav-skeleton"]');
    if (!nav) return;
    // Di katalog: cabang di sebelah halaman drama.
    var page = q('[data-e2e="short-drama-page"]');
    var el = nav;
    if (page && !page.contains(nav)) {
      while (!el.parentElement.contains(page)) el = el.parentElement;
      mark(el, "sidenav");
      return;
    }
    // Di halaman lain: elemen fixed yang memuat navigasi.
    while (el && el !== document.body && getComputedStyle(el).position !== "fixed") el = el.parentElement;
    if (!el || el === document.body) return;
    var column = el.parentElement;
    mark(column.offsetWidth <= el.offsetWidth + 2 ? column : el, "sidenav");
  }

  function markPlayer() {
    var host = q('[data-e2e="anchoring-chrome-host"]');
    var player = host && host.parentElement;
    var grid = player && player.parentElement;
    if (!grid) return;
    mark(grid, "grid");
    mark(player, "player");
    for (var i = 0; i < grid.children.length; i++) {
      if (grid.children[i] !== player) mark(grid.children[i], "panel");
    }
    mark(childOf(player, q('[data-e2e="cinema-mode-exit"]', player)), "topbar");
    var next = navButtons(player);
    if (next.length) mark(childOf(player, next[0]), "episode-nav");
  }

  /** [sebelumnya, berikutnya]; urutannya tetap walau label ikut bahasa. */
  function navButtons(player) {
    var known = q('[data-pd="episode-nav"]', player);
    if (known) return known.querySelectorAll("button");
    var kids = player.children;
    for (var i = 0; i < kids.length; i++) {
      if (q("video, [data-e2e]", kids[i])) continue;
      var b = kids[i].querySelectorAll("button");
      if (b.length === 2) return b;
    }
    return [];
  }

  function sheet(open) {
    if (open) root.setAttribute("data-pd-sheet", "open");
    else root.removeAttribute("data-pd-sheet");
  }
  function sheetOpen() { return root.getAttribute("data-pd-sheet") === "open"; }

  function addButton(id, label, onClick) {
    var b = document.createElement("button");
    b.id = id;
    b.type = "button";
    b.textContent = label;
    b.addEventListener("click", onClick);
    document.body.appendChild(b);
  }

  function ensureUi() {
    if (!document.body || q("#pd-episodes")) return;
    addButton("pd-episodes", "Episode", function () { openSheet(1); });
    addButton("pd-login", "Masuk", function () { location.href = "/login?redirect_url=" + encodeURIComponent("https://www.tiktok.com/shortdrama"); });
  }

  /** Tab 0 = komentar, 1 = tentang + daftar episode. */
  function openSheet(tabIndex) {
    apply();
    var tabs = document.querySelectorAll('[data-pd="panel"] ' + TAB);
    if (tabs[tabIndex]) tabs[tabIndex].click();
    sheet(true);
  }

  var lastPath = location.pathname;
  function apply() {
    var route = isEpisode() ? "episode" : /^\/shortdrama/.test(location.pathname) ? "library" : "other";
    if (root.getAttribute("data-pd-route") !== route) {
      root.setAttribute("data-pd-route", route);
      if (route !== "episode") sheet(false);
    }
    // Episode baru dipilih dari laci: tutup laci agar videonya terlihat.
    if (location.pathname !== lastPath) { lastPath = location.pathname; sheet(false); }
    ensureUi();
    root.toggleAttribute("data-pd-ready", !!q('[data-e2e="short-drama-page"], [data-e2e="anchoring-chrome-host"], #main-content-video_detail, [data-e2e="feed-video"]'));
    if (route !== "other") markSidenav();
    if (route === "episode") markPlayer();
    // Tanpa login TikTok menampilkan gerbang masuk, bukan pemutar: tombol Episode tidak berguna.
    root.toggleAttribute("data-pd-panel", route === "episode" && !!q('[data-pd="panel"]'));
  }

  var queued = false;
  new MutationObserver(function () {
    if (queued) return;
    queued = true;
    setTimeout(function () { queued = false; apply(); }, 120);
  }).observe(document, { childList: true, subtree: true });

  // Tombol X di panel cukup menutup laci; panelnya dibiarkan agar bisa dibuka lagi.
  document.addEventListener("click", function (e) {
    var t = e.target;
    if (!t || !t.closest || !isEpisode()) return;
    var panel = t.closest('[data-pd="panel"]');
    if (panel) {
      if (t.closest(HEADER) && t.closest("button") && !t.closest(TAB)) {
        e.preventDefault(); e.stopPropagation(); sheet(false);
      }
      return;
    }
    // Ketuk di luar laci = tutup laci, tanpa ikut menjeda video.
    if (sheetOpen()) { e.preventDefault(); e.stopPropagation(); sheet(false); return; }
    if (t.closest('[data-e2e="comment-icon"]')) {
      e.preventDefault(); e.stopPropagation(); openSheet(0);
    }
  }, true);

  // Geser atas/bawah = episode berikutnya/sebelumnya.
  var start = null;
  document.addEventListener("touchstart", function (e) {
    start = null;
    if (!isEpisode() || sheetOpen() || e.touches.length !== 1) return;
    if (!e.target.closest || !e.target.closest('[data-pd="player"]')) return;
    if (e.target.closest('[data-e2e="anchoring-progress-bar"]')) return;
    start = { x: e.touches[0].clientX, y: e.touches[0].clientY, t: Date.now() };
  }, { passive: true, capture: true });
  document.addEventListener("touchend", function (e) {
    if (!start) return;
    var p = e.changedTouches[0], dx = p.clientX - start.x, dy = p.clientY - start.y, dt = Date.now() - start.t;
    start = null;
    if (Math.abs(dy) < 60 || Math.abs(dy) < Math.abs(dx) * 1.5 || dt > 900) return;
    var player = q('[data-pd="player"]');
    var btn = player && navButtons(player)[dy < 0 ? 1 : 0];
    if (btn && !btn.disabled) btn.click();
  }, { passive: true, capture: true });

  // Pengawas video beku: suara jalan (currentTime maju) tetapi tidak ada frame baru yang tampil.
  // Tahap 1-2: lompat sedikit supaya decoder dikosongkan. Tahap 3: muat ulang dengan batas 540p.
  var watched = null, frames = 0, lastFrames = 0, lastTime = 0, still = 0, attempts = 0, healthy = 0;
  function frameCount(v) {
    if (v.requestVideoFrameCallback) return frames;
    return v.getVideoPlaybackQuality ? v.getVideoPlaybackQuality().totalVideoFrames : -1;
  }
  function watch(v) {
    watched = v; frames = 0; still = 0; attempts = 0; healthy = 0;
    if (v) {
      if (v.requestVideoFrameCallback) v.requestVideoFrameCallback(function onFrame() {
        if (watched !== v) return;
        frames++;
        v.requestVideoFrameCallback(onFrame);
      });
      lastFrames = frameCount(v); lastTime = v.currentTime;
    }
  }
  function playingVideo() {
    var all = document.querySelectorAll("video");
    for (var i = 0; i < all.length; i++) {
      var v = all[i], r = v.getBoundingClientRect();
      var middle = r.top + r.height / 2;
      if (!v.paused && !v.ended && r.width > 50 && middle > 0 && middle < innerHeight) return v;
    }
    return null;
  }
  setInterval(function () {
    if (document.hidden) { still = 0; return; }
    var v = playingVideo();
    if (v !== watched) { watch(v); return; }
    if (!v) return;
    var count = frameCount(v), moved = v.currentTime - lastTime;
    var frozen = count >= 0 && count === lastFrames && moved > 0.4 && !v.seeking;
    lastFrames = count; lastTime = v.currentTime;
    if (!frozen) {
      still = 0;
      if (moved > 0.4 && ++healthy > 20) attempts = 0;
      return;
    }
    healthy = 0;
    if (++still < 3) return;
    still = 0; attempts++;
    root.setAttribute("data-pd-unfreeze", attempts);
    if (attempts <= 2) { v.currentTime = Math.max(0, v.currentTime - 0.2); return; }
    try {
      if (localStorage.getItem("pd-cap") === "540") return;
      localStorage.setItem("pd-cap", "540");
      location.reload();
    } catch (e) { /* penyimpanan diblokir: jangan memuat ulang berulang-ulang */ }
  }, 1000);

  window.__pineDrama = {
    apply: apply,
    setInsets: function (top, bottom) {
      root.style.setProperty("--pd-top", top + "px");
      root.style.setProperty("--pd-bottom", bottom + "px");
    },
    setLoggedIn: function (yes) { root.setAttribute("data-pd-login", yes ? "ok" : "needed"); },
    /** Tombol kembali Android: tutup laci, lalu keluar dari pemutar. True bila sudah ditangani. */
    back: function () {
      // Jendela login TikTok menutupi halaman: kembali = tutup jendelanya, bukan keluar aplikasi.
      var close = q('[role="dialog"]') && q('[data-e2e="modal-close-inner-button"]');
      if (close) { close.click(); return true; }
      if (sheetOpen()) { sheet(false); return true; }
      var exit = isEpisode() && q('[data-e2e="cinema-mode-exit"]');
      if (!exit) return false;
      exit.click();
      return true;
    }
  };
  apply();
})();
