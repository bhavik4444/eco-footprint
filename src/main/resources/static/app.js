// Eco Footprint front-end. The Java server does every calculation;
// this file collects input, calls the REST API and draws the column, week and lists.
const COLORS = { TRAVEL: 'var(--travel)', FOOD: 'var(--food)', ENERGY: 'var(--energy)', SHOPPING: 'var(--shopping)' };
const TONE = { EXCELLENT: 'var(--sky)', GOOD: 'var(--good)', MODERATE: 'var(--haze)', HIGH: 'var(--smog)', VERY_HIGH: 'var(--smog)' };
const OPTION = { FOOD: 'Locally grown', SHOPPING: 'Bought second-hand', ENERGY: 'Shared with others at home', TRAVEL: '' };
const BENCH = [
  { kg: 5.5, label: 'India average', cls: '' },
  { kg: 6.3, label: '1.5 °C budget', cls: 'target' },
  { kg: 12.9, label: 'World average', cls: '' },
];
const $ = (id) => document.getElementById(id);

let factors = {}, category = 'TRAVEL', user = null, days = 1, lastIds = new Set(), communityTimer = null;

function storage(key, value) {
  try {
    if (value === undefined) return localStorage.getItem(key);
    value === null ? localStorage.removeItem(key) : localStorage.setItem(key, value);
  } catch (e) { return null; }
}
async function api(path, options = {}) {
  const res = await fetch(path, { headers: { 'Content-Type': 'application/json' }, ...options });
  const data = await res.json();
  if (!res.ok) throw new Error(data.error || 'The server could not handle that request.');
  return data;
}
const q = (p) => new URLSearchParams(p).toString();
const fmt = (n) => (Math.round(n * 100) / 100).toLocaleString('en-IN', { maximumFractionDigits: 2 });
const esc = (s) => String(s).replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
const one = (qty, unit) => (Number(qty) === 1 ? unit.replace(/s$/, '') : unit);
function today() {
  const d = new Date();
  return new Date(d.getTime() - d.getTimezoneOffset() * 60000).toISOString().slice(0, 10);
}
const dayName = (iso, opts = { weekday: 'long' }) => new Date(iso + 'T00:00').toLocaleDateString('en-IN', opts);

// ---------------------------------------------------------------- setup
async function init() {
  factors = await api('/api/factors');
  $('tabs').innerHTML = Object.entries(factors).map(([key, c]) =>
    `<button type="button" role="tab" data-cat="${key}" style="--c:${COLORS[key]}" aria-selected="false">${esc(c.label)}</button>`).join('');
  $('tabs').addEventListener('click', (e) => { const b = e.target.closest('button'); if (b) selectCategory(b.dataset.cat); });
  $('date').value = today();
  $('date').max = today();
  selectCategory('TRAVEL');

  ['subtype', 'quantity'].forEach((id) => $(id).addEventListener('input', updatePreview));
  $('option').addEventListener('change', () => { $('peopleWrap').hidden = !(category === 'ENERGY' && $('option').checked); });
  $('date').addEventListener('change', refresh);
  $('activityForm').addEventListener('submit', addActivity);
  $('goalForm').addEventListener('submit', saveGoal);
  $('useGoal').addEventListener('click', useSuggestedGoal);
  $('nameForm').addEventListener('submit', (e) => { e.preventDefault(); signIn($('nameInput').value.trim()); });
  $('switchUser').addEventListener('click', () => { storage('eco-user', null); location.href = '/'; });
  $('range').addEventListener('click', (e) => {
    const b = e.target.closest('button'); if (!b) return;
    days = +b.dataset.days;
    [...$('range').children].forEach((x) => x.setAttribute('aria-pressed', String(x === b)));
    loadSummary();
  });

  drawColumn([], 0);
  const saved = new URLSearchParams(location.search).get('user') || storage('eco-user');
  if (saved) signIn(saved);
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
  clearInterval(communityTimer);
  communityTimer = setInterval(loadCommunity, 30000);
}

