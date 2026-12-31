import { moteSound } from './sound.js';

const MOODS = [
  'idle_vortex','happy','flutter','curious','listening','thinking',
  'deep_focus','bored','yawn','sleepy','goodnight','shy','confused',
  'play_dead','dizzy','angry','heart','wink','fp_unlock','server_down','pc_monitor'
];

let currentMoodIdx = 0;
let currentPlate = 0; // 0 = Hero, 1=.wh, 2=.sg, 3=.pr, 4=.fd, 5=.kc

// 1. Frame 0 Preloader (role="progressbar")
const gl = document.getElementById('glLoader');
const glPct = document.getElementById('glPct');
const glTitle = document.getElementById('glTitle');
let pct = 0;
const loaderTimer = setInterval(() => {
  pct = Math.min(100, pct + 18);
  gl.setAttribute('aria-valuenow', String(pct));
  glPct.textContent = `${String(pct).padStart(3, '0')}%`;
  if (pct >= 82) glTitle.textContent = 'THE ERA OF MOTE MT-01.';
  if (pct >= 100) {
    clearInterval(loaderTimer);
    setTimeout(() => gl.classList.add('is-done'), 180);
  }
}, 45);

// 2. Hero 240x280 Eye Canvas + Eye Cycler (fb)
const eyeCanvas = document.getElementById('heroEyeCanvas');
const ctx = eyeCanvas.getContext('2d');
let phase = 0;
function drawEyes() {
  phase += 0.05;
  ctx.fillStyle = '#0B0B0D';
  ctx.fillRect(0, 0, 240, 280);
  const mood = MOODS[currentMoodIdx];
  const bob = Math.sin(phase) * 5;
  ctx.fillStyle = '#F4EFE6';
  ctx.strokeStyle = '#F4EFE6';
  ctx.lineWidth = 10;
  ctx.lineCap = 'round';
  const lx = 78, rx = 162, cy = 132 + bob;
  if (mood === 'happy' || mood === 'flutter') {
    [lx, rx].forEach((x) => { ctx.beginPath(); ctx.arc(x, cy + 8, 26, Math.PI * 1.1, Math.PI * 1.9); ctx.stroke(); });
  } else if (mood === 'sleepy' || mood === 'goodnight') {
    [lx, rx].forEach((x) => { ctx.beginPath(); ctx.moveTo(x - 24, cy); ctx.lineTo(x + 24, cy); ctx.stroke(); });
  } else {
    ctx.beginPath();
    ctx.ellipse(lx, cy, 20, 26, 0, 0, Math.PI * 2);
    ctx.ellipse(rx, cy, 20, 26, 0, 0, Math.PI * 2);
    ctx.fill();
  }
  for (let i = 0; i < 6; i++) {
    const a = phase + i * (Math.PI / 3);
    ctx.fillStyle = i === 0 ? '#FF5A1F' : '#F4EFE6';
    ctx.beginPath();
    ctx.arc(186 + Math.cos(a) * 20, 56 + Math.sin(a) * 20, 5, 0, Math.PI * 2);
    ctx.fill();
  }
  requestAnimationFrame(drawEyes);
}
requestAnimationFrame(drawEyes);

document.getElementById('fbBtn').addEventListener('click', () => {
  moteSound.play('switch');
  currentMoodIdx = (currentMoodIdx + 1) % MOODS.length;
  document.getElementById('fbLabel').textContent = `EYE: ${MOODS[currentMoodIdx]}`;
  const pebble = document.getElementById('heroPebble');
  pebble.classList.add('is-pulsing');
  setTimeout(() => pebble.classList.remove('is-pulsing'), 240);
});

// 3. Menu (hb)
const hbDrawer = document.getElementById('hbDrawer');
document.getElementById('hbBtn').addEventListener('click', () => {
  moteSound.play('click');
  const open = hbDrawer.classList.toggle('open');
  document.getElementById('hbBtn').setAttribute('aria-expanded', String(open));
});

// 4. Dark Mode Portal (db)
document.getElementById('dbBtn').addEventListener('click', () => {
  moteSound.play('switch');
  document.body.classList.toggle('is-dark');
});

// 5. Audio Mute Toggle (sfx-mute)
const muteBtn = document.getElementById('sfxMuteBtn');
muteBtn.addEventListener('click', () => {
  const next = !moteSound.isMuted();
  moteSound.setMuted(next);
  muteBtn.setAttribute('aria-pressed', String(next));
  muteBtn.textContent = next ? 'SFX: OFF' : 'SFX: ON';
});

