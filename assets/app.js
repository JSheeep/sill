'use strict';
const $ = (s) => document.querySelector(s);
const esc = (s) => String(s == null ? '' : s).replace(/[&<>"']/g, (c) => '&#' + c.charCodeAt(0) + ';');
const OVER = N.over(), NAPS = ['off', '15', '30', '60', '90', 'end'];
const FIRST = ['com.google.android.youtube.tv', 'com.nuvio.app', 'com.nuvio.tv', 'com.cbs.ott', 'com.amazon.amazonvideo.livingroom', 'com.netflix.ninja', 'org.jellyfin.androidtv', 'com.stremio.one', 'com.spotify.tv.android'];
const MAX = 6;

let st = { apps: [], shows: [], bar: [], now: {}, front: '', prev: '', sleepAt: 0, nap: 'off', twice: 'close', order: 'mine', used: {}, size: 'full', wake: 'back', keys: {}, picks: {}, last: {}, pics: 'new', ok: 'app', stay: '8', skip: '15', theme: 'show', sky: {}, ver: '', out: '' };
let mode = 'off', at = 0, row = 0, tile = 0, first = 0, read = 0; // mode: off, bar, move, list, settings, apps, play, keys, cards, warn, wake
let heroApp = '', layer = 0, wanted = '';
let ctl = 0, deck = [], choosing = '', from = 0;
let upd = '';
let zip = [], dig = 0, zipNote = '';
let grid = [], note = '', touched = false;
const pics = {}, icons = {}, banners = {}, asked = new Set();

// ---- what we know ----
const nameOf = (p) => (LOGO[p] || [])[0] || (st.apps.find((a) => a.p === p) || {}).n || p;
const has = (p) => st.apps.some((a) => a.p === p);
/** The apps chosen for the bar, in the order they are shown. */
function pinned() {
  let l = st.bar.filter(has); if (!l.length) l = FIRST.filter(has).slice(0, 4); if (!l.length) l = st.apps.slice(0, 4).map((a) => a.p);
  return st.order === 'used' && mode !== 'move' ? l.map((p, i) => [p, i]).sort((a, b) => (st.used[b[0]] || 0) - (st.used[a[0]] || 0) || a[1] - b[1]).map((x) => x[0]) : l;
}
/** Those, plus the app you are in when it isn't one of them, plus All apps. */
function barApps() { const l = pinned(); return [...l, ...(OVER && has(st.front) && !l.includes(st.front) ? [st.front] : []), 'all']; }
const same = (a, b) => a && b && a.toLowerCase().trim() === b.toLowerCase().trim();
const playing = () => (st.now && st.now.p ? st.now : null);
/** What the highlighted app is playing, and nothing if it isn't. The playback controls keep to what they control. */
function seen() {
  const n = playing(); if (mode === 'play' || mode === 'wake') return n;
  const p = walled() ? grid[tile] : barApps()[at]; return n && n.p === p ? n : (st.now && st.now.all && st.now.all[p]) || null;
}
/** The next show in an app, for looking before you switch. */
const nextIn = (p) => st.shows.find((s) => s.p === p);
/** The full-screen page follows the highlighted app: its show to continue, or else a title from its own row. */
function hero() { if (mode === 'bar' || mode === 'move' || !heroApp) heroApp = barApps()[at] || ''; return shown(heroApp); }
const shown = (p) => st.pics === 'off' ? null : nextIn(p) || (st.pics === 'last' && st.last[p]) || st.picks[p] || null;
function pos(n = playing()) { return !n || !(n.pos >= 0) ? -1 : n.pos + (n.state === 3 ? performance.now() - read : 0); }
function left(dur, p) {
  if (!(dur > 0) || p < 0) return '';
  const m = Math.round(Math.max(0, dur - p) / 60000);
  return m < 1 ? 'Under 1 min left' : m < 60 ? m + ' min left' : Math.floor(m / 60) + ' hr ' + (m % 60 ? m % 60 + ' min ' : '') + 'left';
}
const napLeft = () => st.sleepAt > Date.now() ? Math.max(1, Math.ceil((st.sleepAt - Date.now()) / 60000)) : 0;
const endName = () => /S\d+.*E\d+/.test((playing() || {}).e || '') ? 'End of episode' : 'End of video';
const napText = (m) => !m ? 'Off' : m < 60 ? m + ' min' : m % 60 ? Math.floor(m / 60) + ' hr ' + m % 60 + ' min' : m / 60 + (m === 60 ? ' hour' : ' hours');

// ---- pictures ----
function want(kind, id) { if (id && !asked.has(kind + id)) { asked.add(kind + id); kind === 'icon' ? N.icon(id) : kind === 'banner' ? N.banner(id) : N.picture(id); } }
function got(kind, id, v) { (kind === 'icon' ? icons : kind === 'banner' ? banners : pics)[id] = v; if (!v.ok && kind !== 'banner') setTimeout(() => asked.delete(kind + id), 30000); if (mode !== 'off') settle(draw); }
const file = (kind, id) => 'https://launcher.invalid/' + kind + '?id=' + encodeURIComponent(id);
/** Runs fn once nothing is moving. */
let busy = 0; const queue = new Set();
function settle(fn) { const w = busy - performance.now(); if (w <= 0) return fn(); if (!queue.has(fn)) { queue.add(fn); setTimeout(() => { queue.delete(fn); fn(); }, w + 10); } }
function mark(p, n) {
  if (p === 'all') return `<svg aria-hidden="true" width="${n}" height="${n}" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round"><path d="${G.all}"/></svg>`;
  if (LOGO[p]) return `<svg aria-hidden="true" width="${n}" height="${n}" viewBox="0 0 24 24" fill="currentColor"><path d="${LOGO[p][1]}"/></svg>`;
  want('icon', p); const i = icons[p];
  return i && i.ok ? `<img alt="" width="${n}" height="${n}" class="${i.mono ? 'mono' : ''}" style="${i.mono ? '' : 'border-radius:9px'}" src="${file('icon', p)}">` : `<svg aria-hidden="true" width="${n}" height="${n}" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9"><rect x="4" y="4" width="16" height="16" rx="4"/></svg>`;
}
const line = (d) => `<svg aria-hidden="true" width="32" height="32" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round"><path d="${d}"/></svg>`;
/** Full-screen art: the episode's own picture, or the show's when that one is too small to fill a TV. */
function sharp(s) {
  const own = pics[s.art];
  if (s.art && !own) return null;
  if (own && own.ok && own.w >= 1000 || !s.big) return own && own.ok ? s.art : '';
  want('picture', s.big); const b = pics[s.big];
  return !b ? null : b.ok ? s.big : own && own.ok ? s.art : '';
}
function tint() {
  if (st.theme === 'dark') return 'linear-gradient(90deg,#161617,#1f1f21)';
  if (st.theme === 'light') return 'linear-gradient(90deg,#f7f7f8,#ececef)';
  if (st.theme === 'app') {
    const l = barApps(), p = walled() ? grid[tile] : (mode === 'bar' || mode === 'move') && l[at] !== 'all' ? l[at] : (playing() || {}).p || (OVER ? st.front : heroApp === 'all' ? '' : heroApp);
    if (p) want('icon', p); return blend(p && icons[p] ? icons[p].tint : -1);
  }
  const n = seen(), s = n ? st.shows.find((x) => same(x.n, n.n)) : OVER ? null : hero(), over = barApps()[at], ok = (t) => t > 0;
  let t = -1;
  if (n && ok(n.tint)) t = n.tint;
  for (const u of [n && n.art, s && s.art]) if (!ok(t) && u) { want('picture', u); if (pics[u]) t = pics[u].tint; }
  const p = (n || s || {}).p || (OVER ? (over && over !== 'all' ? over : st.front) : heroApp === 'all' ? (walled() ? grid[tile] : '') : heroApp); if (!ok(t) && p) { want('icon', p); if (icons[p]) t = icons[p].tint; }
  return blend(t);
}
/** Light rising from behind the bar in the app's colour, or the logo's blue if it has none. */
function glow(t) {
  const c = t > 0 ? [t >> 16 & 255, t >> 8 & 255, t & 255] : [74, 125, 255], k = 235 / Math.max(...c), m = c.map((v) => Math.round(v * k)), hot = m.map((v) => Math.round(v + (255 - v) * .4));
  return `radial-gradient(ellipse 680px 470px at 50% 572px,rgba(${hot},.62),rgba(${m},.28) 42%,rgba(${m},0)),linear-gradient(#121317,#1f2128)`;
}
/** From nearly black to the colour. */
function blend(t) {
  const c = t > 0 ? [t >> 16 & 255, t >> 8 & 255, t & 255] : [62, 62, 68], mix = (a) => 'rgb(' + c.map((v, i) => Math.round([22, 22, 23][i] + (v - [22, 22, 23][i]) * a)) + ')';
  return `linear-gradient(90deg,${mix(.25)},${mix(.95)})`;
}

// ---- updates ----
const updText = () => upd.startsWith('new ') ? 'Install ' + upd.slice(4) : { checking: 'Checking', loading: 'Downloading', installing: 'Installing', ask: 'Waiting for your OK', same: st.ver + ' is the newest', offline: "Couldn't reach GitHub", failed: "Didn't work. Try again.", stopped: 'Not installed' }[upd] || 'You have ' + st.ver;
function updated(s) { if (s === 'installing' && upd === 'ask') return; upd = s; if (s === 'ask' && OVER) return leave(); if (mode === 'settings') { rest(60000); settle(draw); } }

// ---- weather ----
const SKY = {
  sun: 'M12 8a4 4 0 1 0 0 8a4 4 0 1 0 0-8z M12 2.500v2 M12 19.500v2 M2.500 12h2 M19.500 12h2 M5.300 5.300l1.400 1.400 M17.300 17.300l1.400 1.400 M18.700 5.300l-1.400 1.400 M6.700 17.300l-1.400 1.400',
  moon: 'M20 14.500A8.500 8.500 0 1 1 9.500 4a7 7 0 0 0 10.500 10.500z',
  part: 'M9 4.500v-2 M4.400 6.400L3 5 M2.500 11h2 M13.600 6.400L15 5 M5.500 12.500A4 4 0 1 1 12.700 9.500 M8.500 20h8.500a3.800 3.800 0 0 0 .3-7.600a5.200 5.200 0 0 0-10 1.200A3.300 3.300 0 0 0 8.500 20z',
  cloud: 'M7 18.500h10.500a4.200 4.200 0 0 0 .4-8.400a6 6 0 0 0-11.500 1.400A3.600 3.600 0 0 0 7 18.500z',
  fog: 'M7 14h10.500a3.700 3.700 0 0 0 .4-7.400a5.600 5.600 0 0 0-10.800 1A3.300 3.300 0 0 0 7 14z M4 17.500h16 M7 21h10',
  rain: 'M7 14.500h10.500a3.700 3.700 0 0 0 .4-7.400a5.600 5.600 0 0 0-10.800 1A3.300 3.300 0 0 0 7 14.500z M8.500 18l-1 3 M12.500 18l-1 3 M16.500 18l-1 3',
  snow: 'M7 14.500h10.500a3.700 3.700 0 0 0 .4-7.400a5.600 5.600 0 0 0-10.800 1A3.300 3.300 0 0 0 7 14.500z M8 18.500h.01 M12 18.500h.01 M16 18.500h.01 M10 21.500h.01 M14 21.500h.01',
  storm: 'M7 14.500h10.500a3.700 3.700 0 0 0 .4-7.400a5.600 5.600 0 0 0-10.800 1A3.300 3.300 0 0 0 7 14.500z M12.500 13l-2.500 4.500h4L11.500 22',
};
/** From the weather service's standard codes. */
function skyIcon(c, day) {
  return c <= 1 ? (day ? 'sun' : 'moon') : c === 2 ? (day ? 'part' : 'cloud') : c <= 3 ? 'cloud' : c <= 48 ? 'fog' : c >= 95 ? 'storm' : (c >= 71 && c <= 77) || c === 85 || c === 86 ? 'snow' : 'rain';
}
/** Only on the home page, and never more than two hours old. */
const skyNow = () => (!OVER && typeof st.sky.t === 'number' && Math.abs(Date.now() - st.sky.at) < 7200000 ? st.sky : null);
/** The TV's answer. */
function sky(bad, s) {
  if (!bad) st.sky = s;
  if (mode === 'zip' && zipNote === 'Looking it up') { if (bad) zipNote = bad === 'none' ? 'No town found for that zip code' : "Couldn't reach the weather service. Try again."; else { toWeather(); return; } }
  if (mode !== 'off') settle(draw);
}
const toWeather = () => { mode = 'settings'; row = rows().findIndex((x) => x.n === 'Weather'); draw(); };
const zipEnds = () => ['Save', ...(st.sky.zip ? ['Turn off'] : [])];
function zipKey(k, keep) {
  const last = 4 + zipEnds().length;
  if (k === 'back') return toWeather();
  if (k === 'left') dig = keep(dig - 1, last); else if (k === 'right') dig = keep(dig + 1, last);
  else if (dig < 5 && (k === 'up' || k === 'down')) { zip[dig] = (zip[dig] + (k === 'up' ? 1 : 9)) % 10; zipNote = ''; }
  else if (k === 'ok' && dig < 5) dig++;
  else if (k === 'ok' && dig === 5) { if (zipNote !== 'Looking it up') { zipNote = 'Looking it up'; N.weather(zip.join('')); } }
  else if (k === 'ok') { st.sky = {}; N.weather(''); return toWeather(); }
  draw();
}

// ---- rows ----
function rows() {
  if (mode === 'settings') return [
    { n: 'Apps on the bar', r: pinned().length + ' chosen', d: G.all, go: () => openApps() },
    { n: 'Order of apps', r: st.order === 'used' ? 'Most used first' : 'Your order', d: 'M7 4v16 M3.500 16.500L7 20l3.500-3.500 M14 6h7 M14 12h5 M14 18h3', go: () => { st.order = st.order === 'used' ? 'mine' : 'used'; N.set('order', st.order); start(); draw(); } },
    { n: 'Bar size', r: st.size === 'small' ? 'Small' : 'Full', d: 'M3 9h18v6H3z', go: () => { st.size = st.size === 'small' ? 'full' : 'small'; N.set('size', st.size); draw(); } },
    { n: 'Bar color', r: { show: "Matches what's on", app: 'App color', dark: 'Dark', light: 'Light' }[st.theme], d: 'M12 4a8 8 0 1 0 0 16a8 8 0 1 0 0-16z M12 4v16 M12 8l5-2 M12 12h8 M12 16l5 2', go: () => { st.theme = { show: 'app', app: 'dark', dark: 'light', light: 'show' }[st.theme]; N.set('theme', st.theme); draw(); } },
    { n: 'Bar stays for', r: st.stay === '0' ? 'Until you close it' : st.stay + ' seconds', d: 'M12 4a8 8 0 1 0 0 16a8 8 0 1 0 0-16z M12 8v4l3 2', go: () => { st.stay = { 5: '8', 8: '15', 15: '0', 0: '5' }[st.stay]; N.set('stay', st.stay); rest(); draw(); } },
    { n: 'Press Home twice', r: st.twice === 'swap' ? 'Switch to last app' : 'Close the bar', d: 'M4 11l8-7 8 7v9h-5v-6H9v6H4z', go: () => { st.twice = st.twice === 'swap' ? 'close' : 'swap'; N.set('twice', st.twice); draw(); } },
    { n: 'Home page pictures', r: { new: 'New each time', last: 'What you watched last', same: 'Keep the same', off: 'Off' }[st.pics], d: 'M4 5h16v14H4z M4 16l5-5 4 4 3-3 4 4 M15.500 9h.01', go: () => { st.pics = { new: 'last', last: 'same', same: 'off', off: 'new' }[st.pics]; N.set('pics', st.pics); draw(); } },
    { n: 'OK on the home page', r: st.ok === 'all' ? 'Plays what is shown' : 'Opens the app', d: 'M8 5l11 7-11 7z', go: () => { st.ok = st.ok === 'all' ? 'app' : 'all'; N.set('ok', st.ok); draw(); } },
    { n: 'Skip length', r: st.skip === 'mix' ? 'Back 10, forward 30' : st.skip + ' seconds each way', d: 'M5 6l6 6-6 6 M13 6l6 6-6 6', go: () => { st.skip = { mix: '10', 10: '15', 15: '30', 30: 'mix' }[st.skip]; N.set('skip', st.skip); draw(); } },
    { n: 'Remote buttons', r: (Object.keys(st.keys).filter((k) => st.keys[k]).length || 'None') + ' set', d: 'M9 3h6v18H9z M12 7h.01 M12 11h.01 M12 15h.01', go: () => { mode = 'keys'; row = 0; from = 0; draw(); } },
    { n: 'When the TV turns on', r: st.wake === 'back' ? 'Back to your last app' : 'Stay where it is', d: 'M12 4v8 M7 6.500a8 8 0 1 0 10 0', go: () => { st.wake = st.wake === 'back' ? 'stay' : 'back'; N.set('wake', st.wake); draw(); } },
    { n: 'Weather', r: st.sky.zip ? st.sky.place : 'Off', d: SKY.part, go: () => { mode = 'zip'; zip = (st.sky.zip || '00000').split('').map(Number); dig = 0; zipNote = ''; draw(); } },
    { n: 'TV settings', r: '', d: G.gear, go: () => off(() => N.tv()) },
    { n: 'Google TV home', r: '', d: 'M4 6h16v11H4z M9 20h6', go: () => off(() => N.google()) },
    { n: 'Update Sill', r: updText(), d: 'M12 4v11 M7.500 10.500L12 15l4.500-4.500 M5 20h14', go: () => { if (['checking', 'loading', 'installing'].includes(upd)) return; if (upd.startsWith('new ')) { upd = 'loading'; N.update(); } else { upd = 'checking'; N.check(); } draw(); } }];
  if (mode === 'keys') return Object.keys(st.keys).map((k) => ({ n: keyName(k), key: +k >= 297 && +k <= 300 ? k - 296 : '•', r: jobName(st.keys[k]), job: st.keys[k], go: () => choose(k) }));
  const nap = napLeft();
  return [
    { n: 'Sound', r: st.out, d: G.sound, go: () => off(() => N.sound()) },
    { n: 'Sleep timer', r: !nap ? 'Off' : st.nap === 'end' ? endName() : napText(nap) + ' left', d: G.sleep, go: () => {
      const n = playing(), l = NAPS.filter((x) => x !== 'end' || (n && n.dur >= 180000)), k = l[nap ? (l.indexOf(st.nap) + 1) % l.length : 1];
      N.nap(k); st.nap = k; st.sleepAt = k === 'off' ? 0 : Date.now() + (k === 'end' ? Math.max(61000, n.dur - pos()) : k * 60000); draw();
    } },
    { n: 'Settings', r: '', d: G.gear, go: () => { mode = 'settings'; row = 0; from = 0; draw(); } }];
}

// ---- remote buttons ----
const jump = (back) => st.skip === 'mix' ? (back ? 10 : 30) : +st.skip;
/** A ring with an arrowhead and the number of seconds inside. */
const skipIcon = (back) => `<svg width="32" height="32" viewBox="0 0 24 24" fill="none" style="overflow:visible"><g class="ring2"><g${back ? ' transform="matrix(-1 0 0 1 24 0)"' : ''}><path d="M20.6 13A8.600 8.600 0 1 1 12 4.400h1" stroke="currentColor" stroke-width="1.800" stroke-linecap="round"/><path d="M12.600 1.300l4.300 3.100-4.300 3.100z" fill="currentColor" stroke="currentColor" stroke-width=".8" stroke-linejoin="round"/></g></g><text x="12" y="16.400" text-anchor="middle" font-size="9.600" font-weight="700" letter-spacing="-.3" fill="currentColor">${jump(back)}</text></svg>`;
const jobIcon = (j) => j === '#back' ? skipIcon(1) : j === '#forward' ? skipIcon(0) : line(JOB_ICON[j]);
const JOB_ICON = { '#none': 'M12 4a8 8 0 1 0 0 16a8 8 0 1 0 0-16z M6.500 6.500l11 11', '#toggle': 'M8 5v14 M16 5v14', '#next': 'M6 5l9 7-9 7z M18 5v14', '#swap': 'M4 8h14l-4-4 M20 16H6l4 4' };
const JOBS = { '#none': 'Leave it alone', get '#back'() { return `Back ${jump(1)} sec`; }, get '#forward'() { return `Forward ${jump(0)} sec`; }, '#toggle': 'Pause or play', '#next': 'Next episode', '#swap': 'Swap to last app' };
const jobName = (j) => !j ? JOBS['#none'] : JOBS[j] || nameOf(j);
const names = {};
function keyName(k) { const n = +k; return n >= 297 && n <= 300 ? 'App button ' + (n - 296) : n >= 289 && n <= 296 ? 'Video button ' + (n - 288) : names[k] || { 165: 'Info', 172: 'Guide', 174: 'Bookmark', 175: 'Captions', 176: 'Settings', 178: 'Input', 284: 'Apps' }[n] || 'Button ' + k; }
/** The TV saw a spare button being pressed while this list was open. */
function learned(code, raw) {
  if (mode !== 'keys') return;
  const k = String(code); if (!names[k]) { const t = raw.replace('KEYCODE_', '').replace(/_/g, ' ').toLowerCase(); if (keyName(k).startsWith('Button ')) names[k] = t[0].toUpperCase() + t.slice(1); }
  if (!(k in st.keys)) { st.keys = { ...st.keys, [k]: '' }; N.set('keys', JSON.stringify(st.keys)); }
  row = Object.keys(st.keys).indexOf(k); rest(); draw();
}
function choose(k) { choosing = k; openApps(); const i = grid.indexOf(st.keys[k] || '#none'); tile = Math.max(0, i); draw(); }

// ---- playback ----
const can = (bit) => ((playing() || {}).act & bit) !== 0;
function controls() {
  const n = playing() || {}, seek = can(256) && n.dur > 0, show = /S\d+.*E\d+/.test(n.e || '');
  return [seek && { id: 'start', n: 'Start over', d: 'M18 5l-9 7 9 7z M6 5v14' }, seek && { id: 'back', n: `Back ${jump(1)} seconds`, svg: skipIcon(1) },
    { id: 'toggle', n: n.state === 2 ? 'Play' : 'Pause', d: n.state === 2 ? 'M8 5l11 7-11 7z' : 'M8 5v14 M16 5v14' }, seek && { id: 'forward', n: `Forward ${jump(0)} seconds`, svg: skipIcon(0) }, can(32) && { id: 'next', n: show ? 'Next episode' : 'Next', d: 'M6 5l9 7-9 7z M18 5v14' }].filter(Boolean);
}
function press(id) {
  const n = playing(); if (!n) return;
  N.control(id);
  // Show the change now; the app's own answer follows.
  const p = pos(); read = performance.now(); if (p >= 0) n.pos = p;
  if (id === 'toggle') n.state = n.state === 2 ? 3 : 2; if (id === 'start') n.pos = 0;
  if (id === 'back') n.pos = Math.max(0, p - jump(1) * 1000); if (id === 'forward') n.pos = Math.min(n.dur - 3000, p + jump(0) * 1000);
  hush = performance.now() + 1500; draw();
  // The ring turns the way you skipped.
  const r = (id === 'back' || id === 'forward') && $('.app.on .ring2'); if (r) r.animate([{ transform: 'rotate(0)' }, { transform: `rotate(${id === 'back' ? -50 : 50}deg)` }, { transform: 'rotate(0)' }], { duration: 340, easing: 'cubic-bezier(.2,.8,.2,1)' });
}
let hush = 0, fell = 0; // fell: when holding Down last ran off a list, so it doesn't run on into playback
// ---- scrubbing: Up from the buttons, then Left and Right. Holding goes faster the longer you hold. ----
let onLine = false, upAt = 0, aim = null, run = 0, lastMove = 0, landing = 0;
const canScrub = () => { const n = playing(); return !!n && can(256) && n.dur > 0 && pos() >= 0; };
function line0(on) { onLine = on; upAt = performance.now(); aim = null; clearTimeout(landing); }
function scrub(back) {
  const n = playing(), t = performance.now(); run = t - lastMove < 180 ? run + 1 : 0; lastMove = t;
  const tap = jump(back) * 1000, far = run < 3 ? tap : run < 9 ? 30000 : run < 20 ? 60000 : 120000, step = Math.min(far, Math.max(tap, n.dur / 40));
  aim = Math.min(Math.max(0, n.dur - 3000), Math.max(0, (aim == null ? pos() : aim) + (back ? -step : step)));
  clearTimeout(landing); landing = setTimeout(land, 900); draw();
}
/** Goes there: on OK, or once you have stopped moving. */
function land() {
  clearTimeout(landing); const n = playing(), to = aim; aim = null; if (!n || to == null || mode !== 'play') return;
  N.seek(Math.round(to)); read = performance.now(); n.pos = to; hush = performance.now() + 2000; draw();
}
const stamp = (ms) => { const s = Math.max(0, Math.round(ms / 1000)), h = Math.floor(s / 3600), m = Math.floor(s / 60) % 60; return (h ? h + ':' + String(m).padStart(2, '0') : m) + ':' + String(s % 60).padStart(2, '0'); };

// ---- drawing ----
const html = (el, s) => { if (el._s === s) return false; el._s = s; el.innerHTML = s; return true; };
const text = (el, s) => { if (el.textContent !== s) el.textContent = s; };
const move = (el, x, y, sx) => { const t = `translate(${x}px,${y}px)` + (sx == null ? '' : ` scaleX(${sx})`); if (el._t !== t) { el._t = t; el.style.transform = t; } };
const quick = (ms) => { busy = Math.max(busy, performance.now() + ms); };

/** OK opens the app, unless the setting says to play what is on the home page. */
const plays = (p) => { const s = OVER || st.ok !== 'all' ? null : shown(p); return s && s.u ? s : null; };
let widths = [], tinted = '';
const small = () => st.size === 'small' && (mode === 'bar' || mode === 'move' || walled());
function drawApps(sub) {
  const play = mode === 'play', list = play ? controls() : barApps();
  const h = play ? list.map((c) => `<div class="app ctl" aria-label="${c.n}">${c.svg ? c.svg.replace(/"32"/g, '"54"').replace('style="', 'style="margin:-5px;flex:none;') : line(c.d).replace(/"32"/g, '"44"')}</div>`).join('')
    : list.map((p) => `<div class="app">${mark(p, 36)}<span class="cut">${p === 'all' ? 'All apps' : esc(nameOf(p))}</span></div>`).join('');
  const home = small() ? $('#slim') : $('#low'); if ($('#apps').parentNode !== home) home.appendChild($('#apps'));
  if (html($('#marks'), h) && !play) widths = [...$('#marks').children].map((e) => e.lastChild.offsetWidth);
  if (play) ctl = Math.min(ctl, list.length - 1);
  const on = play ? (onLine ? -1 : ctl) : sub || walled() ? -1 : at, wide = (i) => play ? 68 : 20 + 36 + 14 + widths[i] + 26, gap = play ? 26 : 8;
  let x = play ? Math.round((1080 - list.length * 68 - (list.length - 1) * gap) / 2) : 0;
  [...$('#marks').children].forEach((e, i) => {
    e.classList.toggle('on', i === on); move(e, x + (play ? 12 : i === on ? 20 : 16), 0);
    if (i === on) { const w = wide(i), [l, m, r] = $('#pill').children; move(l, x, 0); move(m, x + 33, 0, (w - 66) / 100); move(r, x + w - 68, 0); }
    x += (i === on ? wide(i) : 68) + gap;
  });
  $('#pill').classList.toggle('on', on >= 0);
  // All the room beside the apps, as they are now.
  const room = 1120 - 20 - x - 16 - 32;
  if (small()) { text($('#slim p'), slimText()); const w = 8 + (list.length - 1) * 76 + Math.max(...list.map((_, i) => wide(i))) + 16 + $('#slim p').offsetWidth + 28; $('#slim').style.width = w + 'px'; $('#slim').style.left = Math.round((1280 - w) / 2) + 'px'; }
  if ($('#side')._w !== room) { $('#side')._w = room; $('#side').style.maxWidth = room + 'px'; }
}
const late = () => (skyNow() ? skyNow().t + '°  ·  ' : '') + clock();
function slimText() {
  const n = seen(), p = pos(n);
  if (mode === 'move') return 'Moving'; if (walled()) return note || nameOf(grid[tile]);
  return n ? [n.state === 2 ? 'Paused' : '', left(n.dur, p)].filter(Boolean).join(' · ') || late() : late();
}
/** Hold Home: the last apps, side by side. */
function drawDeck() {
  $('#cards').classList.toggle('on', mode === 'cards'); if (mode !== 'cards') return;
  html($('#deck'), deck.map((c) => {
    const s = nextIn(c.p), art = c.art || (s && (!c.n || same(s.n, c.n)) ? s.art : ''), d = c.dur || (s ? s.dur : 0), p = c.dur ? c.pos : s ? s.pos : 0;
    if (art) want('picture', art); want('icon', c.p);
    const t = icons[c.p] && icons[c.p].tint > 0 ? icons[c.p].tint : 0x3a3a40, ok = art && pics[art] && pics[art].ok;
    return `<div class="card"><div class="ring"></div><div class="art" style="background:rgb(${t >> 16 & 255},${t >> 8 & 255},${t & 255})">${ok ? `<img alt="" src="${file('mid', art)}">` : mark(c.p, 96)}${d > 0 && p > 0 ? `<i style="width:${Math.min(100, p / d * 100).toFixed(1)}%"></i>` : ''}</div><div class="cap">${mark(c.p, 34)}<span class="cut">${esc(c.n || (s && s.n) || nameOf(c.p))}</span></div><p class="cut">${esc(left(d, p) || (c.n || (s && s.n) ? nameOf(c.p) : ''))}</p></div>`;
  }).join(''));
  [...$('#deck').children].forEach((e, i) => { const o = i - at; e.classList.toggle('on', !o); e.style.opacity = Math.abs(o) > 1 ? 0 : o ? .6 : 1; const t = `translate(${o * 410}px,${o ? -8 : 0}px) scale(${o ? .68 : 1})`; if (e._t !== t) { e._t = t; e.style.transform = t; } });
}
function drawPanel() {
  let h;
  if (mode === 'play') {
    html($('#inner'), '<div id="play"><div><span class="cut" id="p1"></span><span id="p2"></span></div><div id="track" style="display:block"><div id="fill"></div></div><div class="t"><span id="p3"></span><span id="p4"></span></div><div id="knob"></div><div id="aim"></div></div>');
    return (playing() || {}).dur > 0 ? 152 : 82;
  }
  if (mode === 'apps') {
    const on = pinned(), at4 = Math.floor(tile / 4);
    if (at4 < first) first = at4; if (at4 > first + 3) first = at4 - 3;
    html($('#inner'), `<p class="note"></p><div id="grid"><div id="hl" style="width:268.5px;height:84px"></div><div id="roll">` + grid.map((p) => `<div class="tile">${JOBS[p] ? jobIcon(p).replace(/32/g, '34') : mark(p, 34)}<span class="cut">${JOBS[p] || esc(nameOf(p))}</span>${!choosing && on.includes(p) ? '<i></i>' : ''}</div>`).join('') + '</div></div>');
    text($('.note'), choosing ? 'What should ' + keyName(choosing) + ' do?' : note || 'Hold OK to add an app to the bar or take it off');
    move($('#roll'), 0, -84 * first); move($('#hl'), tile % 4 * 274.5, (at4 - first) * 84); h = 400;
  } else if (mode === 'zip') {
    html($('#inner'), '<p class="note"></p><div id="zip">' + zip.map((d, i) => `<span class="dig${i === dig ? ' on' : ''}">${d}</span>`).join('') + zipEnds().map((t, i) => `<span class="end${i + 5 === dig ? ' on' : ''}">${t}</span>`).join('') + '</div>');
    text($('.note'), zipNote || 'Your zip code. Up and Down change a number, OK moves on.'); h = 172;
  } else {
    const r = rows(); row = Math.min(row, r.length - 1);
    const tall = Math.min(386, r.length * 70);
    if (row < from) from = row; if (row > from + 4) from = row - 4; from = Math.max(0, Math.min(from, r.length - 5));
    if (mode === 'keys') { html($('#inner'), `<p class="note"></p><div id="win"><div id="hl" style="width:1092px;height:70px"></div><div id="list"></div></div>`); }
    if (mode === 'keys' && !r.length) { text($('.note'), 'Press an app button on the remote to give it a job'); $('#win').style.height = '0px'; return 74; }
    if (mode === 'keys') text($('.note'), 'Press another button to add it, or OK to change this one');
    const body = r.map((x) => {
      let pic = x.key ? `<span class="key">${x.key}</span>` : x.d ? line(x.d) : '';
      return `<div class="row"><div class="pic">${pic}</div><span class="n cut">${esc(x.n)}</span><span class="r cut">${x.job && !JOBS[x.job] ? mark(x.job, 28) : ''}${esc(x.r)}</span></div>`;
    }).join('');
    if (mode === 'keys') html($('#list'), body); else html($('#inner'), '<div id="win"><div id="hl" style="width:1092px;height:70px"></div><div id="list">' + body + '</div></div>');
    const y = Math.min(from * 70, Math.max(0, r.length * 70 - tall)); $('#win').style.height = tall + 'px'; move($('#list'), 0, -y); [...$('#inner').querySelectorAll('.row')].forEach((e, i) => e.classList.toggle('sel', i === row)); move($('#hl'), 0, row * 70 - y); h = Math.min(400, tall + 24 + (mode === 'keys' ? 50 : 0));
  }
  return h;
}
/** Fades from the colour on screen to the next one. */
function wash() {
  const w = [...document.querySelectorAll('.wash')], old = $('#low').style.background; if (!old || $('#bar').classList.contains('still')) return;
  w.forEach((e) => { e.classList.remove('go'); e.style.background = old; e.style.opacity = 1; }); void $('#low').offsetWidth;
  w.forEach((e) => { e.classList.add('go'); e.style.opacity = 0; });
}
/** On the home page, All apps fills the screen instead of opening a panel. */
const walled = () => !OVER && mode === 'apps' && !choosing;
function drawWall(sub) {
  const inside = walled(), on = inside || (!sub && heroApp === 'all' && st.pics !== 'off'), w = $('#wall');
  w.classList.toggle('on', on); w.classList.toggle('in', inside); if (!on) return;
  const list = inside ? grid : inOrder(), mine = pinned();
  html($('#bricks'), list.map((p) => {
    want('banner', p); const b = banners[p]; if (b && !b.ok) want('icon', p);
    const t = icons[p] && icons[p].tint > 0 ? icons[p].tint : 0x33333a, dot = mine.includes(p) ? '<i></i>' : '';
    return b && b.ok ? `<div class="brick"><img class="b" alt="" src="${file('banner', p)}">${dot}</div>` : `<div class="brick" style="background:rgb(${t >> 16 & 255},${t >> 8 & 255},${t & 255})">${mark(p, 48)}<span class="cut">${esc(nameOf(p))}</span>${dot}</div>`;
  }).join(''));
  if (!inside) { move($('#bricks'), 0, 0); return; }
  const line = Math.floor(tile / 5); if (line < first) first = line; if (line > first + 2) first = line - 2;
  move($('#bricks'), 0, -137 * first); move($('#ring'), tile % 5 * 228, (line - first) * 137);
}
/** The full-screen page: words at once, the picture as soon as it is ready. */
function drawHero(sub) {
  drawWall(sub);
  const s = hero(), app = heroApp === 'all' || st.pics === 'off' ? '' : heroApp, b = $('#next b'), was = b.textContent;
  $('#next').style.opacity = sub || !app ? 0 : 1;
  if (!app) $('#stage').classList.remove('quiet');
  if (app) {
    text(b, s ? s.n : nameOf(app)); 
    const words = !!s && (/ytimg/.test(s.art || '') || app.includes('youtube')) && !nextIn(app);
    $('#stage').classList.toggle('quiet', words); const len = b.textContent.length; $('#next').classList.toggle('long', len > 34 && len <= 62); $('#next').classList.toggle('longer', len > 62);
    text($('#next p'), !s ? '' : [s.s && s.x ? 'S' + s.s + ' E' + s.x : '', s.e, s.pos > 0 ? left(s.dur, s.pos) : '', s.pick || !nextIn(app) ? 'On ' + nameOf(app) : ''].filter(Boolean).join('  ·  '));
    if (was && was !== b.textContent && !calm()) $('#next').animate([{ opacity: 0 }, { opacity: 1 }], 220);
  }
  if (s && s.art) want('picture', s.art);
  const u = s && s.art ? sharp(s) : '';
  if (u) paint(u); else if (u === '' || !s) paint('');
  if (!u && app) { want('icon', app); $('#plain').style.background = glow(icons[app] ? icons[app].tint : -1); html($('#plain'), mark(app, 320)); }
  $('#plain').classList.toggle('on', !!app && u === '');
  // Get the neighbours ready, so moving along the bar never waits.
  if (s && u) for (const p of barApps()) { const x = shown(p); if (x && x.art) { want('picture', x.art); sharp(x); } }
}
const calm = () => matchMedia('(prefers-reduced-motion: reduce)').matches;
/** Fades from one picture to the next, never showing a half-loaded one. */
function paint(u) {
  if (u === wanted) return; wanted = u;
  const l = document.querySelectorAll('.art');
  if (!u) { l.forEach((e) => e.classList.remove('on')); return; }
  const next = l[layer ^ 1], show = () => { if (wanted !== u) return; layer ^= 1; l[layer].classList.add('on'); l[layer ^ 1].classList.remove('on'); };
  next.src = file('full', u); next.decode().then(show, () => { if (wanted === u) wanted = ''; });
}
let up = false, learning = false;
/** Which of the two bars is on screen, if any. */
function place2() { const s = small(), show = up && mode !== 'cards'; $('#bar').classList.toggle('on', show && !s); $('#slim').classList.toggle('on', show && s); }
function draw() {
  const sub = ['list', 'settings', 'apps', 'play', 'keys', 'zip'].includes(mode) && !walled(), c = tint();
  document.body.classList.toggle('light', st.theme === 'light');
  drawApps(sub);
  $('#bar').classList.toggle('warn', ['warn', 'thanks', 'wake'].includes(mode));
  if (c !== tinted) { tinted = c; wash(); $('#sheet').style.background = c; $('#low').style.background = c; $('#slim').style.background = c; }
  move($('#sheet'), 0, 400 - (sub ? drawPanel() : 0));
  $('#bar').classList.toggle('sub', sub); $('#bar').classList.toggle('wake', mode === 'wake'); drawDeck(); place2();
  const l = mode === 'keys'; if (l !== learning) { learning = l; N.learn(l); }
  if (!OVER) {
drawHero(sub);
  }
  tick();
}
const clock = (ahead) => new Date(Date.now() + (ahead || 0)).toLocaleTimeString('en-US', { hour: 'numeric', minute: '2-digit', hour12: !st.h24 }).replace(/ [AP]M/, '');
let full = '';
const title = (t) => { full = t; };
/** One line if the title fits, else two smaller ones, else smaller again, and only then a "…". Measured when something changes. */
function twoLines() {
  const b = $('#now b'), c = $('#now').classList, key = [full, $('#side').style.maxWidth, $('#nap').textContent, $('#nap').className, $('#clock').textContent, $('#sky').textContent].join('|');
  if (b._k === key) return;
  b.textContent = full; c.remove('two', 'tiny'); if (!b.offsetWidth) return; b._k = key;
  if (b.scrollWidth <= b.clientWidth + 1) return;
  const over = () => b.scrollHeight > b.clientHeight + 1 || b.scrollWidth > b.clientWidth + 1;
  c.add('two'); if (!over()) return; c.add('tiny');
  for (let w = full.split(' '); over() && w.length > 1;) { w.pop(); b.textContent = w.join(' ').replace(/[\s,.:;|–-]+$/, '') + '…'; }
}
function tick() {
  const n = seen(), p = pos(n);
  const e = mode === 'play' && n;
  if (e) {
    const at0 = aim == null ? p : aim, f = n.dur > 0 && at0 >= 0 ? Math.min(1, at0 / n.dur) : 0;
    $('#play').classList.toggle('line', onLine); $('#play').classList.toggle('aiming', aim != null);
    if (aim != null) { text($('#aim'), stamp(aim)); $('#aim').style.transform = `translateX(${Math.round(Math.min(936, Math.max(0, 1056 * f - 60)))}px)`; }
    text($('#p1'), n.n || nameOf(n.p)); $('#p1').classList.toggle('long', $('#p1').textContent.length > 48); $('#p1').classList.toggle('longer', $('#p1').textContent.length > 66); text($('#p2'), n.dur > 0 && p >= 0 ? (n.state === 2 ? 'Paused' : 'Ends at ' + clock(n.dur - at0)) : n.state === 2 ? 'Paused' : '');
    $('#fill').style.transform = `scaleX(${f})`; $('#knob').style.transform = `translateX(${1056 * f}px)`; text($('#p3'), stamp(at0)); text($('#p4'), '-' + stamp(n.dur - at0));
  }
  if (small()) text($('#slim p'), slimText());
  const moving = mode === 'move';
  $('#now').style.display = (n || moving) && !e ? '' : 'none';
  const w = walled() && grid[tile]; if (w) $('#now').style.display = '';
  if (w) { title(nameOf(w)); text($('#now p'), note || (pinned().includes(w) ? 'Hold OK to take it off the bar' : 'Hold OK to add it to the bar')); }
  else if (moving) { title('Moving ' + nameOf(barApps()[at])); text($('#now p'), 'Left or Right, then OK'); }
  else if (n) { title(n.n || nameOf(n.p)); text($('#now p'), [n.state === 2 ? 'Paused' : '', left(n.dur, p) || (n.state === 2 ? '' : n.e || 'Playing')].filter(Boolean).join(' · ')); }
  const [d, q] = n ? [n.dur, p] : [0, 0];
  $('#prog').style.opacity = e ? 0 : '';
  $('#prog').style.transform = `scaleX(${d > 0 && q >= 0 ? Math.min(1, q / d) : 0})`;
  const nap = napLeft(); $('#nap').classList.toggle('on', !!nap);
  if (nap) html($('#nap'), line(G.sleep).replace(/32/g, '28') + `<span>${st.nap === 'end' ? 'At the end' : napText(nap)}</span>`);
  const w8 = skyNow(); $('#sky').classList.toggle('on', !!w8); if (w8) html($('#sky'), line(SKY[skyIcon(w8.code, w8.day)]) + `<span>${w8.t}°</span>`);
  text($('#clock'), clock());
  twoLines();
}

// ---- opening and closing ----
function load() { try { st = { ...st, ...JSON.parse(N.state()) }; read = performance.now(); } catch (e) { console.log('state ' + e); } }
let closing = 0;
/** Notes how smooth an animation really was on this TV. */
function watch(what, ms, pressed) {
  const t0 = performance.now(), wait = pressed ? Date.now() - pressed : 0; let last = t0, n = 0, worst = 0, firstFrame = 0;
  const f = (t) => { const d = t - last; last = t; if (n++) worst = Math.max(worst, d); else firstFrame = performance.now() - t0; if (t - t0 < ms) requestAnimationFrame(f); else N.log(`MOTION ${what}: ${n} frames in ${Math.round(t - t0)} ms, longest ${Math.round(worst)} ms` + (pressed ? `, started ${Math.round(wait + firstFrame)} ms after the press` : '')); };
  requestAnimationFrame(f);
}
function start() { const p = (st.shows[0] || {}).p, l = barApps(), i = l.indexOf(OVER ? st.front : p); at = i >= 0 ? i : Math.max(0, OVER ? l.indexOf(st.prev) : 0); }
/** Over an app, everything needed comes with the call, so it can move at once. */
function show(now) {
  clearTimeout(closing); if (!OVER) N.refresh(); if (now) { st = { ...st, ...now }; read = performance.now(); } else load();
  mode = 'bar'; row = 0; first = 0; touched = false; note = ''; start(); rest();
  const both = [$('#bar'), $('#slim')], was = up; both.forEach((e) => e.classList.add('still')); draw(); void $('#bar').offsetWidth;
  const on = () => { if (mode === 'off' || up) return; both.forEach((e) => e.classList.remove('still')); void $('#bar').offsetWidth; up = true; place2(); if (!['warn', 'cards', 'wake'].includes(mode)) $('#dim').classList.add('on'); quick(340); watch('open', 320, now && now.t); };
  was ? both.forEach((e) => e.classList.remove('still')) : (requestAnimationFrame(() => requestAnimationFrame(on)), setTimeout(on, 120));
}
function fresh() { settle(() => { const was = barApps()[at]; const keepNow = st.now; load(); if (mode === 'wake') st.now = keepNow; const i = barApps().indexOf(was); if (mode === 'cards') return draw(); if (i >= 0 && (touched || mode !== 'bar')) at = i; else start(); if (mode !== 'off') draw(); }); }
/** Left alone, the bar gets out of the way of the show. */
let lonely = 0;
function rest(ms) {
  clearTimeout(lonely); if (!OVER || (!ms && st.stay === '0')) return;
  const s = st.stay * 1000; lonely = setTimeout(leave, ms || (mode === 'bar' ? s : mode === 'play' ? Math.max(12000, s) : 25000));
}
/** One minute before the sleep timer turns the TV off. */
function warn() {
  mode = 'warn'; $('#dim').classList.remove('on');
  $('#msg').innerHTML = line(G.sleep) + '<span>Sleeping in 1 minute</span><em>OK adds 15 minutes</em>'; draw(); rest(20000);
}
function quiet() { up = false; choosing = ''; [$('#bar'), $('#slim')].forEach((e) => e.classList.remove('on', 'still')); $('#dim').classList.remove('on'); $('#cards').classList.remove('on'); if (learning) { learning = false; N.learn(false); } }
/** Hold Home. */
function cards(list) {
  deck = list; mode = 'cards'; at = Math.min(1, list.length - 1); $('#dim').classList.remove('on'); draw(); rest(15000);
}
/** The TV was just turned on, back in the last app. */
function wake(v) {
  mode = 'wake'; st.now = { ...v, state: 2 }; $('#dim').classList.remove('on');
  $('#msg').innerHTML = mark(v.p, 40) + `<span><b>${esc(v.n || nameOf(v.p))}</b><s>${left(v.dur, v.pos)}</s></span><em>OK keeps watching</em>`; draw(); rest(20000);
}
/** The screen went off: gone at once. */
function away() { clearTimeout(lonely); clearTimeout(closing); mode = 'off'; quiet(); }
function leave() {
  clearTimeout(lonely);
  if (!OVER) { mode = 'bar'; draw(); return; }
  if (mode === 'off') return;
  mode = 'off'; N.leaving(); quiet(); quick(270);
  clearTimeout(closing); closing = setTimeout(() => N.gone(), 270);
}
/** Do something that changes what is on screen, then get out of the way. */
function off(fn) { fn(); leave(); }
/** Apps on the bar first, then A to Z. */
function inOrder() { const on = pinned(); return [...on, ...st.apps.map((a) => a.p).filter((p) => !on.includes(p)).sort((a, b) => nameOf(a).localeCompare(nameOf(b), undefined, { sensitivity: 'base' }))]; }
function openApps() {
  grid = inOrder();
  if (choosing) grid = [...Object.keys(JOBS), ...grid];
  mode = 'apps'; note = ''; tile = 0; first = 0; draw(); quick(320); }

function pick(p) {
  if (p === 'all') return openApps();
  if (OVER && p === st.front) return leave();
  const s = mode === 'bar' && plays(p); if (s) return off(() => N.play(s.u));
  off(() => N.open(p));
}
function pin(p) {
  const now = pinned(), had = now.includes(p), next = had ? now.filter((x) => x !== p) : [...now, p];
  if (!next.length) { note = 'Keep at least one app on the bar.'; draw(); return false; }
  if (next.length > MAX) { note = 'The bar is full. Take one off first.'; draw(); return false; }
  note = nameOf(p) + (had ? ' is off the bar.' : ' is on the bar.'); save(next); at = mode === 'apps' ? barApps().length - 1 : Math.min(at, barApps().length - 1); draw(); return true;
}
function save(l) { st.bar = l; N.set('bar', JSON.stringify(l)); }
/** Hold OK on a bar app, then Left and Right put it where you want it. */
function grab() {
  const p = barApps()[at]; if (p === 'all') return;
  if (!pinned().includes(p) && !pin(p)) { openApps(); note = 'The bar is full. Take one off first.'; return draw(); }
  save(pinned()); if (st.order !== 'mine') { st.order = 'mine'; N.set('order', 'mine'); }
  mode = 'move'; at = barApps().indexOf(p); draw();
}

// ---- the remote ----
function key(k) {
  const keep = (n, max) => Math.min(max, Math.max(0, n));
  quick(200); touched = true;
  if (mode === 'off') return;
  if (mode === 'warn') {
    if (k !== 'ok') return leave();
    N.extend(); $('#msg').innerHTML = line(G.sleep) + '<span>15 minutes added</span>'; mode = 'thanks'; return rest(1500);
  }
  if (mode === 'thanks') return leave();
  if (mode === 'wake') { if (k === 'ok') N.keep(); return leave(); }
  if (mode === 'cards') {
    if (k === 'left' || k === 'right') { at = keep(at + (k === 'left' ? -1 : 1), deck.length - 1); draw(); return rest(15000); }
    if (k === 'ok') { const p = deck[at].p; if (p !== st.front) N.goTo(p); }
    if (k === 'ok' || k === 'back' || k === 'home') leave();
    return;
  }
  act(k, keep); if (mode !== 'off' && mode !== 'warn') rest(['checking', 'loading', 'installing'].includes(upd) && mode === 'settings' ? 60000 : undefined);
}
function act(k, keep) {
  if (mode === 'move') {
    const l = pinned(), to = keep(at + (k === 'left' ? -1 : k === 'right' ? 1 : 0), l.length - 1);
    if (k === 'left' || k === 'right') { if (to !== at) { l.splice(to, 0, l.splice(at, 1)[0]); save(l); at = to; } } else if (k !== 'hold') mode = 'bar';
    return draw();
  }
  if (mode === 'bar') {
    if (k === 'left' || k === 'right') { at = keep(at + (k === 'left' ? -1 : 1), barApps().length - 1); draw(); }
    else if (k === 'up' && !OVER && barApps()[at] === 'all' && st.pics !== 'off') openApps();
    else if (k === 'up') { mode = 'list'; row = 0; from = 0; draw(); quick(320); watch('list', 300); }
    else if (k === 'ok') pick(barApps()[at]);
    else if (k === 'hold') grab();
    else if (k === 'down' && playing() && performance.now() - fell > 500) { mode = 'play'; line0(false); ctl = Math.max(0, controls().findIndex((c) => c.id === 'toggle')); draw(); quick(320); }
    else if (k === 'back' && OVER) leave();
    else if (k === 'home' && OVER) { if (st.twice === 'swap' && st.prev) { const ok = N.swap(); if (!ok) console.log('swap failed'); } leave(); }
    return;
  }
  if (mode === 'play' && onLine) {
    if (!canScrub()) { line0(false); return draw(); }
    if (k === 'left' || k === 'right') return scrub(k === 'left');
    if (k === 'ok') return aim == null ? press('toggle') : land();
    if (k === 'back' && aim != null) { aim = null; clearTimeout(landing); return draw(); }
    if (k === 'down') { if (aim != null) land(); line0(false); return draw(); }
    if (k === 'up' && performance.now() - upAt < 450) return; // still holding Up
    if (k === 'up' || k === 'back' || k === 'home') { if (aim != null && k === 'up') land(); line0(false); mode = 'bar'; draw(); } return;
  }
  if (mode === 'play') {
    if (k === 'up' && canScrub()) { line0(true); return draw(); }
    const l = controls(); if (k === 'left' || k === 'right') { ctl = keep(ctl + (k === 'left' ? -1 : 1), l.length - 1); return draw(); }
    if (k === 'ok') return press(l[ctl].id); if (k === 'up' || k === 'back' || k === 'home') { mode = 'bar'; draw(); } return;
  }
  if (k === 'home') { mode = 'bar'; choosing = ''; draw(); return; }
  if (mode === 'zip') return zipKey(k, keep);
  if (k === 'back' && (choosing || mode === 'keys')) { const c = choosing; choosing = ''; if (c) { mode = 'keys'; row = Object.keys(st.keys).indexOf(c); } else { mode = 'settings'; row = rows().findIndex((x) => x.n === 'Remote buttons'); } draw(); return; }
  if (k === 'back') { if (mode === 'list') mode = 'bar'; else if (mode === 'settings') { mode = 'list'; row = 99; } else { mode = 'bar'; } draw(); return; }
  if (mode === 'apps') {
    const n = grid.length, c = walled() ? 5 : 4; note = '';
    if (k === 'left') tile = keep(tile - 1, n - 1); else if (k === 'right') tile = keep(tile + 1, n - 1);
    else if (k === 'up') { if (tile >= c) tile -= c; } else if (k === 'down') { if (tile + c < n) tile += c; else if (Math.floor(tile / c) < Math.floor((n - 1) / c)) tile = n - 1; else if (!choosing) { mode = 'bar'; fell = performance.now(); } }
    else if (choosing) { if (k === 'ok') { const c = choosing, j = grid[tile]; st.keys = { ...st.keys, [c]: j === '#none' ? '' : j }; N.set('keys', JSON.stringify(st.keys)); choosing = ''; mode = 'keys'; row = Object.keys(st.keys).indexOf(c); } }
    else if (k === 'ok' && grid[tile]) return pick(grid[tile]); else if (k === 'hold' && grid[tile]) return pin(grid[tile]);
    return draw();
  }
  const r = rows(); if (!r.length) return;
  if (k === 'up') row = keep(row - 1, r.length - 1);
  else if (k === 'down') { if (row < r.length - 1) row++; else if (mode === 'list') { mode = 'bar'; fell = performance.now(); } }
  else if (k === 'ok') return r[row].go();
  draw();
}

setInterval(() => { if (mode !== 'off') tick(); }, 1000);
setInterval(() => { if (mode === 'off' || mode === 'wake' || performance.now() < hush) return; try { st.now = JSON.parse(N.now()); read = performance.now(); settle(draw); } catch (e) { console.log('now ' + e); } }, 3000);
// The TV's own width, not innerWidth: that one grows to fit oversized content.
const fit = () => { $('#stage').style.transform = `scale(${document.documentElement.clientWidth / 1280})`; };
addEventListener('resize', fit); fit();
console.log('screen ' + document.documentElement.clientWidth + ' of ' + innerWidth + ' x ' + innerHeight);
if (OVER) document.body.classList.add('over'); else document.documentElement.style.background = 'linear-gradient(160deg,#26262b,#0b0b0d)';
// Names are measured, so measure again once the real font is in.
document.fonts.load('600 28px H').then(() => { $('#marks')._s = null; $('#now b')._k = ''; if (mode !== 'off') settle(draw); });
N.ready();
if (!OVER) { show(); setInterval(() => { if (!document.hidden) N.refresh(); }, 300000); }
