// Shared pure security, redaction, rate-limiting & parsing utilities
// Used by Vercel serverless functions AND verified directly via node --test.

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
  // Strip control characters and angle brackets to neutralize stored/reflected markup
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

export function redactPiiBeforeAi(text) {
  return String(text || "")
    .slice(0, 400)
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

  return { amountMinor, direction, status, category, merchant, ref: ref || null };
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
    // Keep memory bounded
    if (buckets.size > 5000) {
      const oldestKey = buckets.keys().next().value;
      buckets.delete(oldestKey);
    }
    return { allowed: true, retryAfterSec: 0, remaining: maxRequests - list.length };
  };
}
