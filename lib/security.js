// Shared pure security, redaction, rate-limiting, CSV & batch-parse helpers.

export const ALLOWED_DIRECTIONS = new Set(["DEBIT", "CREDIT"]);
export const ALLOWED_STATUSES = new Set([
  "NOTIFICATION_SUCCESS",
  "PENDING",
  "FAILED",
  "REFUNDED",
  "REVERSED",
  "UNVERIFIED",
]);
export const ALLOWED_CATEGORIES = new Set([
  "Food & Dining",
  "Groceries",
  "Shopping",
  "Transport",
  "Bills & Utilities",
  "Housing & Rent",
  "Health",
  "Entertainment",
  "Education",
  "Income",
  "Refund",
  "Other",
]);

export function sanitizeText(value, maxLen = 60) {
  if (typeof value !== "string") return "";
  return value
    .replace(/[\u0000-\u001F\u007F]/g, " ")
    .replace(/[<>]/g, "")
    .replace(/\s+/g, " ")
    .trim()
    .slice(0, maxLen);
}

export function isSensitiveOtpOrPin(text) {
  return /\b(?:otp|one[\s-]?time\s+password|verification\s+code|do\s+not\s+share|login\s+code|upi\s*pin|pin\s+is|cvv)\b/i.test(
    String(text || "")
  );
}

export function redactPiiBeforeAi(text, maxLen = 6000) {
  return String(text || "")
    .slice(0, maxLen)
    .split(/\r?\n/)
    .filter((line) => !isSensitiveOtpOrPin(line))
    .join("\n")
    .replace(/\b\d{12,19}\b/g, "[CARD_REDACTED]")
    .replace(/\b\d{10}\b/g, "[PHONE_REDACTED]")
    .replace(/(?:a\/c|acct|account)\s*(?:no\.?|number|#)?\s*[xX*]*\d{3,16}/gi, "a/c [ACCT_REDACTED]")
    .replace(/[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}/g, "[EMAIL_REDACTED]");
}

export function validateParsedPayload(obj) {
  if (!obj || typeof obj !== "object" || Array.isArray(obj)) return null;
  if (Object.prototype.hasOwnProperty.call(obj, "__proto__")) return null;
  if (Object.prototype.hasOwnProperty.call(obj, "constructor")) return null;

  const amountMinor = Number(obj.amountMinor);
  if (!Number.isInteger(amountMinor) || amountMinor <= 0 || amountMinor > 1_000_000_000) {
    return null;
  }

  const direction = ALLOWED_DIRECTIONS.has(obj.direction) ? obj.direction : null;
  if (!direction) return null;

  const status = ALLOWED_STATUSES.has(obj.status) ? obj.status : "UNVERIFIED";
  const category = ALLOWED_CATEGORIES.has(obj.category) ? obj.category : "Other";
  const merchant = sanitizeText(obj.merchant || "Unknown Merchant", 60) || "Unknown Merchant";
  const ref = obj.ref ? sanitizeText(String(obj.ref), 24).replace(/[^A-Za-z0-9]/g, "") : null;
  const dateStr = typeof obj.date === "string" && /^\d{4}-\d{2}-\d{2}$/.test(obj.date) ? obj.date : null;

  return { amountMinor, direction, status, category, merchant, ref: ref || null, date: dateStr };
}

export function validateBatchTransactions(arr, maxItems = 50) {
  if (!Array.isArray(arr)) return [];
  const out = [];
  for (const item of arr.slice(0, maxItems)) {
    const clean = validateParsedPayload(item);
    if (clean) out.push(clean);
  }
  return out;
}

export function createRateLimiter({ maxRequests = 15, windowMs = 60_000 } = {}) {
  const buckets = new Map();

  return function check(key, now = Date.now()) {
    const id = String(key || "unknown").slice(0, 64);
    const list = (buckets.get(id) || []).filter((ts) => now - ts < windowMs);
    if (list.length >= maxRequests) {
      const retryAfterSec = Math.max(1, Math.ceil((windowMs - (now - list[0])) / 1000));
      buckets.set(id, list);
      return { allowed: false, retryAfterSec, remaining: 0 };
    }
    list.push(now);
    buckets.set(id, list);
    if (buckets.size > 5000) {
      buckets.delete(buckets.keys().next().value);
    }
    return { allowed: true, retryAfterSec: 0, remaining: maxRequests - list.length };
  };
}

export async function verifyGoogleIdToken(authHeader, expectedAud) {
  if (!authHeader || !authHeader.startsWith("Bearer ") || !expectedAud) return null;
  const token = authHeader.slice(7).trim();
  if (token.length < 20 || token.length > 4096) return null;

  const url = `https://oauth2.googleapis.com/tokeninfo?id_token=${encodeURIComponent(token)}`;
  const resp = await fetch(url, { method: "GET" });
  if (!resp.ok) return null;
  const info = await resp.json();
  if (!info || info.aud !== expectedAud) return null;
  if (info.email_verified !== "true" && info.email_verified !== true) return null;
  return { sub: info.sub, email: info.email };
}

export async function callGroqChat({ apiKey, models, messages, jsonMode = false, maxTokens = 1600 }) {
  let lastStatus = 502;
  for (const model of models) {
    const body = {
      model,
      temperature: jsonMode ? 0 : 0.3,
      max_completion_tokens: maxTokens,
      messages,
    };
    if (jsonMode) body.response_format = { type: "json_object" };

    const resp = await fetch("https://api.groq.com/openai/v1/chat/completions", {
      method: "POST",
      headers: {
        Authorization: `Bearer ${apiKey}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify(body),
    });

    if (resp.ok) {
      const data = await resp.json();
      const content = data?.choices?.[0]?.message?.content;
      if (typeof content === "string" && content.trim()) {
        return { ok: true, model, content };
      }
    }
    lastStatus = resp.status;
    // Try fallback model if model is retired or unavailable
    if (resp.status !== 404 && resp.status !== 400 && resp.status !== 429) {
      break;
    }
  }
  return { ok: false, status: lastStatus };
}
