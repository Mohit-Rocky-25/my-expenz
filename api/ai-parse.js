import {
  callGroqChat,
  createRateLimiter,
  isSensitiveOtpOrPin,
  redactPiiBeforeAi,
  validateParsedPayload,
  verifyGoogleIdToken,
} from "../lib/security.js";

const checkRateLimit = createRateLimiter({ maxRequests: 15, windowMs: 60_000 });

export default async function handler(req, res) {
  if (req.method !== "POST") {
    return res.status(405).json({ error: "Method not allowed" });
  }

  const clientIp = (req.headers["x-forwarded-for"] || "").split(",")[0].trim() || req.socket?.remoteAddress || "anon";
  const rl = checkRateLimit(clientIp);
  if (!rl.allowed) {
    res.setHeader("Retry-After", String(rl.retryAfterSec));
    return res.status(429).json({ error: "Rate limit exceeded. Try again shortly." });
  }

  if (!process.env.GROQ_API_KEY || !process.env.GOOGLE_CLIENT_ID) {
    return res.status(503).json({
      error: "AI parsing requires GROQ_API_KEY and GOOGLE_CLIENT_ID set in Vercel Environment Variables.",
    });
  }

  const user = await verifyGoogleIdToken(req.headers.authorization, process.env.GOOGLE_CLIENT_ID);
  if (!user) {
    return res.status(401).json({ error: "Valid Google Sign-In token required." });
  }

  const rawText = typeof req.body?.text === "string" ? req.body.text.trim() : "";
  if (!rawText || rawText.length > 400) {
    return res.status(400).json({ error: "Invalid text length (1..400 chars)." });
  }

  if (isSensitiveOtpOrPin(rawText)) {
    return res.status(422).json({ error: "Sensitive OTP/PIN message rejected and not forwarded." });
  }

  const result = await callGroqChat({
    apiKey: process.env.GROQ_API_KEY,
    models: ["openai/gpt-oss-20b", "openai/gpt-oss-120b"],
    jsonMode: true,
    maxTokens: 300,
    messages: [
      {
        role: "system",
        content:
          'Extract a single INR financial transaction from the redacted payment alert. Return ONLY JSON: {"amountMinor":int_paise,"direction":"DEBIT"|"CREDIT","status":"NOTIFICATION_SUCCESS"|"PENDING"|"FAILED"|"REFUNDED"|"REVERSED"|"UNVERIFIED","category":"Food & Dining"|"Groceries"|"Shopping"|"Transport"|"Bills & Utilities"|"Housing & Rent"|"Health"|"Entertainment"|"Education"|"Income"|"Refund"|"Other","merchant":string,"ref":string|null,"date":"YYYY-MM-DD"|null}. If not a real transaction return {"notTransaction":true}.',
      },
      { role: "user", content: redactPiiBeforeAi(rawText, 400) },
    ],
  });

  if (!result.ok) {
    return res.status(502).json({ error: "Upstream AI provider error." });
  }

  try {
    const parsed = JSON.parse(result.content);
    if (parsed.notTransaction) return res.status(200).json({ matched: false });
    const validated = validateParsedPayload(parsed);
    if (!validated) return res.status(200).json({ matched: false });
    return res.status(200).json({ matched: true, model: result.model, transaction: validated });
  } catch {
    return res.status(502).json({ error: "Failed to parse transaction." });
  }
}
