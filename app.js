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

  // =========================================================================
  // SAFE DOM HELPERS (ZERO innerHTML — immune to stored/reflected XSS)
  // =========================================================================
  const el = (tag, className, text) => {
    const node = document.createElement(tag);
    if (className) node.className = className;
    if (text !== undefined && text !== null) node.textContent = String(text);
    return node;
  };

  const svgEl = (tag, attrs = {}) => {
    const node = document.createElementNS("http://www.w3.org/2000/svg", tag);
    Object.entries(attrs).forEach(([k, v]) => node.setAttribute(k, String(v)));
    return node;
  };

  const safeText = (value, maxLen = 60) =>
    String(value ?? "")
      .replace(/[\u0000-\u001F\u007F]/g, " ")
      .replace(/[<>]/g, "")
      .replace(/\s+/g, " ")
      .trim()
      .slice(0, maxLen);

  // =========================================================================
  // REAL WEB CRYPTO AES-256-GCM LOCAL VAULT ENCRYPTION
  // =========================================================================
  const bytesToB64 = (bytes) => {
    let bin = "";
    for (let i = 0; i < bytes.length; i++) bin += String.fromCharCode(bytes[i]);
    return btoa(bin);
  };
  const b64ToBytes = (b64) => {
    const bin = atob(b64);
    const out = new Uint8Array(bin.length);
    for (let i = 0; i < bin.length; i++) out[i] = bin.charCodeAt(i);
    return out;
  };

  let vaultCryptoKey = null;

  const getOrCreateVaultKey = async () => {
    if (!window.crypto?.subtle) return null;
    if (vaultCryptoKey) return vaultCryptoKey;
    try {
      const saved = localStorage.getItem(VAULT_KEY_NAME);
      if (saved) {
        const raw = b64ToBytes(saved);
        vaultCryptoKey = await crypto.subtle.importKey("raw", raw, { name: "AES-GCM" }, false, ["encrypt", "decrypt"]);
        return vaultCryptoKey;
      }
      const key = await crypto.subtle.generateKey({ name: "AES-GCM", length: 256 }, true, ["encrypt", "decrypt"]);
      const exported = new Uint8Array(await crypto.subtle.exportKey("raw", key));
      localStorage.setItem(VAULT_KEY_NAME, bytesToB64(exported));
      vaultCryptoKey = await crypto.subtle.importKey("raw", exported, { name: "AES-GCM" }, false, ["encrypt", "decrypt"]);
      return vaultCryptoKey;
    } catch {
      return null;
    }
  };

  const defaultState = () => ({
    paused: false,
    transactions: [],
    budgets: [],
  });

  const saveEncryptedState = async () => {
    const json = JSON.stringify(state);
    try {
      const key = await getOrCreateVaultKey();
      if (!key) return;
      const iv = crypto.getRandomValues(new Uint8Array(12));
      const ct = await crypto.subtle.encrypt({ name: "AES-GCM", iv }, key, new TextEncoder().encode(json));
      localStorage.setItem(VAULT_BLOB_KEY, JSON.stringify({ v: 1, iv: bytesToB64(iv), ct: bytesToB64(new Uint8Array(ct)) }));
    } catch {}
  };

  const loadEncryptedState = async () => {
    try {
      const raw = localStorage.getItem(VAULT_BLOB_KEY);
      if (!raw) return defaultState();
      const envelope = JSON.parse(raw);
      const key = await getOrCreateVaultKey();
      if (!key || !envelope?.iv || !envelope?.ct) return defaultState();
      const pt = await crypto.subtle.decrypt(
        { name: "AES-GCM", iv: b64ToBytes(envelope.iv) },
        key,
        b64ToBytes(envelope.ct)
      );
      const parsed = JSON.parse(new TextDecoder().decode(pt));
      return {
        paused: Boolean(parsed.paused),
        transactions: Array.isArray(parsed.transactions) ? parsed.transactions : [],
        budgets: Array.isArray(parsed.budgets) ? parsed.budgets : [],
      };
    } catch {
      return defaultState();
    }
  };

  // =========================================================================
  // AUTH STATE (Google Identity Services via /api/config + Local Vault option)
  // =========================================================================
  let remoteConfig = { googleAuthEnabled: false, googleClientId: null, groqEnabled: false };
  let auth = { mode: "guest", name: null, email: null, idToken: null }; // mode: guest | local | google
  let pendingAction = null;
  let state = defaultState();
  let txMode = "all";
  let selectedBudgetPeriod = "DAILY";
  const notifiedAlerts = new Set();
  let toastTimer;

  const isUnlocked = () => auth.mode === "google" || auth.mode === "local";

  const requireAuth = (action) => {
    if (isUnlocked()) {
      action();
      return;
    }
    pendingAction = action;
    openAuthDialog();
  };

  const decodeJwtPayloadSafe = (token) => {
    try {
      const parts = String(token).split(".");
      if (parts.length !== 3) return null;
      const b64 = parts[1].replace(/-/g, "+").replace(/_/g, "/");
      const json = atob(b64.padEnd(Math.ceil(b64.length / 4) * 4, "="));
      return JSON.parse(json);
    } catch {
      return null;
    }
  };

  const loadRemoteConfig = async () => {
    try {
      const res = await fetch("/api/config", { cache: "no-store" });
      if (res.ok) remoteConfig = await res.json();
    } catch {}
    updateAiBadge();
    if (remoteConfig.googleAuthEnabled && remoteConfig.googleClientId) {
      injectGoogleIdentityScript();
    }
  };

  const injectGoogleIdentityScript = () => {
    if (document.getElementById("gis-script")) return;
    const s = document.createElement("script");
    s.id = "gis-script";
    s.src = "https://accounts.google.com/gsi/client";
    s.async = true;
    s.defer = true;
    s.onload = () => renderGoogleButton();
    document.head.appendChild(s);
  };

  let gisInitialized = false;
  let lastGisTheme = null;

  const ensureGisInitialized = () => {
    if (!window.google?.accounts?.id || !remoteConfig.googleClientId) return false;
    if (!gisInitialized) {
      window.google.accounts.id.initialize({
        client_id: remoteConfig.googleClientId,
        auto_select: false,
        cancel_on_tap_outside: true,
        callback: (response) => {
          const payload = decodeJwtPayloadSafe(response?.credential);
          if (!payload?.email) {
            showToast("GOOGLE SIGN-IN FAILED");
            return;
          }
          auth = {
            mode: "google",
            name: safeText(payload.name || payload.email, 40),
            email: safeText(payload.email, 60),
            idToken: response.credential,
          };
          sessionStorage.setItem(SESSION_KEY, "google");
          document.getElementById("auth-dialog").close();
          showToast(`SIGNED IN AS ${auth.name.toUpperCase()}`);
          renderAll();
          if (pendingAction) { const fn = pendingAction; pendingAction = null; fn(); }
        },
      });
      // Prevent Google from silently auto-selecting any previously used account
      try { window.google.accounts.id.disableAutoSelect(); } catch {}
      gisInitialized = true;
    }
    return true;
  };

  const renderGoogleButton = () => {
    const slot = document.getElementById("google-btn-slot");
    const note = document.getElementById("auth-config-note");
    const wantedTheme = currentTheme() === "dark" ? "filled_black" : "outline";

    if (remoteConfig.googleAuthEnabled && remoteConfig.googleClientId && ensureGisInitialized()) {
      note.hidden = true;
      if (slot.childElementCount === 0 || lastGisTheme !== wantedTheme) {
        slot.textContent = "";
        const btnWidth = Math.min(300, Math.max(220, Math.floor(slot.clientWidth || 260)));
        window.google.accounts.id.renderButton(slot, {
          type: "standard",
          theme: wantedTheme,
          size: "large",
          text: "signin_with",
          shape: "pill",
          logo_alignment: "left",
          width: btnWidth,
        });
        lastGisTheme = wantedTheme;
      }
    } else if (!remoteConfig.googleAuthEnabled) {
      slot.textContent = "";
      note.hidden = false;
      note.textContent = "Google Sign-In is not configured on this deployment yet. Add GOOGLE_CLIENT_ID in Vercel Environment Variables to enable real Google OAuth.";
    }
  };

  const openAuthDialog = () => {
    const dlg = document.getElementById("auth-dialog");
    if (!dlg.open) dlg.showModal();
    renderGoogleButton();
  };

  const updateAiBadge = () => {
    const badge = document.getElementById("ctrl-ai-badge");
    const sub = document.getElementById("ctrl-ai-sub");
    if (remoteConfig.groqEnabled && remoteConfig.googleAuthEnabled) {
      badge.textContent = "READY";
      badge.style.color = "var(--green)";
      sub.textContent = "Server-side Groq proxy active (PII stripped first)";
    } else {
      badge.textContent = "LOCAL REGEX";
      badge.style.color = "var(--text-muted)";
      sub.textContent = "Add GROQ_API_KEY + GOOGLE_CLIENT_ID in Vercel env to enable AI fallback";
    }
  };

  // =========================================================================
  // FORMATTING & THEME
  // =========================================================================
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
    document.querySelectorAll("[data-theme-pick]").forEach((b) => b.classList.toggle("active", b.dataset.themePick === theme));
    renderAll();
  };

  // =========================================================================
  // ZERO-CONFIG UNIVERSAL CLASSIFIER (NO manual app picking!)
  // =========================================================================
  const amountRegex = /(?:₹|rs\.?|inr)\s*([\d,]+(?:\.\d{1,2})?)/gi;
  const refRegex = /(?:utr|upi\s*(?:ref(?:erence)?|txn)?(?:\s*(?:id|no\.?|number))?|txn\s*(?:id|no\.?)|transaction\s*id|ref(?:erence)?\s*(?:id|no\.?)?)[:\s#-]*([A-Za-z0-9]{8,24})/i;
  const txnSignalRegex = /\b(?:paid|debited|credited|received|sent|spent|charged|refund(?:ed)?|reversed|bill\s+payment|upi|utr|txn|transaction|a\/c|account|card|neft|imps|rtgs)\b/i;
  const otpGuardRegex = /\b(?:otp|one[\s-]?time\s+password|verification\s+code|do\s+not\s+share|login\s+code|upi\s*pin|pin\s+is|cvv)\b/i;
  const casualChatRegex = /^(?:hey|hi|bro|yo|pls|please|can you)\b/i;
  const promoRegex = /\b(?:cashback offer|win up to|scratch card|refer and earn|pre-approved loan|bill reminder)\b/i;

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
    return `fnv_${Date.now()}`;
  };

  const cleanMerchant = (raw) => {
    if (!raw) return ["Unknown Merchant", false];
    const cleaned = safeText(
      raw
        .replace(/\b(?:via|using|on|through|from your|upi|ref|utr|txn|transaction|a\/c|account|card)\b.*/i, "")
        .replace(/[.,;:!()\[\]]+$/, ""),
      60
    );
    return cleaned.length >= 2 ? [cleaned, true] : ["Unknown Merchant", false];
  };

  const classifyAlert = async (rawText, postTime = Date.now()) => {
    const trace = [];
    const text = String(rawText || "").trim().slice(0, 400);

    if (state.paused) { trace.push("1. TRACKING PAUSED: ignored."); return { ok: false, trace }; }
    if (!text) { trace.push("1. EMPTY ALERT: ignored."); return { ok: false, trace }; }

    if (otpGuardRegex.test(text)) {
      trace.push("1. OTP/PIN GUARD: BLOCKED sensitive verification alert.");
      trace.push("   → Never stored, logged, or sent to AI.");
      return { ok: false, trace };
    }
    if (promoRegex.test(text)) {
      trace.push("1. PROMO GUARD: IGNORED marketing notification.");
      return { ok: false, trace };
    }
    if (casualChatRegex.test(text) && !/\b(?:utr|upi\s*ref|debited|credited|a\/c)\b/i.test(text)) {
      trace.push("1. CHAT GUARD: BLOCKED casual conversation message.");
      return { ok: false, trace };
    }
    if (!txnSignalRegex.test(text)) {
      trace.push("1. SIGNAL CHECK: IGNORED (not a payment or bank event).");
      return { ok: false, trace };
    }
    trace.push("1. SMART SIGNAL CHECK: PASSED (auto-recognized without app selection)");

    const matches = [...text.matchAll(amountRegex)];
    const amounts = [...new Set(matches.map((m) => Math.round(parseFloat(m[1].replace(/,/g, "")) * 100)).filter((n) => Number.isFinite(n) && n > 0))];

    let parsed = null;
    let engine = "LOCAL_REGEX";

    if (amounts.length === 1) {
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

      if (direction) {
        const patterns = direction === "CREDIT"
          ? [/received\s+(?:₹|rs\.?|inr)\s*[\d,.]+\s+from\s+(.+)/i, /refund(?:ed)?\s+(?:of\s+)?(?:₹|rs\.?|inr)\s*[\d,.]+\s+from\s+(.+)/i]
          : [/paid\s+(?:₹|rs\.?|inr)\s*[\d,.]+\s+(?:to|at)\s+(.+)/i, /debited\s+(?:with\s+|by\s+)?(?:₹|rs\.?|inr)\s*[\d,.]+\s+(?:at|to|towards|for)\s+(.+)/i, /payment\s+of\s+(?:₹|rs\.?|inr)\s*[\d,.]+\s+(?:to|for|at)\s+(.+?)(?:\s+failed|\s+pending|\s+successful|$)/i, /sent\s+(?:₹|rs\.?|inr)\s*[\d,.]+\s+to\s+(.+)/i];
        let rawM = null;
        for (const p of patterns) { const m = text.match(p); if (m?.[1]) { rawM = m[1]; break; } }
        const [merchant, resolved] = cleanMerchant(rawM);
        const refM = text.match(refRegex);
        const ref = refM ? safeText(refM[1].toUpperCase(), 24) : null;
        parsed = {
          amountMinor: amounts[0],
          direction,
          status,
          category: inferCategory(merchant, direction, status),
          merchant,
          merchantResolved: resolved,
          ref,
        };
      }
    }

    // Optional server-side Groq fallback when regex is ambiguous & signed in with Google
    if (!parsed && remoteConfig.groqEnabled && auth.mode === "google" && auth.idToken) {
      trace.push("2. AI FALLBACK: Sending PII-redacted text to /api/ai-parse...");
      try {
        const resp = await fetch("/api/ai-parse", {
          method: "POST",
          headers: {
            "Content-Type": "application/json",
            Authorization: `Bearer ${auth.idToken}`,
          },
          body: JSON.stringify({ text }),
        });
        if (resp.status === 429) {
          trace.push("   → Rate limited (429). Please slow down.");
          return { ok: false, trace };
        }
        if (resp.ok) {
          const data = await resp.json();
          if (data?.matched && data.transaction) {
            parsed = { ...data.transaction, merchantResolved: true };
            engine = "GROQ_AI_PROXY";
          }
        }
      } catch {
        trace.push("   → AI fallback unreachable.");
      }
    }

    if (!parsed) {
      trace.push("2. PARSER: AMBIGUOUS — refused to guess amount or direction.");
      return { ok: false, trace };
    }

    const sanitizedMerchant = safeText(parsed.merchant || "Unknown Merchant", 60) || "Unknown Merchant";
    trace.push(`2. PARSED (${engine}): ${parsed.direction} ${money(parsed.amountMinor)} → "${sanitizedMerchant}" [${parsed.category}]`);

    const bucket = Math.floor(postTime / 120000);
    const fpBase = parsed.ref
      ? `${parsed.direction}|INR|${parsed.amountMinor}|${parsed.ref}`
      : `${parsed.direction}|INR|${parsed.amountMinor}|${sanitizedMerchant.toLowerCase().replace(/[^a-z0-9]/g, "")}|${bucket}`;
    const fingerprint = await sha256Hex(fpBase);
    if (state.transactions.some((t) => t.fingerprint === fingerprint)) {
      trace.push(`3. DEDUP: DUPLICATE suppressed (fp=${fingerprint.slice(0, 12)}…)`);
      return { ok: false, trace };
    }

    const tx = {
      id: (crypto.randomUUID ? crypto.randomUUID() : `tx_${Date.now()}`),
      fingerprint,
      amountMinor: parsed.amountMinor,
      merchant: sanitizedMerchant,
      merchantResolved: Boolean(parsed.merchantResolved),
      direction: parsed.direction,
      status: parsed.status,
      category: parsed.category,
      ref: parsed.ref || null,
      engine,
      needsReview: !parsed.merchantResolved || parsed.status === "UNVERIFIED",
      occurredAt: postTime,
    };

    state.transactions.unshift(tx);
    await saveEncryptedState();
    trace.push("3. VAULT: Encrypted (AES-256-GCM) and saved. Raw alert discarded.");
    checkBudgetAlerts(true);
    renderAll();
    return { ok: true, trace, tx };
  };

  // =========================================================================
  // DAILY / WEEKLY / MONTHLY BUDGET ALERTS
  // =========================================================================
  const periodKeyFor = (period, date = new Date()) => {
    const y = date.getFullYear();
    const m = String(date.getMonth() + 1).padStart(2, "0");
    const d = String(date.getDate()).padStart(2, "0");
    if (period === "DAILY") return `${y}-${m}-${d}`;
    if (period === "WEEKLY") {
      const c = new Date(date.getFullYear(), date.getMonth(), date.getDate());
      const day = c.getDay() || 7;
      c.setDate(c.getDate() - (day - 1));
      return `W:${c.getFullYear()}-${String(c.getMonth() + 1).padStart(2, "0")}-${String(c.getDate()).padStart(2, "0")}`;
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

  const checkBudgetAlerts = (fireNotification = false) => {
    const active = computeBudgetStatuses().filter((s) => s.ratio >= 0.8);
    if (fireNotification) {
      active.forEach((s) => {
        const level = s.ratio > 1 ? "OVER" : "WARN";
        const key = `${s.id}:${s.targetKey}:${level}`;
        if (notifiedAlerts.has(key)) return;
        notifiedAlerts.add(key);
        const label = `${s.period} ${s.category === "OVERALL" ? "Total" : s.category}`;
        const msg = s.ratio > 1
          ? `Exceeded ${label} (${money(s.spent, false)} / ${money(s.limitMinor, false)})`
          : `Reached ${s.pct}% of ${label} (${money(s.spent, false)} / ${money(s.limitMinor, false)})`;
        showToast(msg);
        if ("Notification" in window && Notification.permission === "granted") {
          try { new Notification("My Expenz Limit Alert", { body: msg }); } catch {}
        }
      });
    }
    return active;
  };

  // =========================================================================
  // ANALYTICS
  // =========================================================================
  const computeAnalytics = () => {
    const now = new Date();
    const ymKey = `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, "0")}`;
    const prevDate = new Date(now.getFullYear(), now.getMonth() - 1, 1);
    const prevKey = `${prevDate.getFullYear()}-${String(prevDate.getMonth() + 1).padStart(2, "0")}`;

    let curSpend = 0, prevSpend = 0, curIncome = 0;
    const catMap = new Map();
    const daily = new Array(now.getDate()).fill(0);

    for (const tx of state.transactions) {
      const d = new Date(tx.occurredAt);
      const k = `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, "0")}`;
      if (tx.status === "FAILED" || tx.status === "REVERSED") continue;
      if (tx.direction === "CREDIT") { if (k === ymKey) curIncome += tx.amountMinor; continue; }
      if (k === prevKey) prevSpend += tx.amountMinor;
      if (k === ymKey) {
        curSpend += tx.amountMinor;
        catMap.set(tx.category, (catMap.get(tx.category) || 0) + tx.amountMinor);
        daily[Math.min(Math.max(d.getDate() - 1, 0), daily.length - 1)] += tx.amountMinor;
      }
    }

    const cumulative = [];
    let run = 0;
    for (const v of daily) { run += v; cumulative.push(run / 100); }
    const categories = [...catMap.entries()].sort((a, b) => b[1] - a[1])
      .map(([name, amt]) => ({ name, amt, pct: curSpend > 0 ? Math.round((amt / curSpend) * 100) : 0 }));
    const delta = prevSpend > 0 ? ((curSpend - prevSpend) / prevSpend) * 100 : null;
    return { curSpend, curIncome, delta, categories, cumulative, heatDays: daily.slice(-20) };
  };

  // =========================================================================
  // SAFE RENDERERS (ZERO innerHTML!)
  // =========================================================================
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
      wrap.append(svg);
      return;
    }

    const data = points.length === 1 ? [0, points[0]] : points;
    const max = Math.max(...data, 1);
    const step = w / (data.length - 1);
    const pts = data.map((v, i) => [i * step, 12 + (h - 24) * (1 - v / max)]);
    let d = `M ${pts[0][0].toFixed(1)} ${pts[0][1].toFixed(1)}`;
    for (let i = 1; i < pts.length; i++) {
      const [px, py] = pts[i - 1], [cx, cy] = pts[i];
      const mx = ((px + cx) / 2).toFixed(1);
      d += ` C ${mx} ${py.toFixed(1)}, ${mx} ${cy.toFixed(1)}, ${cx.toFixed(1)} ${cy.toFixed(1)}`;
    }
    const defs = svgEl("defs");
    const grad = svgEl("linearGradient", { id: "gArea", x1: 0, y1: 0, x2: 0, y2: 1 });
    grad.append(svgEl("stop", { offset: "0%", "stop-color": stroke, "stop-opacity": 0.25 }));
    grad.append(svgEl("stop", { offset: "100%", "stop-color": stroke, "stop-opacity": 0 }));
    defs.append(grad);
    svg.append(defs);
    svg.append(svgEl("path", { d: `${d} L ${w} ${h} L 0 ${h} Z`, fill: "url(#gArea)" }));
    svg.append(svgEl("path", { d, fill: "none", stroke, "stroke-width": 3, "stroke-linecap": "round" }));
    const [lx, ly] = pts[pts.length - 1];
    svg.append(svgEl("circle", { cx: lx, cy: ly, r: 6, fill: stroke, "fill-opacity": 0.28 }));
    svg.append(svgEl("circle", { cx: lx, cy: ly, r: 3.5, fill: stroke }));
    wrap.append(svg);
  };

  const makeTxRow = (tx) => {
    const btn = el("button", "tx-row");
    btn.type = "button";
    btn.addEventListener("click", () => openTxDetail(tx.id));

    btn.append(el("span", "src-badge", (tx.category || "TX").slice(0, 2).toUpperCase()));
    const mid = el("div", "tx-mid");
    mid.append(el("strong", "", tx.merchant));
    mid.append(el("span", "", `${relTime(tx.occurredAt)} · ${tx.engine === "GROQ_AI_PROXY" ? "AI" : "Auto"}`));

    const right = el("div", "tx-right");
    const amt = el("strong", tx.direction === "CREDIT" ? "credit" : "", `${tx.direction === "CREDIT" ? "+" : ""}${money(tx.amountMinor)}`);
    const tag = el("span", `source-tag${tx.status === "FAILED" ? " failed" : tx.status === "PENDING" ? " pending" : ""}`, tx.status === "NOTIFICATION_SUCCESS" ? tx.category.split(" &")[0] : tx.status.replace("_", " "));
    right.append(amt, tag);

    btn.append(mid, right);
    return btn;
  };

  const renderAll = () => {
    const a = computeAnalytics();

    // Auth UI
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
      hAuth.textContent = "LOCAL VAULT";
      hAuth.className = "auth-pill signed-in";
      cName.textContent = "Encrypted Local Vault";
      cSub.textContent = "AES-256-GCM on-device only";
      cBtn.textContent = "LOCK";
    } else {
      hAuth.textContent = "Sign in";
      hAuth.className = "auth-pill";
      cName.textContent = "Guest preview";
      cSub.textContent = "Sign in with Google to unlock protected actions";
      cBtn.textContent = "SIGN IN";
    }

    // Home
    document.getElementById("home-month-tag").textContent = new Date().toLocaleDateString("en-IN", { month: "short", year: "numeric" }).toUpperCase();
    document.getElementById("home-spend-total").textContent = money(a.curSpend, false);
    document.getElementById("home-count-val").textContent = String(state.transactions.length);
    document.getElementById("home-income-val").textContent = money(a.curIncome, false);

    const deltaPill = document.getElementById("home-delta-pill");
    if (a.delta !== null) {
      deltaPill.textContent = `${a.delta >= 0 ? "+" : ""}${a.delta.toFixed(1)}% VS LAST MONTH`;
      deltaPill.className = `delta-pill ${a.delta > 0 ? "up" : "down"}`;
    } else {
      deltaPill.textContent = state.transactions.length ? "BASELINE MONTH" : "READY TO TRACK";
      deltaPill.className = "delta-pill";
    }

    const ctaLabel = document.getElementById("btn-home-primary-label");
    const ctaTitle = document.getElementById("home-cta-title");
    if (!isUnlocked()) {
      ctaTitle.textContent = "Universal Auto-Tracking";
      ctaLabel.textContent = "Sign in & Activate";
    } else if (state.paused) {
      ctaTitle.textContent = "Tracking Paused";
      ctaLabel.textContent = "Resume Auto-Tracking";
    } else {
      ctaTitle.textContent = "Auto-Tracking Active";
      ctaLabel.textContent = "Test Universal Classifier";
    }

    renderTrendChart(a.cumulative);

    // Home alert banner
    const alertSlot = document.getElementById("home-alert-slot");
    alertSlot.textContent = "";
    const alerts = checkBudgetAlerts(false);
    if (alerts.length > 0) {
      const top = alerts.sort((x, y) => y.ratio - x.ratio)[0];
      const banner = el("div", `alert-banner${top.ratio > 1 ? " over" : ""}`);
      const copy = el("div", "alert-banner-copy");
      copy.append(el("strong", "", `${top.ratio > 1 ? "LIMIT EXCEEDED" : "APPROACHING LIMIT"} · ${top.period}`));
      copy.append(el("span", "", `${top.category === "OVERALL" ? "Overall" : top.category}: ${money(top.spent, false)} / ${money(top.limitMinor, false)} (${top.pct}%)`));
      const viewBtn = el("button", "link-mono", "VIEW");
      viewBtn.type = "button";
      viewBtn.addEventListener("click", () => switchTab("limits"));
      banner.append(copy, viewBtn);
      alertSlot.append(banner);
    }

    // Home recent list (compact — max 4!)
    const recentWrap = document.getElementById("home-recent-list");
    recentWrap.textContent = "";
    if (!state.transactions.length) {
      const empty = el("div", "card empty-card");
      empty.append(el("h3", "", "No transactions yet"));
      empty.append(el("p", "", "Once enabled, UPI & bank alerts are auto-classified and saved inside your AES-256-GCM encrypted vault."));
      recentWrap.append(empty);
    } else {
      const card = el("div", "card tx-card");
      state.transactions.slice(0, 4).forEach((tx) => card.append(makeTxRow(tx)));
      recentWrap.append(card);
    }

    // Activity & compact Insights
    renderActivityTab(a);
    renderLimitsTab();
    document.getElementById("toggle-master").checked = !state.paused;
    document.getElementById("ctrl-track-sub").textContent = state.paused ? "Paused — incoming alerts ignored" : "Detects any bank or UPI alert automatically";
    document.getElementById("live-bar-text").textContent = state.paused ? "PAUSED · AES-256-GCM · INR" : "AES-256-GCM · ZERO-XSS · INR";
  };

  const renderActivityTab = (a) => {
    const insSlot = document.getElementById("insights-compact-slot");
    insSlot.textContent = "";
    if (state.transactions.length > 0) {
      const card = el("div", "card");
      card.append(el("span", "eyebrow", "RECENT DAILY INTENSITY"));
      const grid = el("div", "heatmap-grid");
      const maxD = Math.max(...a.heatDays, 1);
      a.heatDays.forEach((v) => {
        const lvl = v <= 0 ? "" : v / maxD > 0.75 ? " l4" : v / maxD > 0.5 ? " l3" : v / maxD > 0.25 ? " l2" : " l1";
        const cell = el("div", `heat-cell${lvl}`);
        cell.title = money(v, false);
        grid.append(cell);
      });
      card.append(grid);
      insSlot.append(card);
    }

    const q = (document.getElementById("tx-search").value || "").trim().toLowerCase();
    const filtered = state.transactions.filter((tx) => {
      if (txMode === "DEBIT" && tx.direction !== "DEBIT") return false;
      if (txMode === "CREDIT" && tx.direction !== "CREDIT") return false;
      if (txMode === "pending" && tx.status !== "PENDING" && !tx.needsReview) return false;
      if (q && !`${tx.merchant} ${tx.category} ${tx.ref || ""}`.toLowerCase().includes(q)) return false;
      return true;
    });

    document.getElementById("tx-count-sub").textContent = `${filtered.length} of ${state.transactions.length} entries`;
    const box = document.getElementById("tx-list-container");
    box.textContent = "";
    if (!filtered.length) {
      const empty = el("div", "card empty-card");
      empty.append(el("h3", "", "No matching entries"));
      empty.append(el("p", "", "Use Controls → Parser verification tool or adjust filters."));
      box.append(empty);
      return;
    }
    const card = el("div", "card tx-card");
    filtered.forEach((tx) => card.append(makeTxRow(tx)));
    box.append(card);
  };

  const renderLimitsTab = () => {
    const statusEl = document.getElementById("budget-notif-status");
    const alertBtn = document.getElementById("btn-enable-browser-alerts");
    if (!("Notification" in window)) {
      statusEl.textContent = "In-app alerts active at 80% & 100%";
      alertBtn.hidden = true;
    } else if (Notification.permission === "granted") {
      statusEl.textContent = "OS + in-app alerts ON at 80% & 100%";
      alertBtn.textContent = "ON";
      alertBtn.disabled = true;
    } else if (Notification.permission === "denied") {
      statusEl.textContent = "Browser alerts blocked — in-app ON";
      alertBtn.hidden = true;
    } else {
      statusEl.textContent = "Triggers at 80% & 100%";
      alertBtn.hidden = false;
      alertBtn.disabled = false;
      alertBtn.textContent = "ENABLE";
    }

    const wrap = document.getElementById("budgets-content");
    wrap.textContent = "";
    const statuses = computeBudgetStatuses();
    if (!statuses.length) {
      const empty = el("div", "card empty-card");
      empty.append(el("h3", "", "No limits configured"));
      empty.append(el("p", "", "Add a Daily, Weekly, or Monthly cap to get notified before you overspend."));
      wrap.append(empty);
      return;
    }
    statuses.forEach((b) => {
      const color = b.ratio > 1 ? "var(--error)" : b.ratio >= 0.8 ? "var(--warn)" : "var(--green)";
      const card = el("div", "card budget-card");
      const head = el("div", "budget-card-head");
      const info = el("div");
      info.append(el("span", "eyebrow accent-eyebrow", b.period));
      const title = el("strong", "row-title", b.category === "OVERALL" ? "Overall Spending" : b.category);
      title.style.marginTop = "4px";
      info.append(title, el("span", "sec-sub", `${money(b.spent, false)} / ${money(b.limitMinor, false)} (${b.pct}%)`));
      const del = el("button", "icon-ghost-btn", "✕");
      del.type = "button";
      del.setAttribute("aria-label", "Delete limit");
      del.addEventListener("click", async () => {
        state.budgets = state.budgets.filter((x) => x.id !== b.id);
        await saveEncryptedState();
        renderAll();
      });
      head.append(info, del);

      const track = el("div", "prog-track");
      const fill = el("div", "prog-fill");
      fill.style.width = `${Math.min(Math.max(b.pct, 2), 100)}%`;
      fill.style.background = color;
      track.append(fill);

      const statusText = el("span", "mono-xs", b.ratio > 1 ? `${money(b.spent - b.limitMinor, false)} OVER LIMIT` : `${money(b.limitMinor - b.spent, false)} REMAINING`);
      statusText.style.color = color;
      card.append(head, track, statusText);
      wrap.append(card);
    });
  };

  const openTxDetail = (id) => {
    const tx = state.transactions.find((t) => t.id === id);
    if (!tx) return;
    const dlg = document.getElementById("detail-dialog");
    const box = document.getElementById("detail-content");
    box.textContent = "";

    const head = el("div", "sheet-head");
    const left = el("div");
    left.append(el("span", "eyebrow accent-eyebrow", tx.status.replace(/_/g, " ")));
    const h = el("h2", "card-h2", `${tx.direction === "CREDIT" ? "+" : ""}${money(tx.amountMinor)}`);
    h.id = "detail-title";
    h.style.fontSize = "26px";
    left.append(h, el("p", "muted", tx.merchant));
    const closeBtn = el("button", "icon-ghost-btn", "✕");
    closeBtn.type = "button";
    closeBtn.addEventListener("click", () => dlg.close());
    head.append(left, closeBtn);
    box.append(head);

    const kvs = [
      ["Category", tx.category],
      ["Reference", tx.ref || "Not provided"],
      ["Classifier", tx.engine === "GROQ_AI_PROXY" ? "Groq AI (Redacted)" : "On-device Smart"],
      ["Fingerprint", `${tx.fingerprint.slice(0, 12)}…`],
    ];
    kvs.forEach(([k, v]) => {
      const row = el("div", "detail-kv");
      row.append(el("span", "", k), el("strong", "", v));
      box.append(row);
    });

    const del = el("button", "btn-danger-pill", "Delete Transaction");
    del.type = "button";
    del.addEventListener("click", async () => {
      state.transactions = state.transactions.filter((t) => t.id !== tx.id);
      await saveEncryptedState();
      dlg.close();
      renderAll();
      showToast("DELETED");
    });
    box.append(del);
    dlg.showModal();
  };

  const switchTab = (tab) => {
    document.querySelectorAll(".tab-panel").forEach((p) => { p.hidden = p.id !== `tab-${tab}`; });
    document.querySelectorAll(".nav-item").forEach((b) => b.classList.toggle("active", b.dataset.tab === tab));
    document.getElementById("screen-scroll").scrollTop = 0;
  };

  // =========================================================================
  // EVENTS
  // =========================================================================
  document.getElementById("btn-theme-global").addEventListener("click", () => setTheme(currentTheme() === "dark" ? "light" : "dark"));
  document.querySelectorAll("[data-theme-pick]").forEach((b) => b.addEventListener("click", () => setTheme(b.dataset.themePick)));
  document.querySelectorAll(".nav-item").forEach((b) => b.addEventListener("click", () => switchTab(b.dataset.tab)));
  document.getElementById("btn-view-all-tx").addEventListener("click", () => switchTab("activity"));
  document.querySelectorAll("[data-close]").forEach((b) => b.addEventListener("click", () => document.getElementById(b.dataset.close).close()));

  document.getElementById("btn-auth-header").addEventListener("click", () => {
    if (isUnlocked()) switchTab("controls");
    else openAuthDialog();
  });

  document.getElementById("btn-ctrl-auth").addEventListener("click", () => {
    if (isUnlocked()) {
      auth = { mode: "guest", name: null, email: null, idToken: null };
      sessionStorage.removeItem(SESSION_KEY);
      if (window.google?.accounts?.id) { try { window.google.accounts.id.disableAutoSelect(); } catch {} }
      showToast("SIGNED OUT");
      renderAll();
    } else {
      openAuthDialog();
    }
  });

  document.getElementById("btn-continue-local-vault").addEventListener("click", () => {
    auth = { mode: "local", name: "Local Vault", email: null, idToken: null };
    sessionStorage.setItem(SESSION_KEY, "local");
    document.getElementById("auth-dialog").close();
    showToast("ENCRYPTED LOCAL VAULT UNLOCKED");
    renderAll();
    if (pendingAction) { const fn = pendingAction; pendingAction = null; fn(); }
  });

  document.getElementById("btn-home-primary").addEventListener("click", () => {
    requireAuth(async () => {
      if (state.paused) {
        state.paused = false;
        await saveEncryptedState();
        renderAll();
        showToast("AUTO-TRACKING ACTIVE");
      } else {
        document.getElementById("sim-dialog").showModal();
      }
    });
  });

  document.getElementById("toggle-master").addEventListener("change", (e) => {
    requireAuth(async () => {
      state.paused = !e.target.checked;
      await saveEncryptedState();
      renderAll();
      showToast(state.paused ? "PAUSED" : "AUTO-TRACKING ACTIVE");
    });
  });

  document.getElementById("btn-open-tester").addEventListener("click", () => requireAuth(() => document.getElementById("sim-dialog").showModal()));
  document.getElementById("tx-search").addEventListener("input", () => renderActivityTab(computeAnalytics()));
  document.querySelectorAll("#tx-mode-chips [data-mode]").forEach((b) => b.addEventListener("click", () => {
    txMode = b.dataset.mode;
    document.querySelectorAll("#tx-mode-chips [data-mode]").forEach((x) => x.classList.toggle("active", x === b));
    renderActivityTab(computeAnalytics());
  }));

  document.querySelectorAll(".preset-btn").forEach((b) => b.addEventListener("click", () => {
    document.getElementById("sim-text").value = b.dataset.txt;
  }));

  document.getElementById("btn-run-sim").addEventListener("click", () => requireAuth(async () => {
    const res = await classifyAlert(document.getElementById("sim-text").value);
    const log = document.getElementById("pipeline-log");
    log.hidden = false;
    log.className = `pipeline-log ${res.ok ? "ok" : "blocked"}`;
    log.textContent = res.trace.join("\n");
    if (res.ok) showToast(`CAPTURED ${money(res.tx.amountMinor)}`);
  }));

  // Budget scope select
  const budgetScope = document.getElementById("budget-scope");
  const allOpt = el("option", "", "Overall Spending");
  allOpt.value = "OVERALL";
  budgetScope.append(allOpt);
  CATEGORIES.filter((c) => c !== "Income" && c !== "Refund").forEach((c) => {
    const opt = el("option", "", c);
    opt.value = c;
    budgetScope.append(opt);
  });

  document.querySelectorAll("#budget-period-chips [data-period]").forEach((b) => b.addEventListener("click", () => {
    selectedBudgetPeriod = b.dataset.period;
    document.querySelectorAll("#budget-period-chips [data-period]").forEach((x) => x.classList.toggle("active", x === b));
  }));

  document.getElementById("btn-enable-browser-alerts").addEventListener("click", () => requireAuth(async () => {
    if (!("Notification" in window)) return;
    const perm = await Notification.requestPermission();
    showToast(perm === "granted" ? "LIMIT ALERTS ENABLED" : "IN-APP ALERTS ACTIVE");
    renderLimitsTab();
  }));

  document.getElementById("btn-add-budget").addEventListener("click", () => requireAuth(() => {
    document.getElementById("budget-amount").value = "";
    document.getElementById("budget-dialog").showModal();
  }));

  document.getElementById("btn-save-budget").addEventListener("click", () => requireAuth(async () => {
    const val = parseFloat(document.getElementById("budget-amount").value);
    if (!Number.isFinite(val) || val <= 0) { showToast("ENTER A POSITIVE LIMIT"); return; }
    const cat = budgetScope.value;
    const id = `b_${selectedBudgetPeriod}_${cat}`;
    state.budgets = state.budgets.filter((b) => b.id !== id);
    state.budgets.push({ id, period: selectedBudgetPeriod, category: cat, limitMinor: Math.round(val * 100) });
    await saveEncryptedState();
    document.getElementById("budget-dialog").close();
    checkBudgetAlerts(true);
    renderAll();
    showToast(`${selectedBudgetPeriod} LIMIT SAVED`);
  }));

  document.getElementById("btn-export-csv").addEventListener("click", () => requireAuth(() => {
    if (!state.transactions.length) { showToast("NOTHING TO EXPORT"); return; }
    const esc = (v) => { const s = safeText(String(v ?? ""), 120); return /[",\n\r]/.test(s) ? `"${s.replace(/"/g, '""')}"` : s; };
    const header = "occurred_at,direction,amount_inr,merchant,category,status,ref,fingerprint";
    const rows = state.transactions.map((t) => [
      new Date(t.occurredAt).toISOString(), t.direction, (t.amountMinor / 100).toFixed(2),
      t.merchant, t.category, t.status, t.ref || "", t.fingerprint,
    ].map(esc).join(","));
    const blob = new Blob([[header, ...rows].join("\r\n")], { type: "text/csv;charset=utf-8" });
    const url = URL.createObjectURL(blob);
    const a = document.createElement("a");
    a.href = url;
    a.download = `my-expenz-${new Date().toISOString().slice(0, 10)}.csv`;
    a.click();
    URL.revokeObjectURL(url);
    showToast(`EXPORTED ${state.transactions.length} ROW(S)`);
  }));

  document.getElementById("btn-wipe-data").addEventListener("click", () => requireAuth(() => document.getElementById("wipe-dialog").showModal()));
  document.getElementById("btn-confirm-wipe").addEventListener("click", async () => {
    state = defaultState();
    vaultCryptoKey = null;
    try { localStorage.removeItem(VAULT_BLOB_KEY); localStorage.removeItem(VAULT_KEY_NAME); } catch {}
    document.getElementById("wipe-dialog").close();
    renderAll();
    showToast("ENCRYPTED VAULT WIPED");
  });

  // Boot
  (async () => {
    if (sessionStorage.getItem(SESSION_KEY) === "local") {
      auth = { mode: "local", name: "Local Vault", email: null, idToken: null };
    }
    state = await loadEncryptedState();
    setTheme(currentTheme());
    await loadRemoteConfig();
  })();
})();
