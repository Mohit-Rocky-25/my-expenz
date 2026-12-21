import {
  callGroqChat,
  createRateLimiter,
  redactPiiBeforeAi,
  validateBatchTransactions,
  verifyGoogleIdToken,
} from "../lib/security.js";

const checkRateLimit = createRateLimiter({ maxRequests: 12, windowMs: 60_000 });

export default async function handler(req, res) {
  if (req.method !== "POST") {
    return res.status(405).json({ error: "Method not allowed" });
  }

  const clientIp = (req.headers["x-forwarded-for"] || "").split(",")[0].trim() || req.socket?.remoteAddress || "anon";
  const rl = checkRateLimit(clientIp);
  if (!rl.allowed) {
    res.setHeader("Retry-After", String(rl.retryAfterSec));
    return res.status(429).json({ error: "Rate limit exceeded. Try again in a moment." });
  }

  if (!process.env.GROQ_API_KEY || !process.env.GOOGLE_CLIENT_ID) {
    return res.status(503).json({
      error: "Groq batch extraction requires GROQ_API_KEY and GOOGLE_CLIENT_ID in server environment variables.",
    });
  }

  const user = await verifyGoogleIdToken(req.headers.authorization, process.env.GOOGLE_CLIENT_ID);
  if (!user) {
    return res.status(401).json({ error: "Sign in with Google to run AI statement extraction." });
  }

  const rawText = typeof req.body?.text === "string" ? req.body.text.trim() : "";
  if (!rawText || rawText.length > 6000) {
    return res.status(400).json({ error: "Input must be between 1 and 6000 characters." });
  }

  const redacted = redactPiiBeforeAi(rawText, 6000).trim();
  if (!redacted) {
    return res.status(422).json({ error: "All lines were sensitive OTP/PIN alerts and were blocked." });
  }

  const result = await callGroqChat({
    apiKey: process.env.GROQ_API_KEY,
    models: ["openai/gpt-oss-20b", "openai/gpt-oss-120b"],
    jsonMode: true,
    maxTokens: 2048,
    messages: [
      {
        role: "system",
        content: [
          "You extract Indian Rupee (INR) financial transactions from redacted bank CSV statements, UPI histories, or SMS/notification batches.",
          "Ignore headers, OTPs, balance-only lines, promos, and casual chat messages.",
          'Return ONLY valid JSON: {"transactions":[{"amountMinor":integer_paise,"direction":"DEBIT"|"CREDIT","status":"NOTIFICATION_SUCCESS"|"PENDING"|"FAILED"|"REFUNDED"|"REVERSED"|"UNVERIFIED","category":"Food & Dining"|"Groceries"|"Shopping"|"Transport"|"Bills & Utilities"|"Housing & Rent"|"Health"|"Entertainment"|"Education"|"Income"|"Refund"|"Other","merchant":string,"ref":string|null,"date":"YYYY-MM-DD"|null}]}',
          "Multiply INR rupees by 100 for amountMinor (e.g. Rs 1,240.50 -> 124050). Return an empty transactions array if none exist.",
        ].join(" "),
      },
      { role: "user", content: redacted },
    ],
  });

  if (!result.ok) {
    return res.status(502).json({ error: "Groq extraction failed. Please try again." });
  }

  try {
    const parsed = JSON.parse(result.content);
    const transactions = validateBatchTransactions(parsed?.transactions, 50);
    return res.status(200).json({ model: result.model, count: transactions.length, transactions });
  } catch {
    return res.status(502).json({ error: "Invalid JSON returned by AI parser." });
  }
}