function selectCategory(cat) {
  category = cat;
  [...$('tabs').children].forEach((b) => b.setAttribute('aria-selected', String(b.dataset.cat === cat)));
  $('subtype').innerHTML = factors[cat].items.map((f) => `<option value="${f.key}">${esc(f.label)}</option>`).join('');
  $('optionWrap').hidden = !OPTION[cat];
  $('optionLabel').textContent = OPTION[cat];
  $('option').checked = false;
  $('peopleWrap').hidden = true;
  updatePreview();
}

const currentFactor = () => factors[category].items.find((f) => f.key === $('subtype').value);

// A hint only. The saved number always comes from the Java calculator.
function updatePreview() {
  const f = currentFactor();
  $('unit').textContent = f.unit;
  const qty = parseFloat($('quantity').value);
  const per = `${f.factor} kg per ${one(1, f.unit)}`;
  $('preview').innerHTML = qty > 0 ? `About <b>${fmt(qty * f.factor)} kg</b> at ${per}` : per;
}

// ---------------------------------------------------------------- actions
async function addActivity(e) {
  e.preventDefault();
  $('formError').textContent = '';
  const checked = $('option').checked;
  const option = category === 'ENERGY' ? (checked ? $('people').value : '1') : String(checked);
  try {
    await api('/api/activities', {
      method: 'POST',
      body: JSON.stringify({ user, category, subtype: $('subtype').value, quantity: $('quantity').value, date: $('date').value, option }),
    });
    $('quantity').value = '';
    updatePreview();
    refresh(true);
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
  } catch (err) { $('weekNote').textContent = err.message; }
}

async function refresh(animate = false) {
  const items = await loadLog();
  await loadSummary(items, animate);
  loadHistory();
  loadInsights();
}

// ---------------------------------------------------------------- the column
function drawColumn(blocks, total, goal = 6.3, animate = false) {
  const max = Math.max(16, total * 1.08);
  const col = $('column');
  col.style.setProperty('--fill', `${Math.min(100, (total / max) * 100)}%`);
  $('stack').innerHTML = blocks.map((b) =>
    `<div class="block${animate && b.id && !lastIds.has(b.id) ? ' new' : ''}" style="--kg:${b.kg};--c:${COLORS[b.cat]}" title="${esc(b.title)}"></div>`).join('');
  const marks = [...BENCH];
  if (Math.abs(goal - 6.3) > 0.05) marks.push({ kg: goal, label: 'Your goal', cls: '' });
  $('marks').innerHTML = marks.map((m) =>
    `<div class="mark ${m.cls}" style="--at:${(m.kg / max) * 100}%"><span><b>${fmt(m.kg)} kg</b> ${m.label}</span></div>`).join('')
    + (total > 16 ? `<p class="overflow">${fmt(total / 6.3)}× the budget</p>` : '');
  lastIds = new Set(blocks.map((b) => b.id).filter(Boolean));
}

// ---------------------------------------------------------------- rendering
async function loadLog() {
  const date = $('date').value;
  const isToday = date === today();
  $('logDate').textContent = isToday ? 'today' : dayName(date, { weekday: 'long', day: 'numeric', month: 'short' });
  const items = await api('/api/activities?' + q({ user, date }));
  $('log').innerHTML = items.length ? items.map((a) => `
    <li>
      <span class="sw" style="--c:${COLORS[a.category]}"></span>
      <span class="what">${esc(a.label)}<small>${fmt(a.quantity)} ${esc(one(a.quantity, a.unit))}${a.note ? ', ' + esc(a.note) : ''}${a.essential ? '<span class="ess">daily essential</span>' : ''}</small></span>
      <span class="amt">${fmt(a.emission)} kg</span>
      <button class="del" data-id="${a.id}" aria-label="Remove ${esc(a.label)}">Remove</button>
    </li>`).join('') : `<li class="empty">Nothing logged ${isToday ? 'today' : 'for this day'} yet. Start with how you got around.</li>`;
  $('essentialsNote').textContent = items.some((a) => a.essential)
    ? 'Daily essentials are added for you each day: three meals, two cups of tea and your share of home power and cooking gas. Remove any that don\'t fit your day and log what you really had.'
    : '';
  $('log').querySelectorAll('.del').forEach((b) => b.onclick = () => removeActivity(b.dataset.id));
  return items;
}

