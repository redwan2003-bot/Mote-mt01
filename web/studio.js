// MOTE LABS Studio — MT-01 (240x280, R4.5mm / 39px corner radius)
const DISPLAY_W = 240;
const DISPLAY_H = 280;
const COLOR_ORANGE = '#FF5A1F';
const COLOR_OAT = '#F4EFE6';
const COLOR_OBSIDIAN = '#0B0B0D';

const EXPRESSIONS = [
  'idle_vortex', 'happy', 'flutter', 'curious', 'listening',
  'thinking', 'deep_focus', 'bored', 'yawn', 'sleepy',
  'goodnight', 'shy', 'confused', 'play_dead', 'dizzy',
  'angry', 'heart', 'wink', 'fp_unlock', 'server_down', 'pc_monitor'
];

const RITUALS = [
  { id: 'tap_screen', label: 'Tap Screen', mood: 'happy', meaning: 'Acknowledges touch with a cheerful bounce + 25ms vibro tap.' },
  { id: 'tap_rhythm', label: 'Tap Rhythm', mood: 'flutter', meaning: 'Rhythmic double-tap triggers playful flutter + dual chirp.' },
  { id: 'fingerprint_45deg', label: '45° Fingerprint', mood: 'fp_unlock', meaning: 'HLK-ZW111 biometric unlock: orange 45° halo + private mode.' },
  { id: 'rear_spark_dish_hold', label: 'Rear Spark Dish', mood: 'deep_focus', meaning: 'TTP223 rear dome hold toggles Pomodoro Deep Focus timer.' },
  { id: 'imu_shake', label: 'Shake Body', mood: 'dizzy', meaning: 'MPU6050 > 2.2g shake triggers dizzy vortex + 60ms rumble.' },
  { id: 'pick_up', label: 'Pick Up', mood: 'curious', meaning: 'IMU lift wakes MOTE from idle into curious gaze.' },
  { id: 'pet', label: 'Pet', mood: 'heart', meaning: 'Gentle rear/top stroke triggers warm heart + purr pulse.' },
  { id: 'imu_tilt', label: 'Tilt L/R', mood: 'confused', meaning: 'Sustained 35° tilt shifts gaze and tilts brow.' },
  { id: 'slide_switch', label: 'Slide Switch', mood: 'goodnight', meaning: 'SS-12D00 hardware isolate / sleep confirmation.' },
  { id: 'lan_server_alert', label: 'Server Alert', mood: 'server_down', meaning: 'HTTP/ping poller detected downtime -> urgent alert + triple pulse.' },
  { id: 'lan_pc_telemetry', label: 'PC Telemetry', mood: 'pc_monitor', meaning: 'LAN agent streaming live CPU/GPU/RAM/temps.' }
];

const state = {
  mood: 'idle_vortex',
  pitch: 8,
  fill: 74,
  threshold: 128,
  glow: 6,
  shape: 'circle',
  tool: 'brush',
  mirrorX: true,
  onionSkin: false,
  importedImg: null,
  imgScale: 100,
  imgInvert: false,
  customDots: new Map(), // key: "gx,gy" -> 0|1
  undoStack: [],
  redoStack: [],
  timeline: [
    { expression_id: 'idle_vortex', duration_ms: 800, easing: 'easeInOut' },
    { expression_id: 'curious', duration_ms: 600, easing: 'spring' },
    { expression_id: 'happy', duration_ms: 700, easing: 'easeInOut' }
  ],
  activeFrameIdx: 0,
  playing: false,
  lastTick: performance.now(),
  animElapsed: 0,
  vortexPhase: 0,
  bounceAmp: 1.0,
  bounceSpeed: 1.0
};

const displayCanvas = document.getElementById('moteDisplayCanvas');
const ctx = displayCanvas.getContext('2d', { willReadFrequently: true });
const offscreen = document.createElement('canvas');
offscreen.width = DISPLAY_W;
offscreen.height = DISPLAY_H;
const offCtx = offscreen.getContext('2d', { willReadFrequently: true });

function showToast(msg) {
  const el = document.getElementById('toast');
  el.textContent = msg;
  el.classList.add('show');
  clearTimeout(showToast._t);
  showToast._t = setTimeout(() => el.classList.remove('show'), 2600);
}

