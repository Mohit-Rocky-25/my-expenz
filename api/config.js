// Returns public non-secret configuration flags only.
// Never returns GROQ_API_KEY or any value that doesn't match a Google OAuth Client ID.
export default function handler(req, res) {
  if (req.method !== "GET") {
    return res.status(405).json({ error: "Method not allowed" });
  }
  const rawClientId = (process.env.GOOGLE_CLIENT_ID || "").trim();
  const isValidClientId = /^[0-9]+-[a-z0-9_-]+\.apps\.googleusercontent\.com$/i.test(rawClientId);

  res.setHeader("Cache-Control", "no-store");
  return res.status(200).json({
    googleAuthEnabled: isValidClientId,
    googleClientId: isValidClientId ? rawClientId : null,
    groqEnabled: Boolean(process.env.GROQ_API_KEY),
  });
}
