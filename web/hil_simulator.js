// MOTE (MT-01) ESP32-S3 USB-C Hardware-in-the-Loop (HIL) Simulator
const W = 240, H = 280;
const MOOD_NAMES = [
  'idle_vortex', 'happy', 'flutter', 'fp_unlock', 'deep_focus',
  'dizzy', 'curious', 'heart', 'confused', 'goodnight',
  'listening', 'server_down', 'pc_monitor'
];

const canvas = document.getElementById('hilCanvas');
const ctx = canvas.getContext('2d');
const off = document.createElement('canvas');
off.width = W; off.height = H;
const offCtx = off.getContext('2d', { willReadFrequently: true });

let port = null;
let writer = null;
let currentMood = 0;
let phase = 0;
let lastTick = performance.now();
let audioCtx = null;

function logLine(msg) {
  const box = document.getElementById('serialLog');
  const d = document.createElement('div');
  d.textContent = msg;
  box.prepend(d);
  while (box.children.length > 40) box.removeChild(box.lastChild);
}

function playChirp(hz = 880, ms = 50) {
  try {
    if (!audioCtx) audioCtx = new (window.AudioContext || window.webkitAudioContext)();
    const osc = audioCtx.createOscillator();
    const gain = audioCtx.createGain();
    osc.type = 'sine';
    osc.frequency.value = hz;
    gain.gain.setValueAtTime(0.08, audioCtx.currentTime);
    gain.gain.exponentialRampToValueAtTime(0.001, audioCtx.currentTime + ms / 1000);
    osc.connect(gain);
    gain.connect(audioCtx.destination);
    osc.start();
    osc.stop(audioCtx.currentTime + ms / 1000);
    document.getElementById('speakerState').textContent = `CHIRP ${hz}Hz (${ms}ms)`;
    setTimeout(() => { document.getElementById('speakerState').textContent = 'SILENT'; }, ms + 120);
  } catch {}
}

function triggerVibro(ms = 25) {
  const stage = document.getElementById('shellStage');
  stage.classList.add('vibro-shake');
  document.getElementById('vibroState').textContent = `BUZZING (${ms}ms)`;
  setTimeout(() => {
    stage.classList.remove('vibro-shake');
    document.getElementById('vibroState').textContent = 'IDLE (0ms)';
  }, Math.max(80, ms));
}

function handleSerialJson(line) {
  logLine(`RX: ${line}`);
  try {
    const msg = JSON.parse(line);
    if (msg.type === 'mood' || msg.type === 'frame' || msg.type === 'telemetry') {
      if (typeof msg.mood === 'number') {
        currentMood = msg.mood;
        document.getElementById('hilMood').textContent = `MOOD: ${currentMood} (${MOOD_NAMES[currentMood] || 'custom'})`;
      }
      if (typeof msg.heap === 'number') {
        document.getElementById('hilHeap').textContent = `HEAP: ${(msg.heap / 1024).toFixed(1)} KB`;
      }
    }
    if (msg.type === 'haptic') triggerVibro(msg.ms || 25);
    if (msg.type === 'audio') playChirp(msg.hz || 880, msg.ms || 50);
  } catch {}
}

async function sendCommand(obj) {
  const line = JSON.stringify(obj) + '\n';
  logLine(`TX: ${line.trim()}`);
  if (writer) {
    await writer.write(new TextEncoder().encode(line));
  } else {
    // Demo loopback when no physical ESP32-S3 is connected
    if (obj.cmd === 'ritual') {
      handleSerialJson(JSON.stringify({ type: 'mood', mood: obj.trigger }));
      handleSerialJson(JSON.stringify({ type: 'haptic', ms: obj.trigger === 11 ? 60 : 25 }));
      handleSerialJson(JSON.stringify({ type: 'audio', event: 'chirp', hz: obj.trigger === 11 ? 440 : 880, ms: 50 }));
    }
  }
}