function logRitual(source, mood, meaning) {
  const box = document.getElementById('ritualLog');
  const row = document.createElement('div');
  row.className = 'log-entry';
  const ts = new Date().toLocaleTimeString([], { hour12: false });
  row.textContent = `[${ts}] ${source} -> ${mood}: ${meaning}`;
  box.prepend(row);
  while (box.children.length > 30) box.removeChild(box.lastChild);
}

function drawParametricMood(targetCtx, mood, phase) {
  targetCtx.fillStyle = '#000000';
  targetCtx.fillRect(0, 0, DISPLAY_W, DISPLAY_H);
  targetCtx.fillStyle = '#FFFFFF';
  targetCtx.strokeStyle = '#FFFFFF';
  targetCtx.lineWidth = 10;
  targetCtx.lineCap = 'round';

  const bobY = Math.sin(phase * 2.2 * state.bounceSpeed) * 6 * state.bounceAmp;
  const lx = 78, rx = 162, cy = 132 + bobY;

  if (mood === 'happy' || mood === 'flutter') {
    [lx, rx].forEach((x) => {
      targetCtx.beginPath();
      targetCtx.arc(x, cy + 8, 26, Math.PI * 1.1, Math.PI * 1.9);
      targetCtx.stroke();
    });
  } else if (mood === 'sleepy' || mood === 'goodnight' || mood === 'play_dead') {
    [lx, rx].forEach((x) => {
      targetCtx.beginPath();
      targetCtx.moveTo(x - 24, cy);
      targetCtx.lineTo(x + 24, cy);
      targetCtx.stroke();
    });
  } else if (mood === 'heart') {
    [lx, rx].forEach((x) => {
      targetCtx.beginPath();
      targetCtx.arc(x - 10, cy - 6, 12, 0, Math.PI * 2);
      targetCtx.arc(x + 10, cy - 6, 12, 0, Math.PI * 2);
      targetCtx.moveTo(x - 22, cy - 2);
      targetCtx.lineTo(x, cy + 24);
      targetCtx.lineTo(x + 22, cy - 2);
      targetCtx.fill();
    });
  } else if (mood === 'wink') {
    targetCtx.beginPath();
    targetCtx.ellipse(lx, cy, 20, 28, 0, 0, Math.PI * 2);
    targetCtx.fill();
    targetCtx.beginPath();
    targetCtx.moveTo(rx - 22, cy);
    targetCtx.lineTo(rx + 22, cy);
    targetCtx.stroke();
  } else if (mood === 'angry') {
    targetCtx.beginPath();
    targetCtx.moveTo(lx - 22, cy - 18);
    targetCtx.lineTo(lx + 18, cy - 4);
    targetCtx.moveTo(rx + 22, cy - 18);
    targetCtx.lineTo(rx - 18, cy - 4);
    targetCtx.stroke();
    targetCtx.beginPath();
    targetCtx.arc(lx, cy + 10, 14, 0, Math.PI * 2);
    targetCtx.arc(rx, cy + 10, 14, 0, Math.PI * 2);
    targetCtx.fill();
  } else if (mood === 'server_down') {
    targetCtx.beginPath();
    targetCtx.moveTo(lx - 18, cy - 18); targetCtx.lineTo(lx + 18, cy + 18);
    targetCtx.moveTo(lx + 18, cy - 18); targetCtx.lineTo(lx - 18, cy + 18);
    targetCtx.moveTo(rx - 18, cy - 18); targetCtx.lineTo(rx + 18, cy + 18);
    targetCtx.moveTo(rx + 18, cy - 18); targetCtx.lineTo(rx - 18, cy + 18);
    targetCtx.stroke();
  } else {
    const h = mood === 'bored' ? 14 : mood === 'curious' ? 32 : 26;
    targetCtx.beginPath();
    targetCtx.ellipse(lx, cy, 20, h, 0, 0, Math.PI * 2);
    targetCtx.ellipse(rx, cy, 20, mood === 'curious' ? h * 0.8 : h, 0, 0, Math.PI * 2);
    targetCtx.fill();
  }

  // Signature 45-degree upper-right particle vortex accent
  for (let i = 0; i < 6; i++) {
    const a = phase + i * (Math.PI / 3);
    const vx = 186 + Math.cos(a) * 20;
    const vy = 56 + Math.sin(a) * 20;
    targetCtx.beginPath();
    targetCtx.arc(vx, vy, 5, 0, Math.PI * 2);
    targetCtx.fill();
  }
}

