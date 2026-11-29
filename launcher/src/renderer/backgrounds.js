/* Slime Client – 2.26: the launcher's animated background, picked in Settings → Background.
   Every look is drawn live on the #bg canvas behind the launcher and follows the accent colour (Settings → Colors),
   so it also matches the seasonal looks. 'image' shows a picture of your own (kept only on this PC). */
(() => {
  const TAU = Math.PI * 2;
  const rnd = (a, b) => a + Math.random() * (b - a);
  const accent = () => (document.documentElement.style.getPropertyValue('--accent-rgb') || '124, 255, 107').trim();
  const alt = () => (document.documentElement.style.getPropertyValue('--accent-alt-rgb') || accent()).trim();
  const IMG_KEY = 'slime-bg-image';

  /**
   * The looks. Each: name, sub (one line for Settings), make(W, H) → its particles, draw(g, s, W, H, dt, t, mx, my).
   * W/H are CSS pixels; the canvas is already scaled for the screen.
   */
  const LOOKS = {
    slime: {
      name: 'Slime', sub: 'Floating slime cubes (default)',
      make: () => Array.from({ length: 38 }, () => ({ x: Math.random(), y: Math.random(), s: 3 + Math.random() * 9, v: 0.00008 + Math.random() * 0.00025, r: Math.random() * 6, vr: (Math.random() - 0.5) * 0.004, a: 0.05 + Math.random() * 0.16, d: 0.3 + Math.random() })),
      draw(g, s, W, H, dt, t, mx, my) {
        const c = accent(), k = dt * 60;
        for (const p of s) {
          p.y -= p.v * k; p.r += p.vr * k;
          if (p.y < -0.05) { p.y = 1.05; p.x = Math.random(); }
          g.save(); g.translate((p.x + mx * 0.02 * p.d) * W, (p.y + my * 0.02 * p.d) * H); g.rotate(p.r);
          g.fillStyle = `rgba(${c},${p.a})`; g.shadowColor = `rgba(${c},0.6)`; g.shadowBlur = p.s * 1.5;
          g.beginPath(); g.roundRect(-p.s / 2, -p.s / 2, p.s, p.s, p.s * 0.28); g.fill(); g.restore();
        }
      },
    },
    stars: {
      name: 'Starry Night', sub: 'Twinkling stars and shooting stars',
      make: () => ({ stars: Array.from({ length: 220 }, () => ({ x: Math.random(), y: Math.random(), r: rnd(0.3, 1.6), ph: rnd(0, TAU), sp: rnd(0.6, 2.4), d: rnd(0.2, 1) })), shoot: [], next: 0 }),
      draw(g, s, W, H, dt, t, mx, my) {
        const c = accent();
        for (const p of s.stars) {
          const a = 0.25 + 0.6 * (0.5 + 0.5 * Math.sin(t * p.sp + p.ph));
          g.fillStyle = p.r > 1.2 ? `rgba(${c},${a})` : `rgba(255,255,255,${a * 0.8})`;
          g.beginPath(); g.arc((p.x + mx * 0.015 * p.d) * W, (p.y + my * 0.015 * p.d) * H, p.r, 0, TAU); g.fill();
        }
        if (t > s.next) { s.next = t + rnd(2.5, 6); s.shoot.push({ x: rnd(0.1, 0.9) * W, y: rnd(0, 0.4) * H, vx: rnd(500, 800) * (Math.random() < 0.5 ? -1 : 1), vy: rnd(200, 350), life: 0.9 }); }
        for (const m of s.shoot) {
          m.x += m.vx * dt; m.y += m.vy * dt; m.life -= dt;
          const grad = g.createLinearGradient(m.x, m.y, m.x - m.vx * 0.12, m.y - m.vy * 0.12);
          grad.addColorStop(0, `rgba(255,255,255,${Math.max(0, m.life)})`); grad.addColorStop(1, 'rgba(255,255,255,0)');
          g.strokeStyle = grad; g.lineWidth = 2; g.beginPath(); g.moveTo(m.x, m.y); g.lineTo(m.x - m.vx * 0.12, m.y - m.vy * 0.12); g.stroke();
        }
        s.shoot = s.shoot.filter((m) => m.life > 0);
      },
    },
    aurora: {
      name: 'Aurora', sub: 'Northern lights waving across the sky',
      make: () => Array.from({ length: 4 }, (_, i) => ({ y: 0.18 + i * 0.1, amp: rnd(30, 70), f: rnd(1.2, 2.4), sp: rnd(0.15, 0.35), ph: rnd(0, TAU), alt: i % 2 })),
      draw(g, s, W, H, dt, t) {
        g.globalCompositeOperation = 'lighter';
        for (const b of s) {
          const c = b.alt ? alt() : accent();
          for (let x = 0; x <= W; x += 6) {
            const y = b.y * H + Math.sin((x / W) * TAU * b.f + t * b.sp + b.ph) * b.amp + Math.sin((x / W) * TAU * 3.1 + t * 0.5) * 12;
            const h = 120 + 60 * Math.sin(x * 0.01 + t * 0.7 + b.ph);
            const grad = g.createLinearGradient(0, y, 0, y + h);
            grad.addColorStop(0, `rgba(${c},0)`); grad.addColorStop(0.35, `rgba(${c},0.07)`); grad.addColorStop(1, `rgba(${c},0)`);
            g.fillStyle = grad; g.fillRect(x, y, 6, h);
          }
        }
        g.globalCompositeOperation = 'source-over';
      },
    },
    bubbles: {
      name: 'Bubbles', sub: 'Slime bubbles rising and popping',
      make: () => Array.from({ length: 34 }, () => ({ x: Math.random(), y: Math.random(), r: rnd(4, 22), v: rnd(12, 40), sw: rnd(0.5, 1.6), ph: rnd(0, TAU) })),
      draw(g, s, W, H, dt, t) {
        const c = accent();
        for (const b of s) {
          b.y -= (b.v * dt) / H;
          if (b.y < -0.05) { b.y = 1.05; b.x = Math.random(); b.r = rnd(4, 22); }
          const x = b.x * W + Math.sin(t * b.sw + b.ph) * 14, y = b.y * H;
          g.strokeStyle = `rgba(${c},0.32)`; g.lineWidth = 1.4;
          g.fillStyle = `rgba(${c},0.05)`;
          g.beginPath(); g.arc(x, y, b.r, 0, TAU); g.fill(); g.stroke();
          g.fillStyle = 'rgba(255,255,255,0.25)';
          g.beginPath(); g.arc(x - b.r * 0.35, y - b.r * 0.35, b.r * 0.18, 0, TAU); g.fill();
        }
      },
    },
    fireflies: {
      name: 'Fireflies', sub: 'Glowing lights drifting in the dark',
      make: () => Array.from({ length: 46 }, () => ({ x: Math.random(), y: Math.random(), a: rnd(0, TAU), v: rnd(8, 22), ph: rnd(0, TAU), sp: rnd(0.8, 2) })),
      draw(g, s, W, H, dt, t) {
        const c = accent();
        g.globalCompositeOperation = 'lighter';
        for (const f of s) {
          f.a += rnd(-1.5, 1.5) * dt;
          f.x = (f.x + (Math.cos(f.a) * f.v * dt) / W + 1) % 1; f.y = (f.y + (Math.sin(f.a) * f.v * dt) / H + 1) % 1;
          const glow = Math.max(0, Math.sin(t * f.sp + f.ph));
          const x = f.x * W, y = f.y * H, r = 14 * glow + 2;
          const grad = g.createRadialGradient(x, y, 0, x, y, r);
          grad.addColorStop(0, `rgba(${c},${0.7 * glow + 0.1})`); grad.addColorStop(1, `rgba(${c},0)`);
          g.fillStyle = grad; g.beginPath(); g.arc(x, y, r, 0, TAU); g.fill();
        }
        g.globalCompositeOperation = 'source-over';
      },
    },
    rain: {
      name: 'Rain', sub: 'A calm rainy night',
      make: () => Array.from({ length: 160 }, () => ({ x: Math.random(), y: Math.random(), l: rnd(10, 26), v: rnd(500, 900), a: rnd(0.08, 0.3) })),
      draw(g, s, W, H, dt) {
        const c = accent();
        g.lineWidth = 1.2;
        for (const d of s) {
          d.y += (d.v * dt) / H; d.x += (d.v * 0.18 * dt) / W;
          if (d.y > 1.05) { d.y = -0.05; d.x = rnd(-0.2, 1); }
          const x = d.x * W, y = d.y * H;
          g.strokeStyle = `rgba(${c},${d.a})`;
          g.beginPath(); g.moveTo(x, y); g.lineTo(x - d.l * 0.18, y - d.l); g.stroke();
        }
      },
    },
    matrix: {
      name: 'Code Rain', sub: 'Falling glowing symbols',
      make: (W) => Array.from({ length: Math.ceil(W / 18) }, () => ({ y: rnd(-40, 0), v: rnd(6, 16), len: Math.floor(rnd(8, 24)) })),
      draw(g, s, W, H, dt) {
        const c = accent(), size = 16;
        g.font = `600 ${size - 2}px Consolas, monospace`; g.textAlign = 'center';
        s.forEach((col, i) => {
          col.y += col.v * dt;
          if ((col.y - col.len) * size > H) { col.y = rnd(-20, 0); col.v = rnd(6, 16); }
          for (let k = 0; k < col.len; k++) {
            const y = Math.floor(col.y - k) * size;
            if (y < -size || y > H + size) continue;
            const ch = String.fromCharCode(0x30a0 + ((i * 31 + Math.floor(col.y - k) * 17) % 90));
            g.fillStyle = k === 0 ? 'rgba(255,255,255,0.75)' : `rgba(${c},${0.42 * (1 - k / col.len)})`;
            g.fillText(ch, i * 18 + 9, y);
          }
        });
      },
    },
    synthwave: {
      name: 'Synthwave', sub: 'A neon grid racing to a retro sun',
      make: () => ({ off: 0 }),
      draw(g, s, W, H, dt, t) {
        const c = accent(), c2 = alt(), hz = H * 0.58;
        s.off = (s.off + dt * 0.6) % 1;
        // the sun with its stripes
        const sx = W / 2, sr = Math.min(W, H) * 0.17, sy = hz - sr * 0.35;
        const sg = g.createLinearGradient(0, sy - sr, 0, sy + sr);
        sg.addColorStop(0, `rgba(${c2},0.5)`); sg.addColorStop(1, `rgba(${c},0.35)`);
        g.save(); g.beginPath(); g.arc(sx, sy, sr, 0, TAU); g.clip(); g.fillStyle = sg; g.fillRect(sx - sr, sy - sr, sr * 2, sr * 2);
        for (let i = 0; i < 6; i++) { const y = sy + sr * (0.1 + i * 0.16); g.clearRect(sx - sr, y, sr * 2, 2 + i * 1.4); }
        g.restore();
        // the grid
        g.strokeStyle = `rgba(${c},0.32)`; g.lineWidth = 1.2;
        for (let i = -16; i <= 16; i++) { g.beginPath(); g.moveTo(W / 2 + i * 8, hz); g.lineTo(W / 2 + i * W * 0.14, H); g.stroke(); }
        for (let i = 0; i < 14; i++) {
          const z = (i + s.off) / 14, y = hz + (H - hz) * z * z;
          g.globalAlpha = z; g.beginPath(); g.moveTo(0, y); g.lineTo(W, y); g.stroke();
        }
        g.globalAlpha = 1;
        const hg = g.createLinearGradient(0, hz - 30, 0, hz + 10);
        hg.addColorStop(0, `rgba(${c},0)`); hg.addColorStop(1, `rgba(${c},0.25)`);
        g.fillStyle = hg; g.fillRect(0, hz - 30, W, 40);
      },
    },
    waves: {
      name: 'Ocean', sub: 'Slow layered waves',
      make: () => Array.from({ length: 5 }, (_, i) => ({ y: 0.6 + i * 0.07, amp: 18 + i * 6, f: 1 + i * 0.35, sp: 0.4 + i * 0.12, ph: rnd(0, TAU) })),
      draw(g, s, W, H, dt, t) {
        const c = accent();
        s.forEach((w, i) => {
          g.fillStyle = `rgba(${c},${0.04 + i * 0.025})`;
          g.beginPath(); g.moveTo(0, H);
          for (let x = 0; x <= W; x += 8) g.lineTo(x, w.y * H + Math.sin((x / W) * TAU * w.f + t * w.sp + w.ph) * w.amp);
          g.lineTo(W, H); g.closePath(); g.fill();
        });
      },
    },
    hexagons: {
      name: 'Hex Grid', sub: 'A honeycomb that pulses with light',
      make: () => ({}),
      draw(g, s, W, H, dt, t, mx, my) {
        const c = accent(), r = 26, w = Math.sqrt(3) * r;
        g.lineWidth = 1;
        for (let row = -1; row * r * 1.5 < H + r; row++) {
          for (let col = -1; col * w < W + w; col++) {
            const x = col * w + (row % 2 ? w / 2 : 0), y = row * r * 1.5;
            const d = Math.hypot(x / W - 0.5 - mx * 0.6, y / H - 0.5 - my * 0.6);
            const pulse = 0.5 + 0.5 * Math.sin(t * 1.4 - d * 9);
            g.strokeStyle = `rgba(${c},${0.04 + pulse * 0.12})`;
            g.beginPath();
            for (let k = 0; k < 6; k++) { const a = TAU / 6 * k + Math.PI / 6; g[k ? 'lineTo' : 'moveTo'](x + Math.cos(a) * r * 0.92, y + Math.sin(a) * r * 0.92); }
            g.closePath(); g.stroke();
          }
        }
      },
    },
    network: {
      name: 'Constellation', sub: 'Connected dots that follow your mouse',
      make: () => Array.from({ length: 70 }, () => ({ x: Math.random(), y: Math.random(), vx: rnd(-0.02, 0.02), vy: rnd(-0.02, 0.02) })),
      draw(g, s, W, H, dt, t, mx, my) {
        const c = accent(), px = (mx + 0.5) * W, py = (my + 0.5) * H;
        for (const p of s) { p.x = (p.x + p.vx * dt + 1) % 1; p.y = (p.y + p.vy * dt + 1) % 1; }
        g.lineWidth = 1;
        for (let i = 0; i < s.length; i++) {
          const a = s[i], ax = a.x * W, ay = a.y * H;
          for (let j = i + 1; j < s.length; j++) {
            const b = s[j], d = Math.hypot(ax - b.x * W, ay - b.y * H);
            if (d < 140) { g.strokeStyle = `rgba(${c},${0.18 * (1 - d / 140)})`; g.beginPath(); g.moveTo(ax, ay); g.lineTo(b.x * W, b.y * H); g.stroke(); }
          }
          const dm = Math.hypot(ax - px, ay - py);
          if (dm < 180) { g.strokeStyle = `rgba(${c},${0.3 * (1 - dm / 180)})`; g.beginPath(); g.moveTo(ax, ay); g.lineTo(px, py); g.stroke(); }
          g.fillStyle = `rgba(${c},0.55)`; g.beginPath(); g.arc(ax, ay, 1.8, 0, TAU); g.fill();
        }
      },
    },
    sakura: {
      name: 'Cherry Blossom', sub: 'Pink petals drifting down',
      make: () => Array.from({ length: 40 }, () => ({ x: Math.random(), y: Math.random(), r: rnd(3, 7), v: rnd(20, 50), sw: rnd(0.6, 1.6), ph: rnd(0, TAU), rot: rnd(0, TAU), vr: rnd(-1.5, 1.5), c: ['#FFB7D5', '#FF9EC7', '#FFD6E8', '#FFFFFF'][Math.floor(rnd(0, 4))] })),
      draw(g, s, W, H, dt, t) {
        for (const p of s) {
          p.y += (p.v * dt) / H; p.rot += p.vr * dt;
          if (p.y > 1.05) { p.y = -0.05; p.x = Math.random(); }
          g.save(); g.translate(p.x * W + Math.sin(t * p.sw + p.ph) * 30, p.y * H); g.rotate(p.rot);
          g.globalAlpha = 0.75; g.fillStyle = p.c;
          g.beginPath(); g.ellipse(0, 0, p.r, p.r * 0.55, 0, 0, TAU); g.fill(); g.restore();
        }
        g.globalAlpha = 1;
      },
    },
    snow: {
      name: 'Snowfall', sub: 'Gentle snow, all year round',
      make: () => Array.from({ length: 140 }, () => ({ x: Math.random(), y: Math.random(), r: rnd(0.8, 3.2), v: rnd(18, 55), sw: rnd(0.4, 1.4), ph: rnd(0, TAU), a: rnd(0.3, 0.85) })),
      draw(g, s, W, H, dt, t) {
        g.fillStyle = '#FFFFFF';
        for (const p of s) {
          p.y += (p.v * dt) / H;
          if (p.y > 1.02) { p.y = -0.02; p.x = Math.random(); }
          g.globalAlpha = p.a; g.beginPath(); g.arc(p.x * W + Math.sin(t * p.sw + p.ph) * 12, p.y * H, p.r, 0, TAU); g.fill();
        }
        g.globalAlpha = 1;
      },
    },
    blocks: {
      name: 'Blocks', sub: 'Pixel blocks tumbling through space',
      make: () => Array.from({ length: 22 }, () => ({ x: Math.random(), y: Math.random(), s: rnd(14, 34), v: rnd(8, 24), r: rnd(0, TAU), vr: rnd(-0.5, 0.5), kind: Math.floor(rnd(0, 4)) })),
      draw(g, s, W, H, dt) {
        const c = accent();
        const KINDS = [[`rgba(${c},0.55)`, `rgba(${c},0.3)`], ['rgba(122,82,48,0.45)', 'rgba(94,186,64,0.5)'], ['rgba(130,130,130,0.4)', 'rgba(160,160,160,0.4)'], ['rgba(70,200,230,0.4)', 'rgba(160,240,255,0.45)']];
        for (const b of s) {
          b.y -= (b.v * dt) / H; b.r += b.vr * dt;
          if (b.y < -0.08) { b.y = 1.08; b.x = Math.random(); }
          const [body, top] = KINDS[b.kind], n = 4, px = b.s / n;
          g.save(); g.translate(b.x * W, b.y * H); g.rotate(b.r);
          for (let i = 0; i < n; i++) for (let j = 0; j < n; j++) {
            g.fillStyle = j === 0 ? top : body;
            g.globalAlpha = 0.75 + (((i * 7 + j * 3) % 5) / 5) * 0.25;
            g.fillRect(-b.s / 2 + i * px, -b.s / 2 + j * px, px + 0.5, px + 0.5);
          }
          g.restore();
        }
        g.globalAlpha = 1;
      },
    },
    nebula: {
      name: 'Nebula', sub: 'Slow swirling colour clouds',
      make: () => Array.from({ length: 6 }, (_, i) => ({ x: Math.random(), y: Math.random(), r: rnd(0.25, 0.45), sp: rnd(0.03, 0.08), ph: rnd(0, TAU), alt: i % 2 })),
      draw(g, s, W, H, dt, t) {
        g.globalCompositeOperation = 'lighter';
        for (const n of s) {
          const x = (n.x + Math.sin(t * n.sp + n.ph) * 0.12) * W, y = (n.y + Math.cos(t * n.sp * 0.8 + n.ph) * 0.1) * H, r = n.r * Math.max(W, H);
          const grad = g.createRadialGradient(x, y, 0, x, y, r);
          grad.addColorStop(0, `rgba(${n.alt ? alt() : accent()},0.14)`); grad.addColorStop(1, 'rgba(0,0,0,0)');
          g.fillStyle = grad; g.fillRect(0, 0, W, H);
        }
        g.globalCompositeOperation = 'source-over';
      },
    },
    none: { name: 'Plain', sub: 'Just your background colour', make: () => null, draw() {} },
    image: { name: 'Your picture', sub: 'Any picture from your PC', make: () => null, draw() {} },
  };
  const ORDER = ['slime', 'stars', 'aurora', 'nebula', 'bubbles', 'fireflies', 'rain', 'snow', 'sakura', 'matrix', 'synthwave', 'waves', 'hexagons', 'network', 'blocks', 'none', 'image'];

  // ===================================================================== the live background
  const c = document.getElementById('bg'), g = c.getContext('2d');
  let id = 'slime', look = LOOKS.slime, st = null, mx = 0, my = 0, last = performance.now(), W = 0, H = 0;
  function fit() {
    const d = devicePixelRatio || 1;
    W = innerWidth; H = innerHeight;
    c.width = W * d; c.height = H * d;
  }
  fit();
  addEventListener('resize', () => { fit(); if (id === 'matrix') st = look.make(W, H); });
  addEventListener('mousemove', (e) => { mx = e.clientX / innerWidth - 0.5; my = e.clientY / innerHeight - 0.5; });

  function showImage() {
    let el = document.getElementById('bg-image');
    let src = null;
    try { src = localStorage.getItem(IMG_KEY); } catch {}
    if (id !== 'image' || !src) { if (el) el.remove(); return; }
    if (!el) { el = document.createElement('div'); el.id = 'bg-image'; c.after(el); }
    el.style.backgroundImage = `url("${src}")`;
  }
  function set(next) {
    id = LOOKS[next] ? next : 'slime';
    look = LOOKS[id];
    st = look.make(W, H);
    document.documentElement.dataset.bg = id;
    showImage();
  }
  function frame(now) {
    const dt = Math.min(0.05, (now - last) / 1000);
    last = now;
    if (!document.hidden) {
      const d = devicePixelRatio || 1;
      g.setTransform(d, 0, 0, d, 0, 0);
      g.clearRect(0, 0, W, H);
      try { look.draw(g, st, W, H, dt, now / 1000, mx, my); } catch {}
    }
    requestAnimationFrame(frame);
  }
  set('slime');
  requestAnimationFrame(frame);

  // ===================================================================== Settings → Background
  /** A still of each look for its tile: the look run for a moment on a small canvas. */
  function still(key, cv) {
    const L = LOOKS[key], w = cv.width, h = cv.height, gg = cv.getContext('2d');
    const s = L.make(w, h);
    if (!s) return;
    for (let i = 0; i < 40; i++) { gg.clearRect(0, 0, w, h); try { L.draw(gg, s, w, h, 1 / 30, 3 + i / 30, 0, 0); } catch {} }
  }
  function pickImage() {
    const inp = document.createElement('input');
    inp.type = 'file'; inp.accept = 'image/*';
    inp.addEventListener('change', () => {
      const f = inp.files && inp.files[0];
      if (!f) return;
      const img = new Image();
      img.onload = () => {
        // shrunk to at most 1920 px wide so it stays small
        const k = Math.min(1, 1920 / img.width), cv = document.createElement('canvas');
        cv.width = Math.round(img.width * k); cv.height = Math.round(img.height * k);
        cv.getContext('2d').drawImage(img, 0, 0, cv.width, cv.height);
        try { localStorage.setItem(IMG_KEY, cv.toDataURL('image/jpeg', 0.86)); } catch { if (typeof toast === 'function') toast('That picture is too big.', 'error'); return; }
        choose('image');
        URL.revokeObjectURL(img.src);
      };
      img.src = URL.createObjectURL(f);
    });
    inp.click();
  }
  function choose(key) {
    set(key);
    if (typeof saveSettings === 'function') saveSettings({ background: key });
    mark();
  }
  function mark() {
    document.querySelectorAll('.bg-choice').forEach((b) => b.classList.toggle('active', b.dataset.bg === id));
  }
  function buildCard() {
    const grid = document.getElementById('bg-grid');
    if (!grid || grid.childElementCount) return;
    for (const key of ORDER) {
      const L = LOOKS[key];
      const b = document.createElement('button');
      b.className = 'bg-choice';
      b.dataset.bg = key;
      b.innerHTML = `<canvas width="160" height="90"></canvas><b></b><span></span>`;
      b.querySelector('b').textContent = L.name;
      b.querySelector('span').textContent = L.sub;
      if (key === 'image') b.querySelector('canvas').outerHTML = '<div class="bg-upload"><svg viewBox="0 0 24 24"><rect x="3" y="5" width="18" height="14" rx="2"/><circle cx="9" cy="10" r="1.6"/><path d="m21 16-5-5-8 8"/></svg></div>';
      b.addEventListener('click', () => {
        let has = false;
        try { has = Boolean(localStorage.getItem(IMG_KEY)); } catch {}
        if (key === 'image' && (!has || id === 'image')) return pickImage();
        choose(key);
      });
      grid.append(b);
      const cv = b.querySelector('canvas');
      if (cv) setTimeout(() => still(key, cv), 50);
    }
    mark();
  }

  const boot = setInterval(() => {
    if (typeof state === 'undefined' || !state.settings) return;
    clearInterval(boot);
    set(state.settings.background || 'slime');
    buildCard();
  }, 200);

  window.Backgrounds = { set, looks: () => ORDER.slice(), current: () => id };
})();
