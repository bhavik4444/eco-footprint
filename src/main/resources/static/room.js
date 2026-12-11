// Desk view (room.html): prices a sample day with the server's own factors.
// Read-only: it only calls GET /api/factors, so portfolio visitors never
// add rows to the shared database or the community stats.
const BUDGET = 6.3, SCALE = 14;             // bar runs 0..14 kg
const MARKS = [{ kg: BUDGET, label: '1.5 °C budget', cls: 'budget' }, { kg: 12.9, label: 'World average', cls: 'end' }];
const $ = (id) => document.getElementById(id);
const fmt = (n) => (Math.round(n * 10) / 10).toFixed(1);
const rows = [...document.querySelectorAll('.row')];
let factors = null;

// Tell the portfolio desk (our parent frame) whether real data arrived.
function tellRoom(status) {
  if (window.parent !== window) window.parent.postMessage({ type: 'portfolio-room', project: 'eco', status }, '*');
}

const item = (row) => factors[row.dataset.cat].items.find((f) => f.key === row.querySelector('select').value);

function draw() {
  let total = 0;
  const parts = rows.map((row) => {
    const f = item(row), qty = +row.querySelector('input').value;
    row.querySelector('output').textContent = `${qty} ${f.unit}`;
    const kg = qty * f.factor; total += kg;
    return { kg, c: getComputedStyle(row).getPropertyValue('--c') };
  });
  $('total').textContent = fmt(total);
  $('bar').innerHTML = parts.map((p) => `<i style="width:${Math.min(100, (p.kg / SCALE) * 100)}%; --c:${p.c}"></i>`).join('');
  const ratio = total / BUDGET;
  const [text, tone] = ratio <= 0.9 ? ['Under the 1.5 °C budget', 'var(--good)'] : ratio <= 1.1 ? ['Right at the budget', 'var(--haze)'] : [`${fmt(ratio)}× the 1.5 °C budget`, 'var(--smog)'];
  $('verdict').textContent = text; $('verdict').style.setProperty('--tone', tone);

  // Best swap: the same quantity of the cheapest item in the row that costs the most.
  let best = null;
  rows.forEach((row) => {
    const f = item(row), qty = +row.querySelector('input').value;
    const alt = factors[row.dataset.cat].items.filter((x) => x.unit === f.unit && x.factor < f.factor && x.factor > 0).sort((a, b) => a.factor - b.factor)[0];
    const save = alt ? qty * (f.factor - alt.factor) : 0;
    if (alt && save > (best?.save ?? 0.05)) best = { save, from: f.label, to: alt.label };
  });
  $('swap').innerHTML = best ? `${best.to} instead of ${best.from.toLowerCase()}: <b>−${fmt(best.save)} kg</b>` : 'Already the lightest option in every row.';
}

async function init() {
  try {
    const res = await fetch('/api/factors');
    if (!res.ok) throw new Error(res.status);
    factors = await res.json();
  } catch {
    $('swap').textContent = 'The server did not answer.';
    tellRoom('error');
    return;
  }
  rows.forEach((row) => {
    const sel = row.querySelector('select'), range = row.querySelector('input');
    sel.innerHTML = factors[row.dataset.cat].items.map((f) => `<option value="${f.key}">${f.label}</option>`).join('');
    sel.value = row.dataset.default;
    range.max = row.dataset.max; range.value = row.dataset.qty;
    sel.addEventListener('change', draw); range.addEventListener('input', draw);
  });
  $('marks').innerHTML = MARKS.map((m) => `<span class="mark ${m.cls || ''}" style="left:${(m.kg / SCALE) * 100}%">${m.label}</span>`).join('');
  draw();
  tellRoom('ready');
}
init();