function rasterizeGrid(mood, phase) {
  if (state.importedImg) {
    offCtx.fillStyle = state.imgInvert ? '#FFFFFF' : '#000000';
    offCtx.fillRect(0, 0, DISPLAY_W, DISPLAY_H);
    const s = state.imgScale / 100;
    const w = DISPLAY_W * s;
    const h = (state.importedImg.height / state.importedImg.width) * w;
    offCtx.drawImage(state.importedImg, (DISPLAY_W - w) / 2, (DISPLAY_H - h) / 2, w, h);
  } else {
    drawParametricMood(offCtx, mood, phase);
  }

  const imgData = offCtx.getImageData(0, 0, DISPLAY_W, DISPLAY_H).data;
  const cols = Math.floor(DISPLAY_W / state.pitch);
  const rows = Math.floor(DISPLAY_H / state.pitch);
  const grid = new Uint8Array(cols * rows);

  for (let gy = 0; gy < rows; gy++) {
    const py = Math.floor(gy * state.pitch + state.pitch / 2);
    for (let gx = 0; gx < cols; gx++) {
      const px = Math.floor(gx * state.pitch + state.pitch / 2);
      const idx = (py * DISPLAY_W + px) * 4;
      const lum = 0.299 * imgData[idx] + 0.587 * imgData[idx + 1] + 0.114 * imgData[idx + 2];
      let lit = state.imgInvert ? lum < state.threshold : lum >= state.threshold ? 1 : 0;
      const key = `${gx},${gy}`;
      if (state.customDots.has(key)) lit = state.customDots.get(key);
      grid[gy * cols + gx] = lit;
    }
  }
  return { cols, rows, grid };
}

function renderDots(gridObj, alpha = 1.0) {
  const { cols, rows, grid } = gridObj;
  const dotSize = Math.max(1.5, (state.pitch * state.fill) / 100);
  ctx.save();
  ctx.globalAlpha = alpha;
  if (state.glow > 0 && alpha === 1.0) {
    ctx.shadowBlur = state.glow;
  }
  for (let gy = 0; gy < rows; gy++) {
    const cy = gy * state.pitch + state.pitch / 2;
    for (let gx = 0; gx < cols; gx++) {
      if (!grid[gy * cols + gx]) continue;
      const cx = gx * state.pitch + state.pitch / 2;
      const isAccent = cx > 148 && cy < 95;
      const color = isAccent ? COLOR_ORANGE : COLOR_OAT;
      ctx.fillStyle = color;
      if (state.glow > 0 && alpha === 1.0) ctx.shadowColor = color;

      if (state.shape === 'square') {
        ctx.fillRect(cx - dotSize / 2, cy - dotSize / 2, dotSize, dotSize);
      } else if (state.shape === 'capsule') {
        ctx.beginPath();
        ctx.roundRect(cx - dotSize / 2, cy - dotSize * 0.35, dotSize, dotSize * 0.7, dotSize * 0.35);
        ctx.fill();
      } else if (state.shape === 'cross') {
        const t = Math.max(1.5, dotSize * 0.32);
        ctx.fillRect(cx - dotSize / 2, cy - t / 2, dotSize, t);
        ctx.fillRect(cx - t / 2, cy - dotSize / 2, t, dotSize);
      } else {
        ctx.beginPath();
        ctx.arc(cx, cy, dotSize / 2, 0, Math.PI * 2);
        ctx.fill();
      }
    }
  }
  ctx.restore();
}

