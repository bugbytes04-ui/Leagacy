/* Legacy Billing India — iOS PWA application */
(function () {
  'use strict';

  /* ============================== utils ============================== */
  const $ = (sel, root) => (root || document).querySelector(sel);
  const $$ = (sel, root) => Array.from((root || document).querySelectorAll(sel));
  const esc = (s) => String(s == null ? '' : s).replace(/[&<>"']/g, (c) =>
    ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
  const pad = (n) => String(n).padStart(2, '0');
  const isoOf = (d) => `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
  const todayISO = () => isoOf(new Date());
  const shiftISO = (s, delta) => { const d = new Date(s + 'T00:00:00'); d.setDate(d.getDate() + delta); return isoOf(d); };
  const MON = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'];
  const fmtDate = (s) => { const [y, m, d] = s.split('-'); return `${d} ${MON[+m - 1]} ${y}`; };
  const fmtDateShort = (s) => { const [, m, d] = s.split('-'); return `${d} ${MON[+m - 1]}`; };
  const round2 = (n) => Math.round((n + Number.EPSILON) * 100) / 100;
  const toNum = (v) => { const n = parseFloat(String(v).replace(/,/g, '')); return Number.isFinite(n) ? n : 0; };

  function money(n) {
    if (n == null || !Number.isFinite(n)) return '—';
    const neg = n < 0;
    const abs = Math.abs(n);
    const fixed = abs.toFixed(2);
    let [i, d] = fixed.split('.');
    let last3 = i.slice(-3);
    const rest = i.slice(0, -3);
    if (rest) last3 = rest.replace(/\B(?=(\d{2})+(?!\d))/g, ',') + ',' + last3;
    let out = '₹' + last3;
    if (d !== '00') out += '.' + d;
    return (neg ? '−' : '') + out;
  }

  function pct(now, prev) {
    if (prev == null || now == null || prev <= 0) return null;
    return ((now - prev) / prev) * 100;
  }
  function trendBadge(v, label) {
    if (v == null) return `<span class="trend flat">${esc(label || 'No prior data')}</span>`;
    const cls = v > 0.05 ? 'up' : v < -0.05 ? 'down' : 'flat';
    const arrow = v > 0.05 ? '↑' : v < -0.05 ? '↓' : '→';
    return `<span class="trend ${cls}">${arrow} ${v >= 0 ? '+' : ''}${v.toFixed(1)}%${label ? ' ' + esc(label) : ''}</span>`;
  }
  const nextId = (list) => list.reduce((m, x) => Math.max(m, x.id || 0), 0) + 1;

  let toastTimer = null;
  function toast(msg) {
    const el = $('#toast');
    el.textContent = msg;
    el.classList.add('show');
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => el.classList.remove('show'), 2400);
  }

  /* ============================== store ============================== */
  const KEY = 'legacy.pwa.v1';
  const DEFAULTS = () => ({
    users: [{ username: 'admin', password: 'legacy' }],
    invoices: [],
    purchases: [],
    expenses: [],
    store: { name: 'Legacy Store', gstin: '', address: '', phone: '' },
    session: null,
    lastUser: ''
  });

  let db = loadDB();
  function loadDB() {
    try {
      const raw = localStorage.getItem(KEY);
      if (raw) {
        const d = Object.assign(DEFAULTS(), JSON.parse(raw));
        // Strip old demo placeholder store data from earlier builds.
        if (d.store && d.store.name === 'M.K. Clothing Store') {
          d.store.name = 'Legacy Store';
          if (d.store.address === '12 Market Road, Bhopal') d.store.address = '';
          if (d.store.phone === '9876543210') d.store.phone = '';
          if (d.store.gstin === '22AAAAA0000A1Z5') d.store.gstin = '';
        }
        return d;
      }
    } catch (e) { /* corrupted storage → fresh */ }
    return DEFAULTS();
  }
  function saveDB() {
    try { localStorage.setItem(KEY, JSON.stringify(db)); } catch (e) { toast('Storage full — export a backup'); }
  }
  const currentUser = () => db.users.find((u) => u.username === db.session) || null;

  /* ================= domain: stock ledger (mirrors Android) ================= */
  const LOW_STOCK = 3;

  function stockKey(item, brand, size) {
    return `${item.trim().toLowerCase()}|${brand.trim().toLowerCase()}|${size.trim().toLowerCase()}`;
  }
  function stockLabel(item, brand, size) {
    const i = item.trim(), b = brand.trim(), s = size.trim();
    return b ? `${i} · ${b} · ${s}` : `${i} · ${s}`;
  }
  function parseLabel(label) {
    const parts = String(label).split(' · ').map((p) => p.trim()).filter(Boolean);
    if (parts.length >= 3) return { item: parts[0], brand: parts[1], size: parts.slice(2).join(' · ') };
    if (parts.length === 2) return { item: parts[0], brand: '', size: parts[1] };
    return { item: label.trim(), brand: '', size: '' };
  }

  function computeStock() {
    const balances = new Map();
    const byName = new Map();
    const days = new Map();

    const getBalance = (item, brand, size, create) => {
      const k = stockKey(item, brand, size);
      if (balances.has(k)) return balances.get(k);
      if (!create) return null;
      const b = { item: item.trim(), brand: brand.trim(), size: size.trim(), bought: 0, sold: 0, avg: 0 };
      balances.set(k, b);
      const nk = b.item.toLowerCase();
      if (!byName.has(nk)) byName.set(nk, []);
      byName.get(nk).push(b);
      return b;
    };
    const getDay = (date) => {
      if (!days.has(date)) days.set(date, { billed: 0, gst: 0, cost: 0, missingCost: false });
      return days.get(date);
    };

    const dates = new Set();
    db.purchases.forEach((p) => dates.add(p.date));
    db.invoices.forEach((iv) => dates.add(iv.date));

    for (const date of Array.from(dates).sort()) {
      const day = getDay(date);

      for (const p of db.purchases.filter((x) => x.date === date)) {
        if (p.quantity <= 0) continue;
        const b = getBalance(p.itemName, p.brand, p.size, true);
        const remaining = Math.max(b.bought - b.sold, 0);
        b.avg = (remaining * b.avg + p.totalAmount) / (remaining + p.quantity);
        b.bought += p.quantity;
      }

      for (const iv of db.invoices.filter((x) => x.date === date)) {
        day.billed += iv.totalAmount;
        day.gst += ((iv.totalAmount - (iv.roundOff || 0)) * (iv.taxPercent || 0)) / (100 + (iv.taxPercent || 0));
        const lines = iv.lines || [];
        if (!lines.length) day.missingCost = true;
        for (const line of lines) {
          const { item, brand, size } = parseLabel(line.product);
          let b;
          if (!size.trim()) {
            const list = byName.get(item.toLowerCase()) || [];
            b = list.length === 1 ? list[0] : null;
          } else {
            b = getBalance(item, brand, size, true);
          }
          if (!b) { day.missingCost = true; continue; }
          const units = b.bought - b.sold;
          if (line.quantity > units || b.avg <= 0) day.missingCost = true;
          day.cost += Math.min(Math.max(line.quantity, 0), Math.max(units, 0)) * b.avg;
          b.sold += line.quantity;
        }
      }
    }

    const stock = Array.from(balances.values())
      .map((b) => {
        const units = b.bought - b.sold;
        const status = units < 0 ? 'NEG' : units === 0 ? 'OUT' : units <= LOW_STOCK ? 'LOW' : 'OK';
        return {
          item: b.item, brand: b.brand, size: b.size,
          bought: b.bought, sold: b.sold, inStock: units,
          avgCost: b.avg, value: Math.max(units, 0) * b.avg, status
        };
      })
      .sort((a, b) => a.inStock - b.inStock || a.item.localeCompare(b.item));

    return { stock, days };
  }

  function dayProfit(day, expenses) {
    if (!day || day.missingCost) return null;
    return round2(day.billed - day.gst - day.cost - expenses);
  }
  function expensesOn(date) {
    return db.expenses.filter((e) => e.date === date).reduce((s, e) => s + e.amount, 0);
  }

  /* ================= domain: dashboard ================= */
  function dashboardState() {
    const { stock, days } = computeStock();
    const t = todayISO();
    const y = shiftISO(t, -1);

    const invOn = (d) => db.invoices.filter((i) => i.date === d);
    const todayInv = invOn(t);
    const yestInv = invOn(y);

    const todaySales = todayInv.reduce((s, i) => s + i.totalAmount, 0);
    const yestSales = yestInv.reduce((s, i) => s + i.totalAmount, 0);
    const stockValue = stock.reduce((s, x) => s + x.value, 0);
    const tDay = days.get(t);
    const todayProfit = dayProfit(tDay || { billed: 0, gst: 0, cost: 0, missingCost: false }, expensesOn(t));

    const unpaid = db.invoices.filter((i) => !i.paid);
    const lowStock = stock.filter((x) => x.inStock <= LOW_STOCK);

    const n = 7;
    const week = [];
    for (let i = n - 1; i >= 0; i--) {
      const d = shiftISO(t, -i);
      const day = days.get(d);
      week.push({ date: d, total: day ? day.billed : 0 });
    }

    return {
      todaySales, salesTrend: pct(todaySales, yestSales),
      todayOrders: todayInv.length, ordersTrend: pct(todayInv.length, yestInv.length),
      stockValue, todayProfit,
      unpaidCount: unpaid.length, unpaidTotal: unpaid.reduce((s, i) => s + i.totalAmount, 0),
      lowStockCount: lowStock.length, week
    };
  }

  /* ================= domain: report ================= */
  function reportState(from, to) {
    const { stock, days } = computeStock();
    let billed = 0, gst = 0, cost = 0, missing = false, invoices = 0;
    for (const [date, day] of days) {
      if (date < from || date > to) continue;
      billed += day.billed; gst += day.gst; cost += day.cost;
      missing = missing || day.missingCost;
      if (day.billed > 0) invoices += db.invoices.filter((i) => i.date === date).length;
    }
    const inRange = (d) => d >= from && d <= to;
    const expenseTotal = db.expenses.filter((e) => inRange(e.date)).reduce((s, e) => s + e.amount, 0);
    const expenseCount = db.expenses.filter((e) => inRange(e.date)).length;
    const purchases = db.purchases.filter((p) => inRange(p.date));
    const purchaseTotal = purchases.reduce((s, p) => s + p.totalAmount, 0);
    const invoiceList = db.invoices.filter((i) => inRange(i.date));
    const roundOffTotal = invoiceList.reduce((s, i) => s + (i.roundOff || 0), 0);
    const closingStock = stock.reduce((s, x) => s + x.value, 0);
    const netProfit = missing ? null : round2(billed - gst - cost - expenseTotal);

    return {
      salesTotal: round2(billed), gstTotal: round2(gst), expenseTotal: round2(expenseTotal),
      purchaseTotal: round2(purchaseTotal), roundOffTotal: round2(roundOffTotal),
      costOfGoodsSold: missing ? null : round2(cost), netProfit,
      closingStock: round2(closingStock),
      saleCount: invoiceList.length, expenseCount,
      purchaseCount: purchases.length, missing
    };
  }

  /* ================= domain: invoice totals ================= */
  function invoiceTotals(draft) {
    const sub = draft.lines.reduce((s, l) => s + l.quantity * l.unitPrice - l.discount, 0);
    const afterDisc = Math.max(0, sub - (draft.invoiceDiscount || 0));
    const gst = afterDisc * (draft.taxPercent || 0) / 100;
    const raw = afterDisc + gst;
    const total = Math.round(raw);
    return {
      sub: round2(sub), discount: round2(draft.invoiceDiscount || 0),
      taxable: round2(afterDisc), gst: round2(gst),
      total, roundOff: round2(total - raw)
    };
  }

  /* ================= ui state ================= */
  const ui = {
    focusId: null,
    billSearch: '',
    purSearch: '',
    stockQ: '',
    seg: 'list',
    draft: null,
    reportFrom: null,
    reportTo: null
  };
  function focusAfterRender() {
    if (!ui.focusId) return;
    const el = document.getElementById(ui.focusId);
    if (el && typeof el.focus === 'function') {
      el.focus();
      if (el.setSelectionRange && (el.type === 'text' || el.type === 'search' || el.type === 'tel' || el.type === 'number')) {
        try { el.setSelectionRange(el.value.length, el.value.length); } catch (e) { /* number inputs */ }
      }
    }
    ui.focusId = null;
  }

  /* ================= shell ================= */
  const NAV = [
    { route: '#/dashboard', ico: '🏠', label: 'Home' },
    { route: '#/billing', ico: '🧾', label: 'Billing' },
    { route: '#/purchase', ico: '🛒', label: 'Purchase' },
    { route: '#/stock', ico: '📦', label: 'Stock' },
    { route: '#/report', ico: '📊', label: 'Reports' }
  ];

  function shell(activeRoute, content) {
    const storeName = db.store.name || 'Legacy Store';
    const nav = NAV.map((n) => `
      <button class="nav-tab ${n.route === activeRoute ? 'active' : ''}" data-nav="${n.route}">
        <span class="nav-ico">${n.ico}</span>${n.label}
      </button>`).join('');
    return `
      <div class="shell">
        <header class="topbar">
          <div class="brand">
            <div class="brand-mark">L</div>
            <div>
              <div class="brand-name">LEGACY</div>
              <div class="brand-sub">CLOTHING STORE POS</div>
            </div>
          </div>
          <button class="icon-btn" data-nav="#/account" aria-label="Settings">⚙</button>
          <button class="icon-btn" data-act="logout" aria-label="Logout">⏻</button>
        </header>
        <main class="content">${content}</main>
        <nav class="bottom-nav" aria-label="Main navigation">${nav}</nav>
      </div>`;
  }

  function subhead(title, backRoute) {
    return `<div class="subhead">
      <button class="back" data-nav="${backRoute}" aria-label="Back">‹</button>
      <h1>${esc(title)}</h1>
    </div>`;
  }

  /* ================= screen: login ================= */
  function renderLogin() {
    const last = esc(db.lastUser || '');
    const fresh = db.users.length === 1 && db.users[0].username === 'admin';
    $('#app').innerHTML = `
      <div class="login">
        <div class="logo-ring">L</div>
        <div class="brand-word">LEGACY</div>
        <div class="brand-tag">WEAR YOUR LEGACY</div>
        <div class="login-card">
          <h2>Admin Sign In</h2>
          <div class="field">
            <label for="lgUser">Username</label>
            <input class="input" id="lgUser" type="text" autocomplete="username" value="${last}" placeholder="Username">
          </div>
          <div class="field">
            <label for="lgPass">Password</label>
            <input class="input" id="lgPass" type="password" autocomplete="current-password" placeholder="Password">
          </div>
          <div id="lgErr" class="field-err hide"></div>
          <button class="btn block" id="lgBtn" style="margin-top:6px">Sign In</button>
          ${fresh ? `<p class="small muted center" style="margin:14px 0 0">First run — sign in with <b>admin</b> / <b>legacy</b>, then change it in Account.</p>` : ''}
          <p class="small muted center" style="margin:14px 0 0">Data stays on this device.</p>
        </div>
      </div>`;
    $('#lgBtn').addEventListener('click', doLogin);
    $('#lgPass').addEventListener('keydown', (e) => { if (e.key === 'Enter') doLogin(); });
    $('#lgUser').addEventListener('keydown', (e) => { if (e.key === 'Enter') $('#lgPass').focus(); });
    $('#lgPass').focus();
  }

  function doLogin() {
    const u = $('#lgUser').value.trim();
    const p = $('#lgPass').value;
    const err = $('#lgErr');
    const user = db.users.find((x) => x.username.toLowerCase() === u.toLowerCase());
    if (!user || user.password !== p) {
      err.textContent = 'Incorrect username or password.';
      err.classList.remove('hide');
      $('#lgPass').value = '';
      $('#lgPass').focus();
      return;
    }
    db.session = user.username;
    db.lastUser = user.username;
    saveDB();
    location.hash = '#/dashboard';
  }

  /* ================= screen: dashboard ================= */
  function chartSVG(values, labels) {
    const w = 800, h = 185, top = 20, bottom = 160;
    const max = Math.max(...values, 1);
    const n = values.length;
    const pts = values.map((v, i) => {
      const x = n === 1 ? w / 2 : 8 + (i * (w - 16)) / (n - 1);
      const y = bottom - (v / max) * (bottom - top);
      return [round2(x), round2(y)];
    });
    const line = pts.map((p, i) => (i === 0 ? `M${p[0]} ${p[1]}` : `L${p[0]} ${p[1]}`)).join(' ');
    const area = `${line} L${pts[n - 1][0]} ${bottom} L${pts[0][0]} ${bottom} Z`;
    const dots = pts.map((p) => `<circle cx="${p[0]}" cy="${p[1]}" r="4" fill="#B85D3B" stroke="#fff" stroke-width="2"/>`).join('');
    return `
      <svg class="chart" viewBox="0 0 ${w} ${h}" preserveAspectRatio="none" role="img" aria-label="Sales trend">
        <defs>
          <linearGradient id="tg" x1="0" x2="0" y1="0" y2="1">
            <stop offset="0" stop-color="#B85D3B" stop-opacity=".26"/>
            <stop offset="1" stop-color="#B85D3B" stop-opacity=".02"/>
          </linearGradient>
        </defs>
        <g stroke="#EDE5DA" stroke-width="1">
          <path d="M0 25H${w}M0 70H${w}M0 115H${w}M0 160H${w}"/>
        </g>
        <path d="${area}" fill="url(#tg)"/>
        <path d="${line}" fill="none" stroke="#B85D3B" stroke-width="3.5" stroke-linecap="round" stroke-linejoin="round"/>
        ${dots}
      </svg>
      <div class="chart-labels">${labels.map((l) => `<span>${esc(l)}</span>`).join('')}</div>`;
  }

  function greeting() {
    const h = new Date().getHours();
    return h < 12 ? 'Good Morning' : h < 17 ? 'Good Afternoon' : 'Good Evening';
  }

  function renderDashboard() {
    const s = dashboardState();
    const t = todayISO();
    const quicks = [
      { ico: '🧾', label: 'New Bill', nav: '#/billing/new' },
      { ico: '🛒', label: 'Purchase', nav: '#/purchase', seg: 'new' },
      { ico: '💸', label: 'Expense', nav: '#/expense', seg: 'new' },
      { ico: '📒', label: 'Ledger', nav: '#/ledger' },
      { ico: '📦', label: 'Stock', nav: '#/stock' },
      { ico: '📊', label: 'Reports', nav: '#/report' },
      { ico: '⚙️', label: 'Account', nav: '#/account' },
      { ico: '🔒', label: 'Lock', act: 'logout' }
    ].map((q) => `<button class="quick" ${q.nav ? `data-nav="${q.nav}"` : ''} ${q.seg ? `data-seg="${q.seg}"` : ''} ${q.act ? `data-act="${q.act}"` : ''}><span class="q-ico">${q.ico}</span>${q.label}</button>`).join('');

    const lowAlert = s.lowStockCount > 0 ? `
      <button class="alert-row" data-nav="#/stock">
        <span class="a-ico">⚠️</span>
        <span>
          <span class="a-title">Stock Alerts</span><br>
          <span class="a-sub">${s.lowStockCount} item${s.lowStockCount > 1 ? 's are' : ' is'} running low</span>
        </span>
        <span class="a-arrow">›</span>
      </button>` : '';

    const unpaidAlert = s.unpaidCount > 0 ? `
      <button class="alert-row" data-nav="#/ledger" style="background:var(--badge-low-bg);border-color:#F3E2C4">
        <span class="a-ico" style="background:#F9E4C4;color:#9C5314">🕐</span>
        <span>
          <span class="a-title">Credit Outstanding</span><br>
          <span class="a-sub" style="color:#9C5314">${s.unpaidCount} unpaid bill${s.unpaidCount > 1 ? 's' : ''} · ${money(s.unpaidTotal)}</span>
        </span>
        <span class="a-arrow">›</span>
      </button>` : '';

    const weekTotal = s.week.reduce((a, d) => a + d.total, 0);

    const content = `
      <section class="card tight" style="display:flex;align-items:center;gap:12px;border:0;background:transparent;box-shadow:none;padding:2px 2px 14px">
        <div class="brand-mark" style="width:52px;height:52px;font-size:24px;background:var(--card);color:var(--espresso);border:2px solid var(--sand);display:grid;place-items:center;border-radius:50%;font-family:var(--font-serif);font-weight:700">🏠</div>
        <div style="flex:1;min-width:0">
          <h1 style="font-size:21px">${greeting()}!</h1>
          <div class="muted small">${esc(db.store.name || 'Legacy Store')}</div>
        </div>
        <span class="chip" style="background:var(--subtle);border:0;font-size:11.5px;color:var(--clay)">📅 ${fmtDate(t)}</span>
      </section>

      <section class="hero">
        <div class="hero-label">Today's Sales</div>
        <div class="hero-value">${money(s.todaySales)}</div>
        ${trendBadge(s.salesTrend, 'vs. yesterday')}
      </section>

      <section class="kpi-grid" aria-label="Store metrics">
        <div class="kpi">
          <div class="kpi-ico chip-sage">🧾</div>
          <div class="kpi-label">Orders</div>
          <div class="kpi-value">${s.todayOrders}</div>
          <div class="kpi-sub ${s.ordersTrend != null && s.ordersTrend < 0 ? 'neg' : ''}">${s.ordersTrend == null ? '' : (s.ordersTrend >= 0 ? '↑ +' : '↓ ') + s.ordersTrend.toFixed(1) + '%'}</div>
        </div>
        <div class="kpi">
          <div class="kpi-ico chip-sand">📦</div>
          <div class="kpi-label">Stock Value</div>
          <div class="kpi-value">${money(s.stockValue)}</div>
        </div>
        <div class="kpi">
          <div class="kpi-ico chip-terra">📈</div>
          <div class="kpi-label">Today's Profit</div>
          <div class="kpi-value">${s.todayProfit == null ? '—' : money(s.todayProfit)}</div>
          <div class="kpi-sub" style="color:var(--clay);font-weight:500">${s.todayProfit == null ? 'cost data missing' : 'net of GST & costs'}</div>
        </div>
      </section>

      <section class="card">
        <div class="panel-head"><h2>Quick Actions</h2></div>
        <div class="quick-grid">${quicks}</div>
      </section>

      ${lowAlert}${unpaidAlert}

      <section class="card">
        <div class="panel-head"><h2>Sales Overview</h2><span class="small muted">Last 7 days</span></div>
        <div class="chart-total">${money(weekTotal)}</div>
        ${chartSVG(s.week.map((d) => d.total), s.week.map((d) => fmtDateShort(d.date)))}
      </section>`;

    $('#app').innerHTML = shell('#/dashboard', content);
  }

  /* ================= screen: billing list ================= */
  function renderBilling() {
    const list = db.invoices.slice().sort((a, b) => b.id - a.id);
    const unpaid = list.filter((i) => !i.paid);
    const rows = list.length ? list.map((iv) => `
      <button class="row" data-nav="#/bill/${iv.id}">
        <span class="r-ico">🧾</span>
        <span class="r-main">
          <span class="r-title">${esc(iv.customerName || 'Walk-in Customer')}</span>
          <span class="r-sub">${fmtDate(iv.date)} · ${esc(iv.paymentMethod || 'Cash')}${iv.customerPhone ? ' · ' + esc(iv.customerPhone) : ''}</span>
        </span>
        <span class="r-end">
          <span class="r-amount">${money(iv.totalAmount)}</span><br>
          <span class="badge ${iv.paid ? 'paid' : 'unpaid'}">${iv.paid ? 'Paid' : 'Unpaid'}</span>
        </span>
      </button>`).join('') : `
      <div class="empty">
        <div class="e-ico">🧾</div>
        <div class="e-title">No bills yet</div>
        <div class="small">Create your first invoice to get started.</div>
      </div>`;

    const content = `
      <div class="subhead" style="justify-content:space-between">
        <h1>Billing</h1>
        <button class="btn sm" data-nav="#/billing/new">＋ New Bill</button>
      </div>
      ${unpaid.length ? `<div class="card tight" style="display:flex;justify-content:space-between;align-items:center;background:var(--tint-terra);border-color:#EBCFC3">
        <span class="small" style="font-weight:700;color:var(--terracotta-deep)">${unpaid.length} unpaid · ${money(unpaid.reduce((s, i) => s + i.totalAmount, 0))}</span>
        <button class="btn link sm" data-nav="#/ledger">Open ledger</button>
      </div>` : ''}
      <div class="list">${rows}</div>`;

    $('#app').innerHTML = shell('#/billing', content);
  }

  /* ================= screen: new invoice ================= */
  function newDraft() {
    return {
      customerName: '', customerPhone: '', date: todayISO(),
      taxPercent: 0, invoiceDiscount: 0, paymentMethod: 'Cash', paid: true,
      lines: [],
      form: { item: '', brand: '', size: '', qty: '1', price: '', disc: '0' },
      selected: null, matches: []
    };
  }

  function renderBillingNew() {
    if (!ui.draft) ui.draft = newDraft();
    const d = ui.draft;
    const { stock } = computeStock();
    const t = invoiceTotals(d);

    const lines = d.lines.length ? d.lines.map((l, i) => `
      <div class="line-card">
        <div class="line-top">
          <span class="line-name">${esc(l.product)}</span>
          <button class="line-x" data-act="del-line" data-i="${i}" aria-label="Remove">✕</button>
        </div>
        <div class="line-grid">
          <div><label class="small muted">Qty</label><input class="input" value="${l.quantity}" readonly></div>
          <div><label class="small muted">Price</label><input class="input" value="${l.unitPrice}" readonly></div>
          <div><label class="small muted">Disc ₹</label><input class="input" value="${l.discount}" readonly></div>
        </div>
        <div class="line-total">Line total ${money(l.quantity * l.unitPrice - l.discount)}</div>
      </div>`).join('') : `
      <div class="empty" style="padding:22px 12px">
        <div class="e-ico">🛒</div>
        <div class="e-title">No items yet</div>
        <div class="small">Search stock below and add lines.</div>
      </div>`;

    const matchList = d.matches.length ? `
      <div class="list" style="margin-top:8px;max-height:220px;overflow:auto">
        ${d.matches.map((m, i) => `
          <button class="row tight" style="padding:9px 12px" data-act="pick-match" data-i="${i}">
            <span class="r-main">
              <span class="r-title" style="font-size:13.5px">${esc(stockLabel(m.item, m.brand, m.size))}</span>
              <span class="r-sub">${m.inStock} in stock${m.avgCost > 0 ? ' · avg ' + money(m.avgCost) : ''}</span>
            </span>
            <span class="badge ${m.status === 'OK' ? 'ok' : m.status === 'LOW' ? 'low' : 'out'}">${m.inStock}</span>
          </button>`).join('')}
      </div>` : '';

    const sel = d.selected ? `<div class="small" style="margin-top:6px;color:var(--sage-ink);font-weight:600">Selected: ${esc(stockLabel(d.selected.item, d.selected.brand, d.selected.size))} — in stock ${d.selected.inStock}${d.selected.avgCost > 0 ? ', avg cost ' + money(d.selected.avgCost) : ''}</div>` : '';

    const content = `
      ${subhead('New Bill', '#/billing')}

      <div class="card">
        <div class="form-row">
          <div class="field"><label for="ivName">Customer name</label>
            <input class="input" id="ivName" value="${esc(d.customerName)}" placeholder="Walk-in customer" autocomplete="off"></div>
          <div class="field"><label for="ivPhone">Phone</label>
            <input class="input" id="ivPhone" type="tel" inputmode="numeric" value="${esc(d.customerPhone)}" placeholder="Optional" autocomplete="off"></div>
        </div>
        <div class="form-row">
          <div class="field"><label for="ivDate">Date</label>
            <input class="input" id="ivDate" type="date" value="${d.date}"></div>
          <div class="field"><label for="ivTax">GST %</label>
            <input class="input" id="ivTax" type="number" inputmode="decimal" min="0" max="28" step="0.5" value="${d.taxPercent}"></div>
        </div>
      </div>

      <div class="card">
        <div class="panel-head"><h2 style="font-size:16px">Add item</h2></div>
        <div class="field">
          <label for="billSearch">Search inventory</label>
          <input class="input" id="billSearch" type="search" value="${esc(ui.billSearch)}" placeholder="Type item, brand or size…" autocomplete="off">
          ${sel}
          ${matchList}
        </div>
        <div class="form-row three">
          <div class="field"><label for="fItem">Item</label><input class="input" id="fItem" value="${esc(d.form.item)}" placeholder="Kurta"></div>
          <div class="field"><label for="fBrand">Brand</label><input class="input" id="fBrand" value="${esc(d.form.brand)}" placeholder="Raymond"></div>
          <div class="field"><label for="fSize">Size</label><input class="input" id="fSize" value="${esc(d.form.size)}" placeholder="L"></div>
        </div>
        <div class="form-row three">
          <div class="field"><label for="fQty">Qty</label><input class="input" id="fQty" type="number" inputmode="numeric" min="1" step="1" value="${d.form.qty}"></div>
          <div class="field"><label for="fPrice">Price ₹</label><input class="input" id="fPrice" type="number" inputmode="decimal" min="0" step="0.01" value="${d.form.price}" placeholder="0"></div>
          <div class="field"><label for="fDisc">Disc ₹</label><input class="input" id="fDisc" type="number" inputmode="decimal" min="0" step="0.01" value="${d.form.disc}"></div>
        </div>
        <button class="btn ghost block" data-act="add-line">＋ Add Line</button>
      </div>

      <div class="card">
        <div class="panel-head"><h2 style="font-size:16px">Bill lines (${d.lines.length})</h2></div>
        ${lines}
        <div class="field" style="margin-top:12px">
          <label for="ivDisc">Invoice discount ₹</label>
          <input class="input" id="ivDisc" type="number" inputmode="decimal" min="0" step="0.01" value="${d.invoiceDiscount}">
        </div>
        <div class="totals">
          <div class="t-row"><span>Subtotal</span><span>${money(t.sub)}</span></div>
          <div class="t-row"><span>Discount</span><span>− ${money(t.discount)}</span></div>
          <div class="t-row"><span>GST (${d.taxPercent}%)</span><span>${money(t.gst)}</span></div>
          <div class="t-row"><span>Round off</span><span>${t.roundOff >= 0 ? '+ ' : '− '}${money(Math.abs(t.roundOff))}</span></div>
          <div class="t-row grand"><span>Total</span><span>${money(t.total)}</span></div>
        </div>
      </div>

      <div class="card">
        <div class="field">
          <label>Payment method</label>
          <div class="chip-row">
            ${['Cash', 'UPI', 'Card', 'Credit'].map((m) => `<button class="chip ${d.paymentMethod === m ? 'on' : ''}" data-act="pay-method" data-v="${m}">${m}</button>`).join('')}
          </div>
        </div>
        <div class="field">
          <label>Status</label>
          <div class="chip-row">
            <button class="chip ${d.paid ? 'on' : ''}" data-act="set-paid" data-v="1">Paid</button>
            <button class="chip ${!d.paid ? 'on' : ''}" data-act="set-paid" data-v="0">Unpaid (credit)</button>
          </div>
        </div>
        <button class="btn block" data-act="save-invoice">Save Bill · ${money(t.total)}</button>
      </div>`;

    $('#app').innerHTML = shell('#/billing', content);

    $('#billSearch').addEventListener('input', (e) => {
      ui.billSearch = e.target.value;
      ui.focusId = 'billSearch';
      filterBillMatches();
      focusAfterRender();
    });
    ['ivName', 'ivPhone', 'ivDate', 'ivTax', 'ivDisc', 'fItem', 'fBrand', 'fSize', 'fQty', 'fPrice', 'fDisc'].forEach((id) => {
      const el = document.getElementById(id);
      if (!el) return;
      el.addEventListener('input', () => syncDraftFromForm());
      el.addEventListener('change', () => syncDraftFromForm());
    });
  }

  function filterBillMatches() {
    const d = ui.draft;
    const q = ui.billSearch.trim().toLowerCase();
    if (!q) { d.matches = []; d.selected = null; }
    else {
      const { stock } = computeStock();
      d.matches = stock.filter((m) => stockLabel(m.item, m.brand, m.size).toLowerCase().includes(q)).slice(0, 8);
      if (!d.matches.length) d.selected = null;
    }
    // partial update: re-render match area only
    const holder = $('#billSearch');
    if (!holder) return;
    renderBillingNew();
  }

  function syncDraftFromForm() {
    const d = ui.draft;
    if (!d) return;
    const v = (id) => { const el = document.getElementById(id); return el ? el.value : ''; };
    d.customerName = v('ivName');
    d.customerPhone = v('ivPhone');
    d.date = v('ivDate') || todayISO();
    d.taxPercent = Math.max(0, toNum(v('ivTax')));
    d.invoiceDiscount = Math.max(0, toNum(v('ivDisc')));
    d.form = { item: v('fItem'), brand: v('fBrand'), size: v('fSize'), qty: v('fQty'), price: v('fPrice'), disc: v('fDisc') };
  }

  function addLine() {
    syncDraftFromForm();
    const d = ui.draft;
    const item = d.form.item.trim();
    const qty = parseInt(d.form.qty, 10);
    const price = toNum(d.form.price);
    const disc = Math.max(0, toNum(d.form.disc));
    if (!item) { toast('Enter an item name'); ui.focusId = 'fItem'; renderBillingNew(); focusAfterRender(); return; }
    if (!Number.isFinite(qty) || qty < 1) { toast('Quantity must be at least 1'); return; }
    if (price < 0) { toast('Price cannot be negative'); return; }
    const lineDisc = Math.min(disc, qty * price);
    const product = stockLabel(item, d.form.brand, d.form.size);
    d.lines.push({
      product, item, brand: d.form.brand.trim(), size: d.form.size.trim(),
      quantity: qty, unitPrice: round2(price), discount: round2(lineDisc),
      total: round2(qty * price - lineDisc)
    });
    d.form = { item: '', brand: '', size: '', qty: '1', price: '', disc: '0' };
    d.selected = null;
    d.matches = [];
    ui.billSearch = '';
    ui.focusId = 'billSearch';
    renderBillingNew();
    focusAfterRender();
    toast('Line added');
  }

  function saveInvoice() {
    syncDraftFromForm();
    const d = ui.draft;
    if (!d.lines.length) { toast('Add at least one line'); return; }
    const t = invoiceTotals(d);
    const inv = {
      id: nextId(db.invoices),
      customerName: d.customerName.trim(),
      customerPhone: d.customerPhone.trim(),
      date: d.date,
      discount: t.discount,
      taxPercent: d.taxPercent,
      totalAmount: t.total,
      paid: d.paid,
      lines: d.lines,
      sellerGstin: db.store.gstin || '',
      paymentMethod: d.paymentMethod,
      roundOff: t.roundOff
    };
    db.invoices.push(inv);
    saveDB();
    ui.draft = null;
    ui.billSearch = '';
    toast('Bill saved');
    location.hash = `#/bill/${inv.id}`;
  }

  /* ================= A4 tax invoice (mirrors Android InvoiceHtml.kt) ================= */
  function num(v) {
    if (!Number.isFinite(v)) v = 0;
    const neg = v < 0;
    const [i, d] = Math.abs(v).toFixed(2).split('.');
    let last3 = i.slice(-3);
    const rest = i.slice(0, -3);
    if (rest) last3 = rest.replace(/\B(?=(\d{2})+(?!\d))/g, ',') + ',' + last3;
    return (neg ? '-' : '') + last3 + '.' + d;
  }
  function fmtPct(v) {
    return Number.isInteger(v) ? v + '%' : v.toFixed(1) + '%';
  }
  function invoiceNumber(iv) {
    const year = (iv.date || '0000').slice(0, 4);
    return `INV-${year}-${String(iv.id).padStart(3, '0')}`;
  }
  function stateName(code) {
    const map = {
      '01': 'Jammu & Kashmir', '02': 'Himachal Pradesh', '03': 'Punjab', '04': 'Chandigarh',
      '05': 'Uttarakhand', '06': 'Haryana', '07': 'Delhi', '08': 'Rajasthan', '09': 'Uttar Pradesh',
      '10': 'Bihar', '11': 'Sikkim', '12': 'Arunachal Pradesh', '13': 'Nagaland', '14': 'Manipur',
      '15': 'Mizoram', '16': 'Tripura', '17': 'Meghalaya', '18': 'Assam', '19': 'West Bengal',
      '20': 'Jharkhand', '21': 'Odisha', '22': 'Chhattisgarh', '23': 'Madhya Pradesh', '24': 'Gujarat',
      '26': 'Dadra & Nagar Haveli and Daman & Diu', '27': 'Maharashtra', '29': 'Karnataka', '30': 'Goa',
      '31': 'Lakshadweep', '32': 'Kerala', '33': 'Tamil Nadu', '34': 'Puducherry',
      '35': 'Andaman & Nicobar Islands', '36': 'Telangana', '37': 'Andhra Pradesh', '38': 'Ladakh',
      '97': 'Other Territory'
    };
    return map[code] || '—';
  }

  const ONES = ['', 'One', 'Two', 'Three', 'Four', 'Five', 'Six', 'Seven', 'Eight', 'Nine',
    'Ten', 'Eleven', 'Twelve', 'Thirteen', 'Fourteen', 'Fifteen', 'Sixteen',
    'Seventeen', 'Eighteen', 'Nineteen'];
  const TENS = ['', '', 'Twenty', 'Thirty', 'Forty', 'Fifty', 'Sixty', 'Seventy', 'Eighty', 'Ninety'];

  function twoDigit(n) {
    return n < 20 ? ONES[n] : TENS[Math.floor(n / 10)] + (n % 10 ? ' ' + ONES[n % 10] : '');
  }
  function twoOrThree(n) {
    return n >= 100
      ? ONES[Math.floor(n / 100)] + ' Hundred' + (n % 100 > 0 ? ' ' + twoDigit(n % 100) : '')
      : twoDigit(n);
  }
  function inWords(n) {
    if (n === 0) return 'Zero';
    let sb = '';
    const crore = Math.floor(n / 10000000);
    const lakh = Math.floor((n % 10000000) / 100000);
    const thousand = Math.floor((n % 100000) / 1000);
    const rest = n % 1000;
    if (crore > 0) sb += inWords(crore) + ' Crore ';
    if (lakh > 0) sb += twoOrThree(lakh) + ' Lakh ';
    if (thousand > 0) sb += twoOrThree(thousand) + ' Thousand ';
    if (rest > 0) sb += twoOrThree(rest);
    return sb.trim().replace(/ +/g, ' ');
  }
  function amountInWords(amount) {
    let rupees = Math.floor(amount);
    let paise = Math.round((amount - rupees) * 100);
    if (paise >= 100) { paise -= 100; rupees += 1; }
    let words = 'Rupees ' + (rupees === 0 ? 'Zero' : inWords(rupees));
    if (paise > 0) words += ' and ' + inWords(paise) + ' Paise';
    return words + ' Only.';
  }

  function renderReceipt(id) {
    const iv = db.invoices.find((x) => x.id === id);
    if (!iv) { location.hash = '#/billing'; return; }
    const s = db.store;
    const lines = iv.lines || [];
    const invoiceNo = invoiceNumber(iv);
    const date = fmtDate(iv.date);
    const gstin = iv.sellerGstin || s.gstin || '';
    const stateCode = gstin.slice(0, 2);
    const state = stateName(stateCode);
    const taxPct = iv.taxPercent || 0;

    const gross = lines.reduce((a, l) => a + l.quantity * l.unitPrice, 0);
    const lineDiscs = lines.reduce((a, l) => a + (l.discount || 0), 0);
    const totalDisc = lineDiscs + (iv.discount || 0);
    const taxable = Math.max(0, gross - totalDisc);
    const grand = iv.totalAmount;
    const roundOff = iv.roundOff || 0;
    const gstTotal = grand - taxable - roundOff;
    const cgst = gstTotal / 2;
    const sgst = cgst;
    const lineCgstPct = taxPct / 2;

    const rows = lines.map((line, idx) => {
      const lineTaxable = line.quantity * line.unitPrice - (line.discount || 0);
      const lineCgst = lineTaxable * taxPct / 200;
      const lineAmount = lineTaxable + lineCgst * 2;
      return `
        <tr>
          <td class="center">${idx + 1}</td>
          <td class="desc"><strong>${esc(line.product)}</strong></td>
          <td class="center">${line.quantity}</td>
          <td class="right">${num(line.unitPrice)}</td>
          <td class="right">${num(lineTaxable)}</td>
          <td class="right">${line.discount > 0 ? '− ' + num(line.discount) : num(0)}</td>
          <td class="right">${fmtPct(lineCgstPct)}<br>${num(lineCgst)}</td>
          <td class="right">${fmtPct(lineCgstPct)}<br>${num(lineCgst)}</td>
          <td class="right">${num(lineAmount)}</td>
        </tr>`;
    }).join('');

    const totalQty = lines.reduce((a, l) => a + l.quantity, 0);
    const received = iv.paid ? grand : 0;
    const balance = grand - received;
    const payStatus = iv.paid ? 'Paid' : 'Unpaid';
    const storeName = esc(s.name || 'Legacy Store');
    const customer = esc(iv.customerName || 'Walk-in Customer');

    const content = `
      ${subhead('Tax Invoice', '#/billing')}
      <div class="a4-toolbar">
        <button class="btn ghost" data-act="print">🖨 Print A4</button>
        ${iv.paid ? '' : `<button class="btn" data-act="mark-paid" data-id="${iv.id}">Mark Paid</button>`}
      </div>

      <main class="a4-paper">
        <div class="band"><span>Original for recipient</span><span>TAX INVOICE</span><span>Duplicate for transporter</span></div>

        <section class="company-row">
          <div class="a4-cell">
            <div class="company-name">${storeName}</div>
            ${s.address ? esc(s.address).replace(/\n/g, '<br>') + '<br>' : ''}
            ${s.phone ? 'Phone: ' + esc(s.phone) + '<br>' : ''}
            GSTIN: ${esc(gstin || 'Unregistered')}
          </div>
          <div class="a4-meta">
            <div><strong>Invoice No.</strong> ${invoiceNo}</div>
            <div><strong>Date</strong> ${date}</div>
            <div><strong>State</strong> ${esc(state)}</div>
            <div><strong>State Code</strong> ${esc(stateCode || '—')}</div>
            <div><strong>Place of Supply</strong> ${esc(state)}</div>
            <div><strong>Supply Type</strong> Intra-State</div>
            <div><strong>Payment</strong> ${esc(iv.paymentMethod || 'Cash')}</div>
            <div><strong>Status</strong> ${payStatus}</div>
          </div>
        </section>

        <section class="party-row">
          <div>
            <div class="party-title">Billed To</div>
            <div class="a4-cell"><strong>${customer}</strong><br>
              ${iv.customerPhone ? 'Mobile: +91 ' + esc(iv.customerPhone) + '<br>' : ''}
              GSTIN: Unregistered
            </div>
          </div>
          <div>
            <div class="party-title">Shipped To</div>
            <div class="a4-cell"><strong>${customer}</strong><br>
              ${iv.customerPhone ? 'Mobile: +91 ' + esc(iv.customerPhone) + '<br>' : ''}
              State: ${esc(state)} (${esc(stateCode || '—')})<br>
              Delivery: Store Pickup
            </div>
          </div>
        </section>

        <div class="items-scroll">
          <table class="items">
            <colgroup>
              <col style="width:5%"><col style="width:29%"><col style="width:8%"><col style="width:11%">
              <col style="width:12%"><col style="width:11%"><col style="width:10%"><col style="width:10%"><col style="width:14%">
            </colgroup>
            <thead><tr>
              <th>No.</th><th>Particulars / Description</th><th>Qty</th>
              <th>Rate (₹)</th><th>Taxable (₹)</th><th>Discount (₹)</th><th>CGST</th><th>SGST</th><th>Amount (₹)</th>
            </tr></thead>
            <tbody>${rows}</tbody>
            <tfoot><tr>
              <td colspan="3">Total</td>
              <td class="center">${totalQty}</td>
              <td class="right">${num(gross)}</td>
              <td class="right">${totalDisc > 0 ? '− ' + num(totalDisc) : num(0)}</td>
              <td class="right">${num(cgst)}</td>
              <td class="right">${num(sgst)}</td>
              <td class="right">${num(grand)}</td>
            </tr></tfoot>
          </table>
        </div>

        <section class="a4-summary">
          <div><strong>Amount in Words</strong><br>${esc(amountInWords(grand))}</div>
          <div><table>
            <tr><td>Gross Amount</td><td>₹${num(gross)}</td></tr>
            <tr><td>Discount</td><td>${totalDisc > 0 ? '− ₹' + num(totalDisc) : '₹' + num(0)}</td></tr>
            <tr><td>Taxable Value</td><td>₹${num(taxable)}</td></tr>
            <tr><td>CGST Total</td><td>₹${num(cgst)}</td></tr>
            <tr><td>SGST Total</td><td>₹${num(sgst)}</td></tr>
            ${Math.abs(roundOff) >= 0.005 ? `<tr><td>Round Off</td><td>${roundOff > 0 ? '+' : '−'} ₹${num(Math.abs(roundOff))}</td></tr>` : ''}
            <tr><td><strong>Grand Total</strong></td><td><strong>₹${num(grand)}</strong></td></tr>
          </table></div>
        </section>

        <section class="a4-bottom">
          <div><h4>Terms &amp; Conditions</h4>
            1. Please retain this invoice for returns or exchanges.<br>
            2. Goods are subject to the store's return policy.<br>
            3. Verify items and invoice details at the time of purchase.
          </div>
          <div><h4>Payment Details</h4>
            Payment Mode: ${esc(iv.paymentMethod || 'Cash')}<br>
            Invoice No: ${invoiceNo}<br>
            Amount Received: ₹${num(received)}<br>
            <span class="${iv.paid ? '' : 'a4-unpaid'}">Balance Due: ₹${num(balance)}</span>
          </div>
          <div class="a4-signature">
            <div>For <strong>${storeName}</strong></div>
            <strong>Authorized Signatory</strong>
          </div>
        </section>
        <div class="a4-footnote">Thank you for your business.</div>
      </main>`;

    $('#app').innerHTML = shell('#/billing', content);
  }

  /* ================= screen: purchase ================= */
  function renderPurchase() {
    const isNew = ui.seg === 'new';
    const { stock } = computeStock();

    const seg = `
      <div class="seg">
        <button class="${!isNew ? 'on' : ''}" data-act="seg" data-v="list">Purchases</button>
        <button class="${isNew ? 'on' : ''}" data-act="seg" data-v="new">New Purchase</button>
      </div>`;

    let body;
    if (isNew) {
      const matches = ui.purSearch.trim() ? stock.filter((m) => stockLabel(m.item, m.brand, m.size).toLowerCase().includes(ui.purSearch.trim().toLowerCase())).slice(0, 6) : [];
      body = `
        <div class="card">
          <div class="field">
            <label for="purSearch">Search inventory</label>
            <input class="input" id="purSearch" type="search" value="${esc(ui.purSearch)}" placeholder="Existing item (optional)…" autocomplete="off">
            ${matches.length ? `<div class="list" style="margin-top:8px;max-height:200px;overflow:auto">
              ${matches.map((m, i) => `<button class="row" style="padding:9px 12px" data-act="pur-pick" data-i="${i}">
                <span class="r-main"><span class="r-title" style="font-size:13.5px">${esc(stockLabel(m.item, m.brand, m.size))}</span>
                <span class="r-sub">${m.inStock} in stock · avg ${money(m.avgCost)}</span></span>
              </button>`).join('')}
            </div>` : ''}
          </div>
          <div class="form-row">
            <div class="field"><label for="pItem">Item name</label><input class="input" id="pItem" placeholder="Kurta"></div>
            <div class="field"><label for="pBrand">Brand</label><input class="input" id="pBrand" placeholder="Raymond"></div>
          </div>
          <div class="form-row three">
            <div class="field"><label for="pSize">Size</label><input class="input" id="pSize" placeholder="L"></div>
            <div class="field"><label for="pRate">Rate ₹</label><input class="input" id="pRate" type="number" inputmode="decimal" min="0" step="0.01" placeholder="0"></div>
            <div class="field"><label for="pQty">Qty</label><input class="input" id="pQty" type="number" inputmode="numeric" min="1" step="1" value="1"></div>
          </div>
          <div class="form-row">
            <div class="field"><label for="pDisc">Discount ₹</label><input class="input" id="pDisc" type="number" inputmode="decimal" min="0" step="0.01" value="0"></div>
            <div class="field"><label for="pDate">Date</label><input class="input" id="pDate" type="date" value="${todayISO()}"></div>
          </div>
          <div class="field"><label for="pPay">Payment</label>
            <select class="select" id="pPay"><option>Cash</option><option>UPI</option><option>Credit</option><option></option></select>
          </div>
          <div class="totals" style="border-top:0;padding-top:0">
            <div class="t-row grand" style="border-top:0;margin-top:0;padding-top:0"><span>Total</span><span id="pTotal">${money(0)}</span></div>
          </div>
          <button class="btn block" style="margin-top:10px" data-act="save-purchase">Save Purchase</button>
        </div>`;
      setTimeout(bindPurchaseForm, 0);
    } else {
      const list = db.purchases.slice().sort((a, b) => b.id - a.id);
      body = list.length ? `<div class="list">${list.map((p) => `
        <div class="row">
          <span class="r-ico chip-sand">🛒</span>
          <span class="r-main">
            <span class="r-title">${esc(stockLabel(p.itemName, p.brand, p.size))}</span>
            <span class="r-sub">${fmtDate(p.date)} · ${p.quantity} @ ${money(p.purchaseRate)}${p.paymentMethod ? ' · ' + esc(p.paymentMethod) : ''}</span>
          </span>
          <span class="r-end"><span class="r-amount">${money(p.totalAmount)}</span></span>
        </div>`).join('')}</div>` : `
        <div class="empty">
          <div class="e-ico">🛒</div>
          <div class="e-title">No purchases yet</div>
          <div class="small">Record stock received from suppliers.</div>
          <button class="btn sm" style="margin-top:12px" data-act="seg" data-v="new">New Purchase</button>
        </div>`;
    }

    const content = `<h1 style="margin-bottom:12px">Purchases</h1>${seg}${body}`;
    $('#app').innerHTML = shell('#/purchase', content);
  }

  function bindPurchaseForm() {
    const ids = ['pRate', 'pQty', 'pDisc'];
    const calc = () => {
      const total = Math.max(0, toNum($('#pRate').value) * parseInt($('#pQty').value || '0', 10) - toNum($('#pDisc').value));
      $('#pTotal').textContent = money(round2(total));
    };
    ids.forEach((id) => {
      const el = document.getElementById(id);
      if (el) el.addEventListener('input', calc);
    });
    const s = document.getElementById('purSearch');
    if (s) s.addEventListener('input', (e) => { ui.purSearch = e.target.value; ui.focusId = 'purSearch'; renderPurchase(); focusAfterRender(); });
    calc();
  }

  function savePurchase() {
    const v = (id) => { const el = document.getElementById(id); return el ? el.value : ''; };
    const item = v('pItem').trim();
    const qty = parseInt(v('pQty'), 10);
    const rate = toNum(v('pRate'));
    const disc = Math.max(0, toNum(v('pDisc')));
    if (!item) { toast('Enter an item name'); return; }
    if (!Number.isFinite(qty) || qty < 1) { toast('Quantity must be at least 1'); return; }
    if (rate <= 0) { toast('Enter a purchase rate'); return; }
    const total = Math.max(0, round2(rate * qty - disc));
    db.purchases.push({
      id: nextId(db.purchases),
      itemName: item,
      brand: v('pBrand').trim(),
      size: v('pSize').trim(),
      purchaseRate: round2(rate),
      quantity: qty,
      discount: round2(disc),
      totalAmount: total,
      date: v('pDate') || todayISO(),
      paymentMethod: v('pPay')
    });
    saveDB();
    ui.seg = 'list';
    ui.purSearch = '';
    toast('Purchase saved — stock updated');
    renderPurchase();
  }

  /* ================= screen: stock ================= */
  function renderStock() {
    const { stock } = computeStock();
    const q = ui.stockQ.trim().toLowerCase();
    const filtered = q ? stock.filter((m) => stockLabel(m.item, m.brand, m.size).toLowerCase().includes(q)) : stock;
    const totalValue = stock.reduce((s, x) => s + x.value, 0);
    const lowCount = stock.filter((x) => x.inStock <= LOW_STOCK).length;

    const badge = (st, n) => st === 'OK' ? `<span class="badge ok">${n}</span>`
      : st === 'LOW' ? `<span class="badge low">${n}</span>`
      : `<span class="badge out">${n}</span>`;

    const rows = filtered.length ? filtered.map((m) => `
      <div class="row">
        <span class="r-main">
          <span class="r-title">${esc(stockLabel(m.item, m.brand, m.size))}</span>
          <span class="r-sub">bought ${m.bought} · sold ${m.sold} · avg ${money(m.avgCost)}</span>
        </span>
        <span class="r-end">
          ${badge(m.status, m.inStock)}<br>
          <span class="r-meta">${money(m.value)}</span>
        </span>
      </div>`).join('') : `
      <div class="empty">
        <div class="e-ico">📦</div>
        <div class="e-title">${stock.length ? 'No matches' : 'Stock is empty'}</div>
        <div class="small">${stock.length ? 'Try another search.' : 'Record a purchase to build inventory.'}</div>
      </div>`;

    const content = `
      <h1 style="margin-bottom:12px">Stock</h1>
      <div class="stat-grid" style="margin-bottom:14px">
        <div class="kpi"><div class="kpi-label">Stock Value</div><div class="kpi-value">${money(totalValue)}</div></div>
        <div class="kpi"><div class="kpi-label">Low / Out</div><div class="kpi-value">${lowCount}</div></div>
      </div>
      <div class="field">
        <input class="input" id="stockQ" type="search" value="${esc(ui.stockQ)}" placeholder="Search items, brands, sizes…" autocomplete="off">
      </div>
      <div class="list">${rows}</div>`;

    $('#app').innerHTML = shell('#/stock', content);
    $('#stockQ').addEventListener('input', (e) => { ui.stockQ = e.target.value; ui.focusId = 'stockQ'; renderStock(); focusAfterRender(); });
  }

  /* ================= screen: expense ================= */
  function renderExpense() {
    const isNew = ui.seg === 'new';
    const seg = `
      <div class="seg">
        <button class="${!isNew ? 'on' : ''}" data-act="seg" data-v="list">Expenses</button>
        <button class="${isNew ? 'on' : ''}" data-act="seg" data-v="new">New Expense</button>
      </div>`;

    let body;
    if (isNew) {
      body = `
        <div class="card">
          <div class="field"><label for="eTitle">Title</label><input class="input" id="eTitle" placeholder="Shop rent"></div>
          <div class="form-row">
            <div class="field"><label for="eAmount">Amount ₹</label><input class="input" id="eAmount" type="number" inputmode="decimal" min="0" step="0.01" placeholder="0"></div>
            <div class="field"><label for="eDate">Date</label><input class="input" id="eDate" type="date" value="${todayISO()}"></div>
          </div>
          <div class="field"><label for="eCat">Category</label>
            <select class="select" id="eCat">
              <option>Rent</option><option>Salary</option><option>Utilities</option>
              <option>Transport</option><option>Packaging</option><option>Maintenance</option><option>Other</option>
            </select>
          </div>
          <div class="field"><label for="ePay">Payment</label>
            <select class="select" id="ePay"><option>Cash</option><option>UPI</option><option>Card</option></select>
          </div>
          <button class="btn block" data-act="save-expense">Save Expense</button>
        </div>`;
    } else {
      const list = db.expenses.slice().sort((a, b) => b.id - a.id);
      const monthTotal = db.expenses.filter((e) => e.date.slice(0, 7) === todayISO().slice(0, 7)).reduce((s, e) => s + e.amount, 0);
      body = `
        <div class="card tight" style="display:flex;justify-content:space-between;align-items:center">
          <span class="small muted">This month</span><b>${money(monthTotal)}</b>
        </div>
        ${list.length ? `<div class="list">${list.map((e) => `
          <div class="row">
            <span class="r-ico" style="background:#F9E4C4;color:#9C5314">💸</span>
            <span class="r-main">
              <span class="r-title">${esc(e.title)}</span>
              <span class="r-sub">${fmtDate(e.date)} · ${esc(e.category)}${e.paymentMethod ? ' · ' + esc(e.paymentMethod) : ''}</span>
            </span>
            <span class="r-end"><span class="r-amount">${money(e.amount)}</span></span>
          </div>`).join('')}</div>` : `
          <div class="empty">
            <div class="e-ico">💸</div>
            <div class="e-title">No expenses</div>
            <div class="small">Track rent, salaries and running costs.</div>
            <button class="btn sm" style="margin-top:12px" data-act="seg" data-v="new">New Expense</button>
          </div>`}`;
    }

    const content = `<h1 style="margin-bottom:12px">Expenses</h1>${seg}${body}`;
    $('#app').innerHTML = shell('#/expense', content);
  }

  function saveExpense() {
    const v = (id) => { const el = document.getElementById(id); return el ? el.value : ''; };
    const title = v('eTitle').trim();
    const amount = toNum(v('eAmount'));
    if (!title) { toast('Enter a title'); return; }
    if (amount <= 0) { toast('Enter an amount'); return; }
    db.expenses.push({
      id: nextId(db.expenses),
      title, amount: round2(amount),
      category: v('eCat'), date: v('eDate') || todayISO(),
      paymentMethod: v('ePay')
    });
    saveDB();
    ui.seg = 'list';
    toast('Expense saved');
    renderExpense();
  }

  /* ================= screen: ledger ================= */
  function renderLedger() {
    const unpaid = db.invoices.filter((i) => !i.paid).sort((a, b) => a.date.localeCompare(b.date));
    const total = unpaid.reduce((s, i) => s + i.totalAmount, 0);

    const rows = unpaid.length ? unpaid.map((iv) => `
      <button class="row" data-nav="#/bill/${iv.id}">
        <span class="r-ico" style="background:#F9E4C4;color:#9C5314">🕐</span>
        <span class="r-main">
          <span class="r-title">${esc(iv.customerName || 'Walk-in Customer')}</span>
          <span class="r-sub">${fmtDate(iv.date)}${iv.customerPhone ? ' · ' + esc(iv.customerPhone) : ''} · ${esc(iv.paymentMethod || '')}</span>
        </span>
        <span class="r-end">
          <span class="r-amount">${money(iv.totalAmount)}</span><br>
          <span class="r-meta">open</span>
        </span>
      </button>`).join('') : `
      <div class="empty">
        <div class="e-ico">📒</div>
        <div class="e-title">Ledger is clear</div>
        <div class="small">No outstanding credit bills.</div>
      </div>`;

    const content = `
      <h1 style="margin-bottom:12px">Ledger</h1>
      <div class="hero" style="padding:16px 20px">
        <div class="hero-label">Total Outstanding</div>
        <div class="hero-value" style="font-size:32px">${money(total)}</div>
        <span class="trend flat">${unpaid.length} open bill${unpaid.length === 1 ? '' : 's'}</span>
      </div>
      <div class="list">${rows}</div>`;

    $('#app').innerHTML = shell('#/ledger', content);
  }

  /* ================= screen: report ================= */
  function renderReport() {
    if (!ui.reportFrom) {
      const t = todayISO();
      ui.reportFrom = t.slice(0, 8) + '01';
      ui.reportTo = t;
    }
    const r = reportState(ui.reportFrom, ui.reportTo);

    const stat = (label, value, sub) => `
      <div class="kpi">
        <div class="kpi-label">${label}</div>
        <div class="kpi-value">${value}</div>
        ${sub ? `<div class="kpi-sub" style="color:var(--clay);font-weight:500">${sub}</div>` : ''}
      </div>`;

    const content = `
      <h1 style="margin-bottom:12px">Reports</h1>
      <div class="card">
        <div class="form-row">
          <div class="field"><label for="rFrom">From</label><input class="input" id="rFrom" type="date" value="${ui.reportFrom}"></div>
          <div class="field"><label for="rTo">To</label><input class="input" id="rTo" type="date" value="${ui.reportTo}"></div>
        </div>
        <div class="chip-row">
          <button class="chip" data-act="range" data-v="today">Today</button>
          <button class="chip" data-act="range" data-v="week">7 days</button>
          <button class="chip" data-act="range" data-v="month">This month</button>
        </div>
      </div>

      <div class="kpi-grid" style="grid-template-columns:1fr 1fr">
        ${stat('Sales', money(r.salesTotal), r.saleCount + ' bills')}
        ${stat('GST Collected', money(r.gstTotal))}
        ${stat('Expenses', money(r.expenseTotal), r.expenseCount + ' entries')}
        ${stat('Purchases', money(r.purchaseTotal), r.purchaseCount + ' receipts')}
        ${stat('Cost of Goods', r.costOfGoodsSold == null ? '—' : money(r.costOfGoodsSold), r.missing ? 'missing cost data' : '')}
        ${stat('Round Off', money(r.roundOffTotal))}
      </div>

      <section class="hero" style="margin-top:14px">
        <div class="hero-label">Net Profit</div>
        <div class="hero-value">${r.netProfit == null ? '—' : money(r.netProfit)}</div>
        <span class="trend flat">${r.netProfit == null ? 'cost data missing for this range' : 'sales − GST − cost − expenses'}</span>
      </section>

      <div class="card">
        <div class="panel-head"><h2 style="font-size:16px">Closing Stock Value</h2></div>
        <div class="chart-total" style="margin:0">${money(r.closingStock)}</div>
      </div>`;

    $('#app').innerHTML = shell('#/report', content);
    $('#rFrom').addEventListener('change', (e) => { ui.reportFrom = e.target.value; renderReport(); });
    $('#rTo').addEventListener('change', (e) => { ui.reportTo = e.target.value; renderReport(); });
  }

  /* ================= screen: account ================= */
  function renderAccount() {
    const s = db.store;
    const u = currentUser();

    const content = `
      ${subhead('Account', '#/dashboard')}

      <div class="card">
        <div class="panel-head"><h2 style="font-size:16px">Store Profile</h2></div>
        <div class="field"><label for="stName">Store name</label><input class="input" id="stName" value="${esc(s.name)}"></div>
        <div class="field"><label for="stGstin">GSTIN</label><input class="input" id="stGstin" value="${esc(s.gstin)}" placeholder="22AAAAA0000A1Z5" autocapitalize="characters"></div>
        <div class="field"><label for="stAddr">Address</label><textarea class="textarea" id="stAddr" placeholder="Shop address">${esc(s.address)}</textarea></div>
        <div class="field"><label for="stPhone">Phone</label><input class="input" id="stPhone" type="tel" inputmode="numeric" value="${esc(s.phone)}"></div>
        <button class="btn block" data-act="save-store">Save Profile</button>
      </div>

      <div class="card">
        <div class="panel-head"><h2 style="font-size:16px">Change Password</h2></div>
        <div class="field"><label for="pwOld">Current password</label><input class="input" id="pwOld" type="password" autocomplete="current-password"></div>
        <div class="form-row">
          <div class="field"><label for="pwNew">New password</label><input class="input" id="pwNew" type="password" autocomplete="new-password"></div>
          <div class="field"><label for="pwNew2">Repeat</label><input class="input" id="pwNew2" type="password" autocomplete="new-password"></div>
        </div>
        <button class="btn ghost block" data-act="change-pw">Update Password</button>
        <p class="small muted" style="margin:10px 0 0">Signed in as <b>${esc(u ? u.username : '')}</b>. Password is stored on this device only.</p>
      </div>

      <div class="card">
        <div class="panel-head"><h2 style="font-size:16px">Backup &amp; Data</h2></div>
        <div class="small muted" style="margin-bottom:12px">Everything is stored locally on this device. Export regularly to keep a copy.</div>
        <div style="display:flex;gap:10px;flex-wrap:wrap">
          <button class="btn ghost" style="flex:1;min-width:140px" data-act="export">⬇ Export Backup</button>
          <button class="btn ghost" style="flex:1;min-width:140px" data-act="import">⬆ Import</button>
        </div>
        <input type="file" id="importFile" accept="application/json,.json" class="hide">
        <div class="divider"></div>
        <div style="display:flex;gap:10px;flex-wrap:wrap">
          <button class="btn ghost" style="flex:1;min-width:140px" data-act="sample">🧪 Sample Data</button>
          <button class="btn danger" style="flex:1;min-width:140px" data-act="clear-all">🗑 Clear All Data</button>
        </div>
      </div>

      <div class="card">
        <div class="panel-head"><h2 style="font-size:16px">Install on iPhone</h2></div>
        <div class="small muted" style="line-height:1.7">
          1. Open this page in <b>Safari</b>.<br>
          2. Tap the <b>Share</b> button <span style="font-size:15px">􀈂</span> /<b> ⬆</b>.<br>
          3. Choose <b>Add to Home Screen</b>.<br>
          4. Tap <b>Add</b> — Legacy opens full-screen like an app.
        </div>
        <div class="divider"></div>
        <div class="small muted">Works offline after the first visit. Sign-in and data never leave this device.</div>
      </div>

      <button class="btn danger block" data-act="logout">Sign Out</button>
      <p class="small muted center" style="margin-top:16px">Legacy Billing India · PWA for iOS</p>`;

    $('#app').innerHTML = shell('#/account', content);
    $('#importFile').addEventListener('change', handleImportFile);
  }

  /* ================= actions ============================== */
  function handleAction(act, el) {
    switch (act) {
      case 'logout': {
        db.session = null;
        saveDB();
        location.hash = '#/login';
        break;
      }
      case 'seg': {
        ui.seg = el.dataset.v;
        const route = location.hash;
        if (route.startsWith('#/purchase')) renderPurchase();
        else if (route.startsWith('#/expense')) renderExpense();
        break;
      }
      case 'add-line': addLine(); break;
      case 'del-line': {
        syncDraftFromForm();
        ui.draft.lines.splice(parseInt(el.dataset.i, 10), 1);
        renderBillingNew();
        break;
      }
      case 'pick-match': {
        syncDraftFromForm();
        const m = ui.draft.matches[parseInt(el.dataset.i, 10)];
        if (!m) break;
        ui.draft.form.item = m.item;
        ui.draft.form.brand = m.brand;
        ui.draft.form.size = m.size;
        ui.draft.selected = m;
        ui.draft.matches = [];
        ui.billSearch = '';
        ui.focusId = 'fQty';
        renderBillingNew();
        focusAfterRender();
        break;
      }
      case 'pay-method': {
        syncDraftFromForm();
        ui.draft.paymentMethod = el.dataset.v;
        if (el.dataset.v === 'Credit') ui.draft.paid = false;
        renderBillingNew();
        break;
      }
      case 'set-paid': {
        syncDraftFromForm();
        ui.draft.paid = el.dataset.v === '1';
        if (ui.draft.paid && ui.draft.paymentMethod === 'Credit') ui.draft.paymentMethod = 'Cash';
        renderBillingNew();
        break;
      }
      case 'save-invoice': saveInvoice(); break;
      case 'print': {
        if (typeof window.print === 'function') window.print();
        if (typeof window.print !== 'function' || /iPhone|iPod/i.test(navigator.userAgent)) {
          toast('Tip: tap Share \u2b06 \u2192 Print to save as PDF');
        }
        break;
      }
      case 'mark-paid': {
        const iv = db.invoices.find((x) => x.id === parseInt(el.dataset.id, 10));
        if (iv) { iv.paid = true; saveDB(); toast('Marked as paid'); renderReceipt(iv.id); }
        break;
      }
      case 'pur-pick': {
        const { stock } = computeStock();
        const q = ui.purSearch.trim().toLowerCase();
        const matches = stock.filter((m) => stockLabel(m.item, m.brand, m.size).toLowerCase().includes(q)).slice(0, 6);
        const m = matches[parseInt(el.dataset.i, 10)];
        if (m) {
          $('#pItem').value = m.item;
          $('#pBrand').value = m.brand;
          $('#pSize').value = m.size;
          if (!$('#pRate').value) $('#pRate').value = m.avgCost ? m.avgCost.toFixed(2) : '';
          ui.purSearch = '';
          $('#purSearch').value = '';
          $('#pQty').focus();
        }
        break;
      }
      case 'save-purchase': savePurchase(); break;
      case 'save-expense': saveExpense(); break;
      case 'range': {
        const t = todayISO();
        if (el.dataset.v === 'today') { ui.reportFrom = t; ui.reportTo = t; }
        else if (el.dataset.v === 'week') { ui.reportFrom = shiftISO(t, -6); ui.reportTo = t; }
        else { ui.reportFrom = t.slice(0, 8) + '01'; ui.reportTo = t; }
        renderReport();
        break;
      }
      case 'save-store': {
        db.store = {
          name: $('#stName').value.trim() || 'Legacy Store',
          gstin: $('#stGstin').value.trim(),
          address: $('#stAddr').value.trim(),
          phone: $('#stPhone').value.trim()
        };
        saveDB();
        toast('Profile saved');
        break;
      }
      case 'change-pw': {
        const u = currentUser();
        const oldP = $('#pwOld').value, n1 = $('#pwNew').value, n2 = $('#pwNew2').value;
        if (!u || u.password !== oldP) { toast('Current password is wrong'); break; }
        if (n1.length < 4) { toast('New password must be 4+ characters'); break; }
        if (n1 !== n2) { toast('New passwords do not match'); break; }
        u.password = n1;
        saveDB();
        $('#pwOld').value = $('#pwNew').value = $('#pwNew2').value = '';
        toast('Password updated');
        break;
      }
      case 'export': exportBackup(); break;
      case 'import': $('#importFile').click(); break;
      case 'sample': {
        if (confirm('Load sample data for preview? You can clear it anytime from this screen.')) {
          loadSampleData();
          saveDB();
          toast('Sample data loaded');
          location.hash = '#/dashboard';
        }
        break;
      }
      case 'clear-all': {
        if (confirm('Delete ALL bills, stock, expenses and settings on this device? This cannot be undone.')) {
          const keepUser = db.session;
          db = DEFAULTS();
          db.session = keepUser;
          db.lastUser = keepUser || '';
          saveDB();
          ui.draft = null; ui.seg = 'list'; ui.stockQ = ''; ui.billSearch = '';
          toast('All data cleared');
          location.hash = '#/dashboard';
        }
        break;
      }
    }
  }

  function exportBackup() {
    try {
      const blob = new Blob([JSON.stringify(db, null, 2)], { type: 'application/json' });
      const a = document.createElement('a');
      a.href = URL.createObjectURL(blob);
      a.download = `legacy-backup-${todayISO()}.json`;
      document.body.appendChild(a);
      a.click();
      setTimeout(() => { URL.revokeObjectURL(a.href); a.remove(); }, 800);
      toast('Backup downloaded');
    } catch (e) { toast('Export failed'); }
  }

  function handleImportFile(e) {
    const file = e.target.files && e.target.files[0];
    if (!file) return;
    const reader = new FileReader();
    reader.onload = () => {
      try {
        const data = JSON.parse(reader.result);
        if (!data || !Array.isArray(data.invoices) || !Array.isArray(data.purchases)) throw new Error('bad');
        if (!confirm(`Import backup from ${fmtDate(todayISO())}? It will replace current data.`)) return;
        const keepSession = db.session;
        db = Object.assign(DEFAULTS(), data);
        db.session = keepSession || db.session;
        saveDB();
        toast('Backup restored');
        location.hash = '#/dashboard';
        render();
      } catch (err) { toast('Invalid backup file'); }
    };
    reader.readAsText(file);
    e.target.value = '';
  }

  /* ================= sample data ================= */
  function loadSampleData() {
    const items = [
      ['Kurta', 'Raymond'], ['Jeans', "Levi's"], ['Saree', 'FabIndia'],
      ['Shirt', 'Peter England'], ['T-Shirt', 'Allen Solly'], ['Trouser', 'Van Heusen'],
      ['Kurta Set', 'Mitti'], ['Dupatta', 'Handloom']
    ];
    const sizes = ['S', 'M', 'L', 'XL', '32', '34', '36'];
    const customers = [['Rahul Sharma', '9876543210'], ['Priya Verma', '9812345678'], ['Amit Singh', '9900112233'], ['', ''], ['', '']];
    const methods = ['Cash', 'UPI', 'Card', 'Cash', 'UPI'];

    const cost = new Map();
    const purchases = [], invoices = [], expenses = [];
    let pId = 0, iId = 0, eId = 0;
    const rand = (a, b) => a + Math.floor(Math.random() * (b - a + 1));

    const t = todayISO();
    for (let back = 45; back >= 0; back--) {
      const date = shiftISO(t, -back);

      const pCount = rand(0, 2);
      for (let k = 0; k < pCount; k++) {
        const [item, brand] = items[rand(0, items.length - 1)];
        const size = sizes[rand(0, sizes.length - 1)];
        const rate = rand(4, 40) * 50;
        const qty = rand(5, 20);
        const key = stockKey(item, brand, size);
        cost.set(key, rate);
        purchases.push({
          id: ++pId, itemName: item, brand, size,
          purchaseRate: rate, quantity: qty, discount: 0,
          totalAmount: rate * qty, date, paymentMethod: methods[rand(0, 4)]
        });
      }

      if (back <= 30) {
        const iCount = rand(0, 4);
        for (let k = 0; k < iCount; k++) {
          const [cust, phone] = customers[rand(0, customers.length - 1)];
          const lineCount = rand(1, 3);
          const lines = [];
          for (let l = 0; l < lineCount; l++) {
            const [item, brand] = items[rand(0, items.length - 1)];
            const size = sizes[rand(0, sizes.length - 1)];
            const key = stockKey(item, brand, size);
            const base = cost.get(key) || rand(8, 25) * 50;
            const price = Math.round(base * (1.35 + Math.random() * 0.6) / 10) * 10;
            const qty = rand(1, 4);
            lines.push({
              product: stockLabel(item, brand, size), item, brand, size,
              quantity: qty, unitPrice: price, discount: 0, total: price * qty
            });
          }
          const sub = lines.reduce((s, l) => s + l.total, 0);
          const tax = Math.random() < 0.6 ? 5 : Math.random() < 0.5 ? 12 : 0;
          const raw = sub * (1 + tax / 100);
          const total = Math.round(raw);
          invoices.push({
            id: ++iId, customerName: cust, customerPhone: phone, date,
            discount: 0, taxPercent: tax, totalAmount: total,
            paid: Math.random() < 0.8, lines, sellerGstin: '',
            paymentMethod: methods[rand(0, 4)], roundOff: round2(total - raw)
          });
        }
      }

      if (back <= 30 && Math.random() < 0.35) {
        const cats = [['Shop rent', 'Rent'], ['Staff salary', 'Salary'], ['Electricity', 'Utilities'], ['Delivery', 'Transport']];
        const [title, category] = cats[rand(0, cats.length - 1)];
        expenses.push({
          id: ++eId, title, amount: rand(3, 40) * 100,
          category, date, paymentMethod: 'Cash'
        });
      }
    }

    db.purchases = purchases;
    db.invoices = invoices;
    db.expenses = expenses;
  }

  /* ================= router ============================== */
  function render() {
    const hash = location.hash || '';
    const route = hash.startsWith('#/') ? hash : '';

    if (!db.session) {
      if (route !== '#/login') { location.hash = '#/login'; return; }
      renderLogin();
      return;
    }
    if (route === '' || route === '#/' || route === '#/login') {
      location.hash = '#/dashboard';
      return;
    }

    if (route.startsWith('#/bill/')) {
      renderReceipt(parseInt(route.slice(7), 10));
      return;
    }

    switch (route) {
      case '#/dashboard': renderDashboard(); break;
      case '#/billing': ui.draft = null; renderBilling(); break;
      case '#/billing/new':
        if (!ui.draft) ui.draft = newDraft();
        renderBillingNew();
        break;
      case '#/purchase': renderPurchase(); break;
      case '#/stock': renderStock(); break;
      case '#/expense': renderExpense(); break;
      case '#/ledger': renderLedger(); break;
      case '#/report': renderReport(); break;
      case '#/account': renderAccount(); break;
      default: location.hash = '#/dashboard';
    }
  }

  /* ================= boot ============================== */
  document.addEventListener('click', (e) => {
    const nav = e.target.closest('[data-nav]');
    if (nav) {
      e.preventDefault();
      const target = nav.getAttribute('data-nav');
      if (target === '#/billing/new') ui.draft = ui.draft || newDraft();
      if (nav.dataset.seg) ui.seg = nav.dataset.seg;
      else if (target === '#/purchase' || target === '#/expense') ui.seg = 'list';
      if (location.hash === target) render();
      else location.hash = target;
      return;
    }
    const act = e.target.closest('[data-act]');
    if (act) {
      e.preventDefault();
      handleAction(act.dataset.act, act);
    }
  });

  window.addEventListener('hashchange', render);
  window.addEventListener('DOMContentLoaded', render);
  if (document.readyState !== 'loading') render();
})();
