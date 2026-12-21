(() => {
  const VAULT_KEY_NAME = "my-expenz-vault-aes-key-v1";
  const VAULT_BLOB_KEY = "my-expenz-vault-enc-v1";
  const THEME_KEY = "my-expenz-ui-theme";
  const SESSION_KEY = "my-expenz-session-mode";

  const CATEGORIES = [
    "Food & Dining", "Groceries", "Shopping", "Transport",
    "Bills & Utilities", "Housing & Rent", "Health", "Entertainment",
    "Education", "Income", "Refund", "Other",
  ];

  // Safe DOM builders (ZERO innerHTML anywhere)
  const el = (tag, className, text) => {
    const n = document.createElement(tag);
    if (className) n.className = className;
    if (text !== undefined && text !== null) n.textContent = String(text);
    return n;
  };
  const svgEl = (tag, attrs = {}) => {
    const n = document.createElementNS("http://www.w3.org/2000/svg", tag);
    Object.entries(attrs).forEach(([k, v]) => n.setAttribute(k, String(v)));
    return n;
  };
  const safeText = (value, maxLen = 60) =>
    String(value ?? "")
      .replace(/[\u0000-\u001F\u007F]/g, " ")
      .replace(/[<>]/g, "")
      .replace(/\s+/g, " ")
      .trim()
      .slice(0, maxLen);

  // AES-256-GCM Encrypted Local Vault
  const bytesToB64 = (b) => { let s = ""; for (let i = 0; i < b.length; i++) s += String.fromCharCode(b[i]); return btoa(s); };
  const b64ToBytes = (s) => { const bin = atob(s); const out = new Uint8Array(bin.length); for (let i = 0; i < bin.length; i++) out[i] = bin.charCodeAt(i); return out; };
  let vaultCryptoKey = null;

  const getVaultKey = async () => {
    if (!window.crypto?.subtle) return null;
    if (vaultCryptoKey) return vaultCryptoKey;
    try {
      const saved = localStorage.getItem(VAULT_KEY_NAME);
      if (saved) {
        vaultCryptoKey = await crypto.subtle.importKey("raw", b64ToBytes(saved), { name: "AES-GCM" }, false, ["encrypt", "decrypt"]);
        return vaultCryptoKey;
      }
      const key = await crypto.subtle.generateKey({ name: "AES-GCM", length: 256 }, true, ["encrypt", "decrypt"]);
      const raw = new Uint8Array(await crypto.subtle.exportKey("raw", key));
      localStorage.setItem(VAULT_KEY_NAME, bytesToB64(raw));
      vaultCryptoKey = await crypto.subtle.importKey("raw", raw, { name: "AES-GCM" }, false, ["encrypt", "decrypt"]);
      return vaultCryptoKey;
    } catch { return null; }
  };

  const defaultState = () => ({ transactions: [], budgets: [] });
  let state = defaultState();

  const saveState = async () => {
    try {
      const key = await getVaultKey();
      if (!key) return;
      const iv = crypto.getRandomValues(new Uint8Array(12));
      const ct = await crypto.subtle.encrypt({ name: "AES-GCM", iv }, key, new TextEncoder().encode(JSON.stringify(state)));
      localStorage.setItem(VAULT_BLOB_KEY, JSON.stringify({ v: 1, iv: bytesToB64(iv), ct: bytesToB64(new Uint8Array(ct)) }));
    } catch {}
  };

  const loadState = async () => {
    try {
      const raw = localStorage.getItem(VAULT_BLOB_KEY);
      if (!raw) return defaultState();
      const env = JSON.parse(raw);
      const key = await getVaultKey();
      if (!key || !env?.iv || !env?.ct) return defaultState();
      const pt = await crypto.subtle.decrypt({ name: "AES-GCM", iv: b64ToBytes(env.iv) }, key, b64ToBytes(env.ct));
      const parsed = JSON.parse(new TextDecoder().decode(pt));
      return {
        transactions: Array.isArray(parsed.transactions) ? parsed.transactions : [],
        budgets: Array.isArray(parsed.budgets) ? parsed.budgets : [],
      };
    } catch { return defaultState(); }
  };

  // Auth & Remote Config
  let remoteConfig = { googleAuthEnabled: false, googleClientId: null, groqEnabled: false };
  let auth = { mode: "guest", name: null, email: null, idToken: null };
  let pendingAction = null;
  let gisInitialized = false;
  let lastGisTheme = null;
  let txMode = "all";
  let selectedCategory = null;
  let selectedBudgetPeriod = "DAILY";
  const notifiedAlerts = new Set();
  let toastTimer;

  const isUnlocked = () => auth.mode === "google" || auth.mode === "local";
  const requireAuth = (fn) => {
    if (isUnlocked()) { fn(); return; }
    pendingAction = fn;
    openAuthDialog();
  };

  const decodeJwtPayload = (token) => {
    try {
      const p = String(token).split(".")[1];
      if (!p) return null;
      const b64 = p.replace(/-/g, "+").replace(/_/g, "/");
      return JSON.parse(atob(b64.padEnd(Math.ceil(b64.length / 4) * 4, "=")));
    } catch { return null; }
  };

  const loadRemoteConfig = async () => {
    try {
      const r = await fetch("/api/config", { cache: "no-store" });
      if (r.ok) remoteConfig = await r.json();
    } catch {}
    if (remoteConfig.googleAuthEnabled && remoteConfig.googleClientId) {
      if (!document.getElementById("gis-script")) {
        const s = document.createElement("script");
        s.id = "gis-script";
        s.src = "https://accounts.google.com/gsi/client";
        s.async = true;
        s.defer = true;
        s.onload = () => renderGoogleBtn();
        document.head.appendChild(s);
      }
    }
    updateLiveBadges();
  };

  const ensureGis = () => {
    if (!window.google?.accounts?.id || !remoteConfig.googleClientId) return false;
    if (!gisInitialized) {
      window.google.accounts.id.initialize({
        client_id: remoteConfig.googleClientId,
        auto_select: false,
        cancel_on_tap_outside: true,
        callback: (res) => {
          const p = decodeJwtPayload(res?.credential);
          if (!p?.email) { showToast("GOOGLE SIGN-IN FAILED"); return; }
          auth = {
            mode: "google",
            name: safeText(p.name || p.email, 40),
            email: safeText(p.email, 60),
            idToken: res.credential,
          };
          sessionStorage.setItem(SESSION_KEY, "google");
          document.getElementById("auth-dialog").close();
          showToast(`WELCOME ${auth.name.split(" ")[0].toUpperCase()}`);
          renderAll();
          if (pendingAction) { const fn = pendingAction; pendingAction = null; fn(); }
        },
      });
      try { window.google.accounts.id.disableAutoSelect(); } catch {}
      gisInitialized = true;
    }
    return true;
  };

  const renderGoogleBtn = () => {
    const slot = document.getElementById("google-btn-slot");
    const note = document.getElementById("auth-config-note");
    const wantedTheme = currentTheme() === "dark" ? "filled_black" : "outline";
    if (remoteConfig.googleAuthEnabled && remoteConfig.googleClientId && ensureGis()) {
      note.hidden = true;
      if (slot.childElementCount === 0 || lastGisTheme !== wantedTheme) {
        slot.textContent = "";
        const w = Math.min(300, Math.max(220, Math.floor(slot.clientWidth || 260)));
        window.google.accounts.id.renderButton(slot, {
          type: "standard", theme: wantedTheme, size: "large", text: "signin_with", shape: "pill", logo_alignment: "left", width: w,
        });
        lastGisTheme = wantedTheme;
      }
    } else if (!remoteConfig.googleAuthEnabled) {
      slot.textContent = "";
      note.hidden = false;
      note.textContent = "Google Sign-In is not configured. Add GOOGLE_CLIENT_ID in server environment variables.";
    }
  };

  const openAuthDialog = () => {
    const d = document.getElementById("auth-dialog");
    if (!d.open) d.showModal();
    renderGoogleBtn();
  };

  const updateLiveBadges = () => {
    const aiState = document.getElementById("ai-copilot-state");
    const lbl = document.getElementById("btn-run-batch-label");
    if (remoteConfig.groqEnabled && auth.mode === "google") {
      aiState.textContent = "GROQ LIVE";
      aiState.style.color = "var(--green)";
      lbl.textContent = "Extract All with Groq AI";
    } else if (remoteConfig.groqEnabled) {
      aiState.textContent = "SIGN IN FOR AI";
      aiState.style.color = "var(--text-muted)";
      lbl.textContent = "Extract Batch (Local / Sign in for AI)";
    } else {
      aiState.textContent = "LOCAL MODE";
      aiState.style.color = "var(--text-muted)";
      lbl.textContent = "Extract Batch Locally";
    }
  };

  // Helpers
  const money = (minor, decimals = true) =>
    new Intl.NumberFormat("en-IN", { style: "currency", currency: "INR", minimumFractionDigits: decimals ? 2 : 0, maximumFractionDigits: decimals ? 2 : 0 }).format((minor || 0) / 100);

  const relTime = (ms) => {
    const diff = Math.floor((Date.now() - ms) / 60000);
    if (diff < 1) return "Just now";
    if (diff < 60) return `${diff}m ago`;
    if (diff < 1440) return `${Math.floor(diff / 60)}h ago`;
    if (diff < 2880) return "Yesterday";
    return new Date(ms).toLocaleDateString("en-IN", { day: "numeric", month: "short" });
  };

  const showToast = (msg) => {
    const t = document.getElementById("toast");
    clearTimeout(toastTimer);
    t.textContent = safeText(msg, 90);
    t.hidden = false;
    toastTimer = setTimeout(() => { t.hidden = true; }, 2800);
  };

  const currentTheme = () => document.documentElement.dataset.theme || "dark";
  const setTheme = (theme) => {
    document.documentElement.dataset.theme = theme;
    const m = document.querySelector('meta[name="color-scheme"]');
    if (m) m.content = theme;
    try { localStorage.setItem(THEME_KEY, theme); } catch {}
    renderAll();
  };

  const sha256Hex = async (str) => {
    if (window.crypto?.subtle) {
      const buf = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(str));
      return [...new Uint8Array(buf)].map((b) => b.toString(16).padStart(2, "0")).join("");
    }
    return `h_${Date.now()}_${Math.random()}`;
  };

  // Local Fallback Line Parser (used when user chooses Local Vault instead of Google+Groq)
  const otpRe = /\b(?:otp|one[\s-]?time\s+password|verification\s+code|do\s+not\s+share|login\s+code|upi\s*pin|pin\s+is|cvv)\b/i;
  const amtRe = /(?:₹|rs\.?|inr)\s*([\d,]+(?:\.\d{1,2})?)/gi;
  const refRe = /(?:utr|upi\s*(?:ref|txn)?|txn\s*id|ref(?:erence)?)[:\s#-]*([A-Za-z0-9]{8,24})/i;
  const dateRe = /\b(\d{4}-\d{2}-\d{2})\b/;
  const txnSignalRe = /\b(?:paid|debited|credited|received|sent|spent|charged|refund(?:ed)?|reversed|upi|utr|a\/c|card|bill)\b/i;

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

  const parseBatchLocally = (rawText) => {
    const lines = String(rawText || "").split(/\r?\n/).map((l) => l.trim()).filter(Boolean);
    const items = [];
    let blockedOtps = 0;

    for (const line of lines.slice(0, 60)) {
      if (otpRe.test(line)) { blockedOtps++; continue; }
      if (!txnSignalRe.test(line)) continue;
      if (/^(?:hey|hi|bro|yo|pls)\b/i.test(line) && !/\b(?:utr|upi\s*ref|debited|credited|a\/c)\b/i.test(line)) continue;

      const amts = [...new Set([...line.matchAll(amtRe)].map((m) => Math.round(parseFloat(m[1].replace(/,/g, "")) * 100)).filter((v) => Number.isFinite(v) && v > 0))];
      if (amts.length !== 1) continue;

      const lower = line.toLowerCase();
      const status = /reversed/.test(lower) ? "REVERSED"
        : /refund/.test(lower) ? "REFUNDED"
        : /failed|declined/.test(lower) ? "FAILED"
        : /pending|processing/.test(lower) ? "PENDING"
        : "NOTIFICATION_SUCCESS";
      const direction = (status === "REFUNDED" || status === "REVERSED" || /received|credited/.test(lower)) ? "CREDIT" : "DEBIT";

      const mMatch = line.match(/(?:to|at|from)\s+([A-Za-z0-9 &.,'<>"/-]+?)(?:\s+(?:via|using|on|upi|ref|utr|failed|pending)|$)/i);
      const merchant = safeText(mMatch?.[1] || "Unknown Merchant", 60) || "Unknown Merchant";
      const ref = (line.match(refRe)?.[1] || "").toUpperCase() || null;
      const date = line.match(dateRe)?.[1] || null;
      items.push({ amountMinor: amts[0], direction, status, category: inferCategory(merchant, direction, status), merchant, ref, date });
    }
    return { items, blockedOtps };
  };

  const commitExtractedBatch = async (extractedList, engine) => {
    let added = 0, dupes = 0;
    for (const item of extractedList) {
      const safeMerchant = safeText(item.merchant || "Unknown Merchant", 60) || "Unknown Merchant";
      const occurredAt = item.date ? new Date(`${item.date}T12:00:00`).getTime() : Date.now();
      const validTime = Number.isFinite(occurredAt) ? occurredAt : Date.now();
      const fpBase = item.ref
        ? `${item.direction}|INR|${item.amountMinor}|${item.ref}`
        : `${item.direction}|INR|${item.amountMinor}|${safeMerchant.toLowerCase().replace(/[^a-z0-9]/g, "")}|${item.date || Math.floor(validTime / 86400000)}`;
      const fp = await sha256Hex(fpBase);
      if (state.transactions.some((t) => t.fingerprint === fp)) { dupes++; continue; }
      state.transactions.unshift({
        id: crypto.randomUUID ? crypto.randomUUID() : `tx_${Date.now()}_${Math.random()}`,
        fingerprint: fp,
        amountMinor: item.amountMinor,
        merchant: safeMerchant,
        direction: item.direction,
        status: item.status,
        category: item.category,
        ref: item.ref || null,
        engine,
        occurredAt: validTime,
      });
      added++;
    }
    state.transactions.sort((a, b) => b.occurredAt - a.occurredAt);
    await saveState();
    checkBudgetAlerts(true);
    renderAll();
    return { added, dupes };
  };

  // Run Batch Import (Groq AI when signed in with Google + GROQ_API_KEY, else clean local fallback)
  const runBatchImport = async () => {
    const raw = document.getElementById("batch-input").value.trim();
    const log = document.getElementById("batch-log");
    const btn = document.getElementById("btn-run-batch");
    if (!raw) { showToast("UPLOAD OR PASTE DATA FIRST"); return; }

    btn.disabled = true;
    log.hidden = false;
    log.className = "pipeline-log";
    log.textContent = "Processing statement & stripping OTP/PII...";

    try {
      let extracted = [];
      let engine = "LOCAL_PARSER";
      let note = "";

      if (remoteConfig.groqEnabled && auth.mode === "google" && auth.idToken) {
        const resp = await fetch("/api/ai-extract-batch", {
          method: "POST",
          headers: { "Content-Type": "application/json", Authorization: `Bearer ${auth.idToken}` },
          body: JSON.stringify({ text: raw.slice(0, 6000) }),
        });
        if (resp.ok) {
          const data = await resp.json();
          extracted = Array.isArray(data.transactions) ? data.transactions : [];
          engine = `GROQ (${data.model || "ai"})`;
        } else {
          const local = parseBatchLocally(raw);
          extracted = local.items;
          note = `Groq API returned ${resp.status} — fell back to local parser (${local.blockedOtps} OTP line(s) blocked).\n`;
        }
      } else {
        const local = parseBatchLocally(raw);
        extracted = local.items;
        note = `${local.blockedOtps} OTP/PIN line(s) blocked locally. Sign in with Google for Groq AI extraction.\n`;
      }

      if (!extracted.length) {
        log.className = "pipeline-log blocked";
        log.textContent = `${note}0 valid INR transactions found. Check formatting or ensure lines are not OTPs/chats.`;
        return;
      }

      const { added, dupes } = await commitExtractedBatch(extracted, engine);
      log.className = "pipeline-log ok";
      log.textContent = `${note}ENGINE: ${engine}\nSAVED: ${added} new transaction(s) (AES-256-GCM)\nDEDUPED: ${dupes} duplicate(s) skipped`;
      showToast(`IMPORTED ${added} TRANSACTION(S)`);
    } catch {
      log.className = "pipeline-log blocked";
      log.textContent = "Import failed. Check connection and try again.";
    } finally {
      btn.disabled = false;
    }
  };

  // Budgets & Alerts (Daily / Weekly / Monthly)
  const periodKeyFor = (period, date = new Date()) => {
    const y = date.getFullYear(), m = String(date.getMonth() + 1).padStart(2, "0"), d = String(date.getDate()).padStart(2, "0");
    if (period === "DAILY") return `${y}-${m}-${d}`;
    if (period === "WEEKLY") {
      const c = new Date(y, date.getMonth(), date.getDate());
      c.setDate(c.getDate() - ((c.getDay() || 7) - 1));
      return `W:${c.getFullYear()}-${String(c.getMonth() + 1).padStart(2, "0")}-${String(c.getDate()).padStart(2, "0")}`;
    }
    return `${y}-${m}`;
  };

  const computeBudgetStatuses = () => {
    const now = new Date();
    return state.budgets.map((b) => {
      const period = b.period || "MONTHLY";
      const tk = periodKeyFor(period, now);
      const spent = state.transactions
        .filter((tx) => tx.direction === "DEBIT" && tx.status !== "FAILED" && tx.status !== "REVERSED" &&
          (b.category === "OVERALL" || tx.category === b.category) && periodKeyFor(period, new Date(tx.occurredAt)) === tk)
        .reduce((s, tx) => s + tx.amountMinor, 0);
      const ratio = b.limitMinor > 0 ? spent / b.limitMinor : 0;
      return { ...b, period, tk, spent, ratio, pct: Math.round(ratio * 100) };
    });
  };

  const checkBudgetAlerts = (fireOs = false) => {
    const active = computeBudgetStatuses().filter((s) => s.ratio >= 0.8);
    if (fireOs) {
      active.forEach((s) => {
        const key = `${s.id}:${s.tk}:${s.ratio > 1 ? "OVER" : "WARN"}`;
        if (notifiedAlerts.has(key)) return;
        notifiedAlerts.add(key);
        const msg = s.ratio > 1
          ? `Exceeded ${s.period} ${s.category} (${money(s.spent, false)} / ${money(s.limitMinor, false)})`
          : `Reached ${s.pct}% of ${s.period} ${s.category}`;
        showToast(msg);
        if ("Notification" in window && Notification.permission === "granted") {
          try { new Notification("My Expenz Limit Alert", { body: msg }); } catch {}
        }
      });
    }
    return active;
  };

  // Analytics
  const computeAnalytics = () => {
    const now = new Date();
    const ym = `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, "0")}`;
    const prevD = new Date(now.getFullYear(), now.getMonth() - 1, 1);
    const prevYm = `${prevD.getFullYear()}-${String(prevD.getMonth() + 1).padStart(2, "0")}`;
    let curSpend = 0, prevSpend = 0, curIncome = 0;
    const catMap = new Map(), merchMap = new Map();
    const daily = new Array(now.getDate()).fill(0);

    for (const tx of state.transactions) {
      const d = new Date(tx.occurredAt);
      const k = `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, "0")}`;
      if (tx.status === "FAILED" || tx.status === "REVERSED") continue;
      if (tx.direction === "CREDIT") { if (k === ym) curIncome += tx.amountMinor; continue; }
      if (k === prevYm) prevSpend += tx.amountMinor;
      if (k === ym) {
        curSpend += tx.amountMinor;
        catMap.set(tx.category, (catMap.get(tx.category) || 0) + tx.amountMinor);
        const mp = merchMap.get(tx.merchant) || { amt: 0, count: 0 };
        merchMap.set(tx.merchant, { amt: mp.amt + tx.amountMinor, count: mp.count + 1 });
        daily[Math.min(Math.max(d.getDate() - 1, 0), daily.length - 1)] += tx.amountMinor;
      }
    }

    const cumulative = [];
    let r = 0;
    for (const v of daily) { r += v; cumulative.push(r / 100); }
    const categories = [...catMap.entries()].sort((a, b) => b[1] - a[1]).map(([name, amt]) => ({ name, amt, pct: curSpend > 0 ? Math.round((amt / curSpend) * 100) : 0 }));
    const topMerchants = [...merchMap.entries()].sort((a, b) => b[1].amt - a[1].amt).slice(0, 5).map(([name, v]) => ({ name, amountInr: Math.round(v.amt / 100), count: v.count }));
    const delta = prevSpend > 0 ? ((curSpend - prevSpend) / prevSpend) * 100 : null;
    const netFlow = curIncome - curSpend;
    const dailyAvg = now.getDate() > 0 ? Math.round(curSpend / now.getDate()) : 0;
    return { curSpend, curIncome, netFlow, dailyAvg, delta, categories, topMerchants, cumulative, heatDays: daily.slice(-20) };
  };

  // Safe Rendering (ZERO innerHTML)
  const renderTrendChart = (points) => {
    const wrap = document.getElementById("home-trend-chart");
    wrap.textContent = "";
    const w = 360, h = 84;
    const cs = getComputedStyle(document.documentElement);
    const stroke = cs.getPropertyValue("--chart-1").trim();
    const border = cs.getPropertyValue("--border-dashed").trim();
    const svg = svgEl("svg", { viewBox: `0 0 ${w} ${h}`, preserveAspectRatio: "none" });
    if (!points.length || points.every((p) => p <= 0)) {
      svg.append(svgEl("line", { x1: 0, y1: 62, x2: w, y2: 62, stroke: border, "stroke-width": 2, "stroke-dasharray": "6 5", "stroke-linecap": "round" }));
      wrap.append(svg); return;
    }
    const data = points.length === 1 ? [0, points[0]] : points;
    const max = Math.max(...data, 1), step = w / (data.length - 1);
    const pts = data.map((v, i) => [i * step, 12 + (h - 24) * (1 - v / max)]);
    let d = `M ${pts[0][0].toFixed(1)} ${pts[0][1].toFixed(1)}`;
    for (let i = 1; i < pts.length; i++) {
      const [px, py] = pts[i - 1], [cx, cy] = pts[i], mx = ((px + cx) / 2).toFixed(1);
      d += ` C ${mx} ${py.toFixed(1)}, ${mx} ${cy.toFixed(1)}, ${cx.toFixed(1)} ${cy.toFixed(1)}`;
    }
    const defs = svgEl("defs"), grad = svgEl("linearGradient", { id: "gArea", x1: 0, y1: 0, x2: 0, y2: 1 });
    grad.append(svgEl("stop", { offset: "0%", "stop-color": stroke, "stop-opacity": 0.25 }), svgEl("stop", { offset: "100%", "stop-color": stroke, "stop-opacity": 0 }));
    defs.append(grad); svg.append(defs);
    svg.append(svgEl("path", { d: `${d} L ${w} ${h} L 0 ${h} Z`, fill: "url(#gArea)" }), svgEl("path", { d, fill: "none", stroke, "stroke-width": 3, "stroke-linecap": "round" }));
    const [lx, ly] = pts[pts.length - 1];
    svg.append(svgEl("circle", { cx: lx, cy: ly, r: 6, fill: stroke, "fill-opacity": 0.28 }), svgEl("circle", { cx: lx, cy: ly, r: 3.5, fill: stroke }));
    wrap.append(svg);
  };

  const makeTxRow = (tx) => {
    const btn = el("button", "tx-row");
    btn.type = "button";
    btn.addEventListener("click", () => openTxDetail(tx.id));
    btn.append(el("span", "src-badge", (tx.category || "TX").slice(0, 2).toUpperCase()));
    const mid = el("div", "tx-mid");
    mid.append(el("strong", "", tx.merchant), el("span", "", `${relTime(tx.occurredAt)} · ${tx.category}`));
    const right = el("div", "tx-right");
    right.append(el("strong", tx.direction === "CREDIT" ? "credit" : "", `${tx.direction === "CREDIT" ? "+" : ""}${money(tx.amountMinor)}`));
    const tag = el("span", `source-tag${tx.status === "FAILED" ? " failed" : tx.status === "PENDING" ? " pending" : ""}`, tx.engine?.startsWith("GROQ") ? "AI" : tx.status === "NOTIFICATION_SUCCESS" ? "OK" : tx.status.replace("_", " "));
    right.append(tag);
    btn.append(mid, right);
    return btn;
  };

  const renderAll = () => {
    const a = computeAnalytics();
    const hAuth = document.getElementById("btn-auth-header");
    const cName = document.getElementById("ctrl-user-name");
    const cSub = document.getElementById("ctrl-user-sub");
    const cBtn = document.getElementById("btn-ctrl-auth");

    if (auth.mode === "google") {
      hAuth.textContent = auth.name.split(" ")[0];
      hAuth.className = "auth-pill signed-in";
      cName.textContent = auth.name;
      cSub.textContent = auth.email;
      cBtn.textContent = "SIGN OUT";
    } else if (auth.mode === "local") {
      hAuth.textContent = "LOCAL";
      hAuth.className = "auth-pill signed-in";
      cName.textContent = "Encrypted Local Vault";
      cSub.textContent = "AES-256-GCM on-device only";
      cBtn.textContent = "LOCK";
    } else {
      hAuth.textContent = "Sign in";
      hAuth.className = "auth-pill";
      cName.textContent = "Guest preview";
      cSub.textContent = "Sign in with Google for Groq AI & vault actions";
      cBtn.textContent = "SIGN IN";
    }

    document.getElementById("home-month-tag").textContent = `${new Date().toLocaleDateString("en-IN", { month: "short", year: "numeric" }).toUpperCase()} · INR`;
    document.getElementById("home-spend-total").textContent = money(a.curSpend, false);
    document.getElementById("home-count-val").textContent = String(state.transactions.length);
    document.getElementById("home-income-val").textContent = money(a.curIncome, false);
    const netEl = document.getElementById("home-net-val");
    netEl.textContent = `${a.netFlow > 0 ? "+" : ""}${money(a.netFlow, false)}`;
    netEl.className = a.netFlow > 0 ? "green" : a.netFlow < 0 ? "error" : "";
    document.getElementById("home-daily-avg-val").textContent = money(a.dailyAvg, false);
    const delta = document.getElementById("home-delta-pill");
    delta.textContent = a.delta !== null ? `${a.delta >= 0 ? "+" : ""}${a.delta.toFixed(1)}% VS LAST MONTH` : state.transactions.length ? "BASELINE MONTH" : "READY FOR DATA";
    delta.className = `delta-pill${a.delta !== null ? (a.delta > 0 ? " up" : " down") : ""}`;

    renderTrendChart(a.cumulative);

    const stacked = document.getElementById("home-stacked-section");
    stacked.textContent = "";
    if (a.categories.length) {
      stacked.hidden = false;
      const bar = el("div", "stacked-bar");
      const leg = el("div", "stacked-legend");
      const cs = getComputedStyle(document.documentElement);
      const pal = ["--chart-1", "--chart-2", "--chart-3", "--chart-4"].map((v) => cs.getPropertyValue(v).trim());
      a.categories.slice(0, 4).forEach((c, i) => {
        const seg = el("div"); seg.style.flex = String(Math.max(c.pct, 2)); seg.style.background = pal[i]; bar.append(seg);
        const item = el("div", "legend-item");
        const top = el("div", "legend-top");
        const dot = el("span", "legend-dot"); dot.style.background = pal[i];
        top.append(dot, document.createTextNode(c.name.split(" &")[0]));
        item.append(top, el("strong", "", `${c.pct}%`));
        leg.append(item);
      });
      stacked.append(bar, leg);
    } else stacked.hidden = true;

    // Ranked "Where Your Money Goes" category bars
    const leaksCard = document.getElementById("home-leaks-card");
    const leaksList = document.getElementById("home-leaks-list");
    leaksList.textContent = "";
    if (a.categories.length) {
      leaksCard.hidden = false;
      const cs = getComputedStyle(document.documentElement);
      const pal = ["--chart-1", "--chart-2", "--chart-3", "--chart-4"].map((v) => cs.getPropertyValue(v).trim());
      a.categories.slice(0, 5).forEach((c, i) => {
        const row = el("button", "leak-row");
        row.type = "button";
        row.addEventListener("click", () => {
          selectedCategory = c.name;
          txMode = "DEBIT";
          document.querySelectorAll("#tx-mode-chips [data-mode]").forEach((x) => x.classList.toggle("active", x.dataset.mode === "DEBIT"));
          renderActivityTab(computeAnalytics());
          switchTab("activity");
        });
        const top = el("div", "leak-top");
        top.append(el("strong", "", c.name), el("span", "leak-amt", `${money(c.amt, false)} · ${c.pct}%`));
        const track = el("div", "leak-track");
        const fill = el("div", "leak-fill");
        fill.style.width = `${Math.max(c.pct, 3)}%`;
        fill.style.background = pal[i % pal.length];
        track.append(fill);
        row.append(top, track);
        leaksList.append(row);
      });
    } else {
      leaksCard.hidden = true;
    }

    // Alert banner
    const alertSlot = document.getElementById("home-alert-slot");
    alertSlot.textContent = "";
    const alerts = checkBudgetAlerts(false);
    if (alerts.length) {
      const top = alerts.sort((x, y) => y.ratio - x.ratio)[0];
      const banner = el("div", `alert-banner${top.ratio > 1 ? " over" : ""}`);
      const copy = el("div", "alert-banner-copy");
      copy.append(el("strong", "", `${top.ratio > 1 ? "LIMIT EXCEEDED" : "APPROACHING LIMIT"} · ${top.period}`));
      copy.append(el("span", "", `${top.category}: ${money(top.spent, false)} / ${money(top.limitMinor, false)} (${top.pct}%)`));
      const vb = el("button", "link-mono", "VIEW"); vb.type = "button"; vb.addEventListener("click", () => switchTab("limits"));
      banner.append(copy, vb); alertSlot.append(banner);
    }

    const recentWrap = document.getElementById("home-recent-list");
    recentWrap.textContent = "";
    if (!state.transactions.length) {
      const empty = el("div", "card empty-card");
      empty.append(el("h3", "", "No transactions yet"));
      empty.append(el("p", "", "Tap 'Import Statement with AI' above or 'Preview with sample INR month' to see every chart, heatmap, limit, and AI answer come alive."));
      recentWrap.append(empty);
    } else {
      const card = el("div", "card tx-card");
      state.transactions.slice(0, 5).forEach((tx) => card.append(makeTxRow(tx)));
      recentWrap.append(card);
    }

    renderActivityTab(a);
    renderLimitsTab();
    updateLiveBadges();
  };

  const renderActivityTab = (a) => {
    const insSlot = document.getElementById("insights-compact-slot");
    insSlot.textContent = "";
    if (state.transactions.length) {
      const card = el("div", "card");
      card.append(el("span", "eyebrow", "RECENT DAILY INTENSITY"));
      const grid = el("div", "heatmap-grid");
      const maxD = Math.max(...a.heatDays, 1);
      a.heatDays.forEach((v) => {
        const lvl = v <= 0 ? "" : v / maxD > 0.75 ? " l4" : v / maxD > 0.5 ? " l3" : v / maxD > 0.25 ? " l2" : " l1";
        const cell = el("div", `heat-cell${lvl}`); cell.title = money(v, false); grid.append(cell);
      });
      card.append(grid); insSlot.append(card);
    }
    const catFilterRow = document.getElementById("active-category-filter");
    catFilterRow.textContent = "";
    if (selectedCategory) {
      catFilterRow.hidden = false;
      const pill = el("button", "filter-pill", `CATEGORY: ${selectedCategory} ×`);
      pill.type = "button";
      pill.setAttribute("aria-label", `Clear ${selectedCategory} category filter`);
      pill.addEventListener("click", () => {
        selectedCategory = null;
        renderActivityTab(computeAnalytics());
      });
      catFilterRow.append(pill);
    } else {
      catFilterRow.hidden = true;
    }

    const q = (document.getElementById("tx-search").value || "").trim().toLowerCase();
    const filtered = state.transactions.filter((tx) => {
      if (txMode === "DEBIT" && tx.direction !== "DEBIT") return false;
      if (txMode === "CREDIT" && tx.direction !== "CREDIT") return false;
      if (txMode === "pending" && tx.status !== "PENDING" && tx.status !== "UNVERIFIED") return false;
      if (selectedCategory && tx.category !== selectedCategory) return false;
      if (q && !`${tx.merchant} ${tx.category} ${tx.ref || ""}`.toLowerCase().includes(q)) return false;
      return true;
    });
    document.getElementById("tx-count-sub").textContent = `${filtered.length} of ${state.transactions.length} entries`;
    const box = document.getElementById("tx-list-container");
    box.textContent = "";
    if (!filtered.length) {
      const empty = el("div", "card empty-card");
      empty.append(el("h3", "", "No matching entries"), el("p", "", "Import a statement or clear active filters."));
      if (q || txMode !== "all" || selectedCategory) {
        const clr = el("button", "preset-btn", "Clear filters");
        clr.type = "button";
        clr.addEventListener("click", () => {
          document.getElementById("tx-search").value = "";
          txMode = "all";
          selectedCategory = null;
          document.querySelectorAll("#tx-mode-chips [data-mode]").forEach((x) => x.classList.toggle("active", x.dataset.mode === "all"));
          renderActivityTab(computeAnalytics());
        });
        empty.append(clr);
      }
      box.append(empty); return;
    }
    const card = el("div", "card tx-card");
    filtered.forEach((tx) => card.append(makeTxRow(tx)));
    box.append(card);
  };

  const renderLimitsTab = () => {
    const statusEl = document.getElementById("budget-notif-status");
    const btn = document.getElementById("btn-enable-browser-alerts");
    if (!("Notification" in window)) { statusEl.textContent = "In-app alerts ON at 80% & 100%"; btn.hidden = true; }
    else if (Notification.permission === "granted") { statusEl.textContent = "OS + in-app alerts ON at 80% & 100%"; btn.textContent = "ON"; btn.disabled = true; }
    else if (Notification.permission === "denied") { statusEl.textContent = "Browser alerts blocked — in-app ON"; btn.hidden = true; }
    else { statusEl.textContent = "Triggers at 80% & 100%"; btn.hidden = false; btn.disabled = false; btn.textContent = "ENABLE"; }

    const wrap = document.getElementById("budgets-content");
    wrap.textContent = "";
    const statuses = computeBudgetStatuses();
    if (!statuses.length) {
      const empty = el("div", "card empty-card");
      empty.append(el("h3", "", "No limits configured"), el("p", "", "Set a Daily, Weekly, or Monthly cap to get notified before you overspend."));
      wrap.append(empty); return;
    }
    statuses.forEach((b) => {
      const color = b.ratio > 1 ? "var(--error)" : b.ratio >= 0.8 ? "var(--warn)" : "var(--green)";
      const card = el("div", "card budget-card");
      const head = el("div", "budget-card-head");
      const info = el("div");
      info.append(el("span", "eyebrow accent-eyebrow", b.period));
      const t = el("strong", "row-title", b.category === "OVERALL" ? "Overall Spending" : b.category); t.style.marginTop = "4px";
      info.append(t, el("span", "sec-sub", `${money(b.spent, false)} / ${money(b.limitMinor, false)} (${b.pct}%)`));
      const del = el("button", "icon-ghost-btn", "✕"); del.type = "button";
      del.addEventListener("click", async () => { state.budgets = state.budgets.filter((x) => x.id !== b.id); await saveState(); renderAll(); });
      head.append(info, del);
      const track = el("div", "prog-track"), fill = el("div", "prog-fill");
      fill.style.width = `${Math.min(Math.max(b.pct, 2), 100)}%`; fill.style.background = color; track.append(fill);
      const st = el("span", "mono-xs", b.ratio > 1 ? `${money(b.spent - b.limitMinor, false)} OVER` : `${money(b.limitMinor - b.spent, false)} LEFT`);
      st.style.color = color;
      card.append(head, track, st); wrap.append(card);
    });
  };

  const openTxDetail = (id) => {
    const tx = state.transactions.find((t) => t.id === id); if (!tx) return;
    const dlg = document.getElementById("detail-dialog"), box = document.getElementById("detail-content");
    box.textContent = "";
    const head = el("div", "sheet-head"), left = el("div");
    left.append(el("span", "eyebrow accent-eyebrow", tx.status.replace(/_/g, " ")));
    const h = el("h2", "card-h2", `${tx.direction === "CREDIT" ? "+" : ""}${money(tx.amountMinor)}`); h.id = "detail-title"; h.style.fontSize = "26px";
    left.append(h, el("p", "muted", tx.merchant));
    const closeBtn = el("button", "icon-ghost-btn", "✕"); closeBtn.type = "button"; closeBtn.addEventListener("click", () => dlg.close());
    head.append(left, closeBtn); box.append(head);
    [["Reference", tx.ref || "Not provided"], ["Extractor", tx.engine || "LOCAL"], ["Date", new Date(tx.occurredAt).toLocaleDateString("en-IN", { day: "numeric", month: "short", year: "numeric" })], ["Fingerprint", `${tx.fingerprint.slice(0, 12)}…`]]
      .forEach(([k, v]) => { const row = el("div", "detail-kv"); row.append(el("span", "", k), el("strong", "", v)); box.append(row); });
    const editBox = el("div", "detail-edit-box");
    const catLbl = el("label", "eyebrow", "CATEGORY");
    catLbl.htmlFor = "detail-category-select";
    const editRow = el("div", "detail-edit-row");
    const sel = el("select", "sheet-input");
    sel.id = "detail-category-select";
    CATEGORIES.forEach((c) => {
      const opt = el("option", "", c);
      opt.value = c;
      if (c === tx.category) opt.selected = true;
      sel.append(opt);
    });
    const saveCat = el("button", "btn-accent-pill", "SAVE");
    saveCat.type = "button";
    saveCat.addEventListener("click", async () => {
      tx.category = sel.value;
      await saveState();
      checkBudgetAlerts(true);
      renderAll();
      dlg.close();
      showToast(`CATEGORY: ${tx.category.toUpperCase()}`);
    });
    editRow.append(sel, saveCat);
    editBox.append(catLbl, editRow);
    box.append(editBox);
    const del = el("button", "btn-danger-pill", "Delete Transaction"); del.type = "button";
    del.addEventListener("click", async () => { state.transactions = state.transactions.filter((t) => t.id !== tx.id); await saveState(); dlg.close(); renderAll(); showToast("DELETED"); });
    box.append(del); dlg.showModal();
  };

  const switchTab = (tab) => {
    if (!document.getElementById(`tab-${tab}`)) return;
    document.querySelectorAll(".tab-panel").forEach((p) => { p.hidden = p.id !== `tab-${tab}`; });
    document.querySelectorAll(".nav-item").forEach((b) => {
      const active = b.dataset.tab === tab;
      b.classList.toggle("active", active);
      if (active) b.setAttribute("aria-current", "page");
      else b.removeAttribute("aria-current");
    });
    document.getElementById("screen-scroll").scrollTop = 0;
  };

  // Sample batch (explicitly labeled preview button!)
  const SAMPLE_BATCH = [
    `${new Date().toISOString().slice(0, 10)}, Paid ₹1,240 to Blue Tokai Coffee via UPI Ref 412345678901`,
    `${new Date(Date.now() - 86400000).toISOString().slice(0, 10)}, A/c XX1234 debited Rs. 3,890 at Amazon India. UTR 998877665544`,
    `${new Date(Date.now() - 2 * 86400000).toISOString().slice(0, 10)}, Paid ₹680 to Swiggy Delivery via UPI`,
    `${new Date(Date.now() - 3 * 86400000).toISOString().slice(0, 10)}, Paid ₹420 to Uber India via UPI`,
    `${new Date(Date.now() - 4 * 86400000).toISOString().slice(0, 10)}, Received ₹25,000 from Freelance Client via UPI`,
  ].join("\n");

  // Events
  document.getElementById("btn-theme-global").addEventListener("click", () => setTheme(currentTheme() === "dark" ? "light" : "dark"));
  document.querySelectorAll(".nav-item").forEach((b) => b.addEventListener("click", () => switchTab(b.dataset.tab)));
  document.getElementById("btn-view-all-tx").addEventListener("click", () => switchTab("activity"));
  document.getElementById("btn-home-import").addEventListener("click", () => switchTab("import"));
  document.getElementById("btn-open-controls").addEventListener("click", () => document.getElementById("controls-dialog").showModal());
  document.querySelectorAll("[data-close]").forEach((b) => b.addEventListener("click", () => document.getElementById(b.dataset.close).close()));

  document.getElementById("btn-auth-header").addEventListener("click", () => isUnlocked() ? document.getElementById("controls-dialog").showModal() : openAuthDialog());
  document.getElementById("btn-ctrl-auth").addEventListener("click", () => {
    if (isUnlocked()) {
      auth = { mode: "guest", name: null, email: null, idToken: null };
      sessionStorage.removeItem(SESSION_KEY);
      if (window.google?.accounts?.id) try { window.google.accounts.id.disableAutoSelect(); } catch {}
      showToast("SIGNED OUT"); renderAll();
    } else { document.getElementById("controls-dialog").close(); openAuthDialog(); }
  });
  document.getElementById("btn-continue-local-vault").addEventListener("click", () => {
    auth = { mode: "local", name: "Local Vault", email: null, idToken: null };
    sessionStorage.setItem(SESSION_KEY, "local");
    document.getElementById("auth-dialog").close();
    showToast("LOCAL VAULT UNLOCKED");
    renderAll();
    if (pendingAction) { const fn = pendingAction; pendingAction = null; fn(); }
  });

  document.getElementById("btn-home-load-sample").addEventListener("click", () => requireAuth(async () => {
    const { items } = parseBatchLocally(SAMPLE_BATCH);
    const { added } = await commitExtractedBatch(items, "SAMPLE_PREVIEW");
    showToast(`LOADED ${added} SAMPLE INR ROWS`);
  }));

  document.getElementById("statement-file-input").addEventListener("change", async (e) => {
    const file = e.target.files?.[0];
    if (!file) return;
    if (file.size > 1_000_000) { showToast("FILE TOO LARGE (MAX 1MB)"); e.target.value = ""; return; }
    const text = await file.text();
    const truncated = text.length > 6000;
    document.getElementById("batch-input").value = text.slice(0, 6000);
    showToast(truncated ? `LOADED FIRST 6,000 CHARS OF ${file.name.slice(0, 18)}` : `LOADED ${file.name.slice(0, 24)}`);
    e.target.value = "";
  });

  document.getElementById("btn-fill-batch-sample").addEventListener("click", () => { document.getElementById("batch-input").value = SAMPLE_BATCH; });
  document.getElementById("btn-fill-xss-otp-sample").addEventListener("click", () => {
    document.getElementById("batch-input").value = [
      "Your OTP is 482910 for txn of ₹750. Do not share.",
      "Paid ₹99 to <img src=x onerror=alert(1)> via UPI",
      "Hey bro send me ₹500 for dinner tonight",
    ].join("\n");
  });
  document.getElementById("btn-run-batch").addEventListener("click", () => requireAuth(() => runBatchImport()));

  // Local summary fallback when Groq AI / Google Sign-In is not active
  const buildLocalInsightAnswer = (a) => {
    if (!state.transactions.length) {
      return "LOCAL SUMMARY\n• No entries yet — import a statement or load the sample month on Home first.\n• Sign in with Google for Groq AI recommendations.";
    }
    const lines = [
      "LOCAL SUMMARY (on-device vault)",
      `• This month: ${money(a.curSpend, false)} spent, ${money(a.curIncome, false)} income, ${a.netFlow >= 0 ? "+" : ""}${money(a.netFlow, false)} net (${money(a.dailyAvg, false)}/day avg).`,
    ];
    if (a.categories.length) {
      lines.push(`• Top leak: ${a.categories[0].name} — ${money(a.categories[0].amt, false)} (${a.categories[0].pct}% of spend).`);
    }
    if (a.topMerchants.length) {
      lines.push(`• Top merchant: ${a.topMerchants[0].name} — ₹${a.topMerchants[0].amountInr} (${a.topMerchants[0].count}x).`);
    }
    const alerts = computeBudgetStatuses().filter((b) => b.ratio >= 0.8);
    if (alerts.length) {
      lines.push(`• Active limit alerts: ${alerts.map((b) => `${b.period} ${b.category} (${b.pct}%)`).join(", ")}.`);
    } else if (state.budgets.length) {
      lines.push("• Limits: all configured caps are currently under 80%.");
    }
    lines.push("• Sign in with Google for personalized Groq AI answers.");
    return lines.join("\n");
  };

  // Ask My Expenz AI Copilot
  const askAi = async (q) => {
    const box = document.getElementById("ai-answer-box");
    const question = safeText(q, 260);
    if (!question) { showToast("ENTER A QUESTION"); return; }
    box.hidden = false;
    box.textContent = "Thinking with Groq AI...";

    const a = computeAnalytics();
    if (!remoteConfig.groqEnabled || auth.mode !== "google" || !auth.idToken) {
      box.textContent = buildLocalInsightAnswer(a);
      return;
    }

    const summary = {
      monthSpendInr: Math.round(a.curSpend / 100),
      monthIncomeInr: Math.round(a.curIncome / 100),
      totalEntries: state.transactions.length,
      topCategories: a.categories.slice(0, 6).map((c) => ({ name: c.name, amountInr: Math.round(c.amt / 100) })),
      topMerchants: a.topMerchants,
      activeLimits: computeBudgetStatuses().map((l) => ({ period: l.period, category: l.category, spentInr: Math.round(l.spent / 100), limitInr: Math.round(l.limitMinor / 100) })),
    };

    try {
      const r = await fetch("/api/ai-ask", {
        method: "POST",
        headers: { "Content-Type": "application/json", Authorization: `Bearer ${auth.idToken}` },
        body: JSON.stringify({ question, summary }),
      });
      if (r.ok) {
        const data = await r.json();
        box.textContent = safeText(data.answer, 1200);
      } else {
        const err = await r.json().catch(() => ({}));
        box.textContent = safeText(err.error || `AI error (${r.status})`, 200);
      }
    } catch {
      box.textContent = "Could not reach Groq AI endpoint right now.";
    }
  };

  document.getElementById("btn-ask-ai").addEventListener("click", () => requireAuth(() => askAi(document.getElementById("ai-question-input").value)));
  document.getElementById("ai-question-input").addEventListener("keydown", (e) => {
    if (e.key === "Enter") { e.preventDefault(); requireAuth(() => askAi(e.target.value)); }
  });
  document.querySelectorAll(".ai-quick").forEach((b) => b.addEventListener("click", () => {
    document.getElementById("ai-question-input").value = b.dataset.q;
    requireAuth(() => askAi(b.dataset.q));
  }));

  document.getElementById("tx-search").addEventListener("input", () => renderActivityTab(computeAnalytics()));
  document.querySelectorAll("#tx-mode-chips [data-mode]").forEach((b) => b.addEventListener("click", () => {
    txMode = b.dataset.mode;
    document.querySelectorAll("#tx-mode-chips [data-mode]").forEach((x) => x.classList.toggle("active", x === b));
    renderActivityTab(computeAnalytics());
  }));

  // Budgets
  const budgetScope = document.getElementById("budget-scope");
  const allOpt = el("option", "", "Overall Spending"); allOpt.value = "OVERALL"; budgetScope.append(allOpt);
  CATEGORIES.filter((c) => c !== "Income" && c !== "Refund").forEach((c) => { const o = el("option", "", c); o.value = c; budgetScope.append(o); });
  document.querySelectorAll("#budget-period-chips [data-period]").forEach((b) => b.addEventListener("click", () => {
    selectedBudgetPeriod = b.dataset.period;
    document.querySelectorAll("#budget-period-chips [data-period]").forEach((x) => x.classList.toggle("active", x === b));
  }));
  document.getElementById("btn-enable-browser-alerts").addEventListener("click", () => requireAuth(async () => {
    if (!("Notification" in window)) return;
    const perm = await Notification.requestPermission();
    showToast(perm === "granted" ? "ALERTS ENABLED" : "IN-APP ALERTS ON");
    renderLimitsTab();
  }));
  document.getElementById("btn-add-budget").addEventListener("click", () => requireAuth(() => { document.getElementById("budget-amount").value = ""; document.getElementById("budget-dialog").showModal(); }));
  document.getElementById("btn-save-budget").addEventListener("click", () => requireAuth(async () => {
    const val = parseFloat(document.getElementById("budget-amount").value);
    if (!Number.isFinite(val) || val <= 0) { showToast("ENTER A POSITIVE LIMIT"); return; }
    const cat = budgetScope.value, id = `b_${selectedBudgetPeriod}_${cat}`;
    state.budgets = state.budgets.filter((b) => b.id !== id);
    state.budgets.push({ id, period: selectedBudgetPeriod, category: cat, limitMinor: Math.round(val * 100) });
    await saveState(); document.getElementById("budget-dialog").close(); checkBudgetAlerts(true); renderAll(); showToast(`${selectedBudgetPeriod} LIMIT SAVED`);
  }));
  document.getElementById("budget-amount").addEventListener("keydown", (e) => {
    if (e.key === "Enter") { e.preventDefault(); document.getElementById("btn-save-budget").click(); }
  });

  // Fallback light-dismiss for browsers without <dialog closedby="any">
  if (!("closedBy" in HTMLDialogElement.prototype)) {
    document.querySelectorAll('dialog[closedby="any"]').forEach((dialog) => {
      dialog.addEventListener("click", (event) => {
        if (event.target !== dialog) return;
        const rect = dialog.getBoundingClientRect();
        const inside = rect.top <= event.clientY && event.clientY <= rect.top + rect.height && rect.left <= event.clientX && event.clientX <= rect.left + rect.width;
        if (!inside) dialog.close();
      });
    });
  }

  document.getElementById("btn-export-csv").addEventListener("click", () => requireAuth(() => {
    if (!state.transactions.length) { showToast("NOTHING TO EXPORT"); return; }
    const esc = (v) => {
      let s = safeText(String(v ?? ""), 120);
      if (/^[=+\-@\t\r]/.test(s)) s = `'${s}`;
      return /[",\n\r]/.test(s) ? `"${s.replace(/"/g, '""')}"` : s;
    };
    const header = "occurred_at,direction,amount_inr,merchant,category,status,ref,fingerprint";
    const rows = state.transactions.map((t) => [new Date(t.occurredAt).toISOString(), t.direction, (t.amountMinor / 100).toFixed(2), t.merchant, t.category, t.status, t.ref || "", t.fingerprint].map(esc).join(","));
    const blob = new Blob([[header, ...rows].join("\r\n")], { type: "text/csv;charset=utf-8" });
    const url = URL.createObjectURL(blob), a = document.createElement("a");
    a.href = url; a.download = `my-expenz-${new Date().toISOString().slice(0, 10)}.csv`; a.click(); URL.revokeObjectURL(url);
    showToast(`EXPORTED ${state.transactions.length} ROW(S)`);
  }));
  document.getElementById("btn-wipe-data").addEventListener("click", () => requireAuth(() => { document.getElementById("controls-dialog").close(); document.getElementById("wipe-dialog").showModal(); }));
  document.getElementById("btn-confirm-wipe").addEventListener("click", async () => {
    state = defaultState(); vaultCryptoKey = null;
    try { localStorage.removeItem(VAULT_BLOB_KEY); localStorage.removeItem(VAULT_KEY_NAME); } catch {}
    document.getElementById("wipe-dialog").close(); renderAll(); showToast("VAULT WIPED");
  });

  // Boot
  (async () => {
    if (sessionStorage.getItem(SESSION_KEY) === "local") auth = { mode: "local", name: "Local Vault", email: null, idToken: null };
    state = await loadState();
    setTheme(currentTheme());
    await loadRemoteConfig();
  })();
})();
