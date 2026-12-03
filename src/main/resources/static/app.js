// Eco Footprint front-end. All calculations happen in the Java backend;
// this file only collects input, calls the REST API and draws the results.
const COLORS = { TRAVEL: 'var(--travel)', FOOD: 'var(--food)', ENERGY: 'var(--energy)', SHOPPING: 'var(--shopping)' };
const OPTION_LABEL = { FOOD: 'Locally sourced', SHOPPING: 'Bought second-hand', ENERGY: 'Shared with my household (split by people)', TRAVEL: '' };
const $ = (id) => document.getElementById(id);

let factors = {}, category = 'TRAVEL', user = null, days = 1;

function storage(key, value) {
  try {
    if (value === undefined) return localStorage.getItem(key);
    value === null ? localStorage.removeItem(key) : localStorage.setItem(key, value);
  } catch (e) { return null; }
}

async function api(path, options = {}) {
  const res = await fetch(path, { headers: { 'Content-Type': 'application/json' }, ...options });
  const data = await res.json();
  if (!res.ok) throw new Error(data.error || 'Request failed');
  return data;
}
const q = (params) => new URLSearchParams(params).toString();
const fmt = (n) => (Math.round(n * 100) / 100).toLocaleString(undefined, { maximumFractionDigits: 2 });
const unitFor = (qty, unit) => (Number(qty) === 1 ? unit.replace(/s$/, '') : unit);
const esc = (s) => String(s).replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));

// ---------------------------------------------------------------- setup
async function init() {
  factors = await api('/api/factors');
  $('tabs').innerHTML = Object.entries(factors).map(([key, c]) =>
    `<button type="button" role="tab" data-cat="${key}" style="--c:${COLORS[key]}">${esc(c.label)}</button>`).join('');
  $('tabs').addEventListener('click', (e) => { if (e.target.dataset.cat) selectCategory(e.target.dataset.cat); });
  $('date').value = today();
  $('date').max = today();
  selectCategory('TRAVEL');

  ['subtype', 'quantity', 'option'].forEach((id) => $(id).addEventListener('input', updatePreview));
  $('subtype').addEventListener('change', updatePreview);
  $('date').addEventListener('change', refresh);
  $('activityForm').addEventListener('submit', addActivity);
  $('goalForm').addEventListener('submit', saveGoal);
  $('nameForm').addEventListener('submit', (e) => { e.preventDefault(); signIn($('nameInput').value.trim()); });
  $('switchUser').addEventListener('click', () => { storage('eco-user', null); location.reload(); });
  $('range').addEventListener('click', (e) => {
    if (!e.target.dataset.days) return;
    days = +e.target.dataset.days;
    [...$('range').children].forEach((b) => b.classList.toggle('on', b === e.target));
    loadSummary();
  });

  const saved = new URLSearchParams(location.search).get('user') || storage('eco-user');
  if (saved) signIn(saved);
}

function today() {
  const d = new Date();
  return new Date(d.getTime() - d.getTimezoneOffset() * 60000).toISOString().slice(0, 10);
}

function signIn(name) {
  if (!name) return;
  user = name.toLowerCase();
  storage('eco-user', user);
  $('userName').textContent = user;
  $('userChip').hidden = false;
  $('welcome').hidden = true;
  $('app').hidden = false;
  refresh();
  loadCommunity();
  setInterval(loadCommunity, 30000);
}

function selectCategory(cat) {
  category = cat;
  [...$('tabs').children].forEach((b) => b.classList.toggle('on', b.dataset.cat === cat));
  $('subtype').innerHTML = factors[cat].items.map((f) => `<option value="${f.key}">${esc(f.label)}</option>`).join('');
  $('optionWrap').hidden = !OPTION_LABEL[cat];
  $('optionLabel').textContent = OPTION_LABEL[cat];
  $('option').checked = false;
  updatePreview();
}

function currentFactor() {
  return factors[category].items.find((f) => f.key === $('subtype').value);
}

