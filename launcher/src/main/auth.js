// Microsoft / Minecraft sign-in via msmc. The refresh token is stored encrypted with
// Electron's safeStorage (Windows DPAPI), so it never sits on disk in plain text.
const fs = require('fs');
const { safeStorage } = require('electron');
const { Auth } = require('msmc');
const { paths } = require('./store');
const slime = require('./slimeapi');

let current = null; // { mc, profile }

function persist(token) {
  if (!token) {
    fs.rmSync(paths.accounts, { force: true });
    return;
  }
  const data = safeStorage.isEncryptionAvailable() ? safeStorage.encryptString(token) : null;
  if (data) {
    fs.mkdirSync(paths.root, { recursive: true });
    fs.writeFileSync(paths.accounts, data);
  }
}

function readSaved() {
  try {
    if (!safeStorage.isEncryptionAvailable()) return null;
    return safeStorage.decryptString(fs.readFileSync(paths.accounts));
  } catch {
    return null;
  }
}

async function finish(xbox) {
  const mc = await xbox.getMinecraft();
  if (!mc.profile) throw new Error('This Microsoft account does not own Minecraft: Java Edition.');
  persist(xbox.save());
  current = { mc, profile: mc.profile };
  // Slime account (Slimepoints, Slime+, owned cosmetics). A failure is recorded, never thrown,
  // so sign-in still works while the server is down.
  await slime.login({ accessToken: mc.mcToken });
  return publicProfile();
}

function publicProfile() {
  if (!current) return null;
  const p = current.profile;
  const skin = (p.skins || []).find((s) => s.state === 'ACTIVE') || (p.skins || [])[0];
  // Mojang hands out http:// texture links; the launcher only fetches over https
  const skinUrl = skin ? skin.url.replace(/^http:/, 'https:') : null;
  return { name: p.name, uuid: p.id, skinUrl, slim: skin ? skin.variant === 'SLIM' : false };
}

/** Puts a new skin on the Minecraft account. Returns the updated public profile. */
async function setSkin(buf, variant) {
  if (process.env.SLIME_PREVIEW && !require('electron').app.isPackaged) return null; // dev preview: no real account
  if (!current) throw new Error('Not signed in.');
  if (!current.mc.validate()) await current.mc.refresh(true);
  const profile = await require('./skins').upload(current.mc.mcToken, buf, variant);
  current.profile = { ...current.profile, ...profile };
  return publicProfile();
}

async function login() {
  const auth = new Auth('select_account');
  const xbox = await auth.launch('electron', {
    width: 520,
    height: 680,
    resizable: false,
    title: 'Sign in with Microsoft',
    backgroundColor: '#0b0f0c',
    autoHideMenuBar: true,
  });
  return finish(xbox);
}

async function restore() {
  // Dev-only UI preview without a real account (never active in a packaged build).
  if (process.env.SLIME_PREVIEW && !require('electron').app.isPackaged) {
    const name = process.env.SLIME_PREVIEW_NAME || 'SlimeDev';
    await slime.login({ devName: name });
    return { name, uuid: '00000000000000000000000000000000', skinUrl: null, slim: false };
  }
  const token = readSaved();
  if (!token) return null;
  // a hiccup right after boot (Wi-Fi not up yet) must not send a signed-in player back to the sign-in screen
  for (let attempt = 0; attempt < 3; attempt++) {
    try {
      const xbox = await new Auth().refresh(token);
      return await finish(xbox);
    } catch {
      if (attempt < 2) await new Promise((r) => setTimeout(r, 1500 * (attempt + 1)));
    }
  }
  return null;
}

function logout() {
  current = null;
  persist(null);
  slime.logout();
}

/** Fresh MCLC authorization object (refreshes the Minecraft token if it expired). */
async function launchAuth() {
  if (!current) throw new Error('Not signed in.');
  if (!current.mc.validate()) await current.mc.refresh(true);
  if (!slime.state().online) await slime.login({ accessToken: current.mc.mcToken }); // retry if it was down at sign-in
  return current.mc.mclc();
}

/** Reconnects to the Slime server (e.g. after the server URL changed). */
async function reconnectSlime() {
  if (process.env.SLIME_PREVIEW && !require('electron').app.isPackaged) {
    return slime.login({ devName: process.env.SLIME_PREVIEW_NAME || 'SlimeDev' });
  }
  if (!current) return slime.state();
  return slime.login({ accessToken: current.mc.mcToken });
}

module.exports = { login, restore, logout, launchAuth, publicProfile, reconnectSlime, setSkin };