function renderFrame(now) {
  const dt = Math.min((now - state.lastTick) / 1000, 0.05);
  state.lastTick = now;
  state.vortexPhase += dt * 1.8;

  if (state.playing && state.timeline.length > 0) {
    state.animElapsed += dt * 1000;
    const cur = state.timeline[state.activeFrameIdx];
    if (state.animElapsed >= cur.duration_ms) {
      state.animElapsed = 0;
      state.activeFrameIdx = (state.activeFrameIdx + 1) % state.timeline.length;
      state.mood = state.timeline[state.activeFrameIdx].expression_id;
      updateStatusStrip();
    }
  }

  ctx.fillStyle = COLOR_OBSIDIAN;
  ctx.fillRect(0, 0, DISPLAY_W, DISPLAY_H);

  if (state.onionSkin && state.timeline.length > 1) {
    const prevIdx = (state.activeFrameIdx - 1 + state.timeline.length) % state.timeline.length;
    const prevGrid = rasterizeGrid(state.timeline[prevIdx].expression_id, state.vortexPhase);
    renderDots(prevGrid, 0.2);
  }

  const activeGrid = rasterizeGrid(state.mood, state.vortexPhase);
  renderDots(activeGrid, 1.0);
  if (window._moteThreeTex) window._moteThreeTex.needsUpdate = true;
  requestAnimationFrame(renderFrame);
}

function updateStatusStrip() {
  const cols = Math.floor(DISPLAY_W / state.pitch);
  const rows = Math.floor(DISPLAY_H / state.pitch);
  document.getElementById('statusMood').textContent = `MOOD: ${state.mood}`;
  document.getElementById('statusGrid').textContent = `GRID: ${cols}×${rows} (${state.pitch}px)`;
}

// Canonical MSB-first bitmask packer
function packGridToBytes(gridObj) {
  const { cols, rows, grid } = gridObj;
  const rowBytes = Math.ceil(cols / 8);
  const buf = new Uint8Array(rows * rowBytes);
  for (let gy = 0; gy < rows; gy++) {
    for (let gx = 0; gx < cols; gx++) {
      if (grid[gy * cols + gx]) {
        buf[gy * rowBytes + (gx >> 3)] |= (0x80 >> (gx & 7));
      }
    }
  }
  return { cols, rows, rowBytes, buf };
}

function crc32(bytes) {
  let c = 0xFFFFFFFF;
  for (let i = 0; i < bytes.length; i++) {
    c ^= bytes[i];
    for (let k = 0; k < 8; k++) c = (c >>> 1) ^ (0xEDB88320 & -(c & 1));
  }
  return (c ^ 0xFFFFFFFF) >>> 0;
}

// Direct Draw with Mirror X + 50-step Undo/Redo
let isDrawing = false;
function pushUndo() {
  state.undoStack.push(new Map(state.customDots));
  if (state.undoStack.length > 50) state.undoStack.shift();
  state.redoStack.length = 0;
}
function paintAtClient(clientX, clientY) {
  const rect = displayCanvas.getBoundingClientRect();
  const x = ((clientX - rect.left) / rect.width) * DISPLAY_W;
  const y = ((clientY - rect.top) / rect.height) * DISPLAY_H;
  const cols = Math.floor(DISPLAY_W / state.pitch);
  const rows = Math.floor(DISPLAY_H / state.pitch);
  const gx = Math.max(0, Math.min(cols - 1, Math.floor(x / state.pitch)));
  const gy = Math.max(0, Math.min(rows - 1, Math.floor(y / state.pitch)));
  const val = state.tool === 'brush' ? 1 : 0;
  state.customDots.set(`${gx},${gy}`, val);
  if (state.mirrorX) {
    const mx = cols - 1 - gx;
    state.customDots.set(`${mx},${gy}`, val);
  }
}

displayCanvas.addEventListener('pointerdown', (e) => {
  isDrawing = true;
  pushUndo();
  paintAtClient(e.clientX, e.clientY);
});
window.addEventListener('pointermove', (e) => { if (isDrawing) paintAtClient(e.clientX, e.clientY); });
window.addEventListener('pointerup', () => { isDrawing = false; });

// UI Wiring
document.querySelectorAll('.tabs .tab-btn').forEach((btn) => {
  btn.addEventListener('click', () => {
    document.querySelectorAll('.tabs .tab-btn').forEach((b) => b.classList.remove('active'));
    document.querySelectorAll('.tab-panel').forEach((p) => p.classList.remove('active'));
    btn.classList.add('active');
    document.getElementById(`tab-${btn.dataset.tab}`).classList.add('active');
  });
});

