/* Slime Client – death effects for the launcher previews: a port of the mod's DeathFx.java (same kinds,
   timings and motion). window.deathFx(kind) makes one effect; effect.step(dt) advances it and
   effect.draw() returns what to draw this frame, in blocks around the death spot (y up):
     sprites: { x, y, z, size, rot, cell, glow, rgb, alpha } – camera-facing squares from the atlas
     polys:   { pts: [[x, y, z] x3 or x4], colors: [rgba x n] } – the dragon's rays and lightning (glowing) */
(function () {
  const TAU = Math.PI * 2;
  const GLOW_C = 0, STAR = 1, BLOB = 2, SOUL = 3, FLAME = 4, SMOKE = 5, BOOM = 8, ORB = 9, ENDER = 10, DOT = 11;
  const LIFE = { slime: 2.4, soul: 3.2, thunder: 2.4, firework: 3.2, dragon: 6.2, chips: 6.4 };
  const CHIP_BURST = 0.12, CHIP_R = 1.7 / 16, CHIP_H = 0.19 / 16;
  const FIREWORK_COLORS = [0xff4fd8, 0x46f0ff, 0xffc94d];

  /** Small seeded generator (the rays use a fixed seed, like the dragon's). */
  function rng(seed) {
    let s = seed >>> 0;
    return () => {
      s = (s + 0x6d2b79f5) >>> 0;
      let t = s;
      t = Math.imul(t ^ (t >>> 15), t | 1);
      t ^= t + Math.imul(t ^ (t >>> 7), t | 61);
      return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
    };
  }

  /** Colour versions ("kind|lo|hi", like DeathFx.java): a colour mapped by brightness from lo (dark) to hi (bright). */
  function tinter(lo, hi) {
    const L = [16, 8, 0].map((s) => (parseInt(lo, 16) >> s) & 255), H = [16, 8, 0].map((s) => (parseInt(hi, 16) >> s) & 255);
    const map = (r, g, b) => {
      const l = Math.min(1, (0.3 * r + 0.59 * g + 0.11 * b) / 255);
      return [0, 1, 2].map((i) => Math.round(L[i] + (H[i] - L[i]) * l));
    };
    return {
      rgb: (v) => { const [r, g, b] = map((v >> 16) & 255, (v >> 8) & 255, v & 255); return (r << 16) | (g << 8) | b; },
      rgba: (c) => [...map(c[0], c[1], c[2]), c[3]],
    };
  }

  window.deathFx = function deathFx(full) {
    const [kind, lo, hi] = String(full).split('|');
    const tint = lo && hi ? tinter(lo, hi) : null;
    const e = { kind, age: 0, life: LIFE[kind] || 2, emit: 0, emit2: 0, ps: [], rnd: rng(Date.now() ^ 0x5bd1), bolt: [], chips: [], shock: -1 };
    const rf = () => e.rnd();
    const add = (cell, glow, rgb, x, y, z, vx, vy, vz, life, size) => {
      const p = { cell, glow, rgb, x, y, z, vx, vy, vz, life, size0: size, size1: size, age: 0, grav: 0, drag: 0, rot: rf() * TAU, spin: 0, fadeIn: 0.06, bounce: -1, twinkle: 0 };
      e.ps.push(p);
      return p;
    };

    // ---------------------------------------------------------------- start
    if (kind === 'slime') {
      for (let k = 0; k < 28; k++) {
        const a = rf() * TAU, sp = 1.4 + rf() * 2.2;
        const p = add(BLOB, false, 0xffffff, 0, 0.9 + rf() * 0.4, 0, Math.cos(a) * sp, 2.2 + rf() * 2.8, Math.sin(a) * sp, 1.5 + rf() * 0.8, 0.14 + rf() * 0.16);
        p.grav = 11; p.bounce = 0.45; p.spin = (rf() - 0.5) * 8; p.size1 = p.size0 * 0.5;
      }
      for (let k = 0; k < 14; k++) {
        const a = rf() * TAU, sp = 0.6 + rf() * 1.4;
        const p = add(GLOW_C, true, 0x7cff6b, 0, 0.9, 0, Math.cos(a) * sp, 0.5 + rf() * 1.5, Math.sin(a) * sp, 0.6 + rf() * 0.4, 0.35);
        p.drag = 2; p.size1 = 0.05;
      }
    } else if (kind === 'soul') {
      for (let k = 0; k < 18; k++) {
        const a = (TAU * k) / 18;
        const p = add(GLOW_C, true, 0x4fe3ff, 0, 0.15, 0, Math.cos(a) * 2.2, 0.1, Math.sin(a) * 2.2, 0.7, 0.4);
        p.drag = 3; p.size1 = 0.08;
      }
    } else if (kind === 'thunder') {
      e.bolt = [rf() * 1000, rf() * 1000];
      const flash = add(GLOW_C, true, 0xcfefff, 0, 0.6, 0, 0, 0, 0, 0.45, 3.2);
      flash.size1 = 1.2; flash.fadeIn = 0.01;
      for (let k = 0; k < 34; k++) {
        const a = rf() * TAU, sp = 1.5 + rf() * 3;
        const p = add(STAR, true, k % 3 === 0 ? 0xffffff : 0x9fd8ff, 0, 0.1, 0, Math.cos(a) * sp, 1.5 + rf() * 3.5, Math.sin(a) * sp, 0.6 + rf() * 0.7, 0.12 + rf() * 0.08);
        p.grav = 9; p.bounce = 0.35; p.size1 = 0.03;
      }
      for (let k = 0; k < 14; k++) {
        const a = (TAU * k) / 14 + rf() * 0.3;
        const p = add(SMOKE, false, 0x3a3f48, Math.cos(a) * 0.2, 0.1, Math.sin(a) * 0.2, Math.cos(a) * 1.4, 0.25 + rf() * 0.3, Math.sin(a) * 1.4, 1.4 + rf() * 0.6, 0.3);
        p.drag = 1.8; p.size1 = 0.9; p.spin = (rf() - 0.5) * 2; p.fadeIn = 0.15;
      }
    }

    // ---------------------------------------------------------------- update
    function step(dt) {
      const t0 = e.age;
      e.age += dt;
      const t = e.age;
      if (kind === 'soul' && t < 2.4) {
        e.emit += dt * 46;
        while (e.emit >= 1) {
          e.emit -= 1;
          const h = Math.min(1, t / 2.4), strand = rf() < 0.5 ? 0 : Math.PI;
          const a = t * 7 + strand, r = 0.75 * (1 - h * 0.45);
          const p = add(FLAME, true, 0x4fe3ff, Math.cos(a) * r, 0.2 + h * 2.4, Math.sin(a) * r, (rf() - 0.5) * 0.2, 0.5 + rf() * 0.4, (rf() - 0.5) * 0.2, 0.6 + rf() * 0.3, 0.28 + rf() * 0.1);
          p.size1 = 0.04;
        }
      }
      if (kind === 'firework') {
        for (let k = 0; k < 3; k++) {
          const launch = k * 0.28, burst = launch + 0.62, ox = (k - 1) * 0.55, oz = k === 1 ? 0.3 : -0.2, by = 2.2 + k * 0.3;
          if (t0 < burst && t >= burst) {
            const col = FIREWORK_COLORS[k];
            const flash = add(GLOW_C, true, col, ox, by, oz, 0, 0, 0, 0.4, 2.6);
            flash.size1 = 0.4; flash.fadeIn = 0.01;
            for (let s = 0; s < 46; s++) {
              const u = rf() * 2 - 1, a = rf() * TAU, rr = Math.sqrt(1 - u * u), sp = 2.4 + rf() * 0.6;
              const p = add(DOT, false, s % 4 === 0 ? 0xffffff : col, ox, by, oz, Math.cos(a) * rr * sp, u * sp, Math.sin(a) * rr * sp, 1.1 + rf() * 0.5, 0.17);
              p.grav = 1.6; p.drag = 1.7; p.size1 = 0.05; p.twinkle = rf() * 10 + 8;
            }
          }
          if (t >= launch && t < burst) {
            const f = (t - launch) / (burst - launch), ry = 0.3 + (by - 0.3) * (1 - (1 - f) * (1 - f));
            const p = add(STAR, true, 0xffe2a8, ox + (rf() - 0.5) * 0.04, ry, oz + (rf() - 0.5) * 0.04, (rf() - 0.5) * 0.3, -0.4, (rf() - 0.5) * 0.3, 0.45, 0.09);
            p.size1 = 0.02;
          }
        }
      }
      if (kind === 'dragon') {
        const life = 5, rise = Math.min(t, life) * 0.12;
        if (t < life) {
          e.emit += dt * 26;
          while (e.emit >= 1) {
            e.emit -= 1;
            const a = rf() * TAU, u = rf() * 2 - 1, rr = Math.sqrt(1 - u * u), sp = 0.4 + rf() * 0.9;
            const p = add(ENDER, true, rf() < 0.3 ? 0xf2c6ff : 0xc77dff, 0, 1 + rise, 0, Math.cos(a) * rr * sp, u * sp + 0.2, Math.sin(a) * rr * sp, 0.9 + rf() * 0.6, 0.07 + rf() * 0.05);
            p.drag = 0.8; p.size1 = 0.02;
          }
        }
        const every = t < life * 0.8 ? 0.42 : 0.06;
        if (t > 0.9 && t < life) {
          e.emit2 += dt;
          while (e.emit2 >= every) {
            e.emit2 -= every;
            const big = t >= life * 0.8;
            const ox = (rf() - 0.5) * (big ? 1.4 : 0.9), oy = 1 + rise + (rf() - 0.5) * (big ? 0.9 : 0.6), oz = (rf() - 0.5) * (big ? 1.4 : 0.9);
            const p = add(BOOM, false, 0xffffff, ox, oy, oz, 0, 0.15, 0, 0.42 + rf() * 0.2, big ? 0.45 + rf() * 0.35 : 0.3);
            p.size1 = p.size0 * 1.5; p.fadeIn = 0.02;
          }
        }
        if (t0 < life && t >= life) {
          const flash = add(GLOW_C, true, 0xffffff, 0, 1 + rise, 0, 0, 0, 0, 0.5, 2.8);
          flash.size1 = 0.3; flash.fadeIn = 0.01;
          for (let k = 0; k < 18; k++) {
            const a = rf() * TAU, sp = 0.8 + rf() * 1.6;
            const p = add(ORB, true, 0xffffff, 0, 1 + rise, 0, Math.cos(a) * sp, 2 + rf() * 2.5, Math.sin(a) * sp, 1 + rf() * 0.2, 0.16);
            p.grav = 9; p.bounce = 0.5; p.twinkle = 6 + rf() * 6; p.fadeIn = 0.02;
          }
        }
      }
      if (kind === 'chips') {
        if (t0 < CHIP_BURST && t >= CHIP_BURST) {
          const flash = add(GLOW_C, true, 0xfff1c8, 0, 1, 0, 0, 0, 0, 0.35, 3);
          flash.size1 = 0.6; flash.fadeIn = 0.01;
          e.shock = 0;
          for (let k = 0; k < 140; k++) {
            const c = { x: (rf() - 0.5) * 0.5, y: (1 + rf() * 31) / 16, z: (rf() - 0.5) * 0.25, age: 0, rest: false };
            const a = Math.atan2(c.z, c.x) + (rf() - 0.5) * 2.2, sp = (10 + rf() * 20) / 16;
            Object.assign(c, { vx: Math.cos(a) * sp, vy: (10 + rf() * 24) / 16, vz: Math.sin(a) * sp, rx: rf() * TAU, ry: rf() * TAU, rz: rf() * TAU,
              sx: (rf() - 0.5) * 20, sy: (rf() - 0.5) * 20, sz: (rf() - 0.5) * 20, life: 3.5 + rf() * 1.8, kind: Math.floor(rf() * 8) });
            e.chips.push(c);
          }
        }
        if (e.shock >= 0) e.shock += dt;
        for (let i = e.chips.length - 1; i >= 0; i--) {
          const c = e.chips[i];
          c.age += dt;
          if (c.age >= c.life) { e.chips.splice(i, 1); continue; }
          if (c.rest) continue;
          c.vy -= 2.5 * dt;
          c.x += c.vx * dt; c.y += c.vy * dt; c.z += c.vz * dt;
          c.rx += c.sx * dt; c.ry += c.sy * dt; c.rz += c.sz * dt;
          if (c.y <= 0.0125 && c.vy < 0) {
            c.y = 0.0125; c.vy *= -0.45; c.vx *= 0.7; c.vz *= 0.7;
            c.sx *= 0.6; c.sy *= 0.6; c.sz *= 0.6; c.rx *= 0.5; c.rz *= 0.5;
            if (Math.abs(c.vy) < 3 / 16) { c.rest = true; c.rx = 0; c.rz = 0; }
          }
        }
      }
      for (let i = e.ps.length - 1; i >= 0; i--) {
        const p = e.ps[i];
        p.age += dt;
        if (p.age >= p.life) { e.ps.splice(i, 1); continue; }
        if (p.drag > 0) { const d = Math.exp(-dt * p.drag); p.vx *= d; p.vy *= d; p.vz *= d; }
        p.vy -= p.grav * dt;
        p.x += p.vx * dt; p.y += p.vy * dt; p.z += p.vz * dt;
        p.rot += p.spin * dt;
        if (p.bounce >= 0 && p.y < 0.04) {
          p.y = 0.04; p.vy = Math.abs(p.vy) * p.bounce; p.vx *= 0.7; p.vz *= 0.7;
          if (p.vy < 0.3) p.vy = 0;
        }
      }
    }

    // ---------------------------------------------------------------- geometry
    const rgba = (rgb, a) => [(rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255, Math.max(0, Math.min(1, a))];

    function rays(polys, cy, f) {
      const r = rng(432);
      const fade = f > 0.8 ? (f - 0.8) / 0.2 : 0;
      const core = rgba(0xffffff, 1 - fade), tip = rgba(0xff00ff, 0);
      const count = Math.floor(((f + f * f) / 2) * 60), scale = 0.085;
      for (let i = 0; i < count; i++) {
        const m = rotation(r() * TAU, r() * TAU, r() * TAU, r() * TAU, r() * TAU, r() * TAU + f * (TAU / 4));
        const len = (r() * 20 + 5 + fade * 10) * scale, w = (r() * 2 + 1 + fade * 2) * scale, h = 0.8660254 * w;
        const p1 = apply(m, -h, len, -0.5 * w), p2 = apply(m, h, len, -0.5 * w), p3 = apply(m, 0, len, w);
        for (const [a, b] of [[p1, p2], [p2, p3], [p3, p1]]) {
          polys.push({ pts: [[0, cy, 0], [a[0], cy + a[1], a[2]], [b[0], cy + b[1], b[2]]], colors: [core, tip, tip] });
        }
      }
    }

    function bolt(polys, t) {
      const seed = e.bolt[t < 0.16 ? 0 : 1];
      const flicker = t < 0.06 ? 1 : t < 0.16 ? 0.55 : 1 - (t - 0.16) / 0.26;
      if (flicker <= 0) return;
      const r = rng(Math.floor(seed * 1000));
      const segs = 14, P = [];
      let x = 0, z = 0;
      for (let i = 0; i <= segs; i++) {
        P.push([x, 9 * (1 - i / segs), z]);
        x += (r() - 0.5) * 0.7; z += (r() - 0.5) * 0.7;
        const pull = i / segs;
        x *= 1 - pull * 0.6; z *= 1 - pull * 0.6;
      }
      P[segs] = [0, 0.4, 0];
      for (let i = 0; i < segs; i++) {
        ribbon(polys, P[i], P[i + 1], 0.16, rgba(0x9fd8ff, flicker * 0.7));
        ribbon(polys, P[i], P[i + 1], 0.06, rgba(0xffffff, flicker));
      }
      for (let b = 0; b < 2; b++) {
        let at = 4 + Math.floor(r() * 6), q = P[at];
        const dx = (r() - 0.5) * 2, dz = (r() - 0.5) * 2;
        for (let k = 0; k < 4; k++) {
          const n = [q[0] + dx * 0.35 + (r() - 0.5) * 0.3, q[1] - 0.45, q[2] + dz * 0.35 + (r() - 0.5) * 0.3];
          ribbon(polys, q, n, 0.05, rgba(0xbfe6ff, flicker * (1 - k * 0.22)));
          q = n;
        }
      }
    }

    function ribbon(polys, a, b, w, col) {
      for (let k = 0; k < 2; k++) {
        const dx = k === 0 ? w / 2 : 0, dz = k === 0 ? 0 : w / 2;
        polys.push({ pts: [[a[0] - dx, a[1], a[2] - dz], [a[0] + dx, a[1], a[2] + dz], [b[0] + dx, b[1], b[2] + dz], [b[0] - dx, b[1], b[2] - dz]], colors: [col, col, col, col] });
      }
    }

    function draw() {
      const t = e.age, sprites = [], polys = [], discs = [];
      if (kind === 'chips') {
        // the shockwave ring on the ground, then every chip as a disc: centre, its two face axes and its axis (all scaled)
        if (e.shock >= 0 && e.shock < 0.9) {
          const k = e.shock / 0.9, outer = (1 + k * 30) / 16, inner = outer * 0.85, col = rgba(0xdadae0, 0.6 * (1 - k) * (1 - k));
          for (let i = 0; i < 40; i++) {
            const a0 = (TAU * i) / 40, a1 = (TAU * (i + 1)) / 40;
            polys.push({ pts: [[inner * Math.cos(a0), 0.02, inner * Math.sin(a0)], [outer * Math.cos(a0), 0.02, outer * Math.sin(a0)], [outer * Math.cos(a1), 0.02, outer * Math.sin(a1)], [inner * Math.cos(a1), 0.02, inner * Math.sin(a1)]], colors: [col, col, col, col] });
          }
        }
        for (const c of e.chips) {
          const s = Math.min(1, (c.life - c.age) * 3);
          if (s <= 0.01) continue;
          const m = mul(mul(rx(c.rx), ry(c.ry)), rz(c.rz));
          discs.push({ c: [c.x, c.y, c.z], u: apply(m, CHIP_R * s, 0, 0), v: apply(m, 0, 0, CHIP_R * s), n: apply(m, 0, CHIP_H * s, 0), kind: c.kind });
        }
      }
      if (kind === 'dragon' && t < 5) rays(polys, 1 + Math.min(t, 5) * 0.12, t / 5);
      if (kind === 'thunder' && t < 0.42) bolt(polys, t);
      if (kind === 'soul' && t < 2.8) {
        const f = t / 2.8, a = Math.min(1, t * 4) * (1 - f * f), sx = Math.sin(t * 2.3) * 0.18, sy = 0.7 + f * 2.6;
        sprites.push({ x: sx, y: sy, z: 0, size: 0.75, rot: 0, cell: SOUL, glow: true, rgb: 0xddfbff, alpha: a });
        sprites.push({ x: sx, y: sy, z: 0, size: 1.8, rot: 0, cell: GLOW_C, glow: true, rgb: 0x4fe3ff, alpha: a * 0.6 });
      }
      for (const p of e.ps) {
        const f = p.age / p.life;
        let a = Math.min(1, p.age / p.fadeIn) * (1 - f * f);
        if (p.twinkle > 0) a *= 0.6 + 0.4 * Math.sin(p.age * p.twinkle);
        sprites.push({ x: p.x, y: p.y, z: p.z, size: p.size0 + (p.size1 - p.size0) * f, rot: p.rot, cell: p.cell, glow: p.glow, rgb: p.rgb, alpha: a });
      }
      if (tint) {
        for (const s of sprites) s.rgb = tint.rgb(s.rgb);
        for (const p of polys) p.colors = p.colors.map(tint.rgba);
      }
      return { sprites, polys, discs };
    }

    return { step, draw, get done() { return e.age >= e.life; }, get life() { return e.life; } };
  };

  function rotation(a, b, c, d, e, f) {
    let m = [1, 0, 0, 0, 1, 0, 0, 0, 1];
    for (const r of [rx(a), ry(b), rz(c), rx(d), ry(e), rz(f)]) m = mul(m, r);
    return m;
  }
  function rx(a) { const c = Math.cos(a), s = Math.sin(a); return [1, 0, 0, 0, c, -s, 0, s, c]; }
  function ry(a) { const c = Math.cos(a), s = Math.sin(a); return [c, 0, s, 0, 1, 0, -s, 0, c]; }
  function rz(a) { const c = Math.cos(a), s = Math.sin(a); return [c, -s, 0, s, c, 0, 0, 0, 1]; }
  function mul(a, b) {
    const r = new Array(9);
    for (let i = 0; i < 3; i++) for (let j = 0; j < 3; j++) r[i * 3 + j] = a[i * 3] * b[j] + a[i * 3 + 1] * b[3 + j] + a[i * 3 + 2] * b[6 + j];
    return r;
  }
  function apply(m, x, y, z) { return [m[0] * x + m[1] * y + m[2] * z, m[3] * x + m[4] * y + m[5] * z, m[6] * x + m[7] * y + m[8] * z]; }
})();
