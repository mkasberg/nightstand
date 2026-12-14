/*
 * Nightstand nature sounds: a procedural, sample-level sound engine.
 *
 * Everything here is plain arithmetic on numbers and typed arrays, with no Web Audio nodes in the sound path,
 * so it runs the same in an AudioWorklet, on the browser's main thread, in Node (render.js), and, ported line
 * for line, in Kotlin on an AudioTrack thread. Rules that keep it portable:
 *
 *   - One seeded PRNG (mulberry32, 32-bit integer math) is the only source of randomness. The same seed and
 *     parameters give the same sound, so "seed 41, 3:20" names a moment both of us can hear.
 *   - No allocation while rendering: voices come from fixed pools built in constructors.
 *   - Two rates: per-sample work in tick(), slow work (envelopes, filter coefficients, drifts) in control(),
 *     every CONTROL samples.
 *
 * The whole file is one function so the page can hand its source to an AudioWorklet (NatureDSP.toString()),
 * which works even from file://.
 */
function NatureDSP() {
  'use strict';

  const TAU = 2 * Math.PI;
  const CONTROL = 32; // samples per control tick (0.7 ms at 44.1 kHz)

  const clamp = (x, lo, hi) => (x < lo ? lo : x > hi ? hi : x);
  const lerp = (a, b, t) => a + (b - a) * t;
  const smooth = (x) => x * x * (3 - 2 * x); // smoothstep on 0..1

  // ---------------------------------------------------------------------------------------------------------
  // Randomness

  /** mulberry32. In Kotlin: Int arithmetic wraps like Math.imul / `| 0`; `>>>` is `ushr`. */
  class Rng {
    constructor(seed) { this.s = seed | 0; }
    nextInt() {
      let t = (this.s = (this.s + 0x6d2b79f5) | 0);
      t = Math.imul(t ^ (t >>> 15), t | 1);
      t ^= t + Math.imul(t ^ (t >>> 7), t | 61);
      return (t ^ (t >>> 14)) >>> 0;
    }
    /** Uniform in [0, 1). */
    next() { return this.nextInt() / 4294967296; }
    range(a, b) { return a + (b - a) * this.next(); }
    /** Uniform in [-1, 1). */
    bipolar() { return this.next() * 2 - 1; }
    chance(p) { return this.next() < p; }
    /** Log-uniform in [a, b]: even spread across octaves, for frequencies and sizes. */
    logRange(a, b) { return a * Math.pow(b / a, this.next()); }
    /** Exponentially distributed with the given mean: the gap between events of a Poisson process. */
    exp(mean) { return -mean * Math.log(1 - this.next()); }
    /** An independent stream, so adding a layer doesn't shift the randomness of the others. */
    fork() { return new Rng(this.nextInt()); }
  }

  /**
   * A smooth random value in [lo, hi]: glides (cosine) from one random target to the next, each glide lasting
   * minSec..maxSec. Slow ones are weather (lulls and downpours over minutes), fast ones are gusts and gurgles.
   */
  class Drift {
    constructor(rng, minSec, maxSec, lo = 0, hi = 1) {
      this.rng = rng; this.minS = minSec; this.maxS = maxSec; this.lo = lo; this.hi = hi;
      this.a = rng.range(lo, hi); this.b = rng.range(lo, hi);
      this.len = rng.range(minSec, maxSec); this.t = rng.range(0, this.len);
      this.value = this.a;
    }
    step(dt) {
      this.t += dt;
      while (this.t >= this.len) {
        this.t -= this.len;
        this.a = this.b;
        this.b = this.rng.range(this.lo, this.hi);
        this.len = this.rng.range(this.minS, this.maxS);
      }
      const s = (1 - Math.cos(Math.PI * (this.t / this.len))) * 0.5;
      this.value = this.a + (this.b - this.a) * s;
      return this.value;
    }
  }

  /**
   * Events at a rate that may change every sample (an inhomogeneous Poisson process). Costs one random number
   * per event rather than one per sample.
   */
  class Poisson {
    constructor(rng) { this.rng = rng; this.left = rng.exp(1); }
    /** Advance one sample at `perSample` events per sample; true when an event falls here. */
    tick(perSample) {
      this.left -= perSample;
      if (this.left > 0) return false;
      this.left += this.rng.exp(1);
      return true;
    }
  }

  // ---------------------------------------------------------------------------------------------------------
  // Noise and filters

  class White {
    constructor(rng) { this.rng = rng; }
    next() { return this.rng.bipolar(); }
  }

  /** Pink (-3 dB/octave), Paul Kellet's refined filter. Roughly unit-peak. */
  class Pink {
    constructor(rng) { this.rng = rng; this.b0 = 0; this.b1 = 0; this.b2 = 0; this.b3 = 0; this.b4 = 0; this.b5 = 0; this.b6 = 0; }
    next() {
      const w = this.rng.bipolar();
      this.b0 = 0.99886 * this.b0 + w * 0.0555179;
      this.b1 = 0.99332 * this.b1 + w * 0.0750759;
      this.b2 = 0.969 * this.b2 + w * 0.153852;
      this.b3 = 0.8665 * this.b3 + w * 0.3104856;
      this.b4 = 0.55 * this.b4 + w * 0.5329522;
      this.b5 = -0.7616 * this.b5 - w * 0.016898;
      const out = this.b0 + this.b1 + this.b2 + this.b3 + this.b4 + this.b5 + this.b6 + w * 0.5362;
      this.b6 = w * 0.115926;
      return out * 0.11;
    }
  }

  /** Brown (-6 dB/octave): a leaky integrator of white noise. */
  class Brown {
    constructor(rng) { this.rng = rng; this.y = 0; }
    next() {
      this.y = (this.y + 0.02 * this.rng.bipolar()) / 1.02;
      return this.y * 3.5;
    }
  }

  /** One-pole low-pass (and high-pass as input minus low-pass). Cheap tone shaping and smoothing. */
  class OnePole {
    constructor(sr, f) { this.sr = sr; this.y = 0; this.set(f); }
    set(f) { this.a = 1 - Math.exp(-TAU * f / this.sr); }
    lp(x) { return (this.y += this.a * (x - this.y)); }
    hp(x) { return x - this.lp(x); }
  }

  /**
   * State-variable filter (Simper's trapezoidal form): low, band and high outputs at once, and stable when its
   * cutoff moves every control tick, which most filters here do.
   */
  class Svf {
    constructor(sr, f = 1000, q = 0.707) { this.sr = sr; this.ic1 = 0; this.ic2 = 0; this.lo = 0; this.band = 0; this.high = 0; this.set(f, q); }
    set(f, q) {
      const g = Math.tan(Math.PI * clamp(f, 10, this.sr * 0.45) / this.sr);
      this.k = 1 / q;
      this.a1 = 1 / (1 + g * (g + this.k));
      this.a2 = g * this.a1;
      this.a3 = g * this.a2;
    }
    tick(x) {
      const v3 = x - this.ic2;
      const v1 = this.a1 * this.ic1 + this.a2 * v3;
      const v2 = this.ic2 + this.a2 * this.ic1 + this.a3 * v3;
      this.ic1 = 2 * v1 - this.ic1;
      this.ic2 = 2 * v2 - this.ic2;
      this.lo = v2; this.band = v1; this.high = x - this.k * v1 - v2;
    }
    lp(x) { this.tick(x); return this.lo; }
    bp(x) { this.tick(x); return this.band; }
    hp(x) { this.tick(x); return this.high; }
  }

  /** Equal-power pan: p from -1 (left) to 1 (right). Writes gains into out[0], out[1]. */
  function pan(p, out) {
    const a = (clamp(p, -1, 1) + 1) * Math.PI / 4;
    out[0] = Math.cos(a); out[1] = Math.sin(a);
  }

  // ---------------------------------------------------------------------------------------------------------
  // Voices: short sounds from fixed pools

  /**
   * A rising, decaying sine: one air bubble ringing in water (Minnaert resonance, van den Doel's model).
   * No sin() per sample: a phasor turned by a rotator, and the rotator itself turned a little every sample,
   * which raises the pitch linearly. Two complex multiplies a sample.
   */
  class BubbleVoice {
    constructor() { this.active = false; this.re = 0; this.im = 0; this.c = 0; this.s = 0; this.cd = 0; this.sd = 0; this.gl = 0; this.gr = 0; this.g2 = [0, 0]; }
    /** radius in mm; xi is the pitch rise (0.05..0.2); amp; pan p. */
    start(radiusMm, xi, amp, p, sr) {
      const r = radiusMm / 1000;
      const f0 = 3 / r; // Hz: 3 mm → 1 kHz
      const d = 0.13 / r + 0.0072 * Math.pow(r, -1.5); // damping, 1/s
      const mul = Math.exp(-d / sr);
      const w = TAU * Math.min(f0, sr * 0.4) / sr;
      const dw = w * xi * d / sr; // f(t) = f0 (1 + xi d t): the pitch rises as the bubble surfaces
      this.active = true;
      this.re = amp; this.im = 0;
      this.c = mul * Math.cos(w); this.s = mul * Math.sin(w);
      this.cd = Math.cos(dw); this.sd = Math.sin(dw);
      this.left = Math.ceil(-6.9 / Math.log(mul)) + 1; // to -60 dB
      pan(p, this.g2); this.gl = this.g2[0]; this.gr = this.g2[1];
    }
    tick() {
      const out = this.im, re = this.re, c = this.c, s = this.s;
      this.re = re * c - out * s;
      this.im = re * s + out * c;
      this.c = c * this.cd - s * this.sd;
      this.s = c * this.sd + s * this.cd;
      if (--this.left <= 0) this.active = false;
      return out;
    }
  }
  /**
   * A short noise burst through a filter: one splat of heavy rain. Low-pass for dull drops on ground and leaves,
   * band-pass for a brighter tick.
   */
  class GrainVoice {
    constructor(rng, sr) { this.rng = rng; this.svf = new Svf(sr); this.active = false; this.amp = 0; this.mul = 0; this.low = false; this.left = 0; this.gl = 0; this.gr = 0; this.g2 = [0, 0]; }
    start(f, q, amp, decayMs, p, sr, low) {
      this.active = true; this.low = !!low;
      this.svf.set(f, q); this.svf.ic1 = 0; this.svf.ic2 = 0;
      this.amp = amp;
      this.mul = Math.exp(-1 / (decayMs * 0.001 * sr));
      this.left = Math.ceil(decayMs * 0.001 * sr * 6.9); // -60 dB
      pan(p, this.g2); this.gl = this.g2[0]; this.gr = this.g2[1];
    }
    tick() {
      this.svf.tick(this.rng.bipolar() * this.amp);
      this.amp *= this.mul;
      if (--this.left <= 0) this.active = false;
      return this.low ? this.svf.lo : this.svf.band;
    }
  }

  /**
   * One drop hitting a roof, as two noise bursts: a bright click (the impact) and a dull, longer "thup" (the
   * panel flexing). Neither is tonal: the roof's ring comes from the shared Plate, as it does on a real roof,
   * where every drop sets the same sheet of metal ringing.
   */
  class DropVoice {
    constructor(rng, sr) {
      this.rng = rng; this.active = false;
      this.bright = new OnePole(sr, 6000); this.thud = new Svf(sr, 500, 0.8);
      this.ea = 0; this.ma = 0; this.et = 0; this.mt = 0; this.left = 0;
      this.b = 0; this.t = 0; this.gl = 0; this.gr = 0; this.g2 = [0, 0];
    }
    start(amp, brightHz, clickMs, thudAmp, thudHz, thudMs, p, sr) {
      this.active = true;
      this.ea = amp; this.ma = Math.exp(-1 / (clickMs * 0.001 * sr));
      this.et = thudAmp; this.mt = Math.exp(-1 / (thudMs * 0.001 * sr));
      this.bright.set(brightHz); this.bright.y = 0;
      this.thud.set(thudHz, 0.8); this.thud.ic1 = 0; this.thud.ic2 = 0;
      this.left = Math.ceil(Math.max(clickMs, thudMs) * 0.001 * sr * 6.9);
      pan(p, this.g2); this.gl = this.g2[0]; this.gr = this.g2[1];
    }
    tick() {
      const w = this.rng.bipolar();
      this.b = this.bright.lp(w) * this.ea;
      this.t = this.thud.lp(w) * this.et;
      this.ea *= this.ma; this.et *= this.mt;
      if (--this.left <= 0) this.active = false;
    }
  }

  /**
   * A small feedback delay network: six short delay lines (2.3–9.7 ms) mixed by a Householder matrix, each with
   * high-frequency damping. Short lines give the dense, slightly metallic shimmer of a struck sheet (a plate
   * reverb is literally a sheet of steel). Mono in, stereo out.
   */
  class Plate {
    constructor(sr, rng) {
      this.sr = sr; this.n = 6;
      this.len = new Int32Array(6); this.idx = new Int32Array(6);
      this.g = new Float64Array(6); this.s = new Float64Array(6); this.o = new Float64Array(6);
      this.buf = [];
      for (let i = 0; i < 6; i++) {
        this.len[i] = Math.round(sr * 0.001 * (2.3 + 7.4 * (i + rng.range(0.1, 0.9)) / 6));
        this.buf.push(new Float64Array(this.len[i]));
      }
      this.l = 0; this.r = 0;
      this.set(0.2, 5000);
    }
    /** t60: seconds to fall 60 dB; damp: low-pass corner of the ring, Hz. */
    set(t60, damp) {
      for (let i = 0; i < 6; i++) this.g[i] = Math.pow(10, -3 * this.len[i] / this.sr / Math.max(t60, 0.005));
      this.a = 1 - Math.exp(-TAU * damp / this.sr);
    }
    tick(x) {
      let sum = 0;
      for (let i = 0; i < 6; i++) {
        const y = this.buf[i][this.idx[i]];
        this.s[i] += this.a * (y - this.s[i]);
        const v = this.s[i] * this.g[i];
        this.o[i] = v; sum += v;
      }
      const h = sum * (2 / 6);
      for (let i = 0; i < 6; i++) {
        this.buf[i][this.idx[i]] = this.o[i] - h + (i & 1 ? -x : x);
        if (++this.idx[i] >= this.len[i]) this.idx[i] = 0;
      }
      const o = this.o;
      this.l = o[0] - o[1] + o[2] + o[3] - o[4] + o[5];
      this.r = o[0] + o[1] - o[2] + o[3] + o[4] - o[5];
    }
  }

  function freeVoice(pool) {
    for (let i = 0; i < pool.length; i++) if (!pool[i].active) return pool[i];
    return null; // all busy: drop the event (at these rates you can't hear one missing)
  }

  // ---------------------------------------------------------------------------------------------------------
  // Scenes

  /**
   * A scene renders one soundscape. Subclasses fill in control() (every CONTROL samples) and tick() (every
   * sample, writing this.l and this.r). Parameters are 0..1 knobs from the scene's spec; meters are 0..1 values
   * the page shows so you can watch the randomness move.
   */
  class Scene {
    constructor(sr, seed, spec, params) {
      this.sr = sr;
      this.spec = spec;
      this.rng = new Rng(seed);
      this.p = {};
      for (const d of spec.params) this.p[d.id] = params && params[d.id] != null ? params[d.id] : d.def;
      this.dt = CONTROL / sr;
      this.ctl = 0;
      this.samples = 0;
      this.l = 0; this.r = 0;
      this.events = [];
      this.meters = {};
      this.g2 = [0, 0];
    }
    get time() { return this.samples / this.sr; }
    set(id, v) { this.p[id] = v; }
    emit(e) { e.t = this.time; if (this.events.length < 64) this.events.push(e); }
    action(_id) {}
    render(L, R, n) {
      for (let i = 0; i < n; i++) {
        if (this.ctl === 0) { this.control(); this.ctl = CONTROL; }
        this.ctl--;
        this.tick();
        L[i] = this.l; R[i] = this.r;
        this.samples++;
      }
    }
  }

  // --- Light rain on a tin roof ----------------------------------------------------------------------------

  const RAIN_SPEC = {
    id: 'rain', name: 'Light rain on a tin roof',
    blurb: 'Each drop is a click and a dull thup of the panel; all of them ring one shared sheet of metal (a small plate reverb drawn per seed), over a dense patter of tiny drops. Gutter drips keep their own drifting rhythm.',
    params: [
      { id: 'amount', label: 'Rain amount', def: 0.4 },
      { id: 'ring', label: 'Roof ring', def: 0.35 },
      { id: 'pitch', label: 'Roof brightness', def: 0.5 },
      { id: 'drum', label: 'Roof drumming', def: 0.5 },
      { id: 'drips', label: 'Gutter drips', def: 0.4 },
      { id: 'variation', label: 'Variation', def: 0.6 },
    ],
    meters: [{ id: 'weather', label: 'Weather' }, { id: 'gust', label: 'Gust' }, { id: 'rate', label: 'Drops/s', max: 120 }],
    actions: [],
  };

  class RainScene extends Scene {
    constructor(sr, seed, params) {
      super(sr, seed, RAIN_SPEC, params);
      const rng = this.rng;
      // This roof's character, drawn once: its plate and two broad resonant regions (not tones).
      const roof = rng.fork();
      this.plate = new Plate(sr, roof.fork());
      this.fa = roof.logRange(2600, 4400); this.fb = roof.logRange(5000, 7500);
      this.aL = new Svf(sr, this.fa, 1); this.aR = new Svf(sr, this.fa, 1);
      this.bL = new Svf(sr, this.fb, 1.3); this.bR = new Svf(sr, this.fb, 1.3);
      this.hpL = new OnePole(sr, 500); this.hpR = new OnePole(sr, 500);
      this.topL = new Svf(sr, 6500, 0.6); this.topR = new Svf(sr, 6500, 0.6); // recordings fall off steeply above ~7 kHz
      this.vr = rng.fork();
      this.voices = [];
      for (let i = 0; i < 32; i++) this.voices.push(new DropVoice(rng.fork(), sr));
      this.drops = new Poisson(rng.fork());
      this.pr = rng.fork();
      this.patter = new Poisson(this.pr.fork());
      this.weather = new Drift(rng.fork(), 40, 150);
      this.gust = new Drift(rng.fork(), 3, 14);
      this.drip = [];
      const dr = rng.fork();
      for (let i = 0; i < 2; i++) {
        this.drip.push({ rng: dr.fork(), pan: dr.range(-0.7, 0.7), period: dr.range(0.8, 3.5), size: dr.range(0.6, 1), flow: new Drift(dr.fork(), 15, 60), next: dr.range(0.5, 4) });
      }
      const nr = rng.fork();
      this.brownL = new Brown(nr.fork()); this.brownR = new Brown(nr.fork());
      this.drumL = new Svf(sr, 300, 0.7); this.drumR = new Svf(sr, 300, 0.7);
      this.rate = 0; this.patterRate = 0; this.bed = 0;
    }
    control() {
      const p = this.p, v = p.variation, dt = this.dt;
      const w = this.weather.step(dt), g = this.gust.step(dt);
      const mod = clamp(1 + v * 1.3 * (w - 0.5) + v * 0.7 * (g - 0.5), 0.15, 2);
      this.rate = lerp(5, 70, Math.pow(p.amount, 1.2)) * mod;
      this.patterRate = this.rate * 60; // the tiny drops you hear as texture, not as hits
      this.bed = Math.sqrt(this.rate / 30);
      const pm = lerp(0.7, 1.35, p.pitch);
      this.aL.set(this.fa * pm, 1); this.aR.set(this.fa * pm * 1.03, 1);
      this.bL.set(this.fb * pm, 1.3); this.bR.set(this.fb * pm * 0.97, 1.3);
      this.plate.set(lerp(0.03, 0.7, p.ring * p.ring), lerp(3500, 9000, p.pitch));
      this.meters.weather = w; this.meters.gust = g; this.meters.rate = this.rate;
      for (let i = 0; i < this.drip.length; i++) {
        const d = this.drip[i];
        d.flow.step(dt);
        d.next -= dt;
        if (d.next <= 0) {
          const f = d.flow.value; // the gutter's flow drifts: the drip speeds up, slows and sometimes pauses
          d.next = d.period * lerp(1.9, 0.6, f) * d.rng.range(0.9, 1.1);
          if (f > 0.18 && p.drips > 0) {
            const vo = freeVoice(this.voices);
            const s = d.size * d.rng.range(0.85, 1.1);
            if (vo) vo.start(p.drips * 1.2 * s, 4500, 0.6, p.drips * 1.6 * s, d.rng.range(280, 360) / s, 30, d.pan, this.sr);
          }
        }
      }
    }
    spawnDrop() {
      const v = freeVoice(this.voices);
      if (!v) return;
      const r = this.vr;
      const size = r.next();
      const amp = 0.15 + 0.85 * size * size; // many small drops, a few fat ones
      const far = r.next() * r.next(); // most drops land near the listener's part of the roof
      v.start(amp * lerp(1, 0.4, far), lerp(5000, 2200, far) * r.range(0.75, 1.25), r.range(1, 2.5),
        amp * lerp(0.9, 0.4, far) * (0.4 + size), r.range(280, 650) / (0.7 + 0.6 * size), r.range(10, 28), r.range(-0.85, 0.85), this.sr);
    }
    tick() {
      const r = this.pr, p = this.p;
      if (this.drops.tick(this.rate / this.sr)) this.spawnDrop();
      let bl = 0, br = 0, tl = 0, tr = 0;
      if (this.patter.tick(this.patterRate / this.sr)) {
        const u = r.next(), a = 0.6 * u * u * (r.next() < 0.5 ? -1 : 1);
        if (r.next() < 0.5) bl += a; else br += a;
      }
      for (let i = 0; i < this.voices.length; i++) {
        const v = this.voices[i];
        if (!v.active) continue;
        v.tick();
        bl += v.b * v.gl; br += v.b * v.gr; tl += v.t * v.gl; tr += v.t * v.gr;
      }
      // The roof: broad resonant regions, then the shared ringing sheet.
      const xl = this.topL.lp(this.hpL.hp(bl)), xr = this.topR.lp(this.hpR.hp(br));
      const cl = xl * 0.5 + this.aL.bp(xl) + this.bL.bp(xl) * 0.6;
      const cr = xr * 0.5 + this.aR.bp(xr) + this.bR.bp(xr) * 0.6;
      this.plate.tick((cl + cr) * 0.5);
      const wet = 0.12 + 0.25 * p.ring;
      const drum = p.drum * this.bed;
      this.l = (cl + this.plate.l * wet + tl * p.drum * 2.2 + this.drumL.lp(this.brownL.next()) * drum * 0.05) * 0.6;
      this.r = (cr + this.plate.r * wet + tr * p.drum * 2.2 + this.drumR.lp(this.brownR.next()) * drum * 0.05) * 0.6;
    }
  }

  // --- Thunderstorm ----------------------------------------------------------------------------------------

  const STORM_SPEC = {
    id: 'storm', name: 'Thunderstorm',
    blurb: 'Heavy rain is a noise bed plus hundreds of filtered splats a second. Each thunderclap rolls a distance: near ones crack, then rumble; far ones only grumble, darker and longer. The storm itself drifts closer and away.',
    params: [
      { id: 'rain', label: 'Rain intensity', def: 0.7 },
      { id: 'bright', label: 'Rain brightness', def: 0.5 },
      { id: 'thunder', label: 'Thunder frequency', def: 0.5 },
      { id: 'loud', label: 'Thunder loudness', def: 0.7 },
      { id: 'close', label: 'Storm closeness', def: 0.4 },
      { id: 'variation', label: 'Variation', def: 0.6 },
    ],
    meters: [{ id: 'intensity', label: 'Rain' }, { id: 'storm', label: 'Storm nearby' }, { id: 'thunder', label: 'Thunder' }],
    actions: [{ id: 'thunder', label: 'Thunder now' }, { id: 'near', label: 'Near strike' }, { id: 'far', label: 'Far rumble' }],
  };

  class Thunder {
    constructor(rng, sr) {
      this.rng = rng; this.sr = sr; this.active = false;
      this.bt = new Float64Array(10); this.ba = new Float64Array(10); this.bd = new Float64Array(10); this.bh = new Float64Array(10);
      this.brownL = new Brown(rng.fork()); this.brownR = new Brown(rng.fork());
      this.pinkL = new Pink(rng.fork()); this.pinkR = new Pink(rng.fork());
      this.lpL = new Svf(sr); this.lpR = new Svf(sr);
      this.dcL = new OnePole(sr, 30); this.dcR = new OnePole(sr, 30);
      this.crackHp = new OnePole(sr, 500); this.crackLp = new Svf(sr, 6000, 0.6);
      this.flutter = new Drift(rng.fork(), 0.04, 0.3);
      this.g2 = [0, 0];
      this.env = 0; this.crackEnv = 0; this.crackMul = 0; this.crackDensity = 0;
    }
    start(dist, gain, p) {
      const r = this.rng;
      this.active = true; this.t = 0; this.dist = dist; this.gain = gain;
      this.dur = lerp(5, 16, dist) * r.range(0.8, 1.25);
      this.nb = 3 + ((r.next() * 6) | 0);
      for (let k = 0; k < this.nb; k++) {
        this.bt[k] = k === 0 ? r.range(0.02, 0.25) : this.dur * 0.6 * Math.pow(r.next(), 1.5);
        this.ba[k] = lerp(0.03, 0.7, dist) * r.range(0.5, 1.5);
        this.bd[k] = r.range(0.5, 2.2) * lerp(0.8, 1.7, dist);
        this.bh[k] = k === 0 && dist < 0.4 ? 1 : r.range(0.25, 1);
      }
      // Normalize so the loudest moment of the roll sits at 1.
      let peak = 0;
      for (let t = 0; t < this.dur * 1.5; t += 0.05) peak = Math.max(peak, this.shape(t));
      this.norm = 1 / Math.max(peak, 1e-3);
      this.cut = lerp(1100, 170, dist) * r.range(0.8, 1.2);
      // Near strikes open with a crack: tearing noise, bright, a fraction of a second.
      const crack = dist < 0.38 ? (0.38 - dist) / 0.38 : 0;
      this.crackEnv = crack * r.range(0.6, 1);
      this.crackMul = Math.exp(-1 / (r.range(0.08, 0.22) * this.sr));
      this.crackDensity = r.range(0.04, 0.15);
      pan(p, this.g2); this.gl = this.g2[0]; this.gr = this.g2[1];
    }
    shape(t) {
      let e = 0;
      for (let k = 0; k < this.nb; k++) {
        const x = t - this.bt[k];
        if (x <= 0) continue;
        e += this.bh[k] * (x < this.ba[k] ? smooth(x / this.ba[k]) : Math.exp(-(x - this.ba[k]) / this.bd[k]));
      }
      return e;
    }
    control(dt) {
      this.t += dt;
      const e = this.shape(this.t) * this.norm;
      this.env = e * this.gain * (0.65 + 0.7 * this.flutter.step(dt));
      const c = this.cut * (0.55 + 0.6 * e);
      this.lpL.set(c, 0.6); this.lpR.set(c, 0.6);
      if (this.t > this.dur * 1.6 && this.crackEnv < 1e-4) this.active = false;
    }
    tick(out) {
      const r = this.rng;
      // Brown for weight, some pink so it still reaches a small speaker's range.
      let l = this.dcL.hp(this.lpL.lp(this.brownL.next() * 0.8 + this.pinkL.next() * 0.6));
      let rr = this.dcR.hp(this.lpR.lp(this.brownR.next() * 0.8 + this.pinkR.next() * 0.6));
      l *= this.env; rr *= this.env;
      if (this.crackEnv > 1e-4) {
        const spike = r.next() < this.crackDensity ? r.bipolar() * 3 : r.bipolar() * 0.25;
        const c = this.crackLp.lp(this.crackHp.hp(spike)) * this.crackEnv * this.gain;
        this.crackEnv *= this.crackMul;
        l += c; rr += c;
      }
      out[0] += l * this.gl * 2; out[1] += rr * this.gr * 2;
    }
  }

  class StormScene extends Scene {
    constructor(sr, seed, params) {
      super(sr, seed, STORM_SPEC, params);
      const rng = this.rng;
      const nr = rng.fork();
      this.pinkL = new Pink(nr.fork()); this.pinkR = new Pink(nr.fork());
      this.brownL = new Brown(nr.fork()); this.brownR = new Brown(nr.fork());
      this.hpL = new Svf(sr, 260, 0.7); this.hpR = new Svf(sr, 260, 0.7);
      this.lpL = new Svf(sr, 6000, 0.6); this.lpR = new Svf(sr, 6000, 0.6);
      this.roarL = new Svf(sr, 450, 0.6); this.roarR = new Svf(sr, 450, 0.6);
      this.gr = rng.fork();
      this.grains = [];
      for (let i = 0; i < 64; i++) this.grains.push(new GrainVoice(rng.fork(), sr));
      this.splats = new Poisson(rng.fork());
      this.patter = new Poisson(rng.fork());
      this.patLpL = new Svf(sr, 2200, 0.6); this.patLpR = new Svf(sr, 2200, 0.6);
      this.patHpL = new OnePole(sr, 300); this.patHpR = new OnePole(sr, 300);
      this.pl = 0; this.pr = 0; this.patterRate = 0;
      this.plops = new Poisson(rng.fork());
      this.weather = new Drift(rng.fork(), 30, 120);
      this.gust = new Drift(rng.fork(), 2, 10);
      this.storm = new Drift(rng.fork(), 60, 240);
      this.tr = rng.fork();
      this.thunders = [new Thunder(rng.fork(), sr), new Thunder(rng.fork(), sr), new Thunder(rng.fork(), sr)];
      this.nextThunder = this.tr.range(4, 15);
      this.surge = 0;
      this.int = 0; this.splatRate = 0; this.plopRate = 0;
      this.out = [0, 0];
    }
    action(id) {
      if (id === 'thunder') this.strike(null);
      if (id === 'near') this.strike(this.tr.range(0, 0.15));
      if (id === 'far') this.strike(this.tr.range(0.75, 1));
    }
    strike(dist) {
      const t = freeVoice(this.thunders);
      if (!t) return;
      const r = this.tr, p = this.p;
      if (dist == null) {
        // The storm center drifts, so strikes come in nearer and farther phases.
        const close = clamp(p.close + p.variation * 0.6 * (this.storm.value - 0.5), 0, 1);
        dist = Math.pow(r.next(), lerp(0.5, 2.6, close));
      }
      const gain = p.loud * lerp(1, 0.3, dist) * r.range(0.75, 1.1);
      t.start(dist, gain, r.range(-0.6, 0.6));
      if (dist < 0.5) this.surge = Math.min(0.5, this.surge + (0.5 - dist) * r.range(0.2, 0.6)); // rain gushes after a near strike
      this.emit({ type: 'thunder', label: dist < 0.25 ? 'near strike' : dist < 0.6 ? 'thunder' : 'far rumble', distance: +dist.toFixed(2), gain: +gain.toFixed(2), seconds: +t.dur.toFixed(1) });
    }
    control() {
      const p = this.p, v = p.variation, dt = this.dt;
      const w = this.weather.step(dt), g = this.gust.step(dt);
      this.storm.step(dt);
      this.surge *= Math.exp(-dt / 25);
      const i = clamp(p.rain * (1 + v * 0.9 * (w - 0.5) + v * 0.5 * (g - 0.5)) + this.surge, 0.03, 1.4);
      this.int = i;
      this.splatRate = lerp(40, 400, i);
      this.patterRate = lerp(1500, 9000, i);
      this.plopRate = lerp(5, 45, i);
      const c = lerp(2500, 10000, p.bright) * (0.65 + 0.35 * i);
      this.lpL.set(c, 0.6); this.lpR.set(c, 0.6);
      if (p.thunder > 0) {
        this.nextThunder -= dt;
        if (this.nextThunder <= 0) {
          this.strike(null);
          const mean = 240 * Math.pow(12 / 240, p.thunder) * lerp(1.4, 0.7, this.storm.value); // 0.5 → about 50 s
          this.nextThunder = Math.max(6, this.tr.exp(mean));
        }
      }
      let te = 0;
      for (let k = 0; k < this.thunders.length; k++) {
        const t = this.thunders[k];
        if (t.active) { t.control(dt); te = Math.max(te, t.env); }
      }
      this.meters.intensity = Math.min(1, i); this.meters.storm = this.storm.value; this.meters.thunder = Math.min(1, te);
    }
    tick() {
      const sr = this.sr, r = this.gr;
      if (this.splats.tick(this.splatRate / sr)) {
        const v = freeVoice(this.grains);
        if (v) { const u = r.next(); v.start(r.logRange(700, 3200), 0.6, 0.1 + 0.9 * u * u * u, r.range(1, 4), r.range(-0.9, 0.9), sr, true); }
      }
      if (this.plops.tick(this.plopRate / sr)) {
        const v = freeVoice(this.grains);
        if (v) v.start(r.logRange(250, 700), 0.7, r.range(0.4, 1.2), r.range(6, 16), r.range(-0.9, 0.9), sr, true);
      }
      let l = 0, rr = 0;
      // Patter: thousands of tiny drops a second through one dull filter per side. Dense enough to blend.
      if (this.patter.tick(this.patterRate / sr)) { const u = r.next(); const a = u * u * (r.next() < 0.5 ? -1 : 1); if (r.next() < 0.5) this.pl += a; else this.pr += a; }
      l += this.patLpL.lp(this.patHpL.hp(this.pl)) * 0.5; rr += this.patLpR.lp(this.patHpR.hp(this.pr)) * 0.5;
      this.pl = 0; this.pr = 0;
      for (let k = 0; k < this.grains.length; k++) {
        const v = this.grains[k];
        if (!v.active) continue;
        const s = v.tick();
        l += s * v.gl; rr += s * v.gr;
      }
      const i = this.int;
      const bed = 0.22 * i;
      const roar = 0.18 * i;
      l = l * 0.35 * (0.4 + 0.6 * i) + this.lpL.lp(this.hpL.hp(this.pinkL.next())) * bed + this.roarL.lp(this.brownL.next()) * roar;
      rr = rr * 0.35 * (0.4 + 0.6 * i) + this.lpR.lp(this.hpR.hp(this.pinkR.next())) * bed + this.roarR.lp(this.brownR.next()) * roar;
      const o = this.out;
      o[0] = 0; o[1] = 0;
      for (let k = 0; k < this.thunders.length; k++) if (this.thunders[k].active) this.thunders[k].tick(o);
      this.l = l + o[0]; this.r = rr + o[1];
    }
  }

  // --- Brook -----------------------------------------------------------------------------------------------

  const BROOK_SPEC = {
    id: 'brook', name: 'Brook',
    blurb: 'A brook’s babble is thousands of bubbles a second, each a click and then a ring whose pitch is set by its size, rising as it surfaces: mostly tiny, high ones, a few big, low ones. Five riffles take turns over a steady splash.',
    params: [
      { id: 'flow', label: 'Flow', def: 0.5 },
      { id: 'size', label: 'Stream size', def: 0.4 },
      { id: 'babble', label: 'Babble', def: 0.55 },
      { id: 'splash', label: 'Splash', def: 0.5 },
      { id: 'variation', label: 'Variation', def: 0.6 },
    ],
    meters: [{ id: 'flow', label: 'Flow' }, { id: 'burst', label: 'Burstiness' }, { id: 'rate', label: 'Bubbles/s', max: 4000 }],
    actions: [{ id: 'reroll', label: 'Move the riffles' }],
  };

  class BrookScene extends Scene {
    constructor(sr, seed, params) {
      super(sr, seed, BROOK_SPEC, params);
      const rng = this.rng;
      this.br = rng.fork();
      this.bubbles = [];
      for (let i = 0; i < 160; i++) this.bubbles.push(new BubbleVoice());
      this.riffles = [];
      this.rr = rng.fork();
      for (let i = 0; i < 5; i++) {
        const r = this.rr.fork();
        this.riffles.push({ rng: r, poisson: new Poisson(r.fork()), burst: new Drift(r.fork(), 0.08, 0.7), presence: new Drift(r.fork(), 20, 90), rate: 0 });
        this.roll(this.riffles[i]);
      }
      this.flow = new Drift(rng.fork(), 45, 180);
      const nr = rng.fork();
      this.pinkL = new Pink(nr.fork()); this.pinkR = new Pink(nr.fork());
      this.brownL = new Brown(nr.fork()); this.brownR = new Brown(nr.fork());
      this.hpL = new Svf(sr, 300, 0.6); this.hpR = new Svf(sr, 300, 0.6);
      this.lpL = new OnePole(sr, 9000); this.lpR = new OnePole(sr, 9000);
      this.lowL = new Svf(sr, 300, 0.6); this.lowR = new Svf(sr, 300, 0.6);
      this.clickL = 0; this.clickR = 0; this.clickMul = Math.exp(-1 / (0.00015 * sr));
      this.chpL = new OnePole(sr, 2000); this.chpR = new OnePole(sr, 2000);
      this.splash = 0; this.total = 0; this.fl = 0;
    }
    roll(f) {
      const r = f.rng;
      f.pan = r.range(-0.85, 0.85);
      f.shift = r.logRange(0.7, 1.4); // this riffle's bubbles run a little bigger or smaller
      f.share = r.logRange(0.5, 2); // its share of the stream's bubbles
      f.xi = r.range(0.05, 0.16);
    }
    action(id) {
      if (id === 'reroll') { for (const f of this.riffles) this.roll(f); this.emit({ type: 'riffles', label: 'riffles moved' }); }
    }
    control() {
      const p = this.p, v = p.variation, dt = this.dt;
      const fl = clamp(p.flow * (1 + v * 0.8 * (this.flow.step(dt) - 0.5)), 0.02, 1.3);
      this.fl = fl;
      let total = 0, bursts = 0;
      for (let i = 0; i < this.riffles.length; i++) {
        const f = this.riffles[i];
        const b = f.burst.step(dt), pr = f.presence.step(dt);
        const presence = lerp(1, smooth(clamp(pr * 1.6 - 0.2, 0, 1)), v);
        f.rate = 360 * f.share * lerp(0.15, 1, fl) * (0.3 + 1.4 * b) * presence * lerp(0.4, 1.6, p.babble);
        total += f.rate; bursts += b;
      }
      this.total = total;
      this.splash = p.splash * lerp(0.3, 1, fl);
      this.meters.flow = Math.min(1, fl); this.meters.burst = bursts / 5; this.meters.rate = total;
    }
    tick() {
      const sr = this.sr, p = this.p, r = this.br;
      const rMin = lerp(0.35, 0.8, p.size), rMax = lerp(4, 10, p.size); // mm: 0.35 mm rings near 9 kHz, 8 mm near 400 Hz
      for (let i = 0; i < this.riffles.length; i++) {
        const f = this.riffles[i];
        if (f.poisson.tick(f.rate / sr)) {
          const v = freeVoice(this.bubbles);
          if (v) {
            const rad = rMin * f.shift * Math.pow(rMax / rMin, Math.pow(r.next(), 1.8)); // mostly small
            const u = r.next();
            const amp = (0.4 + 0.6 * u) * Math.pow(rad / 2, 0.25);
            const pp = f.pan + r.range(-0.15, 0.15);
            v.start(rad, f.xi * r.range(0.7, 1.4), amp, pp, sr);
            // The bubble pinching off makes a click before it rings.
            const c = amp * r.range(0.3, 1);
            this.clickL += c * v.gl; this.clickR += c * v.gr;
          }
        }
      }
      let l = 0, rr = 0;
      for (let i = 0; i < this.bubbles.length; i++) {
        const v = this.bubbles[i];
        if (!v.active) continue;
        const s = v.tick();
        l += s * v.gl; rr += s * v.gr;
      }
      const cl = this.chpL.hp(r.bipolar() * this.clickL), cr = this.chpR.hp(r.bipolar() * this.clickR);
      this.clickL *= this.clickMul; this.clickR *= this.clickMul;
      const sp = this.splash, bub = 0.04 * lerp(0.6, 1.2, p.babble), low = 0.45 * this.fl;
      this.l = l * bub + cl * 0.12 + this.lpL.lp(this.hpL.hp(this.pinkL.next())) * sp * 0.3 + this.lowL.lp(this.brownL.next()) * low;
      this.r = rr * bub + cr * 0.12 + this.lpR.lp(this.hpR.hp(this.pinkR.next())) * sp * 0.3 + this.lowR.lp(this.brownR.next()) * low;
    }
  }

  // --- Ocean waves -----------------------------------------------------------------------------------------

  const OCEAN_SPEC = {
    id: 'ocean', name: 'Ocean waves',
    blurb: 'Each wave is its own event: a swell that builds, a break, then a long hissing wash as the foam drains. The tone stays broad and mostly steady, as in recordings; the waves are shaped by loudness. Waves come in sets, and some break twice.',
    params: [
      { id: 'size', label: 'Wave size', def: 0.5 },
      { id: 'period', label: 'Time between waves', def: 0.5 },
      { id: 'distance', label: 'Distance to shore', def: 0.5 },
      { id: 'fizz', label: 'Foam hiss', def: 0.35 },
      { id: 'surf', label: 'Distant surf', def: 0.4 },
      { id: 'variation', label: 'Variation', def: 0.6 },
    ],
    meters: [{ id: 'set', label: 'Wave set' }, { id: 'wave', label: 'Wave' }, { id: 'foam', label: 'Foam' }],
    actions: [{ id: 'wave', label: 'Wave now' }, { id: 'big', label: 'Big wave' }],
  };

  class Wave {
    constructor(rng, sr) {
      this.rng = rng; this.sr = sr; this.active = false;
      this.pinkL = new Pink(rng.fork()); this.pinkR = new Pink(rng.fork());
      this.lpL = new Svf(sr); this.lpR = new Svf(sr);
      this.hpL = new OnePole(sr, 120); this.hpR = new OnePole(sr, 120);
      this.fzL = new Svf(sr, 2500, 0.6); this.fzR = new Svf(sr, 2500, 0.6);
      this.g2 = [0, 0];
      this.lvl = 0; this.foam = 0;
    }
    start(size, dist, fizz, p) {
      const r = this.rng;
      this.active = true; this.t = 0; this.size = size; this.fizz = fizz;
      this.tb = r.range(1.5, 3.5);
      this.tc = r.range(0.3, 0.8) * (0.7 + 0.6 * size);
      this.tw = r.range(4, 9) * (0.6 + 0.8 * Math.min(size, 1.3));
      this.twice = r.chance(0.35);
      this.t2 = r.range(0.4, 1.4); this.h2 = r.range(0.3, 0.7);
      this.bright = 1 - 0.6 * dist;
      this.peakCut = (4000 + 5000 * Math.min(size, 1.3)) * this.bright * r.range(0.85, 1.15);
      this.gain = (1 - 0.5 * dist) * Math.min(size, 1.5);
      pan(p, this.g2); this.gl = this.g2[0]; this.gr = this.g2[1];
    }
    level(t) {
      const tb = this.tb, tc = this.tc;
      if (t < tb) return 0.2 * (t / tb) * (t / tb);
      const x = t - tb;
      let e = x < tc ? lerp(0.2, 1, smooth(x / tc)) : Math.exp(-(x - tc) / (this.tw * 0.45));
      if (this.twice) {
        const y = x - tc - this.t2;
        if (y > 0) e += this.h2 * (y < 0.3 ? smooth(y / 0.3) : Math.exp(-(y - 0.3) / (this.tw * 0.3)));
      }
      return e;
    }
    control(dt) {
      this.t += dt;
      const t = this.t, tb = this.tb, tc = this.tc;
      this.lvl = this.level(t) * this.gain;
      // The tone opens up only modestly: a swell is darker, a break brighter, the wash in between.
      const pc = this.peakCut, x = t - tb - tc;
      let cut;
      if (t < tb) cut = pc * 0.35;
      else if (x < 0) cut = lerp(pc * 0.35, pc, smooth((t - tb) / tc));
      else cut = pc * (0.55 + 0.45 * Math.exp(-x / (this.tw * 0.4)));
      this.lpL.set(cut, 0.6); this.lpR.set(cut * 1.04, 0.6);
      // Foam: starts at the break and lingers after the roar fades.
      const y = t - tb - tc * 0.5;
      this.foam = y > 0 ? this.fizz * Math.min(this.size, 1.3) * this.bright * (1 - Math.exp(-y / 0.5)) * Math.exp(-y / (this.tw * 0.6)) : 0;
      if (t > tb + tc + this.tw * 2.5) this.active = false;
    }
    tick(out) {
      const nl = this.pinkL.next(), nr = this.pinkR.next();
      let l = this.lpL.lp(this.hpL.hp(nl)) * this.lvl;
      let rr = this.lpR.lp(this.hpR.hp(nr)) * this.lvl;
      if (this.foam > 1e-4) {
        // A dense, fine hiss with a little grain: many bubbles bursting at once.
        const g = 1 + 0.6 * this.rng.bipolar();
        l += this.fzL.hp(nr) * this.foam * g * 0.9;
        rr += this.fzR.hp(nl) * this.foam * g * 0.9;
      }
      out[0] += l * this.gl; out[1] += rr * this.gr;
    }
  }

  class OceanScene extends Scene {
    constructor(sr, seed, params) {
      super(sr, seed, OCEAN_SPEC, params);
      const rng = this.rng;
      this.waves = [];
      for (let i = 0; i < 5; i++) this.waves.push(new Wave(rng.fork(), sr));
      this.wr = rng.fork();
      this.set_ = new Drift(rng.fork(), 30, 90);
      this.weather = new Drift(rng.fork(), 60, 200);
      const nr = rng.fork();
      this.brownL = new Brown(nr.fork()); this.brownR = new Brown(nr.fork());
      this.pinkL = new Pink(nr.fork()); this.pinkR = new Pink(nr.fork());
      this.lowL = new Svf(sr, 400, 0.6); this.lowR = new Svf(sr, 400, 0.6);
      this.midL = new Svf(sr, 3000, 0.6); this.midR = new Svf(sr, 3000, 0.6);
      this.hpL = new OnePole(sr, 150); this.hpR = new OnePole(sr, 150);
      this.next = this.wr.range(0.2, 2);
      this.surfGain = 0;
      this.out = [0, 0];
    }
    action(id) {
      if (id === 'wave') this.wave(1);
      if (id === 'big') this.wave(1.6);
    }
    wave(boost) {
      const w = freeVoice(this.waves);
      if (!w) return;
      const p = this.p, r = this.wr, v = p.variation;
      let size = lerp(0.35, 1.1, p.size) * (1 + v * 0.8 * (this.set_.value - 0.5)) * r.range(1 - 0.3 * v, 1 + 0.2 * v);
      let big = boost > 1;
      if (!big && r.chance(0.04 * v)) big = true; // now and then one bigger than the rest
      if (big) size *= boost > 1 ? boost : 1.5;
      const dist = clamp(p.distance + r.range(-0.15, 0.25), 0, 1);
      w.start(size, dist, p.fizz, r.range(-0.55, 0.55));
      this.emit({ type: 'wave', label: big ? 'big wave' : 'wave', size: +size.toFixed(2), distance: +dist.toFixed(2) });
    }
    control() {
      const p = this.p, dt = this.dt, v = p.variation;
      this.set_.step(dt);
      const w = this.weather.step(dt);
      this.next -= dt;
      if (this.next <= 0) {
        this.wave(1);
        const mean = lerp(6, 16, p.period);
        // Waves are nearly periodic, unlike rain: jitter around the mean rather than exponential gaps.
        this.next = mean * this.wr.range(1 - 0.35 * v, 1 + 0.35 * v) * lerp(1.15, 0.85, this.set_.value);
      }
      let lv = 0, fm = 0;
      for (let i = 0; i < this.waves.length; i++) {
        const wv = this.waves[i];
        if (wv.active) { wv.control(dt); lv = Math.max(lv, wv.lvl); fm = Math.max(fm, wv.foam); }
      }
      this.surfGain = p.surf * (1 + v * 0.8 * (w - 0.5)) * (1 - 0.4 * p.distance);
      this.meters.set = this.set_.value; this.meters.wave = Math.min(1, lv); this.meters.foam = Math.min(1, fm * 2);
    }
    tick() {
      const o = this.out;
      o[0] = 0; o[1] = 0;
      for (let i = 0; i < this.waves.length; i++) if (this.waves[i].active) this.waves[i].tick(o);
      const s = this.surfGain;
      const l = this.lowL.lp(this.brownL.next()) * s * 0.12 + this.midL.lp(this.hpL.hp(this.pinkL.next())) * s * 0.25;
      const r = this.lowR.lp(this.brownR.next()) * s * 0.12 + this.midR.lp(this.hpR.hp(this.pinkR.next())) * s * 0.25;
      this.l = o[0] * 1.2 + l; this.r = o[1] * 1.2 + r;
    }
  }

  // gain: per-scene loudness trim so every scene sits near -27 dBFS RMS at the default volume (render.js all).
  const SCENES = {
    rain: { spec: RAIN_SPEC, make: (sr, seed, p) => new RainScene(sr, seed, p), gain: 3 },
    storm: { spec: STORM_SPEC, make: (sr, seed, p) => new StormScene(sr, seed, p), gain: 2.4 },
    brook: { spec: BROOK_SPEC, make: (sr, seed, p) => new BrookScene(sr, seed, p), gain: 1.4 },
    ocean: { spec: OCEAN_SPEC, make: (sr, seed, p) => new OceanScene(sr, seed, p), gain: 1.9 },
  };

  // ---------------------------------------------------------------------------------------------------------
  // Engine: the one object a host talks to

  /**
   * Holds the playing scene, crossfades when it changes, applies volume and a soft limiter, and fades in at
   * start. Hosts call render() with output buffers and read events/levels between blocks.
   */
  class Engine {
    constructor(sr) {
      this.sr = sr;
      this.scene = null; this.old = null;
      this.xf = 1; this.xfStep = 1 / (1.5 * sr);
      this.volume = 0.7; this.gain = 0;
      this.volStep = 1 - Math.exp(-1 / (0.05 * sr));
      this.fadeIn = 0; this.fadeStep = 1 / (2 * sr);
      this.peak = 0; this.sum = 0; this.count = 0; this.limited = 0;
      this.size = 0; this.aL = null; this.aR = null; this.bL = null; this.bR = null;
    }
    setScene(id, seed, params) {
      const s = SCENES[id];
      if (!s) throw new Error('unknown scene ' + id);
      const next = s.make(this.sr, seed >>> 0, params);
      next.sceneGain = s.gain;
      if (this.scene && this.fadeIn > 0) { this.old = this.scene; this.xf = 0; } else this.old = null;
      this.scene = next;
    }
    /**
     * Host messages, the same from every host: {type: 'scene', id, seed, params}, {type: 'set', id, v},
     * {type: 'volume', v}, {type: 'action', id}.
     */
    message(m) {
      if (m.type === 'scene') this.setScene(m.id, m.seed, m.params);
      else if (m.type === 'set') this.set(m.id, m.v);
      else if (m.type === 'volume') this.volume = m.v;
      else if (m.type === 'action') this.action(m.id);
    }
    /** What a host shows between blocks: scene time, meters, levels and new events. */
    report() {
      const s = this.scene;
      return { t: s ? s.time : 0, scene: s ? s.spec.id : null, meters: s ? Object.assign({}, s.meters) : {}, levels: this.levels(), events: this.drainEvents() };
    }
    set(id, v) { if (this.scene) this.scene.set(id, v); }
    action(id) { if (this.scene) this.scene.action(id); }
    drainEvents() {
      if (!this.scene || !this.scene.events.length) return [];
      const e = this.scene.events; this.scene.events = []; return e;
    }
    /** Peak and RMS since the last call, and how many samples the limiter touched. */
    levels() {
      const r = { peak: this.peak, rms: Math.sqrt(this.sum / Math.max(1, this.count)), limited: this.limited };
      this.peak = 0; this.sum = 0; this.count = 0; this.limited = 0;
      return r;
    }
    ensure(n) {
      if (n <= this.size) return;
      this.size = n;
      this.aL = new Float32Array(n); this.aR = new Float32Array(n); this.bL = new Float32Array(n); this.bR = new Float32Array(n);
    }
    render(L, R, n) {
      if (!this.scene) { L.fill(0, 0, n); R.fill(0, 0, n); return; }
      this.ensure(n);
      const aL = this.aL, aR = this.aR, bL = this.bL, bR = this.bR;
      this.scene.render(aL, aR, n);
      const old = this.old;
      if (old) old.render(bL, bR, n);
      const g1 = this.scene.sceneGain, g0 = old ? old.sceneGain : 0;
      for (let i = 0; i < n; i++) {
        this.gain += (this.volume - this.gain) * this.volStep;
        if (this.fadeIn < 1) this.fadeIn = Math.min(1, this.fadeIn + this.fadeStep);
        let l = aL[i] * g1, r = aR[i] * g1;
        if (old) {
          if (this.xf < 1) this.xf = Math.min(1, this.xf + this.xfStep);
          const a = Math.sin(this.xf * Math.PI / 2), b = Math.cos(this.xf * Math.PI / 2);
          l = l * a + bL[i] * g0 * b; r = r * a + bR[i] * g0 * b;
        }
        const g = this.gain * smooth(this.fadeIn);
        l = this.limit(l * g); r = this.limit(r * g);
        L[i] = l; R[i] = r;
        const m = Math.max(Math.abs(l), Math.abs(r));
        if (m > this.peak) this.peak = m;
        this.sum += (l * l + r * r) * 0.5; this.count++;
      }
      if (old && this.xf >= 1) this.old = null;
    }
    /** Transparent below 0.7, then bends smoothly toward 1.0 and never past it. */
    limit(x) {
      const a = Math.abs(x);
      if (a <= 0.7) return x;
      this.limited++;
      const y = 0.7 + 0.3 * Math.tanh((a - 0.7) / 0.3);
      return x < 0 ? -y : y;
    }
  }

  return { Engine, SCENES, Rng, CONTROL };
}

if (typeof module !== 'undefined' && module.exports) module.exports = NatureDSP;
