import test from "node:test";
import assert from "node:assert/strict";
import {
  sanitizeText,
  isSensitiveOtpOrPin,
  redactPiiBeforeAi,
  validateParsedPayload,
  validateBatchTransactions,
  createRateLimiter,
} from "../lib/security.js";

test("sanitizeText strips HTML tags/angle brackets and control chars against XSS", () => {
  const dirty = "<img src=x onerror=alert(1)> Blue\u0000 Tokai <script>evil()</script>";
  const clean = sanitizeText(dirty, 80);
  assert.ok(!clean.includes("<"));
  assert.ok(!clean.includes(">"));
  assert.ok(!clean.includes("\u0000"));
});

test("isSensitiveOtpOrPin blocks OTP, PIN, CVV, and verification alerts", () => {
  assert.equal(isSensitiveOtpOrPin("Your OTP is 482910 for txn of Rs.750. Do not share."), true);
  assert.equal(isSensitiveOtpOrPin("Your UPI PIN is 1234"), true);
  assert.equal(isSensitiveOtpOrPin("Paid ₹1,240 to Blue Tokai Coffee via UPI"), false);
});

test("redactPiiBeforeAi removes card digits, phone numbers, account numbers, and emails", () => {
  const input = "A/c XX1234567890 debited ₹500 card 4111222233334444 contact 9876543210 user@example.com";
  const out = redactPiiBeforeAi(input);
  assert.ok(!out.includes("9876543210"));
  assert.ok(!out.includes("4111222233334444"));
  assert.ok(!out.includes("user@example.com"));
  assert.ok(!out.includes("1234567890"));
});

test("validateParsedPayload rejects negative amounts, bad enums, and prototype pollution", () => {
  assert.equal(validateParsedPayload({ amountMinor: -50, direction: "DEBIT" }), null);
  assert.equal(validateParsedPayload({ amountMinor: 1000, direction: "HACK" }), null);
  const protoPayload = JSON.parse('{"__proto__":{"polluted":true},"amountMinor":1000,"direction":"DEBIT"}');
  assert.equal(validateParsedPayload(protoPayload), null);

  const ok = validateParsedPayload({
    amountMinor: 124050,
    direction: "DEBIT",
    status: "NOTIFICATION_SUCCESS",
    category: "Food & Dining",
    merchant: "<b>Blue Tokai</b>",
    ref: "412345678901<script>",
  });
  assert.equal(ok.amountMinor, 124050);
  assert.equal(ok.merchant, "bBlue Tokai/b");
  assert.equal(ok.ref, "412345678901script");
});

test("createRateLimiter blocks burst bypass past maxRequests and resets after window", () => {
  const check = createRateLimiter({ maxRequests: 3, windowMs: 10_000 });
  assert.equal(check("1.2.3.4", 0).allowed, true);
  assert.equal(check("1.2.3.4", 1000).allowed, true);
  assert.equal(check("1.2.3.4", 2000).allowed, true);
  const blocked = check("1.2.3.4", 3000);
  assert.equal(blocked.allowed, false);
  assert.ok(blocked.retryAfterSec >= 1);
  // Different IP still allowed
  assert.equal(check("5.6.7.8", 3000).allowed, true);
  // After window expires, allowed again
  assert.equal(check("1.2.3.4", 10_500).allowed, true);
});

test("redactPiiBeforeAi drops entire OTP lines from batch statements", () => {
  const batch = "Your OTP is 482910 for txn of ₹750. Do not share.\n2026-12-20, Paid ₹500 to Chai Point";
  const cleaned = redactPiiBeforeAi(batch);
  assert.ok(!cleaned.includes("482910"));
  assert.ok(cleaned.includes("Chai Point"));
});

test("validateBatchTransactions filters invalid entries and validates ISO dates", () => {
  const out = validateBatchTransactions([
    { amountMinor: 50000, direction: "DEBIT", status: "NOTIFICATION_SUCCESS", category: "Food & Dining", merchant: "Swiggy", date: "2026-12-20" },
    { amountMinor: -100, direction: "DEBIT", merchant: "Bad" },
    { amountMinor: 20000, direction: "CREDIT", merchant: "<script>x</script>", date: "not-a-date" },
  ]);
  assert.equal(out.length, 2);
  assert.equal(out[0].date, "2026-12-20");
  assert.equal(out[1].date, null);
  assert.ok(!out[1].merchant.includes("<"));
});
