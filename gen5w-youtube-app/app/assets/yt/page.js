/*
 * Runs in YouTube's page. The app talks to it through a native port named "yt":
 *   app -> page: {cmd:"full"}, {cmd:"exitfull"}, {cmd:"driving", on:true|false}, {cmd:"quality"},
 *                {cmd:"volume", level:0-200} (YouTube's own volume, % of the car's)
 *   page -> app: {ev:"full", on:true|false}
 * A video that starts playing on a watch page goes full screen by itself (parked only). Leaving full
 * screen by hand keeps that video out of full screen until another video is opened.
 * Full screen without a tap needs the engine pref full-screen-api.allow-trusted-requests-only = false.
 */
(function () {
  var port = null, driving = false, keptOut = null;

  /*
   * YouTube's own volume. Up to 100% the video's own volume turns it down. Past 100% the video goes through a
   * Web Audio gain stage; a video once routed there stays there (Web Audio can't unhook it), with its own volume
   * at 1 and the gain doing the work.
   */
  var level = 100, ctx = null, routed = [];

  function gainOf(v) {
    for (var i = 0; i < routed.length; i++) if (routed[i].v === v) return routed[i].g;
    return null;
  }

  function route(v) {
    try {
      if (!ctx) ctx = new (window.AudioContext || window.webkitAudioContext)();
      var src = ctx.createMediaElementSource(v), g = ctx.createGain();
      src.connect(g);
      g.connect(ctx.destination);
      routed.push({ v: v, g: g });
      return g;
    } catch (e) { return null; }
  }

  function applyVolume() {
    var vs = document.getElementsByTagName("video"), x = level / 100;
    for (var i = 0; i < vs.length; i++) {
      var v = vs[i], g = gainOf(v);
      if (!g && x > 1) g = route(v);
      try {
        if (g) { v.volume = 1; g.gain.value = x; }
        else v.volume = Math.max(0, Math.min(1, x));
      } catch (e) { }
    }
    if (ctx && ctx.state === "suspended") { try { ctx.resume(); } catch (e) { } }
  }

  function post(o) { try { if (port) port.postMessage(o); } catch (e) { } }

  try {
    port = browser.runtime.connectNative("yt");
    port.onMessage.addListener(function (m) {
      if (!m) return;
      if (m.cmd === "full") { keptOut = null; full(); }
      else if (m.cmd === "exitfull") exitFull();
      else if (m.cmd === "driving") { driving = !!m.on; if (driving) exitFull(); }
      else if (m.cmd === "quality") quality();
      else if (m.cmd === "volume") { level = Math.max(0, Math.min(200, m.level | 0)); applyVolume(); }
    });
  } catch (e) { }

  function watching() { return location.pathname.indexOf("/watch") === 0; }

  function video() {
    var vs = document.getElementsByTagName("video");
    for (var i = 0; i < vs.length; i++) { var r = vs[i].getBoundingClientRect(); if (r.width > 100 && r.height > 60) return vs[i]; }
    return null;
  }

  /* YouTube's player: the outermost box around the video that is the video's size (holds its controls) */
  function player(v) {
    var r = v.getBoundingClientRect(), best = v;
    for (var p = v.parentElement; p && p !== document.body; p = p.parentElement) {
      var q = p.getBoundingClientRect();
      if (Math.abs(q.width - r.width) <= 4 && Math.abs(q.height - r.height) <= 4) best = p;
      else if (q.width > r.width + 4 || q.height > r.height + 4) break;
    }
    return best;
  }

  function full() {
    if (driving || document.fullscreenElement || !watching()) return;
    var v = video();
    if (!v) return;
    var p = player(v);
    try { var r = p.requestFullscreen(); if (r && r.catch) r.catch(function () { }); } catch (e) { }
  }

  function exitFull() {
    if (!document.fullscreenElement) return;
    try { var r = document.exitFullscreen(); if (r && r.catch) r.catch(function () { }); } catch (e) { }
  }

  /* YouTube's own settings menu in the player (quality is in there). Test build: found by its label. */
  function quality() {
    var v = video();
    var root = v ? player(v) : document;
    var bs = root.querySelectorAll("button,[role=button]");
    for (var i = 0; i < bs.length; i++) {
      var l = (bs[i].getAttribute("aria-label") || "").toLowerCase();
      if (l.indexOf("settings") >= 0 || l.indexOf("quality") >= 0) { bs[i].click(); return; }
    }
  }

  // a new video, or YouTube setting its own volume, gets ours again
  ["play", "loadedmetadata", "volumechange"].forEach(function (t) {
    document.addEventListener(t, function (e) {
      var v = e.target;
      if (!v || v.tagName !== "VIDEO") return;
      var want = gainOf(v) ? 1 : Math.max(0, Math.min(1, level / 100));
      if (t !== "volumechange" || Math.abs(v.volume - want) > 0.001) applyVolume();
    }, true);
  });

  document.addEventListener("play", function (e) {
    var v = e.target;
    if (!v || v.tagName !== "VIDEO" || v.muted) return;      // muted previews in lists don't count
    if (keptOut === location.href) return;
    setTimeout(full, 400);
  }, true);

  document.addEventListener("fullscreenchange", function () {
    var on = !!document.fullscreenElement;
    if (!on && watching()) keptOut = location.href;           // left by hand: not again for this video
    post({ ev: "full", on: on });
  });
})();
