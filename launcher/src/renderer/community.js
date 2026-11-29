/* Slime Client – 2.28: the Community page. Invite codes (both get Slimepoints), clans (tag in front of your name in game,
   you decide if others see yours), scam-safe trading between friends, owner-run tournaments and owner polls.
   The Emote Builder tab is emotebuilder.js. Everything is decided by the Slime server – this page only shows it. */
(() => {
  const page = $('#page-community');
  if (!page) return;
  const body = $('#cm-body'), tabs = $('#cm-tabs');
  let tab = 'invite', tradeTimer = null, tradeDraft = null;

  const req = async (m, p, b) => {
    const r = await api.account.request(m, p, b);
    if (r.account) { state.account = r.account; if (typeof renderAccount === 'function') renderAccount(); }
    return r.result;
  };
  const isOwner = () => Boolean(state.account && state.account.user && state.account.user.owner);
  const ago = (t) => { const s = Math.round((Date.now() - t) / 1000); return s < 60 ? 'just now' : s < 3600 ? `${Math.floor(s / 60)} min ago` : s < 86400 ? `${Math.floor(s / 3600)} h ago` : `${Math.floor(s / 86400)} d ago`; };
  const left = (t) => { const s = Math.max(0, Math.round((t - Date.now()) / 1000)); return s >= 86400 ? `${Math.floor(s / 86400)}d ${Math.floor((s % 86400) / 3600)}h` : s >= 3600 ? `${Math.floor(s / 3600)}h ${Math.floor((s % 3600) / 60)}m` : `${Math.ceil(s / 60)}m`; };
  const pts = (n) => Number(n || 0).toLocaleString('en-US');
  const RAR = { common: '#b8c4bb', rare: '#4da6ff', epic: '#b06bff', legendary: '#ffb84d', mythic: '#ff4f9a', ultra: '#ff3b3b' };
  const fail = (e) => toast(cleanError(e), 'error');
  async function act(btn, fn) {
    if (btn) { btn.classList.add('loading'); btn.disabled = true; }
    try { await fn(); } catch (e) { fail(e); } finally { if (btn && btn.isConnected) { btn.classList.remove('loading'); btn.disabled = false; } }
  }

  function setTab(t) {
    tab = t;
    $$('#cm-tabs button').forEach((b) => b.classList.toggle('active', b.dataset.t === t));
    clearInterval(tradeTimer);
    render();
  }
  tabs.addEventListener('click', (e) => { const b = e.target.closest('button'); if (b) setTab(b.dataset.t); });

  async function render() {
    $('#cm-offline').classList.add('hidden');
    if (tab === 'emotes') { if (window.EB) return EB.render(body); }
    body.innerHTML = '<div class="cm-loading">Loading…</div>';
    try {
      if (tab === 'invite') return invite(await req('GET', '/api/invite'));
      if (tab === 'clan') return clan(await req('GET', '/api/clan'), isOwner() ? await req('GET', '/api/admin/clans').catch(() => null) : null);
      if (tab === 'trade') return trade(await req('GET', '/api/trade'));
      if (tab === 'tourney') return tourneys(await req('GET', '/api/tournaments'));
      if (tab === 'polls') return polls(await req('GET', '/api/polls'));
    } catch (e) {
      body.innerHTML = '';
      $('#cm-offline').classList.remove('hidden');
    }
  }

  // ================================================================ invite
  function invite(v) {
    body.innerHTML = `<div class="cm-grid2">
      <div class="cm-card cm-hero"><small>Your invite code</small><div class="cm-code">${esc(v.code)}</div>
        <p>A friend who is new to Slime Client enters it: they get <b>+${pts(v.rewards.you)}</b> right away, you get <b>+${pts(v.rewards.friend)}</b> once they have played ${v.rewards.hours} hour. Up to ${v.rewards.max} friends.</p>
        <button class="btn btn-gold" id="cm-copy">Copy code</button></div>
      <div class="cm-card"><h4>Use a friend's code</h4>
        ${v.usedCode ? `<p>You joined with <b>${esc(v.usedCode.name)}</b>'s code – you are friends now.</p>`
          : v.canUse ? `<p>New here? Enter the code a friend gave you – you both get Slimepoints.</p>
            <div class="input-row"><input class="input cm-codein" id="cm-codein" maxlength="8" placeholder="ABC123" spellcheck="false"><button class="btn btn-gold" id="cm-use">Use code</button></div>`
          : `<p>Codes are for players in their first ${v.rewards.days} days with Slime Client.</p>`}</div>
    </div>
    <div class="cm-card"><h4>Friends you brought <small>${v.joined.length} / ${v.rewards.max}</small></h4>
      ${v.joined.length || v.pending.length ? `<div class="cm-list">${v.joined.map((j) => `<div class="cm-li"><b>${esc(j.name)}</b><span>+${pts(v.rewards.friend)} · ${ago(j.at)}</span></div>`).join('')}
        ${v.pending.map((j) => `<div class="cm-li dim"><b>${esc(j.name)}</b><span>played ${j.hours} of ${v.rewards.hours} h – your reward comes then</span></div>`).join('')}</div>`
        : '<p class="cm-muted">Nobody yet – send your code to a friend.</p>'}</div>`;
    $('#cm-copy').onclick = () => { navigator.clipboard.writeText(v.code); toast('Code copied', 'ok'); };
    const use = $('#cm-use');
    if (use) use.onclick = () => act(use, async () => { const r = await req('POST', '/api/invite/use', { code: $('#cm-codein').value }); toast(`+${pts(r.points)} Slimepoints – welcome!`, 'ok'); invite(r); });
  }

  // ================================================================ clan
  /** Owner only: every clan (names the filter now refuses on top), Ban = delete it + its name and tag can't come back. */
  let adminCl = null;
  function ownerClans() {
    const a = adminCl;
    if (!a) return '';
    const flagged = a.clans.filter((c) => c.flagged).length;
    return `<details class="cm-card cm-owner" id="cla-box"${flagged ? ' open' : ''}><summary><h4>Owner: all clans <small>${a.clans.length} clans${flagged ? ` · <b class="cla-flag">${flagged} with a blocked name</b>` : ''} · ${a.bannedNames} banned names</small></h4></summary>
      <p class="cm-muted">Slime Client already refuses slurs, Nazi words and insults. If a bad name still got through, ban it: the clan is deleted, its members get a notice, its name and tag can't be used again. Add the bad word too and every name containing it is blocked.</p>
      <div class="cm-list cla-list">${a.clans.length ? a.clans.map((c) => `<div class="cm-li${c.flagged ? ' cla-bad' : ''}"><span class="cm-tag" style="--c:${esc(c.color)}">[${esc(c.tag)}]</span><b>${esc(c.name)}</b>
        <span>${c.members} member${c.members === 1 ? '' : 's'} · ${esc(c.leader)} · ${ago(c.created)}${c.flagged ? ' · blocked name' : ''}</span>
        <button class="btn btn-ghost danger" data-ban="${esc(c.id)}">Ban</button></div>`).join('') : '<p class="cm-muted">No clans yet.</p>'}</div>
      <label class="cla-words">Your blocked words <small>one per line – names containing them can't be used (tricks like H1tl3r or H.i.t.l.e.r count too)</small>
        <textarea class="input" id="cla-words" rows="4" spellcheck="false">${esc(a.words.join('\n'))}</textarea></label>
      <div class="input-row"><button class="btn btn-ghost" id="cla-save">Save words</button></div></details>`;
  }
  function bindOwnerClans(v) {
    if (!adminCl) return;
    $$('[data-ban]', body).forEach((b) => (b.onclick = () => {
      const c = adminCl.clans.find((x) => x.id === b.dataset.ban);
      if (!c) return;
      const word = prompt(`Ban [${c.tag}] ${c.name}?\nThe clan is deleted and its name and tag can't be used again.\n\nAlso block a word in every name from now on? (optional, e.g. the bad part of the name)`, '');
      if (word === null) return;
      act(b, async () => { adminCl = await req('POST', '/api/admin/clans/ban', { id: c.id, word }); toast(`[${c.tag}] ${c.name} banned`, 'ok'); clan(await req('GET', '/api/clan'), adminCl); });
    }));
    const save = $('#cla-save');
    if (save) save.onclick = () => act(save, async () => {
      adminCl = await req('POST', '/api/admin/clans/words', { words: $('#cla-words').value.split('\n') });
      toast('Blocked words saved', 'ok');
      clan(v, adminCl);
    });
  }

  function clan(v, admin) {
    if (admin !== undefined) adminCl = admin;
    const c = v.clan;
    if (!c) {
      body.innerHTML = ownerClans() + `${v.invites.length ? `<div class="cm-card"><h4>Clan invites</h4><div class="cm-list">${v.invites.map((i) => `<div class="cm-li"><span class="cm-tag" style="--c:${esc(i.color)}">[${esc(i.tag)}]</span><b>${esc(i.name)}</b><span>${i.members} members · from ${esc(i.leader)}</span>
          <button class="btn btn-ghost" data-answer="${esc(i.id)}" data-yes="0">No</button><button class="btn btn-gold" data-answer="${esc(i.id)}" data-yes="1">Join</button></div>`).join('')}</div></div>` : ''}
        <div class="cm-card"><h4>Start a clan <small>${pts(v.price)} Slimepoints${v.pricePlus && v.price > v.pricePlus ? ` (${pts(v.pricePlus)} with Slime+)` : ''} · up to ${v.max} members</small></h4>
          <p>Your clan's tag shows in front of your members' names in game – like <span class="cm-tag" style="--c:#7CFF6B">[SLM]</span> Steve.</p>
          <div class="cm-form"><label>Name<input class="input" id="cl-name" maxlength="24" placeholder="Slime Squad"></label>
            <label>Tag<input class="input" id="cl-tag" maxlength="5" placeholder="SLM" style="text-transform:uppercase"></label>
            <label>Colour<input type="color" id="cl-color" value="#7cff6b"></label>
            <button class="btn btn-gold" id="cl-create">Start clan</button></div></div>`;
      $('#cl-create').onclick = (e) => act(e.target, async () => clan(await req('POST', '/api/clan/create', { name: $('#cl-name').value, tag: $('#cl-tag').value, color: $('#cl-color').value })));
      $$('[data-answer]', body).forEach((b) => (b.onclick = () => act(b, async () => clan(await req('POST', '/api/clan/answer', { id: b.dataset.answer, accept: b.dataset.yes === '1' })))));
      bindOwnerClans(v);
      return;
    }
    body.innerHTML = ownerClans() + `<div class="cm-card cm-clanhead" style="--c:${esc(c.color)}"><div class="cm-bigtag">[${esc(c.tag)}]</div><div><h3>${esc(c.name)}</h3><p>${c.members.length} member${c.members.length === 1 ? '' : 's'} · leader ${esc(c.leader)}</p></div>
        <label class="switch-row cm-showtag"><span>Others see my tag</span><input type="checkbox" id="cl-show" ${v.showTag ? 'checked' : ''}><i class="switch"></i></label></div>
      <div class="cm-grid2"><div class="cm-card"><h4>Members</h4><div class="cm-list">${c.members.map((m) => `<div class="cm-li"><i class="cm-dot${m.online ? ' on' : ''}"></i><b>${esc(m.name)}</b><span>${m.leader ? 'Leader' : ''}</span>
          ${c.mine && !m.leader ? `<button class="btn btn-ghost" data-lead="${esc(m.name)}" title="Make leader">👑</button><button class="btn btn-ghost" data-kick="${esc(m.name)}">Kick</button>` : ''}</div>`).join('')}
          ${c.invited.map((n) => `<div class="cm-li dim"><b>${esc(n)}</b><span>invited</span>${c.mine ? `<button class="btn btn-ghost" data-kick="${esc(n)}">Take back</button>` : ''}</div>`).join('')}</div></div>
        <div class="cm-card"><h4>${c.mine ? 'Leader tools' : 'Clan'}</h4>
          ${c.mine ? `<div class="input-row"><input class="input" id="cl-inv" placeholder="Minecraft name" spellcheck="false"><button class="btn btn-gold" id="cl-invite">Invite</button></div>
            <div class="input-row"><span class="cm-muted">Tag colour</span><input type="color" id="cl-recolor" value="${esc(c.color)}"></div>
            <div class="input-row"><button class="btn btn-ghost danger" id="cl-disband">Disband clan</button></div>` : ''}
          <div class="input-row"><button class="btn btn-ghost" id="cl-leave">Leave clan</button></div>
          <p class="cm-muted">In game you can hide everyone's clan tags: Slime menu → Slime Nametags → Clan Tags.</p></div></div>
      ${c.mine ? styleCard(c) : ''}`;
    bindOwnerClans(v);
    tagAnim(c);
    if (c.mine) bindStyle(c);
    $('#cl-show').onchange = (e) => act(null, async () => { await req('POST', '/api/clan/showtag', { show: e.target.checked }); toast(e.target.checked ? 'Others see your clan tag' : 'Your clan tag is hidden', 'ok'); });
    $('#cl-leave').onclick = (e) => { if (confirm('Leave the clan?')) act(e.target, async () => clan(await req('POST', '/api/clan/leave'))); };
    if (c.mine) {
      $('#cl-invite').onclick = (e) => act(e.target, async () => { clan(await req('POST', '/api/clan/invite', { name: $('#cl-inv').value.trim() })); toast('Invite sent', 'ok'); });
      $('#cl-recolor').onchange = (e) => act(null, async () => clan(await req('POST', '/api/clan/edit', { color: e.target.value })));
      $('#cl-disband').onclick = (e) => { if (confirm(`Disband ${c.name}? Everyone is taken out.`)) act(e.target, async () => clan(await req('POST', '/api/clan/disband'))); };
      $$('[data-kick]', body).forEach((b) => (b.onclick = () => act(b, async () => clan(await req('POST', '/api/clan/kick', { name: b.dataset.kick })))));
      $$('[data-lead]', body).forEach((b) => (b.onclick = () => { if (confirm(`Make ${b.dataset.lead} the leader?`)) act(b, async () => clan(await req('POST', '/api/clan/edit', { leader: b.dataset.lead }))); }));
    }
  }

  // ---- Slime+: the clan tag styled like a nametag (same effects and motions as the Slime+ nametag, minus Chromatic)
  const plusOn = () => typeof isPlus === 'function' && isPlus();
  const CL_COLORS = () => (typeof NT_COLORS !== 'undefined' ? NT_COLORS : []).filter(([id]) => id !== 'chromatic');
  const CL_MOTIONS = () => (typeof NT_MOTIONS !== 'undefined' ? NT_MOTIONS : [['none', 'None']]);
  let styleDraft = null, tagFrame = 0;
  function styleCard(c) {
    const st = styleDraft = { color: 'gradient', motion: 'wave', c1: c.color, c2: '#3FA2FF', bold: true, speed: 1, ...(c.style || {}) };
    if (!plusOn()) {
      return `<div class="cm-card cl-style locked"><h4>Tag style <span class="cl-plus">Slime+</span></h4>
        <p>With Slime+ your clan tag can glow, shimmer and move like a Slime+ nametag – rainbow, fire, gold, galaxy and more, with waves, bounces and other motions. Everyone in game sees it.</p>
        ${c.style ? '<p class="cm-muted">Your saved style comes back once you have Slime+ again.</p>' : ''}</div>`;
    }
    const opt = (list, cur) => list.map(([id, n]) => `<option value="${id}" ${id === cur ? 'selected' : ''}>${esc(n)}</option>`).join('');
    return `<div class="cm-card cl-style"><h4>Tag style <span class="cl-plus">Slime+</span></h4>
      <div class="cl-style-prev"><span class="cl-anim" id="cl-prev"></span><b>${esc((state.profile && state.profile.name) || 'Steve')}</b></div>
      <div class="cm-form cl-style-form">
        <label>Effect<select class="input" id="cl-st-color">${opt(CL_COLORS(), st.color)}</select></label>
        <label>Motion<select class="input" id="cl-st-motion">${opt(CL_MOTIONS(), st.motion)}</select></label>
        <label>Colour 1<input type="color" id="cl-st-c1" value="${esc(st.c1)}"></label>
        <label>Colour 2<input type="color" id="cl-st-c2" value="${esc(st.c2)}"></label>
        <label>Speed<input type="range" id="cl-st-speed" min="0.25" max="3" step="0.05" value="${st.speed}"></label>
        <label class="cl-bold"><input type="checkbox" id="cl-st-bold" ${st.bold ? 'checked' : ''}> Bold</label>
      </div>
      <div class="input-row"><button class="btn btn-gold" id="cl-st-save">Save style</button>${c.style ? '<button class="btn btn-ghost" id="cl-st-reset">Plain tag</button>' : ''}</div></div>`;
  }
  function bindStyle(c) {
    if (!plusOn()) return;
    const upd = () => {
      styleDraft = { color: $('#cl-st-color').value, motion: $('#cl-st-motion').value, c1: $('#cl-st-c1').value, c2: $('#cl-st-c2').value,
        bold: $('#cl-st-bold').checked, speed: Number($('#cl-st-speed').value) };
    };
    ['#cl-st-color', '#cl-st-motion', '#cl-st-c1', '#cl-st-c2', '#cl-st-bold', '#cl-st-speed'].forEach((s) => $(s).addEventListener('input', upd));
    $('#cl-st-save').onclick = (e) => act(e.target, async () => { upd(); clan(await req('POST', '/api/clan/style', { style: styleDraft })); toast('Clan tag style saved', 'ok'); });
    const r = $('#cl-st-reset');
    if (r) r.onclick = (e) => act(e.target, async () => { clan(await req('POST', '/api/clan/style', { style: null })); toast('Your tag is plain again', 'ok'); });
  }
  /** Animates the big tag (the saved style) and the editor's preview (the draft) with the nametag maths from app.js. */
  function tagAnim(c) {
    cancelAnimationFrame(tagFrame);
    if (typeof ntColor !== 'function') return;
    const fill = (el) => { if (el) el.innerHTML = [...`[${c.tag}]`].map((ch) => `<i>${esc(ch)}</i>`).join(''); return el; };
    const big = c.styleShown && c.style ? fill($('.cm-bigtag', body)) : null, prev = fill($('#cl-prev'));
    if (!big && !prev) return;
    const paint = (el, st, px) => {
      const sp = el.children, n = sp.length, t = (performance.now() / 1000) % 1e6;
      el.style.fontWeight = st.bold ? 900 : 600;
      for (let i = 0; i < n; i++) {
        const [r, g, b] = ntColor(st, i, n, t), [dx, dy, sc] = ntOffset(st, i, t, n);
        sp[i].style.color = `rgb(${r},${g},${b})`;
        sp[i].style.transform = `translate(${dx * px}px, ${dy * px}px) scale(${sc})`;
      }
    };
    const loop = () => {
      if (!body.isConnected || (big && !big.isConnected) || (prev && !prev.isConnected) || !$('#page-community').classList.contains('active')) return;
      if (big) paint(big, c.style, 3);
      if (prev && styleDraft) paint(prev, styleDraft, 2.4);
      tagFrame = requestAnimationFrame(loop);
    };
    loop();
  }

  // ================================================================ trade
  const itemChip = (i, extra = '') => `<div class="cm-item" style="--r:${RAR[i.rarity] || '#ccc'}" ${extra}><b>${esc(i.name)}</b><span>${esc(i.type)} · ${esc(i.rarity)}</span></div>`;
  function trade(v) {
    clearInterval(tradeTimer);
    const t = v.trade;
    if (!t) {
      const names = ((typeof friendsData !== 'undefined' && friendsData && friendsData.friends) || []).map((f) => f.name).filter(Boolean);
      if (!names.length && typeof refreshFriends === 'function') refreshFriends().then(() => { if (tab === 'trade' && !$('#tr-friends option')) { const l = $('#tr-friends'); if (l && friendsData) l.innerHTML = (friendsData.friends || []).map((f) => `<option value="${esc(f.name)}">`).join(''); } }).catch(() => {});
      body.innerHTML = `<div class="cm-card"><h4>Trade with a friend</h4>
          <p>Swap cosmetics and Slimepoints – <b>100 % safe</b>: nothing leaves your account until both of you confirmed the exact same offer, and any change starts it over.</p>
          <div class="input-row"><input class="input" id="tr-name" list="tr-friends" placeholder="Friend's Minecraft name" spellcheck="false"><datalist id="tr-friends">${names.map((n) => `<option value="${esc(n)}">`).join('')}</datalist><button class="btn btn-gold" id="tr-start">Start trade</button></div>
          <ul class="cm-safe"><li>Only friends who added each other can trade</li><li>Both press <b>Ready</b>, then it locks for 5 seconds before <b>Confirm</b></li><li>The server swaps everything in one step – all or nothing</li><li>Slime+, Apex, free and player-made items can't be traded</li></ul></div>
        <div class="cm-card"><h4>Your trades</h4>${v.history.length ? `<div class="cm-list">${v.history.map((h) => `<div class="cm-li"><b>${esc(h.with)}</b><span>gave ${h.mine.items.length} item(s)${h.mine.points ? ` + ${pts(h.mine.points)} SP` : ''} · got ${h.theirs.items.length} item(s)${h.theirs.points ? ` + ${pts(h.theirs.points)} SP` : ''} · ${ago(h.done)}</span></div>`).join('')}</div>` : '<p class="cm-muted">No trades yet.</p>'}</div>`;
      $('#tr-start').onclick = (e) => act(e.target, async () => { tradeDraft = null; trade(await req('POST', '/api/trade/start', { name: $('#tr-name').value.trim() })); });
      return;
    }
    // my side as a draft until I send it
    if (!tradeDraft || tradeDraft.id !== t.id || tradeDraft.version !== t.version) tradeDraft = { id: t.id, version: t.version, items: t.mine.items.map((i) => `${i.type}:${i.id}`), points: t.mine.points };
    const changed = () => tradeDraft.points !== t.mine.points || tradeDraft.items.join() !== t.mine.items.map((i) => `${i.type}:${i.id}`).join();
    const lopsided = t.worth.mine > 0 && t.worth.theirs < t.worth.mine * 0.4;
    const statusText = t.status === 'locked'
      ? (t.confirmed.me ? `Waiting for ${esc(t.with)} to confirm…` : t.unlockIn > 0 ? `Locked – take a last look (${Math.ceil(t.unlockIn / 1000)} s)` : 'Both are ready – confirm to swap')
      : t.ready.me ? `You are ready – waiting for ${esc(t.with)}` : t.ready.them ? `${esc(t.with)} is ready – check their side, then press Ready` : 'Put your side together, then press Ready';
    body.innerHTML = `<div class="cm-card cm-trade">
        <div class="tr-head"><h4>Trade with ${esc(t.with)} <small>version ${t.version}</small></h4><span class="tr-status ${t.status}">${statusText}</span><button class="btn btn-ghost" id="tr-cancel">Cancel trade</button></div>
        <div class="tr-sides">
          <div class="tr-side"><div class="tr-label">You give ${t.ready.me ? '<i class="ok">✓ Ready</i>' : ''}${t.confirmed.me ? '<i class="ok">✓ Confirmed</i>' : ''}</div>
            <div class="tr-items">${t.mine.items.map((i) => itemChip(i)).join('') || '<p class="cm-muted">Nothing</p>'}</div>
            <div class="tr-pts">${pts(t.mine.points)} Slimepoints</div><div class="tr-worth">Shop value ≈ ${pts(t.worth.mine)}</div></div>
          <div class="tr-arrow">⇄</div>
          <div class="tr-side"><div class="tr-label">${esc(t.with)} gives ${t.ready.them ? '<i class="ok">✓ Ready</i>' : ''}${t.confirmed.them ? '<i class="ok">✓ Confirmed</i>' : ''}</div>
            <div class="tr-items">${t.theirs.items.map((i) => itemChip(i)).join('') || '<p class="cm-muted">Nothing</p>'}</div>
            <div class="tr-pts">${pts(t.theirs.points)} Slimepoints</div><div class="tr-worth">Shop value ≈ ${pts(t.worth.theirs)}</div></div>
        </div>
        ${lopsided ? `<div class="tr-warn">⚠ You give much more than you get (${pts(t.worth.mine)} vs ${pts(t.worth.theirs)}). Make sure that is what you want.</div>` : ''}
        <div class="tr-actions">
          ${t.status === 'locked'
            ? `<button class="btn btn-gold" id="tr-confirm" ${t.confirmed.me || t.unlockIn > 0 ? 'disabled' : ''}>Confirm trade</button><button class="btn btn-ghost" id="tr-unready">Change something</button>`
            : `<button class="btn btn-gold" id="tr-ready" ${t.ready.me ? 'disabled' : ''}>Ready</button>${t.ready.me ? '<button class="btn btn-ghost" id="tr-unready">Not ready</button>' : ''}`}
        </div></div>
      ${t.status === 'open' ? `<div class="cm-card"><h4>Your side <small>pick what you give – it is sent when you press Update</small></h4>
        <div class="input-row"><span class="cm-muted">Slimepoints (you have ${pts(v.points)})</span><input class="input tr-ptsin" id="tr-pts" type="number" min="0" max="${v.points}" value="${tradeDraft.points}"><button class="btn btn-gold" id="tr-send" ${changed() ? '' : 'disabled'}>Update my side</button></div>
        <div class="tr-pick">${v.items.length ? v.items.map((i) => itemChip(i, `data-pick="${esc(`${i.type}:${i.id}`)}" class="cm-item pick${tradeDraft.items.includes(`${i.type}:${i.id}`) ? ' on' : ''}"`)).join('') : '<p class="cm-muted">You have nothing tradeable – bought cosmetics can be traded.</p>'}</div></div>` : ''}`;
    const id = t.id;
    $('#tr-cancel').onclick = (e) => { if (confirm('Cancel the trade?')) act(e.target, async () => { tradeDraft = null; trade(await req('POST', '/api/trade/cancel', { id })); }); };
    const ready = $('#tr-ready'), unready = $('#tr-unready'), confirmBtn = $('#tr-confirm'), send = $('#tr-send');
    if (ready) ready.onclick = () => act(ready, async () => trade(await req('POST', '/api/trade/ready', { id, version: t.version })));
    if (unready) unready.onclick = () => act(unready, async () => trade(await req('POST', '/api/trade/ready', { id, version: t.version, ready: false })));
    if (confirmBtn) confirmBtn.onclick = () => act(confirmBtn, async () => {
      const r = await req('POST', '/api/trade/confirm', { id, version: t.version });
      if (!r.trade) { toast(`Trade with ${t.with} done!`, 'ok'); try { window.sfx.show('questclaim'); } catch {} }
      trade(r);
    });
    if (send) {
      $$('[data-pick]', body).forEach((el) => (el.onclick = () => {
        const k = el.dataset.pick;
        tradeDraft.items = tradeDraft.items.includes(k) ? tradeDraft.items.filter((x) => x !== k) : [...tradeDraft.items, k].slice(0, 12);
        el.classList.toggle('on', tradeDraft.items.includes(k));
        send.disabled = !changed();
      }));
      $('#tr-pts').oninput = (e) => { tradeDraft.points = Math.max(0, Math.trunc(Number(e.target.value) || 0)); send.disabled = !changed(); };
      send.onclick = () => act(send, async () => trade(await req('POST', '/api/trade/offer', { id, points: tradeDraft.points, items: tradeDraft.items.map((k) => { const [type, iid] = k.split(':'); return { type, id: iid }; }) })));
    }
    // follow the other side live (and the lock countdown)
    tradeTimer = setInterval(async () => {
      if (tab !== 'trade' || !page.classList.contains('active')) return clearInterval(tradeTimer);
      if (document.activeElement && document.activeElement.id === 'tr-pts') return;
      try {
        const n = await req('GET', '/api/trade');
        const nt = n.trade;
        if (!nt || nt.version !== t.version || nt.status !== t.status || nt.ready.them !== t.ready.them || nt.confirmed.them !== t.confirmed.them || (nt.status === 'locked' && Math.ceil((nt.unlockIn || 0) / 1000) !== Math.ceil((t.unlockIn || 0) / 1000))) {
          if (!nt && t.status === 'locked') toast(`Trade with ${t.with} done!`, 'ok');
          trade(n);
        }
      } catch {}
    }, 1000);
  }

  // ================================================================ tournaments
  const STATUS = { open: 'Sign-up open', closed: 'Sign-up closed', live: 'Live now', done: 'Finished', cancelled: 'Cancelled' };
  function tourneys(v) {
    const own = isOwner();
    body.innerHTML = (own ? `<details class="cm-card cm-owner" id="tf-box"><summary><h4>Owner: new tournament <small>nothing happens on its own – you move it on and enter the results</small></h4></summary>${tForm()}</details>` : '')
      + (v.tournaments.length ? v.tournaments.map((t) => `<div class="cm-card cm-tour ${t.status}">
        <div class="tour-head"><div><h3>${esc(t.title)}</h3><span class="tour-st ${t.status}">${STATUS[t.status]}</span>${t.startsAt ? `<span class="cm-muted">${t.startsAt > Date.now() ? `starts in ${left(t.startsAt)}` : new Date(t.startsAt).toLocaleString()}</span>` : ''}</div>
          <div class="tour-cta">${t.status === 'open' ? (t.joined ? `<button class="btn btn-ghost" data-leave="${t.id}">Leave</button>` : `<button class="btn btn-gold" data-join="${t.id}" ${t.full ? 'disabled' : ''}>${t.full ? 'Full' : 'Sign up'}</button>`) : ''}
            ${t.status === 'live' && t.server && t.joined ? `<button class="btn btn-gold" data-play="${esc(t.server)}">Play now</button>` : ''}</div></div>
        ${t.description ? `<p class="tour-desc">${esc(t.description).replace(/\n/g, '<br>')}</p>` : ''}
        <div class="tour-facts">${t.kit ? `<span><b>Kit</b> ${esc(t.kit)}</span>` : ''}${t.server ? `<span><b>Server</b> ${esc(t.server)}</span>` : ''}<span><b>Players</b> ${t.players.length} / ${t.maxPlayers}</span></div>
        <div class="tour-rewards">${t.rewards.map((r) => `<div class="tour-rw p${r.place}"><b>#${r.place}</b>${r.points ? `<span>${pts(r.points)} SP</span>` : ''}${r.item ? `<span>${esc(r.item.name)}</span>` : ''}</div>`).join('')}</div>
        ${t.results.length ? `<div class="tour-results">🏆 ${t.results.map((n, i) => `<span>${i + 1}. ${esc(n)}</span>`).join('')}</div>` : ''}
        ${t.players.length ? `<details><summary>${t.players.length} signed up</summary><div class="cm-names">${t.players.map((n) => `<span>${esc(n)}</span>`).join('')}</div></details>` : ''}
        ${own && t.status !== 'done' ? `<div class="tour-owner">${['open', 'closed', 'live', 'cancelled'].filter((s) => s !== t.status).map((s) => `<button class="btn btn-ghost" data-st="${s}" data-id="${t.id}">${{ open: 'Open sign-up', closed: 'Close sign-up', live: 'Start (live)', cancelled: 'Cancel' }[s]}</button>`).join('')}
          <button class="btn btn-ghost" data-edit="${t.id}">Edit</button><input class="input" placeholder="Results: 1st, 2nd, 3rd (Minecraft names, comma)" data-res="${t.id}"><button class="btn btn-gold" data-pay="${t.id}">Finish + pay rewards</button></div>` : ''}
        ${own && (t.status === 'done' || t.status === 'cancelled') ? `<div class="tour-owner"><button class="btn btn-ghost danger" data-del="${t.id}">Delete</button></div>` : ''}
      </div>`).join('') : '<div class="cm-card"><p class="cm-muted">No tournaments right now – they are announced here.</p></div>');
    const reload = (r) => tourneys(r);
    $$('[data-join]', body).forEach((b) => (b.onclick = () => act(b, async () => { reload(await req('POST', '/api/tournaments/join', { id: b.dataset.join })); toast('You are signed up!', 'ok'); })));
    $$('[data-leave]', body).forEach((b) => (b.onclick = () => act(b, async () => reload(await req('POST', '/api/tournaments/join', { id: b.dataset.leave, leave: true })))));
    $$('[data-play]', body).forEach((b) => (b.onclick = () => act(b, () => api.friends.join(b.dataset.play))));
    if (!own) return;
    wireForm(v);
    $$('[data-st]', body).forEach((b) => (b.onclick = () => act(b, async () => reload(await req('POST', '/api/admin/tournament/status', { id: b.dataset.id, status: b.dataset.st })))));
    $$('[data-pay]', body).forEach((b) => (b.onclick = () => {
      const places = $(`[data-res="${b.dataset.pay}"]`, body).value.split(',').map((x) => x.trim()).filter(Boolean);
      if (!places.length) return toast('Enter the places first', 'error');
      if (!confirm(`Finish and pay: ${places.map((n, i) => `${i + 1}. ${n}`).join(', ')}?`)) return;
      act(b, async () => { const r = await req('POST', '/api/admin/tournament/results', { id: b.dataset.pay, places }); toast(`Rewards paid to ${r.paid.length} players`, 'ok'); reload(r); });
    }));
    $$('[data-del]', body).forEach((b) => (b.onclick = () => { if (confirm('Delete this tournament?')) act(b, async () => reload(await req('POST', '/api/admin/tournament/delete', { id: b.dataset.del }))); }));
    $$('[data-edit]', body).forEach((b) => (b.onclick = () => { const t = v.tournaments.find((x) => x.id === b.dataset.edit); fillForm(t); $('#tf-box', body).open = true; $('.cm-owner', body).scrollIntoView({ behavior: 'smooth' }); }));
  }
  function tForm() {
    return `<div class="cm-form tf"><input type="hidden" id="tf-id">
      <label>Title<input class="input" id="tf-title" maxlength="60" placeholder="Slime Cup #1"></label>
      <label>Server<input class="input" id="tf-server" placeholder="play.example.net"></label>
      <label>Kit<input class="input" id="tf-kit" maxlength="200" placeholder="Iron armour, sword, bow, 16 arrows"></label>
      <label>Max players<input class="input" id="tf-max" type="number" min="2" max="512" value="16"></label>
      <label>Starts<input class="input" id="tf-start" type="datetime-local"></label>
      <label class="wide">Description<textarea class="input" id="tf-desc" rows="3" maxlength="1500" placeholder="Rules, format (best of 3, brackets), what to bring…"></textarea></label>
      <label class="wide"><span>Rewards – one place per line: <code>points</code> or <code>points | type:id</code> (e.g. <code>2000 | cape:void</code>)</span><textarea class="input" id="tf-rewards" rows="3" placeholder="2000&#10;1000&#10;500"></textarea></label>
      <div class="wide input-row"><button class="btn btn-ghost" id="tf-clear">Clear</button><button class="btn btn-gold" id="tf-save">Save tournament</button></div></div>`;
  }
  function fillForm(t) {
    $('#tf-id').value = t ? t.id : '';
    $('#tf-title').value = t ? t.title : ''; $('#tf-server').value = t ? t.server : ''; $('#tf-kit').value = t ? t.kit : '';
    $('#tf-max').value = t ? t.maxPlayers : 16; $('#tf-desc').value = t ? t.description : '';
    $('#tf-start').value = t && t.startsAt ? new Date(t.startsAt - new Date().getTimezoneOffset() * 60000).toISOString().slice(0, 16) : '';
    $('#tf-rewards').value = t ? t.rewards.map((r) => `${r.points || 0}${r.item ? ` | ${r.item.type}:${r.item.id}` : ''}`).join('\n') : '';
    $('#tf-save').textContent = t ? 'Save changes' : 'Save tournament';
  }
  function wireForm() {
    $('#tf-clear').onclick = () => fillForm(null);
    $('#tf-save').onclick = (e) => act(e.target, async () => {
      const rewards = $('#tf-rewards').value.split('\n').map((l) => l.trim()).filter(Boolean).map((l) => {
        const [p, it] = l.split('|').map((x) => (x || '').trim());
        const [type, id] = (it || '').split(':');
        return { points: Number(p) || 0, ...(type && id ? { item: { type, id } } : {}) };
      });
      const start = $('#tf-start').value ? new Date($('#tf-start').value).getTime() : null;
      const r = await req('POST', '/api/admin/tournament', { id: $('#tf-id').value || undefined, title: $('#tf-title').value, server: $('#tf-server').value, kit: $('#tf-kit').value,
        maxPlayers: Number($('#tf-max').value), description: $('#tf-desc').value, rewards, startsAt: start });
      toast('Tournament saved', 'ok');
      tourneys(r);
    });
  }

  // ================================================================ polls
  function polls(v) {
    const own = isOwner();
    body.innerHTML = (own ? `<details class="cm-card cm-owner"><summary><h4>Owner: new poll</h4></summary><div class="cm-form">
        <label class="wide">Question<input class="input" id="pf-q" maxlength="140" placeholder="What should come next?"></label>
        <label class="wide">Answers – one per line (2 to 8)<textarea class="input" id="pf-o" rows="4"></textarea></label>
        <label>Runs for (hours, 0 = until you close it)<input class="input" id="pf-h" type="number" min="0" value="72"></label>
        <label class="switch-row"><span>More than one answer</span><input type="checkbox" id="pf-m"><i class="switch"></i></label>
        <div class="wide input-row"><button class="btn btn-gold" id="pf-save">Post poll</button></div></div></details>` : '')
      + (v.polls.length ? v.polls.map((p) => {
        const total = p.counts ? p.counts.reduce((a, b) => a + b, 0) : 0;
        const can = !p.voted && !p.ended;
        return `<div class="cm-card cm-poll" data-poll="${p.id}"><div class="poll-head"><h3>${esc(p.question)}</h3><span class="cm-muted">${p.ended ? 'Ended' : p.endsAt ? `ends in ${left(p.endsAt)}` : 'Open'}${p.voters != null ? ` · ${p.voters} votes` : ''}${p.multi ? ' · pick several' : ''}</span></div>
          <div class="poll-opts">${p.options.map((o, i) => {
            const pct = p.counts && total ? Math.round((p.counts[i] / total) * 100) : 0;
            const mine = p.voted && p.voted.includes(i);
            return can ? `<label class="poll-opt pick"><input type="${p.multi ? 'checkbox' : 'radio'}" name="po-${p.id}" value="${i}"><span>${esc(o)}</span></label>`
              : `<div class="poll-opt res${mine ? ' mine' : ''}"><i style="width:${pct}%"></i><span>${esc(o)}${mine ? ' ✓' : ''}</span><b>${p.counts ? `${pct}%` : ''}</b></div>`;
          }).join('')}</div>
          ${can ? `<button class="btn btn-gold" data-vote="${p.id}">Vote</button>` : ''}
          ${own ? `<div class="tour-owner">${!p.ended ? `<button class="btn btn-ghost" data-close="${p.id}">End poll</button>` : ''}<button class="btn btn-ghost danger" data-pdel="${p.id}">Delete</button></div>` : ''}</div>`;
      }).join('') : '<div class="cm-card"><p class="cm-muted">No polls right now.</p></div>');
    $$('[data-vote]', body).forEach((b) => (b.onclick = () => {
      const choice = $$(`[name="po-${b.dataset.vote}"]:checked`, body).map((x) => Number(x.value));
      if (!choice.length) return toast('Pick an answer first', 'error');
      act(b, async () => { polls(await req('POST', '/api/polls/vote', { id: b.dataset.vote, choice })); toast('Thanks for voting!', 'ok'); });
    }));
    if (!own) return;
    $('#pf-save').onclick = (e) => act(e.target, async () => {
      polls(await req('POST', '/api/admin/poll', { question: $('#pf-q').value, options: $('#pf-o').value.split('\n'), hours: Number($('#pf-h').value), multi: $('#pf-m').checked }));
      toast('Poll posted', 'ok');
    });
    $$('[data-close]', body).forEach((b) => (b.onclick = () => act(b, async () => polls(await req('POST', '/api/admin/poll/close', { id: b.dataset.close })))));
    $$('[data-pdel]', body).forEach((b) => (b.onclick = () => { if (confirm('Delete this poll and its votes?')) act(b, async () => polls(await req('POST', '/api/admin/poll/close', { id: b.dataset.pdel, delete: true }))); }));
  }

  /** The rail dot and the notices (tournament rewards, invite rewards) from the account. */
  function onAccount() {
    const u = state.account && state.account.user;
    if (!u) return;
    $('#community-dot').classList.toggle('hidden', !(u.openPolls > 0 || (u.trade && !u.trade.started)));
    const notes = (u.notices || []).filter((n) => !shown.has(n.at));
    if (notes.length) {
      notes.forEach((n) => { shown.add(n.at); toast(n.text, 'ok'); });
      api.account.request('POST', '/api/notices/seen').catch(() => {});
    }
  }
  const shown = new Set();

  window.CM = { open: () => render(), onAccount, tab: (t) => { go('community'); setTab(t); } };
})();