async function loadSummary(items, animate = false) {
  const date = $('date').value;
  const r = await api('/api/summary?' + q({ user, date, days }));
  $('perDay').textContent = fmt(r.perDayKg);
  $('perLabel').textContent = days === 1 ? (date === today() ? ' today' : ` on ${dayName(date)}`) : ' a day, last 7 days';

  if (!r.activityCount) {
    $('verdict').innerHTML = 'Your column is empty.';
    $('rateLine').textContent = 'Add the first thing you did and watch it stack up.';
  } else {
    const word = r.verdict === 'GOOD' ? 'A good day' : 'A heavy day';
    const vs = r.perDayKg <= r.compare.target
      ? `${fmt(r.compare.target - r.perDayKg)} kg under the 1.5 °C budget.`
      : `${fmt(r.perDayKg / r.compare.target)}× the 1.5 °C budget.`;
    $('verdict').innerHTML = `<span class="tag" style="--tone:${TONE[r.rating]}"></span>${word}, rated ${esc(r.ratingLabel.toLowerCase())}: ${vs}`;
    $('rateLine').textContent = `${r.ratingMessage} At this rate you'd emit ${fmt(r.projectedTonnesPerYear)} tonnes a year, `
      + `which ${r.treesToOffset.toLocaleString('en-IN')} trees would take a year to absorb.`;
  }

  // Column: today's activities as blocks, or the 7-day average split by category
  let blocks;
  if (days === 1) {
    const list = items || await api('/api/activities?' + q({ user, date }));
    blocks = list.map((a) => ({ id: a.id, kg: a.emission, cat: a.category, title: `${a.label}: ${fmt(a.emission)} kg` }));
  } else {
    const scale = r.totalKg ? r.perDayKg / r.totalKg : 0;
    blocks = Object.entries(r.breakdown).filter(([, v]) => v > 0)
      .map(([cat, v]) => ({ kg: v * scale, cat, title: `${factors[cat].label}: ${fmt(v * scale)} kg a day` }));
  }
  drawColumn(blocks, r.perDayKg, r.dailyGoal, animate);

  $('tips').innerHTML = r.tips.map((t, i, all) => {
    const max = Math.max(...all.map((x) => x.savingKg), 0.01);
    return `<li><b>${esc(t.title)}</b>
      ${t.savingKg > 0 ? `<span class="save"><strong>−${fmt(t.savingKg)} kg</strong><span>per day</span><i class="meter" style="width:${Math.max(8, (t.savingKg / max) * 100)}%"></i></span>` : ''}
      <p class="why">${esc(t.detail)}</p></li>`;
  }).join('');
}

async function loadHistory() {
  const h = await api('/api/history?' + q({ user, date: $('date').value, days: 7 }));
  if (document.activeElement !== $('goal')) $('goal').value = h.goal;
  const max = Math.max(h.goal * 1.4, ...h.series.map((d) => d.kg), 1);
  const sel = $('date').value;
  $('history').innerHTML = h.series.map((d) => {
    const over = d.kg > h.goal;
    return `<div class="day${d.kg ? '' : ' none'}${d.date === sel ? ' today' : ''}" title="${d.date}: ${fmt(d.kg)} kg">
      ${d.kg ? `<span class="v">${fmt(d.kg)}</span>` : ''}
      <span class="tube" style="--h:${(d.kg / max) * 100}%;--tone:${over ? 'var(--smog)' : 'var(--good)'}"></span>
      <span class="d">${dayName(d.date, { weekday: 'short' })}</span></div>`;
  }).join('') + `<div class="goal-line" style="--at:${(h.goal / max) * 100}%"></div>`;
  const logged = h.series.filter((d) => d.kg > 0);
  const under = logged.filter((d) => d.kg <= h.goal).length;
  $('weekNote').textContent = logged.length
    ? `${under} of ${logged.length} logged days were within your ${fmt(h.goal)} kg goal (the dashed line).`
    : 'Days you log will show up here, measured against your goal.';
}