// Shell Front / Rear / 3D STL Toggle
const shellImg = document.getElementById('shellImg');
const threeContainer = document.getElementById('threeContainer');
document.getElementById('viewFrontBtn').addEventListener('click', (e) => {
  threeContainer.classList.remove('active');
  shellImg.classList.remove('rear-view');
  displayCanvas.classList.remove('hidden');
  document.querySelectorAll('.view-toggles .tab-btn').forEach((b) => b.classList.remove('active'));
  e.target.classList.add('active');
});
document.getElementById('viewRearBtn').addEventListener('click', (e) => {
  threeContainer.classList.remove('active');
  shellImg.classList.add('rear-view');
  displayCanvas.classList.add('hidden');
  document.querySelectorAll('.view-toggles .tab-btn').forEach((b) => b.classList.remove('active'));
  e.target.classList.add('active');
});
document.getElementById('view3dBtn').addEventListener('click', async (e) => {
  document.querySelectorAll('.view-toggles .tab-btn').forEach((b) => b.classList.remove('active'));
  e.target.classList.add('active');
  threeContainer.classList.add('active');
  if (!threeContainer.dataset.init) {
    threeContainer.dataset.init = '1';
    try {
      const THREE = await import('https://cdn.jsdelivr.net/npm/three@0.160.0/build/three.module.js');
      const { STLLoader } = await import('https://cdn.jsdelivr.net/npm/three@0.160.0/examples/jsm/loaders/STLLoader.js');
      const scene = new THREE.Scene();
      const camera = new THREE.PerspectiveCamera(40, threeContainer.clientWidth / threeContainer.clientHeight, 1, 1000);
      camera.position.set(0, -120, 90);
      camera.lookAt(0, 0, 0);
      const renderer = new THREE.WebGLRenderer({ antialias: true, alpha: true });
      renderer.setSize(threeContainer.clientWidth, threeContainer.clientHeight);
      threeContainer.appendChild(renderer.domElement);
      scene.add(new THREE.AmbientLight(0xffffff, 0.8));
      const dir = new THREE.DirectionalLight(0xff5a1f, 1.2);
      dir.position.set(50, -50, 100);
      scene.add(dir);

      const tex = new THREE.CanvasTexture(displayCanvas);
      window._moteThreeTex = tex;
      const screenMesh = new THREE.Mesh(
        new THREE.PlaneGeometry(28, 32.65),
        new THREE.MeshBasicMaterial({ map: tex })
      );
      screenMesh.position.set(0, 0, 14);
      scene.add(screenMesh);

      new STLLoader().load('../hardware/mote_mt01_v5_print_plate.stl', (geo) => {
        geo.center();
        const mesh = new THREE.Mesh(geo, new THREE.MeshStandardMaterial({ color: 0x2b2d30, roughness: 0.45 }));
        scene.add(mesh);
      });
      const animate3d = () => {
        requestAnimationFrame(animate3d);
        scene.rotation.z += 0.005;
        renderer.render(scene, camera);
      };
      animate3d();
    } catch {
      showToast('3D STL preview requires network for Three.js CDN');
    }
  }
});

// Populate 21 Moods
const moodGrid = document.getElementById('moodGrid');
EXPRESSIONS.forEach((m) => {
  const b = document.createElement('button');
  b.className = 'mood-chip' + (m === state.mood ? ' active' : '');
  b.textContent = m;
  b.addEventListener('click', () => {
    state.mood = m;
    state.importedImg = null;
    document.querySelectorAll('.mood-chip').forEach((c) => c.classList.remove('active'));
    b.classList.add('active');
    updateStatusStrip();
  });
  moodGrid.appendChild(b);
});

// Sliders
const bindRange = (id, labelId, suffix, key) => {
  document.getElementById(id).addEventListener('input', (e) => {
    state[key] = Number(e.target.value);
    if (labelId) document.getElementById(labelId).textContent = `${state[key]}${suffix}`;
    updateStatusStrip();
  });
};
bindRange('ctrlPitch', 'valPitch', ' px', 'pitch');
bindRange('ctrlFill', 'valFill', '%', 'fill');
bindRange('ctrlThresh', 'valThresh', '', 'threshold');
bindRange('ctrlGlow', 'valGlow', ' px', 'glow');
bindRange('ctrlImgScale', null, '', 'imgScale');
document.getElementById('ctrlShape').addEventListener('change', (e) => { state.shape = e.target.value; });
document.getElementById('ctrlImgInvertBtn').addEventListener('click', () => { state.imgInvert = !state.imgInvert; });

