import {
  createRateLimiter,
  isSensitiveOtpOrPin,
  redactPiiBeforeAi,
  validateParsedPayload,
} from "../lib/security.js";

const checkRateLimit = createRateLimiter({ maxRequests: 15, windowMs: 60_000 });

async function verifyGoogleIdToken(authHeader, expectedAud) {
  if (!authHeader || !authHeader.startsWith("Bearer ")) return null;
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

  const sanitized = redactPiiBeforeAi(rawText);

  try {
    const groqRes = await fetch("https://api.groq.com/openai/v1/chat/completions", {
      method: "POST",
      headers: {
        Authorization: `Bearer ${process.env.GROQ_API_KEY}`,
        "Content-Type": "application/json",
      },
      body: JSON.stringify({
        model: "llama-3.3-70b-versatile",
        temperature: 0,
        response_format: { type: "json_object" },
        messages: [
          {
            role: "system",
            content:
              'Extract a single INR financial transaction from the redacted payment alert. Return ONLY JSON: {"amountMinor":int_paise,"direction":"DEBIT"|"CREDIT","status":"NOTIFICATION_SUCCESS"|"PENDING"|"FAILED"|"REFUNDED"|"REVERSED"|"UNVERIFIED","category":"Food & Dining"|"Groceries"|"Shopping"|"Transport"|"Bills & Utilities"|"Housing & Rent"|"Health"|"Entertainment"|"Education"|"Income"|"Refund"|"Other","merchant":string,"ref":string|null}. If not a real transaction return {"notTransaction":true}.',
          },
          { role: "user", content: sanitized },
        ],
      }),
    });

    if (!groqRes.ok) {
      return res.status(502).json({ error: "Upstream AI provider error." });
    }

    const data = await groqRes.json();
    const content = data?.choices?.[0]?.message?.content;
    const parsed = JSON.parse(content || "{}");
    if (parsed.notTransaction) {
      return res.status(200).json({ matched: false });
    }

    const validated = validateParsedPayload(parsed);
    if (!validated) {
      return res.status(200).json({ matched: false });
    }

    return res.status(200).json({ matched: true, transaction: validated });
  } catch {
    return res.status(502).json({ error: "Failed to parse transaction." });
  }
}