// 6. Hue Slider (.hu)
document.getElementById('hueRange').addEventListener('input', (e) => {
  document.documentElement.style.setProperty('--hue-rot', `${e.target.value}deg`);
});

// 7. ENTER THE CODE Modal (.ec-pop) w/ horizontal blur/pan close wipe
const ecModal = document.getElementById('ecModal');
document.getElementById('ecBtn').addEventListener('click', () => {
  moteSound.play('click');
  ecModal.classList.remove('closing-pan');
  ecModal.classList.add('open');
});
document.getElementById('ecCloseBtn').addEventListener('click', () => {
  moteSound.play('close');
  ecModal.classList.add('closing-pan');
  setTimeout(() => { ecModal.classList.remove('open', 'closing-pan'); }, 260);
});
document.getElementById('ecClaimBtn').addEventListener('click', () => {
  moteSound.play('switch');
  document.getElementById('ecStatus').textContent = 'MT-01 BATCH #01 RESERVED — CHECK EMAIL';
});

// 8. INFO Moon Modal (section.nf) w/ horizontal slide-left close wipe
const nfModal = document.getElementById('nfModal');
document.getElementById('openInfoBtn').addEventListener('click', () => {
  moteSound.play('click');
  hbDrawer.classList.remove('open');
  nfModal.classList.remove('closing-left');
  nfModal.classList.add('open');
});
document.getElementById('nfCloseBtn').addEventListener('click', () => {
  moteSound.play('close');
  nfModal.classList.add('closing-left');
  setTimeout(() => { nfModal.classList.remove('open', 'closing-left'); }, 260);
});
document.getElementById('nfReplayBtn').addEventListener('click', () => {
  moteSound.play('tick');
});

// 9. Unlocked PLATE Timeline (Frames 4-8)
const scenes = ['hero', 'sceneWh', 'sceneSg', 'scenePr', 'sceneFd', 'sceneKc'];
const plateBtns = document.querySelectorAll('.plate-btn');
function setPlate(idx) {
  currentPlate = Math.max(0, Math.min(scenes.length - 1, idx));
  moteSound.play('tick');
  document.querySelectorAll('.tl-scene').forEach((s) => s.classList.remove('is-active'));
  if (currentPlate > 0) {
    document.getElementById(scenes[currentPlate]).classList.add('is-active');
  }
  plateBtns.forEach((b, i) => b.classList.toggle('active', i === currentPlate));
}
plateBtns.forEach((b, i) => b.addEventListener('click', () => setPlate(i)));
document.getElementById('hsBtn').addEventListener('click', () => setPlate((currentPlate + 1) % scenes.length));

window.addEventListener('keydown', (e) => {
  if (e.key === 'ArrowDown' || e.key === 'ArrowRight') setPlate(currentPlate + 1);
  if (e.key === 'ArrowUp' || e.key === 'ArrowLeft') setPlate(currentPlate - 1);
});

let wheelLock = 0;
window.addEventListener('wheel', (e) => {
  const now = performance.now();
  if (now - wheelLock < 420) return;
  if (Math.abs(e.deltaY) > 20) {
    wheelLock = now;
    setPlate(currentPlate + (e.deltaY > 0 ? 1 : -1));
  }
}, { passive: true });

// 10. 21-Mood Stage Picker (.sg)
const sgPills = document.getElementById('sgPills');
MOODS.forEach((m, i) => {
  const b = document.createElement('button');
  b.className = 'mood-pill' + (i === 0 ? ' active' : '');
  b.textContent = m;
  b.setAttribute('aria-label', `Select mood ${m}`);
  b.addEventListener('click', () => {
    currentMoodIdx = i;
    moteSound.play('click');
    document.querySelectorAll('.mood-pill').forEach((p) => p.classList.remove('active'));
    b.classList.add('active');
    document.getElementById('fbLabel').textContent = `EYE: ${m}`;
  });
  sgPills.appendChild(b);
});

// 11. Context-Aware Cursor (.fx)
const cursor = document.getElementById('fxCursor');
window.addEventListener('pointermove', (e) => {
  cursor.style.left = `${e.clientX}px`;
  cursor.style.top = `${e.clientY}px`;
  const t = e.target;
  cursor.classList.toggle('is-menu', Boolean(t.closest('#hbBtn, #hbDrawer')));
  cursor.classList.toggle('is-eye', Boolean(t.closest('#fbBtn')));
  cursor.classList.toggle('is-modal', Boolean(t.closest('.modal-veil')));
});