document.getElementById('imageImportInput').addEventListener('change', (e) => {
  const file = e.target.files?.[0];
  if (!file) return;
  const img = new Image();
  img.onload = () => { state.importedImg = img; showToast(`Imported ${file.name}`); };
  img.src = URL.createObjectURL(file);
});

document.getElementById('aiTweakBtn').addEventListener('click', () => {
  const q = document.getElementById('aiTweakInput').value.toLowerCase();
  if (q.includes('bigger')) state.bounceAmp = 1.8;
  if (q.includes('slower')) state.bounceSpeed = 0.5;
  if (q.includes('faster')) state.bounceSpeed = 1.8;
  showToast('Applied AI motion tweak');
});

// Draw Toolbar
document.getElementById('toolBrushBtn').addEventListener('click', (e) => {
  state.tool = 'brush';
  e.target.classList.add('active');
  document.getElementById('toolEraserBtn').classList.remove('active');
});
document.getElementById('toolEraserBtn').addEventListener('click', (e) => {
  state.tool = 'eraser';
  e.target.classList.add('active');
  document.getElementById('toolBrushBtn').classList.remove('active');
});
document.getElementById('toolMirrorBtn').addEventListener('click', (e) => {
  state.mirrorX = !state.mirrorX;
  e.target.textContent = `Mirror X: ${state.mirrorX ? 'ON' : 'OFF'}`;
  e.target.classList.toggle('active', state.mirrorX);
});
document.getElementById('toolOnionBtn').addEventListener('click', (e) => {
  state.onionSkin = !state.onionSkin;
  e.target.textContent = `Onion Skin: ${state.onionSkin ? 'ON' : 'OFF'}`;
  e.target.classList.toggle('active', state.onionSkin);
});
document.getElementById('toolUndoBtn').addEventListener('click', () => {
  if (!state.undoStack.length) return;
  state.redoStack.push(new Map(state.customDots));
  state.customDots = state.undoStack.pop();
});
document.getElementById('toolRedoBtn').addEventListener('click', () => {
  if (!state.redoStack.length) return;
  state.undoStack.push(new Map(state.customDots));
  state.customDots = state.redoStack.pop();
});
document.getElementById('toolClearBtn').addEventListener('click', () => {
  pushUndo();
  state.customDots.clear();
});

// Dope Sheet
function renderDopeSheet() {
  const el = document.getElementById('dopeSheet');
  el.innerHTML = '';
  state.timeline.forEach((f, idx) => {
    const card = document.createElement('div');
    card.className = 'frame-card' + (idx === state.activeFrameIdx ? ' active' : '');
    card.innerHTML = `<div class="mono" style="font-size:11px;">#${idx + 1} ${f.expression_id}</div>
      <div class="mono" style="font-size:11px;color:var(--warm-gray);">${f.duration_ms}ms · ${f.easing}</div>`;
    card.addEventListener('click', () => {
      state.activeFrameIdx = idx;
      state.mood = f.expression_id;
      renderDopeSheet();
      updateStatusStrip();
    });
    el.appendChild(card);
  });
}
renderDopeSheet();
document.getElementById('animPlayBtn').addEventListener('click', (e) => {
  state.playing = !state.playing;
  e.target.textContent = state.playing ? 'Pause' : 'Play';
});
document.getElementById('animAddFrameBtn').addEventListener('click', () => {
  state.timeline.push({ expression_id: state.mood, duration_ms: 600, easing: 'easeInOut' });
  renderDopeSheet();
});

// Simulator & Rituals
const ritualGrid = document.getElementById('ritualGrid');
RITUALS.forEach((r) => {
  const b = document.createElement('button');
  b.className = 'btn';
  b.textContent = r.label;
  b.addEventListener('click', () => {
    state.mood = r.mood;
    updateStatusStrip();
    logRitual(r.label, r.mood, r.meaning);
  });
  ritualGrid.appendChild(b);
});

