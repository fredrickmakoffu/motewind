'use strict';
/* Page glue: canvas, frame loop, pointer, settings panel. */
(() => {
  const params = new URLSearchParams(location.search);
  const KEY = 'motewind-desktop';
  const scene = new Scene();
  const o = scene.options;
  try { Object.assign(o, JSON.parse(localStorage.getItem(KEY) || '{}')); } catch (e) { /* private window */ }
  for (const [k, v] of params) if (k in o && !isNaN(+v)) o[k] = +v;
  const save = () => { try { localStorage.setItem(KEY, JSON.stringify(o)); } catch (e) { /* ignore */ } };

  const canvas = document.getElementById('c');
  let renderer;
  try { renderer = new Renderer(canvas); }
  catch (e) { document.body.insertAdjacentHTML('beforeend', '<p class="err">' + e.message + '</p>'); return; }

  let dpr = 1;
  const fit = () => {
    dpr = Math.min(window.devicePixelRatio || 1, 2);
    const w = Math.max(1, Math.round(innerWidth * dpr)), h = Math.max(1, Math.round(innerHeight * dpr));
    if (canvas.width !== w || canvas.height !== h) { canvas.width = w; canvas.height = h; }
    renderer.resize(w, h); scene.resize(w, h);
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
  const pick = (key, value) => { o[key] = value; if (['mural', 'shape', 'shuffle'].includes(key)) o.pickedAt = Math.floor((Date.now() - new Date().getTimezoneOffset() * 60000) / 1000); save(); build(); };
  function select(label, key, names, groups) {
    const row = document.createElement('label'); row.className = 'row';
    const s = document.createElement('select');
    const add = (parent, from, to) => { for (let i = from; i < to; i++) { const op = document.createElement('option'); op.value = i; op.textContent = names[i]; parent.appendChild(op); } };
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
    if (o.style === 0) panel.appendChild(select('Shape', 'shape', Options.SHAPE_NAMES));
    panel.appendChild(select('Colour', 'palette', Options.PALETTE_NAMES));
    panel.appendChild(select('Pointer', 'feel', Options.FEEL_NAMES));
    panel.appendChild(select('Edge light', 'edge', Options.EDGE_NAMES));
    panel.appendChild(select('Change shape', 'shuffle', Options.SHUFFLE_NAMES));
    const more = document.createElement('details'); more.innerHTML = '<summary>Fine tune</summary>';
    more.append(select('Density', 'density', Options.DENSITY_NAMES), select('Speed', 'speed', Options.SPEED_NAMES),
      select('Glow', 'glow', Options.GLOW_NAMES), select('Grain', 'grain', Options.GRAIN_NAMES),
      select('Frame rate', 'fps', Options.FPS_NAMES), select('Fade in on show', 'wake', Options.WAKE_NAMES));
    const reset = document.createElement('button'); reset.textContent = 'Back to the defaults';
    reset.onclick = () => { Object.assign(o, Options.defaults()); save(); build(); };
    more.appendChild(reset); panel.appendChild(more);
    const hint = document.createElement('p'); hint.className = 'hint';
    hint.textContent = 'Move to part the dust, hold to gather it. F for full screen, S for this panel.';
    panel.appendChild(hint);
  }
  build();
  gear.onclick = () => { panel.classList.toggle('open'); };
  addEventListener('keydown', (e) => {
    if (e.key === 's' || e.key === 'S') panel.classList.toggle('open');
    if (e.key === 'f' || e.key === 'F') { document.fullscreenElement ? document.exitFullscreen() : document.documentElement.requestFullscreen().catch(() => {}); }
    if (e.key === 'Escape') panel.classList.remove('open');
  });
  // The wallpaper extension pauses the loop while the desktop is covered or
  // locked, then wakes the dust back in when it uncovers it.
  window.motewind = { scene, renderer, options: o, pick, setPaused(value) {
    const next = !!value;
    if (next === paused) return;
    paused = next;
    if (!paused) { last = performance.now(); lastDraw = 0; scene.wake(now()); }
  } };
})();
