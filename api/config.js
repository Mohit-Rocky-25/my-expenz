// Returns public non-secret configuration flags only.
// Never returns GROQ_API_KEY or any private server secret.
export default function handler(req, res) {
  if (req.method !== "GET") {
    return res.status(405).json({ error: "Method not allowed" });
  }
  res.setHeader("Cache-Control", "no-store");
  return res.status(200).json({
    googleAuthEnabled: Boolean(process.env.GOOGLE_CLIENT_ID),
    googleClientId: process.env.GOOGLE_CLIENT_ID || null,
    groqEnabled: Boolean(process.env.GROQ_API_KEY),
  });
}