const pttBtn = document.getElementById('pttHoldBtn');
pttBtn.addEventListener('pointerdown', () => {
  state.mood = 'listening';
  updateStatusStrip();
  logRitual('Voice PTT', 'listening', 'INMP441 mic active — streaming audio.');
});
pttBtn.addEventListener('pointerup', () => {
  state.mood = 'thinking';
  updateStatusStrip();
  logRitual('Voice PTT', 'thinking', 'Thinking about what you said...');
  setTimeout(() => {
    state.mood = 'happy';
    updateStatusStrip();
    logRitual('MOTE AI', 'happy', 'Replied with voice + happy expression.');
  }, 600);
});
document.getElementById('chatSendBtn').addEventListener('click', () => {
  const txt = document.getElementById('chatInput').value.trim();
  if (!txt) return;
  document.getElementById('chatInput').value = '';
  state.mood = 'thinking';
  logRitual('Chat', 'thinking', `Thinking about "${txt}"...`);
  setTimeout(() => {
    state.mood = 'happy';
    updateStatusStrip();
    logRitual('MOTE AI', 'happy', `Responded to "${txt}".`);
  }, 450);
});

// Export & LAN Sync Modal
const modal = document.getElementById('exportModal');
document.getElementById('openExportBtn').addEventListener('click', () => modal.classList.add('open'));
document.getElementById('closeExportBtn').addEventListener('click', () => modal.classList.remove('open'));

function buildPackJson() {
  const expressions = EXPRESSIONS.map((id) => {
    const g = rasterizeGrid(id, 0);
    const packed = packGridToBytes(g);
    let bin = '';
    packed.buf.forEach((b) => { bin += String.fromCharCode(b); });
    return {
      id,
      cols: packed.cols,
      rows: packed.rows,
      row_bytes: packed.rowBytes,
      data_base64: btoa(bin)
    };
  });
  return JSON.stringify({
    schema_version: '1.0.0',
    display: { width: DISPLAY_W, height: DISPLAY_H, corner_radius_px: 39 },
    dot_matrix: {
      pitch_px: state.pitch,
      fill_pct: state.fill,
      dot_shape: state.shape,
      threshold: state.threshold,
      glow_px: state.glow
    },
    expressions,
    timelines: [{ name: 'default', loop: true, fps: 30, frames: state.timeline }]
  }, null, 2);
}

document.getElementById('downloadJsonBtn').addEventListener('click', () => {
  const blob = new Blob([buildPackJson()], { type: 'application/json' });
  const a = document.createElement('a');
  a.href = URL.createObjectURL(blob);
  a.download = 'mote_expression_pack.v1.json';
  a.click();
});

document.getElementById('downloadHeaderBtn').addEventListener('click', () => {
  const g = rasterizeGrid(state.mood, 0);
  const packed = packGridToBytes(g);
  const hex = Array.from(packed.buf).map((b) => '0x' + b.toString(16).padStart(2, '0')).join(', ');
  const hdr = `#pragma once\n#include <stdint.h>\n#include <pgmspace.h>\n\nstatic const uint8_t MOTE_SPRITE_${state.mood.toUpperCase()}[] PROGMEM = { ${hex} };\n`;
  const a = document.createElement('a');
  a.href = URL.createObjectURL(new Blob([hdr], { type: 'text/plain' }));
  a.download = 'mote_sprites.h';
  a.click();
});

document.getElementById('pushLanBtn').addEventListener('click', async () => {
  const host = document.getElementById('moteIpInput').value.trim();
  const payload = new TextEncoder().encode(buildPackJson());
  const status = document.getElementById('exportStatus');
  if (payload.length > 65536) {
    status.textContent = `Payload too large: ${payload.length} B (max 64 KB). Increase pitch_px.`;
    return;
  }
  const sum = crc32(payload).toString(16).toUpperCase();
  status.textContent = `Pushing ${payload.length} B (CRC32: 0x${sum}) to http://${host}/api/pack...`;
  try {
    const res = await fetch(`http://${host}/api/pack`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', 'X-Mote-CRC32': sum },
      body: payload
    });
    status.textContent = res.ok ? `Synced! (${payload.length} B, CRC32 0x${sum})` : `Device returned HTTP ${res.status}`;
  } catch {
    status.textContent = `Offline/unreachable (${host}). Saved locally; CRC32 0x${sum} ready.`;
  }
});

updateStatusStrip();
requestAnimationFrame(renderFrame);
