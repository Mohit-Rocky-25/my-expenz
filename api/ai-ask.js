import {
  callGroqChat,
  createRateLimiter,
  sanitizeText,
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
      error: "AI Copilot requires GROQ_API_KEY and GOOGLE_CLIENT_ID in server environment variables.",
    });
  }

  const user = await verifyGoogleIdToken(req.headers.authorization, process.env.GOOGLE_CLIENT_ID);
  if (!user) {
    return res.status(401).json({ error: "Sign in with Google to ask My Expenz AI." });
  }

  const question = sanitizeText(req.body?.question || "", 260);
  if (!question) {
    return res.status(400).json({ error: "Enter a question." });
  }

  // Only accept compact anonymized INR summary numbers — never raw bank data/PII
  const summary = req.body?.summary && typeof req.body.summary === "object" ? req.body.summary : {};
  const safeSummary = {
    monthSpendInr: Math.max(0, Number(summary.monthSpendInr) || 0),
    monthIncomeInr: Math.max(0, Number(summary.monthIncomeInr) || 0),
    totalEntries: Math.max(0, Math.min(10000, Math.floor(Number(summary.totalEntries) || 0))),
    topCategories: Array.isArray(summary.topCategories)
      ? summary.topCategories.slice(0, 6).map((c) => ({
          name: sanitizeText(String(c?.name || "Other"), 30),
          amountInr: Math.max(0, Number(c?.amountInr) || 0),
        }))
      : [],
    topMerchants: Array.isArray(summary.topMerchants)
      ? summary.topMerchants.slice(0, 5).map((m) => ({
          name: sanitizeText(String(m?.name || "Unknown"), 40),
          amountInr: Math.max(0, Number(m?.amountInr) || 0),
          count: Math.max(0, Math.floor(Number(m?.count) || 0)),
        }))
      : [],
    activeLimits: Array.isArray(summary.activeLimits)
      ? summary.activeLimits.slice(0, 6).map((l) => ({
          period: sanitizeText(String(l?.period || "MONTHLY"), 10),
          category: sanitizeText(String(l?.category || "OVERALL"), 25),
          spentInr: Math.max(0, Number(l?.spentInr) || 0),
          limitInr: Math.max(0, Number(l?.limitInr) || 0),
        }))
      : [],
  };

  const result = await callGroqChat({
    apiKey: process.env.GROQ_API_KEY,
    models: ["openai/gpt-oss-120b", "openai/gpt-oss-20b"],
    jsonMode: false,
    maxTokens: 450,
    messages: [
      {
        role: "system",
        content:
          "You are My Expenz AI, a crisp, practical INR personal finance assistant. Answer directly in 2-5 short bullet points using ONLY the provided INR summary numbers. Never fabricate transactions. Keep tone sharp and helpful. Do not use markdown HTML tags.",
      },
      {
        role: "user",
        content: `My anonymized INR summary:\n${JSON.stringify(safeSummary)}\n\nQuestion: ${question}`,
      },
    ],
  });

  if (!result.ok) {
    return res.status(502).json({ error: "Groq Copilot unavailable right now." });
  }

  return res.status(200).json({
    model: result.model,
    answer: result.content.replace(/[<>]/g, "").slice(0, 1200),
  });
}
