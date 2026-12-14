#!/usr/bin/env node
/*
 * Renders a nature-sound scene to a WAV file and prints its levels, events and render speed.
 *
 *   node prototypes/nature-sounds/render.js storm 120 --seed 7 --out storm.wav --set thunder=0.8 --set close=0.7
 *   node prototypes/nature-sounds/render.js all 60            # level table for every scene, no files
 *   node prototypes/nature-sounds/render.js brook 2 --golden brook.json   # samples for a port's parity test
 *
 * The same seed and settings render the same samples as the browser lab.
 */
const fs = require('fs');
const path = require('path');
const NatureDSP = require(path.join(__dirname, 'dsp.js'));

const { Engine, SCENES } = NatureDSP();

function parse(argv) {
  const o = { scene: argv[0] || 'rain', seconds: +(argv[1] || 60), seed: 1, sr: 44100, out: null, golden: null, set: {}, volume: 0.7, quiet: false };
  for (let i = 2; i < argv.length; i++) {
    const a = argv[i];
    if (a === '--seed') o.seed = +argv[++i];
    else if (a === '--sr') o.sr = +argv[++i];
    else if (a === '--out') o.out = argv[++i];
    else if (a === '--golden') o.golden = argv[++i];
    else if (a === '--volume') o.volume = +argv[++i];
    else if (a === '--quiet') o.quiet = true;
    else if (a === '--set') { const [k, v] = argv[++i].split('='); o.set[k] = +v; }
    else throw new Error('unknown argument ' + a);
  }
  return o;
}

function render(o) {
  const e = new Engine(o.sr);
  e.volume = o.volume;
  e.setScene(o.scene, o.seed, o.set);
  const block = 512;
  const total = Math.round(o.seconds * o.sr);
  const L = new Float32Array(total), R = new Float32Array(total);
  const bl = new Float32Array(block), br = new Float32Array(block);
  const windows = [];
  const events = [];
  let win = { peak: 0, sum: 0, n: 0 };
  const winLen = 10 * o.sr;
  const t0 = process.hrtime.bigint();
  for (let i = 0; i < total; i += block) {
    const n = Math.min(block, total - i);
    e.render(bl, br, n);
    for (let k = 0; k < n; k++) {
      L[i + k] = bl[k]; R[i + k] = br[k];
      const m = Math.max(Math.abs(bl[k]), Math.abs(br[k]));
      if (!Number.isFinite(m)) throw new Error(`non-finite sample at ${(i + k) / o.sr}s`);
      if (m > win.peak) win.peak = m;
      win.sum += (bl[k] * bl[k] + br[k] * br[k]) / 2; win.n++;
      if (win.n >= winLen) { windows.push(win); win = { peak: 0, sum: 0, n: 0 }; }
    }
    for (const ev of e.drainEvents()) events.push(ev);
  }
  if (win.n) windows.push(win);
  const ms = Number(process.hrtime.bigint() - t0) / 1e6;
  const lv = e.levels();
  return { L, R, windows, events, ms, limited: lv.limited };
}

const db = (x) => (x > 0 ? (20 * Math.log10(x)).toFixed(1) : '-inf').padStart(6);

function writeWav(file, L, R, sr) {
  const n = L.length;
  const buf = Buffer.alloc(44 + n * 4);
  buf.write('RIFF', 0); buf.writeUInt32LE(36 + n * 4, 4); buf.write('WAVE', 8);
  buf.write('fmt ', 12); buf.writeUInt32LE(16, 16); buf.writeUInt16LE(1, 20); buf.writeUInt16LE(2, 22);
  buf.writeUInt32LE(sr, 24); buf.writeUInt32LE(sr * 4, 28); buf.writeUInt16LE(4, 32); buf.writeUInt16LE(16, 34);
  buf.write('data', 36); buf.writeUInt32LE(n * 4, 40);
  for (let i = 0; i < n; i++) {
    buf.writeInt16LE(Math.round(Math.max(-1, Math.min(1, L[i])) * 32767), 44 + i * 4);
    buf.writeInt16LE(Math.round(Math.max(-1, Math.min(1, R[i])) * 32767), 46 + i * 4);
  }
  fs.writeFileSync(file, buf);
}

function report(o, r) {
  const all = r.windows.reduce((a, w) => ({ sum: a.sum + w.sum, n: a.n + w.n, peak: Math.max(a.peak, w.peak) }), { sum: 0, n: 0, peak: 0 });
  const rms = Math.sqrt(all.sum / all.n);
  const speed = (o.seconds * 1000) / r.ms;
  console.log(`${o.scene.padEnd(6)} seed ${o.seed}  ${o.seconds}s  RMS ${db(rms)} dBFS  peak ${db(all.peak)} dBFS  limited ${(100 * r.limited / (o.seconds * o.sr)).toFixed(2)}%  ${speed.toFixed(0)}x realtime`);
  if (o.quiet) return rms;
  console.log('  per 10 s  RMS: ' + r.windows.map((w) => db(Math.sqrt(w.sum / w.n)).trim()).join(' ') + '  peak: ' + r.windows.map((w) => db(w.peak).trim()).join(' '));
  for (const ev of r.events) console.log(`  ${ev.t.toFixed(1).padStart(6)}s  ${ev.label}  ${JSON.stringify(Object.fromEntries(Object.entries(ev).filter(([k]) => !['t', 'type', 'label'].includes(k))))}`);
  return rms;
}

const o = parse(process.argv.slice(2));
if (o.scene === 'all') {
  for (const id of Object.keys(SCENES)) report({ ...o, scene: id, quiet: true }, render({ ...o, scene: id }));
} else {
  if (!SCENES[o.scene]) throw new Error('scenes: ' + Object.keys(SCENES).join(', ') + ', all');
  const r = render(o);
  report(o, r);
  if (o.out) { writeWav(o.out, r.L, r.R, o.sr); console.log('  wrote ' + o.out); }
  if (o.golden) {
    // Every 64th frame of the whole render: enough to catch any drift in a port, small enough to commit.
    const pick = (A) => Array.from({ length: Math.floor(A.length / 64) }, (_, i) => +A[i * 64].toFixed(6));
    fs.writeFileSync(o.golden, JSON.stringify({ scene: o.scene, seed: o.seed, sr: o.sr, seconds: o.seconds, volume: o.volume, params: o.set, stride: 64, left: pick(r.L), right: pick(r.R) }));
    console.log('  wrote ' + o.golden);
  }
}