// live hint before saving; the real number comes from the Java calculator
function updatePreview() {
  const f = currentFactor();
  $('unit').textContent = f.unit;
  const qty = parseFloat($('quantity').value);
  $('preview').textContent = qty > 0
    ? `≈ ${fmt(qty * f.factor)} kg CO2e (${f.factor} kg per ${f.unit.replace(/s$/, '')})`
    : `${f.factor} kg CO2e per ${f.unit.replace(/s$/, '')}`;
}

// ---------------------------------------------------------------- actions
async function addActivity(e) {
  e.preventDefault();
  $('formError').textContent = '';
  const optionChecked = $('option').checked;
  const body = {
    user, category, subtype: $('subtype').value, quantity: $('quantity').value, date: $('date').value,
    option: category === 'ENERGY' ? (optionChecked ? (prompt('How many people live in your home?', '3') || '1') : '1') : String(optionChecked),
  };
  try {
    await api('/api/activities', { method: 'POST', body: JSON.stringify(body) });
    $('quantity').value = '';
    updatePreview();
    refresh();
  } catch (err) {
    $('formError').textContent = err.message;
  }
}

async function removeActivity(id) {
  await api('/api/activities?' + q({ id, user }), { method: 'DELETE' });
  refresh();
}

async function saveGoal(e) {
  e.preventDefault();
  try {
    await api('/api/goal?' + q({ user }), { method: 'PUT', body: JSON.stringify({ goal: $('goal').value }) });
    refresh();
  } catch (err) { alert(err.message); }
}

function refresh() {
  loadLog();
  loadSummary();
  loadHistory();
}

// ---------------------------------------------------------------- rendering
async function loadLog() {
  const date = $('date').value;
  $('logDate').textContent = date === today() ? 'today' : date;
  const items = await api('/api/activities?' + q({ user, date }));
  $('log').innerHTML = items.length ? items.map((a) => `
    <li>
      <span class="dot" style="background:${COLORS[a.category]}"></span>
      <span class="desc">${esc(a.label)}<small>${fmt(a.quantity)} ${esc(unitFor(a.quantity, a.unit))}${a.note ? ' · ' + esc(a.note) : ''}</small></span>
      <span class="kg">${fmt(a.emission)} kg</span>
      <button title="Delete" aria-label="Delete" data-id="${a.id}">×</button>
    </li>`).join('') : '<li class="empty">Nothing logged yet. Add your first activity above.</li>';
  $('log').querySelectorAll('button[data-id]').forEach((b) => b.onclick = () => removeActivity(b.dataset.id));
}

async function loadSummary() {
  const r = await api('/api/summary?' + q({ user, date: $('date').value, days }));
  $('perDay').textContent = fmt(r.perDayKg);
  const good = r.verdict === 'GOOD';
  $('verdict').style.background = r.ratingColor;
  $('verdict').textContent = r.activityCount ? `${good ? 'Good' : 'Bad'} · ${r.ratingLabel}` : 'No activities yet';
  $('ratingMsg').textContent = r.activityCount
    ? r.ratingMessage + (r.withinGoal ? ' You are within your daily goal.' : ` Your goal is ${fmt(r.dailyGoal)} kg.`)
    : 'Log an activity to see your verdict.';
  $('yearly').textContent = fmt(r.projectedTonnesPerYear);
  $('trees').textContent = r.treesToOffset.toLocaleString();

  const rows = [['You', r.compare.you, 'you'], ['India average', r.compare.india], ['1.5 °C target', r.compare.target], ['World average', r.compare.world]];
  const max = Math.max(...rows.map((x) => x[1]), 1);
  $('compare').innerHTML = rows.map(([name, v, cls]) => `
    <div class="bar ${cls || ''}"><span>${name}</span><div class="track"><div class="fill" style="width:${(v / max) * 100}%"></div></div><span class="val">${fmt(v)}</span></div>`).join('');

  drawDonut(r.breakdown);
  $('tips').innerHTML = r.tips.map((t) => `
    <li><b>${esc(t.title)}</b><span>${esc(t.detail)}</span>${t.savingKg > 0 ? `<br><em>saves ~${fmt(t.savingKg)} kg CO2e</em>` : ''}</li>`).join('');
}

