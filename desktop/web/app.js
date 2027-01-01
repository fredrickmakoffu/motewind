'use strict';
/* Page glue: canvas, frame loop, pointer, settings panel. */
(() => {
  const params = new URLSearchParams(location.search);
  const KEY = 'motewind-desktop';
  const LIMITS = { density: 3, speed: 3, glow: 3, grain: 3, fps: 2, feel: 3, shuffle: 3, palette: 10,
                   shape: 6, wake: 1, edge: 2, back: 4, backAmt: 2, mural: MURALS.names.length - 1, haze: HAZES.names.length - 1, style: 4, pond: 1, pondKind: 2 };
  const wallNow = () => Math.floor((Date.now() - new Date().getTimezoneOffset() * 60000) / 1000);
  const cleanOptions = (raw) => {
    const out = {};
    if (!raw || typeof raw !== 'object') return out;
    for (const [k, max] of Object.entries(LIMITS)) {
      const v = raw[k];
      if (v === null || v === '' || typeof v === 'boolean' || !isFinite(+v)) continue;
      out[k] = Math.max(0, Math.min(max, Math.round(+v)));
    }
    const p = raw.pickedAt;
    if (p !== null && p !== '' && typeof p !== 'boolean' && isFinite(+p) && +p >= 0)
      out.pickedAt = Math.floor(+p);
    return out;
  };
  const scene = new Scene();
  const o = scene.options;
  try { Object.assign(o, cleanOptions(JSON.parse(localStorage.getItem(KEY) || '{}'))); } catch (e) { /* private window */ }
  for (const [k, v] of params) if (k in o && !isNaN(+v)) o[k] = +v;
  const shared = params.get('settings');
  if (shared) { try { Object.assign(o, cleanOptions(JSON.parse(shared))); } catch (e) { /* ignore bad url */ } }
  if (o.pondKind === 3) o.pondKind = 2;   // the removed crossing
  const save = () => {
    try { localStorage.setItem(KEY, JSON.stringify(o)); } catch (e) { /* ignore */ }
    try {
      fetch('/api/settings', { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(o) }).catch(() => {});
    } catch (e) { /* ignore */ }
  };

  const canvas = document.getElementById('c');
  let renderer;
  try { renderer = new Renderer(canvas); }
  catch (e) { document.body.insertAdjacentHTML('beforeend', '<p class="err">' + e.message + '</p>'); return; }

  let dpr = 1;
  const fit = () => {
    dpr = Math.min(window.devicePixelRatio || 1, 2);
    const w = Math.max(1, Math.round(innerWidth * dpr)), h = Math.max(1, Math.round(innerHeight * dpr));
    if (canvas.width !== w || canvas.height !== h) { canvas.width = w; canvas.height = h; }
    renderer.resize(w, h); scene.resize(w, h); scene.pond.resize(w, h, dpr);
  };
  addEventListener('resize', fit); fit();

  // ---- pointer: moving stirs, holding gathers. Idle for a moment and the stirring stops.
  let hoverTimer = 0, pressed = false;
  const now = () => performance.now() / 1000;
  const px = (e) => [e.clientX * dpr, e.clientY * dpr];
  canvas.addEventListener('pointermove', (e) => {
    const [x, y] = px(e), t = now();
    if (!scene.down) scene.touchDown(x, y, t, pressed);
    scene.touchMove(x, y, t);
    clearTimeout(hoverTimer);
    if (!pressed) hoverTimer = setTimeout(() => { if (!pressed) scene.touchUp(); }, 900);
    showUi();
  });
  canvas.addEventListener('pointerdown', (e) => { pressed = true; const [x, y] = px(e); scene.touchUp(); scene.touchDown(x, y, now(), true); });
  addEventListener('pointerup', () => { pressed = false; scene.touchUp(); });
  canvas.addEventListener('pointerleave', () => { if (!pressed) scene.touchUp(); });

  // ---- frame loop
  let last = performance.now(), lastDraw = 0, hidden = document.hidden, paused = false;
  document.addEventListener('visibilitychange', () => { hidden = document.hidden; last = performance.now(); if (!hidden) scene.wake(now()); });
  const frame = (ms) => {
    requestAnimationFrame(frame);
    if (hidden || paused) return;
    const fps = scene.touching() ? 60 : Options.FPS[o.fps];
    if (ms - lastDraw < 1000 / fps - 2) return;
    lastDraw = ms;
    const dt = Math.min(0.1, (ms - last) / 1000); last = ms;
    const wall = Math.floor((Date.now() - new Date().getTimezoneOffset() * 60000) / 1000);
    scene.update(ms / 1000, dt, wall);
    renderer.draw(scene);
  };
  scene.wake(now());
  requestAnimationFrame(frame);

  // ---- settings panel
  const panel = document.getElementById('panel'), gear = document.getElementById('gear');
  let uiTimer = 0;
  function showUi() {
    if (params.get('ui') === '0') return;
    gear.classList.add('on'); clearTimeout(uiTimer);
    uiTimer = setTimeout(() => { if (!panel.classList.contains('open')) gear.classList.remove('on'); }, 2500);
  }
  const pick = (key, value) => { o[key] = value; if (['mural', 'haze', 'shape', 'shuffle'].includes(key)) o.pickedAt = wallNow(); save(); build(); };
  // Called by the wallpaper process when settings change in the settings window.
  function applyOptions(raw) {
    const next = cleanOptions(raw);
    let changed = false, panelDirty = false, shapeChanged = false;
    for (const k of Object.keys(LIMITS)) {
      if (!(k in next) || o[k] === next[k]) continue;
      o[k] = next[k]; changed = true; panelDirty = true;
      if (['mural', 'haze', 'shape', 'shuffle'].includes(k)) shapeChanged = true;
    }
    if ('pickedAt' in next) {
      if (o.pickedAt !== next.pickedAt) { o.pickedAt = next.pickedAt; changed = true; }
    } else if (shapeChanged) {
      o.pickedAt = wallNow();
    }
    if (!changed) return;
    if (panelDirty) build();
  }
  function select(label, key, names, groups) {
    const row = document.createElement('label'); row.className = 'row';
    const s = document.createElement('select');
    const add = (parent, from, to) => { for (let i = from; i < to; i++) { if (!names[i]) continue; const op = document.createElement('option'); op.value = i; op.textContent = names[i]; parent.appendChild(op); } };
    if (groups) groups.forEach(([name, a, b]) => { const g = document.createElement('optgroup'); g.label = name; add(g, a, b); s.appendChild(g); });
    else add(s, 0, names.length);
    s.value = o[key];
    s.onchange = () => pick(key, +s.value);
    const span = document.createElement('span'); span.textContent = label;
    row.append(span, s); return row;
  }
  function build() {
    panel.textContent = '';
    const h = document.createElement('h1'); h.textContent = 'Motewind'; panel.appendChild(h);
    panel.appendChild(select('Style', 'style', Options.STYLE_NAMES));
    if (o.style === 2) panel.appendChild(select('Mural', 'mural', MURALS.names, [['Scenes', 0, 7], ['Objects', 7, MURALS.names.length]]));
    if (o.style === 3) panel.appendChild(select('Composition', 'haze', HAZES.names));
    if (o.style === 0) panel.appendChild(select('Shape', 'shape', Options.SHAPE_NAMES));
    if (o.style === 4) panel.append(select('Pond', 'pondKind', Options.POND_KIND_NAMES), select('Light', 'pond', Options.POND_NAMES));
    if (o.style === 4 && o.pondKind === 1) panel.append(select('Toads', 'toads', Options.TOAD_NAMES));
    else {
      panel.appendChild(select('Colour', 'palette', Options.PALETTE_NAMES));
      panel.appendChild(select('Grain', 'grain', Options.GRAIN_NAMES));
      panel.appendChild(select('Density', 'density', Options.DENSITY_NAMES));
    }
    panel.appendChild(select('Backdrop', 'back', Options.BACK_NAMES));
    panel.appendChild(select('Pointer', 'feel', Options.FEEL_NAMES));
    panel.appendChild(select('Edge light', 'edge', Options.EDGE_NAMES));
    panel.appendChild(select('Change shape', 'shuffle', Options.SHUFFLE_NAMES));
    const more = document.createElement('details'); more.innerHTML = '<summary>Fine tune</summary>';
    more.append(select('Speed', 'speed', Options.SPEED_NAMES),
      select('Backdrop strength', 'backAmt', Options.BACKAMT_NAMES), select('Glow', 'glow', Options.GLOW_NAMES),
      select('Frame rate', 'fps', Options.FPS_NAMES), select('Fade in on show', 'wake', Options.WAKE_NAMES));
    const reset = document.createElement('button'); reset.textContent = 'Back to the defaults';
    reset.onclick = () => { Object.assign(o, Options.defaults()); save(); build(); };
    more.appendChild(reset); panel.appendChild(more);
    const hint = document.createElement('p'); hint.className = 'hint';
    hint.textContent = o.style === 4 ? 'Click the water and the animals respond. F for full screen, S for this panel. Changes update your live wallpaper.' : 'Move to part the dust, hold to gather it. F for full screen, S for this panel. Changes update your live wallpaper.';
    panel.appendChild(hint);
  }
  build();
  if (params.get('panel') === '1') { panel.classList.add('open'); gear.classList.add('on'); }
  gear.onclick = () => { panel.classList.toggle('open'); };
  addEventListener('keydown', (e) => {
    if (e.key === 's' || e.key === 'S') panel.classList.toggle('open');
    if (e.key === 'f' || e.key === 'F') { document.fullscreenElement ? document.exitFullscreen() : document.documentElement.requestFullscreen().catch(() => {}); }
    if (e.key === 'Escape') panel.classList.remove('open');
  });
  // The wallpaper extension pauses the loop while the desktop is covered or
  // locked, then wakes the dust back in when it uncovers it.
  window.motewind = { scene, renderer, options: o, pick, applyOptions, setPaused(value) {
    const next = !!value;
    if (next === paused) return;
    paused = next;
    if (!paused) { last = performance.now(); lastDraw = 0; scene.wake(now()); }
  } };
})();
