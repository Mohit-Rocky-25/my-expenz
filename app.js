(() => {
  const STORAGE_KEY = "my-expenz-v4-state";
  const THEME_KEY = "my-expenz-ui-theme";

  const BUILT_IN_SOURCES = [
    { pkg: "com.google.android.apps.nbu.paisa.user", name: "Google Pay", short: "G", badge: "src-gp", group: "UPI", defaultEnabled: true, strictGuard: false },
    { pkg: "com.phonepe.app", name: "PhonePe", short: "पे", badge: "src-pp", group: "UPI", defaultEnabled: true, strictGuard: false },
    { pkg: "net.one97.paytm", name: "Paytm", short: "P", badge: "src-pm", group: "UPI", defaultEnabled: true, strictGuard: false },
    { pkg: "com.dreamplug.androidapp", name: "CRED", short: "C", badge: "src-cr", group: "UPI", defaultEnabled: true, strictGuard: false },
    { pkg: "in.org.npci.upiapp", name: "BHIM UPI", short: "BH", badge: "src-bh", group: "UPI", defaultEnabled: true, strictGuard: true },
    { pkg: "in.amazon.mShop.android.shopping", name: "Amazon Pay", short: "AZ", badge: "src-az", group: "UPI", defaultEnabled: true, strictGuard: true },
    { pkg: "com.mobikwik_new", name: "MobiKwik", short: "MK", badge: "src-mk", group: "UPI", defaultEnabled: true, strictGuard: true },
    { pkg: "com.freecharge.android", name: "Freecharge", short: "FC", badge: "src-fc", group: "UPI", defaultEnabled: true, strictGuard: true },
    { pkg: "com.myairtelapp", name: "Airtel Thanks", short: "AT", badge: "src-at", group: "UPI", defaultEnabled: true, strictGuard: true },
    { pkg: "com.snapwork.hdfc", name: "HDFC Bank", short: "HD", badge: "src-hd", group: "Bank", defaultEnabled: true, strictGuard: true },
    { pkg: "com.csam.icici.bank.imobile", name: "ICICI iMobile", short: "IC", badge: "src-ic", group: "Bank", defaultEnabled: true, strictGuard: true },
    { pkg: "com.sbi.lotusintouch", name: "SBI YONO", short: "SB", badge: "src-sb", group: "Bank", defaultEnabled: true, strictGuard: true },
    { pkg: "com.axis.mobile", name: "Axis Mobile", short: "AX", badge: "src-ax", group: "Bank", defaultEnabled: true, strictGuard: true },
    { pkg: "com.msf.kbank.mobile", name: "Kotak Bank", short: "KT", badge: "src-kt", group: "Bank", defaultEnabled: true, strictGuard: true },
    { pkg: "com.whatsapp", name: "WhatsApp Pay", short: "WA", badge: "src-wa", group: "Opt-in", defaultEnabled: false, strictGuard: true, isChatApp: true },
  ];

  const EXTRA_SUGGESTIONS = [
    { name: "Navi UPI", pkg: "com.naviapp" },
    { name: "Jupiter", pkg: "money.jupiter" },
    { name: "Fi Money", pkg: "com.epifi.paisa" },
    { name: "Slice", pkg: "indwin.c3.shareapp" },
    { name: "JioFinance", pkg: "com.jio.myjio" },
    { name: "FamPay", pkg: "com.fampay.in" },
  ];

  const CATEGORIES = [
    "Food & Dining", "Groceries", "Shopping", "Transport",
    "Bills & Utilities", "Housing & Rent", "Health", "Entertainment",
    "Education", "Income", "Refund", "Other",
  ];

  const defaultState = () => ({
    onboardingDone: false,
    paused: false,
    sources: Object.fromEntries(
      BUILT_IN_SOURCES.map((s) => [s.pkg, { enabled: s.defaultEnabled, count: 0, lastAt: null }])
    ),
    customApps: [],
    transactions: [],
    budgets: [],
  });

  const loadState = () => {
    try {
      const raw = localStorage.getItem(STORAGE_KEY);
      if (!raw) return defaultState();
      const parsed = JSON.parse(raw);
      const base = defaultState();
      return {
        onboardingDone: Boolean(parsed.onboardingDone),
        paused: Boolean(parsed.paused),
        sources: { ...base.sources, ...(parsed.sources || {}) },
        customApps: Array.isArray(parsed.customApps) ? parsed.customApps : [],
        transactions: Array.isArray(parsed.transactions) ? parsed.transactions : [],
        budgets: Array.isArray(parsed.budgets) ? parsed.budgets : [],
      };
    } catch {
      return defaultState();
    }
  };

  let state = loadState();
  let manageExpanded = false;
  let txMode = "all";
  let txSourceFilter = "all";
  let selectedBudgetPeriod = "DAILY";
  let notifiedAlerts = new Set();
  let toastTimer;

  const saveState = () => {
    try { localStorage.setItem(STORAGE_KEY, JSON.stringify(state)); } catch {}
  };

  const getSourceMeta = (pkg) => {
    const b = BUILT_IN_SOURCES.find((s) => s.pkg === pkg);
    if (b) return { ...b, isCustom: false };
    const c = state.customApps.find((x) => x.pkg === pkg);
    if (c) return { pkg: c.pkg, name: c.name, short: c.short || c.name.slice(0, 2).toUpperCase(), badge: "src-cu", group: "Custom", strictGuard: true, isCustom: true };
    return null;
  };

  const getAllMeta = () => [
    ...BUILT_IN_SOURCES.map((s) => ({ ...s, isCustom: false })),
    ...state.customApps.map((c) => ({ pkg: c.pkg, name: c.name, short: c.short || c.name.slice(0, 2).toUpperCase(), badge: "src-cu", group: "Custom", strictGuard: true, isCustom: true })),
  ];

  const isSourceEnabled = (pkg) => {
    if (state.sources[pkg]) return Boolean(state.sources[pkg].enabled);
    const c = state.customApps.find((x) => x.pkg === pkg);
    return c ? Boolean(c.enabled) : false;
  };

  const money = (minor, decimals = true) =>
    new Intl.NumberFormat("en-IN", {
      style: "currency",
      currency: "INR",
      minimumFractionDigits: decimals ? 2 : 0,
      maximumFractionDigits: decimals ? 2 : 0,
    }).format((minor || 0) / 100);

  const relTime = (ms) => {
    const diffMin = Math.floor((Date.now() - ms) / 60000);
    if (diffMin < 1) return "Just now";
    if (diffMin < 60) return `${diffMin}m ago`;
    if (diffMin < 1440) return `${Math.floor(diffMin / 60)}h ago`;
    if (diffMin < 2880) return "Yesterday";
    return new Date(ms).toLocaleDateString("en-IN", { day: "numeric", month: "short" });
  };

  const showToast = (msg) => {
    const el = document.getElementById("toast");
    clearTimeout(toastTimer);
    el.textContent = msg;
    el.hidden = false;
    toastTimer = setTimeout(() => { el.hidden = true; }, 2600);
  };

  const currentTheme = () => document.documentElement.dataset.theme || "dark";

  const setTheme = (theme) => {
    document.documentElement.dataset.theme = theme;
    const meta = document.querySelector('meta[name="color-scheme"]');
    if (meta) meta.content = theme;
    try { localStorage.setItem(THEME_KEY, theme); } catch {}

    const badge = document.getElementById("onb-src-badge");
    const name = document.getElementById("onb-src-name");
    if (theme === "dark") {
      badge.textContent = "G"; badge.className = "src-badge src-gp"; name.textContent = "Google Pay";
    } else {
      badge.textContent = "पे"; badge.className = "src-badge src-pp"; name.textContent = "PhonePe";
    }
    document.querySelectorAll("[data-theme-pick]").forEach((b) => b.classList.toggle("active", b.dataset.themePick === theme));
    renderAll();
  };

  // =========================================================================
  // INR-ONLY PARSER + ALLOWLIST + OTP/CHAT GUARD + SHA-256 DEDUP
  // =========================================================================
  const amountRegex = /(?:₹|rs\.?|inr)\s*([\d,]+(?:\.\d{1,2})?)/gi;
  const refRegex = /(?:utr|upi\s*(?:ref(?:erence)?|txn)?(?:\s*(?:id|no\.?|number))?|txn\s*(?:id|no\.?)|transaction\s*id|ref(?:erence)?\s*(?:id|no\.?)?)[:\s#-]*([A-Za-z0-9]{8,24})/i;
  const waGuardRegex = /(?:payment\s+(?:sent|received|completed|failed|pending|refunded)|you\s+(?:paid|sent)\s+(?:₹|rs\.?|inr)|received\s+(?:₹|rs\.?|inr)\s*[\d,.]+\s+from|paid\s+(?:₹|rs\.?|inr)\s*[\d,.]+\s+to)/i;
  const strictSignalRegex = /\b(?:paid|debited|credited|received|sent|spent|charged|refund(?:ed)?|reversed|bill\s+payment|upi|utr|txn|transaction|a\/c|account|card\s+ending|neft|imps|rtgs)\b/i;
  const otpGuardRegex = /\b(?:otp|one[\s-]?time\s+password|verification\s+code|do\s+not\s+share|login\s+code|pin\s+is)\b/i;
  const promoKeywords = ["cashback offer", "win up to", "scratch card", "refer and earn", "bill reminder", "pre-approved loan"];

  const inferCategory = (merchant, direction, status) => {
    if (status === "REFUNDED" || status === "REVERSED") return "Refund";
    if (direction === "CREDIT") return "Income";
    const m = merchant.toLowerCase();
    if (/(coffee|cafe|blue tokai|starbucks|swiggy|zomato|pizza|biryani|bakery|chai)/.test(m)) return "Food & Dining";
    if (/(blinkit|zepto|instamart|bigbasket|dmart|grocery)/.test(m)) return "Groceries";
    if (/(uber|ola|rapido|metro|irctc|fuel|petrol|fastag)/.test(m)) return "Transport";
    if (/(amazon|flipkart|myntra|ajio|apple|croma|reliance)/.test(m)) return "Shopping";
    if (/(electricity|airtel|jio|broadband|bill|recharge|credit card|hdfc|icici|sbi|cred)/.test(m)) return "Bills & Utilities";
    if (/(rent|nobroker|society|hostel)/.test(m)) return "Housing & Rent";
    if (/(apollo|pharmacy|1mg|hospital|gym|doctor)/.test(m)) return "Health";
    if (/(netflix|spotify|hotstar|bookmyshow|pvr|prime)/.test(m)) return "Entertainment";
    return "Other";
  };

  const sha256Hex = async (str) => {
    if (window.crypto?.subtle) {
      const buf = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(str));
      return [...new Uint8Array(buf)].map((b) => b.toString(16).padStart(2, "0")).join("");
    }
    let h = 2166136261;
    for (let i = 0; i < str.length; i++) h = Math.imul(h ^ str.charCodeAt(i), 16777619);
    return (h >>> 0).toString(16).padStart(16, "0");
  };

  const cleanMerchant = (raw) => {
    if (!raw) return ["Unknown Merchant", false];
    const c = raw
      .replace(/\b(?:via|using|on|through|from your|upi|ref|utr|txn|transaction|a\/c|account|card)\b.*/i, "")
      .replace(/[.,;:!()\[\]]+$/, "")
      .replace(/\s+/g, " ")
      .trim();
    return c.length >= 2 ? [c.slice(0, 60), true] : ["Unknown Merchant", false];
  };

  const ingestNotification = async (pkg, rawText, postTime = Date.now()) => {
    const trace = [];
    const text = String(rawText || "").trim();

    const meta = getSourceMeta(pkg);
    if (!meta) {
      trace.push(`1. ALLOWLIST GATE: REJECTED (${pkg})`);
      trace.push("   → Not a payment or user-added app. Discarded immediately.");
      return { ok: false, trace };
    }
    trace.push(`1. ALLOWLIST GATE: PASSED (${meta.name}${meta.isCustom ? " · Custom" : ""})`);

    if (state.paused) { trace.push("2. TRACKING CHECK: PAUSED by user."); return { ok: false, trace }; }
    if (!isSourceEnabled(pkg)) { trace.push(`2. SOURCE CHECK: EXCLUDED (${meta.name}).`); return { ok: false, trace }; }
    trace.push("2. SOURCE CHECK: ACTIVE");

    if (otpGuardRegex.test(text)) { trace.push("3. OTP / PIN GUARD: BLOCKED sensitive message."); return { ok: false, trace }; }
    if (meta.isChatApp && !waGuardRegex.test(text)) { trace.push("3. CHAT GUARD: BLOCKED personal WhatsApp message."); return { ok: false, trace }; }
    if (!text) { trace.push("3. PARSER: IGNORED (empty alert)."); return { ok: false, trace }; }
    if (promoKeywords.some((k) => text.toLowerCase().includes(k))) { trace.push("3. PARSER: IGNORED (promo alert)."); return { ok: false, trace }; }
    if (meta.strictGuard && !strictSignalRegex.test(text)) { trace.push("3. STRICT GUARD: IGNORED (no payment keywords)."); return { ok: false, trace }; }

    const matches = [...text.matchAll(amountRegex)];
    if (!matches.length) { trace.push("3. PARSER: IGNORED (no INR amount found)."); return { ok: false, trace }; }
    const amounts = matches.map((m) => Math.round(parseFloat(m[1].replace(/,/g, "")) * 100)).filter((v) => Number.isFinite(v) && v > 0);
    const unique = [...new Set(amounts)];
    if (!unique.length) { trace.push("3. PARSER: IGNORED (invalid amount)."); return { ok: false, trace }; }
    if (unique.length > 1) { trace.push("3. PARSER: AMBIGUOUS (multiple amounts — refused to guess)."); return { ok: false, trace }; }

    const lower = text.toLowerCase();
    const status = /reversed|reversal/.test(lower) ? "REVERSED"
      : /refunded|refund /.test(lower) ? "REFUNDED"
      : /failed|declined|unsuccessful/.test(lower) ? "FAILED"
      : /pending|processing|awaited|initiated/.test(lower) ? "PENDING"
      : /paid|sent|received|credited|debited|completed|successful|bill paid/.test(lower) ? "NOTIFICATION_SUCCESS"
      : "UNVERIFIED";

    const direction = (status === "REFUNDED" || status === "REVERSED") ? "CREDIT"
      : /received|credited|sent you|paid you/.test(lower) ? "CREDIT"
      : /paid|sent|debited|spent|payment of|bill payment|charged/.test(lower) ? "DEBIT"
      : null;
    if (!direction) { trace.push("3. PARSER: AMBIGUOUS (direction unclear)."); return { ok: false, trace }; }

    const patterns = direction === "CREDIT"
      ? [/received\s+(?:₹|rs\.?|inr)\s*[\d,.]+\s+from\s+(.+)/i, /refund(?:ed)?\s+(?:of\s+)?(?:₹|rs\.?|inr)\s*[\d,.]+\s+from\s+(.+)/i, /(.+?)\s+(?:paid|sent)\s+you/i]
      : [/paid\s+(?:₹|rs\.?|inr)\s*[\d,.]+\s+(?:to|at)\s+(.+)/i, /debited\s+(?:with\s+|by\s+)?(?:₹|rs\.?|inr)\s*[\d,.]+\s+(?:at|to|towards|for)\s+(.+)/i, /payment\s+of\s+(?:₹|rs\.?|inr)\s*[\d,.]+\s+(?:to|for|at)\s+(.+?)(?:\s+failed|\s+pending|\s+successful|\s+is|$)/i, /sent\s+(?:₹|rs\.?|inr)\s*[\d,.]+\s+to\s+(.+)/i, /bill\s+payment\s+of\s+(?:₹|rs\.?|inr)\s*[\d,.]+\s+(?:for|to)\s+(.+?)(?:\s+successful|\s+failed|$)/i];
    let rawMerchant = null;
    for (const p of patterns) { const m = text.match(p); if (m?.[1]) { rawMerchant = m[1]; break; } }
    const [merchant, resolved] = cleanMerchant(rawMerchant);
    const refMatch = text.match(refRegex);
    const ref = refMatch ? refMatch[1].toUpperCase() : null;
    const category = inferCategory(merchant, direction, status);
    const confidence = Math.min(0.99, 0.52 + (resolved ? 0.2 : 0) + (ref ? 0.15 : 0) + (status !== "UNVERIFIED" ? 0.1 : 0));

    trace.push(`3. PARSER: MATCHED ${direction} ${money(unique[0])} → "${merchant}" [${category}]`);

    const bucket = Math.floor(postTime / 120000);
    const fpBase = ref
      ? `${pkg}|${direction}|INR|${unique[0]}|${ref}`
      : `${pkg}|${direction}|INR|${unique[0]}|${merchant.toLowerCase().replace(/[^a-z0-9]/g, "")}|${bucket}`;
    const fingerprint = await sha256Hex(fpBase);
    if (state.transactions.some((t) => t.fingerprint === fingerprint)) {
      trace.push(`4. DEDUP: DUPLICATE suppressed (fp=${fingerprint.slice(0, 12)}…)`);
      return { ok: false, trace };
    }
    trace.push(`4. DEDUP: UNIQUE (fp=${fingerprint.slice(0, 12)}…)`);

    const tx = {
      id: (crypto.randomUUID ? crypto.randomUUID() : `tx_${Date.now()}_${Math.random().toString(36).slice(2)}`),
      fingerprint,
      pkg,
      sourceName: meta.name,
      sourceBadge: meta.badge,
      sourceShort: meta.short,
      amountMinor: unique[0],
      merchant,
      merchantResolved: resolved,
      direction,
      status,
      category,
      ref,
      confidence,
      needsReview: !resolved || status === "UNVERIFIED",
      occurredAt: postTime,
      provenance: "NOTIFICATION_DERIVED",
    };

    state.transactions.unshift(tx);
    if (meta.isCustom) {
      const target = state.customApps.find((c) => c.pkg === pkg);
      if (target) { target.count = (target.count || 0) + 1; target.lastAt = Date.now(); }
    } else {
      state.sources[pkg].count = (state.sources[pkg].count || 0) + 1;
      state.sources[pkg].lastAt = Date.now();
    }
    saveState();

    trace.push("5. STORAGE: Saved normalized INR record. Raw alert discarded.");
    checkBudgetAlerts(true);
    renderAll();
    return { ok: true, trace, tx };
  };

  // =========================================================================
  // DAILY / WEEKLY / MONTHLY BUDGET EVALUATION + BROWSER ALERTS
  // =========================================================================
  const periodKeyFor = (period, date = new Date()) => {
    const y = date.getFullYear();
    const m = String(date.getMonth() + 1).padStart(2, "0");
    const d = String(date.getDate()).padStart(2, "0");
    if (period === "DAILY") return `${y}-${m}-${d}`;
    if (period === "WEEKLY") {
      const copy = new Date(date.getFullYear(), date.getMonth(), date.getDate());
      const day = copy.getDay() || 7; // Mon=1..Sun=7
      copy.setDate(copy.getDate() - (day - 1));
      return `W:${copy.getFullYear()}-${String(copy.getMonth() + 1).padStart(2, "0")}-${String(copy.getDate()).padStart(2, "0")}`;
    }
    return `${y}-${m}`;
  };

  const computeBudgetStatuses = () => {
    const now = new Date();
    return state.budgets.map((b) => {
      const period = b.period || "MONTHLY";
      const targetKey = periodKeyFor(period, now);
      const spent = state.transactions
        .filter((tx) => {
          if (tx.direction !== "DEBIT" || tx.status === "FAILED" || tx.status === "REVERSED") return false;
          if (b.category !== "OVERALL" && tx.category !== b.category) return false;
          return periodKeyFor(period, new Date(tx.occurredAt)) === targetKey;
        })
        .reduce((sum, tx) => sum + tx.amountMinor, 0);
      const ratio = b.limitMinor > 0 ? spent / b.limitMinor : 0;
      return { ...b, period, targetKey, spent, ratio, pct: Math.round(ratio * 100) };
    });
  };

  const checkBudgetAlerts = (fireSystemNotification = false) => {
    const statuses = computeBudgetStatuses();
    const activeAlerts = statuses.filter((s) => s.ratio >= 0.8);
    if (fireSystemNotification) {
      activeAlerts.forEach((s) => {
        const level = s.ratio > 1 ? "OVER" : "WARN";
        const key = `${s.id}:${s.targetKey}:${level}`;
        if (notifiedAlerts.has(key)) return;
        notifiedAlerts.add(key);
        const label = `${s.period} ${s.category === "OVERALL" ? "Total" : s.category}`;
        const msg = s.ratio > 1
          ? `Exceeded ${label} limit (${money(s.spent, false)} / ${money(s.limitMinor, false)})`
          : `Reached ${s.pct}% of ${label} limit (${money(s.spent, false)} / ${money(s.limitMinor, false)})`;
        showToast(msg);
        if ("Notification" in window && Notification.permission === "granted") {
          try { new Notification("My Expenz Limit Alert", { body: msg }); } catch {}
        }
      });
    }
    return activeAlerts;
  };

  // =========================================================================
  // ANALYTICS
  // =========================================================================
  const computeAnalytics = () => {
    const now = new Date();
    const ymKey = `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, "0")}`;
    const prevDate = new Date(now.getFullYear(), now.getMonth() - 1, 1);
    const prevKey = `${prevDate.getFullYear()}-${String(prevDate.getMonth() + 1).padStart(2, "0")}`;

    let curSpend = 0, prevSpend = 0, curIncome = 0, pending = 0;
    const catMap = new Map();
    const merchMap = new Map();
    const daily = new Array(now.getDate()).fill(0);
    const monthTotals = new Map();

    for (const tx of state.transactions) {
      const d = new Date(tx.occurredAt);
      const k = `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, "0")}`;
      if (tx.status === "PENDING" || tx.needsReview) pending++;
      if (tx.status === "FAILED" || tx.status === "REVERSED") continue;
      if (tx.direction === "CREDIT") { if (k === ymKey) curIncome += tx.amountMinor; continue; }

      monthTotals.set(k, (monthTotals.get(k) || 0) + tx.amountMinor);
      if (k === prevKey) prevSpend += tx.amountMinor;
      if (k === ymKey) {
        curSpend += tx.amountMinor;
        catMap.set(tx.category, (catMap.get(tx.category) || 0) + tx.amountMinor);
        const pm = merchMap.get(tx.merchant) || { amt: 0, count: 0 };
        merchMap.set(tx.merchant, { amt: pm.amt + tx.amountMinor, count: pm.count + 1 });
        daily[Math.min(Math.max(d.getDate() - 1, 0), daily.length - 1)] += tx.amountMinor;
      }
    }

    const cumulative = [];
    let run = 0;
    for (const val of daily) { run += val; cumulative.push(run / 100); }

    const categories = [...catMap.entries()].sort((a, b) => b[1] - a[1])
      .map(([name, amt]) => ({ name, amt, pct: curSpend > 0 ? Math.round((amt / curSpend) * 100) : 0 }));
    const topMerchants = [...merchMap.entries()].sort((a, b) => b[1].amt - a[1].amt).slice(0, 5)
      .map(([name, data]) => ({ name, ...data }));
    const series = [];
    for (let i = 5; i >= 0; i--) {
      const dt = new Date(now.getFullYear(), now.getMonth() - i, 1);
      const k = `${dt.getFullYear()}-${String(dt.getMonth() + 1).padStart(2, "0")}`;
      series.push({ label: dt.toLocaleDateString("en-IN", { month: "short" }), amt: monthTotals.get(k) || 0 });
    }
    const delta = prevSpend > 0 ? ((curSpend - prevSpend) / prevSpend) * 100 : null;
    const heatDays = daily.slice(-20);
    return { curSpend, prevSpend, curIncome, delta, pending, categories, cumulative, daily, heatDays, topMerchants, series };
  };

  // =========================================================================
  // RENDERERS
  // =========================================================================
  const chartColors = () => {
    const cs = getComputedStyle(document.documentElement);
    return ["--chart-1", "--chart-2", "--chart-3", "--chart-4", "--chart-5"].map((v) => cs.getPropertyValue(v).trim());
  };

  const renderTrendChart = (points) => {
    const wrap = document.getElementById("home-trend-chart");
    const w = 360, h = 92;
    const cs = getComputedStyle(document.documentElement);
    const stroke = cs.getPropertyValue("--chart-1").trim();
    const border = cs.getPropertyValue("--border-dashed").trim();

    if (!points.length || points.every((p) => p <= 0)) {
      wrap.innerHTML = `<svg viewBox="0 0 ${w} ${h}" preserveAspectRatio="none"><line x1="0" y1="70" x2="${w}" y2="70" stroke="${border}" stroke-width="2" stroke-dasharray="6 5" stroke-linecap="round"/></svg>`;
      return;
    }

    const data = points.length === 1 ? [0, points[0]] : points;
    const max = Math.max(...data, 1);
    const step = w / (data.length - 1);
    const pts = data.map((v, i) => [i * step, 14 + (h - 26) * (1 - v / max)]);
    let d = `M ${pts[0][0].toFixed(1)} ${pts[0][1].toFixed(1)}`;
    for (let i = 1; i < pts.length; i++) {
      const [px, py] = pts[i - 1], [cx, cy] = pts[i];
      const mx = ((px + cx) / 2).toFixed(1);
      d += ` C ${mx} ${py.toFixed(1)}, ${mx} ${cy.toFixed(1)}, ${cx.toFixed(1)} ${cy.toFixed(1)}`;
    }
    const [lx, ly] = pts[pts.length - 1];
    wrap.innerHTML = `<svg viewBox="0 0 ${w} ${h}" preserveAspectRatio="none">
      <defs><linearGradient id="areaGrad" x1="0" y1="0" x2="0" y2="1">
        <stop offset="0%" stop-color="${stroke}" stop-opacity="0.26"/>
        <stop offset="100%" stop-color="${stroke}" stop-opacity="0"/>
      </linearGradient></defs>
      <path d="${d} L ${w} ${h} L 0 ${h} Z" fill="url(#areaGrad)"/>
      <path d="${d}" fill="none" stroke="${stroke}" stroke-width="3" stroke-linecap="round"/>
      <circle cx="${lx}" cy="${ly}" r="7" fill="${stroke}" fill-opacity="0.28"/>
      <circle cx="${lx}" cy="${ly}" r="3.5" fill="${stroke}"/>
    </svg>`;
  };

  const makeTxRow = (tx) => {
    const btn = document.createElement("button");
    btn.type = "button";
    btn.className = "tx-row";
    btn.addEventListener("click", () => openTxDetail(tx.id));

    const badge = document.createElement("span");
    badge.className = `src-badge ${tx.sourceBadge}`;
    badge.textContent = tx.sourceShort;

    const mid = document.createElement("div");
    mid.className = "tx-mid";
    const t = document.createElement("strong"); t.textContent = tx.merchant;
    const s = document.createElement("span"); s.textContent = `${relTime(tx.occurredAt)} · ${tx.sourceName}`;
    mid.append(t, s);

    const right = document.createElement("div");
    right.className = "tx-right";
    const amt = document.createElement("strong");
    if (tx.direction === "CREDIT") amt.className = "credit";
    amt.textContent = `${tx.direction === "CREDIT" ? "+" : ""}${money(tx.amountMinor)}`;

    const tag = document.createElement("span");
    if (tx.status === "FAILED") { tag.className = "source-tag failed"; tag.textContent = "Failed"; }
    else if (tx.status === "PENDING") { tag.className = "source-tag pending"; tag.textContent = "Pending"; }
    else if (tx.status === "REFUNDED" || tx.status === "REVERSED") { tag.className = "source-tag refund"; tag.textContent = tx.status === "REFUNDED" ? "Refund" : "Reversed"; }
    else { tag.className = "source-tag"; tag.textContent = tx.category.split(" &")[0]; }

    right.append(amt, tag);
    btn.append(badge, mid, right);
    return btn;
  };

  const renderSimSelect = () => {
    const sel = document.getElementById("sim-package");
    const prev = sel.value;
    sel.innerHTML = [
      ...BUILT_IN_SOURCES.map((s) => `<option value="${s.pkg}">${s.name} (${s.group})</option>`),
      ...state.customApps.map((c) => `<option value="${c.pkg}">${c.name} (Custom)</option>`),
      `<option value="com.instagram.android">Instagram (NOT allowlisted — blocked)</option>`,
      `<option value="com.android.mms">SMS Messages (NOT allowlisted — blocked)</option>`,
    ].join("");
    if (prev && [...sel.options].some((o) => o.value === prev)) sel.value = prev;
  };

  const renderAll = () => {
    const a = computeAnalytics();
    const activeBuiltIn = BUILT_IN_SOURCES.filter((s) => state.sources[s.pkg]?.enabled).length;
    const activeCustom = state.customApps.filter((c) => c.enabled).length;
    const totalActive = activeBuiltIn + activeCustom;

    // Live ticker band + header pill
    document.getElementById("live-bar-text").textContent = state.paused
      ? "TRACKING PAUSED · TAP SETTINGS"
      : `ON-DEVICE · ${totalActive} APPS AUTO-COVERED`;

    const hPill = document.getElementById("header-tracking-pill");
    hPill.className = `status-pill ${state.paused ? "pill-warn" : "pill-green"}`;
    document.getElementById("header-tracking-text").textContent = state.paused ? "PAUSED" : `${totalActive} APPS ACTIVE`;

    document.getElementById("home-month-tag").textContent = new Date().toLocaleDateString("en-IN", { month: "short", year: "numeric" }).toUpperCase();
    document.getElementById("home-spend-total").textContent = money(a.curSpend, false);

    const deltaPill = document.getElementById("home-delta-pill");
    if (a.delta !== null) {
      deltaPill.textContent = `${a.delta >= 0 ? "+" : ""}${a.delta.toFixed(1)}% VS LAST MONTH`;
      deltaPill.className = `delta-pill ${a.delta > 0 ? "up" : "down"}`;
    } else {
      deltaPill.textContent = state.transactions.length ? "BASELINE MONTH · AUTO-TRACKED" : "WAITING FOR FIRST ALERT";
      deltaPill.className = "delta-pill";
    }

    // Live budget alert banner on Home when any daily/weekly/monthly limit >= 80%
    const alertSlot = document.getElementById("home-alert-slot");
    const alerts = checkBudgetAlerts(false);
    alertSlot.textContent = "";
    if (alerts.length > 0) {
      const top = alerts.sort((x, y) => y.ratio - x.ratio)[0];
      const isOver = top.ratio > 1;
      const banner = document.createElement("div");
      banner.className = `alert-banner${isOver ? " over" : ""}`;
      banner.innerHTML = `
        <div class="alert-banner-copy">
          <strong>${isOver ? "LIMIT EXCEEDED" : "APPROACHING LIMIT"} · ${top.period}</strong>
          <span>${top.category === "OVERALL" ? "Overall" : top.category}: ${money(top.spent, false)} of ${money(top.limitMinor, false)} (${top.pct}%)</span>
        </div>
        <button type="button" class="link-mono" id="alert-goto-budgets">VIEW</button>`;
      alertSlot.append(banner);
      banner.querySelector("#alert-goto-budgets").addEventListener("click", () => switchTab("budgets"));
    }

    renderTrendChart(a.cumulative);

    const stacked = document.getElementById("home-stacked-section");
    const pal = chartColors();
    if (a.categories.length > 0) {
      const top4 = a.categories.slice(0, 4);
      stacked.hidden = false;
      stacked.innerHTML = `
        <div class="stacked-bar">${top4.map((c, i) => `<div style="flex:${Math.max(c.pct, 2)};background:${pal[i]}"></div>`).join("")}</div>
        <div class="stacked-legend">${top4.map((c, i) => `
          <div class="legend-item">
            <span class="legend-top"><span class="legend-dot" style="background:${pal[i]}"></span>${c.name.split(" &")[0]}</span>
            <strong>${c.pct}%</strong>
          </div>`).join("")}</div>`;
    } else stacked.hidden = true;

    document.getElementById("home-metrics-grid").innerHTML = `
      <div class="card metric-tile"><span class="eyebrow">AUTO-DETECTED</span><strong>${state.transactions.length}</strong></div>
      <div class="card metric-tile"><span class="eyebrow">INCOME</span><strong class="green">${money(a.curIncome, false)}</strong></div>`;

    document.getElementById("home-recent-sub").textContent = a.pending > 0 ? `${a.pending} pending or needs review` : "Auto-detected from payment alerts";
    const recentWrap = document.getElementById("home-recent-list");
    recentWrap.textContent = "";
    if (!state.transactions.length) {
      const empty = document.createElement("div");
      empty.className = "card empty-card";
      empty.innerHTML = `
        <span class="eyebrow accent-eyebrow">READY</span>
        <h3>All ${totalActive} banks &amp; UPI apps are monitored</h3>
        <p>No manual selection needed. Trigger a sample payment notification to watch My Expenz parse, deduplicate, and chart it instantly.</p>
        <div class="empty-btn-row">
          <button type="button" class="btn-accent-pill" id="empty-sim-btn">TEST ALERT →</button>
          <button type="button" class="preset-btn" id="empty-add-btn">+ Add App</button>
        </div>`;
      recentWrap.append(empty);
      document.getElementById("empty-sim-btn").addEventListener("click", openSimDialog);
      document.getElementById("empty-add-btn").addEventListener("click", openAddAppDialog);
    } else {
      const card = document.createElement("div");
      card.className = "card tx-card";
      state.transactions.slice(0, 6).forEach((tx) => card.append(makeTxRow(tx)));
      recentWrap.append(card);
    }

    renderTransactionsTab();
    renderInsightsTab(a);
    renderBudgetsTab(a);
    renderSettingsTab(totalActive);
    renderSimSelect();
  };

  const renderTransactionsTab = () => {
    const q = (document.getElementById("tx-search").value || "").trim().toLowerCase();
    const srcChips = document.getElementById("tx-source-chips");
    const used = getAllMeta().filter((s) => state.transactions.some((t) => t.pkg === s.pkg));
    srcChips.innerHTML = `<button type="button" class="chip ${txSourceFilter === "all" ? "active" : ""}" data-src="all">All apps</button>` +
      used.map((s) => `<button type="button" class="chip ${txSourceFilter === s.pkg ? "active" : ""}" data-src="${s.pkg}">${s.name}</button>`).join("");
    srcChips.querySelectorAll("[data-src]").forEach((btn) => {
      btn.addEventListener("click", () => { txSourceFilter = btn.dataset.src; renderTransactionsTab(); });
    });

    const filtered = state.transactions.filter((tx) => {
      if (txMode === "DEBIT" && tx.direction !== "DEBIT") return false;
      if (txMode === "CREDIT" && tx.direction !== "CREDIT") return false;
      if (txMode === "pending" && tx.status !== "PENDING" && !tx.needsReview) return false;
      if (txSourceFilter !== "all" && tx.pkg !== txSourceFilter) return false;
      if (q && !`${tx.merchant} ${tx.category} ${tx.sourceName} ${tx.ref || ""}`.toLowerCase().includes(q)) return false;
      return true;
    });

    document.getElementById("tx-count-sub").textContent = `${filtered.length} of ${state.transactions.length} entries`;
    const box = document.getElementById("tx-list-container");
    box.textContent = "";
    if (!filtered.length) {
      box.innerHTML = `<div class="card empty-card"><h3>No matching transactions</h3><p>Use Test Alert to detect a payment notification or clear your active filters.</p></div>`;
      return;
    }
    const card = document.createElement("div");
    card.className = "card tx-card";
    filtered.forEach((tx) => card.append(makeTxRow(tx)));
    box.append(card);
  };

  const renderInsightsTab = (a) => {
    const wrap = document.getElementById("insights-content");
    if (!state.transactions.length) {
      wrap.innerHTML = `<div class="card empty-card"><span class="eyebrow">EMPTY</span><h3>Insights unlock automatically</h3><p>Once alerts are detected, your daily intensity grid, 6-month trend, categories, and top merchants appear here.</p></div>`;
      return;
    }
    const maxAmt = Math.max(...a.series.map((s) => s.amt), 1);
    const maxDay = Math.max(...a.heatDays, 1);
    const pal = chartColors();

    const heatCells = a.heatDays.map((v) => {
      if (v <= 0) return `<div class="heat-cell"></div>`;
      const r = v / maxDay;
      const lvl = r > 0.75 ? "l4" : r > 0.5 ? "l3" : r > 0.25 ? "l2" : "l1";
      return `<div class="heat-cell ${lvl}" title="${money(v, false)}"></div>`;
    }).join("");

    wrap.innerHTML = `
      <div class="stat-pair">
        <div class="card metric-tile"><span class="eyebrow">MONTH SPEND</span><strong>${money(a.curSpend, false)}</strong></div>
        <div class="card metric-tile"><span class="eyebrow">MONTH INCOME</span><strong class="green">${money(a.curIncome, false)}</strong></div>
      </div>
      <div class="card" style="margin-top:12px">
        <span class="eyebrow">SPENDING INTENSITY</span>
        <h3 class="card-h3" style="margin-top:4px">Recent daily activity</h3>
        <div class="heatmap-grid">${heatCells}</div>
      </div>
      <div class="card" style="margin-top:12px">
        <span class="eyebrow">6-MONTH TREND</span>
        <div class="bar-chart">
          ${a.series.map((p, i) => `<div class="bar-col"><div class="bar-rect ${i === a.series.length - 1 ? "latest" : ""}" style="height:${Math.max(5, Math.round((p.amt / maxAmt) * 100))}px"></div><span>${p.label}</span></div>`).join("")}
        </div>
      </div>
      ${a.categories.length ? `<div class="card" style="margin-top:12px">
        <span class="eyebrow">CATEGORIES</span>
        <div class="cat-list">
          ${a.categories.map((c, i) => `<div class="cat-line">
            <div class="cat-line-top"><span>${c.name}</span><strong>${money(c.amt, false)} (${c.pct}%)</strong></div>
            <div class="prog-track"><div class="prog-fill" style="width:${Math.max(c.pct, 3)}%;background:${pal[i % pal.length]}"></div></div>
          </div>`).join("")}
        </div>
      </div>` : ""}
      ${a.topMerchants.length ? `<div class="card" style="margin-top:12px">
        <span class="eyebrow">TOP MERCHANTS</span>
        <div class="cat-list">
          ${a.topMerchants.map((m) => `<div class="detail-kv"><span>${m.name} (${m.count}x)</span><strong>${money(m.amt, false)}</strong></div>`).join("")}
        </div>
      </div>` : ""}`;
  };

  const renderBudgetsTab = () => {
    const statusEl = document.getElementById("budget-notif-status");
    const alertBtn = document.getElementById("btn-enable-browser-alerts");
    if (!("Notification" in window)) {
      statusEl.textContent = "In-app alerts active at 80% & 100%";
      alertBtn.hidden = true;
    } else if (Notification.permission === "granted") {
      statusEl.textContent = "Browser + in-app alerts ON at 80% & 100%";
      alertBtn.textContent = "ALERTS ON";
      alertBtn.disabled = true;
    } else if (Notification.permission === "denied") {
      statusEl.textContent = "Browser alerts blocked — in-app alerts still ON";
      alertBtn.hidden = true;
    } else {
      statusEl.textContent = "In-app alerts ON · tap to enable OS alerts";
      alertBtn.hidden = false;
      alertBtn.disabled = false;
      alertBtn.textContent = "ENABLE ALERTS";
    }

    const wrap = document.getElementById("budgets-content");
    const statuses = computeBudgetStatuses();
    if (!statuses.length) {
      wrap.innerHTML = `<div class="card empty-card"><span class="eyebrow">NO LIMITS</span><h3>No limits set yet</h3><p>Set a Daily, Weekly, or Monthly cap to receive alerts when you hit 80% or 100%.</p></div>`;
      return;
    }
    wrap.textContent = "";
    statuses.forEach((b) => {
      const color = b.ratio > 1 ? "var(--error)" : b.ratio >= 0.8 ? "var(--warn)" : "var(--green)";
      const card = document.createElement("div");
      card.className = "card budget-card";
      card.style.marginBottom = "10px";
      card.innerHTML = `
        <div class="budget-card-head">
          <div>
            <span class="eyebrow accent-eyebrow">${b.period}</span>
            <strong style="display:block;margin-top:4px">${b.category === "OVERALL" ? "Overall Spending Limit" : b.category}</strong>
            <span class="row-sub">${money(b.spent, false)} of ${money(b.limitMinor, false)} (${b.pct}%)</span>
          </div>
          <button type="button" class="icon-ghost-btn" aria-label="Delete budget">✕</button>
        </div>
        <div class="prog-track"><div class="prog-fill" style="width:${Math.min(Math.max(b.pct, 2), 100)}%;background:${color}"></div></div>
        <span class="mono-xs" style="color:${color}">${b.ratio > 1 ? `${money(b.spent - b.limitMinor, false)} OVER LIMIT` : `${money(b.limitMinor - b.spent, false)} REMAINING`}</span>`;
      card.querySelector("button").addEventListener("click", () => {
        state.budgets = state.budgets.filter((x) => x.id !== b.id);
        saveState(); renderAll();
      });
      wrap.append(card);
    });
  };

  const renderSettingsTab = (totalActive) => {
    document.getElementById("toggle-master").checked = !state.paused;

    const pill = document.getElementById("settings-perm-pill");
    pill.className = `status-pill ${state.paused ? "pill-warn" : "pill-green"}`;
    document.getElementById("settings-perm-text").textContent = state.paused ? "ALL BANKS PAUSED" : "ALL BANKS ACTIVE";

    const btn = document.getElementById("btn-one-click-access");
    const title = document.getElementById("master-hero-title");
    const sub = document.getElementById("master-toggle-sub");
    if (state.paused) {
      title.textContent = "Enable all banks & UPI in one click";
      sub.textContent = "One tap activates every supported UPI app, wallet, bank, and custom app—no per-app permissions.";
      btn.innerHTML = `<span>Enable All Banks &amp; UPI (1 Click)</span><span>→</span>`;
      btn.className = "btn-primary-pill";
    } else {
      title.textContent = "All payment apps unlocked";
      sub.textContent = `Monitoring ${totalActive} apps automatically with one single permission.`;
      btn.textContent = "Pause All Automatic Tracking";
      btn.className = "btn-ghost-pill";
    }

    document.getElementById("covered-apps-summary").textContent = `${totalActive} apps auto-covered`;

    const groupsWrap = document.getElementById("covered-groups");
    groupsWrap.textContent = "";
    [
      { label: "UPI & Wallets", items: BUILT_IN_SOURCES.filter((s) => s.group === "UPI") },
      { label: "Major Banks", items: BUILT_IN_SOURCES.filter((s) => s.group === "Bank") },
      { label: "Opt-In Messaging", items: BUILT_IN_SOURCES.filter((s) => s.group === "Opt-in") },
    ].forEach((g) => {
      const block = document.createElement("div");
      block.className = "covered-group";
      const h = document.createElement("span");
      h.className = "eyebrow";
      h.textContent = `${g.label} (${g.items.filter((i) => state.sources[i.pkg]?.enabled).length}/${g.items.length})`;
      const wrap = document.createElement("div");
      wrap.className = "covered-pill-wrap";
      g.items.forEach((s) => {
        const cfg = state.sources[s.pkg] || { enabled: s.defaultEnabled, count: 0 };
        const tag = document.createElement("span");
        tag.className = `app-tag-pill${cfg.enabled ? "" : " off"}`;
        tag.innerHTML = `<span class="app-tag-dot"></span><span>${s.name}</span>${cfg.count > 0 ? `<span class="app-tag-count">${cfg.count}</span>` : ""}`;
        wrap.append(tag);
      });
      block.append(h, wrap);
      groupsWrap.append(block);
    });

    const customSec = document.getElementById("custom-apps-section");
    const customList = document.getElementById("custom-apps-list");
    if (state.customApps.length > 0) {
      customSec.hidden = false;
      customList.textContent = "";
      state.customApps.forEach((c) => {
        const row = document.createElement("div");
        row.className = "toggle-row";
        row.innerHTML = `
          <div class="toggle-row-left">
            <span class="src-badge src-cu">${c.short || c.name.slice(0, 2).toUpperCase()}</span>
            <div><strong>${c.name}</strong><span class="row-sub">${c.pkg} · ${c.count || 0} detected</span></div>
          </div>
          <div class="row-actions-right">
            <label class="switch"><input type="checkbox" ${c.enabled ? "checked" : ""}><span class="slider"></span></label>
            <button type="button" class="icon-ghost-btn" aria-label="Remove ${c.name}" style="width:28px;height:28px;font-size:11px">✕</button>
          </div>`;
        row.querySelector("input").addEventListener("change", (e) => { c.enabled = e.target.checked; saveState(); renderAll(); });
        row.querySelector("button").addEventListener("click", () => {
          state.customApps = state.customApps.filter((x) => x.pkg !== c.pkg);
          saveState(); renderAll(); showToast(`REMOVED ${c.name.toUpperCase()}`);
        });
        customList.append(row);
      });
    } else customSec.hidden = true;

    const trigger = document.getElementById("btn-toggle-manage");
    const drawer = document.getElementById("sources-drawer");
    trigger.setAttribute("aria-expanded", String(manageExpanded));
    drawer.hidden = !manageExpanded;

    const list = document.getElementById("sources-list");
    list.textContent = "";
    BUILT_IN_SOURCES.forEach((s) => {
      const cfg = state.sources[s.pkg] || { enabled: s.defaultEnabled, count: 0 };
      const row = document.createElement("div");
      row.className = "toggle-row";
      row.innerHTML = `
        <div class="toggle-row-left">
          <span class="src-badge ${s.badge}">${s.short}</span>
          <div><strong>${s.name}</strong><span class="row-sub">${s.group} · ${cfg.enabled ? `Active · ${cfg.count}` : s.isChatApp ? "Opt-in only" : "Excluded"}</span></div>
        </div>
        <label class="switch"><input type="checkbox" ${cfg.enabled ? "checked" : ""}><span class="slider"></span></label>`;
      row.querySelector("input").addEventListener("change", (e) => {
        state.sources[s.pkg] = { ...cfg, enabled: e.target.checked };
        saveState(); renderAll();
        showToast(`${s.name.toUpperCase()} ${e.target.checked ? "ENABLED" : "EXCLUDED"}`);
      });
      list.append(row);
    });
  };

  const renderQuickAddApps = () => {
    const wrap = document.getElementById("quick-add-apps");
    wrap.textContent = "";
    EXTRA_SUGGESTIONS.forEach((item) => {
      const exists = state.customApps.some((c) => c.pkg === item.pkg);
      const btn = document.createElement("button");
      btn.type = "button";
      btn.className = "preset-btn";
      btn.disabled = exists;
      btn.textContent = exists ? `✓ ${item.name}` : `+ ${item.name}`;
      btn.addEventListener("click", () => {
        addCustomApp(item.name, item.pkg);
        document.getElementById("add-app-dialog").close();
      });
      wrap.append(btn);
    });
  };

  const addCustomApp = (rawName, rawPkg) => {
    const name = rawName.trim();
    const pkg = rawPkg.trim().toLowerCase();
    if (name.length < 2 || !/^[a-z][a-z0-9_]*(\.[a-z0-9_]+)+$/.test(pkg)) {
      showToast("ENTER NAME & VALID PACKAGE ID");
      return false;
    }
    if (BUILT_IN_SOURCES.some((s) => s.pkg === pkg) || state.customApps.some((c) => c.pkg === pkg)) {
      showToast("ALREADY MONITORED");
      return false;
    }
    state.customApps.push({
      pkg, name,
      short: name.split(/\s+/).map((w) => w[0]).join("").slice(0, 2).toUpperCase(),
      enabled: true, count: 0, lastAt: null,
    });
    saveState(); renderAll(); showToast(`ADDED ${name.toUpperCase()}`);
    return true;
  };

  const openTxDetail = (id) => {
    const tx = state.transactions.find((t) => t.id === id);
    if (!tx) return;
    const dlg = document.getElementById("detail-dialog");
    const box = document.getElementById("detail-content");
    box.innerHTML = `
      <div class="sheet-head">
        <div>
          <span class="eyebrow accent-eyebrow">${tx.status.replace(/_/g, " ")}</span>
          <h2 id="detail-title" class="card-h2" style="font-size:26px;margin-top:4px">${tx.direction === "CREDIT" ? "+" : ""}${money(tx.amountMinor)}</h2>
          <p class="muted">${tx.merchant}</p>
        </div>
        <button type="button" class="icon-ghost-btn" id="detail-close">✕</button>
      </div>
      <div>
        <div class="detail-kv"><span>Source</span><strong>${tx.sourceName}</strong></div>
        <div class="detail-kv"><span>Category</span><strong>${tx.category}</strong></div>
        <div class="detail-kv"><span>Reference</span><strong>${tx.ref || "Not provided"}</strong></div>
        <div class="detail-kv"><span>Confidence</span><strong>${Math.round(tx.confidence * 100)}%</strong></div>
        <div class="detail-kv"><span>Fingerprint</span><strong>${tx.fingerprint.slice(0, 12)}…</strong></div>
      </div>
      <p class="body-sm muted">Notification-derived record. Confirm against bank statement for final settlement.</p>
      <button type="button" class="btn-danger-pill" id="detail-delete">Delete Transaction</button>`;
    box.querySelector("#detail-close").addEventListener("click", () => dlg.close());
    box.querySelector("#detail-delete").addEventListener("click", () => {
      state.transactions = state.transactions.filter((t) => t.id !== tx.id);
      saveState(); dlg.close(); renderAll(); showToast("DELETED");
    });
    dlg.showModal();
  };

  const openSimDialog = () => { renderSimSelect(); document.getElementById("sim-dialog").showModal(); };
  const openAddAppDialog = () => {
    renderQuickAddApps();
    document.getElementById("custom-app-name").value = "";
    document.getElementById("custom-app-pkg").value = "";
    document.getElementById("add-app-dialog").showModal();
  };

  const switchTab = (tab) => {
    document.querySelectorAll(".tab-panel").forEach((el) => { el.hidden = el.id !== `tab-${tab}`; });
    document.querySelectorAll(".nav-item").forEach((b) => b.classList.toggle("active", b.dataset.tab === tab));
    document.getElementById("screen-scroll").scrollTop = 0;
  };

  const enterApp = () => {
    state.onboardingDone = true;
    saveState();
    document.getElementById("view-onboarding").hidden = true;
    document.getElementById("main-app").hidden = false;
    renderAll();
  };

  // Wiring
  document.getElementById("btn-theme-global").addEventListener("click", () => setTheme(currentTheme() === "dark" ? "light" : "dark"));
  document.getElementById("btn-open-sim-bar").addEventListener("click", openSimDialog);
  document.getElementById("btn-enable-tracking").addEventListener("click", () => { state.paused = false; enterApp(); openSimDialog(); });
  document.getElementById("btn-maybe-later").addEventListener("click", enterApp);
  document.getElementById("header-tracking-pill").addEventListener("click", () => switchTab("settings"));
  document.getElementById("btn-view-all-tx").addEventListener("click", () => switchTab("transactions"));
  document.getElementById("btn-settings-back").addEventListener("click", () => switchTab("home"));
  document.getElementById("btn-open-add-app").addEventListener("click", openAddAppDialog);
  document.getElementById("btn-toggle-manage").addEventListener("click", () => {
    manageExpanded = !manageExpanded;
    const totalActive = BUILT_IN_SOURCES.filter((s) => state.sources[s.pkg]?.enabled).length + state.customApps.filter((c) => c.enabled).length;
    renderSettingsTab(totalActive);
  });
  const enableAllOneClick = () => {
    if (state.paused) {
      state.paused = false;
      BUILT_IN_SOURCES.filter((s) => !s.isChatApp).forEach((s) => {
        state.sources[s.pkg] = { ...(state.sources[s.pkg] || { count: 0, lastAt: null }), enabled: true };
      });
      state.customApps.forEach((c) => { c.enabled = true; });
      showToast("ALL BANKS & UPI ENABLED");
    } else {
      state.paused = true;
      showToast("TRACKING PAUSED");
    }
    saveState(); renderAll();
  };
  document.getElementById("btn-one-click-access").addEventListener("click", enableAllOneClick);
  document.getElementById("toggle-master").addEventListener("change", (e) => {
    state.paused = !e.target.checked;
    if (!state.paused) {
      BUILT_IN_SOURCES.filter((s) => !s.isChatApp).forEach((s) => {
        state.sources[s.pkg] = { ...(state.sources[s.pkg] || { count: 0, lastAt: null }), enabled: true };
      });
      state.customApps.forEach((c) => { c.enabled = true; });
    }
    saveState(); renderAll();
    showToast(state.paused ? "TRACKING PAUSED" : "ALL BANKS & UPI ACTIVE");
  });
  document.getElementById("btn-reopen-onboarding").addEventListener("click", () => {
    document.getElementById("main-app").hidden = true;
    document.getElementById("view-onboarding").hidden = false;
  });

  document.querySelectorAll(".nav-item").forEach((b) => b.addEventListener("click", () => switchTab(b.dataset.tab)));
  document.getElementById("tx-search").addEventListener("input", renderTransactionsTab);
  document.querySelectorAll("#tx-mode-chips [data-mode]").forEach((b) => b.addEventListener("click", () => {
    txMode = b.dataset.mode;
    document.querySelectorAll("#tx-mode-chips [data-mode]").forEach((x) => x.classList.toggle("active", x === b));
    renderTransactionsTab();
  }));
  document.querySelectorAll("[data-theme-pick]").forEach((b) => b.addEventListener("click", () => setTheme(b.dataset.themePick)));
  document.querySelectorAll("[data-close]").forEach((b) => b.addEventListener("click", () => document.getElementById(b.dataset.close).close()));
  document.getElementById("btn-save-custom-app").addEventListener("click", () => {
    if (addCustomApp(document.getElementById("custom-app-name").value, document.getElementById("custom-app-pkg").value)) {
      document.getElementById("add-app-dialog").close();
    }
  });

  document.querySelectorAll(".preset-btn").forEach((b) => b.addEventListener("click", () => {
    document.getElementById("sim-package").value = b.dataset.pkg;
    document.getElementById("sim-text").value = b.dataset.txt;
  }));

  document.getElementById("btn-run-sim").addEventListener("click", async () => {
    const res = await ingestNotification(document.getElementById("sim-package").value, document.getElementById("sim-text").value);
    const log = document.getElementById("pipeline-log");
    log.hidden = false;
    log.className = `pipeline-log ${res.ok ? "ok" : "blocked"}`;
    log.textContent = res.trace.join("\n");
    if (res.ok) showToast(`CAPTURED ${money(res.tx.amountMinor)}`);
  });

  document.getElementById("btn-seed-demo").addEventListener("click", async () => {
    const now = Date.now();
    const samples = [
      ["com.google.android.apps.nbu.paisa.user", "Paid ₹1,240 to Blue Tokai Coffee via UPI Ref 412345678901", now - 14 * 60000],
      ["com.phonepe.app", "Paid ₹680 to Swiggy Delivery. UTR 998877665544", now - 60 * 60000],
      ["net.one97.paytm", "Paid ₹420 to Uber India", now - 3 * 3600000],
      ["com.snapwork.hdfc", "Debited ₹3,890 at Amazon India via UPI Ref 887766554433", now - 26 * 3600000],
      ["com.google.android.apps.nbu.paisa.user", "Received ₹15,000 from Freelance Client", now - 50 * 3600000],
    ];
    let added = 0;
    for (const [pkg, txt, ts] of samples) { const r = await ingestNotification(pkg, txt, ts); if (r.ok) added++; }
    const log = document.getElementById("pipeline-log");
    log.hidden = false;
    log.className = "pipeline-log ok";
    log.textContent = `Simulated 5 UPI & Bank alerts → ${added} saved, ${5 - added} deduped/skipped.`;
    showToast(`CAPTURED ${added} ALERT(S)`);
  });

  const budgetScope = document.getElementById("budget-scope");
  budgetScope.innerHTML = `<option value="OVERALL">Overall Spending</option>` +
    CATEGORIES.filter((c) => c !== "Income" && c !== "Refund").map((c) => `<option value="${c}">${c}</option>`).join("");
  document.querySelectorAll("#budget-period-chips [data-period]").forEach((btn) => {
    btn.addEventListener("click", () => {
      selectedBudgetPeriod = btn.dataset.period;
      document.querySelectorAll("#budget-period-chips [data-period]").forEach((x) => x.classList.toggle("active", x === btn));
    });
  });
  document.getElementById("btn-enable-browser-alerts").addEventListener("click", async () => {
    if (!("Notification" in window)) return;
    const perm = await Notification.requestPermission();
    showToast(perm === "granted" ? "LIMIT ALERTS ENABLED" : "IN-APP ALERTS ACTIVE");
    renderBudgetsTab();
  });
  document.getElementById("btn-add-budget").addEventListener("click", () => { document.getElementById("budget-amount").value = ""; document.getElementById("budget-dialog").showModal(); });
  document.getElementById("btn-save-budget").addEventListener("click", () => {
    const val = parseFloat(document.getElementById("budget-amount").value);
    if (!Number.isFinite(val) || val <= 0) { showToast("ENTER A POSITIVE LIMIT"); return; }
    const cat = budgetScope.value;
    const id = `b_${selectedBudgetPeriod}_${cat}`;
    state.budgets = state.budgets.filter((b) => b.id !== id);
    state.budgets.push({ id, period: selectedBudgetPeriod, category: cat, limitMinor: Math.round(val * 100) });
    saveState(); document.getElementById("budget-dialog").close(); checkBudgetAlerts(true); renderAll(); showToast(`${selectedBudgetPeriod} LIMIT SAVED`);
  });

  document.getElementById("btn-export-csv").addEventListener("click", () => {
    if (!state.transactions.length) { showToast("NOTHING TO EXPORT"); return; }
    const esc = (v) => { const s = String(v ?? ""); return /[",\n\r]/.test(s) ? `"${s.replace(/"/g, '""')}"` : s; };
    const header = "occurred_at,direction,amount_inr,merchant,category,status,source_app,ref,fingerprint";
    const rows = state.transactions.map((t) => [
      new Date(t.occurredAt).toISOString(), t.direction, (t.amountMinor / 100).toFixed(2),
      t.merchant, t.category, t.status, t.sourceName, t.ref || "", t.fingerprint,
    ].map(esc).join(","));
    const blob = new Blob([[header, ...rows].join("\r\n")], { type: "text/csv;charset=utf-8" });
    const url = URL.createObjectURL(blob);
    const a = document.createElement("a"); a.href = url; a.download = `my-expenz-${new Date().toISOString().slice(0, 10)}.csv`; a.click();
    URL.revokeObjectURL(url); showToast(`EXPORTED ${state.transactions.length} ROW(S)`);
  });

  document.getElementById("btn-wipe-data").addEventListener("click", () => document.getElementById("wipe-dialog").showModal());
  document.getElementById("btn-confirm-wipe").addEventListener("click", () => {
    state.transactions = []; state.budgets = []; state.customApps = [];
    BUILT_IN_SOURCES.forEach((s) => { state.sources[s.pkg].count = 0; state.sources[s.pkg].lastAt = null; });
    saveState(); document.getElementById("wipe-dialog").close(); renderAll(); showToast("DATABASE CLEARED");
  });

  setTheme(currentTheme());
  if (state.onboardingDone) {
    document.getElementById("view-onboarding").hidden = true;
    document.getElementById("main-app").hidden = false;
  }
  renderAll();
})();