function drawDonut(breakdown) {
  const entries = Object.entries(breakdown);
  const total = entries.reduce((s, [, v]) => s + v, 0);
  const R = 60, C = 2 * Math.PI * R;
  let offset = 0, arcs = '';
  for (const [cat, v] of entries) {
    if (!v) continue;
    const len = (v / total) * C;
    arcs += `<circle r="${R}" cx="75" cy="75" fill="none" stroke="${COLORS[cat]}" stroke-width="22"
      stroke-dasharray="${len} ${C - len}" stroke-dashoffset="${-offset}" transform="rotate(-90 75 75)"/>`;
    offset += len;
  }
  if (!total) arcs = `<circle r="${R}" cx="75" cy="75" fill="none" stroke="var(--line)" stroke-width="22"/>`;
  $('donut').innerHTML = `<svg viewBox="0 0 150 150" role="img" aria-label="Breakdown by category">${arcs}</svg>`;
  $('legend').innerHTML = entries.map(([cat, v]) => `
    <li><i style="background:${COLORS[cat]}"></i>${esc(factors[cat].label)}<span>${fmt(v)} kg${total ? ` · ${Math.round((v / total) * 100)}%` : ''}</span></li>`).join('');
}

async function loadHistory() {
  const h = await api('/api/history?' + q({ user, date: $('date').value, days: 7 }));
  if (document.activeElement !== $('goal')) $('goal').value = h.goal;
  const W = 700, H = 220, pad = 30, n = h.series.length;
  const max = Math.max(h.goal * 1.3, ...h.series.map((d) => d.kg), 1);
  const bw = (W - pad * 2) / n;
  const y = (v) => H - pad - (v / max) * (H - pad * 2);
  let bars = '';
  h.series.forEach((d, i) => {
    const x = pad + i * bw + bw * 0.2, top = y(d.kg);
    const over = d.kg > h.goal;
    const label = new Date(d.date + 'T00:00').toLocaleDateString(undefined, { weekday: 'short' });
    bars += `<rect x="${x}" y="${top}" width="${bw * 0.6}" height="${H - pad - top}" rx="6" fill="${over ? 'var(--bad)' : 'var(--green-2)'}" opacity="${d.kg ? 1 : 0.15}"><title>${d.date}: ${fmt(d.kg)} kg</title></rect>
      <text x="${x + bw * 0.3}" y="${H - 10}" text-anchor="middle">${label}</text>
      ${d.kg ? `<text x="${x + bw * 0.3}" y="${top - 6}" text-anchor="middle">${fmt(d.kg)}</text>` : ''}`;
  });
  const gy = y(h.goal);
  $('history').innerHTML = `<svg viewBox="0 0 ${W} ${H}" role="img" aria-label="Daily emissions for the last 7 days">
    ${bars}<line x1="${pad}" x2="${W - pad}" y1="${gy}" y2="${gy}" stroke="var(--ink)" stroke-dasharray="5 5" opacity=".5"/></svg>
    <p class="hint">Dashed line = your daily goal (${fmt(h.goal)} kg). Red bars are over the goal.</p>`;
}

async function loadCommunity() {
  try {
    const c = await api('/api/community');
    $('communityFacts').innerHTML = `
      <div><b>${c.activeUsers ?? 0}</b><span>active users this week</span></div>
      <div><b>${fmt(c.communityAverage ?? 0)}</b><span>avg kg / day</span></div>
      <div><b>${fmt(c.best ?? 0)}</b><span>lowest avg kg / day</span></div>`;
    $('leaders').innerHTML = (c.leaders || []).map((l) => `<li><span>${esc(l.name)}</span><span>${fmt(l.avgDaily)} kg/day</span></li>`).join('')
      || '<li>No data yet</li>';
  } catch (e) { /* community panel is optional */ }
}

init().catch((e) => { document.body.insertAdjacentHTML('afterbegin', `<p class="error" style="text-align:center">Could not reach the server: ${esc(e.message)}</p>`); });
