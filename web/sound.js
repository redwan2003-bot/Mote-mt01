// MOTE (MT-01) 5-SFX Web Audio Synthesizer (0 <audio> tags)
class MoteSoundEngine {
  constructor() {
    this.ctx = null;
    this.muted = false;
  }
  _ensure() {
    if (this.muted) return null;
    if (!this.ctx && (window.AudioContext || window.webkitAudioContext)) {
      this.ctx = new (window.AudioContext || window.webkitAudioContext)();
    }
    if (this.ctx && this.ctx.state === 'suspended') this.ctx.resume().catch(() => {});
    return this.ctx;
  }
  setMuted(m) { this.muted = Boolean(m); }
  isMuted() { return this.muted; }
  play(name) {
    const ctx = this._ensure();
    if (!ctx) return;
    const now = ctx.currentTime;
    const osc = ctx.createOscillator();
    const gain = ctx.createGain();
    osc.connect(gain);
    gain.connect(ctx.destination);

    const presets = {
      click: { type: 'triangle', f1: 880, f2: 440, dur: 0.045, vol: 0.08 },
      close: { type: 'sine', f1: 520, f2: 180, dur: 0.09, vol: 0.07 },
      hover: { type: 'sine', f1: 1240, f2: 1320, dur: 0.025, vol: 0.03 },
      tick: { type: 'square', f1: 660, f2: 660, dur: 0.018, vol: 0.03 },
      switch: { type: 'triangle', f1: 320, f2: 960, dur: 0.07, vol: 0.07 }
    };
    const p = presets[name] || presets.click;
    osc.type = p.type;
    osc.frequency.setValueAtTime(p.f1, now);
    osc.frequency.exponentialRampToValueAtTime(Math.max(40, p.f2), now + p.dur);
    gain.gain.setValueAtTime(p.vol, now);
    gain.gain.exponentialRampToValueAtTime(0.001, now + p.dur);
    osc.start(now);
    osc.stop(now + p.dur);
  }
}

export const moteSound = new MoteSoundEngine();