// ---------------------------------------------------------------- analysis + plan
let insight = null;
async function loadInsights() {
  const r = insight = await api('/api/insights?' + q({ user, date: $('date').value }));
  $('patterns').hidden = !r.loggedDays;
  if (!r.loggedDays) return;

  $('profile').innerHTML = `<b>${esc(r.profile.title)}.</b> ${esc(r.profile.detail)}`;

  const max = Math.max(...r.categories.map((c) => Math.max(c.perDay, c.budget))) * 1.1;
  $('budget').innerHTML = r.categories.map((c) => {
    const over = c.perDay > c.budget;
    return `<div class="row" role="listitem">
      <span class="name">${esc(c.label)}</span>
      <span class="track"><i class="fill" style="width:${(c.perDay / max) * 100}%;--c:${COLORS[c.category]}"></i>
        <i class="cap" style="left:${(c.budget / max) * 100}%" title="Budget share: ${fmt(c.budget)} kg"></i></span>
      <span class="num${over ? ' over' : ''}">${fmt(c.perDay)} <small>of ${fmt(c.budget)} kg</small></span></div>`;
  }).join('') + '<p class="fine budget-key">Average kg a day in each part of your life. The tick is that part\'s share of the 6.3 kg budget.</p>';

  $('findings').innerHTML = r.findings.map((f) => `<li>${esc(f)}</li>`).join('');

  $('plan').innerHTML = r.plan.length ? r.plan.map((p, i) => `
    <li><label>
      <input type="checkbox" data-kg="${p.perDay}" ${i < 3 ? 'checked' : ''}>
      <span class="step"><b>${esc(p.title)}</b><span class="why">${esc(p.detail)}</span></span>
      <span class="save">${p.oneOff
        ? `<strong>−${fmt(p.total)} kg</strong><span>each time</span>`
        : `<strong>−${fmt(p.perDay)} kg</strong><span>a day, ${p.perYear.toLocaleString('en-IN')} kg a year</span>`}</span>
    </label></li>`).join('') : '<li class="empty">Nothing to cut yet. Log a few more days of travel and meals and a plan will appear here.</li>';
  $('plan').querySelectorAll('input').forEach((b) => b.onchange = updatePlan);
  updatePlan();

  if (r.suggestedGoal && Math.abs(r.suggestedGoal - r.goal) > 0.05) {
    $('nudgeText').textContent = `A realistic next goal is ${fmt(r.suggestedGoal)} kg a day, 15% under your current average. Get there, then aim lower.`;
    $('goalNudge').hidden = false;
  } else {
    $('goalNudge').hidden = true;
  }
}

function updatePlan() {
  const r = insight;
  const saved = [...$('plan').querySelectorAll('input:checked')].reduce((s, b) => s + +b.dataset.kg, 0);
  if (!saved) {
    $('planResult').textContent = r.plan.length ? 'Tick a step to see what it would do to your average day.' : '';
    return;
  }
  const after = Math.max(0, r.avgPerDay - saved);
  const band = r.bands.find((b) => after <= b.upTo);
  const goalBit = after <= r.goal ? `That's within your ${fmt(r.goal)} kg goal.` : `That's still ${fmt(after - r.goal)} kg over your ${fmt(r.goal)} kg goal.`;
  $('planResult').innerHTML = `With these steps your average day drops from <b>${fmt(r.avgPerDay)} kg</b> to <b>${fmt(after)} kg</b>, `
    + `rated ${esc(band.label.toLowerCase())}. ${goalBit}`;
}

async function useSuggestedGoal() {
  await api('/api/goal?' + q({ user }), { method: 'PUT', body: JSON.stringify({ goal: insight.suggestedGoal }) });
  refresh();
}

async function loadCommunity() {
  try {
    const c = await api('/api/community');
    $('communityLine').textContent = c.activeUsers
      ? `${c.activeUsers} ${c.activeUsers === 1 ? 'person has' : 'people have'} logged this week. Their average day was ${fmt(c.communityAverage)} kg; the lightest was ${fmt(c.best)} kg.`
      : 'No one has logged anything this week yet.';
    $('leaders').innerHTML = (c.leaders || []).map((l) => `<tr><td>${esc(l.name)}</td><td>${fmt(l.avgDaily)} kg a day</td></tr>`).join('');
  } catch (e) { /* optional panel */ }
}

init().catch((e) => {
  document.querySelector('.content').insertAdjacentHTML('afterbegin',
    `<p class="error">Can't reach the Eco Footprint server (${esc(e.message)}). Check that it is running, then reload.</p>`);
});
