// The auras: soft glowing sparks and ribbons of light around the player – the same effect as AuraFx.java in the mods
// (keep in sync): a pure function of time and a per-player seed. build() hands out the primitives in blocks
// relative to the feet (+y up); draw() renders them projected onto a 2D canvas, additively. Used by the wardrobe
// preview (dress.js) and for the shop icons (tools/angel/aura-icons.js).
(function (root) {
  'use strict';
  const TAU = Math.PI * 2;
  const frac = (v) => v - Math.floor(v);
  /** Stable pseudo-random 0..1 (the same integer hash as AuraFx.java). */
  function hash(k, salt) {
    let h = (Math.imul(k, 374761393) + Math.imul(salt, 668265263)) | 0;
    h = Math.imul(h ^ (h >>> 13), 1274126177);
    return ((h ^ (h >>> 16)) & 0xffffff) / 0xffffff;
  }
  const rgba = (r, g, b, a) => [r, g, b, Math.max(0, Math.min(1, a))];
  const mix = (c1, c2, t) => { t = Math.max(0, Math.min(1, t)); return c1.map((v, i) => v + (c2[i] - v) * t); };
  const { sin, cos } = Math;

  function ring(o, y, r, segs, w, c, phase, tilt) {
    for (let i = 0; i < segs; i++) {
      const a0 = (i * TAU) / segs + phase, a1 = ((i + 1) * TAU) / segs + phase;
      o.streak(cos(a0) * r, y + sin(a0) * tilt, sin(a0) * r, cos(a1) * r, y + sin(a1) * tilt, sin(a1) * r, w, c, c);
    }
  }

  function fallen(o, t, sd) {
    o.glow(0, 0.05, 0, 0.95, rgba(120, 130, 160, 0.22));
    o.glow(0, 1.0, 0, 1.0, rgba(150, 158, 185, 0.08));
    for (let w = 0; w < 3; w++) {
      let px = 0, py = 0, pz = 0;
      for (let k = 0; k <= 16; k++) {
        const u = k / 16, a = t * 0.7 + (w * TAU) / 3 + u * 3.6, r = 0.5 + 0.1 * sin(u * 6 + t + w);
        const x = cos(a) * r, y = 2.15 - u * 2.1, z = sin(a) * r;
        if (k > 0) o.streak(px, py, pz, x, y, z, 0.07, rgba(225, 230, 245, 0.55 * (1 - u + 0.1)), rgba(200, 206, 225, 0.5 * (1 - u)));
        px = x; py = y; pz = z;
      }
    }
    for (let i = 0; i < 18; i++) {
      const q = frac(t * 0.16 + hash(i, sd + 1)), a = hash(i, 2) * TAU + q * 1.6, r = 0.35 + 0.45 * hash(i, 3);
      const x = cos(a) * r + sin(t * 2 + i) * 0.06, y = 2.3 - q * 2.35, z = sin(a) * r, f = sin(Math.PI * q), sway = sin(t * 2.4 + i) * 0.5;
      o.streak(x - sway * 0.05, y + 0.06, z, x + sway * 0.05, y - 0.06, z, 0.045, rgba(235, 238, 250, 0.8 * f), rgba(160, 166, 186, 0.6 * f));
      o.glow(x, y, z, 0.07, rgba(210, 216, 235, 0.3 * f));
    }
    for (let i = 0; i < 14; i++) {
      const a = (i * TAU) / 14 + t * 0.2, p = 0.5 + 0.5 * sin(t * 1.4 + i * 1.3);
      o.glow(cos(a) * 0.55, 0.06, sin(a) * 0.55, 0.2, rgba(160, 170, 200, 0.18 * p));
    }
    for (let i = 0; i < 6; i++) {
      const f = frac(t * 0.9 + hash(i, 7)), a = hash(i, 8) * TAU;
      if (f < 0.25) o.glow(cos(a) * 0.5, 0.3 + hash(i, 9) * 1.7, sin(a) * 0.5, 0.05, rgba(255, 255, 255, (0.25 - f) * 4));
    }
  }

  function phoenix(o, t, sd) {
    o.glow(0, 0.05, 0, 1.0, rgba(255, 90, 20, 0.3));
    o.glow(0, 1.0, 0, 1.15, rgba(255, 120, 40, 0.12));
    for (let i = 0; i < 12; i++) {
      const a = (i * TAU) / 12 + t * 0.25 + hash(i, sd) * 0.4, r = 0.42 + 0.06 * sin(i * 2.1);
      const h = (0.7 + 0.55 * (0.5 + 0.5 * sin(t * 3.1 + i * 1.7))) * (i % 2 === 0 ? 1.5 : 1.1);
      let px = cos(a) * r, py = 0.02, pz = sin(a) * r;
      for (let k = 1; k <= 8; k++) {
        const u = k / 8, sway = sin(t * 6.5 + k * 0.8 + i) * 0.07 * u, rr = r * (1 - 0.35 * u);
        const x = cos(a + sway) * rr, y = 0.02 + u * h, z = sin(a + sway) * rr;
        const c1 = mix(rgba(255, 244, 170, 0.95), rgba(255, 106, 26, 0.8), (u - 0.125) * 1.4);
        const c2 = mix(rgba(255, 106, 26, 0.8), rgba(200, 30, 20, 0), u * 1.1);
        o.streak(px, py, pz, x, y, z, 0.14 * (1 - u * 0.75), c1, c2);
        px = x; py = y; pz = z;
      }
    }
    for (let i = 0; i < 28; i++) {
      const q = frac(t * 0.55 + hash(i, sd + 3)), a = hash(i, 4) * TAU + q * 1.2, r = 0.25 + 0.45 * hash(i, 5);
      o.glow(cos(a) * r + sin(q * 9 + i) * 0.05, q * 2.6, sin(a) * r, 0.05 * (1 - q) + 0.015, mix(rgba(255, 240, 160, 1), rgba(255, 90, 20, 0.7), q));
    }
    const rq = frac(t * 0.45);
    ring(o, rq * 2.1, 0.5, 18, 0.05, rgba(255, 150, 50, 0.6 * (1 - rq)), t, 0);
  }

  function matrix(o, t, sd) {
    o.glow(0, 0.05, 0, 0.9, rgba(30, 220, 100, 0.2));
    const streams = 16;
    for (let i = 0; i < streams; i++) {
      const a = (i * TAU) / streams + hash(i, sd) * 0.3, r = 0.55 + 0.12 * hash(i, 11);
      const sp = 0.35 + 0.4 * hash(i, 12), head = 2.5 - frac(t * sp + hash(i, 13)) * 3.0, x = cos(a) * r, z = sin(a) * r;
      for (let k = 0; k < 8; k++) {
        const y = head + k * 0.13;
        if (y < 0.02 || y > 2.4) continue;
        const on = hash(i * 31 + k, Math.floor(t * 9 + i)) > 0.25;
        if (!on && k > 0) continue;
        if (k === 0) o.glow(x, y, z, 0.06, rgba(216, 255, 228, 1));
        else o.glow(x, y, z, 0.042, rgba(61, 255, 138, 0.85 * (1 - k / 8)));
      }
      if (head > -0.9) o.streak(x, Math.max(0.02, head), z, x, Math.max(0.02, Math.min(2.4, head + 1.05)), z, 0.03, rgba(61, 255, 138, 0.35), rgba(11, 122, 50, 0));
    }
    const sy = (sin(t * 1.15) * 0.5 + 0.5) * 1.95 + 0.05;
    ring(o, sy, 0.62, 24, 0.04, rgba(61, 255, 138, 0.7), 0, 0);
    ring(o, sy, 0.66, 24, 0.12, rgba(25, 196, 88, 0.15), 0, 0);
  }

  function voidAura(o, t, sd) {
    o.glow(0, 0.9, 0, 1.2, rgba(70, 20, 140, 0.16));
    o.glow(0, 0.05, 0, 0.8, rgba(140, 60, 255, 0.25));
    for (let w = 0; w < 2; w++) {
      let px = 0, py = 0, pz = 0;
      for (let k = 0; k <= 24; k++) {
        const u = k / 24, a = -t * 2.3 + u * 9.5 + w * Math.PI, r = 0.32 + 0.3 * sin(u * Math.PI);
        const x = cos(a) * r, y = u * 2.1, z = sin(a) * r;
        if (k > 0) o.streak(px, py, pz, x, y, z, 0.09, mix(rgba(255, 77, 216, 0.7), rgba(106, 53, 208, 0.8), u), mix(rgba(165, 116, 255, 0.7), rgba(60, 20, 140, 0.2), u));
        px = x; py = y; pz = z;
      }
    }
    for (let i = 0; i < 24; i++) {
      const q = frac(t * 0.5 + hash(i, sd + 5)), r = 1.15 * (1 - q) + 0.12, a = hash(i, 6) * TAU + q * 4.5;
      const y = 0.15 + hash(i, 7) * 1.8 + sin(q * 5 + i) * 0.1;
      o.glow(cos(a) * r, y, sin(a) * r, 0.045, rgba(205, 184, 255, sin(Math.PI * q)));
    }
    for (let i = 0; i < 8; i++) {
      const f = frac(t * 0.7 + hash(i, 9)), a = hash(i, 10) * TAU, r = 0.6 + hash(i, 12) * 0.5;
      if (f < 0.3) o.glow(cos(a) * r, 0.2 + hash(i, 11) * 1.9, sin(a) * r, 0.04, rgba(255, 255, 255, (0.3 - f) * 3));
    }
  }

  function gambler(o, t, sd) {
    o.glow(0, 0.05, 0, 0.95, rgba(22, 150, 70, 0.25));
    for (let i = 0; i < 7; i++) {
      const a = (i * TAU) / 7 + t * 0.9, y = 1.0 + sin(a * 2 + t) * 0.18, x = cos(a) * 0.72, z = sin(a) * 0.72, spin = Math.abs(cos(t * 3 + i));
      o.glow(x, y, z, 0.12, rgba(255, 201, 77, 0.35));
      o.streak(x, y - 0.06, z, x, y + 0.06, z, 0.03 + 0.09 * spin, rgba(255, 228, 120, 0.95), rgba(214, 150, 30, 0.95));
    }
    for (let i = 0; i < 12; i++) {
      const q = frac(t * 0.35 + hash(i, sd + 2)), a = hash(i, 3) * TAU, r = 0.3 + 0.4 * hash(i, 4);
      const x = cos(a) * r, y = 2.4 - q * 2.4, z = sin(a) * r, spin = Math.abs(cos(t * 5 + i)), f = sin(Math.PI * q);
      o.streak(x, y - 0.045, z, x, y + 0.045, z, 0.02 + 0.07 * spin, rgba(255, 220, 110, 0.9 * f), rgba(200, 140, 30, 0.9 * f));
    }
    for (let i = 0; i < 20; i++) {
      const a = (i * TAU) / 20 + t * 0.15;
      o.glow(cos(a) * 0.6, 0.05, sin(a) * 0.6, 0.13, rgba(30, 170, 80, 0.2 + 0.15 * sin(t * 2 + i)));
    }
    for (let i = 0; i < 10; i++) {
      const q = frac(t * 0.5 + hash(i, 15)), a = hash(i, 16) * TAU, f = sin(Math.PI * q);
      o.glow(cos(a) * 0.5, q * 2.2, sin(a) * 0.5, 0.035, i % 2 === 0 ? rgba(240, 50, 60, f) : rgba(255, 255, 255, f));
    }
  }

  function chosen(o, t, sd) {
    o.glow(0, 1.0, 0, 1.15, rgba(255, 214, 92, 0.13));
    o.glow(0, 0.05, 0, 0.9, rgba(255, 230, 150, 0.28));
    for (let i = 0; i < 6; i++) {
      const a = (i * TAU) / 6 + 0.5 + t * 0.08, p = 0.5 + 0.5 * sin(t * 1.6 + i * 2.1), x = cos(a) * 0.62, z = sin(a) * 0.62;
      o.streak(x, 0, z, x, 2.7, z, 0.1, rgba(255, 236, 170, 0.55 * p), rgba(255, 214, 92, 0));
      o.streak(x, 0, z, x, 1.6, z, 0.03, rgba(255, 255, 255, 0.7 * p), rgba(255, 240, 200, 0));
    }
    ring(o, 2.12, 0.27, 20, 0.045, rgba(255, 228, 140, 0.95), t * 0.6, 0.03);
    ring(o, 2.12, 0.27, 20, 0.13, rgba(255, 214, 92, 0.25), t * 0.6, 0.03);
    for (let i = 0; i < 26; i++) {
      const q = frac(t * 0.22 + hash(i, sd + 7)), a = hash(i, 8) * TAU + q * 0.8, r = 0.2 + 0.55 * hash(i, 9), f = sin(Math.PI * q);
      o.glow(cos(a) * r, q * 2.5, sin(a) * r, 0.04 + 0.03 * f, i % 3 === 0 ? rgba(255, 255, 255, f) : rgba(255, 214, 92, 0.9 * f));
    }
  }

  /** A six-armed snowflake of light in the vertical plane turned by a around y. */
  function flake(o, x, y, z, r, spin, a, c) {
    for (let k = 0; k < 3; k++) {
      const b = spin + (k * Math.PI) / 3, dx = cos(b) * r, dy = sin(b) * r;
      o.streak(x - dx * cos(a), y - dy, z - dx * sin(a), x + dx * cos(a), y + dy, z + dx * sin(a), r * 0.35, c, c);
    }
  }

  function ice(o, t, sd) {
    o.glow(0, 0.05, 0, 1.0, rgba(120, 200, 255, 0.24));
    o.glow(0, 1.0, 0, 1.15, rgba(90, 160, 240, 0.1));
    for (let i = 0; i < 16; i++) {
      const q = frac(t * 0.12 + hash(i, sd + 21)), a = hash(i, 22) * TAU + t * 0.3, r = 0.42 + 0.18 * hash(i, 23);
      const y = 0.1 + q * 2.0, f = sin(Math.PI * q);
      const c = i % 3 === 0 ? rgba(214, 242, 255, 0.16 * f) : i % 3 === 1 ? rgba(110, 190, 255, 0.14 * f) : rgba(60, 120, 220, 0.12 * f);
      o.glow(cos(a) * r, y, sin(a) * r, 0.28, c);
    }
    for (let i = 0; i < 18; i++) {
      const q = frac(t * 0.2 + hash(i, sd + 24)), a = hash(i, 25) * TAU + q * 1.4, r = 0.3 + 0.5 * hash(i, 26);
      const x = cos(a) * r + sin(t * 1.7 + i) * 0.08, y = 2.4 - q * 2.4, z = sin(a) * r, f = sin(Math.PI * q);
      flake(o, x, y, z, 0.07, t * 1.3 + i, a, rgba(235, 248, 255, 0.85 * f));
      o.glow(x, y, z, 0.08, rgba(160, 220, 255, 0.25 * f));
    }
    for (let i = 0; i < 10; i++) {
      const q = frac(t * 0.1 + hash(i, sd + 27)), a = (i * TAU) / 10 + t * 0.6, r = 0.85 + 0.08 * sin(t + i);
      const y = 2.2 - q * 2.1, f = sin(Math.PI * q);
      o.glow(cos(a) * r, y, sin(a) * r, 0.05, rgba(225, 245, 255, 0.95 * f));
    }
    for (let i = 0; i < 8; i++) {
      const f = frac(t * 0.8 + hash(i, 28)), a = hash(i, 29) * TAU, r = 0.35 + hash(i, 30) * 0.45;
      if (f < 0.25) {
        const x = cos(a) * r, y = 0.2 + hash(i, 31) * 1.9, z = sin(a) * r, k = (0.25 - f) * 4;
        o.streak(x - 0.08, y, z, x + 0.08, y, z, 0.02, rgba(255, 255, 255, k), rgba(255, 255, 255, k));
        o.streak(x, y - 0.08, z, x, y + 0.08, z, 0.02, rgba(255, 255, 255, k), rgba(255, 255, 255, k));
      }
    }
  }

  function knight(o, t, sd) {
    o.glow(0, 0.05, 0, 1.0, rgba(232, 184, 74, 0.24));
    o.glow(0, 1.0, 0, 1.1, rgba(168, 116, 42, 0.1));
    const rot = t * 0.35, pulse = 0.55 + 0.2 * sin(t * 2.2);
    ring(o, 0.04, 0.88, 32, 0.07, rgba(232, 184, 74, 0.8 * pulse), rot, 0);
    ring(o, 0.04, 0.66, 28, 0.035, rgba(168, 116, 42, 0.8 * pulse), rot, 0);
    for (let i = 0; i < 16; i++) {
      const a = (i * TAU) / 16 + rot;
      o.streak(cos(a) * 0.7, 0.04, sin(a) * 0.7, cos(a) * 0.82, 0.04, sin(a) * 0.82, 0.03, rgba(255, 233, 168, 0.8 * pulse), rgba(255, 233, 168, 0.8 * pulse));
    }
    for (let i = 0; i < 4; i++) {
      const a = (i * TAU) / 4 + rot, ca = cos(a), sa = sin(a);
      o.streak(ca * 0.2, 0.045, sa * 0.2, ca * 0.58, 0.045, sa * 0.58, 0.045, rgba(223, 230, 240, 0.85 * pulse), rgba(223, 230, 240, 0.5 * pulse));
      o.streak(ca * 0.27 - sa * 0.09, 0.045, sa * 0.27 + ca * 0.09, ca * 0.27 + sa * 0.09, 0.045, sa * 0.27 - ca * 0.09, 0.04,
        rgba(232, 184, 74, 0.9 * pulse), rgba(232, 184, 74, 0.9 * pulse));
    }
    o.glow(0, 0.05, 0, 0.12, rgba(255, 216, 106, 0.9 * pulse));
    for (let i = 0; i < 9; i++) {
      const q = frac(t * 0.28 + hash(i, sd + 41)), a = hash(i, 42) * TAU + t * 0.2, r = 0.55 + 0.35 * hash(i, 43);
      const x = cos(a) * r, y = q * 2.5, z = sin(a) * r, f = sin(Math.PI * q);
      const gx = 0.06 * cos(a + 1.57), gz = 0.06 * sin(a + 1.57);
      o.streak(x, y - 0.12, z, x, y + 0.14, z, 0.035, rgba(223, 230, 240, 0.9 * f), rgba(255, 255, 255, 0.9 * f));
      o.streak(x - gx, y - 0.12, z - gz, x + gx, y - 0.12, z + gz, 0.03, rgba(232, 184, 74, f), rgba(232, 184, 74, f));
      o.streak(x, y - 0.12, z, x, y - 0.2, z, 0.03, rgba(120, 70, 30, f), rgba(120, 70, 30, f));
    }
    for (let i = 0; i < 22; i++) {
      const q = frac(t * 0.3 + hash(i, sd + 44)), a = hash(i, 45) * TAU + q * 4, r = 0.3 + 0.4 * hash(i, 46), f = sin(Math.PI * q);
      const c = i % 4 === 0 ? rgba(255, 244, 204, f) : i % 4 === 1 ? rgba(255, 216, 106, 0.9 * f) : i % 4 === 2 ? rgba(217, 162, 58, 0.85 * f) : rgba(138, 90, 28, 0.8 * f);
      o.glow(cos(a) * r, q * 2.4, sin(a) * r, 0.045, c);
    }
  }

  const MODES = { fallen, phoenix, matrix, void: voidAura, gambler, chosen, ice, knight };

  /** One frame: calls out.glow(x, y, z, r, rgba) and out.streak(ax, ay, az, bx, by, bz, w, rgba1, rgba2). */
  function build(mode, t, seed, out) {
    const sd = (seed | 0) & 1023;
    // colour versions: "mode|lo|hi" plays the same aura recoloured from dark (lo) to bright (hi), like AuraFx.java
    const [base, lo, hi] = String(mode).split('|');
    const fn = MODES[base];
    if (fn) fn(lo && hi ? tintOut(out, lo, hi) : out, t + sd * 0.37, sd);
  }

  function tintOut(o, lo, hi) {
    const L = [0, 2, 4].map((i) => parseInt(lo.slice(i, i + 2), 16)), H = [0, 2, 4].map((i) => parseInt(hi.slice(i, i + 2), 16));
    const c = (v) => {
      const l = Math.min(1, (0.3 * v[0] + 0.59 * v[1] + 0.11 * v[2]) / 255);
      return [L[0] + (H[0] - L[0]) * l, L[1] + (H[1] - L[1]) * l, L[2] + (H[2] - L[2]) * l, v[3]];
    };
    return {
      glow: (x, y, z, r, v) => o.glow(x, y, z, r, c(v)),
      streak: (ax, ay, az, bx, by, bz, w, c1, c2) => o.streak(ax, ay, az, bx, by, bz, w, c(c1), c(c2)),
    };
  }

  /**
   * Draws a frame onto a 2D context with additive light. project(x, y, z) → [sx, sy, depth] in canvas pixels;
   * {@code unit} is how many canvas pixels one block is (for sizes); {@code dim(depth)} optionally weakens what lies
   * behind the player.
   */
  function draw(g, mode, t, seed, project, unit, dim) {
    const css = (c, k = 1) => `rgba(${c[0] | 0},${c[1] | 0},${c[2] | 0},${Math.min(1, c[3] * k)})`;
    const lift = 1.6; // like the mod: additive light reads weak, lift its strength
    g.save();
    g.globalCompositeOperation = 'lighter';
    g.lineCap = 'round';
    build(mode, t, seed, {
      glow(x, y, z, r, c) {
        if (c[3] < 0.012) return;
        const [sx, sy, d] = project(x, y, z), k = (dim ? dim(d) : 1) * lift, R = Math.max(1, r * unit);
        const grd = g.createRadialGradient(sx, sy, 0, sx, sy, R);
        grd.addColorStop(0, css(c, k));
        grd.addColorStop(0.35, css(c, k * 0.45));
        grd.addColorStop(1, css(c, 0));
        g.fillStyle = grd;
        g.beginPath(); g.arc(sx, sy, R, 0, TAU); g.fill();
      },
      streak(ax, ay, az, bx, by, bz, w, c1, c2) {
        if (c1[3] < 0.012 && c2[3] < 0.012) return;
        const [x1, y1, d1] = project(ax, ay, az), [x2, y2] = project(bx, by, bz), k = (dim ? dim(d1) : 1) * lift;
        const grd = g.createLinearGradient(x1, y1, x2, y2);
        grd.addColorStop(0, css(c1, k)); grd.addColorStop(1, css(c2, k));
        g.strokeStyle = grd;
        // a wide faint glow and a bright core: soft edges like the mod's ribbon
        g.globalAlpha = 0.35; g.lineWidth = Math.max(1, w * unit * 1.3);
        g.beginPath(); g.moveTo(x1, y1); g.lineTo(x2, y2); g.stroke();
        g.globalAlpha = 1; g.lineWidth = Math.max(0.6, w * unit * 0.45);
        g.beginPath(); g.moveTo(x1, y1); g.lineTo(x2, y2); g.stroke();
      },
    });
    g.restore();
  }

  const api = { build, draw, hash, MODES: Object.keys(MODES) };
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  else root.AuraFx = api;
})(typeof window !== 'undefined' ? window : globalThis);