document.getElementById('connectSerialBtn').addEventListener('click', async () => {
  if (!('serial' in navigator)) {
    logLine('ERROR: WebSerial not supported in this browser. Use Chrome or Edge.');
    return;
  }
  try {
    port = await navigator.serial.requestPort();
    await port.open({ baudRate: 115200 });
    await port.setSignals({ dataTerminalReady: true, requestToSend: false });
    writer = port.writable.getWriter();
    document.getElementById('connStatus').textContent = 'CONNECTED (USB-C 115200)';
    await sendCommand({ cmd: 'ping' });

    const decoder = new TextDecoderStream();
    port.readable.pipeTo(decoder.writable);
    const reader = decoder.readable.getReader();
    let buf = '';
    while (true) {
      const { value, done } = await reader.read();
      if (done) break;
      buf += value;
      const lines = buf.split('\n');
      buf = lines.pop() || '';
      lines.forEach((l) => { if (l.trim()) handleSerialJson(l.trim()); });
    }
  } catch (err) {
    logLine(`Serial: ${err.message}`);
  }
});

document.querySelectorAll('[data-trig]').forEach((btn) => {
  btn.addEventListener('click', () => {
    sendCommand({ cmd: 'ritual', trigger: Number(btn.dataset.trig) });
  });
});

function render(now) {
  const dt = Math.min((now - lastTick) / 1000, 0.05);
  lastTick = now;
  phase += dt * 1.8;

  offCtx.fillStyle = '#000';
  offCtx.fillRect(0, 0, W, H);
  offCtx.fillStyle = '#fff';
  offCtx.strokeStyle = '#fff';
  offCtx.lineWidth = 10;
  offCtx.lineCap = 'round';
  const bob = Math.sin(phase * 2.2) * 5;
  const lx = 78, rx = 162, cy = 132 + bob;

  if (currentMood === 1 || currentMood === 2) {
    [lx, rx].forEach((x) => { offCtx.beginPath(); offCtx.arc(x, cy + 8, 26, Math.PI * 1.1, Math.PI * 1.9); offCtx.stroke(); });
  } else if (currentMood === 9) {
    [lx, rx].forEach((x) => { offCtx.beginPath(); offCtx.moveTo(x - 24, cy); offCtx.lineTo(x + 24, cy); offCtx.stroke(); });
  } else if (currentMood === 11) {
    [lx, rx].forEach((x) => {
      offCtx.beginPath();
      offCtx.moveTo(x - 16, cy - 16); offCtx.lineTo(x + 16, cy + 16);
      offCtx.moveTo(x + 16, cy - 16); offCtx.lineTo(x - 16, cy + 16);
      offCtx.stroke();
    });
  } else if (currentMood === 7) {
    [lx, rx].forEach((x) => {
      offCtx.beginPath();
      offCtx.arc(x - 8, cy - 5, 10, 0, Math.PI * 2);
      offCtx.arc(x + 8, cy - 5, 10, 0, Math.PI * 2);
      offCtx.moveTo(x - 18, cy - 1); offCtx.lineTo(x, cy + 20); offCtx.lineTo(x + 18, cy - 1);
      offCtx.fill();
    });
  } else {
    const h = currentMood === 6 ? 32 : currentMood === 4 ? 18 : 26;
    offCtx.beginPath();
    offCtx.ellipse(lx, cy, 20, h, 0, 0, Math.PI * 2);
    offCtx.ellipse(rx, cy, 20, currentMood === 6 ? h * 0.8 : h, 0, 0, Math.PI * 2);
    offCtx.fill();
  }
  for (let i = 0; i < 6; i++) {
    const a = phase + i * (Math.PI / 3);
    offCtx.beginPath();
    offCtx.arc(186 + Math.cos(a) * 20, 56 + Math.sin(a) * 20, 5, 0, Math.PI * 2);
    offCtx.fill();
  }

  const data = offCtx.getImageData(0, 0, W, H).data;
  ctx.fillStyle = '#0B0B0D';
  ctx.fillRect(0, 0, W, H);
  for (let gy = 0; gy < 35; gy++) {
    const cyDot = gy * 8 + 4;
    for (let gx = 0; gx < 30; gx++) {
      const cxDot = gx * 8 + 4;
      if (data[(cyDot * W + cxDot) * 4] < 128) continue;
      ctx.fillStyle = (cxDot > 148 && cyDot < 95) ? '#FF5A1F' : '#F4EFE6';
      ctx.beginPath();
      ctx.arc(cxDot, cyDot, 3, 0, Math.PI * 2);
      ctx.fill();
    }
  }
  requestAnimationFrame(render);
}

requestAnimationFrame(render);
